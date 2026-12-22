package at.htlleonding.gamebasedlearning.games;

import at.htlleonding.gamebasedlearning.users.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import java.lang.reflect.*;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class ClassroomIntegrationTest {
    @Inject GameRepository games;
    @Inject Smart10SnapshotLoader loader;
    @Inject Smart10SoloService solo;
    @Inject Smart10Tickets tickets;
    @Inject Smart10Feature feature;
    @Inject CompletedRoundStore store;
    @Inject ObjectMapper mapper;
    @Inject EntityManager em;
    @Inject UserService users;
    @Inject MilestoneService milestones;
    @Inject PublicGameView publicView;

    private AppUser user(UserRole role) {
        AppUser user = new AppUser();
        user.username="test"+UUID.randomUUID().toString().substring(0,8);
        user.externalSubject=UUID.randomUUID().toString();user.displayName=user.username;
        user.schoolClass="5TEST";user.role=role;user.active=true;
        QuarkusTransaction.requiringNew().run(()->em.persist(user));return user;
    }
    private Game game(String type, AppUser owner) { return game(type, owner, 5); }
    private Game game(String type, AppUser owner, int words) {
        Game game=new Game();game.id=UUID.randomUUID().toString();game.name="Testspiel";game.gameType=type;
        Question question=new Question();question.text="Programmieren";question.type="JustOne".equals(type)?"JUST_ONE":"TRUE_FALSE";
        if ("JustOne".equals(type)) {
            for (int i=1;i<=words;i++) {AnswerOption option=new AnswerOption();option.text="Geheim"+i;question.answerOptions.add(option);}
        } else {
            question.smart10Cards=new ArrayList<>();
            for (int i=1;i<=12;i++) question.smart10Cards.add(new Smart10Card(null,i,"Aussage"+i,true));
        }
        game.questions.add(question);return games.create(game,owner);
    }
    private record Client(WebSocketConnection connection, List<String> messages) { }
    private Client client(AppUser user) {
        String id=UUID.randomUUID().toString();List<String> messages=new ArrayList<>();
        WebSocketConnection connection=(WebSocketConnection)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{WebSocketConnection.class},(proxy,method,args)->switch(method.getName()) {
                    case "id" -> id;
                    case "isOpen" -> true;
                    case "sendTextAndAwait" -> {messages.add(args[0].toString());yield null;}
                    case "toString" -> id;
                    case "hashCode" -> id.hashCode();
                    case "equals" -> proxy==args[0];
                    default -> null;
                });
        tickets.bind(id,tickets.issue(user));return new Client(connection,messages);
    }
    private MultiplayerGameService engine() {
        MultiplayerGameService engine=new MultiplayerGameService();engine.games=games;engine.loader=loader;
        engine.tickets=tickets;engine.feature=feature;engine.store=store;engine.objectMapper=mapper;return engine;
    }
    private ObjectNode request(String code) {return mapper.createObjectNode().put("code",code);}
    private ObjectNode clueAction(String code, String action) { return request(code).put("round", 0).put("action", action); }
    private JsonNode clueView(Client client) throws Exception {
        return mapper.readTree(client.messages().getLast()).path("data").path("justOne");
    }
    private ObjectNode create(Game game,int teams, boolean hostPlays) {
        return mapper.createObjectNode().put("gameId",game.id).put("teamCount",teams).put("hostPlays",hostPlays).put("turnSeconds",5);
    }
    private void expire(MultiplayerGameService engine,String code,String field) throws Exception {
        Field rooms=MultiplayerGameService.class.getDeclaredField("rooms");rooms.setAccessible(true);
        Object room=((Map<?,?>)rooms.get(engine)).get(code);
        Field value=room.getClass().getDeclaredField(field);value.setAccessible(true);
        value.set(room,Instant.now().minusSeconds(field.equals("createdAt")?86401:1));
    }

    @Test void soloGradesPersistsAndRetriesWithPinnedVersion() {
        AppUser user=user(UserRole.STUDENT);Game game=game("Smart10",user);
        Smart10SoloService.Start start=solo.start(user.id,game.id);
        int score=0;
        for (var card:start.questions().getFirst().cards()) {
            var feedback=solo.answer(user.id,start.roundId(),card.id(),mapper.getNodeFactory().booleanNode(true));
            assertTrue(feedback.correct());score=feedback.score();
        }
        assertEquals(46,score);
        var first=solo.finish(user.id,start.roundId());
        assertEquals(first.sessionId(),solo.finish(user.id,start.roundId()).sessionId());
        assertEquals(46,store.totalPoints(user.id));
        assertThrows(IllegalArgumentException.class,()->solo.finish(UUID.randomUUID(),start.roundId()));
    }
    @Test void milestonesCountCompletedParticipationsAndExposeOnlyTheEquippedEffectInTheLobby() {
        var player = user(UserRole.STUDENT);
        var host = user(UserRole.TEACHER);
        var brain = game("Smart10", host);
        var clue = game("JustOne", host, 6);
        Instant started = Instant.now().minusSeconds(10);
        var participant = new CompletedRoundStore.Participant(player.id, "Team 1", 0, 1, started, List.of());
        var teams = List.of(new CompletedRoundStore.Team("Team 1", 0, 1));

        assertEquals(0, milestones.progress(player).milestones().getFirst().completed());
        assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "GOLD"));
        assertThrows(jakarta.ws.rs.BadRequestException.class, () -> milestones.equip(player.id, "OTHER"));
        for (int i = 0; i < 15; i++) {
            var game = i % 2 == 0 ? brain : clue;
            var round = new CompletedRoundStore.Round(UUID.randomUUID(), CompletedRoundStore.State.COMPLETED,
                    game.id, game.currentVersionId, host.id, "MULTIPLAYER", started, Instant.now(),
                    teams, List.of(participant));
            UUID saved = game == brain ? store.saveSmart10(round) : store.saveJustOne(round, List.of());
            assertEquals(saved, game == brain ? store.saveSmart10(round) : store.saveJustOne(round, List.of()));
            assertEquals(i + 1, milestones.progress(player).milestones().getFirst().completed());
            if (i == 0) {
                assertEquals("COPPER", milestones.equip(player.id, "COPPER").nameEffect());
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "VIOLET"));
            }
            if (i == 1) {
                assertEquals("VIOLET", milestones.equip(player.id, "VIOLET").nameEffect());
            }
            if (i == 4) {
                assertEquals("GOLD", milestones.equip(player.id, "GOLD").nameEffect());
                assertEquals("OCEAN", milestones.equip(player.id, "OCEAN").nameEffect());
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "JADE"));
            }
            if (i == 5) {
                assertEquals("JADE", milestones.equip(player.id, "JADE").nameEffect());
            }
            if (i == 13) {
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "FLAME"));
            }
        }
        assertEquals(0, milestones.progress(host).milestones().getFirst().completed());
        assertEquals("FLAME", milestones.equip(player.id, "FLAME").nameEffect());
        assertEquals("FLAME", QuarkusTransaction.requiringNew().call(() -> UserProfileResponse.from(users.getById(player.id)).nameEffect()));

        // Thirty total games cannot unlock Goldglut while one game type is underrepresented.
        for (int i = 0; i < 18; i++) {
            var game = i < 15 ? brain : clue;
            var round = new CompletedRoundStore.Round(UUID.randomUUID(), CompletedRoundStore.State.COMPLETED,
                    game.id, game.currentVersionId, host.id, "MULTIPLAYER", started, Instant.now(),
                    teams, List.of(participant));
            if (game == brain) store.saveSmart10(round);
            else store.saveJustOne(round, List.of());
            if (i == 14) {
                var goldglut = milestones.progress(player).milestones().stream().filter(entry -> entry.effect().equals("EMBER_GOLD")).findFirst().orElseThrow();
                assertEquals(27, goldglut.completed());
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "EMBER_GOLD"));
            }
        }
        assertEquals("EMBER_GOLD", milestones.equip(player.id, "EMBER_GOLD").nameEffect());
        assertEquals("EMBER_GOLD", QuarkusTransaction.requiringNew().call(
                () -> UserProfileResponse.from(users.getById(player.id)).nameEffect()));

        var engine = engine();
        var owner = client(host);
        var guest = client(player);
        var room = engine.createRoom(owner.connection(), create(brain, 1, false));
        var joined = mapper.valueToTree(engine.joinRoom(guest.connection(), request((String)room.get("code"))));
        assertEquals("EMBER_GOLD", joined.path("players").get(0).path("nameEffect").asText());

        assertEquals("NONE", milestones.equip(player.id, "NONE").nameEffect());
        assertEquals("NONE", QuarkusTransaction.requiringNew().call(() -> UserProfileResponse.from(users.getById(player.id)).nameEffect()));
    }

    @Test void advancedMilestonesUsePersonalResultsWithinOneCompletedGame() {
        var player = user(UserRole.STUDENT);
        var teammate = user(UserRole.STUDENT);
        var host = user(UserRole.TEACHER);
        var brain = game("Smart10", host);
        var clue = game("JustOne", host, 6);
        for (int firstCorrect : List.of(7, 8)) {
            var started = solo.start(player.id, brain.id);
            var cards = started.questions().getFirst().cards();
            for (int i = 0; i < cards.size(); i++)
                solo.answer(player.id, started.roundId(), cards.get(i).id(),
                        mapper.getNodeFactory().booleanNode(i != firstCorrect));
            if (firstCorrect == 8)
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "LIGHTNING"));
            solo.finish(player.id, started.roundId());
        }
        assertEquals("LIGHTNING", milestones.equip(player.id, "LIGHTNING").nameEffect());
        assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "STAR_CROWN"));

        Instant started = Instant.now().minusSeconds(10);
        var teams = List.of(new CompletedRoundStore.Team("Team 1", 3, 1));
        var participants = List.of(
                new CompletedRoundStore.Participant(player.id, "Team 1", 3, 1, started, List.of()),
                new CompletedRoundStore.Participant(teammate.id, "Team 1", 3, 1, started, List.of()));
        var firstGuess = new CompletedRoundStore.Attempt(UUID.randomUUID(), "Team 1", true, false, player.id);
        for (int i = 0; i < 2; i++) {
            var round = new CompletedRoundStore.Round(UUID.randomUUID(), CompletedRoundStore.State.COMPLETED,
                    clue.id, clue.currentVersionId, host.id, "MULTIPLAYER", started, Instant.now(), teams, participants);
            var attempts = new ArrayList<>(List.of(
                    new CompletedRoundStore.Attempt(UUID.randomUUID(), "Team 1", true, false, player.id),
                    new CompletedRoundStore.Attempt(UUID.randomUUID(), "Team 1", true, false, player.id)));
            if (i == 1) attempts.add(firstGuess);
            UUID session = store.saveJustOne(round, attempts);
            if (i == 0) {
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "MIND_WAVE"));
            } else {
                assertEquals("MIND_WAVE", milestones.equip(player.id, "MIND_WAVE").nameEffect());
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(teammate.id, "MIND_WAVE"));
                store.invalidateJustOne(session, firstGuess.id(), host.id);
                assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(player.id, "MIND_WAVE"));
                assertEquals("NONE", QuarkusTransaction.requiringNew().call(
                        () -> UserProfileResponse.from(users.getById(player.id)).nameEffect()));
            }
        }
    }

    @Test void galaxyIsExclusiveToTheThreeActiveSchoolAdminAccounts() {
        for (String username : List.of("it220269", "it220240", "it220265")) {
            AppUser admin = user(UserRole.ADMIN);
            QuarkusTransaction.requiringNew().run(() -> em.find(AppUser.class, admin.id).username = username);
            AppUser schoolAdmin = QuarkusTransaction.requiringNew().call(() -> em.find(AppUser.class, admin.id));
            assertTrue(milestones.progress(schoolAdmin).milestones().stream().anyMatch(entry -> entry.effect().equals("GALAXY")));
            assertEquals("GALAXY", milestones.equip(admin.id, "GALAXY").nameEffect());
            assertEquals("GALAXY", tickets.bind("galaxy-" + admin.id, tickets.issue(schoolAdmin)).nameEffect());

            QuarkusTransaction.requiringNew().run(() -> em.find(AppUser.class, admin.id).role = UserRole.STUDENT);
            assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(admin.id, "GALAXY"));
            assertEquals("NONE", QuarkusTransaction.requiringNew().call(
                    () -> UserProfileResponse.from(em.find(AppUser.class, admin.id)).nameEffect()));
        }

        AppUser otherAdmin = user(UserRole.ADMIN);
        otherAdmin.displayName = "Fabian Joos";
        assertFalse(milestones.progress(otherAdmin).milestones().stream().anyMatch(entry -> entry.effect().equals("GALAXY")));
        assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> milestones.equip(otherAdmin.id, "GALAXY"));
    }

    @Test void healthChecksDatabaseConnection() {
        io.restassured.RestAssured.given().get("/api/health").then().statusCode(200)
                .body("status",org.hamcrest.Matchers.equalTo("UP")).body("database",org.hamcrest.Matchers.equalTo("UP"));
    }
    @Test void justOneAttemptFailureRollsBackWholeResult() {
        AppUser host=user(UserRole.TEACHER),student=user(UserRole.STUDENT);
        Game game=game("JustOne",host);UUID key=UUID.randomUUID(),attemptId=UUID.randomUUID();
        var round=new CompletedRoundStore.Round(key,CompletedRoundStore.State.COMPLETED,game.id,game.currentVersionId,
                host.id,"MULTIPLAYER",Instant.now().minusSeconds(10),Instant.now(),
                List.of(new CompletedRoundStore.Team("Team 1",1,1)),
                List.of(new CompletedRoundStore.Participant(student.id,"Team 1",1,1,Instant.now().minusSeconds(5),List.of())));
        var attempt=new CompletedRoundStore.Attempt(attemptId,"Team 1",true,false);
        assertThrows(RuntimeException.class,()->store.saveJustOne(round,List.of(attempt,attempt)));
        assertEquals(0,QuarkusTransaction.requiringNew().call(()->((Number)em.createNativeQuery(
                "select count(*) from game_sessions where completion_key=?1").setParameter(1,key).getSingleResult()).intValue()));
        UUID session=store.saveJustOne(round,List.of(attempt));
        assertEquals(session,store.saveJustOne(round,List.of(attempt)));
    }

    @Test void allThreeModesUsePinnedVersionsAndRejectRepeatedAnswers() {
        for (String mode:List.of("TRUE_FALSE","FREE_TEXT","ORDERING")) {
            AppUser player=user(UserRole.STUDENT);Game game=game("Smart10",player);
            Question q=game.questions.getFirst();q.type=mode;q.smart10Cards=new ArrayList<>();
            for(int i=1;i<=12;i++)q.smart10Cards.add(new Smart10Card(null,i,"Karte"+i,
                    mode.equals("TRUE_FALSE")?true:mode.equals("FREE_TEXT")?"Antwort"+i:i));
            game=games.update(game.id,game).orElseThrow();
            Smart10SoloService.Start started=solo.start(player.id,game.id);
            Game changed=games.findById(game.id).orElseThrow();
            changed.questions.getFirst().text="Nach dem Start geändert";
            games.update(game.id,changed);
            for(int i=0;i<12;i++) {
                var card=started.questions().getFirst().cards().get(i);
                JsonNode answer=mode.equals("TRUE_FALSE")?mapper.getNodeFactory().booleanNode(true)
                        :mode.equals("FREE_TEXT")?mapper.getNodeFactory().textNode("antwort"+(i+1))
                        :mapper.getNodeFactory().numberNode(i+1);
                assertTrue(solo.answer(player.id,started.roundId(),card.id(),answer).correct());
                if(i==0)assertThrows(IllegalArgumentException.class,()->solo.answer(player.id,started.roundId(),card.id(),answer));
            }
            assertEquals(46,solo.finish(player.id,started.roundId()).score());
        }
    }

    @Test void activeStudentsSeeOnlyTheirClassWhileTeachersSeeAllClasses() {
        io.restassured.RestAssured.given().get("/api/statistics").then().statusCode(401);
        AppUser student=user(UserRole.STUDENT), teacher=user(UserRole.TEACHER), other=user(UserRole.STUDENT);
        QuarkusTransaction.requiringNew().run(()->em.find(AppUser.class,other.id).schoolClass="4OTHER");
        Game game=game("Smart10",teacher);
        var round=solo.start(student.id,game.id);
        for(var card:round.questions().getFirst().cards())solo.answer(student.id,round.roundId(),card.id(),mapper.getNodeFactory().booleanNode(true));
        solo.finish(student.id,round.roundId());
        milestones.equip(student.id, "COPPER");
        StatisticsResource resource=new StatisticsResource();resource.users=users;resource.em=em;
        resource.auth=auth(teacher);
        var data=resource.statistics(null);
        assertTrue(data.stream().anyMatch(s->s.id().equals(other.id.toString()) && s.schoolClass().equals("4OTHER")));
        var result=data.stream().filter(s->s.id().equals(student.id.toString())).findFirst().orElseThrow();
        assertEquals(1,result.plays().size());assertEquals(46,result.plays().getFirst().score());
        assertEquals("COPPER", result.nameEffect());
        assertEquals(List.of(student.displayName),result.plays().getFirst().players());
        String json=mapper.valueToTree(result).toString();
        assertFalse(json.contains("Aussage"));assertFalse(json.contains("answerData"));
        resource.auth=auth(student);
        var studentView=resource.statistics(null);
        assertFalse(studentView.isEmpty());
        assertTrue(studentView.stream().allMatch(s -> s.schoolClass().equals("5TEST")));
        assertFalse(studentView.stream().anyMatch(s -> s.id().equals(other.id.toString())));
        resource.auth=auth(users.getById(other.id));
        var otherView=resource.statistics(null);
        assertFalse(otherView.isEmpty());
        assertTrue(otherView.stream().allMatch(s -> s.schoolClass().equals("4OTHER")));
        resource.auth=auth(student);
        assertEquals(46,studentView.stream().filter(s->s.id().equals(student.id.toString())).findFirst().orElseThrow().plays().getFirst().score());
        QuarkusTransaction.requiringNew().run(()->em.find(AppUser.class,student.id).active=false);
        assertThrows(jakarta.ws.rs.ForbiddenException.class,()->resource.statistics(null));
        resource.auth=new at.htlleonding.gamebasedlearning.auth.AuthProvider() {
            @Override public at.htlleonding.gamebasedlearning.auth.AuthenticatedUser currentUser(jakarta.ws.rs.core.HttpHeaders headers) {
                throw new jakarta.ws.rs.NotAuthorizedException("Bearer");
            }
        };
        assertThrows(jakarta.ws.rs.NotAuthorizedException.class,()->resource.statistics(null));
    }

    @Test void statisticsHideOtherClassesInMixedGamesAndRequireStudentClass() {
        AppUser teacher = user(UserRole.TEACHER);
        AppUser student = user(UserRole.STUDENT);
        AppUser other = user(UserRole.STUDENT);
        AppUser unassigned = user(UserRole.STUDENT);
        users.assignSchoolClass(other.id, "4OTHER");
        QuarkusTransaction.requiringNew().run(() -> em.find(AppUser.class, unassigned.id).schoolClass = null);
        Game game = game("JustOne", teacher);
        Instant now = Instant.now();
        var round = new CompletedRoundStore.Round(UUID.randomUUID(), CompletedRoundStore.State.COMPLETED,
                game.id, game.currentVersionId, teacher.id, "MULTIPLAYER", now.minusSeconds(10), now,
                List.of(new CompletedRoundStore.Team("Team 1", 1, 1)),
                List.of(
                        new CompletedRoundStore.Participant(student.id, "Team 1", 1, 1, now.minusSeconds(5), List.of()),
                        new CompletedRoundStore.Participant(other.id, "Team 1", 1, 1, now.minusSeconds(5), List.of()),
                        new CompletedRoundStore.Participant(unassigned.id, "Team 1", 1, 1, now.minusSeconds(5), List.of())));
        store.saveJustOne(round, List.of(new CompletedRoundStore.Attempt(UUID.randomUUID(), "Team 1", true, false)));
        StatisticsResource resource = new StatisticsResource();
        resource.users = users;
        resource.em = em;
        resource.auth = auth(student);
        var result = resource.statistics(null).stream().filter(s -> s.id().equals(student.id.toString()))
                .findFirst().orElseThrow().plays().getFirst();
        assertEquals(List.of(student.displayName), result.players());
        resource.auth = auth(users.getById(unassigned.id));
        assertTrue(resource.statistics(null).isEmpty());
        resource.auth = auth(teacher);
        result = resource.statistics(null).stream().filter(s -> s.id().equals(student.id.toString()))
                .findFirst().orElseThrow().plays().getFirst();
        assertEquals(Set.of(student.displayName, other.displayName, unassigned.displayName),
                Set.copyOf(result.players()));
    }

    private at.htlleonding.gamebasedlearning.auth.AuthProvider auth(AppUser user) {
        return new at.htlleonding.gamebasedlearning.auth.AuthProvider() {
            @Override public at.htlleonding.gamebasedlearning.auth.AuthenticatedUser currentUser(jakarta.ws.rs.core.HttpHeaders headers) {
                return new at.htlleonding.gamebasedlearning.auth.AuthenticatedUser(
                        user.externalSubject,user.username,user.displayName,user.schoolClass,user.role);
            }
        };
    }

    @Test void classAssignmentPersistsAndStatisticsIncludeStudentsWithoutGames() {
        AppUser teacher=user(UserRole.TEACHER),student=user(UserRole.STUDENT),noGames=user(UserRole.STUDENT),unassigned=user(UserRole.STUDENT);
        String className="5"+UUID.randomUUID().toString().substring(0,6).toUpperCase(Locale.ROOT);
        users.assignSchoolClass(student.id," "+className.toLowerCase(Locale.ROOT)+" ");
        users.assignSchoolClass(noGames.id,className);
        QuarkusTransaction.requiringNew().run(()->em.find(AppUser.class,unassigned.id).schoolClass=" ");
        Game game=game("Smart10",teacher);
        var round=solo.start(student.id,game.id);
        for(var card:round.questions().getFirst().cards())solo.answer(student.id,round.roundId(),card.id(),mapper.getNodeFactory().booleanNode(true));
        solo.finish(student.id,round.roundId());
        em.clear();
        assertEquals(className,users.getById(student.id).schoolClass);
        StatisticsResource resource=new StatisticsResource();resource.users=users;resource.em=em;resource.auth=auth(teacher);
        var data=resource.statistics(null);
        var members=data.stream().filter(s->s.schoolClass().equals(className)).toList();
        assertEquals(2,members.size());
        assertEquals(46,members.stream().flatMap(s->s.plays().stream()).mapToInt(StatisticsResource.Play::score).sum());
        assertTrue(members.stream().anyMatch(s->s.id().equals(noGames.id.toString()) && s.plays().isEmpty()));
        assertTrue(data.stream().anyMatch(s->s.id().equals(unassigned.id.toString()) && s.schoolClass().equals("Ohne Klasse")));
    }

    @Test void studentAdminsAppearInTheirClassWithScoresAndKeepAdminRights() {
        AppUser admin=user(UserRole.ADMIN), noGames=user(UserRole.ADMIN);
        AppUser student=user(UserRole.STUDENT), teacher=user(UserRole.TEACHER);
        String className="5"+UUID.randomUUID().toString().substring(0,6).toUpperCase(Locale.ROOT);
        users.assignSchoolClass(admin.id,className);
        users.assignSchoolClass(noGames.id,className);
        users.assignSchoolClass(student.id,className);
        QuarkusTransaction.requiringNew().run(()->{
            em.find(AppUser.class,admin.id).username="it220240";
            em.find(AppUser.class,noGames.id).username="it220269";
            em.find(AppUser.class,teacher.id).schoolClass=className;
        });
        Game game=game("Smart10",teacher);
        var round=solo.start(admin.id,game.id);
        for(var card:round.questions().getFirst().cards())solo.answer(admin.id,round.roundId(),card.id(),mapper.getNodeFactory().booleanNode(true));
        solo.finish(admin.id,round.roundId());
        em.clear();
        StatisticsResource resource=new StatisticsResource();resource.users=users;resource.em=em;
        resource.auth=auth(users.getById(admin.id));
        var data=resource.statistics(null);
        var members=data.stream().filter(s->s.schoolClass().equals(className)).toList();
        assertEquals(3,members.size());
        assertEquals(3,members.stream().map(StatisticsResource.Student::id).distinct().count());
        var adminResult=members.stream().filter(s->s.id().equals(admin.id.toString())).findFirst().orElseThrow();
        assertEquals(46,adminResult.plays().getFirst().score());
        assertEquals(46,members.stream().flatMap(s->s.plays().stream()).mapToInt(StatisticsResource.Play::score).sum());
        assertTrue(members.stream().anyMatch(s->s.id().equals(noGames.id.toString()) && s.plays().isEmpty()));
        assertFalse(data.stream().anyMatch(s->s.id().equals(teacher.id.toString())));
        assertEquals(UserRole.ADMIN,users.getById(admin.id).role);
    }

    @Test void storedCreateMineCopyAndStatusContractsUseOwnership() {
        AppUser owner=user(UserRole.TEACHER), stranger=user(UserRole.TEACHER);
        GameResource resource=new GameResource();resource.repository=games;resource.userService=users;
        resource.publicView=publicView;
        resource.authProvider=auth(owner);resource.mapper=mapper;
        Game input=game("Smart10",owner);
        Game created=(Game)resource.create(null, inputCopy(input)).getEntity();
        assertTrue(resource.mine(null).stream().anyMatch(g->g.id.equals(created.id)));
        QuarkusTransaction.requiringNew().run(()->resource.status(null,created.id,new GameResource.StatusRequest("PRIVATE")));
        em.clear(); // Direct resource calls share this test context; HTTP requests do not.
        assertFalse(resource.findAll().stream().anyMatch(g->g.path("id").asText().equals(created.id)));
        Game copied=resource.copy(null,created.id,null);
        assertNotEquals(created.id,copied.id);assertEquals("PRIVATE",copied.visibility);
        resource.authProvider=auth(stranger);
        assertThrows(jakarta.ws.rs.ForbiddenException.class,()->resource.update(null,created.id,created));
        assertThrows(jakarta.ws.rs.NotFoundException.class,()->resource.findById(null,created.id));
        assertFalse(resource.mine(null).stream().anyMatch(g->g.id.equals(created.id)));
    }
    @Test void editorCopyUsesSourceIdsOnlyForSolutionLookupAndSavesNewCardIds() {
        AppUser owner = user(UserRole.TEACHER);
        Game source = game("Smart10", owner);
        GameResource resource = new GameResource();
        resource.repository = games;
        resource.userService = users;
        resource.authProvider = auth(owner);
        resource.mapper = mapper;

        var originalQuestion = source.questions.getFirst();
        var draft = mapper.createObjectNode().put("name", "Neue Kopie");
        var questions = draft.putArray("fragen");
        questions.addObject().put("id", originalQuestion.id).put("typ", originalQuestion.type)
                .put("frage", "Bearbeitete Frage");
        var newQuestion = questions.addObject().put("typ", "TRUE_FALSE").put("frage", "Neue Frage");
        var cards = newQuestion.putArray("karten");
        for (int position = 1; position <= 12; position++) {
            cards.addObject().put("position", position).put("text", "Neue Karte " + position)
                    .put("loesung", position % 2 == 0);
        }

        Game copy = resource.copy(null, source.id, new java.io.ByteArrayInputStream(
                draft.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertEquals(source.branches, copy.branches);
        assertEquals(2, copy.questions.size());
        var copiedQuestion = copy.questions.getFirst();
        assertNotEquals(originalQuestion.id, copiedQuestion.id);
        assertEquals("Bearbeitete Frage", copiedQuestion.text);
        for (int i = 0; i < 12; i++) {
            var original = originalQuestion.smart10Cards.get(i);
            var cloned = copiedQuestion.smart10Cards.get(i);
            assertNotEquals(original.id(), cloned.id());
            assertEquals(original.solution(), cloned.solution());
            assertEquals(original.text(), cloned.text());
        }
        assertEquals(false, copy.questions.getLast().smart10Cards.getFirst().solution());
        assertEquals("Neue Karte 1", copy.questions.getLast().smart10Cards.getFirst().text());
    }

    @Test void administrationPreservesLegacyQuestionsAndServerMetadata() {
        AppUser owner = user(UserRole.TEACHER);
        AppUser stranger = user(UserRole.TEACHER);
        AppUser admin = user(UserRole.ADMIN);
        admin.username = "it220269";
        GameResource resource = new GameResource();
        resource.repository = games;
        resource.userService = users;
        resource.mapper = mapper;

        for (AppUser creator : java.util.Arrays.asList(owner, null)) {
            Game legacy = new Game();
            legacy.id = UUID.randomUUID().toString();
            legacy.gameType = "Legacy";
            legacy.teacher = "Original";
            legacy.name = "Alt";
            legacy.visibility = "PRIVATE";
            legacy.branches = List.of("IT");
            legacy.playedRounds = 7;
            Question question = new Question();
            question.type = "ORDERING";
            question.text = "Originalfrage";
            question.orderingItems = List.of("Eins", "Zwei");
            legacy.questions.add(question);
            Game saved = games.create(legacy, creator);

            Game edit = new Game();
            edit.metadataOnly = true;
            edit.name = "Neue Metadaten";
            edit.visibility = "PRIVATE";
            edit.subject = "Fach";
            edit.tags = List.of("Tag");
            edit.gameType = "Smart10";
            edit.teacher = "Manipuliert";
            resource.authProvider = auth(stranger);
            assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> resource.update(null, saved.id, edit));
            resource.authProvider = auth(creator == null ? admin : owner);
            Game updated = resource.update(null, saved.id, edit);
            assertEquals("Neue Metadaten", updated.name);
            assertEquals("Legacy", updated.gameType);
            assertEquals("Original", updated.teacher);
            assertEquals(7, updated.playedRounds);
            assertEquals(saved.ownerId(), updated.ownerId());
            assertEquals(saved.branches, updated.branches);
            assertEquals(saved.questions.getFirst().id, updated.questions.getFirst().id);
            assertEquals(List.of("Eins", "Zwei"), updated.questions.getFirst().orderingItems);
            resource.authProvider = auth(admin);
            assertEquals(1, resource.editor(null, saved.id).path("fragen").size());
            assertEquals("Neue Metadaten", resource.update(null, saved.id, edit).name);
        }
    }

    private Game inputCopy(Game original) {
        Game input=new Game();input.id=UUID.randomUUID().toString();input.name="Erstellt";input.gameType="Smart10";
        Question q=new Question();q.text=original.questions.getFirst().text;q.type="TRUE_FALSE";
        q.smart10Cards=original.questions.getFirst().smart10Cards.stream().map(c->new Smart10Card(null,c.position(),c.text(),c.solution())).toList();
        input.questions.add(q);return input;
    }

    @Test void concurrentCreationReservesDifferentCodesAndUnboundConnectionsFail() throws Exception {
        MultiplayerGameService engine=engine();
        try {
            AppUser owner=user(UserRole.TEACHER);Game game=game("Smart10",owner);
            Client a=client(owner),b=client(owner);
            var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
            try {
                var first=pool.submit(()->QuarkusTransaction.requiringNew().call(()->engine.createRoom(a.connection(),create(game,1,true)).get("code")));
                var second=pool.submit(()->QuarkusTransaction.requiringNew().call(()->engine.createRoom(b.connection(),create(game,1,true)).get("code")));
                assertNotEquals(first.get(),second.get());
            } finally {pool.shutdownNow();}
            tickets.unbind(a.connection().id());
            assertThrows(IllegalArgumentException.class,()->engine.createRoom(a.connection(),create(game,1,true)));
        } finally {engine.stopClock();}
    }
    @Test void transportAbortDoesNotCreateSessionAndTimerBoundsAreValidated() {
        MultiplayerGameService engine=engine();
        try {
            AppUser owner=user(UserRole.TEACHER);Client host=client(owner);Game game=game("Smart10",owner);
            assertThrows(IllegalArgumentException.class,()->engine.createRoom(host.connection(),create(game,1,true).put("turnSeconds",4)));
            assertThrows(IllegalArgumentException.class,()->engine.createRoom(host.connection(),create(game,1,true).put("turnSeconds",121)));
            String code=engine.createRoom(host.connection(),create(game,1,true)).get("code").toString();
            engine.startRoom(host.connection(),request(code));
            engine.leave(host.connection());
            assertEquals(0,QuarkusTransaction.requiringNew().call(()->((Number)em.createNativeQuery(
                    "select count(*) from game_sessions where game_id=?1").setParameter(1,game.id).getSingleResult()).intValue()));
        } finally {engine.stopClock();}
    }

    @Test void hostCanPlayAndTimeoutStoresZeroWithoutClientTrigger() throws Exception {
        MultiplayerGameService engine=engine();
        try {
            AppUser hostUser=user(UserRole.TEACHER);Client host=client(hostUser);
            Game game=game("Smart10",hostUser);
            String code=engine.createRoom(host.connection(),create(game,1,true)).get("code").toString();
            engine.startRoom(host.connection(),request(code));
            expire(engine,code,"turnDeadline");
            Method tick=MultiplayerGameService.class.getDeclaredMethod("tick");tick.setAccessible(true);tick.invoke(engine);
            JsonNode state=mapper.readTree(host.messages().getLast()).path("data");
            assertEquals("FINISHED",state.path("phase").asText());
            assertTrue(state.path("teams").get(0).path("eliminated").asBoolean());
            assertFalse(state.path("sessionId").isNull());
            assertEquals(0,store.totalPoints(hostUser.id));
            assertTrue(QuarkusTransaction.requiringNew().call(()->(Boolean)em.createNativeQuery(
                    "select host_participates from game_sessions where id=?1").setParameter(1,UUID.fromString(state.path("sessionId").asText())).getSingleResult()));
        } finally {engine.stopClock();}
    }

    @Test void randomTeamsBalancedLeadersBelongToTeamsAndEmptyTeamsRefused() {
        MultiplayerGameService engine=engine();
        try {
            AppUser owner=user(UserRole.TEACHER);Client host=client(owner);
            var input=create(game("Smart10",owner),3,false).put("assignmentMode","random");
            String code=engine.createRoom(host.connection(),input).get("code").toString();
            assertThrows(IllegalStateException.class,()->engine.startRoom(host.connection(),request(code)));
            for(int i=0;i<7;i++) engine.joinRoom(client(user(UserRole.STUDENT)).connection(),request(code));
            JsonNode state=mapper.valueToTree(engine.startRoom(host.connection(),request(code)));
            List<Integer> sizes=new ArrayList<>();
            state.path("teams").forEach(team->{sizes.add(team.path("members").size());
                assertTrue(team.path("members").toString().contains(team.path("leader").asText()));});
            assertEquals(1,Collections.max(sizes)-Collections.min(sizes));
            assertEquals(7,state.path("players").size());
        } finally {engine.stopClock();}
    }

    @Test void manualTeamChoiceRequiresExplicitUnevenApprovalAndExpiresAfter24Hours() throws Exception {
        MultiplayerGameService engine=engine();
        try {
            AppUser owner=user(UserRole.TEACHER);Client host=client(owner);
            String code=engine.createRoom(host.connection(),create(game("Smart10",owner),2,false)).get("code").toString();
            List<Client> players=new ArrayList<>();
            for(int i=0;i<4;i++){Client c=client(user(UserRole.STUDENT));players.add(c);engine.joinRoom(c.connection(),request(code));}
            for(int i=0;i<3;i++)engine.chooseTeam(host.connection(),request(code).put("playerId",players.get(i).connection().id()).put("team",0));
            engine.chooseTeam(host.connection(),request(code).put("playerId",players.get(3).connection().id()).put("team",1));
            assertThrows(IllegalArgumentException.class,()->engine.startRoom(host.connection(),request(code)));
            engine.startRoom(host.connection(),request(code).put("allowUneven",true));
            expire(engine,code,"createdAt");
            assertThrows(IllegalStateException.class,()->engine.pass(host.connection(),request(code)));
            assertTrue(host.messages().getLast().contains("room_closed"));
        } finally {engine.stopClock();}
    }

    @Test void justOneHidesWordsAndCorrectionsPersistExactlyOnce() throws Exception {
        MultiplayerGameService engine=engine();
        try {
            AppUser owner=user(UserRole.TEACHER);Client host=client(owner);
            Game content = game("JustOne", owner);
            String code=engine.createRoom(host.connection(),create(content,1,false)).get("code").toString();
            AppUser firstStudent = user(UserRole.STUDENT), secondStudent = user(UserRole.STUDENT);
            Client a=client(firstStudent),b=client(secondStudent);
            engine.joinRoom(a.connection(),request(code));engine.joinRoom(b.connection(),request(code));
            JsonNode start=mapper.valueToTree(engine.startRoom(host.connection(),request(code)));
            String guesserId=clueView(a).path("guesser").asText();
            Client guesser=guesserId.equals(a.connection().id())?a:b;
            Client other=guesser==a?b:a;
            assertFalse(guesser.messages().getLast().contains("Geheim"));
            assertFalse(guesser.messages().getLast().contains("Geheim"));
            String word = clueView(other).path("word").asText();
            assertTrue(word.startsWith("Geheim"));
            assertThrows(IllegalArgumentException.class,()->engine.justOne(guesser.connection(),clueAction(code,"clue").put("text","x")));
            engine.justOne(other.connection(),clueAction(code,"clue").put("text","Hinweis"));
            engine.justOne(guesser.connection(),clueAction(code,"guess").put("text",word));
            JsonNode finished=mapper.valueToTree(engine.justOne(host.connection(),clueAction(code,"judge").put("reviewId",clueView(host).path("reviewId").asText()).put("correct",true)));
            assertEquals("FINISHED",finished.path("phase").asText());
            assertPersistedScore(finished, content, owner, firstStudent, secondStudent);
            assertEquals(1,store.totalPoints(tickets.actor(a.connection().id()).userId()));
            String attempt=finished.path("justOne").path("attempts").get(0).path("id").asText();
            ObjectNode invalidate=request(code).put("action","invalidate").put("attemptId",attempt);
            engine.justOne(host.connection(),invalidate);engine.justOne(host.connection(),invalidate);
            assertEquals(0,store.totalPoints(tickets.actor(a.connection().id()).userId()));
            assertEquals(0,store.totalPoints(tickets.actor(b.connection().id()).userId()));
            assertEquals(0, statisticsPlay(owner, firstStudent, UUID.fromString(finished.path("sessionId").asText())).score());
            engine.leave(b.connection());
            assertEquals(2,mapper.valueToTree(engine.retrySave(host.connection(),request(code))).path("players").size());
            assertThrows(jakarta.ws.rs.ForbiddenException.class,()->store.invalidateJustOne(UUID.fromString(finished.path("sessionId").asText()),UUID.fromString(attempt),tickets.actor(a.connection().id()).userId()));
        } finally {engine.stopClock();}
    }
    @Test void clueJamAssignsUniqueWordsAndOnlyReviewsAfterAllTeamsGuess() throws Exception {
        MultiplayerGameService engine = engine();
        try {
            AppUser owner = user(UserRole.TEACHER);
            Client host = client(owner);
            String code = engine.createRoom(host.connection(), create(game("JustOne", owner, 6), 6, false)).get("code").toString();
            Map<String, Client> players = new LinkedHashMap<>();
            Map<Integer, List<Client>> byTeam = new LinkedHashMap<>();
            for (int i = 0; i < 12; i++) {
                Client player = client(user(UserRole.STUDENT));
                players.put(player.connection().id(), player);
                engine.joinRoom(player.connection(), request(code));
                int team = i / 2;
                engine.chooseTeam(host.connection(), request(code).put("playerId", player.connection().id()).put("team", team));
                byTeam.computeIfAbsent(team, unused -> new ArrayList<>()).add(player);
            }
            engine.startRoom(host.connection(), request(code));
            List<Client> guessers = new ArrayList<>();
            List<Client> helpers = new ArrayList<>();
            Set<String> assignedWords = new HashSet<>();
            for (int team = 0; team < 6; team++) {
                Client guesser = byTeam.get(team).getFirst();
                Client helper = byTeam.get(team).getLast();
                guessers.add(guesser);
                helpers.add(helper);
                assertEquals(guesser.connection().id(), clueView(helper).path("guesser").asText());
                String word = clueView(helper).path("word").asText();
                assertFalse(word.isBlank());
                assertTrue(assignedWords.add(word));
                assertFalse(clueView(guesser).has("word"));
            }
            // One team can tip while another still awaits its clue.
            engine.justOne(helpers.getFirst().connection(), clueAction(code, "clue").put("text", "ErsterHinweis"));
            assertEquals("GUESS", clueView(guessers.getFirst()).path("phase").asText());
            assertEquals("CLUES", clueView(guessers.getLast()).path("phase").asText());
            engine.justOne(guessers.getFirst().connection(), clueAction(code, "guess").put("text", clueView(helpers.getFirst()).path("word").asText()));
            assertEquals("WAITING", clueView(guessers.getFirst()).path("phase").asText());
            assertEquals(1, clueView(host).path("submittedTeams").asInt());
            assertThrows(IllegalArgumentException.class, () ->
                    engine.justOne(host.connection(), clueAction(code, "judge").put("correct", true)));
            for (int team = 1; team < 6; team++) {
                engine.justOne(helpers.get(team).connection(), clueAction(code, "clue").put("text", "Hinweis" + team));
                JsonNode response = mapper.valueToTree(engine.justOne(guessers.get(team).connection(),
                        clueAction(code, "guess").put("text", clueView(helpers.get(team)).path("word").asText())));
                assertFalse(response.toString().contains("Geheim"));
            }
            assertEquals(6, clueView(host).path("submittedTeams").asInt());
            assertTrue(assignedWords.contains(clueView(host).path("word").asText()));
            assertEquals(clueView(host).path("word"), clueView(host).path("guess"));
            assertEquals("ErsterHinweis", clueView(host).path("clues").get(0).path("text").asText());
            assertFalse(clueView(helpers.getLast()).has("word"));
            assertTrue(clueView(helpers.getLast()).path("guess").isNull());
            String first = clueView(host).path("reviewId").asText();
            ObjectNode verdict = clueAction(code, "judge").put("reviewId", first).put("correct", true);
            assertThrows(IllegalArgumentException.class, () -> engine.justOne(helpers.getFirst().connection(), verdict));
            engine.justOne(host.connection(), verdict);
            assertThrows(IllegalArgumentException.class, () -> engine.justOne(host.connection(), verdict));
            for (int team = 1; team < 6; team++) {
                JsonNode review = clueView(host);
                assertEquals(team, review.path("team").asInt());
                engine.justOne(host.connection(), clueAction(code, "judge")
                        .put("reviewId", review.path("reviewId").asText()).put("correct", false));
            }
            JsonNode finished = mapper.readTree(host.messages().getLast()).path("data");
            assertEquals("FINISHED", finished.path("phase").asText());
            assertFalse(finished.path("sessionId").isNull());
            assertEquals(1, store.totalPoints(tickets.actor(guessers.getFirst().connection().id()).userId()));
            assertEquals(0, store.totalPoints(tickets.actor(guessers.getLast().connection().id()).userId()));
        } finally { engine.stopClock(); }
    }

    @Test void brain12ReactivatesTeamsForTheNextQuestionAfterWrongAnswerAndTimeout() throws Exception {
        var host = client(user(UserRole.TEACHER));
        var content = new Game();
        content.id = UUID.randomUUID().toString();
        content.name = "Zwei Fragen";
        content.gameType = "Smart10";
        for (String prompt : List.of("Erste Frage", "Zweite Frage")) {
            var question = new Question();
            question.text = prompt;
            question.type = "TRUE_FALSE";
            question.smart10Cards = new ArrayList<>();
            for (int i = 1; i <= 12; i++)
                question.smart10Cards.add(new Smart10Card(null, i, "Aussage " + i, true));
            content.questions.add(question);
        }
        var game = games.create(content, user(UserRole.TEACHER));
        var engine = engine();
        try {
            var guest = client(user(UserRole.STUDENT));
            String code = engine.createRoom(host.connection(), create(game, 2, true)).get("code").toString();
            engine.joinRoom(guest.connection(), request(code));
            JsonNode started = mapper.valueToTree(engine.startRoom(host.connection(), request(code)));
            int startingTeam = started.path("currentTeam").asInt();
            Client first = startingTeam == 0 ? host : guest;
            Client second = startingTeam == 0 ? guest : host;
            String card = started.path("currentQuestion").path("cards").get(0).path("id").asText();
            engine.selectCard(first.connection(), request(code).put("cardId", card));
            JsonNode firstOut = mapper.valueToTree(engine.answer(first.connection(), request(code).put("answer", false)));
            assertTrue(firstOut.path("teams").get(startingTeam).path("eliminated").asBoolean());
            expire(engine, code, "turnDeadline");
            JsonNode next = mapper.valueToTree(engine.pass(second.connection(), request(code)));
            assertEquals("PLAYING", next.path("phase").asText());
            assertEquals(1, next.path("questionIndex").asInt());
            assertEquals("Zweite Frage", next.path("currentQuestion").path("prompt").asText());
            assertTrue(next.path("sessionId").isNull());
            next.path("teams").forEach(team -> {
                assertFalse(team.path("eliminated").asBoolean());
                assertEquals(0, team.path("points").asInt());
            });
        } finally { engine.stopClock(); }
    }

    @Test void clueJamContinuesWithTheRemainingTeamAfterAGuestDisconnects() throws Exception {
        var owner = user(UserRole.TEACHER);
        var host = client(owner);
        var game = game("JustOne", owner, 6);
        var engine = engine();
        try {
            var players = new ArrayList<Client>();
            String code = engine.createRoom(host.connection(), create(game, 2, false)).get("code").toString();
            for (int i = 0; i < 5; i++) {
                var player = client(user(UserRole.STUDENT));
                players.add(player);
                engine.joinRoom(player.connection(), request(code));
            }
            engine.startRoom(host.connection(), request(code));
            // Both teams have started collecting hints. Only Team 1 can continue after this loss.
            engine.leave(players.get(1).connection());
            JsonNode state = mapper.readTree(host.messages().getLast()).path("data");
            assertEquals("PLAYING", state.path("phase").asText());
            assertEquals(4, state.path("players").size());
            assertEquals(1, state.path("justOne").path("roundTeams").asInt());
            assertTrue(state.path("teams").get(1).path("eliminated").asBoolean());
            Client guesser = players.getFirst();
            String word = clueView(players.get(2)).path("word").asText();
            engine.justOne(players.get(2).connection(), clueAction(code, "clue").put("text", "Hinweis"));
            engine.justOne(players.get(4).connection(), clueAction(code, "clue").put("text", "Begriff"));
            engine.justOne(guesser.connection(), clueAction(code, "guess").put("text", word));
            engine.leave(players.get(2).connection());
            assertEquals(2, clueView(host).path("clues").size(), "Submitted hints survive through review");
            JsonNode finished = mapper.valueToTree(engine.justOne(host.connection(), clueAction(code, "judge")
                    .put("reviewId", clueView(host).path("reviewId").asText()).put("correct", true)));
            assertEquals("FINISHED", finished.path("phase").asText());
            assertTrue(finished.path("sessionId").isTextual(), finished.toString());
        } finally { engine.stopClock(); }
    }

    @Test void clueJamRequiresEnoughDistinctWordsAndAcceptsLegacyCards() throws Exception {
        MultiplayerGameService engine = engine();
        try {
            AppUser owner = user(UserRole.TEACHER);
            Game legacy = game("JustOne", owner, 5);
            List<Client> players = new ArrayList<>();
            for (int i = 0; i < 12; i++) players.add(client(user(UserRole.STUDENT)));
            Client host = client(owner);
            String sixTeams = engine.createRoom(host.connection(), create(legacy, 6, false)).get("code").toString();
            for (Client player : players) engine.joinRoom(player.connection(), request(sixTeams));
            var missingWord = assertThrows(IllegalArgumentException.class,
                    () -> engine.startRoom(host.connection(), request(sixTeams)));
            assertTrue(missingWord.getMessage().contains("6 unterschiedliche Begriffe"));
            engine.leaveRoom(host.connection(), request(sixTeams));
            String fiveTeams = engine.createRoom(host.connection(), create(legacy, 5, false)).get("code").toString();
            for (Client player : players.subList(0, 10)) engine.joinRoom(player.connection(), request(fiveTeams));
            engine.startRoom(host.connection(), request(fiveTeams));
            assertEquals(5, clueView(host).path("roundTeams").asInt());
            engine.leave(host.connection());
            assertTrue(players.getFirst().messages().getLast().contains("room_closed"));
            assertThrows(IllegalStateException.class, () -> engine.retrySave(host.connection(), request(fiveTeams)));
            assertEquals(0, store.totalPoints(tickets.actor(players.get(1).connection().id()).userId()));
        } finally { engine.stopClock(); }
    }

    @Test void clueJamOpensTheNextPotOnlyAfterReview() throws Exception {
        MultiplayerGameService engine = engine();
        try {
            AppUser owner = user(UserRole.TEACHER);
            Game twoCards = game("JustOne", owner, 6);
            Question second = new Question();
            second.type = "JUST_ONE";
            second.text = "Zweite Karte";
            for (int i = 1; i <= 6; i++) {
                AnswerOption option = new AnswerOption();
                option.text = "Ziel" + i;
                second.answerOptions.add(option);
            }
            twoCards.questions.add(second);
            Question third = new Question();
            third.type = "JUST_ONE";
            third.text = "Dritte Karte";
            for (int i = 1; i <= 6; i++) {
                AnswerOption option = new AnswerOption();
                option.text = "DritterBegriff" + i;
                third.answerOptions.add(option);
            }
            twoCards.questions.add(third);
            games.update(twoCards.id, twoCards).orElseThrow();

            Client host = client(owner);
            Client a = client(user(UserRole.STUDENT));
            Client b = client(user(UserRole.STUDENT));
            String code = engine.createRoom(host.connection(), create(twoCards, 1, false)).get("code").toString();
            engine.joinRoom(a.connection(), request(code));
            engine.joinRoom(b.connection(), request(code));
            engine.startRoom(host.connection(), request(code));
            Client guesser = clueView(a).path("guesser").asText().equals(a.connection().id()) ? a : b;
            Client helper = guesser == a ? b : a;
            assertEquals(a.connection().id(), guesser.connection().id());
            Set<String> drawn = new HashSet<>();
            assertTrue(drawn.add(clueView(helper).path("word").asText()));
            ObjectNode hints = clueAction(code, "clue");
            hints.putArray("words").add("Wald").add("Baum").add("Blatt");
            assertThrows(IllegalArgumentException.class, () -> engine.justOne(helper.connection(), hints));
            hints.putArray("words").add("Wald").add("Baum");
            engine.justOne(helper.connection(), hints);
            assertEquals(2, clueView(guesser).path("clues").size());
            assertThrows(IllegalArgumentException.class, () -> engine.justOne(helper.connection(), hints));
            engine.justOne(guesser.connection(), clueAction(code, "guess").put("text", "Geheim3"));
            assertThrows(IllegalArgumentException.class, () -> engine.justOne(host.connection(), clueAction(code, "next")));
            engine.justOne(host.connection(), clueAction(code, "judge")
                    .put("reviewId", clueView(host).path("reviewId").asText()).put("correct", true));
            JsonNode between = mapper.readTree(host.messages().getLast()).path("data");
            assertEquals("PLAYING", between.path("phase").asText());
            assertTrue(between.path("sessionId").isNull());
            assertEquals("RESULT", between.path("justOne").path("phase").asText());
            assertEquals(1, between.path("teams").get(0).path("points").asInt());

            engine.justOne(host.connection(), clueAction(code, "next"));
            JsonNode draw = clueView(host);
            assertEquals("WAITING", draw.path("phase").asText());
            assertEquals(1, draw.path("round").asInt());

            assertEquals(b.connection().id(), clueView(a).path("guesser").asText());
            Client nextGuesser = b;
            assertThrows(IllegalArgumentException.class, () ->
                    engine.justOne(nextGuesser.connection(), clueAction(code, "guess").put("text", "Veralteter Tipp")));
            Client nextHelper = nextGuesser == a ? b : a;
            assertTrue(drawn.add(clueView(nextHelper).path("word").asText()));
            ObjectNode duplicate = clueAction(code, "clue").put("round", 1);
            duplicate.putArray("words").add("Wald").add("wald");
            engine.justOne(a.connection(), duplicate);
            assertEquals(0, clueView(b).path("clues").size());
            engine.justOne(b.connection(), clueAction(code, "guess").put("round", 1).put("text", "Ziel3"));
            assertEquals(2, clueView(host).path("clues").size());
            engine.justOne(host.connection(), clueAction(code, "judge").put("round", 1)
                    .put("reviewId", clueView(host).path("reviewId").asText()).put("correct", false));
            engine.justOne(host.connection(), clueAction(code, "next").put("round", 1));
            assertEquals(a.connection().id(), clueView(b).path("guesser").asText());
            assertTrue(drawn.add(clueView(b).path("word").asText()));
            engine.justOne(b.connection(), clueAction(code, "clue").put("round", 2).put("text", "Hinweis"));
            engine.justOne(a.connection(), clueAction(code, "guess").put("round", 2).put("text", "DritterBegriff3"));
            JsonNode finale = mapper.valueToTree(engine.justOne(host.connection(), clueAction(code, "judge").put("round", 2)
                    .put("reviewId", clueView(host).path("reviewId").asText()).put("correct", true)));
            assertEquals("FINISHED", finale.path("phase").asText());
            assertEquals(2, finale.path("teams").get(0).path("points").asInt());
        } finally { engine.stopClock(); }
    }

    @Test void ticketReplayAndForeignPrivateGameAreRejected() {
        MultiplayerGameService engine=engine();
        try {
            AppUser owner=user(UserRole.TEACHER);Game game=game("Smart10",owner);
            QuarkusTransaction.requiringNew().run(()->em.find(Game.class,game.id).visibility="PRIVATE");
            Client stranger=client(user(UserRole.STUDENT));
            assertThrows(IllegalArgumentException.class,()->engine.createRoom(stranger.connection(),create(game,1,true)));
            String code=engine.createRoom(client(owner).connection(),create(game,1,true)).get("code").toString();
            assertThrows(IllegalArgumentException.class,()->engine.joinRoom(stranger.connection(),request(code)));
            String ticket=tickets.issue(owner);tickets.bind("once-"+UUID.randomUUID(),ticket);
            assertThrows(IllegalArgumentException.class,()->tickets.bind("again-"+UUID.randomUUID(),ticket));
        } finally {engine.stopClock();}
    }

    @Test void realWebSocketsBindBroadcastLobbyAndPersistFinishedGame() throws Exception {
        AppUser owner=user(UserRole.TEACHER), student=user(UserRole.STUDENT);
        Game game=game("Smart10",owner);
        var hostMessages=new java.util.concurrent.LinkedBlockingQueue<JsonNode>();
        var playerMessages=new java.util.concurrent.LinkedBlockingQueue<JsonNode>();
        java.net.http.WebSocket host=websocket(hostMessages),player=websocket(playerMessages);
        try {
            send(host,hostMessages,mapper.createObjectNode().put("type","bind_ticket").put("ticket",tickets.issue(owner)));
            JsonNode room=send(host,hostMessages,create(game,1,false).put("type","mp_create")).path("data");
            String code=room.path("code").asText();
            send(player,playerMessages,mapper.createObjectNode().put("type","bind_ticket").put("ticket",tickets.issue(student)));
            send(player,playerMessages,request(code).put("type","mp_join"));
            JsonNode joined=hostMessages.poll(5,java.util.concurrent.TimeUnit.SECONDS);
            assertNotNull(joined);assertEquals(1,joined.path("data").path("players").size());
            JsonNode started=send(host,hostMessages,request(code).put("type","mp_start")).path("data");
            String card=started.path("currentQuestion").path("cards").get(0).path("id").asText();
            send(player,playerMessages,request(code).put("type","mp_select_card").put("cardId",card));
            JsonNode scored = send(player, playerMessages, request(code).put("type", "mp_answer").put("answer", true)).path("data");
            assertEquals(1, scored.path("teams").get(0).path("points").asInt());
            JsonNode ended = send(player, playerMessages, request(code).put("type", "mp_pass")).path("data");
            assertEquals("FINISHED",ended.path("phase").asText());
            assertPersistedScore(ended, game, owner, student);
        } finally {host.sendClose(1000,"done").join();player.sendClose(1000,"done").join();}
    }

    private void assertPersistedScore(JsonNode result, Game game, AppUser viewer, AppUser... players) {
        int endScore = result.path("teams").get(0).path("points").asInt();
        assertEquals(1, endScore);
        assertTrue(result.path("sessionId").isTextual(), result.toString());
        UUID session = UUID.fromString(result.path("sessionId").asText());
        QuarkusTransaction.requiringNew().run(() -> {
            assertEquals(game.id, em.createNativeQuery("select game_id from game_sessions where id=?1")
                    .setParameter(1, session).getSingleResult());
            assertEquals(endScore, ((Number) em.createNativeQuery("select score from teams where session_id=?1")
                    .setParameter(1, session).getSingleResult()).intValue());
            for (AppUser player : players) {
                assertEquals(endScore, ((Number) em.createNativeQuery(
                                "select score from session_participants where session_id=?1 and user_id=?2")
                        .setParameter(1, session).setParameter(2, player.id).getSingleResult()).intValue());
            }
        });
        for (AppUser player : players) {
            var play = statisticsPlay(viewer, player, session);
            assertEquals(endScore, play.score());
            assertEquals(game.id, play.gameId());
            assertEquals(game.gameType, play.type());
            assertEquals("MULTIPLAYER", play.mode());
        }
    }

    private StatisticsResource.Play statisticsPlay(AppUser viewer, AppUser player, UUID session) {
        var statistics = new StatisticsResource();
        statistics.auth = auth(viewer);
        statistics.users = users;
        statistics.em = em;
        return statistics.statistics(null).stream()
                .filter(row -> row.id().equals(player.id.toString()))
                .flatMap(row -> row.plays().stream())
                .filter(play -> play.sessionId().equals(session.toString()))
                .findFirst().orElseThrow();
    }

    @Test void closingAClueJamGuestSocketUpdatesTheOtherPlayers() throws Exception {
        AppUser owner = user(UserRole.TEACHER);
        Game game = game("JustOne", owner, 6);
        var hostMessages = new java.util.concurrent.LinkedBlockingQueue<JsonNode>();
        var host = websocket(hostMessages);
        var guests = new ArrayList<java.net.http.WebSocket>();
        try {
            send(host, hostMessages, mapper.createObjectNode().put("type", "bind_ticket").put("ticket", tickets.issue(owner)));
            String code = send(host, hostMessages, create(game, 2, false).put("type", "mp_create"))
                    .path("data").path("code").asText();
            for (int i = 0; i < 5; i++) {
                var messages = new java.util.concurrent.LinkedBlockingQueue<JsonNode>();
                var guest = websocket(messages);
                guests.add(guest);
                send(guest, messages, mapper.createObjectNode().put("type", "bind_ticket")
                        .put("ticket", tickets.issue(user(UserRole.STUDENT))));
                send(guest, messages, request(code).put("type", "mp_join"));
            }
            send(host, hostMessages, request(code).put("type", "mp_start"));
            guests.get(1).sendClose(1000, "test disconnect").join();
            JsonNode update = hostMessages.poll(5, java.util.concurrent.TimeUnit.SECONDS);
            assertNotNull(update, "Host did not receive a room update after the disconnect");
            assertEquals("room_state", update.path("type").asText(), update.toString());
            assertEquals("PLAYING", update.path("data").path("phase").asText());
            assertEquals(4, update.path("data").path("players").size());
        } finally {
            host.abort();
            guests.forEach(java.net.http.WebSocket::abort);
        }
    }

    private java.net.http.WebSocket websocket(java.util.concurrent.BlockingQueue<JsonNode> messages) {
        return java.net.http.HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(
                java.net.URI.create("ws://localhost:8081/user-socket"),new java.net.http.WebSocket.Listener(){
                    private final StringBuilder buffer=new StringBuilder();
                    @Override public void onOpen(java.net.http.WebSocket ws){ws.request(1);}
                    @Override public java.util.concurrent.CompletionStage<?> onText(java.net.http.WebSocket ws,CharSequence text,boolean last){
                        buffer.append(text);
                        if(last){try{messages.add(mapper.readTree(buffer.toString()));}catch(Exception e){throw new RuntimeException(e);}buffer.setLength(0);}
                        ws.request(1);return null;
                    }
                }).join();
    }
    private JsonNode send(java.net.http.WebSocket socket,java.util.concurrent.BlockingQueue<JsonNode> messages,ObjectNode request) throws Exception {
        String id=UUID.randomUUID().toString();request.put("requestId",id);
        socket.sendText(request.toString(),true).join();
        long until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        while(System.nanoTime()<until){
            JsonNode response=messages.poll(1,java.util.concurrent.TimeUnit.SECONDS);
            if(response!=null && id.equals(response.path("requestId").asText())){
                assertNotEquals("error",response.path("type").asText(),response.toString());return response;
            }
        }
        throw new AssertionError("WebSocket response timed out");
    }
}
