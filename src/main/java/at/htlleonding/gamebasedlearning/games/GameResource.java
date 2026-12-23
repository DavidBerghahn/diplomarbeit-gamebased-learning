package at.htlleonding.gamebasedlearning.games;

import at.htlleonding.gamebasedlearning.ai.PdfJobs;
import at.htlleonding.gamebasedlearning.auth.AuthProvider;
import at.htlleonding.gamebasedlearning.auth.AuthenticatedUser;
import at.htlleonding.gamebasedlearning.users.AppUser;
import at.htlleonding.gamebasedlearning.users.UserRole;
import at.htlleonding.gamebasedlearning.users.UserService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Path("/api/games")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class GameResource {
    @Inject
    GameRepository repository;

    @Inject
    AuthProvider authProvider;

    @Inject
    UserService userService;

    @Inject PublicGameView publicView;
    @Inject PdfJobs pdfJobs;

    @GET
    public List<com.fasterxml.jackson.databind.node.ObjectNode> findAll() {
        return repository.findAll().stream().filter(GameAccess::publicGame).map(publicView::of).toList();
    }

    @GET
    @Path("/grouped")
    public Map<String, Map<String, List<com.fasterxml.jackson.databind.node.ObjectNode>>> findAllGroupedLikeGamesJson() {
        Map<String, List<com.fasterxml.jackson.databind.node.ObjectNode>> games = findAll().stream()
                .collect(Collectors.groupingBy(
                        game -> game.path("spiel_typ").asText(),
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        return Map.of("spiele", games);
    }

    @GET
    @Path("/type/{gameType}")
    public List<com.fasterxml.jackson.databind.node.ObjectNode> findByType(@PathParam("gameType") String gameType) {
        return repository.findByType(gameType).stream().filter(GameAccess::publicGame)
                .map(publicView::of).toList();
    }

    @GET
    @Path("/{id}")
    public com.fasterxml.jackson.databind.node.ObjectNode findById(@Context HttpHeaders headers, @PathParam("id") String id) {
        Game game = repository.findById(id).orElseThrow(NotFoundException::new);
        GameAccess.read(game, GameAccess.publicGame(game) ? null : userService.getOrCreateFromIdentity(authProvider.currentUser(headers)));
        return publicView.of(game);
    }

    @POST
    public Response create(@Context HttpHeaders headers, Game game) {
        AppUser creator = requireTeacher(headers);
        validate(game);
        validateJobImport(game.aiDraftId, game.aiImportedJobIds);
        if (game.id == null || game.id.isBlank()) game.id = java.util.UUID.randomUUID().toString();
        game.teacher = creator.displayName;
        Game createdGame = repository.create(game, creator);
        bindDraft(creator, game.aiDraftId, createdGame.id, game.aiImportedJobIds);
        return Response
                .created(URI.create("/api/games/" + createdGame.id))
                .entity(createdGame)
                .build();
    }

    @PUT
    @Path("/{id}")
    public Game update(@Context HttpHeaders headers, @PathParam("id") String id, Game game) {
        AppUser user = requireTeacher(headers);
        Game current = repository.findById(id).orElseThrow(NotFoundException::new);
        GameAccess.write(current, user);
        if (game == null) throw new BadRequestException("Spieldaten fehlen.");
        validateJobImport(game.aiDraftId, game.aiImportedJobIds);
        game.gameType = current.gameType;
        game.teacher = current.teacher;
        game.creationDate = current.creationDate;
        game.playedRounds = current.playedRounds;
        Game saved;
        boolean modernType = "Smart10".equals(current.gameType) || "JustOne".equals(current.gameType);
        if (!modernType && game.metadataOnly) {
            validateMetadata(game);
            saved = repository.updateMetadata(id, game).orElseThrow(NotFoundException::new);
        } else {
            if (modernType) validate(game);
            saved = repository.update(id, game).orElseThrow(NotFoundException::new);
        }
        bindDraft(user, game.aiDraftId, saved.id, game.aiImportedJobIds);
        return saved;
    }

    private void bindDraft(AppUser owner, String draftId, String gameId, List<String> imports) {
        if (draftId != null) pdfJobs.bindDraft(owner.id, draftId, gameId, imports == null ? List.of() : imports);
    }

    private static void validateJobImport(String draftId, List<String> imports) {
        PdfJobs.validateDraftId(draftId);
        if (imports != null && !imports.isEmpty() && (draftId == null || imports.size() > PdfJobs.CAPACITY
                || imports.stream().anyMatch(id -> id == null || !id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))))
            throw new BadRequestException("Ungültige importierte PDF-Aufträge.");
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@Context HttpHeaders headers, @PathParam("id") String id) {
        AppUser user = requireTeacher(headers);
        GameAccess.write(repository.findById(id).orElseThrow(NotFoundException::new), user);
        if (!repository.delete(id)) {
            throw new NotFoundException();
        }
        return Response.noContent().build();
    }

    @GET
    @Path("/mine")
    public List<Game> mine(@Context HttpHeaders headers) {
        AppUser user = requireTeacher(headers);
        return repository.findAll().stream().filter(game -> GameAccess.owns(game, user)).toList();
    }

    @GET
    @Path("/manage")
    public List<Game> manageable(@Context HttpHeaders headers) {
        AppUser user = requireTeacher(headers);
        return repository.findAll().stream().filter(game -> GameAccess.canManage(game, user)).toList();
    }

    public record StatusRequest(String status) { }
    @GET
    @Path("/{id}/editor")
    public com.fasterxml.jackson.databind.node.ObjectNode editor(@Context HttpHeaders headers, @PathParam("id") String id) {
        AppUser user = requireTeacher(headers);
        Game game = repository.findById(id).orElseThrow(NotFoundException::new);
        GameAccess.write(game, user);
        return fullContent(game);
    }

    @GET
    @Path("/{id}/library")
    public com.fasterxml.jackson.databind.node.ObjectNode library(@Context HttpHeaders headers, @PathParam("id") String id) {
        AppUser user = requireTeacher(headers);
        Game game = repository.findById(id).orElseThrow(NotFoundException::new);
        GameAccess.read(game, user);
        com.fasterxml.jackson.databind.node.ObjectNode content = fullContent(game);
        com.fasterxml.jackson.databind.node.ObjectNode result = mapper.createObjectNode();
        result.set("spiel_typ", content.path("spiel_typ"));
        result.set("fragen", content.path("fragen"));
        return result;
    }

    private com.fasterxml.jackson.databind.node.ObjectNode fullContent(Game game) {
        com.fasterxml.jackson.databind.node.ObjectNode json = mapper.valueToTree(game);
        for (int i = 0; i < game.questions.size(); i++) {
            ((com.fasterxml.jackson.databind.node.ObjectNode) json.path("fragen").get(i))
                    .set("karten", mapper.valueToTree(game.questions.get(i).smart10Cards));
        }
        return json;
    }
    @Inject com.fasterxml.jackson.databind.ObjectMapper mapper;
    @jakarta.ws.rs.PATCH
    @Path("/{id}/status")
    @jakarta.transaction.Transactional
    public Game status(@Context HttpHeaders headers, @PathParam("id") String id, StatusRequest request) {
        AppUser user = requireTeacher(headers);
        Game game = repository.findById(id).orElseThrow(NotFoundException::new);
        GameAccess.write(game, user);
        if (request == null || request.status() == null || !List.of("PUBLIC", "PRIVATE", "DRAFT").contains(request.status()))
            throw new jakarta.ws.rs.BadRequestException("Ungültiger Status");
        jakarta.persistence.EntityManager em = Game.getEntityManager();
        em.find(Game.class, id).visibility = request.status();
        game.visibility = request.status();
        return game;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CopyRequest(String name, @JsonProperty("beschreibung") String description,
                              @JsonProperty("fach") String subject, @JsonProperty("status") String status,
                              List<String> tags, @JsonProperty("fragen") List<Question> questions) { }

    @POST
    @Path("/{id}/copy")
    @Consumes(MediaType.WILDCARD)
    public Game copy(@Context HttpHeaders headers, @PathParam("id") String id, InputStream payload) {
        AppUser user = requireTeacher(headers);
        Game source = repository.findById(id).orElseThrow(NotFoundException::new);
        GameAccess.read(source, user);
        Game copy = repository.copyDraft(source, UUID.randomUUID().toString(), user);
        JsonNode body = readCopyBody(payload);
        String draftId = null;
        List<String> imports = List.of();
        if (body != null && !body.isMissingNode() && !body.isNull()) {
            if (!body.isObject()) throw new BadRequestException("Ungültige Spieldaten für die Kopie.");
            if (body.hasNonNull("aiDraftId")) {
                if (!body.path("aiDraftId").isTextual()) throw new BadRequestException("Ungültige Entwurfs-ID.");
                draftId = body.path("aiDraftId").asText();

            }
            if (body.hasNonNull("aiImportedJobIds")) {
                JsonNode ids = body.path("aiImportedJobIds");
                if (!ids.isArray() || ids.size() > PdfJobs.CAPACITY)
                    throw new BadRequestException("Ungültige importierte PDF-Aufträge.");
                imports = new java.util.ArrayList<>();
                for (JsonNode jobId : ids) {
                    if (!jobId.isTextual()) throw new BadRequestException("Ungültige importierte PDF-Aufträge.");
                    imports.add(jobId.asText());
                }
            }
            validateJobImport(draftId, imports);
            if (!body.isEmpty()) {
                applyCopyRequest(copy, source, body);
                validate(copy);
            }
        }
        Game saved = repository.create(copy, user);
        bindDraft(user, draftId, saved.id, imports);
        return saved;
    }

    private JsonNode readCopyBody(InputStream payload) {
        if (payload == null) return null;
        try {
            return mapper.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(payload);
        } catch (IOException e) {
            throw new BadRequestException("Ungültige Spieldaten für die Kopie.", e);
        }
    }

    private void applyCopyRequest(Game copy, Game source, JsonNode body) {
        CopyRequest request;
        try {
            request = mapper.treeToValue(body, CopyRequest.class);
        } catch (JsonProcessingException e) {
            throw new BadRequestException("Ungültige Spieldaten für die Kopie.", e);
        }
        if (body.has("name")) copy.name = request.name();
        if (body.has("beschreibung")) copy.description = request.description();
        if (body.has("fach")) copy.subject = request.subject();
        if (body.has("status")) copy.visibility = request.status();
        if (body.has("tags")) copy.tags = request.tags();
        if (body.has("fragen")) {
            copy.questions = request.questions();
            if (copy.questions != null) prepareCopyQuestions(source, copy.questions);
        }
    }

    private void prepareCopyQuestions(Game source, List<Question> questions) {
        Map<Long, Question> originalQuestions = new HashMap<>();
        for (Question original : source.questions) originalQuestions.put(original.id, original);
        var usedIds = new HashSet<Long>();
        for (Question question : questions) {
            if (question == null) throw new BadRequestException("Fragetext fehlt");
            if (question.id != null) {
                Question original = originalQuestions.get(question.id);
                if (original == null || !usedIds.add(question.id))
                    throw new BadRequestException("Die Frage gehört nicht eindeutig zum Quellspiel.");
                if (question.smart10Cards == null) question.smart10Cards = original.smart10Cards;
                question.trueFalseCorrect = original.trueFalseCorrect;
                question.orderingItems = original.orderingItems;
                question.acceptedTextAnswers = original.acceptedTextAnswers;
                question.id = null;
            }
        }
    }

    private void validateMetadata(Game game) {
        if (game.name == null || game.name.isBlank() || game.name.length() > 160
                || game.visibility == null || !List.of("PUBLIC", "PRIVATE", "DRAFT").contains(game.visibility)
                || (game.description != null && game.description.length() > 2000)
                || (game.subject != null && game.subject.length() > 120))
            throw new BadRequestException("Ungültige Spielmetadaten.");
    }

    private void validate(Game game) {
        if (game == null || game.name == null || game.name.isBlank() || game.name.length() > 160
                || game.questions == null || game.questions.isEmpty()
                || game.visibility == null || !List.of("PUBLIC", "PRIVATE", "DRAFT").contains(game.visibility)
                || !List.of("Smart10", "JustOne").contains(game.gameType))
            throw new jakarta.ws.rs.BadRequestException("Titel, Spieltyp und Fragen sind erforderlich.");
        for (Question question : game.questions) {
            if ("Smart10".equals(game.gameType)) {
                if (question == null || question.text == null || question.text.isBlank())
                    throw new BadRequestException("Fragetext fehlt");
                Smart10Cards.validate(question);
            } else {
                if (!ClueJamWords.complete(question))
                    throw new BadRequestException("Clue Jam benötigt mindestens einen Begriff pro Karte.");
                question.text = question.text == null ? "" : question.text.strip();
            }
        }
    }

    private AppUser requireTeacher(HttpHeaders headers) {
        AuthenticatedUser identity = authProvider.currentUser(headers);
        AppUser user = userService.getOrCreateFromIdentity(identity);
        if (!user.active) {
            throw new ForbiddenException("Active account required");
        }
        if (user.role != UserRole.TEACHER && user.role != UserRole.ADMIN) {
            throw new ForbiddenException("Teacher or admin role required");
        }
        return user;
    }
}
