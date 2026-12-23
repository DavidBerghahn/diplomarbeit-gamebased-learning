package at.htlleonding.gamebasedlearning.ai;

import at.htlleonding.gamebasedlearning.auth.*;
import at.htlleonding.gamebasedlearning.users.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.quarkus.arc.ClientProxy;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.common.http.TestHTTPResource;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.core.HttpHeaders;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class PdfSmart10StreamHttpTest {
    @Inject PdfSmart10Service generator;
    @Inject ObjectMapper mapper;
    @TestHTTPResource URI root;

    @Test void idleStreamSendsHeartbeatAndDisconnectInterruptsTheWorker() throws Exception {
        var user=new AppUser();user.active=true;user.role=UserRole.ADMIN;
        QuarkusMock.installMockForType(new AuthProvider() {
            @Override public AuthenticatedUser currentUser(HttpHeaders headers) {
                return new AuthenticatedUser("stream-cancel-test","test","Test",null,UserRole.ADMIN);
            }
        },AuthProvider.class);
        QuarkusMock.installMockForType(new UserService() {
            @Override public AppUser getOrCreateFromIdentity(AuthenticatedUser identity) {return user;}
        },UserService.class);
        var interrupted=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        QuarkusMock.installMockForType(new PdfSmart10Service() {
            @Override Result generateFromSource(Input input,java.util.function.Consumer<Progress> progress, java.util.UUID owner) {
                progress.accept(new Progress("PREPARING",0));
                try {release.await(30,TimeUnit.SECONDS);}
                catch(InterruptedException error) {interrupted.countDown();Thread.currentThread().interrupt();}
                return null;
            }
        },PdfSmart10Service.class);
        try {
            var request=HttpRequest.newBuilder(root.resolve("/api/ai/smart10/stream"))
                    .header("Content-Type","application/json").header("Accept","text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString("{}")).build();
            var response=HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.ofInputStream());
            try(var reader=new BufferedReader(new InputStreamReader(response.body(),StandardCharsets.UTF_8))) {
                var events = CompletableFuture.supplyAsync(() -> {
                    try {
                        var types = new java.util.ArrayList<String>();
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (!line.startsWith("data:")) continue;
                            String type = mapper.readTree(line.substring(5).trim()).path("type").asText();
                            types.add(type);
                            if ("heartbeat".equals(type)) break;
                        }
                        return types;
                    } catch (IOException error) {
                        throw new CompletionException(error);
                    }
                });
                assertEquals(java.util.List.of("progress", "heartbeat"), events.get(20, TimeUnit.SECONDS));
            }
            assertTrue(interrupted.await(5,TimeUnit.SECONDS),"Closing the browser stream must interrupt its worker");
        } finally {release.countDown();}
    }

    @Test void jsonBodyLimitAllowsTenMiBPdfEncodingAndRejectsOversizeTransport() throws Exception {
        var user = new AppUser();
        user.active = true;
        user.role = UserRole.TEACHER;
        QuarkusMock.installMockForType(new AuthProvider() {
            @Override public AuthenticatedUser currentUser(HttpHeaders headers) {
                return new AuthenticatedUser("upload-test", "test", "Test", null, UserRole.TEACHER);
            }
        }, AuthProvider.class);
        QuarkusMock.installMockForType(new UserService() {
            @Override public AppUser getOrCreateFromIdentity(AuthenticatedUser identity) { return user; }
        }, UserService.class);
        int limit = 10 * 1024 * 1024;
        String encodedAtLimit = Base64.getEncoder().encodeToString(new byte[limit]);
        String encodedOverLimit = Base64.getEncoder().encodeToString(new byte[limit + 1]);
        assertEquals(encodedAtLimit.length(), encodedOverLimit.length());
        var client = HttpClient.newHttpClient();
        var atLimit = upload(client, encodedAtLimit);
        assertEquals(400, atLimit.statusCode());
        assertTrue(atLimit.body().contains("nicht lesbar"), atLimit.body());
        for (String oversized : new String[]{encodedOverLimit, encodedAtLimit + "AAAA"}) {
            var response = upload(client, oversized);
            assertEquals(400, response.statusCode());
            assertTrue(response.body().contains("10 MiB"), response.body());
        }
        // A declared oversized body is rejected before upload. Read the status on HTTP/1.1,
        // where the server can send 413 before closing the connection.
        try (var socket = new Socket(root.getHost(), root.getPort())) {
            socket.setSoTimeout(5000);
            String headers = "POST /api/ai/smart10 HTTP/1.1\r\nHost: " + root.getAuthority()
                    + "\r\nContent-Type: application/json\r\nContent-Length: " + (16 * 1024 * 1024 + 1)
                    + "\r\nConnection: close\r\n\r\n";
            socket.getOutputStream().write(headers.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            String status = reader.readLine();
            assertTrue(status != null && status.startsWith("HTTP/1.1 413"), status);
        }
    }

    private HttpResponse<String> upload(HttpClient client, String data) throws Exception {
        var input = new PdfSmart10Service.Input("test.pdf", data, "1");
        var request = HttpRequest.newBuilder(root.resolve("/api/ai/smart10"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(input))).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test void clueJamStreamsCompleteProposalWithOriginalPage() throws Exception {
        var user = new AppUser();
        user.active = true;
        user.role = UserRole.TEACHER;
        QuarkusMock.installMockForType(new AuthProvider() {
            @Override public AuthenticatedUser currentUser(HttpHeaders headers) {
                return new AuthenticatedUser("clue-test", "test", "Test", null, UserRole.TEACHER);
            }
        }, AuthProvider.class);
        QuarkusMock.installMockForType(new UserService() {
            @Override public AppUser getOrCreateFromIdentity(AuthenticatedUser identity) { return user; }
        }, UserService.class);
        var input = PdfSmart10BatchTest.input(2, 10, 0, "2");
        var server = new PdfSmart10BatchTest().server(false, false);
        PdfSmart10Service service = ClientProxy.unwrap(generator);
        String originalUrl = service.baseUrl;
        try {
            service.baseUrl = PdfSmart10ProgressTest.url(server);
            var request = HttpRequest.newBuilder(root.resolve("/api/ai/clue-jam/stream"))
                    .header("Content-Type", "application/json").header("Accept", "text/event-stream")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(input))).build();
            var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            var events = response.body().lines().filter(line -> line.startsWith("data:")).toList();
            assertTrue(events.size() > 1, response.body());
            var complete = mapper.readTree(events.getLast().substring(5));
            assertEquals("complete", complete.path("type").asText(), response.body());
            var result = complete.path("result");
            assertEquals(input.filename(), result.path("filename").asText());
            var proposal = result.path("proposal");
            assertEquals("CLUE_JAM", proposal.path("kind").asText());
            assertEquals(6, proposal.path("cards").size());
            for (var card : proposal.path("cards"))
                assertEquals(2, card.path("source").path("page").asInt());
        } finally {
            service.baseUrl = originalUrl;
            server.stop(0);
        }
    }

    @Test void jobEndpointsUseTheExistingTeacherAuthorizationAndPrivateDetails() throws Exception {
        var user = new AppUser();
        user.id = java.util.UUID.randomUUID();
        user.active = true;
        user.role = UserRole.TEACHER;
        QuarkusMock.installMockForType(new AuthProvider() {
            @Override public AuthenticatedUser currentUser(HttpHeaders headers) {
                return new AuthenticatedUser("job-test", "test", "Test", null, UserRole.TEACHER);
            }
        }, AuthProvider.class);
        QuarkusMock.installMockForType(new UserService() {
            @Override public AppUser getOrCreateFromIdentity(AuthenticatedUser identity) { return user; }
        }, UserService.class);
        user.id = null;
        user.username = "pdf-bind-" + java.util.UUID.randomUUID();
        user.externalSubject = user.username;
        user.displayName = "PDF Bindung";
        io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().run(user::persist);
        var input = PdfSmart10BatchTest.input(2, 10, 0, "2");
        var server = new PdfSmart10BatchTest().server(false, false);
        PdfSmart10Service service = ClientProxy.unwrap(generator);
        String originalUrl = service.baseUrl;
        String path = "/api/ai/smart10/jobs";
        try {
            service.baseUrl = PdfSmart10ProgressTest.url(server);
            var staged = given().contentType("application/json").body(input).post(path + "/sources").then()
                    .statusCode(200).header("Cache-Control", "no-store").extract();
            String stagedId = staged.path("sourceId");
            assertEquals(2, (Integer) staged.path("pageCount"));
            var stagedBatch = new PdfJobs.BatchSubmission(PdfJobs.Kind.CLUE_JAM, "Mehrere Karten", "staged-draft",
                    null, java.util.List.of(new PdfJobs.BlockSource(stagedId, 2)), null);
            var enqueued = mapper.readTree(given().contentType("application/json").body(stagedBatch).post(path + "/batch")
                    .then().statusCode(202).extract().asString());
            assertEquals(2, enqueued.size());
            assertEquals(enqueued.get(0).path("uploadId"), enqueued.get(1).path("uploadId"));
            assertEquals(1, enqueued.get(0).path("blockNumber").asInt());
            assertEquals(2, enqueued.get(1).path("blockNumber").asInt());
            given().delete(path + "/sources/" + stagedId).then().statusCode(404);
            for (var item : enqueued)
                given().delete(path + "/" + item.path("id").asText()).then().statusCode(204);
            var submission = new PdfJobs.Submission(PdfJobs.Kind.CLUE_JAM, "Mein Spiel", "draft-1", input);
            String id = given().contentType("application/json").body(submission).post(path).then()
                    .statusCode(202).header("Cache-Control", "no-store").extract().path("id");
            String detail = path + "/" + id;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            com.fasterxml.jackson.databind.JsonNode job;
            do {
                job = mapper.readTree(given().get(detail).then().statusCode(200).extract().asString());
                if (job.path("status").asText().matches("COMPLETED|FAILED")) break;
                Thread.sleep(25);
            } while (System.nanoTime() < deadline);
            assertEquals("COMPLETED", job.path("status").asText(), job.toString());
            assertEquals("CLUE_JAM", job.path("result").path("proposal").path("kind").asText());
            assertFalse(job.path("result").has("sourceId"));
            var list = mapper.readTree(given().get(path).then().statusCode(200).extract().asString());
            assertFalse(list.get(0).has("result"));
            assertFalse(list.toString().contains("pdfBase64"));
            assertFalse(job.has("gameId"));
            assertFalse(job.path("applied").asBoolean());
            var game = mapper.createObjectNode().put("name", "Mit PDF-Auftrag").put("spiel_typ", "JustOne")
                    .put("status", "PRIVATE").put("aiDraftId", submission.draftId());
            game.putArray("aiImportedJobIds").add(id);
            var options = game.putArray("fragen").addObject().put("typ", "JUST_ONE")
                    .putArray("antwortmoeglichkeiten");
            given().contentType("application/json").body(game.toString()).post("/api/games").then().statusCode(400);
            var afterFailure = given().get(detail).then().statusCode(200).extract();
            assertNull(afterFailure.path("gameId"));
            assertEquals(false, afterFailure.path("applied"));
            options.addObject().put("text", "Ein Begriff");
            var created = given().contentType("application/json").body(game.toString()).post("/api/games").then()
                    .statusCode(201).extract();
            String gameId = created.path("id");
            String versionId = created.path("currentVersionId");
            assertNotNull(versionId);
            assertEquals(versionId, given().get("/api/games/{id}/editor", gameId)
                    .then().statusCode(200).extract().path("currentVersionId"));
            var afterSave = given().get(detail).then().statusCode(200).extract();
            assertEquals(gameId, afterSave.path("gameId"));
            assertEquals(true, afterSave.path("applied"));
            var reloaded = mapper.readTree(given().get(path).then().statusCode(200).extract().asString());
            assertTrue(reloaded.findValuesAsText("id").contains(id));
            for (var item : reloaded) {
                if (id.equals(item.path("id").asText())) {
                    assertTrue(item.path("applied").asBoolean());
                    assertTrue(item.path("canReuseSource").asBoolean());
                }
            }
            var followUp = new PdfJobs.Submission(PdfJobs.Kind.CLUE_JAM, "Mein Spiel", submission.draftId(), null, id, null);
            String childId = given().contentType("application/json").body(followUp).post(path).then()
                    .statusCode(202).extract().path("id");
            assertEquals(gameId, given().get(path + "/" + childId).then().statusCode(200).extract().path("gameId"));
            given().delete(path + "/" + childId).then().statusCode(204);
            var owner = user.id;
            user.id = java.util.UUID.randomUUID();
            var otherJob = new PdfJobs.Submission(PdfJobs.Kind.CLUE_JAM, "Anderes Spiel", submission.draftId(), input, null, gameId);
            given().contentType("application/json").body(otherJob).post(path).then().statusCode(403);
            given().get(detail).then().statusCode(404);
            user.id = owner;
            given().delete(detail).then().statusCode(204);
            given().get(detail).then().statusCode(404);
        } finally {
            service.baseUrl = originalUrl;
            server.stop(0);
        }
    }

    @Test void streamsBeforeCompletionAndProtectsTheEndpoint() throws Exception {
        var fixtures=new PdfSmart10Test();
        var input=new PdfSmart10Service.Input("test.pdf",Base64.getEncoder().encodeToString(fixtures.pdf()),"1-2");
        AtomicBoolean signedIn=new AtomicBoolean();
        var user=new AppUser();user.active=true;user.role=UserRole.TEACHER;user.id=java.util.UUID.randomUUID();
        QuarkusMock.installMockForType(new AuthProvider() {
            @Override public AuthenticatedUser currentUser(HttpHeaders headers) {
                if(!signedIn.get()) throw new NotAuthorizedException("Bearer");
                return new AuthenticatedUser("stream-test","stream-test","Test",null,UserRole.TEACHER);
            }
        },AuthProvider.class);
        QuarkusMock.installMockForType(new UserService() {
            @Override public AppUser getOrCreateFromIdentity(AuthenticatedUser identity) {return user;}
        },UserService.class);
        String path="/api/ai/smart10/stream";
        given().contentType("application/json").body(input).post(path).then().statusCode(401);
        given().contentType("application/json").body(input).post("/api/ai/clue-jam/stream").then().statusCode(401);
        signedIn.set(true);user.role=UserRole.STUDENT;
        given().contentType("application/json").body(input).post(path).then().statusCode(403);
        user.role=UserRole.TEACHER;user.active=false;
        given().contentType("application/json").body(input).post(path).then().statusCode(403);
        user.active=true;

        String output=fixtures.proposal().toString();
        String fifth=fixtures.proposal().path("cards").get(4).toString();
        int split=output.indexOf(fifth)+fifth.length();
        var release=new CountDownLatch(1);
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/chat",exchange -> {
            try {
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(200,0);
                for(String part:new String[]{output.substring(0,split),output.substring(split)}) {
                    var chunk=mapper.createObjectNode().put("done",false);
                    chunk.putObject("message").put("content",part);
                    exchange.getResponseBody().write((chunk+"\n").getBytes(StandardCharsets.UTF_8));
                    exchange.getResponseBody().flush();
                    if(!release.await(10,TimeUnit.SECONDS)) throw new IOException("No intermediate SSE reached the client");
                }
                exchange.getResponseBody().write("{\"done\":true,\"done_reason\":\"stop\"}\n".getBytes(StandardCharsets.UTF_8));
            } catch(InterruptedException error) {Thread.currentThread().interrupt();}
            finally {exchange.close();}
        });server.start();
        PdfSmart10Service service=ClientProxy.unwrap(generator);
        String originalUrl=service.baseUrl;
        var originalPlanner=service.truthPlanner;
        service.truthPlanner=PdfSmart10Test::fixtureTruthPlan;
        try {
            service.baseUrl=PdfSmart10ProgressTest.url(server);
            var request=HttpRequest.newBuilder(root.resolve(path)).header("Content-Type","application/json")
                    .header("Accept","text/event-stream").timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.createObjectNode().put("filename", input.filename())
                            .put("pdfBase64", input.pdfBase64()).toString())).build();
            var response=HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.ofInputStream());
            assertEquals(200,response.statusCode());
            assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/event-stream"));
            assertEquals("no",response.headers().firstValue("X-Accel-Buffering").orElse(""));
            try(var reader=new BufferedReader(new InputStreamReader(response.body(),StandardCharsets.UTF_8))) {
                boolean intermediate=false,complete=false;
                String sourceId = null;
                String line;
                while((line=reader.readLine())!=null) {
                    if(!line.startsWith("data:")) continue;
                    var event=mapper.readTree(line.substring(5).trim());
                    assertNotEquals("error",event.path("type").asText(),line);
                    if(event.path("progress").path("cards").asInt()==5) {
                        assertFalse(complete);intermediate=true;release.countDown();
                    }
                    if(event.path("type").asText().equals("complete")) {
                        complete=true;assertEquals(12,event.path("result").path("proposal").path("cards").size());
                        sourceId = event.path("result").path("sourceId").asText();
                    }
                }
                assertTrue(intermediate);assertTrue(complete);
                assertNotNull(sourceId);
                java.util.UUID.fromString(sourceId);
                given().delete("/api/ai/smart10/sources/{sourceId}", sourceId).then().statusCode(204);
                given().delete("/api/ai/smart10/sources/{sourceId}", sourceId).then().statusCode(410);
            }
        } finally {release.countDown();service.baseUrl=originalUrl;service.truthPlanner=originalPlanner;server.stop(0);}
    }
}
