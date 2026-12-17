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
        var owner = UUID.randomUUID();
        var calls = new AtomicInteger();
        ObjectNode proposal = (ObjectNode) fixtures.proposal();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            try {
                var request = fixtures.mapper.readTree(exchange.getRequestBody());
                int call = calls.incrementAndGet();
                var result = proposal.deepCopy();
                if (call > 1 && call != 2) result.put("question", "Welche weiteren Aussagen zum Material stimmen?");
                if (call == 3 || call == 4) {
                    var first = (ObjectNode) result.path("cards").get(0);
                    first.put("statement", first.path("statement").asText().toUpperCase(java.util.Locale.ROOT) + " !");
                }
                if (call >= 6) {
                    // Append distinct, meaningful tokens to each existing card for the stub response.
                    for (var card : result.path("cards")) {
                        var obj = (ObjectNode) card;
                        obj.put("statement", obj.path("statement").asText() + " Zusätzlicher Befund " + obj.path("position").asInt());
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
            assertEquals(502, assertThrows(WebApplicationException.class,
                    () -> service.generateFromSource(reuse, null, owner)).getResponse().getStatus());
            assertEquals(502, assertThrows(WebApplicationException.class,
                    () -> service.generateFromSource(reuse, null, owner)).getResponse().getStatus());
            assertEquals(5, calls.get());
            var followUp = service.generateFromSource(reuse, null, owner);
            assertEquals(initial.sourceId(), followUp.sourceId());
            assertEquals(initial.sha256(), followUp.sha256());
            assertEquals(initial.filename(), followUp.filename());
            assertEquals(12, followUp.proposal().path("cards").size());
            service.deleteSource(initial.sourceId(), owner);
            assertEquals(410, assertThrows(WebApplicationException.class,
                    () -> service.generateFromSource(reuse, null, owner)).getResponse().getStatus());
            assertEquals(6, calls.get());
        } finally {
            service.close();
            server.stop(0);
        }
    }
}
