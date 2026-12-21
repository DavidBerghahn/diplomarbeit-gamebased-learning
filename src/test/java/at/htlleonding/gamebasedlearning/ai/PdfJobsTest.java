package at.htlleonding.gamebasedlearning.ai;

import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class PdfJobsTest {
    @Test
    void enforcesOwnerLimitAndRunsInOrderThroughCancellation() throws Exception {
        var started = new LinkedBlockingQueue<String>();
        var cancelled = new CountDownLatch(1);
        var permits = new Semaphore(0);
        var jobs = new PdfJobs();
        jobs.generator = new PdfSmart10Service() {
            @Override Prepared prepare(Input input, UUID owner) {
                return new Prepared(new PdfSourceCache.Source(input.filename(), "hash",
                        Map.of(2, "Text from physical page two"), List.of()), null, PdfNovelty.empty());
            }

            @Override Result runJob(Prepared prepared, Consumer<Progress> progress, boolean clueJam, UUID owner)
                    throws InterruptedException {
                progress.accept(new Progress("GENERATING", 2));
                started.add(prepared.source().filename());
                try { permits.acquire(); }
                catch (InterruptedException error) {
                    cancelled.countDown();
                    // Simulate a model result arriving just after the cancellation.
                    progress.accept(new Progress("VALIDATING", 12));
                }
                return new Result(null, prepared.source().filename(), "hash", "stub", 1, List.of(), "source");
            }
        };
        var owner = UUID.randomUUID();
        var other = UUID.randomUUID();
        try {
            var first = jobs.submit(owner, submission(1));
            assertEquals("1.pdf", started.poll(5, TimeUnit.SECONDS));
            var second = jobs.submit(owner, submission(2));
            var third = jobs.submit(owner, submission(3));
            jobs.submit(owner, submission(4));
            jobs.submit(owner, submission(5));
            assertEquals(429, status(() -> jobs.submit(owner, submission(6))));
            var otherJob = jobs.submit(other, submission(6));
            jobs.bindDraft(owner, first.draftId(), "eigenes-spiel");
            jobs.bindDraft(owner, first.draftId(), "anderes-spiel");
            assertEquals("eigenes-spiel", jobs.get(owner, first.id()).gameId());
            assertEquals("eigenes-spiel", jobs.get(owner, second.id()).gameId());
            assertNull(jobs.get(other, otherJob.id()).gameId());
            assertEquals(404, status(() -> jobs.get(other, first.id())));
            assertEquals(404, status(() -> jobs.delete(other, second.id())));
            assertEquals(List.of(otherJob.id()), jobs.list(other).stream().map(PdfJobs.Job::id).toList());
            assertEquals(2, jobs.get(owner, third.id()).queuePosition());
            for (int i = 0; i < PdfJobs.CAPACITY - 6; i++) jobs.submit(UUID.randomUUID(), submission(7));
            var newOwner = UUID.randomUUID();
            assertEquals(429, status(() -> jobs.submit(newOwner, submission(8))));
            jobs.delete(owner, second.id());
            jobs.submit(newOwner, submission(8));
            assertEquals(429, status(() -> jobs.submit(newOwner, submission(9))));
            jobs.delete(owner, first.id());
            jobs.submit(newOwner, submission(9));
            assertTrue(cancelled.await(5, TimeUnit.SECONDS));
            assertEquals("3.pdf", started.poll(5, TimeUnit.SECONDS));
            assertEquals(404, status(() -> jobs.get(owner, first.id())));
            assertEquals(404, status(() -> jobs.get(owner, second.id())));
            assertFalse(jobs.list(owner).stream().anyMatch(job -> job.id().equals(first.id()) || job.id().equals(second.id())));
            assertEquals(List.of(otherJob.id()), jobs.list(other).stream().map(PdfJobs.Job::id).toList());
            permits.release();
            assertEquals("4.pdf", started.poll(5, TimeUnit.SECONDS));
            var completed = jobs.get(owner, third.id());
            assertEquals(PdfJobs.Status.COMPLETED, completed.status());
            assertEquals("source", completed.result().sourceId());
            assertTrue(jobs.list(owner).stream().allMatch(job -> job.result() == null));
            jobs.delete(owner, third.id());
            assertEquals(404, status(() -> jobs.get(owner, third.id())));
        } finally {
            jobs.close();
            jobs.generator.close();
        }
    }

    @Test
    void countsUploadsBeforePreparationFinishes() throws Exception {
        var entered = new CountDownLatch(5);
        var released = new CountDownLatch(1);
        var jobs = new PdfJobs();
        jobs.generator = new PdfSmart10Service() {
            @Override Prepared prepare(Input input, UUID owner) {
                entered.countDown();
                try { released.await(); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                throw fail(400, "Invalid PDF");
            }
        };
        var owner = UUID.randomUUID();
        try (var submitters = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                List<Future<Integer>> uploads = new ArrayList<>();
                for (int i = 0; i < 5; i++)
                    uploads.add(submitters.submit(() -> status(() -> jobs.submit(owner, submission(1)))));
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                assertEquals(429, status(() -> jobs.submit(owner, submission(6))));
                released.countDown();
                for (var upload : uploads) assertEquals(400, upload.get(5, TimeUnit.SECONDS));
                assertTrue(jobs.list(owner).isEmpty());
            } finally { released.countDown(); }
        } finally {
            jobs.close();
            jobs.generator.close();
        }
    }

    @Test
    void queuedJobWaitsForExistingModelSlotAndKeepsItsSourceAfterDeletion() throws Exception {
        var fixtures = new PdfSmart10Test();
        var jobs = new PdfJobs();
        var generator = fixtures.service();
        jobs.generator = generator;
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        var output = fixtures.mapper.createObjectNode().put("done", true);
        output.putObject("message").put("content", fixtures.proposal().toString());
        server.createContext("/api/chat", exchange -> {
            try {
                exchange.getRequestBody().readAllBytes();
                byte[] body = fixtures.mapper.writeValueAsBytes(output);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } finally { exchange.close(); }
        });
        server.start();
        var owner = UUID.randomUUID();
        var hasSlot = new CountDownLatch(1);
        var releaseSlot = new CountDownLatch(1);
        var input = new PdfSmart10Service.Input("test.pdf",
                Base64.getEncoder().encodeToString(fixtures.pdf()), null);
        generator.baseUrl = PdfSmart10ProgressTest.url(server);
        try (var legacy = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                var old = legacy.submit(() -> assertThrows(WebApplicationException.class, () ->
                        generator.generate(input, progress -> {
                            if (!"EXTRACTING".equals(progress.stage())) return;
                            hasSlot.countDown();
                            try { releaseSlot.await(); }
                            catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                            throw PdfSmart10Service.fail(503, "Legacy test completed");
                        })));
                assertTrue(hasSlot.await(5, TimeUnit.SECONDS));
                var job = jobs.submit(owner, new PdfJobs.Submission(PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf", input));
                assertEquals(PdfJobs.Status.QUEUED, jobs.get(owner, job.id()).status());
                releaseSlot.countDown();
                old.get(5, TimeUnit.SECONDS);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                PdfJobs.Job state;
                do {
                    state = jobs.get(owner, job.id());
                    if (state.status() == PdfJobs.Status.COMPLETED || state.status() == PdfJobs.Status.FAILED) break;
                    Thread.sleep(10);
                } while (System.nanoTime() < deadline);
                assertEquals(PdfJobs.Status.COMPLETED, state.status(), state.message());
                String sourceId = state.result().sourceId();
                assertNotNull(sourceId);
                jobs.delete(owner, job.id());
                var prepared = generator.prepare(new PdfSmart10Service.Input(null, null, null, sourceId, null), owner);
                assertEquals(state.result().sha256(), prepared.source().sha256());
            } finally { releaseSlot.countDown(); }
        } finally {
            jobs.close();
            generator.close();
            server.stop(0);
        }
    }

    @Test
    void reusesQueuedAndRunningSourcesAndRetainsExclusionsAfterResultDeletion() throws Exception {
        var fixtures = new PdfSmart10Test();
        var proposal = fixtures.proposal();
        var jobs = new PdfJobs();
        var started = new LinkedBlockingQueue<PdfSmart10Service.Prepared>();
        var permits = new Semaphore(0);
        jobs.generator = new PdfSmart10Service() {
            @Override Prepared prepare(Input input, UUID owner) {
                return new Prepared(new PdfSourceCache.Source(input.filename(), "hash",
                        Map.of(2, "Text from physical page two"), List.of()), null, PdfNovelty.empty());
            }

            @Override Result runJob(Prepared prepared, Consumer<Progress> progress, boolean clueJam, UUID owner)
                    throws InterruptedException {
                progress.accept(new Progress("GENERATING", 2));
                started.add(prepared);
                permits.acquire();
                return new Result(proposal, prepared.source().filename(), "hash", "stub", 1, List.of());
            }
        };
        var owner = UUID.randomUUID();
        try {
            var original = jobs.submit(owner, new PdfJobs.Submission(PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf",
                    new PdfSmart10Service.Input("1.pdf", "base64-not-stored", " 2 - 3 , 5 ")));
            assertEquals("2-3,5", original.pages());
            assertTrue(original.canReuseSource());
            var originalPrepared = started.poll(5, TimeUnit.SECONDS);
            assertNotNull(originalPrepared);
            assertEquals(PdfJobs.Status.RUNNING, jobs.get(owner, original.id()).status());
            assertEquals("2-3,5", jobs.get(owner, original.id()).pages());

            var handoff = new PdfJobs.Submission(PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf", null, original.id());
            assertEquals(404, status(() -> jobs.submit(UUID.randomUUID(), handoff)));
            assertEquals(404, status(() -> jobs.submit(owner, new PdfJobs.Submission(
                    PdfJobs.Kind.BRAIN_12, "Spiel", "Anderer Entwurf", null, original.id()))));
            assertEquals(404, status(() -> jobs.submit(owner, new PdfJobs.Submission(
                    PdfJobs.Kind.CLUE_JAM, "Spiel", "Entwurf", null, original.id()))));
            assertEquals(400, status(() -> jobs.submit(owner, new PdfJobs.Submission(
                    PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf", submission(2).input(), original.id()))));

            // Keep the worker busy between the original and the follow-ups.
            jobs.submit(UUID.randomUUID(), submission(2));
            var followUp = jobs.submit(owner, handoff);
            assertEquals(PdfJobs.Status.QUEUED, followUp.status());
            assertTrue(followUp.canReuseSource());
            assertEquals("2-3,5", followUp.pages());
            var exclude = new PdfSmart10Service.Exclude(List.of("Manuelle Zusatzfrage"), List.of());
            var queuedChild = jobs.submit(owner, new PdfJobs.Submission(PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf",
                    new PdfSmart10Service.Input(null, null, null, null, exclude), followUp.id()));
            assertTrue(queuedChild.canReuseSource());
            assertEquals("2-3,5", queuedChild.pages());

            permits.release();
            assertEquals("2.pdf", Objects.requireNonNull(started.poll(5, TimeUnit.SECONDS)).source().filename());
            assertTrue(jobs.get(owner, original.id()).canReuseSource());
            jobs.delete(owner, original.id());
            jobs.delete(owner, followUp.id());
            assertEquals(404, status(() -> jobs.get(owner, followUp.id())));

            permits.release();
            var childPrepared = started.poll(5, TimeUnit.SECONDS);
            assertNotNull(childPrepared);
            assertSame(originalPrepared.source(), childPrepared.source());
            assertEquals("2-3,5", jobs.get(owner, queuedChild.id()).pages());
            assertThrows(PdfSmart10Service.InvalidProposal.class, () -> childPrepared.exclusions().validate(
                    proposal.path("question").asText(), fixtures.mapper.createArrayNode(), List.of()));
            assertThrows(PdfSmart10Service.InvalidProposal.class, () -> childPrepared.exclusions().validate(
                    "Andere Frage", proposal.path("cards"), List.of()));
            assertThrows(PdfSmart10Service.InvalidProposal.class, () -> childPrepared.exclusions().validate(
                    "Manuelle Zusatzfrage", fixtures.mapper.createArrayNode(), List.of()));
        } finally {
            jobs.close();
            jobs.generator.close();
        }
    }

    @Test
    void batchCountsDocumentsAndEnqueuesAllBlocksAtomicallyInOrder() throws Exception {
        var jobs = new PdfJobs();
        var started = new LinkedBlockingQueue<String>();
        var permissions = new Semaphore(0);
        jobs.generator = new PdfSmart10Service() {
            @Override Result runJob(Prepared prepared, Consumer<Progress> progress, boolean clueJam, UUID owner)
                    throws InterruptedException {
                progress.accept(new Progress("GENERATING", 1));
                started.add(prepared.source().filename());
                permissions.acquire();
                return new Result(null, prepared.source().filename(), "hash", "stub", 1, List.of());
            }
        };
        // Use the real preparation path so document page counts are checked even for a one-page selection.
        jobs.generator.enabled = true;
        var owner = UUID.randomUUID();
        try {
            var a = jobs.stage(owner, PdfSmart10BatchTest.input(120, 10, 119, "120"));
            var b = jobs.stage(owner, PdfSmart10BatchTest.input(81, 10, 80, "81"));
            assertEquals(120, a.pageCount());
            assertEquals(81, b.pageCount());
            var invalid = batch(a.sourceId(), 1, b.sourceId(), 1);
            assertEquals(400, status(() -> jobs.submitBatch(owner, invalid, ignored -> {})));
            assertTrue(jobs.list(owner).isEmpty());
            assertEquals(404, status(() -> jobs.submitBatch(UUID.randomUUID(), invalid, ignored -> {})));
            assertEquals(400, status(() -> jobs.submitBatch(owner, batch(a.sourceId(), 6), ignored -> {})));
            jobs.deleteStage(owner, b.sourceId());
            var c = jobs.stage(owner, PdfSmart10BatchTest.input(80, 10, 79, "80"));
            var accepted = jobs.submitBatch(owner, batch(a.sourceId(), 5, c.sourceId(), 5), ignored -> {});
            assertEquals(10, accepted.size());
            assertEquals(2, accepted.stream().map(PdfJobs.Job::uploadId).distinct().count());
            assertEquals(List.of(1, 2, 3, 4, 5, 1, 2, 3, 4, 5),
                    accepted.stream().map(PdfJobs.Job::blockNumber).toList());
            assertTrue(accepted.stream().allMatch(job -> job.blockCount() == 5));
            assertEquals("120", accepted.getFirst().pages());
            assertEquals("80", accepted.getLast().pages());
            assertEquals(404, status(() -> jobs.deleteStage(owner, a.sourceId())));
            assertNotNull(started.poll(5, TimeUnit.SECONDS));
            for (int i = 0; i < 3; i++)
                jobs.submit(owner, new PdfJobs.Submission(PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf",
                        null, accepted.getFirst().id()));
            assertEquals(429, status(() -> jobs.submit(owner, new PdfJobs.Submission(
                    PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf", null, accepted.getFirst().id()))));
            for (int i = 0; i < 10; i++) {
                permissions.release();
                if (i < 9) assertNotNull(started.poll(5, TimeUnit.SECONDS));
            }
        } finally {
            jobs.close();
            jobs.generator.close();
        }
    }

    @Test
    void reservesOneCommonUploadLimitAndReplacesStageAtFullCapacity() throws Exception {
        var jobs = new PdfJobs();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var jobsRunning = new CountDownLatch(1);
        jobs.generator = new PdfSmart10Service() {
            @Override Prepared prepare(Input input, UUID owner) {
                if (input.filename().equals("6.pdf")) {
                    entered.countDown();
                    try { release.await(); }
                    catch (InterruptedException error) { Thread.currentThread().interrupt(); throw fail(503, "Abbruch"); }
                }
                return new Prepared(new PdfSourceCache.Source(input.filename(), "hash",
                        Map.of(2, "Text from physical page two"), List.of()), null, PdfNovelty.empty());
            }

            @Override Result runJob(Prepared prepared, Consumer<Progress> progress, boolean clueJam, UUID owner)
                    throws InterruptedException {
                progress.accept(new Progress("GENERATING", 1));
                jobsRunning.countDown();
                new CountDownLatch(1).await();
                throw new AssertionError();
            }
        };
        var owner = UUID.randomUUID();
        try (var uploads = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                for (int i = 1; i <= 4; i++) jobs.submit(owner, submission(i));
                assertTrue(jobsRunning.await(5, TimeUnit.SECONDS));
                var upload = uploads.submit(() -> jobs.stage(owner, submission(6).input()));
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                assertEquals(429, status(() -> jobs.submit(owner, submission(7))));
                assertEquals(429, status(() -> jobs.stage(owner, submission(7).input())));
                release.countDown();
                var staged = upload.get(5, TimeUnit.SECONDS);
                assertEquals(429, status(() -> jobs.submit(owner, submission(7))));
                assertEquals(429, status(() -> jobs.stage(owner, submission(7).input())));
                var accepted = jobs.submitBatch(owner, batch(staged.sourceId(), 5), ignored -> {});
                assertEquals(5, accepted.size());
                assertEquals(9, jobs.list(owner).size());
                assertEquals(429, status(() -> jobs.stage(owner, submission(7).input())));
                for (var job : accepted) jobs.delete(owner, job.id());
                var replacement = jobs.stage(owner, submission(7).input());
                jobs.deleteStage(owner, replacement.sourceId());
                assertNotNull(jobs.submit(owner, submission(8)));
            } finally { release.countDown(); }
        } finally {
            jobs.close();
            jobs.generator.close();
        }
    }

    @Test
    void clueJamPreservesCallerExclusionsForAllSubmissionPaths() throws Exception {
        var jobs = new PdfJobs();
        var started = new LinkedBlockingQueue<PdfSmart10Service.Prepared>();
        var permissions = new Semaphore(0);
        jobs.generator = new PdfSmart10Service() {
            @Override Prepared prepare(Input input, UUID owner) {
                return new Prepared(new PdfSourceCache.Source(input.filename(), "hash",
                        Map.of(2, "Text from physical page two"), List.of()), null, PdfNovelty.empty());
            }

            @Override Result runJob(Prepared prepared, Consumer<Progress> progress, boolean clueJam, UUID owner)
                    throws InterruptedException {
                started.add(prepared);
                permissions.acquire();
                return new Result(null, prepared.source().filename(), "hash", "stub", 1, List.of());
            }
        };
        var owner = UUID.randomUUID();
        var exclusions = new PdfSmart10Service.Exclude(List.of("Manuelles Thema"), List.of("Router"));
        var input = new PdfSmart10Service.Input("first.pdf", "base64-not-stored", null, null, exclusions);
        try {
            var first = jobs.submit(owner, new PdfJobs.Submission(PdfJobs.Kind.CLUE_JAM, "Spiel", "Entwurf", input));
            assertTrue(Objects.requireNonNull(started.poll(5, TimeUnit.SECONDS)).exclusions().excludesWord("router"));
            jobs.submit(owner, new PdfJobs.Submission(PdfJobs.Kind.CLUE_JAM, "Spiel", "Entwurf",
                    new PdfSmart10Service.Input(null, null, null, null, exclusions), first.id()));
            var staged = jobs.stage(owner, input);
            jobs.submitBatch(owner, new PdfJobs.BatchSubmission(PdfJobs.Kind.CLUE_JAM, "Spiel", "Entwurf", null,
                    List.of(new PdfJobs.BlockSource(staged.sourceId(), 1)), exclusions), ignored -> {});
            for (int i = 0; i < 2; i++) {
                permissions.release();
                var prepared = Objects.requireNonNull(started.poll(5, TimeUnit.SECONDS));
                assertTrue(prepared.exclusions().excludesWord("ROUTER"));
                assertTrue(prepared.exclusions().hasQuestions());
            }
        } finally {
            jobs.close();
            jobs.generator.close();
        }
    }

    private static PdfJobs.BatchSubmission batch(String first, int firstCount, Object... rest) {
        var sources = new ArrayList<PdfJobs.BlockSource>();
        sources.add(new PdfJobs.BlockSource(first, firstCount));
        for (int i = 0; i < rest.length; i += 2)
            sources.add(new PdfJobs.BlockSource((String) rest[i], (Integer) rest[i + 1]));
        return new PdfJobs.BatchSubmission(PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf", null, sources, null);
    }

    private static PdfJobs.Submission submission(int number) {
        return new PdfJobs.Submission(PdfJobs.Kind.BRAIN_12, "Spiel", "Entwurf",
                new PdfSmart10Service.Input(number + ".pdf", "base64-not-stored", "2"));
    }

    private static int status(org.junit.jupiter.api.function.Executable action) {
        return assertThrows(WebApplicationException.class, action).getResponse().getStatus();
    }
}
