package at.htlleonding.gamebasedlearning.ai;

import at.htlleonding.gamebasedlearning.auth.*;
import at.htlleonding.gamebasedlearning.users.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.net.InetSocketAddress;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PdfSmart10Test {
    final ObjectMapper mapper=new ObjectMapper();
    byte[] pdf() throws Exception { return Files.readAllBytes(Path.of("output/pdf/smart10-unterrichtsbeispiel.pdf")); }
    PdfSmart10Service service() { var service=new PdfSmart10Service();service.mapper=mapper;service.enabled=true;
        service.truthPlanner = PdfSmart10Test::fixtureTruthPlan;
        service.model="test-local";service.timeout=5;return service; }
    JsonNode proposal() throws Exception { return mapper.readTree(Files.readString(Path.of("tools/ollama-smart10/examples/model-output.json"))).path("proposal"); }
    static List<Boolean> fixtureTruthPlan() {
        return java.util.stream.IntStream.rangeClosed(1, 12).mapToObj(i -> i % 2 == 1).toList();
    }

    static void assertShuffledBrainCards(JsonNode cards) {
        assertEquals(12, cards.size());
        int trueCount = 0;
        boolean alternating = true;
        for (int i = 0; i < cards.size(); i++) {
            JsonNode card = cards.get(i);
            assertEquals(i + 1, card.path("position").asInt());
            if (card.path("answer").asBoolean()) trueCount++;
            if (i > 0 && card.path("answer").asBoolean() == cards.get(i - 1).path("answer").asBoolean())
                alternating = false;
        }
        assertTrue(trueCount > 0 && trueCount < 12);
        assertFalse(alternating, "The displayed answers must not follow an alternating pattern");
    }

    @Test void extractsOnlySelectedPagesAndRejectsBadInputs() throws Exception {
        var pages=PdfSmart10Service.extract(pdf(),"2");
        assertEquals(Set.of(2),pages.keySet());assertFalse(pages.get(2).contains("x = 5"));
        assertEquals(Set.of(1, 2), PdfSmart10Service.extract(pdf(),null).keySet());
        for(String invalid:List.of("0","3","2-1","1-99999","1,,2","","  "))
            assertThrows(WebApplicationException.class,()->PdfSmart10Service.extract(pdf(),invalid));
        assertThrows(WebApplicationException.class,()->PdfSmart10Service.extract(new byte[]{1,2,3},"1"));
    }
    @Test void validatesActualProposalAndRejectsBadCitationsTypesAndDuplicates() throws Exception {
        var pages=PdfSmart10Service.extract(pdf(),"1-2");
        assertTrue(PdfSmart10Service.validate(proposal(),pages).isEmpty());
        for(String mutation:List.of("quote","page","boolean","duplicate","count")) {
            ObjectNode altered=(ObjectNode)proposal().deepCopy();var first=(ObjectNode)altered.path("cards").get(0);
            switch(mutation) {
                case "quote" -> ((ObjectNode)first.path("source")).put("quote","Dieses Zitat ist frei erfunden.");
                case "page" -> ((ObjectNode)first.path("source")).put("page",99);
                case "boolean" -> first.put("answer","true");
                case "duplicate" -> first.put("statement",altered.path("cards").get(1).path("statement").asText());
                case "count" -> ((com.fasterxml.jackson.databind.node.ArrayNode)altered.path("cards")).remove(0);
            }
            assertThrows(WebApplicationException.class,()->PdfSmart10Service.validate(altered,pages));
        }
    }
    @Test void localHttpContractUsesSchemaAndReturnsPreviewWithoutSaving() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var captured=new java.util.concurrent.atomic.AtomicReference<JsonNode>();
        JsonNode output=proposal();
        server.createContext("/api/chat",exchange->{
            captured.set(mapper.readTree(exchange.getRequestBody()));
            var raw=mapper.createObjectNode().put("done",true).put("done_reason","stop");
            raw.putObject("message").put("content",output.toString());
            byte[] data=mapper.writeValueAsBytes(raw);exchange.sendResponseHeaders(200,data.length);
            exchange.getResponseBody().write(data);exchange.close();
        });server.start();
        try {
            var service=service();service.baseUrl="http://127.0.0.1:"+server.getAddress().getPort();
            var result=service.generate(new PdfSmart10Service.Input("test.pdf",Base64.getEncoder().encodeToString(pdf()),null));
            assertShuffledBrainCards(result.proposal().path("cards"));
            assertEquals(64,result.sha256().length());
            for (var card : result.proposal().path("cards")) {
                var original = java.util.stream.StreamSupport.stream(output.path("cards").spliterator(), false)
                        .filter(candidate -> candidate.path("statement").equals(card.path("statement")))
                        .findFirst().orElseThrow();
                assertEquals(original.path("answer"), card.path("answer"));
                assertEquals(original.path("source"), card.path("source"));
                assertEquals(original.path("explanation"), card.path("explanation"));
            }
            assertFalse(captured.get().path("stream").asBoolean());
            assertEquals(12,captured.get().path("format").path("properties").path("cards").path("items").size());
            assertTrue(result.seconds()>0);
        } finally {server.stop(0);}
    }
    @Test void generatesVariablePlansAndAcceptsEightTrueFourFalse() throws Exception {
        Set<Integer> counts = new HashSet<>();
        for (int i = 0; i < 128; i++) {
            var plan = PdfSmart10Service.randomTruthPlan();
            assertEquals(12, plan.size());
            assertTrue(plan.contains(true) && plan.contains(false));
            counts.add((int) plan.stream().filter(Boolean::booleanValue).count());
        }
        assertTrue(counts.size() > 1);

        var pages = PdfSmart10Service.extract(pdf(), "1-2");
        var output = (ObjectNode) proposal().deepCopy();
        var cards = output.path("cards");
        ((ObjectNode) cards.get(1)).put("answer", true);
        ((ObjectNode) cards.get(3)).put("answer", true);
        PdfSmart10Service.validate(output, pages);
        var plan = new ArrayList<Boolean>();
        cards.forEach(card -> plan.add(card.path("answer").asBoolean()));
        var service = service();
        service.truthPlanner = () -> List.copyOf(plan);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            try {
                var request = mapper.readTree(exchange.getRequestBody());
                var tuples = request.path("format").path("properties").path("cards").path("items");
                for (int i = 0; i < 12; i++)
                    assertEquals(plan.get(i), tuples.get(i).path("properties").path("answer").path("const").asBoolean());
                var raw = mapper.createObjectNode().put("done", true);
                raw.putObject("message").put("content", output.toString());
                byte[] body = mapper.writeValueAsBytes(raw);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } finally { exchange.close(); }
        });
        server.start();
        try {
            service.baseUrl = PdfSmart10ProgressTest.url(server);
            var result = service.generate(new PdfSmart10Service.Input("test.pdf", Base64.getEncoder().encodeToString(pdf()), null));
            assertEquals(8, java.util.stream.StreamSupport.stream(result.proposal().path("cards").spliterator(), false)
                    .filter(card -> card.path("answer").asBoolean()).count());
            assertShuffledBrainCards(result.proposal().path("cards"));
            cards.forEach(card -> ((ObjectNode) card).put("answer", true));
            assertThrows(WebApplicationException.class, () -> PdfSmart10Service.validate(output, pages));
        } finally { server.stop(0); service.close(); }
    }

    @Test void disabledAndInvalidUploadsAreRejectedBeforeNetwork() {
        var service=service();service.enabled=false;
        assertEquals(503,assertThrows(WebApplicationException.class,()->service.generate(null)).getResponse().getStatus());
        service.enabled=true;
        assertEquals(400,assertThrows(WebApplicationException.class,()->service.generate(new PdfSmart10Service.Input("wrong.txt","abc","1"))).getResponse().getStatus());
        assertEquals(400,assertThrows(WebApplicationException.class,()->service.generate(new PdfSmart10Service.Input("test.pdf","%%%","1"))).getResponse().getStatus());
    }
    @Test void onlyActiveTeachersAndAdminsReachGenerator() {
        var user=new AppUser();user.active=true;
        var resource=new PdfSmart10Resource();
        resource.auth=new AuthProvider(){ @Override public AuthenticatedUser currentUser(HttpHeaders headers){return null;} };
        resource.users=new UserService(){ @Override public AppUser getOrCreateFromIdentity(AuthenticatedUser identity){return user;} };
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        resource.generator=new PdfSmart10Service(){ @Override public Result generate(Input input){calls.incrementAndGet();return null;} };
        user.role=UserRole.STUDENT;
        assertThrows(WebApplicationException.class,()->resource.generate(null,null));assertEquals(0,calls.get());
        user.role=UserRole.TEACHER;resource.generate(null,null);
        user.role=UserRole.ADMIN;resource.generate(null,null);assertEquals(2,calls.get());
        user.active=false;assertThrows(WebApplicationException.class,()->resource.generate(null,null));assertEquals(2,calls.get());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="ollama.test.live",matches="true")
    void realOllamaGeneratesFromPdfThroughBackendService() throws Exception {
        var service=service();service.truthPlanner=PdfSmart10Service::randomTruthPlan;service.model="qwen3.5:4b-q4_K_M";service.baseUrl="http://127.0.0.1:11434";service.timeout=600;
        service.numThread=Integer.getInteger("ollama.test.threads",0);
        var result=service.generate(new PdfSmart10Service.Input("smart10-unterrichtsbeispiel.pdf",Base64.getEncoder().encodeToString(pdf()),"1-2"));
        assertEquals(12,result.proposal().path("cards").size());
        Path output=Path.of(".local-data/browser-ollama-backend-result.json");Files.createDirectories(output.getParent());
        mapper.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),result);
    }
}
