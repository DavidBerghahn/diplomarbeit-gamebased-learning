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

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Job(String id, Kind kind, String gameTitle, String draftId, String filename, String pages, String gameId, Status status, boolean canReuseSource, boolean applied,
                      Integer queuePosition, PdfSmart10Service.Progress progress,
                      PdfSmart10Service.Result result, String message) { }

    private static final int CAPACITY = 24;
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

    @Inject PdfSmart10Service generator;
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
    }

    Job submit(UUID owner, Submission submission) {
        return submit(owner, submission, ignored -> {});
    }

    Job submit(UUID owner, Submission submission, java.util.function.Consumer<String> authorizeGame) {
        if (submission == null || submission.kind() == null || (submission.input() == null && submission.sourceJobId() == null)
                || !validLabel(submission.gameTitle(), 160) || !validLabel(submission.draftId(), 160))
            throw PdfSmart10Service.fail(400, "Spieltyp, Spieltitel, Entwurf und PDF-Quelle sind erforderlich.");
        var entry = reserve(owner, submission, authorizeGame);
        try {
            var input = submission.input();
            String pages = submission.sourceJobId() == null ? normalizePages(input.pages()) : entry.pages;
            var prepared = submission.sourceJobId() == null
                    ? generator.prepare(new PdfSmart10Service.Input(input.filename(), input.pdfBase64(), pages,
                            input.sourceId(), input.exclude()), submission.kind() == Kind.CLUE_JAM ? null : owner)
                    : prepareFromJob(entry.source, submission);
            synchronized (this) {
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

    private static String normalizePages(String pages) {
        if (pages == null || pages.isBlank()) return null;
        return pages.strip().replaceAll("\\s*([,-])\\s*", "$1");
    }

    public static void validateDraftId(String draftId) {
        if (draftId != null && !validLabel(draftId, 160))
            throw PdfSmart10Service.fail(400, "Ungültige Entwurfs-ID.");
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
        if (entries.values().stream().filter(entry -> entry.owner.equals(owner) && entry.active()).count() >= PER_OWNER)
            throw PdfSmart10Service.fail(429, "Pro Konto sind höchstens fünf aktive PDF-Aufträge möglich.");
        if (entries.size() >= CAPACITY)
            throw PdfSmart10Service.fail(429, "Die PDF-Warteschlange ist voll. Bitte abgeschlossene Aufträge entfernen oder später erneut versuchen.");
        var entry = new Entry(owner, submission);
        if (submission.sourceJobId() != null) {
            Entry origin = owned(owner, submission.sourceJobId());
            if (!entry.sameDraft(origin) || origin.source == null)
                throw PdfSmart10Service.fail(404, "PDF-Auftragsquelle nicht gefunden.");
            if (entry.gameId != null && origin.gameId != null && !entry.gameId.equals(origin.gameId))
                throw PdfSmart10Service.fail(400, "Quellauftrag und Zielspiel gehören nicht zusammen.");
            if (entry.gameId == null) entry.gameId = origin.gameId;
            entry.source = origin.source;
            entry.pages = origin.pages;
        }
        if (entry.gameId != null) authorizeGame.accept(entry.gameId);
        if (entry.kind == Kind.BRAIN_12) {
            for (Entry other : entries.values()) {
                if (entry.sameDraft(other) && other.status == Status.COMPLETED)
                    entry.previous.add(excludeResult(other.result));
            }
        }
        entries.put(entry.id, entry);
        return entry;
    }

    private static PdfSmart10Service.Prepared prepareFromJob(PdfSourceCache.Source source, Submission submission) {
        var input = submission.input();
        if (input != null && (input.filename() != null || input.pdfBase64() != null
                || input.pages() != null || input.sourceId() != null))
            throw PdfSmart10Service.fail(400, "Zu einer PDF-Auftragsquelle bitte keinen Upload oder Seitenbereich angeben.");
        var exclusions = submission.kind() == Kind.BRAIN_12 && input != null ? input.exclude() : null;
        return new PdfSmart10Service.Prepared(source, null, PdfNovelty.from(exclusions));
    }

    private static PdfSmart10Service.Exclude excludeResult(PdfSmart10Service.Result result) {
        var proposal = result.proposal();
        if (proposal == null) return new PdfSmart10Service.Exclude(List.of(), List.of());
        var statements = new ArrayList<String>();
        proposal.path("cards").forEach(card -> statements.add(card.path("statement").asText()));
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
            throw PdfSmart10Service.fail(404, "PDF-Auftrag nicht gefunden.");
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
        return new Job(entry.id, entry.kind, entry.gameTitle, entry.draftId, entry.filename, entry.pages, entry.gameId, entry.status, entry.source != null, entry.applied, position,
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
        if (status == Status.COMPLETED && entry.kind == Kind.BRAIN_12) {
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
    }
}
