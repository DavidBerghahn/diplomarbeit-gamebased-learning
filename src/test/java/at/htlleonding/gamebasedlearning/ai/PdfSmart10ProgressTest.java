package at.htlleonding.gamebasedlearning.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class PdfSmart10ProgressTest {
    final PdfSmart10Test fixtures=new PdfSmart10Test();
    final com.fasterxml.jackson.databind.ObjectMapper mapper=fixtures.mapper;
    PdfSmart10Service service() {return fixtures.service();}
    JsonNode proposal() throws Exception {return fixtures.proposal();}
    byte[] pdf() throws Exception {return fixtures.pdf();}
    @Test void countsOnlyClosedTopLevelCardsAndIgnoresBracesInsideText() {
        var service=service();
        assertEquals(0,service.completedCards("{\"cards\":[{\"statement\":\"A } \\\" quote\""));
        assertEquals(1,service.completedCards("{\"cards\":[{\"source\":{\"page\":1},\"statement\":\"}\\\"\"},{\"position\":"));
        assertEquals(0,service.completedCards("{\"other\":{\"cards\":[{}]}}"));
        assertEquals(12,service.completedCards("{\"cards\":["+String.join(",",Collections.nCopies(14,"{}"))+"]}"));
    }

    @Test void streamsActualCountsAndValidatesBeforeReturning() throws Exception {
        var service=service();
        var stages=new ArrayList<PdfSmart10Service.Progress>();
        var server=server(proposal().toString(),false,false);
        try {
            service.baseUrl=url(server);
            var result=service.generate(input(),stages::add);
            assertEquals(12,result.proposal().path("cards").size());
            assertEquals("EXTRACTING",stages.getFirst().stage());
            assertEquals("PREPARING",stages.get(1).stage());
            assertTrue(stages.contains(new PdfSmart10Service.Progress("GENERATING",5)));
            assertEquals(new PdfSmart10Service.Progress("VALIDATING",12),stages.getLast());
        } finally {server.stop(0);service.close();}
    }

    @Test void incompleteAndInvalidStreamsFailAndReleaseTheSlot() throws Exception {
        for(boolean invalidCitation:List.of(false,true)) {
            ObjectNode proposal=(ObjectNode)proposal();
            if(invalidCitation) ((ObjectNode)proposal.path("cards").get(0).path("source")).put("quote","Dies ist eine frei erfundene Quellenangabe.");
            var server=server(proposal.toString(),!invalidCitation,false);
            var service=service();service.baseUrl=url(server);
            try {
                for(int attempt=0;attempt<2;attempt++) {
                    var error=assertThrows(WebApplicationException.class,()->service.generate(input(),p -> {}));
                    assertEquals(502,error.getResponse().getStatus());
                }
            } finally {server.stop(0);service.close();}
        }
    }

    @Test void stalledResponseTimesOutAndReleasesTheSlot() throws Exception {
        var server=server("",false,true);
        var service=service();service.baseUrl=url(server);service.timeout=1;
        try {
            var error=assertThrows(WebApplicationException.class,()->service.generate(input(),p -> {}));
            assertEquals(504,error.getResponse().getStatus());
            // A second call reaches the deadline rather than a leaked busy slot.
            error=assertThrows(WebApplicationException.class,()->service.generate(input(),p -> {}));
            assertEquals(504,error.getResponse().getStatus());
        } finally {server.stop(0);service.close();}
    }

    @Test void synchronousAndStreamingRequestsShareTheBusySlot() throws Exception {
        var service=service();
        var server=server(proposal().toString(),false,false);service.baseUrl=url(server);
        try {
            service.generate(input(),progress -> {
                if(progress.stage().equals("EXTRACTING")) {
                    var error=assertThrows(WebApplicationException.class,()->service.generate(input()));
                    assertEquals(429,error.getResponse().getStatus());
                }
            });
        } finally {server.stop(0);service.close();}
    }

    PdfSmart10Service.Input input() throws Exception {
        return new PdfSmart10Service.Input("test.pdf",Base64.getEncoder().encodeToString(pdf()),"1-2");
    }
    static String url(HttpServer server) {return "http://127.0.0.1:"+server.getAddress().getPort();}

    HttpServer server(String output,boolean incomplete,boolean stall) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        // Virtual threads keep an intentionally stalled fixture from blocking subsequent requests.
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/api/chat",exchange -> {
            try {
                JsonNode request=mapper.readTree(exchange.getRequestBody());
                assertTrue(request.path("stream").asBoolean());
                exchange.getResponseHeaders().set("Content-Type","application/x-ndjson");
                exchange.sendResponseHeaders(200,0);
                if(stall) {Thread.sleep(3000);return;}
                // One character at a time also splits escaped quotes and nested source objects.
                for(int i=0;i<output.length();i++) {
                    var chunk=mapper.createObjectNode().put("done",false);
                    chunk.putObject("message").put("content",output.substring(i,i+1));
                    exchange.getResponseBody().write((chunk+"\n").getBytes(StandardCharsets.UTF_8));
                }
                if(!incomplete) exchange.getResponseBody().write("{\"done\":true,\"done_reason\":\"stop\"}\n".getBytes(StandardCharsets.UTF_8));
            } catch(InterruptedException error) {Thread.currentThread().interrupt();}
            finally {exchange.close();}
        });
        server.start();return server;
    }
}
