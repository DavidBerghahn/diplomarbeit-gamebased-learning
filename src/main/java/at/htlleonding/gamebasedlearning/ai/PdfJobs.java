package at.htlleonding.gamebasedlearning.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

@ApplicationScoped
public class PdfJobs {
    enum Kind { BRAIN_12, CLUE_JAM }
    enum Status { QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED }

    public record Submission(Kind kind, String gameTitle, String draftId, PdfSmart10Service.Input input,
                             String sourceJobId, String gameId) {
        public Submission(Kind kind, String gameTitle, String draftId, PdfSmart10Service.Input input) {
            this(kind, gameTitle, draftId, input, null, null);
        }
        public Submission(Kind kind, String gameTitle, String draftId, PdfSmart10Service.Input input, String sourceJobId) {
            this(kind, gameTitle, draftId, input, sourceJobId, null);
        }
    }

    public record StagedSource(String sourceId, int pageCount, String filename) { }
    public record BlockSource(String sourceId, int questionCount) { }
    public record BatchSubmission(Kind kind, String gameTitle, String draftId, String gameId,
                                  List<BlockSource> sources, PdfSmart10Service.Exclude exclude) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Job(String id, Kind kind, String gameTitle, String draftId, String filename, String pages, String gameId, String uploadId, int blockNumber, int blockCount, Status status, boolean canReuseSource, boolean applied,
                      Integer queuePosition, PdfSmart10Service.Progress progress,
                      PdfSmart10Service.Result result, String message) { }

    public static final int CAPACITY = 50;
    private static final int STAGE_CAPACITY = 50;
    private static final int PER_OWNER = 5;
    private static final long RESULT_TTL = Duration.ofMinutes(30).toNanos();

    private static final class Entry {
        final String id = UUID.randomUUID().toString();
        final UUID owner;
        final Kind kind;
        final String gameTitle;
        final String draftId;
        String filename;
        String pages;
        String gameId;
        String uploadId = UUID.randomUUID().toString();
        int blockNumber = 1;
        int blockCount = 1;
        boolean applied;
        Status status = Status.QUEUED;
        PdfSourceCache.Source source;
        PdfSmart10Service.Prepared prepared;
        final List<PdfSmart10Service.Exclude> previous = new ArrayList<>();
        PdfSmart10Service.Progress progress;
        PdfSmart10Service.Result result;
        String message;
        long finishedAt;

        Entry(UUID owner, Submission submission) {
            this.owner = owner;
            kind = submission.kind();
            gameTitle = submission.gameTitle();
            draftId = submission.draftId();
            gameId = submission.gameId();
        }

        boolean sameDraft(Entry other) {
            return owner.equals(other.owner) && kind == other.kind && draftId.equals(other.draftId);
        }

        boolean active() { return status == Status.QUEUED || status == Status.RUNNING; }
    }

    private record Stage(UUID owner, PdfSourceCache.Source source, String pages, long createdAt) { }

    @Inject PdfSmart10Service generator;
    private final Map<String,Stage> stages = new HashMap<>();
    private final Map<UUID,Integer> preparingStages = new HashMap<>();
    private final Map<String,Entry> entries = new LinkedHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "pdf-ai-jobs");
        thread.setDaemon(true);
        return thread;
    });
    private final ScheduledExecutorService cleanup = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "pdf-ai-job-cleanup");
        thread.setDaemon(true);
        return thread;
    });
    private boolean draining;
    private Entry running;
    private Thread worker;

    @PostConstruct
    void scheduleCleanup() { cleanup.scheduleWithFixedDelay(this::purge, 1, 1, TimeUnit.MINUTES); }

    @PreDestroy
    synchronized void close() {
        cleanup.shutdownNow();
        executor.shutdownNow();
        entries.clear();
        stages.clear();
        preparingStages.clear();
    }

    Job submit(UUID owner, Submission submission) {
        return submit(owner, submission, ignored -> {});
    }

    Job submit(UUID owner, Submission submission, java.util.function.Consumer<String> authorizeGame) {
        if (submission == null || submission.kind() == null || (submission.input() == null && submission.sourceJobId() == null)
                || !validLabel(submission.gameTitle(), 160) || !validLabel(submission.draftId(), 160))
            throw PdfSmart10Service.fail(400, "Wähle ein PDF aus und gib deinem Spiel einen Titel.");
        var entry = reserve(owner, submission, authorizeGame);
        try {
            var input = submission.input();
            String pages = submission.sourceJobId() == null ? normalizePages(input.pages()) : entry.pages;
            var prepared = submission.sourceJobId() == null
                    ? generator.prepare(new PdfSmart10Service.Input(input.filename(), input.pdfBase64(), pages,
                            input.sourceId(), input.exclude()), submission.kind() == Kind.CLUE_JAM ? null : owner)
                    : prepareFromJob(entry.source, submission);
            synchronized (this) {
                if (submission.kind() == Kind.CLUE_JAM && input != null && input.exclude() != null && submission.sourceJobId() == null)
                    prepared = new PdfSmart10Service.Prepared(prepared.source(), prepared.sourceId(), PdfNovelty.from(input.exclude()));
                entry.prepared = prepared;
                entry.source = prepared.source();
                entry.filename = prepared.source().filename();
                entry.pages = pages;
                startDrain();
                return snapshot(entry, false);
            }
        } catch (RuntimeException error) {
            synchronized (this) {
                entries.remove(entry.id);
                startDrain();
            }
            throw error;
        }
    }

    StagedSource stage(UUID owner, PdfSmart10Service.Input input) {
        if (input == null || input.sourceId() != null || input.pdfBase64() == null)
            throw PdfSmart10Service.fail(400, "Bitte ein PDF auswählen.");
        synchronized (this) {
            purge();
            int preparing = preparingStages.getOrDefault(owner, 0);
            if (usedUploads(owner) >= PER_OWNER
                    || stages.size() + preparingStages.values().stream().mapToInt(Integer::intValue).sum() >= STAGE_CAPACITY)
                throw PdfSmart10Service.fail(429, "Du kannst die KI für höchstens fünf PDFs gleichzeitig verwenden.");
            preparingStages.put(owner, preparing + 1);
        }
        boolean reserved = true;
        try {
            String pages = normalizePages(input.pages());
            var prepared = generator.prepare(new PdfSmart10Service.Input(input.filename(), input.pdfBase64(), pages), null);
            synchronized (this) {
                String id = UUID.randomUUID().toString();
                stages.put(id, new Stage(owner, prepared.source(), pages, System.nanoTime()));
                releaseStageReservation(owner);
                reserved = false;
                return new StagedSource(id, prepared.source().pageCount(), prepared.source().filename());
            }
        } finally {
            synchronized (this) {
                if (reserved) releaseStageReservation(owner);
            }
        }
    }

    private void releaseStageReservation(UUID owner) {
        preparingStages.computeIfPresent(owner, (key, count) -> count == 1 ? null : count - 1);
    }

    synchronized void deleteStage(UUID owner, String id) {
        requireStage(owner, id);
        stages.remove(id);
    }

    private Stage requireStage(UUID owner, String id) {
        Stage stage = stages.get(id);
        if (stage == null || !stage.owner().equals(owner) || System.nanoTime() - stage.createdAt() >= RESULT_TTL)
            throw PdfSmart10Service.fail(404, "Das eingelesene PDF ist nicht mehr verfügbar. Bitte wähle es erneut aus.");
        return stage;
    }

    synchronized List<Job> submitBatch(UUID owner, BatchSubmission batch, java.util.function.Consumer<String> authorizeGame) {
        purge();
        if (batch == null || batch.kind() == null || !validLabel(batch.gameTitle(), 160)
                || !validLabel(batch.draftId(), 160) || batch.sources() == null
                || batch.sources().isEmpty() || batch.sources().size() > PER_OWNER)
            throw PdfSmart10Service.fail(400, "Bitte ein bis fünf PDFs auswählen.");
        int pageCount = 0;
        int blocks = 0;
        Set<String> used = new HashSet<>();
        List<Stage> preparedSources = new ArrayList<>();
        for (BlockSource selection : batch.sources()) {
            if (selection == null || selection.sourceId() == null || !used.add(selection.sourceId())
                    || selection.questionCount() < 1 || selection.questionCount() > 5)
                throw PdfSmart10Service.fail(400, "Pro PDF können ein bis fünf Karten erstellt werden.");
            Stage stage = requireStage(owner, selection.sourceId());
            preparedSources.add(stage);
            pageCount += stage.source().pageCount();
            blocks += selection.questionCount();
        }
        if (pageCount > 200)
            throw PdfSmart10Service.fail(400, "Zusammen dürfen die PDF-Dokumente höchstens 200 Seiten haben.");
        // Every validated source already reserves a slot. The batch replaces those
        // reservations with the same number of active upload groups.
        requireCapacity(owner, 0, blocks);
        if (batch.gameId() != null) authorizeGame.accept(batch.gameId());
        PdfNovelty exclude = PdfNovelty.from(batch.exclude());
        var submission = new Submission(batch.kind(), batch.gameTitle(), batch.draftId(), null, null, batch.gameId());
        List<Entry> accepted = new ArrayList<>();
        for (int i = 0; i < preparedSources.size(); i++) {
            var stage = preparedSources.get(i);
            String uploadId = UUID.randomUUID().toString();
            int count = batch.sources().get(i).questionCount();
            for (int n = 1; n <= count; n++) {
                var entry = new Entry(owner, submission);
                entry.source = stage.source();
                entry.filename = stage.source().filename();
                entry.pages = stage.pages();
                entry.prepared = new PdfSmart10Service.Prepared(entry.source, null, exclude);
                entry.uploadId = uploadId;
                entry.blockNumber = n;
                entry.blockCount = count;
                capturePrevious(entry);
                accepted.add(entry);
            }
        }
        for (Entry entry : accepted) entries.put(entry.id, entry);
        used.forEach(stages::remove);
        startDrain();
        return accepted.stream().map(entry -> snapshot(entry, false)).toList();
    }

    private long usedUploads(UUID owner) {
        long active = entries.values().stream().filter(entry -> entry.owner.equals(owner) && entry.active())
                .map(entry -> entry.uploadId).distinct().count();
        long staged = stages.values().stream().filter(stage -> stage.owner().equals(owner)).count();
        return active + staged + preparingStages.getOrDefault(owner, 0);
    }

    private void requireCapacity(UUID owner, int uploads, int blocks) {
        if (usedUploads(owner) + uploads > PER_OWNER)
            throw PdfSmart10Service.fail(429, "Du kannst die KI für höchstens fünf PDFs gleichzeitig verwenden.");
        if (entries.size() + blocks > CAPACITY)
            throw PdfSmart10Service.fail(429, "Die KI ist gerade ausgelastet. Entferne abgeschlossene Erstellungen oder versuche es später erneut.");
    }

    private static String normalizePages(String pages) {
        if (pages == null || pages.isBlank()) return null;
        return pages.strip().replaceAll("\\s*([,-])\\s*", "$1");
    }

    public static void validateDraftId(String draftId) {
        if (draftId != null && !validLabel(draftId, 160))
            throw PdfSmart10Service.fail(400, "Das Spiel konnte nicht zugeordnet werden. Bitte öffne es erneut.");
    }

    public void bindDraft(UUID owner, String draftId, String gameId) {
        bindDraft(owner, draftId, gameId, List.of());
    }

    public synchronized void bindDraft(UUID owner, String draftId, String gameId, List<String> importedJobIds) {
        purge();
        for (Entry entry : entries.values()) {
            if (!entry.owner.equals(owner)) continue;
            if (entry.gameId == null && entry.draftId.equals(draftId)) entry.gameId = gameId;
            if (entry.status == Status.COMPLETED && gameId.equals(entry.gameId)
                    && importedJobIds.contains(entry.id)) entry.applied = true;
        }
    }

    private static boolean validLabel(String value, int limit) {
        return value != null && !value.isBlank() && value.length() <= limit;
    }

    private synchronized Entry reserve(UUID owner, Submission submission, java.util.function.Consumer<String> authorizeGame) {
        purge();
        requireCapacity(owner, 1, 1);
        var entry = new Entry(owner, submission);
        if (submission.sourceJobId() != null) {
            Entry origin = owned(owner, submission.sourceJobId());
            if (!entry.sameDraft(origin) || origin.source == null)
                throw PdfSmart10Service.fail(404, "Das eingelesene PDF ist nicht mehr verfügbar. Bitte wähle es erneut aus.");
            if (entry.gameId != null && origin.gameId != null && !entry.gameId.equals(origin.gameId))
                throw PdfSmart10Service.fail(400, "Dieses PDF gehört zu einem anderen Spiel.");
            if (entry.gameId == null) entry.gameId = origin.gameId;
            entry.source = origin.source;
            entry.pages = origin.pages;
        }
        if (entry.gameId != null) authorizeGame.accept(entry.gameId);
        capturePrevious(entry);
        entries.put(entry.id, entry);
        return entry;
    }

    private void capturePrevious(Entry entry) {
        for (Entry other : entries.values()) {
            if (entry.sameDraft(other) && other.status == Status.COMPLETED)
                entry.previous.add(excludeResult(other.result));
        }
    }

    private static PdfSmart10Service.Prepared prepareFromJob(PdfSourceCache.Source source, Submission submission) {
        var input = submission.input();
        if (input != null && (input.filename() != null || input.pdfBase64() != null
                || input.pages() != null || input.sourceId() != null))
            throw PdfSmart10Service.fail(400, "Für weitere Karten aus demselben PDF wird der bisherige Seitenbereich verwendet.");
        var exclusions = input != null ? input.exclude() : null;
        return new PdfSmart10Service.Prepared(source, null, PdfNovelty.from(exclusions));
    }

    private static PdfSmart10Service.Exclude excludeResult(PdfSmart10Service.Result result) {
        var proposal = result.proposal();
        if (proposal == null) return new PdfSmart10Service.Exclude(List.of(), List.of());
        var statements = new ArrayList<String>();
        proposal.path("cards").forEach(card -> statements.add(card.path(card.has("word") ? "word" : "statement").asText()));
        return new PdfSmart10Service.Exclude(List.of(proposal.path("question").asText()), List.copyOf(statements));
    }

    synchronized List<Job> list(UUID owner) {
        purge();
        return entries.values().stream().filter(entry -> entry.owner.equals(owner) && entry.filename != null)
                .map(entry -> snapshot(entry, false)).toList();
    }

    synchronized Job get(UUID owner, String id) {
        return snapshot(owned(owner, id), true);
    }

    synchronized void delete(UUID owner, String id) {
        Entry entry = owned(owner, id);
        entries.remove(id);
        if (entry.active()) {
            finish(entry, Status.CANCELLED, null, null);
            if (entry == running) worker.interrupt();
            else startDrain();
        }
    }

    private Entry owned(UUID owner, String id) {
        purge();
        Entry entry = entries.get(id);
        if (entry == null || !entry.owner.equals(owner) || entry.filename == null)
            throw PdfSmart10Service.fail(404, "Diese KI-Erstellung ist nicht mehr verfügbar.");
        return entry;
    }

    private Job snapshot(Entry entry, boolean includeResult) {
        Integer position = null;
        if (entry.status == Status.QUEUED) {
            position = 1;
            for (Entry other : entries.values()) {
                if (other == entry) break;
                if (other.status == Status.QUEUED) position++;
            }
        }
        return new Job(entry.id, entry.kind, entry.gameTitle, entry.draftId, entry.filename, entry.pages, entry.gameId, entry.uploadId, entry.blockNumber, entry.blockCount, entry.status, entry.source != null, entry.applied, position,
                entry.progress, includeResult ? entry.result : null, entry.message);
    }

    private synchronized void startDrain() {
        if (!draining && !executor.isShutdown()) {
            draining = true;
            executor.execute(this::drain);
        }
    }

    private void drain() {
        while (true) {
            Entry entry;
            PdfSmart10Service.Prepared prepared;
            List<PdfSmart10Service.Exclude> previous;
            synchronized (this) {
                entry = entries.values().stream().filter(item -> item.status == Status.QUEUED).findFirst().orElse(null);
                if (entry == null || entry.prepared == null || executor.isShutdown()) {
                    draining = false;
                    return;
                }
                prepared = entry.prepared;
                entry.prepared = null;
                previous = List.copyOf(entry.previous);
                entry.previous.clear();
                running = entry;
                worker = Thread.currentThread();
            }

            try {
                if (!previous.isEmpty()) prepared = new PdfSmart10Service.Prepared(prepared.source(),
                        prepared.sourceId(), prepared.exclusions().withPrevious(previous));
                var result = generator.runJob(prepared, progress -> updateProgress(entry, progress),
                        entry.kind == Kind.CLUE_JAM, entry.owner);
                finish(entry, Status.COMPLETED, result, null);
            } catch (InterruptedException error) {
                finish(entry, Status.CANCELLED, null, null);
            } catch (WebApplicationException error) {
                Object entity = error.getResponse().getEntity();
                String message = entity instanceof Map<?,?> data ? String.valueOf(data.get("message"))
                        : "Die KI-Generierung ist fehlgeschlagen.";
                finish(entry, Status.FAILED, null, message);
            } catch (RuntimeException error) {
                finish(entry, Status.FAILED, null, "Die KI-Generierung ist fehlgeschlagen.");
            } finally {
                synchronized (this) {
                    running = null;
                    worker = null;
                    Thread.interrupted();
                }
            }
        }
    }

    private synchronized void updateProgress(Entry entry, PdfSmart10Service.Progress progress) {
        if (!entry.active()) return;
        entry.status = Status.RUNNING;
        entry.progress = progress;
    }

    private synchronized void finish(Entry entry, Status status, PdfSmart10Service.Result result, String message) {
        if (!entry.active()) return;
        entry.prepared = null;
        if (status == Status.COMPLETED) {
            var excluded = excludeResult(result);
            // Capture the successful block before the result row can be deleted.
            for (Entry next : entries.values()) {
                if (next != entry && next.status == Status.QUEUED && entry.sameDraft(next))
                    next.previous.add(excluded);
            }
        }
        if (status != Status.COMPLETED) entry.source = null;
        entry.previous.clear();
        entry.result = result;
        entry.message = message;
        entry.status = status;
        entry.finishedAt = System.nanoTime();
    }

    private synchronized void purge() {
        long now = System.nanoTime();
        entries.values().removeIf(entry -> !entry.active() && now - entry.finishedAt >= RESULT_TTL);
        stages.values().removeIf(stage -> now - stage.createdAt() >= RESULT_TTL);
    }
}
