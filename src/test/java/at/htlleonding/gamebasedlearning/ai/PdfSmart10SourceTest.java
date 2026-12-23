package at.htlleonding.gamebasedlearning.ai;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class PdfSmart10SourceTest {
    @Test
    void checksAllExclusionsEvenBeyondPromptAndFormerEditorLimits() {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String question = "Welche Aussage ist die richtige?";
        var questions = new java.util.ArrayList<>(java.util.Collections.nCopies(101, "Vorhandene Frage"));
        questions.add(question + ".".repeat(2500));
        String statement = "Das Material enthält eine zentrale Aussage";
        var novelty = PdfNovelty.from(new PdfSmart10Service.Exclude(questions,
                List.of(statement + "!".repeat(450))));
        String prompt = novelty.addPromptContext("PDF", List.of(), 10_000);
        assertFalse(prompt.contains(question));
        assertTrue(prompt.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 2403);
        assertThrows(PdfSmart10Service.InvalidProposal.class,
                () -> novelty.validate(question, mapper.createArrayNode(), List.of()));
        var cards = mapper.createArrayNode();
        cards.addObject().put("statement", statement);
        assertThrows(PdfSmart10Service.InvalidProposal.class,
                () -> novelty.validate("Eine andere Frage", cards, List.of()));
        assertEquals(400, assertThrows(WebApplicationException.class, () -> PdfNovelty.from(
                new PdfSmart10Service.Exclude(List.of("ä".repeat(400_000)), List.of("ä".repeat(400_000)))))
                .getResponse().getStatus());
    }

    @Test
    void reusesOnlyOwnerTextAndRetriesExcludedQuestionAndStatements() throws Exception {
        var fixtures = new PdfSmart10Test();
        var service = fixtures.service();
        var eightTrue = List.of(true, true, true, true, false, false, true, true, true, true, false, false);
        var planCalls = new AtomicInteger();
        service.truthPlanner = () -> planCalls.getAndIncrement() == 0 ? PdfSmart10Test.fixtureTruthPlan() : eightTrue;
        var owner = UUID.randomUUID();
        var calls = new AtomicInteger();
        var exhausted = new java.util.concurrent.atomic.AtomicBoolean();
        var groups = new java.util.ArrayList<Integer>();
        var requested = new java.util.ArrayList<List<Integer>>();
        var choices = new java.util.ArrayList<List<List<Integer>>>();
        var seeds = new java.util.HashSet<Integer>();
        var prompts = new java.util.ArrayList<String>();
        ObjectNode proposal = (ObjectNode) fixtures.proposal();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            try {
                var request = fixtures.mapper.readTree(exchange.getRequestBody());
                int call = calls.incrementAndGet();
                var result = proposal.deepCopy();
                if (call > 1) {
                    var tuples = request.path("format").path("properties").path("cards").path("items");
                    int first = tuples.get(0).path("properties").path("position").path("const").asInt();
                    groups.add(first);
                    var positions = new java.util.ArrayList<Integer>();
                    tuples.forEach(tuple -> positions.add(tuple.path("properties").path("position").path("const").asInt()));
                    requested.add(positions);
                    if (call <= 5) for (var tuple : tuples) {
                        var fields = tuple.path("properties");
                        int position = fields.path("position").path("const").asInt();
                        assertEquals(eightTrue.get(position - 1), fields.path("answer").path("const").asBoolean());
                    }
                    var allowed = new java.util.ArrayList<List<Integer>>();
                    for (var tuple : tuples) {
                        var ids = new java.util.ArrayList<Integer>();
                        tuple.path("properties").path("sourceId").path("enum").forEach(id -> ids.add(id.asInt()));
                        allowed.add(ids);
                    }
                    choices.add(allowed);
                    var text = request.path("messages").get(1).path("content").asText();
                    var actual = java.util.regex.Pattern.compile("(?m)^\\[(\\d+)] ").matcher(text);
                    var offered = new java.util.HashSet<Integer>();
                    while (actual.find()) offered.add(Integer.valueOf(actual.group(1)));
                    var union = new java.util.HashSet<Integer>();
                    allowed.forEach(union::addAll);
                    assertEquals(union, offered);
                    assertTrue(allowed.stream().allMatch(ids -> !ids.isEmpty() && ids.size() <= 3));
                    seeds.add(request.path("options").path("seed").asInt());
                    String prompt = request.path("messages").get(1).path("content").asText();
                    prompts.add(prompt);
                    if (first == 1) result.put("question", "Welche weiteren Aussagen zum Material stimmen?");
                    else result.remove(List.of("title", "question"));
                    var cards = result.putArray("cards");
                    for (var tuple : tuples) {
                        var fields = tuple.path("properties");
                        int position = fields.path("position").path("const").asInt();
                        var card = (ObjectNode) proposal.path("cards").get(position - 1).deepCopy();
                        card.remove("source");
                        card.put("answer", fields.path("answer").path("const").asBoolean());
                        card.put("sourceId", fields.path("sourceId").path("enum").get(0).asInt());
                        if (exhausted.get() || call == 3 && position == 5)
                            card.put("statement", proposal.path("cards").get(0).path("statement").asText().toUpperCase(java.util.Locale.ROOT) + " !");
                        else card.put("statement", "Zusätzlicher eindeutig neuer Befund Nummer " + position);
                        cards.add(card);
                    }
                }
                var response = fixtures.mapper.createObjectNode().put("done", true).put("done_reason", "stop");
                response.putObject("message").put("content", result.toString());
                byte[] body = response.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } finally { exchange.close(); }
        });
        server.start();
        try {
            service.baseUrl = PdfSmart10ProgressTest.url(server);
            String pdf = Base64.getEncoder().encodeToString(fixtures.pdf());
            var initial = service.generateFromSource(new PdfSmart10Service.Input("test.pdf", pdf, null), null, owner);
            assertNotNull(initial.sourceId());
            var excluded = new PdfSmart10Service.Exclude(
                    List.of(proposal.path("question").asText().toUpperCase(java.util.Locale.ROOT) + "!"),
                    List.of(proposal.path("cards").get(0).path("statement").asText()));
            var reuse = new PdfSmart10Service.Input(null, null, null, initial.sourceId(), excluded);
            assertEquals(410, assertThrows(WebApplicationException.class,
                    () -> service.generateFromSource(reuse, null, UUID.randomUUID())).getResponse().getStatus());
            var followUp = service.generateFromSource(reuse, null, owner);
            assertEquals(initial.sourceId(), followUp.sourceId());
            assertEquals(initial.sha256(), followUp.sha256());
            assertEquals(initial.filename(), followUp.filename());
            assertEquals(12, followUp.proposal().path("cards").size());
            assertEquals(List.of(1, 5, 5, 9), groups);
            assertEquals(List.of(List.of(1, 2, 3, 4), List.of(5, 6, 7, 8), List.of(5), List.of(9, 10, 11, 12)), requested);
            assertEquals(4, seeds.size());
            assertNotEquals(choices.get(1).get(0), choices.get(2).get(0));
            assertTrue(choices.get(0).stream().flatMap(List::stream).distinct().count() > choices.get(0).getFirst().size());
            assertTrue(prompts.get(2).contains("Voriger Versuch ungültig"));
            assertTrue(prompts.get(2).contains("Zusätzlicher eindeutig neuer Befund Nummer 1"));
            assertTrue(prompts.get(2).contains(proposal.path("cards").get(0).path("statement").asText().toUpperCase(java.util.Locale.ROOT)));
            PdfSmart10Test.assertShuffledBrainCards(followUp.proposal().path("cards"));
            for (var card : followUp.proposal().path("cards")) {
                int originalPosition = Integer.parseInt(card.path("statement").asText()
                        .replace("Zusätzlicher eindeutig neuer Befund Nummer ", ""));
                assertEquals(eightTrue.get(originalPosition - 1), card.path("answer").asBoolean());
            }
            exhausted.set(true);
            assertEquals(502, assertThrows(WebApplicationException.class,
                    () -> service.generateFromSource(reuse, null, owner)).getResponse().getStatus());
            assertEquals(9, calls.get(), "Only four attempts for the failing group");
            service.deleteSource(initial.sourceId(), owner);
            assertEquals(410, assertThrows(WebApplicationException.class,
                    () -> service.generateFromSource(reuse, null, owner)).getResponse().getStatus());
            assertEquals(9, calls.get());
        } finally {
            service.close();
            server.stop(0);
        }
    }
}
