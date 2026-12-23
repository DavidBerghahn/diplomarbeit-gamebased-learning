package at.htlleonding.gamebasedlearning.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import jakarta.ws.rs.WebApplicationException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class PdfSmart10BatchTest {
    private static final String QUESTION = "Welche Aussagen zum ausgewählten PDF-Lernstoff treffen zu?";
    private static final Pattern FACT = Pattern.compile("Fakt [A-Z][0-9]{3} beschreibt einen Testablauf\\.");
    private static final Pattern PASSAGE = Pattern.compile("^\\[(\\d+)] (.+)$", Pattern.MULTILINE);
    private final PdfSmart10Test fixtures = new PdfSmart10Test();
    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();

    @Test
    void retriesOnlyInvalidBatchAndKeepsProgressMonotone() throws Exception {
        var events = new ArrayList<PdfSmart10Service.Progress>();
        var service = fixtures.service();
        service.numThread = 4;
        var server = server(false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            var result = service.generate(input(3, 52), events::add);
            assertEquals(QUESTION, result.proposal().path("question").asText());
            var cards = result.proposal().path("cards");
            PdfSmart10Test.assertShuffledBrainCards(cards);
            for (JsonNode card : cards) {
                int originalPosition = Integer.parseInt(card.path("statement").asText()
                        .replace("Eindeutige Aussage Nummer ", ""));
                assertEquals(originalPosition % 2 == 1, card.path("answer").asBoolean());
                assertFalse(card.has("sourceId"));
                var request = requests.get(originalPosition <= 4 ? 0 : originalPosition <= 8 ? 2 : 3);
                String prompt = prompt(request);
                var passage = PASSAGE.matcher(prompt);
                assertTrue(passage.find());
                assertEquals(pageAt(prompt, passage.start()), card.path("source").path("page").asInt());
                assertEquals(passage.group(2), card.path("source").path("quote").asText());
            }
            assertEquals(4, requests.size());
            assertEquals(sourceIds(requests.get(1)), sourceIds(requests.get(2)));
            assertNotEquals(sourceIds(requests.get(0)).get(0), sourceIds(requests.get(1)).get(0));
            assertTrue(prompt(requests.get(1)).contains("=== PDF-SEITE 1 ==="));
            assertFalse(prompt(requests.get(1)).contains("Fakt A000 beschreibt"));
            assertEquals(List.of(1, 5, 5, 9), requests.stream().map(r -> positions(r).get(0)
                    .path("properties").path("position").path("const").asInt()).toList());
            assertTrue(requests.stream().allMatch(r -> positions(r).size() == 4));
            assertTrue(requests.stream().allMatch(r -> r.path("options").path("num_thread").asInt() == 4));
            assertTrue(requests.stream().allMatch(r -> prompt(r).contains(QUESTION)));
            assertEquals(1, events.stream().filter(p -> p.stage().equals("PREPARING")).count());
            for (int i = 1; i < events.size(); i++) assertTrue(events.get(i).cards() >= events.get(i - 1).cards());
            assertTrue(events.stream().anyMatch(p -> Integer.valueOf(2).equals(p.batch())
                    && Integer.valueOf(3).equals(p.batches()) && p.cards() == 8));
            int retryIndex = java.util.stream.IntStream.range(0, events.size())
                    .filter(i -> Boolean.TRUE.equals(events.get(i).retry())).findFirst().orElseThrow();
            var retry = events.get(retryIndex);
            assertEquals(2, retry.batch());
            assertEquals(8, retry.cards());
            assertEquals(events.get(retryIndex - 1).cards(), retry.cards());
            assertTrue(fixtures.mapper.valueToTree(retry).path("retry").asBoolean());
            assertTrue(events.stream().filter(p -> Integer.valueOf(3).equals(p.batch())).allMatch(p -> p.retry() == null));
            assertFalse(fixtures.mapper.valueToTree(events.getFirst()).has("retry"));
            assertEquals(new PdfSmart10Service.Progress("VALIDATING", 12), events.getLast());
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void comparesSingleAndExactlyThreeBatchesWithSameInput() throws Exception {
        var service = fixtures.service();
        var server = server(false, false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            var input = input(3, 23);
            var single = service.generate(input, null, PdfSmart10Service.BenchmarkMode.SINGLE);
            assertEquals(1, requests.size());
            assertEquals(12, positions(requests.getFirst()).size());
            requests.clear();
            var three = service.generate(input, null, PdfSmart10Service.BenchmarkMode.THREE);
            assertEquals(single.sha256(), three.sha256());
            assertEquals(12, three.proposal().path("cards").size());
            assertEquals(List.of(4, 4, 4), requests.stream().map(r -> positions(r).size()).toList());
            requests.clear();
            var error = assertThrows(WebApplicationException.class,
                    () -> service.generate(input(3, 52), null, PdfSmart10Service.BenchmarkMode.SINGLE));
            assertEquals(400, error.getResponse().getStatus());
            assertTrue(requests.isEmpty());
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void rejectsRepeatedSourceIdFromAnotherBatch() throws Exception {
        var service = fixtures.service();
        var server = server(true);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            var error = assertThrows(WebApplicationException.class, () -> service.generate(input(3, 52)));
            assertEquals(502, error.getResponse().getStatus());
            assertEquals(3, requests.size());
            assertFalse(requests.getFirst().path("options").has("num_thread"));
            assertFalse(requests.getFirst().path("stream").asBoolean());
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void rejectsExcessTextAndDocumentPagesBeforeOllama() throws Exception {
        var service = fixtures.service();
        var server = server(false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            for (var input : List.of(input(201, 1, 200, "201"), input(8, 64))) {
                assertEquals(400, assertThrows(WebApplicationException.class,
                        () -> service.generate(input)).getResponse().getStatus());
            }
            assertTrue(requests.isEmpty());

        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void accepts200PhysicalPagesAndReportsSkippedPagesWithoutRenumberingSources() throws Exception {
        var service = fixtures.service();
        var server = server(false, false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            String selection = java.util.stream.IntStream.rangeClosed(1, 200)
                    .mapToObj(Integer::toString).collect(java.util.stream.Collectors.joining(","));
            var result = service.generate(input(200, 12, 199, selection));
            assertEquals(1, requests.size());
            assertTrue(result.warnings().getFirst().contains("1, 2, 3,"));
            assertTrue(result.warnings().getFirst().endsWith("198, 199."));
            for (var card : result.proposal().path("cards"))
                assertEquals(200, card.path("source").path("page").asInt());
            assertEquals(400, assertThrows(WebApplicationException.class,
                    () -> service.generate(input(200, 12, 199, "1-199"))).getResponse().getStatus());
            assertEquals(1, requests.size());
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void keepsTinyFinalSuffixWithItsPageInsteadOfCreatingAnExtraBatch() {
        var pages = new java.util.LinkedHashMap<Integer, String>();
        int pageTextBudget = 4096 - "=== PDF-SEITE 1 ===\n\n\n".length();
        pages.put(1, "x".repeat(pageTextBudget));
        String lastPage = "y".repeat(pageTextBudget - 1) + " Rest";
        pages.put(2, lastPage);

        var batches = PdfSmart10Service.planBatches(pages);
        assertEquals(2, batches.size());
        assertEquals(lastPage, batches.getLast().pages().get(2));
        assertEquals(List.of(6, 6), batches.stream().map(PdfSmart10Service.Batch::size).toList());
    }

    @Test
    void annotatesNearLimitWithinSixRequests() throws Exception {
        var service = fixtures.service();
        var server = server(false, false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            var result = service.generate(input(8, 63));
            assertEquals(12, result.proposal().path("cards").size());
            assertEquals(6, requests.size());
            assertTrue(requests.stream().allMatch(r -> positions(r).size() == 2));
            assertTrue(requests.stream().allMatch(r ->
                    r.path("messages").get(0).path("content").asText().getBytes(StandardCharsets.UTF_8).length
                            + prompt(r).getBytes(StandardCharsets.UTF_8).length + 4096 + 512 <= 16384));
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void clueJamUsesPhysicalSourcesAndSixBatchesForLongPdf() throws Exception {
        var service = fixtures.service();
        var server = server(false, false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            var upload = input(8, 63);
            var events = new ArrayList<PdfSmart10Service.Progress>();
            var result = service.generateClueJam(new PdfSmart10Service.Input(upload.filename(),
                    upload.pdfBase64(), null), events::add);
            assertEquals("CLUE_JAM", result.proposal().path("kind").asText());
            assertEquals("Clue Jam zum PDF-Lernstoff", result.proposal().path("title").asText());
            assertEquals("Begriffe aus dem PDF-Lernstoff", result.proposal().path("question").asText());
            for (var request : requests) {
                var fields = request.path("format").path("properties");
                assertFalse(fields.has("title"));
                assertFalse(fields.has("question"));
                assertTrue(prompt(request).contains("Begriffe aus dem PDF-Lernstoff"));
            }
            assertEquals(6, requests.size());
            var cards = result.proposal().path("cards");
            assertEquals(6, cards.size());
            var words = new java.util.HashSet<String>();
            for (int i = 0; i < cards.size(); i++) {
                var card = cards.get(i);
                assertEquals(3, card.size());
                assertEquals(i + 1, card.path("position").asInt());
                assertTrue(words.add(card.path("word").asText()));
                assertTrue(card.path("source").path("quote").asText().contains(card.path("word").asText()));
                assertTrue(prompt(requests.get(i)).contains("=== PDF-SEITE " + card.path("source").path("page").asInt() + " ==="));
            }
            assertEquals(new PdfSmart10Service.Progress("VALIDATING", 6), events.getLast());
            requests.clear();
            var shortUpload = input(3, 10, 0, "2");
            var shortResult = service.generateClueJam(shortUpload, null);
            assertEquals(1, requests.size());
            assertEquals("Testwissen", shortResult.proposal().path("title").asText());
            assertEquals(QUESTION, shortResult.proposal().path("question").asText());
            for (var card : shortResult.proposal().path("cards"))
                assertEquals(2, card.path("source").path("page").asInt());
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void reservesSharedWordsForTheBatchWithoutAlternatives() {
        var all = new java.util.LinkedHashSet<>(List.of("Router", "Switch", "Firewall", "Server", "Client", "Gateway"));
        var shared = new java.util.LinkedHashSet<>(List.of("router", "Switch", "Firewall"));
        assertEquals(java.util.Map.of("server", 0, "client", 0, "gateway", 0,
                        "router", 1, "switch", 1, "firewall", 1),
                PdfSmart10Service.reserveClueWords(List.of(all, shared), List.of(3, 3)));
        assertEquals(java.util.Map.of("router", 0, "switch", 0, "firewall", 0),
                PdfSmart10Service.reserveClueWords(List.of(all), List.of(3)));
    }

    @Test
    void retriesClueJamWordOutsideTheOfferedEnum() throws Exception {
        var service = fixtures.service();
        var server = server(false, true);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            var result = service.generateClueJam(input(2, 10, 0, "2"), null);
            assertEquals(2, requests.size());
            var firstChoice = positions(requests.getFirst()).get(0).path("properties").path("word").path("enum").get(0);
            assertEquals(firstChoice, result.proposal().path("cards").get(0).path("word"));
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void longBrain12FollowUpUsesOneNewHeadingAndAcceptedStatements() throws Exception {
        var service = fixtures.service();
        var server = server(false, false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        var owner = java.util.UUID.randomUUID();
        try {
            var initial = service.generateFromSource(input(3, 52), null, owner);
            requests.clear();
            var exclude = new PdfSmart10Service.Exclude(List.of(initial.proposal().path("question").asText()), List.of());
            var followUp = service.generateFromSource(
                    new PdfSmart10Service.Input(null, null, null, initial.sourceId(), exclude), null, owner);
            assertEquals(3, requests.size());
            assertEquals("Welche anderen Fakten stehen im Material?", followUp.proposal().path("question").asText());
            assertTrue(requests.getFirst().path("format").path("properties").has("question"));
            assertTrue(requests.subList(1, 3).stream().allMatch(request ->
                    !request.path("format").path("properties").has("question")
                            && prompt(request).contains("Welche anderen Fakten stehen im Material?")
                            && prompt(request).contains("Eindeutige Aussage Nummer 1")));
        } finally {
            server.stop(0);
            service.close();
        }
    }

    @Test
    void clueJamFollowUpExcludesBegriffeAndTheme() throws Exception {
        var service = fixtures.service();
        var server = server(false, false);
        service.baseUrl = PdfSmart10ProgressTest.url(server);
        try {
            var upload = input(2, 20, 0, "2");
            var first = service.generateClueJam(upload, null);
            var words = first.proposal().path("cards").findValuesAsText("word");
            var previous = new PdfSmart10Service.Exclude(
                    java.util.List.of(first.proposal().path("question").asText()), words);
            var prepared = service.prepare(upload, null);
            var next = service.runJob(new PdfSmart10Service.Prepared(prepared.source(), null,
                    PdfNovelty.from(previous)), null, true, java.util.UUID.randomUUID());
            assertNotEquals(first.proposal().path("question"), next.proposal().path("question"));
            assertTrue(java.util.Collections.disjoint(words, next.proposal().path("cards").findValuesAsText("word")));
        } finally {
            server.stop(0);
            service.close();
        }
    }

    private HttpServer server(boolean alwaysInvalid) throws Exception {
        return server(alwaysInvalid, true);
    }

    HttpServer server(boolean alwaysInvalid, boolean injectInvalid) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            try {
                var request = fixtures.mapper.readTree(exchange.getRequestBody());
                requests.add(request);
                int attempt = requests.size();
                var result = fixtures.mapper.createObjectNode();
                if (request.path("format").path("properties").has("question"))
                    result.put("title", "Testwissen").put("question",
                            prompt(request).contains("- Frage: ") ? "Welche anderen Fakten stehen im Material?" : QUESTION);
                var cards = result.putArray("cards");
                String prompt = prompt(request);
                var facts = FACT.matcher(prompt);
                for (JsonNode spec : positions(request)) {
                    var fields = spec.path("properties");
                    int position = fields.path("position").path("const").asInt();
                    ObjectNode card = cards.addObject().put("position", position)
                            .put("answer", fields.path("answer").path("const").asBoolean())
                            .put("statement", "Eindeutige Aussage Nummer " + position)
                            .put("explanation", "Diese Aussage wird mit dem Testfakt geprueft.");
                    boolean invalid = injectInvalid && position == 5 && (attempt == 2 || alwaysInvalid);
                    if (fields.has("word")) {
                        int first = positions(request).get(0).path("properties").path("position").path("const").asInt();
                        card.remove(List.of("answer", "statement", "explanation"));
                        assertFalse(fields.has("sourceId"));
                        card.put("word", injectInvalid && attempt == 1 && position == 1
                                ? "NichtImPDF" : fields.path("word").path("enum").get(position - first).asText());
                    } else if (fields.has("sourceId")) {
                        var passage = PASSAGE.matcher(prompt);
                        if (!passage.find()) throw new IllegalStateException("Fehlende Quellenstellen");
                        int id = fields.path("sourceId").path("enum").get(0).asInt();
                        if (!prompt.contains("[" + id + "] "))
                            throw new IllegalStateException("Quellen-ID fehlt im Prompt");
                        // The first ID from another batch must not resolve even on the same page.
                        card.put("sourceId", invalid ? sourceIds(requests.getFirst()).get(0).asInt() : id);
                    } else {
                        if (!facts.find()) throw new IllegalStateException("Fehlender Testfakt");
                        card.putObject("source").put("page", pageAt(prompt, facts.start())).put("quote", facts.group());
                    }
                }
                var response = fixtures.mapper.createObjectNode().put("done", true).put("done_reason", "stop");
                response.putObject("message").put("content", result.toString());
                String wireResponse = response.toString() + (request.path("stream").asBoolean() ? "\n" : "");
                byte[] body = wireResponse.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } finally {
                exchange.close();
            }
        });
        server.start();
        return server;
    }

    private static int pageAt(String prompt, int offset) {
        int start = prompt.lastIndexOf("=== PDF-SEITE ", offset) + "=== PDF-SEITE ".length();
        return Integer.parseInt(prompt.substring(start, prompt.indexOf(' ', start)));
    }

    private static JsonNode sourceIds(JsonNode request) {
        return positions(request).get(0).path("properties").path("sourceId").path("enum");
    }

    private static JsonNode positions(JsonNode request) {
        return request.path("format").path("properties").path("cards").path("items");
    }

    private static String prompt(JsonNode request) {
        return request.path("messages").get(1).path("content").asText();
    }

    private static PdfSmart10Service.Input input(int pages, int lines) throws Exception {
        return input(pages, lines, 0, "1-" + pages);
    }

    static PdfSmart10Service.Input input(int pages, int lines, int blankPages, String selection) throws Exception {
        try (var document = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (int page = 0; page < pages; page++) {
                var physical = new PDPage();
                document.addPage(physical);
                if (page < blankPages) continue;
                try (var content = new PDPageContentStream(document, physical)) {
                    content.beginText();
                    content.setFont(font, 8);
                    content.setLeading(8);
                    content.newLineAtOffset(25, 760);
                    int pageLines = pages == 3 && lines == 52 ? lines + (page == 0 ? 12 : -6) : lines;
                    for (int line = 0; line < pageLines; line++) {
                        content.showText(String.format(java.util.Locale.ROOT,
                                "Fakt %c%03d beschreibt einen Testablauf. Weitere Details stehen im Text.",
                                'A' + page % 26, line));
                        content.newLine();
                    }
                    content.endText();
                }
            }
            document.save(bytes);
            return new PdfSmart10Service.Input("mehrseitig.pdf", Base64.getEncoder().encodeToString(bytes.toByteArray()),
                    selection);
        }
    }
}
