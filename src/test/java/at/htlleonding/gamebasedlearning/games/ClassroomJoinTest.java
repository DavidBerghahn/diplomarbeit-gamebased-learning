package at.htlleonding.gamebasedlearning.games;

import at.htlleonding.gamebasedlearning.auth.AuthProvider;
import at.htlleonding.gamebasedlearning.auth.AuthenticatedUser;
import at.htlleonding.gamebasedlearning.users.UserRole;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.core.HttpHeaders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
@TestProfile(ClassroomJoinTest.SimulatedSchoolAccounts.class)
class ClassroomJoinTest {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    @TestHTTPResource URI root;
    @Inject ObjectMapper mapper;

    public static class SimulatedSchoolAccounts implements QuarkusTestProfile {
        @Override
        public Set<Class<?>> getEnabledAlternatives() {
            return Set.of(SchoolIdentityStub.class);
        }
    }

    @Alternative
    @ApplicationScoped
    public static class SchoolIdentityStub extends AuthProvider {
        @Override
        public AuthenticatedUser currentUser(HttpHeaders headers) {
            String name = headers.getHeaderString("X-Classroom-Test-Account");
            if (name == null || !name.startsWith("classroom-test-")) {
                throw new NotAuthorizedException("Classroom test identity required");
            }
            return new AuthenticatedUser(name, name, name, "3IHIF", UserRole.STUDENT);
        }
    }

    @ParameterizedTest(name = "{0} students join the same lobby")
    @ValueSource(ints = {5, 8, 30})
    void studentsCanOpenProfilesAndJoinTogether(int studentCount) throws Exception {
        String accountPrefix = "classroom-test-" + UUID.randomUUID().toString().substring(0, 8);
        Set<String> expectedPlayers = IntStream.rangeClosed(1, studentCount)
                .mapToObj(index -> accountPrefix + "-" + index)
                .collect(Collectors.toSet());
        var sockets = new LinkedBlockingQueue<WebSocket>();
        try (var http = HttpClient.newHttpClient();
             var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                var host = openSocket(http, sockets);
                bind(host, ticket(http, accountPrefix + "-host"));
                var create = mapper.createObjectNode().put("type", "mp_create")
                        .put("gameId", "demo-classroom-join").put("teamCount", 2)
                        .put("assignmentMode", "random");
                create.putObject("game").put("name", "Classroom test").putArray("fragen")
                        .addObject().put("frage", "Beispielfrage").putArray("antwortmoeglichkeiten");
                String code = command(host, create).path("data").path("code").asText();
                assertFalse(code.isBlank(), "Host must receive a room code");

                var launch = new CyclicBarrier(studentCount);
                var joins = new ArrayList<java.util.concurrent.Future<Client>>();
                for (String name : expectedPlayers) {
                    joins.add(workers.submit(() -> {
                        launch.await(15, TimeUnit.SECONDS);
                        JsonNode profile = api(http, name, "/api/auth/me", "GET");
                        assertEquals(name, profile.path("displayName").asText());
                        assertEquals("3IHIF", profile.path("schoolClass").asText());
                        String ticket = ticket(http, name);
                        Client player = openSocket(http, sockets);
                        bind(player, ticket);
                        command(player, mapper.createObjectNode().put("type", "mp_join").put("code", code));
                        return player;
                    }));
                }
                List<Client> players = new ArrayList<>();
                for (var join : joins) players.add(join.get(60, TimeUnit.SECONDS));
                assertRoster(host, expectedPlayers);
                for (Client player : players) assertRoster(player, expectedPlayers);
            } finally {
                sockets.forEach(WebSocket::abort);
            }
        }
    }

    @Test
    void newerLobbyBroadcastBeforeJoinReplyIsRetained() throws Exception {
        var client = new Client(null, new LinkedBlockingQueue<>(), new AtomicReference<>());
        var full = mapper.createObjectNode().put("type", "room_state");
        var fullState = full.putObject("data").put("roomRevision", 3).putArray("players");
        fullState.addObject().put("name", "first");
        fullState.addObject().put("name", "second");
        var reply = mapper.createObjectNode().put("type", "room_state").put("requestId", "join-request");
        reply.putObject("data").put("roomRevision", 2).putArray("players").addObject().put("name", "first");
        client.messages().add(full.toString());
        client.messages().add(reply.toString());

        receive(client, entry -> "join-request".equals(entry.path("requestId").asText()), "join reply");
        assertRoster(client, Set.of("first", "second"));
        assertEquals(3, client.latestRoomState().get().path("data").path("roomRevision").asInt());
    }

    private String ticket(HttpClient http, String name) throws Exception {
        String value = api(http, name, "/api/smart10/ws-ticket", "POST").path("ticket").asText();
        assertFalse(value.isBlank(), "No ticket returned for " + name);
        return value;
    }

    private JsonNode api(HttpClient http, String name, String path, String method) throws Exception {
        var request = HttpRequest.newBuilder(root.resolve(path)).timeout(REQUEST_TIMEOUT)
                .header("X-Classroom-Test-Account", name)
                .method(method, HttpRequest.BodyPublishers.noBody()).build();
        var result = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, result.statusCode(), method + " " + path + " for " + name);
        return mapper.readTree(result.body());
    }

    private record Client(WebSocket socket, BlockingQueue<String> messages,
                          AtomicReference<JsonNode> latestRoomState) {}

    private Client openSocket(HttpClient http, BlockingQueue<WebSocket> sockets) throws Exception {
        var messages = new LinkedBlockingQueue<String>();
        WebSocket socket = http.newWebSocketBuilder().connectTimeout(REQUEST_TIMEOUT)
                .buildAsync(URI.create("ws://" + root.getAuthority() + "/user-socket"), new WebSocket.Listener() {
                    private final StringBuilder text = new StringBuilder();

                    @Override
                    public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
                        text.append(data);
                        if (last) {
                            messages.add(text.toString());
                            text.setLength(0);
                        }
                        socket.request(1);
                        return null;
                    }
                }).get(15, TimeUnit.SECONDS);
        sockets.add(socket);
        return new Client(socket, messages, new AtomicReference<>());
    }

    private void bind(Client client, String ticket) throws Exception {
        assertEquals("ticket_bound", command(client,
                mapper.createObjectNode().put("type", "bind_ticket").put("ticket", ticket)).path("type").asText());
    }

    private JsonNode command(Client client, ObjectNode message) throws Exception {
        String type = message.path("type").asText();
        String id = UUID.randomUUID().toString();
        client.socket().sendText(message.put("requestId", id).toString(), true).get(15, TimeUnit.SECONDS);
        JsonNode response = receive(client, entry -> id.equals(entry.path("requestId").asText()), type);
        assertNotEquals("error", response.path("type").asText(), response.toString());
        return response;
    }

    private void assertRoster(Client client, Set<String> expected) throws Exception {
        JsonNode state = client.latestRoomState().get();
        if (state == null || state.path("data").path("players").size() != expected.size()) {
            state = receive(client, entry -> "room_state".equals(entry.path("type").asText())
                    && entry.path("data").path("players").size() == expected.size(), "complete lobby");
        }
        Set<String> names = new java.util.HashSet<>();
        state.path("data").path("players").forEach(player -> names.add(player.path("name").asText()));
        assertEquals(expected, names);
    }

    private JsonNode receive(Client client, java.util.function.Predicate<JsonNode> matches, String stage) throws Exception {
        long deadline = System.nanoTime() + REQUEST_TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            String message = client.messages().poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (message == null) break;
            JsonNode entry = mapper.readTree(message);
            if ("room_state".equals(entry.path("type").asText())) {
                client.latestRoomState().updateAndGet(previous -> previous == null
                        || entry.path("data").path("roomRevision").asLong() >= previous.path("data").path("roomRevision").asLong()
                        ? entry : previous);
            }
            if (matches.test(entry)) return entry;
        }
        throw new AssertionError("Timed out waiting for " + stage);
    }
}
