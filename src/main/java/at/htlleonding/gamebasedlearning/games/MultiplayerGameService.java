package at.htlleonding.gamebasedlearning.games;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@ApplicationScoped
public class MultiplayerGameService {
    private static final long RECONNECT_SECONDS = 60;
    private static final int MAX_PENDING_MESSAGES = 128;
    private static final org.jboss.logging.Logger LOG = org.jboss.logging.Logger.getLogger(MultiplayerGameService.class);
    private final ExecutorService delivery;

    public MultiplayerGameService() { this(Executors.newVirtualThreadPerTaskExecutor()); }

    MultiplayerGameService(ExecutorService delivery) { this.delivery = delivery; }


    @Inject
    ObjectMapper objectMapper;
    @Inject Smart10SnapshotLoader loader;
    @Inject Smart10Tickets tickets;
    @Inject Smart10Feature feature;
    @Inject CompletedRoundStore store;
    @Inject GameRepository games;
    private final java.util.concurrent.ScheduledExecutorService clock = java.util.concurrent.Executors.newSingleThreadScheduledExecutor();

    @jakarta.annotation.PostConstruct
    void startClock() { clock.scheduleAtFixedRate(this::tick, 1, 1, java.util.concurrent.TimeUnit.SECONDS); }
    @jakarta.annotation.PreDestroy
    void stopClock() { clock.shutdownNow(); delivery.shutdownNow(); }
    private synchronized void tick() {
        for (Room room : List.copyOf(rooms.values())) {
            try {
                if (!Instant.now().isBefore(room.createdAt.plusSeconds(86400))) {
                    close(room, "Der Spielcode ist nach 24 Stunden abgelaufen.");
                } else {
                    expireDisconnected(room);
                    if (rooms.get(room.code) == room && !room.justOne && expireTurn(room)) broadcast(room);
                }
            } catch (Exception error) { LOG.warn("Multiplayer room maintenance failed"); }
        }
    }

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final Map<String, WebSocketConnection> connections = new ConcurrentHashMap<>();
    private final Map<String, Outbox> outboxes = new ConcurrentHashMap<>();


    public synchronized Map<String, Object> createRoom(WebSocketConnection connection, JsonNode request) {
        Smart10Tickets.Actor actor = tickets.actor(connection.id());
        String gameId = request.path("gameId").asText();
        boolean demo = gameId.startsWith("demo-") && request.has("game");
        Smart10Snapshot pinned = null;
        Game stored = null;
        JsonNode game;
        if (demo) game = request.path("game");
        else {
            feature.requireEnabled();
            stored = games.findById(gameId).orElseThrow(() -> new IllegalArgumentException("Spiel nicht gefunden"));
            if (!GameAccess.publicGame(stored) && !(actor.role() == at.htlleonding.gamebasedlearning.users.UserRole.ADMIN
                    || stored.createdBy != null && stored.createdBy.id.equals(actor.userId())))
                throw new IllegalArgumentException("Spiel nicht verfügbar");
            if ("JustOne".equals(stored.gameType)) {
                if (!stored.playable()) throw new IllegalArgumentException(stored.unavailableReason());
                game = objectMapper.valueToTree(stored);
            }
            else { pinned = loader.load(gameId); game = serverGame(pinned); }
        }
        String code = uniqueCode();
        Room room = new Room(code, gameId, game, pinned, connection.id(), actor.userId(),
                clamp(request.path("teamCount").asInt(2), 1, 6),
                "random".equals(request.path("assignmentMode").asText()) ? "random" : "self");
        room.turnSeconds = request.path("turnSeconds").asInt(20);
        if (room.turnSeconds < 5 || room.turnSeconds > 120) throw new IllegalArgumentException("Zeitlimit: 5–120 Sekunden");
        room.versionId = stored == null ? null : stored.currentVersionId;
        room.hostName = actor.displayName();
        room.hostNameEffect = actor.nameEffect();
        room.privateGame = stored != null && !GameAccess.publicGame(stored);
        room.ownerId = stored == null || stored.createdBy == null ? null : stored.createdBy.id;
        room.justOne = stored != null && "JustOne".equals(stored.gameType);
        for (int index=0; index<room.teamCount; index++) room.teams.put(index, new Team(index));
        if (request.path("hostPlays").asBoolean(false)) {
            Player host = new Player(connection.id(), actor);
            room.players.put(host.id, host);
            assignPlayer(room, host);
        }
        register(connection);
        room.revision = 1;
        rooms.put(code, room);
        return snapshot(room, connection.id());
    }

    public synchronized Map<String, Object> joinRoom(WebSocketConnection connection, JsonNode request) {
        Room room = room(request);
        if (room.phase != Phase.LOBBY) throw new IllegalStateException("Das Spiel wurde bereits gestartet.");
        Smart10Tickets.Actor actor = tickets.actor(connection.id());
        if (room.privateGame && actor.role() != at.htlleonding.gamebasedlearning.users.UserRole.ADMIN
                && !actor.userId().equals(room.ownerId))
            throw new IllegalArgumentException("Private Spiele sind nur für den Besitzer verfügbar. Einladungen für private Spiele sind noch nicht freigegeben.");
        if (room.hostUserId.equals(actor.userId()) || room.players.values().stream()
                .anyMatch(existing -> existing.userId.equals(actor.userId())))
            throw new IllegalArgumentException("User already in room");
        Player player = new Player(connection.id(), actor);
        register(connection);
        room.players.put(player.id, player);
        assignPlayer(room, player);
        return snapshotAndBroadcast(room, connection);
    }

    public synchronized Map<String, Object> startRoom(WebSocketConnection connection, JsonNode request) {
        Room room = memberRoom(connection, request);
        if (!room.hostId.equals(connection.id())) throw new IllegalStateException("Nur der Host darf das Spiel starten.");
        if (room.phase != Phase.LOBBY) throw new IllegalStateException("Round already started");
        if (room.players.isEmpty()) throw new IllegalStateException("Mindestens ein Spieler wird benötigt.");
        if (!room.disconnected.isEmpty()) throw new IllegalStateException("Bitte warten, bis alle Teilnehmer wieder verbunden sind.");
        if (room.teams.values().stream().anyMatch(team -> team.members.isEmpty()))
            throw new IllegalStateException("Teams must contain active players");
        int min = room.teams.values().stream().mapToInt(team -> team.members.size()).min().orElse(0);
        int max = room.teams.values().stream().mapToInt(team -> team.members.size()).max().orElse(0);
        if (max-min > 1 && !request.path("allowUneven").asBoolean())
            throw new IllegalArgumentException("Teams sind ungleich verteilt. Bitte umverteilen oder ausdrücklich bestätigen.");
        if (room.justOne && min < 2) throw new IllegalArgumentException("Clue Jam benötigt mindestens zwei Spieler pro Team.");
        if (room.justOne) {
            Map<String, String> unique = new LinkedHashMap<>();
            for (JsonNode card : questions(room)) {
                for (JsonNode option : card.path("antwortmoeglichkeiten")) {
                    String word = option.path("text").asText().strip();
                    if (!word.isBlank()) unique.putIfAbsent(ClueJamWords.key(word), word);
                }
            }
            int needed = questions(room).size() * room.teamCount;
            if (unique.size() < needed)
                throw new IllegalArgumentException("Für diese Team- und Rundenzahl werden " + needed
                        + " unterschiedliche Begriffe benötigt. Im Spiel sind " + unique.size() + " vorhanden.");
            room.clueWords.clear();
            room.clueWords.addAll(unique.values());
            Collections.shuffle(room.clueWords);
        }
        room.teams.values().forEach(team -> team.leader = team.members.get(ThreadLocalRandom.current().nextInt(team.members.size())));
        if (room.versionId != null) {
            for (Player player : room.players.values()) {
                Smart10Tickets.Actor actor = tickets.actor(player.id);
                if (!actor.userId().equals(player.userId))
                    throw new IllegalArgumentException("Active participant identity required");
            }
        }
        room.phase = Phase.PLAYING;
        room.startedAt = Instant.now();
        room.currentTeam = randomActiveTeam(room);
        room.turnDeadline = room.justOne ? null : Instant.now().plusSeconds(room.turnSeconds);
        if (room.justOne) prepareJustOne(room);
        return snapshotAndBroadcast(room, connection);
    }

    public synchronized Map<String, Object> selectCard(WebSocketConnection connection, JsonNode request) {
        Room room = memberRoom(connection, request);
        if (expireTurn(room)) return snapshotAndBroadcast(room, connection);
        Team team = currentTeam(room);
        requireLeader(room, team, connection);
        String cardId = request.path("cardId").asText();
        card(room, cardId);
        if (room.selectedCard != null) throw new IllegalStateException("Für diesen Zug wurde bereits eine Karte gewählt.");
        if (room.resolvedCards.containsKey(cardId)) {
            throw new IllegalStateException("Diese Karte ist bereits aufgelöst.");
        }
        room.selectedCard = cardId;
        room.lastAnswer = null;
        return snapshotAndBroadcast(room, connection);
    }

    public synchronized Map<String, Object> answer(WebSocketConnection connection, JsonNode request) {
        Room room = memberRoom(connection, request);
        if (expireTurn(room)) return snapshotAndBroadcast(room, connection);
        Team team = currentTeam(room);
        requireLeader(room, team, connection);
        if (room.selectedCard == null) throw new IllegalStateException("Wähle zuerst eine Karte.");
        JsonNode question = question(room);
        JsonNode selected = card(room, room.selectedCard);
        boolean correct = room.pinned == null
                ? isCorrect(question.path("modus").asText("TRUE_FALSE"), selected, request.get("answer"))
                : Smart10Cards.correct(room.pinned.question(room.questionIndex).mode(),
                    room.pinned.card(room.questionIndex, UUID.fromString(room.selectedCard)), request.get("answer"));
        if (room.pinned != null) {
            Smart10Snapshot.Group group = room.pinned.question(room.questionIndex);
            UUID cardId = UUID.fromString(room.selectedCard);
            room.answers.computeIfAbsent(connection.id(), ignored -> new ArrayList<>()).add(
                    new CompletedRoundStore.Answer(group.questionVersionId(), cardId,
                            request.get("answer") == null ? "null" : request.get("answer").toString(),
                            correct, Instant.now()));
        }
        room.lastAnswer = answerFeedback(room, team, selected, room.selectedCard, correct, connection.id());
        room.resolvedCards.put(room.selectedCard, correct);
        room.selectedCard = null;
        if (correct) {
            team.blockPoints++;
        } else {
            team.blockPoints = 0;
            team.eliminated = true;
        }
        advance(room);
        return snapshotAndBroadcast(room, connection);
    }

    public synchronized Map<String, Object> pass(WebSocketConnection connection, JsonNode request) {
        Room room = memberRoom(connection, request);
        if (expireTurn(room)) return snapshotAndBroadcast(room, connection);
        Team team = currentTeam(room);
        requireLeader(room, team, connection);
        room.selectedCard = null;
        room.lastAnswer = null;
        team.passed = true;
        team.secureBlock();
        advance(room);
        return snapshotAndBroadcast(room, connection);
    }

    public synchronized void leave(WebSocketConnection connection) {
        String id = connection.id();
        connections.remove(id);
        Outbox outbox = outboxes.remove(id);
        if (outbox != null) outbox.cancel();
        for (Room room : List.copyOf(rooms.values())) {
            if (room.departed.contains(id)) continue;
            if (room.hostId.equals(id) || room.players.containsKey(id))
                room.disconnected.putIfAbsent(id, Instant.now().plusSeconds(RECONNECT_SECONDS));
        }
    }

    private void expireDisconnected(Room room) {
        Instant now = Instant.now();
        if (!room.justOne && room.phase == Phase.PLAYING) {
            List<String> expired = room.disconnected.entrySet().stream()
                    .filter(entry -> !now.isBefore(entry.getValue())).map(Map.Entry::getKey).toList();
            if (expired.contains(room.hostId)) leaveActiveRoom(room, room.hostId);
            else if (!expired.isEmpty()) leaveBrainPlayers(room, expired);
            return;
        }
        for (var entry : List.copyOf(room.disconnected.entrySet())) {
            if (now.isBefore(entry.getValue())) continue;
            room.disconnected.remove(entry.getKey());
            if (room.phase == Phase.FINISHED) room.departed.add(entry.getKey());
            else leaveActiveRoom(room, entry.getKey());
            if (rooms.get(room.code) != room) return;
        }
    }

    public synchronized Map<String,Object> resumeRoom(WebSocketConnection connection, JsonNode request) {
        Room room = room(request);
        String oldId = disconnectedMember(room, connection);
        String id = connection.id();
        if (room.hostId.equals(id) || room.players.containsKey(id))
            throw new IllegalStateException("Verbindung besitzt bereits eine Raumteilnahme.");
        register(connection);
        room.disconnected.remove(oldId);
        if (room.hostId.equals(oldId)) room.hostId = id;
        Player player = room.players.remove(oldId);
        if (player != null) {
            player.id = id;
            room.players.put(id, player);
        }
        for (Team team : room.teams.values()) {
            int index = team.members.indexOf(oldId);
            if (index >= 0) team.members.set(index, id);
            if (oldId.equals(team.leader)) team.leader = id;
        }
        var priorAnswers = room.answers.remove(oldId);
        if (priorAnswers != null) room.answers.put(id, priorAnswers);
        for (ClueTurn turn : room.clueTurns.values()) {
            if (oldId.equals(turn.guesser)) turn.guesser = id;
            Clue clue = turn.clues.remove(oldId);
            if (clue != null) turn.clues.put(id, clue);
        }
        return snapshotAndBroadcast(room, connection);
    }

    private String disconnectedMember(Room room, WebSocketConnection connection) {
        Smart10Tickets.Actor actor = tickets.actor(connection.id());
        String oldId = room.hostUserId.equals(actor.userId()) ? room.hostId
                : room.players.values().stream().filter(player -> player.userId.equals(actor.userId()))
                        .map(player -> player.id).findFirst().orElse(null);
        if (oldId == null || !room.disconnected.containsKey(oldId) || room.departed.contains(oldId)
                || connections.containsKey(oldId))
            throw new IllegalStateException("Keine getrennte Raumteilnahme für dieses Konto verfügbar.");
        return oldId;
    }

    private void leaveActiveRoom(Room room, String connectionId) {
        if (room.hostId.equals(connectionId)) {
            close(room, "Der Host hat den Raum verlassen. Das Spiel wurde abgebrochen.");
            return;
        }
        if (!room.justOne && room.phase == Phase.PLAYING) {
            leaveBrainPlayers(room, List.of(connectionId));
            return;
        }
        room.disconnected.remove(connectionId);
        Player player = room.players.remove(connectionId);
        if (player == null) return;
        Team team = room.teams.get(player.team);
        team.members.remove(player.id);
        if (player.id.equals(team.leader)) team.leader = team.members.stream().findFirst().orElse(null);
        if (room.phase == Phase.PLAYING && room.justOne && !continueClueJam(room, team, player)) {
            close(room, "Kein Clue-Jam-Team hat noch mindestens zwei Spieler. Das Spiel wurde abgebrochen.");
            return;
        }
        if (room.justOne) room.clueRevision++;
        broadcast(room);
    }

    private void leaveBrainPlayers(Room room, List<String> ids) {
        Team current = currentTeam(room);
        String oldLeader = current.leader;
        // Remove all members whose grace period ended before advancing or saving the round.
        for (String id : ids) {
            room.disconnected.remove(id);
            Player player = room.players.remove(id);
            if (player == null) continue;
            room.answers.remove(id);
            room.teams.get(player.team).members.remove(id);
        }
        if (room.players.isEmpty()) {
            close(room, "Keine Spieler mehr im Raum. Das Spiel wurde abgebrochen.");
            return;
        }
        for (Team team : room.teams.values()) {
            if (team.members.isEmpty()) {
                team.leader = null;
                team.blockPoints = 0;
                team.eliminated = true;
            } else if (!team.members.contains(team.leader)) {
                team.leader = team.members.stream().filter(id -> !room.disconnected.containsKey(id)).findFirst()
                        .orElse(team.members.getFirst());
            }
        }
        if (current.members.isEmpty()) {
            room.selectedCard = null;
            room.lastAnswer = null;
            advance(room);
        } else if (!expireTurn(room) && !java.util.Objects.equals(oldLeader, current.leader)
                && !current.eliminated && !current.passed) {
            room.turnDeadline = Instant.now().plusSeconds(room.turnSeconds);
        }
        broadcast(room);
    }

    private boolean continueClueJam(Room room, Team team, Player player) {
        boolean playable = team.members.size() >= 2;
        team.eliminated = !playable;
        ClueTurn turn = room.clueTurns.get(team.number);
        if (turn != null && turn.guess == null) {
            if (!playable) {
                room.clueTurns.remove(team.number);
            } else {
                turn.clues.remove(player.id);
                if (player.id.equals(turn.guesser)) {
                    // Everyone else may have seen the word. Skip this team's unfinished attempt.
                    room.clueTurns.remove(team.number);
                }
            }
        }
        if (room.cluePhase == CluePhase.PLAY) {
            if (room.clueTurns.isEmpty()) {
                if (room.teams.values().stream().noneMatch(candidate -> !candidate.eliminated)) return false;
                completeClueRound(room);
            } else {
                advanceCluePlay(room);
            }
        }
        return true;
    }

    private void register(WebSocketConnection connection) {
        if (!connection.isOpen()) throw new IllegalStateException("Verbindung wurde geschlossen.");
        connections.put(connection.id(), connection);
    }

    private String uniqueCode() {
        if (rooms.size() >= 9000) throw new IllegalStateException("Derzeit sind keine freien Spielcodes verfügbar.");
        String code;
        do {
            code = String.valueOf(ThreadLocalRandom.current().nextInt(1000, 10000));
        } while (rooms.containsKey(code));
        return code;
    }

    private Room memberRoom(WebSocketConnection connection, JsonNode request) {
        Room room = room(request);
        String id = connection.id();
        if ((!room.hostId.equals(id) && !room.players.containsKey(id))
                || room.disconnected.containsKey(id) || room.departed.contains(id))
            throw new IllegalArgumentException("Nicht im Raum");
        return room;
    }

    private Room room(JsonNode request) {
        String code = request.path("code").asText();
        Room room = rooms.get(code);
        if (room == null) throw new IllegalStateException("Spielraum nicht gefunden.");
        if (!Instant.now().isBefore(room.createdAt.plusSeconds(86400))) {
            close(room, "Spielcode abgelaufen.");
            throw new IllegalStateException("Spielcode abgelaufen.");
        }
        expireDisconnected(room);
        if (rooms.get(code) != room) throw new IllegalStateException("Spielraum nicht gefunden.");
        return room;
    }

    private void assignPlayer(Room room, Player player) {
        int smallest = room.teams.values().stream().mapToInt(t -> t.members.size()).min().orElse(0);
        List<Integer> candidates = room.teams.values().stream().filter(t -> t.members.size()==smallest).map(t -> t.number).toList();
        int team = "random".equals(room.assignmentMode)
                ? candidates.get(ThreadLocalRandom.current().nextInt(candidates.size())) : candidates.getFirst();
        Team selected = room.teams.computeIfAbsent(team, Team::new);
        player.team = team;
        selected.members.add(player.id);
    }

    private int randomActiveTeam(Room room) {
        List<Integer> active = activeTeams(room);
        return active.get(ThreadLocalRandom.current().nextInt(active.size()));
    }

    private void advance(Room room) {
        if (allCardsResolved(room) || activeTeams(room).isEmpty()) {
            room.teams.values().forEach(Team::secureBlock);
            if (room.questionIndex + 1 < questions(room).size()) {
                room.questionIndex++;
                room.resolvedCards.clear();
                room.lastAnswer = null;
                room.teams.values().forEach(team -> {
                    team.passed = false;
                    team.eliminated = team.members.isEmpty();
                });
            } else {
                room.phase = Phase.FINISHED;
                room.turnDeadline = null;
                finish(room);
                return;
            }
        }
        room.currentTeam = nextActiveTeam(room);
        room.turnDeadline = Instant.now().plusSeconds(room.turnSeconds);
    }

    private boolean expireTurn(Room room) {
        if (room.phase != Phase.PLAYING || room.turnDeadline == null || Instant.now().isBefore(room.turnDeadline)) return false;
        Team team = currentTeam(room);
        room.selectedCard = null;
        team.blockPoints = 0;
        team.eliminated = true;
        advance(room);
        return true;
    }

    private int nextActiveTeam(Room room) {
        List<Integer> active = activeTeams(room);
        if (active.isEmpty()) return room.currentTeam;
        return active.stream()
                .filter(teamNumber -> teamNumber > room.currentTeam)
                .findFirst()
                .orElse(active.getFirst());
    }

    private List<Integer> activeTeams(Room room) {
        List<Integer> active = new ArrayList<>();
        room.teams.forEach((index, team) -> { if (!team.members.isEmpty() && !team.eliminated && !team.passed) active.add(index); });
        Collections.sort(active);
        return active;
    }

    private boolean allCardsResolved(Room room) {
        return room.resolvedCards.size() >= options(room).size();
    }

    private Team currentTeam(Room room) {
        Team team = room.teams.get(room.currentTeam);
        if (team == null) throw new IllegalStateException("Kein aktives Team vorhanden.");
        return team;
    }

    private void requireLeader(Room room, Team team, WebSocketConnection connection) {
        if (room.phase != Phase.PLAYING || room.justOne) throw new IllegalStateException("Kein Brain-12-Zug aktiv");
        if (!connection.id().equals(team.leader)) throw new IllegalStateException("Nur der Teamleader darf auswählen und antworten.");
        if (room.pinned != null) {
            Smart10Tickets.Actor actor = tickets.actor(connection.id());
            Player player = room.players.get(connection.id());
            if (player == null || !actor.userId().equals(player.userId))
                throw new IllegalArgumentException("Active participant identity required");
        }
    }

    private JsonNode question(Room room) {
        JsonNode questions = questions(room);
        if (!questions.isArray() || room.questionIndex >= questions.size()) throw new IllegalStateException("Keine Frage verfügbar.");
        return questions.get(room.questionIndex);
    }

    private JsonNode questions(Room room) { return room.game.path("fragen"); }
    private JsonNode options(Room room) { return question(room).path("antwortmoeglichkeiten"); }
    private JsonNode card(Room room, String id) {
        int index = 0;
        for (JsonNode option : options(room)) {
            index++;
            if (option.path("id").asText(String.valueOf(index)).equals(id)) return option;
        }
        throw new IllegalStateException("Antwortkarte nicht gefunden.");
    }

    private boolean isCorrect(String mode, JsonNode card, JsonNode answer) {
        JsonNode solution = card.get("loesung");
        if (solution == null) solution = card.get("ist_richtig");
        if (solution == null || answer == null) return false;
        if ("ORDERING".equals(mode)) return solution.asInt() == answer.asInt();
        if ("TRUE_FALSE".equals(mode)) return solution.asBoolean() == answer.asBoolean();
        return solution.asText().trim().equalsIgnoreCase(answer.asText().trim());
    }

    private Map<String, Object> snapshotAndBroadcast(Room room, WebSocketConnection connection) {
        if (room.justOne) room.clueRevision++;
        room.revision++;
        Map<String, Object> snapshot = snapshot(room, connection.id());
        broadcast(room, snapshot);
        return snapshot;
    }

    private Map<String, Object> snapshot(Room room, String viewer) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", room.code);
        snapshot.put("roomRevision", room.revision);
        if (viewer != null) snapshot.put("selfId", viewer);
        snapshot.put("gameId", room.gameId);
        snapshot.put("gameName", room.game.path("name").asText(room.justOne ? "Clue Jam" : "Brain 12"));
        snapshot.put("phase", room.phase.name());
        snapshot.put("hostId", room.hostId);
        snapshot.put("hostName", room.hostName);
        snapshot.put("hostNameEffect", room.hostNameEffect);
        snapshot.put("players", room.players.values().stream().map(Player::asMap).toList());
        snapshot.put("teams", room.teams.values().stream().map(team -> team.asMap(room.justOne)).toList());
        snapshot.put("currentQuestion", questionSnapshot(room));
        snapshot.put("questionIndex", room.questionIndex);
        snapshot.put("questionsTotal", questions(room).size());
        snapshot.put("currentTeam", room.currentTeam);
        snapshot.put("selectedCard", room.selectedCard);
        snapshot.put("turnDeadline", room.turnDeadline == null ? null : room.turnDeadline.toEpochMilli());
        snapshot.put("lastAnswer", room.lastAnswer);
        snapshot.put("demo", room.pinned == null);
        snapshot.put("sessionId", room.sessionId);
        snapshot.put("saveError", room.saveError);
        snapshot.put("demo", room.versionId == null);
        snapshot.put("turnSeconds", room.turnSeconds);
        snapshot.put("assignmentMode", room.assignmentMode);
        snapshot.put("gameType", room.justOne ? "JustOne" : "Smart10");
        snapshot.put("expiresAt", room.createdAt.plusSeconds(86400).toEpochMilli());
        if (room.justOne) {
            snapshot.put("clueRevision", room.clueRevision);
            snapshot.put("justOne", justOneView(room, viewer));
        }
        return snapshot;
    }

    private Map<String, Object> answerFeedback(Room room, Team team, JsonNode card, String cardId, boolean correct, String playerId) {
        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("correct", correct);
        feedback.put("team", team.number);
        feedback.put("cardId", cardId);
        JsonNode solution = card.get("loesung");
        if (solution == null) solution = card.get("ist_richtig");
        feedback.put("solution", solution == null || solution.isNull() ? null : objectMapper.convertValue(solution, Object.class));
        feedback.put("answeredBy", room.players.get(playerId) == null ? "Teamleader" : room.players.get(playerId).name);
        return feedback;
    }

    private Map<String, Object> questionSnapshot(Room room) {
        if (room.justOne) return Map.of("prompt", "Clue Jam", "mode", "FREE_TEXT", "cards", List.of());
        JsonNode question = question(room);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("prompt", question.path("frage").asText());
        result.put("mode", question.path("modus").asText("TRUE_FALSE"));
        List<Map<String, Object>> cards = new ArrayList<>();
        int index = 0;
        for (JsonNode option : question.path("antwortmoeglichkeiten")) {
            String id = option.path("id").asText(String.valueOf(++index));
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("id", id);
            card.put("text", option.path("text").asText());
            card.put("state", room.resolvedCards.containsKey(id) ? "resolved" : "open");
            if (room.resolvedCards.containsKey(id)) card.put("solution", option.path("loesung").isMissingNode() ? option.path("ist_richtig").asText() : option.get("loesung"));
            cards.add(card);
        }
        result.put("cards", cards);
        return result;
    }

    private void broadcast(Room room) { room.revision++; broadcast(room, snapshot(room, null)); }

    private void broadcast(Room room, Map<String, Object> snapshot) {
        java.util.stream.Stream.concat(room.players.keySet().stream(), java.util.stream.Stream.of(room.hostId))
                .distinct().filter(id -> !room.departed.contains(id)).map(connections::get).filter(java.util.Objects::nonNull)
                .forEach(connection -> {
                    Map<String,Object> personal = new LinkedHashMap<>(snapshot);
                    if (room.justOne) personal.put("justOne", justOneView(room, connection.id()));
                    personal.put("selfId", connection.id());
                    enqueue(connection, Map.of("type", "room_state", "data", personal));
                });
    }

    private void enqueue(WebSocketConnection connection, Map<String,?> event) {
        try {
            // Serialize while the room snapshot is consistent; network I/O runs off the game lock.
            String message = objectMapper.writeValueAsString(event);
            outboxes.computeIfAbsent(connection.id(), id -> new Outbox(connection)).offer(message);
        } catch (Exception error) { LOG.warn("Multiplayer message delivery could not be queued"); }
    }

    private final class Outbox {
        private final WebSocketConnection connection;
        private final ArrayDeque<String> pending = new ArrayDeque<>();
        private boolean sending;
        private boolean cancelled;

        Outbox(WebSocketConnection connection) { this.connection = connection; }

        synchronized void offer(String message) {
            if (cancelled) return;
            if (pending.size() >= MAX_PENDING_MESSAGES) {
                cancel();
                LOG.warn("Multiplayer client exceeded pending message limit");
                delivery.execute(this::disconnectSlowClient);
                return;
            }
            pending.addLast(message);
            if (!sending) {
                sending = true;
                delivery.execute(this::drain);
            }
        }

        synchronized void cancel() { cancelled = true; pending.clear(); }

        private void drain() {
            while (true) {
                String message;
                synchronized (this) {
                    if (cancelled || pending.isEmpty()) { sending = false; return; }
                    message = pending.removeFirst();
                }
                try {
                    if (!connection.isOpen()) { disconnectSlowClient(); return; }
                    connection.sendText(message).await().atMost(java.time.Duration.ofSeconds(10));
                } catch (Exception error) {
                    LOG.warn("Multiplayer client message delivery failed");
                    disconnectSlowClient();
                    return;
                }
            }
        }

        private void disconnectSlowClient() {
            cancel();
            leave(connection);
            try { connection.close().subscribe().with(ignored -> {}, error -> LOG.warn("Multiplayer connection close failed")); }
            catch (Exception error) { LOG.warn("Multiplayer connection close failed"); }
        }
    }

    public synchronized Map<String, Object> retrySave(WebSocketConnection connection, JsonNode request) {
        Room room = memberRoom(connection, request);
        if (!room.hostId.equals(connection.id()) || room.phase != Phase.FINISHED || room.finalPayload == null)
            throw new IllegalStateException("No finalized result available for retry");
        persist(room);
        return snapshotAndBroadcast(room, connection);
    }

    private void finish(Room room) {
        if (room.versionId == null || room.finalPayload != null) return;
        List<Team> participating = room.teams.values().stream()
                .filter(team -> room.justOne || !team.members.isEmpty()).toList();
        List<Team> sorted = participating.stream()
                .sorted(java.util.Comparator.comparingInt((Team team) -> team.totalPoints(room.justOne)).reversed()).toList();
        Map<Integer, Integer> places = new LinkedHashMap<>();
        int previousScore = Integer.MIN_VALUE;
        int place = 0;
        for (int i = 0; i < sorted.size(); i++) {
            Team team = sorted.get(i);
            int points = team.totalPoints(room.justOne);
            if (points != previousScore) place = i + 1;
            places.put(team.number, place);
            previousScore = points;
        }
        List<CompletedRoundStore.Team> teams = participating.stream()
                .map(team -> new CompletedRoundStore.Team(teamName(team.number), team.totalPoints(room.justOne),
                        places.get(team.number))).toList();
        List<CompletedRoundStore.Participant> participants = room.players.values().stream().map(player -> {
            Team team = room.teams.get(player.team);
            return new CompletedRoundStore.Participant(player.userId, teamName(team.number), team.totalPoints(room.justOne),
                    places.get(team.number), room.startedAt,
                    List.copyOf(room.answers.getOrDefault(player.id, List.of())));
        }).toList();
        room.finalPayload = new CompletedRoundStore.Round(room.completionKey,
                CompletedRoundStore.State.COMPLETED, room.gameId, room.versionId,
                room.hostUserId, "MULTIPLAYER", room.startedAt, Instant.now(), teams, participants);
        persist(room);
    }

    private void persist(Room room) {
        try {
            room.sessionId = room.justOne ? store.saveJustOne(room.finalPayload, room.attempts.values().stream()
                    .map(a -> new CompletedRoundStore.Attempt(a.id, teamName(a.team), a.awarded, a.invalidated, a.guesserUserId)).toList())
                    : store.saveSmart10(room.finalPayload);
            room.saveError = null;
        } catch (RuntimeException failure) {
            room.saveError = "Ergebnis konnte nicht gespeichert werden. Der Host kann erneut versuchen.";
        }
    }

    private String teamName(int number) { return "Team " + (number + 1); }

    public synchronized Map<String,Object> chooseTeam(WebSocketConnection connection, JsonNode request) {
        Room room = memberRoom(connection, request);
        if (room.phase != Phase.LOBBY) throw new IllegalStateException("Teams können nur in der Lobby geändert werden.");
        String playerId = request.path("playerId").asText(connection.id());
        boolean host = room.hostId.equals(connection.id());
        if (!host && (!"self".equals(room.assignmentMode) || !playerId.equals(connection.id())))
            throw new IllegalArgumentException("Teamänderung nicht erlaubt");
        Player player = room.players.get(playerId);
        Team target = room.teams.get(request.path("team").asInt(-1));
        if (player == null || target == null) throw new IllegalArgumentException("Spieler oder Team fehlt");
        room.teams.get(player.team).members.remove(playerId);
        target.members.add(playerId);
        player.team = target.number;
        room.teams.values().forEach(team -> team.leader = null);
        return snapshotAndBroadcast(room, connection);
    }

    public synchronized Map<String,Object> leaveRoom(WebSocketConnection connection, JsonNode request) {
        Room room = room(request);
        String id = connection.id();
        if ((!room.hostId.equals(id) && !room.players.containsKey(id))
                || room.disconnected.containsKey(id) || room.departed.contains(id))
            id = disconnectedMember(room, connection);
        if (room.phase != Phase.FINISHED) leaveActiveRoom(room, id);
        else { room.disconnected.remove(id); room.departed.add(id); }
        return new LinkedHashMap<>(Map.of("closed", true));
    }

    private void close(Room room, String reason) {
        rooms.remove(room.code);
        java.util.stream.Stream.concat(room.players.keySet().stream(), java.util.stream.Stream.of(room.hostId))
                .distinct().filter(id -> !room.departed.contains(id)).map(connections::get).filter(java.util.Objects::nonNull)
                .forEach(c -> enqueue(c, Map.of("type", "room_closed", "code", room.code, "message", reason)));
    }

    private void prepareJustOne(Room room) {
        room.clueTurns.clear();
        for (Team team : room.teams.values()) {
            if (team.eliminated) continue;
            String guesser = team.members.get(room.questionIndex % team.members.size());
            int wordIndex = room.nextClueWord++;
            room.clueTurns.put(team.number, new ClueTurn(team.number, guesser, room.players.get(guesser).userId,
                    wordIndex + 1, room.clueWords.get(wordIndex)));
        }
        room.cluePhase = CluePhase.PLAY;
    }

    private void advanceCluePlay(Room room) {
        if (room.cluePhase != CluePhase.PLAY || room.clueTurns.values().stream().anyMatch(turn -> turn.guess == null))
            return;
        room.cluePhase = CluePhase.REVIEW;
        room.clueCursor = room.clueTurns.keySet().iterator().next();
    }

    private void completeClueRound(Room room) {
        room.cluePhase = CluePhase.RESULT;
        if (room.questionIndex + 1 == questions(room).size()) {
            room.phase = Phase.FINISHED;
            finish(room);
        }
    }

    private Map<String,Object> justOneView(Room room, String viewer) {
        Map<String,Object> view = new LinkedHashMap<>();
        boolean host = room.hostId.equals(viewer);
        Player player = viewer == null ? null : room.players.get(viewer);
        ClueTurn review = host && room.cluePhase == CluePhase.REVIEW ? room.clueTurns.get(room.clueCursor) : null;
        ClueTurn own = player == null ? null : room.clueTurns.get(player.team);
        ClueTurn shown = review != null ? review : own;
        String phase = switch (room.cluePhase) {
            case PLAY -> own == null || own.guess != null ? "WAITING" :
                    own.clues.size() == room.teams.get(own.team).members.size() - 1 ? "GUESS" : "CLUES";
            case REVIEW -> "DECISION";
            case RESULT -> "RESULT";
        };
        boolean sameTeamPlaying = room.cluePhase == CluePhase.PLAY && own != null;
        boolean canRevealWord = review != null || (sameTeamPlaying && !own.guesser.equals(viewer));
        view.put("phase", phase);
        view.put("round", room.questionIndex);
        view.put("team", shown == null ? null : shown.team);
        view.put("guesser", shown == null ? null : shown.guesser);
        view.put("reviewTeam", room.cluePhase == CluePhase.REVIEW ? room.clueCursor : null);
        view.put("clueGivers", shown == null ? 0 : room.teams.get(shown.team).members.size() - 1);
        view.put("submittedTeams", room.clueTurns.values().stream().filter(turn -> turn.guess != null).count());
        view.put("roundTeams", room.clueTurns.size());
        view.put("number", review != null || sameTeamPlaying ? shown.number : null);
        view.put("guess", review == null ? null : review.guess);
        view.put("reviewId", review == null ? null : review.id.toString());
        if (canRevealWord) view.put("word", shown.word);
        view.put("submitted", sameTeamPlaying ? List.copyOf(own.clues.keySet()) : List.of());
        view.put("clues", review != null || "GUESS".equals(phase) && own.guesser.equals(viewer)
                ? clueHints(shown, review != null) : List.of());
        view.put("attempts", room.attempts.values().stream().map(a -> Map.of(
                "id",a.id.toString(),"team",a.team,"awarded",a.awarded,"invalidated",a.invalidated)).toList());
        return view;
    }

    private List<Map<String,Object>> clueHints(ClueTurn turn, boolean includeDuplicates) {
        Map<String,Long> counts = turn.clues.values().stream().flatMap(clue -> clue.words().stream()).collect(java.util.stream.Collectors.groupingBy(
                clue -> clue.toLowerCase(java.util.Locale.ROOT), java.util.stream.Collectors.counting()));
        List<Map<String,Object>> hints = new ArrayList<>();
        turn.clues.values().forEach(clue -> clue.words().forEach(text -> {
            boolean duplicate = counts.get(text.toLowerCase(java.util.Locale.ROOT)) > 1;
            if (includeDuplicates || !duplicate)
                hints.add(Map.of("player", clue.playerName(), "text", text, "duplicate", duplicate));
        }));
        return hints;
    }

    public synchronized Map<String,Object> justOne(WebSocketConnection connection, JsonNode request) {
        Room room = memberRoom(connection, request);
        String action = request.path("action").asText();
        boolean host = room.hostId.equals(connection.id());
        if (!room.justOne || (!host && !room.players.containsKey(connection.id())))
            throw new IllegalArgumentException("Keine Clue-Jam-Teilnahme");
        if ("invalidate".equals(action)) {
            if (!host) throw new IllegalArgumentException("Nur der Host darf Versuche löschen.");
            Attempt attempt = room.attempts.get(UUID.fromString(request.path("attemptId").asText()));
            if (attempt == null) throw new IllegalArgumentException("Versuch fehlt");
            if (!attempt.invalidated) {
                if (room.phase == Phase.FINISHED && room.sessionId == null)
                    throw new IllegalStateException("Zuerst das Ergebnis speichern und anschließend korrigieren.");
                if (room.sessionId != null) store.invalidateJustOne(room.sessionId, attempt.id, room.hostUserId);
                if (attempt.awarded) room.teams.get(attempt.team).points--;
                attempt.invalidated = true;
            }
            return snapshotAndBroadcast(room, connection);
        }
        if (room.phase != Phase.PLAYING) throw new IllegalStateException("Spiel läuft nicht");
        JsonNode round = request.path("round");
        if (!round.isIntegralNumber() || !round.canConvertToInt() || round.intValue() != room.questionIndex)
            throw new IllegalArgumentException("Dieser Befehl gehört nicht zur aktuellen Runde.");
        Player player = room.players.get(connection.id());
        ClueTurn own = player == null ? null : room.clueTurns.get(player.team);
        String text = request.path("text").isTextual() ? request.path("text").textValue().trim() : "";
        switch (action) {
            case "clue" -> {
                if (room.cluePhase != CluePhase.PLAY || own == null || own.guesser.equals(connection.id())
                        || own.guess != null || own.clues.containsKey(connection.id()))
                    throw new IllegalArgumentException("Du kannst deine Hinweise nur einmal abgeben.");
                own.clues.put(connection.id(), new Clue(player.name, readClueWords(request, text)));
            }
            case "guess" -> {
                if (room.cluePhase != CluePhase.PLAY || own == null || !own.guesser.equals(connection.id())
                        || own.guess != null || own.clues.size() != room.teams.get(own.team).members.size() - 1)
                    throw new IllegalArgumentException("Der Ratende kann tippen, sobald alle Hinweise seines Teams vorliegen.");
                if (text.isBlank() || text.length() > 160) throw new IllegalArgumentException("Antwort fehlt");
                own.guess = text;
                advanceCluePlay(room);
            }
            case "judge" -> {
                ClueTurn turn = room.clueTurns.get(room.clueCursor);
                if (!host || room.cluePhase != CluePhase.REVIEW
                        || !turn.id.toString().equals(request.path("reviewId").asText())
                        || !request.path("correct").isBoolean())
                    throw new IllegalArgumentException("Nur der Host kann den aktuellen Versuch bewerten.");
                boolean correct = request.path("correct").booleanValue();
                room.attempts.put(turn.id, new Attempt(turn.id, turn.team, correct, turn.guesserUserId));
                if (correct) room.teams.get(turn.team).points++;
                var next = room.clueTurns.keySet().stream().filter(team -> team > turn.team).findFirst();
                if (next.isPresent()) room.clueCursor = next.get();
                else completeClueRound(room);
            }
            case "next" -> {
                if (!host || room.cluePhase != CluePhase.RESULT)
                    throw new IllegalArgumentException("Der Host startet die nächste Karte nach der Auswertung.");
                if (room.teams.values().stream().noneMatch(team -> !team.eliminated)) {
                    close(room, "Kein Clue-Jam-Team hat noch mindestens zwei Spieler. Das Spiel wurde abgebrochen.");
                    throw new IllegalStateException("Kein spielfähiges Team mehr");
                }
                room.questionIndex++;
                prepareJustOne(room);
            }
            default -> throw new IllegalArgumentException("Unbekannte Clue-Jam-Aktion");
        }
        return snapshotAndBroadcast(room, connection);
    }

    private List<String> readClueWords(JsonNode request, String legacyWord) {
        JsonNode input = request.path("words");
        List<String> words = new ArrayList<>();
        if (input.isMissingNode()) {
            words.add(legacyWord);
        } else if (input.isArray() && input.size() >= 1 && input.size() <= 2) {
            input.forEach(word -> words.add(word.isTextual() ? word.textValue().trim() : ""));
        }
        if (words.isEmpty() || words.stream().anyMatch(word -> word.isBlank() || word.length() > 80
                || word.codePoints().anyMatch(ch -> Character.isWhitespace(ch) || Character.isSpaceChar(ch))))
            throw new IllegalArgumentException("Gib einen oder zwei einzelne Begriffe als Hinweise ab.");
        return List.copyOf(words);
    }

    private enum CluePhase { PLAY, REVIEW, RESULT }

    private record Clue(String playerName, List<String> words) { }

    private static final class ClueTurn {
        final UUID id = UUID.randomUUID();
        final int team;
        String guesser;
        final UUID guesserUserId;
        final int number;
        final String word;
        final Map<String,Clue> clues = new LinkedHashMap<>();
        String guess;

        ClueTurn(int team, String guesser, UUID guesserUserId, int number, String word) {
            this.team = team;
            this.guesser = guesser;
            this.guesserUserId = guesserUserId;
            this.number = number;
            this.word = word;
        }
    }

    private static final class Attempt {
        final UUID id;
        final int team;
        final boolean awarded;
        boolean invalidated;
        final UUID guesserUserId;
        Attempt(UUID id, int team, boolean awarded, UUID guesserUserId) {
            this.id = id;
            this.team = team;
            this.awarded = awarded;
            this.guesserUserId = guesserUserId;
        }
    }

    private JsonNode serverGame(Smart10Snapshot snapshot) {
        ObjectNode game = objectMapper.createObjectNode();
        game.put("name", snapshot.title());
        ArrayNode questions = game.putArray("fragen");
        for (Smart10Snapshot.Group group : snapshot.questions()) {
            ObjectNode question = questions.addObject();
            question.put("frage", group.prompt());
            question.put("modus", group.mode());
            ArrayNode cards = question.putArray("antwortmoeglichkeiten");
            for (Smart10Card card : group.cards()) {
                ObjectNode entry = cards.addObject();
                entry.put("id", card.id().toString());
                entry.put("text", card.text());
                switch (group.mode()) {
                    case "TRUE_FALSE" -> entry.put("loesung", (Boolean) card.solution());
                    case "FREE_TEXT" -> entry.put("loesung", (String) card.solution());
                    case "ORDERING" -> entry.put("loesung", (Integer) card.solution());
                    default -> throw new IllegalArgumentException("Nicht unterstützter Brain-12-Modus");
                }
            }
        }
        return game;
    }

    private int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    private enum Phase { LOBBY, PLAYING, FINISHED }

    private static final class Room {
        final String code;
        final String gameId;
        final JsonNode game;
        final Smart10Snapshot pinned;
        String hostId;
        final UUID hostUserId;
        final UUID completionKey = UUID.randomUUID();
        final Instant createdAt = Instant.now();
        final int teamCount;
        final String assignmentMode;
        long revision;
        final Map<String,Instant> disconnected = new LinkedHashMap<>();
        final Set<String> departed = new HashSet<>();
        final Map<String, Player> players = new LinkedHashMap<>();
        final Map<Integer, Team> teams = new LinkedHashMap<>();
        final Map<String, Boolean> resolvedCards = new LinkedHashMap<>();
        final Map<String, List<CompletedRoundStore.Answer>> answers = new LinkedHashMap<>();
        Phase phase = Phase.LOBBY;
        int questionIndex;
        int currentTeam;
        String selectedCard;
        Instant turnDeadline;
        Instant startedAt;
        Map<String, Object> lastAnswer;
        CompletedRoundStore.Round finalPayload;
        UUID sessionId;
        String saveError;
        int turnSeconds = 20;
        UUID versionId;
        boolean justOne;
        String hostName;
        String hostNameEffect;
        boolean privateGame;
        UUID ownerId;
        CluePhase cluePhase = CluePhase.PLAY;
        int clueCursor;
        int nextClueWord;
        final List<String> clueWords = new ArrayList<>();
        long clueRevision;
        final Map<Integer,ClueTurn> clueTurns = new LinkedHashMap<>();
        final Map<UUID,Attempt> attempts = new LinkedHashMap<>();

        Room(String code, String gameId, JsonNode game, Smart10Snapshot pinned,
                String hostId, UUID hostUserId, int teamCount, String assignmentMode) {
            this.code = code; this.gameId = gameId; this.game = game; this.pinned = pinned;
            this.hostId = hostId; this.hostUserId = hostUserId;
            this.teamCount = teamCount; this.assignmentMode = assignmentMode;
        }
    }

    private static final class Player {
        String id;
        final UUID userId;
        final String name;
        final String nameEffect;
        int team;

        Player(String id, Smart10Tickets.Actor actor) {
            this.id = id;
            this.userId = actor.userId();
            this.name = actor.displayName();
            this.nameEffect = actor.nameEffect();
        }
        Map<String, Object> asMap() { return Map.of("id", id, "name", name, "nameEffect", nameEffect, "host", false, "team", team); }
    }

    private static final class Team {
        final int number;
        final List<String> members = new ArrayList<>();
        String leader;
        int points; // Clue Jam
        int securedPoints;
        int blockPoints;
        boolean eliminated;
        boolean passed;

        Team(int number) { this.number = number; }
        void secureBlock() {
            securedPoints += blockPoints;
            blockPoints = 0;
        }

        int totalPoints(boolean clueJam) { return clueJam ? points : securedPoints + blockPoints; }

        Map<String, Object> asMap(boolean clueJam) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("number", number);
            result.put("members", List.copyOf(members));
            result.put("leader", leader);
            result.put("points", totalPoints(clueJam));
            if (!clueJam) {
                result.put("securedPoints", securedPoints);
                result.put("blockPoints", blockPoints);
            }
            result.put("eliminated", eliminated);
            result.put("passed", passed);
            return result;
        }
    }
}
