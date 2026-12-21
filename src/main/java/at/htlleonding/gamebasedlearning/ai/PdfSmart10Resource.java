package at.htlleonding.gamebasedlearning.ai;

import at.htlleonding.gamebasedlearning.auth.AuthProvider;
import at.htlleonding.gamebasedlearning.users.*;
import at.htlleonding.gamebasedlearning.games.GameRepository;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServerResponse;
import org.jboss.resteasy.reactive.RestStreamElementType;
import java.util.Map;
import java.util.concurrent.FutureTask;

@Path("/api/ai")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class PdfSmart10Resource {
    private static final long HEARTBEAT_INTERVAL_MS = 10_000;

    @Inject Vertx vertx;
    @Inject AuthProvider auth;
    @Inject UserService users;
    @Inject PdfSmart10Service generator;
    @Inject PdfJobs jobs;
    @Inject GameRepository games;
    @POST
    @Path("/smart10")
    public PdfSmart10Service.Result generate(@Context HttpHeaders headers,PdfSmart10Service.Input input) {
        authorize(headers);
        return generator.generate(input);
    }

    AppUser authorize(HttpHeaders headers) {
        var user=users.getOrCreateFromIdentity(auth.currentUser(headers));
        if(!user.active || (user.role!=UserRole.TEACHER && user.role!=UserRole.ADMIN))
            throw PdfSmart10Service.fail(403,"Nur aktive Lehrkräfte und Admins dürfen KI-Fragen erstellen.");
        return user;
    }

    @DELETE
    @Path("/smart10/sources/{sourceId}")
    public void deleteSource(@Context HttpHeaders headers, @PathParam("sourceId") String sourceId) {
        generator.deleteSource(sourceId, authorize(headers).id);
    }

    @POST
    @Path("/smart10/jobs")
    @Blocking
    public Response submitJob(@Context HttpHeaders headers, @Context HttpServerResponse response, PdfJobs.Submission submission) {
        response.putHeader("Cache-Control", "no-store");
        AppUser user = authorize(headers);
        return Response.accepted(jobs.submit(user.id, submission,
                id -> games.requireWritableGame(id, user))).build();
    }

    @POST
    @Path("/smart10/jobs/sources")
    @Blocking
    public PdfJobs.StagedSource stageJobSource(@Context HttpHeaders headers, @Context HttpServerResponse response,
                                                PdfSmart10Service.Input input) {
        response.putHeader("Cache-Control", "no-store");
        return jobs.stage(authorize(headers).id, input);
    }

    @DELETE
    @Path("/smart10/jobs/sources/{sourceId}")
    @Blocking
    public void deleteJobSource(@Context HttpHeaders headers, @Context HttpServerResponse response,
                                @PathParam("sourceId") String sourceId) {
        response.putHeader("Cache-Control", "no-store");
        jobs.deleteStage(authorize(headers).id, sourceId);
    }

    @POST
    @Path("/smart10/jobs/batch")
    @Blocking
    public Response submitBatch(@Context HttpHeaders headers, @Context HttpServerResponse response,
                                PdfJobs.BatchSubmission submission) {
        response.putHeader("Cache-Control", "no-store");
        AppUser user = authorize(headers);
        return Response.accepted(jobs.submitBatch(user.id, submission, id -> games.requireWritableGame(id, user))).build();
    }

    @GET
    @Path("/smart10/jobs")
    @Blocking
    public java.util.List<PdfJobs.Job> listJobs(@Context HttpHeaders headers, @Context HttpServerResponse response) {
        response.putHeader("Cache-Control", "no-store");
        return jobs.list(authorize(headers).id);
    }

    @GET
    @Path("/smart10/jobs/{id}")
    @Blocking
    public PdfJobs.Job getJob(@Context HttpHeaders headers, @Context HttpServerResponse response, @PathParam("id") String id) {
        response.putHeader("Cache-Control", "no-store");
        return jobs.get(authorize(headers).id, id);
    }

    @DELETE
    @Path("/smart10/jobs/{id}")
    @Blocking
    public void deleteJob(@Context HttpHeaders headers, @Context HttpServerResponse response, @PathParam("id") String id) {
        response.putHeader("Cache-Control", "no-store");
        jobs.delete(authorize(headers).id, id);
    }

    public record Event(String type, PdfSmart10Service.Progress progress,
                        PdfSmart10Service.Result result, String message, Integer status) { }

    @POST
    @Path("/smart10/stream")
    @Blocking
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @RestStreamElementType(MediaType.APPLICATION_JSON)
    public Multi<Event> stream(@Context HttpHeaders headers, @Context HttpServerResponse response,
                              PdfSmart10Service.Input input) {
        return streamProposal(headers, response, input, false);
    }

    @POST
    @Path("/clue-jam/stream")
    @Blocking
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @RestStreamElementType(MediaType.APPLICATION_JSON)
    public Multi<Event> streamClueJam(@Context HttpHeaders headers, @Context HttpServerResponse response,
                                     PdfSmart10Service.Input input) {
        return streamProposal(headers, response, input, true);
    }

    private Multi<Event> streamProposal(HttpHeaders headers, HttpServerResponse response,
                                        PdfSmart10Service.Input input, boolean clueJam) {
        var owner = authorize(headers).id;
        response.putHeader("Cache-Control", "no-store, no-transform");
        response.putHeader("X-Accel-Buffering", "no");
        return Multi.createFrom().emitter(emitter -> {
            FutureTask<Void> task = new FutureTask<>(() -> {
                try {
                    java.util.function.Consumer<PdfSmart10Service.Progress> progress =
                            value -> emitter.emit(new Event("progress", value, null, null, null));
                    var result = clueJam ? generator.generateClueJam(input, progress)
                            : generator.generateFromSource(input, progress, owner);
                    emitter.emit(new Event("complete", null, result, null, null));
                } catch(WebApplicationException error) {
                    Object entity = error.getResponse().getEntity();
                    String message = entity instanceof Map<?,?> data ? String.valueOf(data.get("message"))
                            : "Die KI-Generierung ist fehlgeschlagen.";
                    emitter.emit(new Event("error", null, null, message, error.getResponse().getStatus()));
                } catch(Exception error) {
                    emitter.emit(new Event("error", null, null, "Die KI-Generierung wurde unterbrochen.", 502));
                } finally {
                    emitter.complete();
                }
                return null;
            });
            long heartbeat = vertx.setPeriodic(HEARTBEAT_INTERVAL_MS,
                    ignored -> emitter.emit(new Event("heartbeat", null, null, null, null)));
            emitter.onTermination(() -> {
                vertx.cancelTimer(heartbeat);
                task.cancel(true);
            });
            Infrastructure.getDefaultWorkerPool().execute(task);
        });
    }
}
