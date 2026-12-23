package at.htlleonding.gamebasedlearning.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.annotation.PreDestroy;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import com.fasterxml.jackson.core.JsonToken;
import java.util.regex.Pattern;

@ApplicationScoped
public class PdfSmart10Service {
    private static final int CARDS = 12;
    private static final int CLUE_CARDS = 6;
    private static final int MAX_WORD_CHARS = 48;
    private static final Pattern CLUE_WORD = Pattern.compile(
            "[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}’'+#-]*(?: [\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}’'+#-]*){0,2}");
    private static final int MAX_BATCHES = 6;
    private static final int MAX_PDF_BYTES = 10 * 1024 * 1024;
    private static final int MAX_BASE64_CHARS = 4 * ((MAX_PDF_BYTES + 2) / 3);
    private static final int MAX_PDF_PAGES = 200;
    private static final int CONTEXT = 16_384;
    private static final int OUTPUT = 4_096;
    private static final int TARGET_EXCERPT_BYTES = 4_096;
    private static final int MAX_EXCERPT_BYTES = 7_000;
    private static final int MIN_SOURCE_CHARS = 12;
    private static final int MAX_CLUE_CANDIDATES = 32;
    private static final Pattern PDF_WORD = Pattern.compile("[\\p{L}][\\p{L}\\p{M}\\p{N}+#-]*");
    private static final Set<String> COMMON_WORDS = Set.of(
            "aber", "auch", "beim", "dabei", "damit", "dann", "dass", "deine", "denn", "diese",
            "dieser", "dieses", "durch", "eine", "einem", "einen", "einer", "etwa", "hier",
            "ihre", "immer", "kann", "keine", "mehr", "muss", "nach", "nicht", "noch",
            "oder", "ohne", "sehr", "sich", "sind", "über", "unter", "viele", "wann", "weil",
            "weitere", "welche", "wenn", "werden", "wieder", "wird", "wurde", "zwischen");
    private static final String CLUE_BATCH_TITLE = "Clue Jam zum PDF-Lernstoff";
    private static final String CLUE_BATCH_THEME = "Begriffe aus dem PDF-Lernstoff";
    private static final String BATCH_TITLE = "Smart10 zum PDF-Lernstoff";
    private static final String BATCH_QUESTION = "Welche Aussagen zum ausgewählten PDF-Lernstoff treffen zu?";
    private static final int MAX_TEXT_BYTES = 36_000;

    @Inject ObjectMapper mapper;
    java.util.function.Supplier<List<Boolean>> truthPlanner = PdfSmart10Service::randomTruthPlan;
    Consumer<String> followUpDiagnostics; // Optional in the local benchmark only.
    @ConfigProperty(name="gamebased.ollama.enabled", defaultValue="false") boolean enabled;
    @ConfigProperty(name="gamebased.ollama.url") String baseUrl;
    @ConfigProperty(name="gamebased.ollama.model") String model;
    @ConfigProperty(name="gamebased.ollama.timeout-seconds", defaultValue="600") int timeout;
    @ConfigProperty(name="gamebased.ollama.num-thread", defaultValue="0") int numThread;
    private final Semaphore slot = new Semaphore(1, true);
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "pdf-ai-deadline");
        thread.setDaemon(true);
        return thread;
    });
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    public record Exclude(List<String> questions, List<String> statements) { }
    public record Input(String filename, String pdfBase64, String pages, String sourceId, Exclude exclude) {
        public Input(String filename, String pdfBase64, String pages) {
            this(filename, pdfBase64, pages, null, null);
        }
    }
    public record Result(JsonNode proposal, String filename, String sha256, String model, double seconds,
                         List<String> warnings, @JsonInclude(JsonInclude.Include.NON_NULL) String sourceId) {
        public Result(JsonNode proposal, String filename, String sha256, String model, double seconds, List<String> warnings) {
            this(proposal, filename, sha256, model, seconds, warnings, null);
        }
    }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Progress(String stage, int cards, Integer batch, Integer batches, Boolean retry) {
        public Progress(String stage, int cards) { this(stage, cards, null, null, null); }
    }

    enum BenchmarkMode { AUTO, SINGLE, THREE }

    private record SourcePassage(int id, int page, String quote) { }

    private record Extraction(Map<Integer,String> pages, List<Integer> skipped, int pageCount) { }

    record Batch(Map<Integer,String> pages, int first, int size) { }

    static final class InvalidProposal extends WebApplicationException {
        InvalidProposal(String message) {
            super(Response.status(502).entity(Map.of("message", message)).build());
        }
    }

    private final PdfSourceCache sources = new PdfSourceCache();

    @jakarta.annotation.PostConstruct
    void scheduleSourceCleanup() {
        deadlines.scheduleWithFixedDelay(sources::purge, 1, 1, TimeUnit.MINUTES);
    }

    @PreDestroy
    void close() { deadlines.shutdownNow(); sources.clear(); }

    static WebApplicationException fail(int status, String message) {
        return new WebApplicationException(Response.status(status).entity(Map.of("message",message)).build());
    }
    public Result generate(Input input) {
        return generate(input, null);
    }
    public Result generate(Input input, Consumer<Progress> progress) {
        return generate(input, progress, BenchmarkMode.AUTO);
    }

    // Package-private for the opt-in A/B benchmark. The resource always uses AUTO.
    Result generate(Input input, Consumer<Progress> progress, BenchmarkMode mode) {
        return generate(input, progress, mode, false);
    }

    Result generateClueJam(Input input, Consumer<Progress> progress) {
        return generate(input, progress, BenchmarkMode.AUTO, true);
    }

    Result generateFromSource(Input input, Consumer<Progress> progress, UUID owner) {
        return generate(input, progress, BenchmarkMode.AUTO, false, owner);
    }

    void deleteSource(String id, UUID owner) {
        sources.delete(id, owner);
    }

    private Result generate(Input input, Consumer<Progress> progress, BenchmarkMode mode, boolean clueJam) {
        return generate(input, progress, mode, clueJam, null);
    }

    private Result generate(Input input, Consumer<Progress> progress, BenchmarkMode mode, boolean clueJam, UUID owner) {
        checkInput(input, owner);
        if (!tryModelSlot()) throw fail(429,"Die KI bearbeitet bereits einen Auftrag. Bitte später erneut versuchen.");
        long start = System.nanoTime();
        try {
            report(progress, "EXTRACTING", 0);
            return generatePrepared(prepare(input, owner), progress, mode, clueJam, owner, start);
        } finally { slot.release(); }
    }

    private boolean tryModelSlot() {
        try {
            return slot.tryAcquire(0, TimeUnit.SECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw fail(503, "Die KI-Anfrage wurde unterbrochen.");
        }
    }

    record Prepared(PdfSourceCache.Source source, String sourceId, PdfNovelty exclusions) { }

    Prepared prepare(Input input, UUID owner) {
        checkInput(input, owner);
        return new Prepared(input.sourceId() == null ? readUpload(input) : sources.get(input.sourceId(), owner),
                input.sourceId(), owner == null ? PdfNovelty.empty() : PdfNovelty.from(input.exclude()));
    }

    Result runJob(Prepared prepared, Consumer<Progress> progress, boolean clueJam, UUID owner) throws InterruptedException {
        slot.acquire();
        try {
            report(progress, "EXTRACTING", 0);
            return generatePrepared(prepared, progress, BenchmarkMode.AUTO, clueJam, clueJam ? null : owner, System.nanoTime());
        } finally { slot.release(); }
    }

    private void checkInput(Input input, UUID owner) {
        if (!enabled) throw fail(503,"Die PDF-KI ist auf diesem Server noch nicht eingerichtet.");
        if (input == null) throw fail(400, "Bitte eine PDF-Datei mit höchstens 10 MiB auswählen.");
        boolean reuse = input.sourceId() != null;
        if (reuse && (owner == null || input.filename() != null || input.pdfBase64() != null || input.pages() != null))
            throw fail(400, "Zu einer PDF-Quellen-ID bitte keinen neuen Upload oder Seitenbereich angeben.");
        if (!reuse && (input.filename()==null || !input.filename().toLowerCase(Locale.ROOT).endsWith(".pdf")
                || input.filename().length()>200 || input.pdfBase64()==null || input.pdfBase64().length()>MAX_BASE64_CHARS))
            throw fail(400,"Bitte eine PDF-Datei mit höchstens 10 MiB auswählen.");
    }

    private Result generatePrepared(Prepared prepared, Consumer<Progress> progress, BenchmarkMode mode,
                                    boolean clueJam, UUID owner, long start) {
        var source = prepared.source();
        var exclusions = prepared.exclusions();
        boolean reuse = prepared.sourceId() != null;
        try {
            var pages = source.pages();
            List<Boolean> truthPlan = clueJam ? List.of() : List.copyOf(truthPlanner.get());
            JsonNode schema=mapper.readTree(resource("smart10.schema.json"));
            String systemTemplate = resource("smart10-system.txt");
            String system = systemTemplate.replace("{{SOURCE_RULES}}", """
                    Jede Karte braucht die physische PDF-Seite und ein WÖRTLICHES, vollständiges Zitat
                    dieser Seite, das die Lösung belegt oder die falsche Aussage klar widerlegt.
                    Erfinde niemals Zitate oder Seiten. Benutze nur die markierten ausgewählten Seiten.""").replace("{{CARD_RULES}}", """
                    Erzeuge genau eine zentrale Smart10-Frage mit 12 inhaltlich unterschiedlichen Aussagen:
                    Positionen sind 1 bis 12. Verwende die vorgegebenen Wahr/Falsch-Werte; die Antwort muss zum Inhalt passen.""");
            String batchSystem = clueJam ? resource("clue-jam-system.txt") : systemTemplate.replace("{{CARD_RULES}}",
                    "Erzeuge nur die geforderten Kartenpositionen mit den vorgegebenen Wahr/Falsch-Werten.")
                    .replace("{{SOURCE_RULES}}", """
                            Wähle für jede Karte eine nummerierte Quellenstelle [ID] aus diesem Abschnitt,
                            die die Aussage belegt oder widerlegt. Gib in sourceId nur deren Zahl aus.
                            Erfinde keine IDs. Gib keine Seitenzahl und kein abgeschriebenes Zitat aus.""");
            String fullPrompt = truthInstructions(truthPlan, positions(new Batch(pages, 1, CARDS))) + singlePrompt(excerpt(pages), schema);
            boolean singleFits = fits(system, fullPrompt);
            if (mode == BenchmarkMode.SINGLE && !singleFits)
                throw fail(400, "Der Auszug überschreitet das Kontextbudget einer Einzelanfrage.");
            int totalCards = clueJam ? CLUE_CARDS : CARDS;
            boolean followUp = !clueJam && mode == BenchmarkMode.AUTO && owner != null
                    && (reuse || exclusions.hasExclusions());
            boolean sourced = clueJam || mode == BenchmarkMode.THREE || !singleFits || followUp;
            List<Batch> batches = switch (mode) {
                case THREE -> allocateCards(planThreeChunks(pages), CARDS);
                case SINGLE, AUTO -> sourced ? planBatches(pages, totalCards) : List.of(new Batch(pages, 1, CARDS));
            };
            if (followUp) {
                if (singleFits && bytes(excerpt(pages)) <= TARGET_EXCERPT_BYTES)
                    batches = List.of(new Batch(pages, 1, 4), new Batch(pages, 5, 4), new Batch(pages, 9, 4));
                else batches = smallerFollowUpGroups(batches);
            }
            boolean multiple = batches.size() > 1;
            boolean newHeading = exclusions.hasQuestions() || followUp || (!clueJam && reuse);
            boolean heading = !sourced || (clueJam && !multiple) || newHeading;
            List<Map<Integer,SourcePassage>> batchSources = new ArrayList<>();
            for (int i = 0; i < batches.size(); i++) {
                var sources = sourced ? sourcePassages(batches.get(i), i + 1, followUp) : Map.<Integer,SourcePassage>of();
                batchSources.add(sources);
            }
            List<Map<String,SourcePassage>> clueCandidates = clueJam
                    ? clueCandidates(batches, batchSources, exclusions) : List.of();
            for (int i = 0; sourced && !followUp && i < batches.size(); i++) {
                var candidates = clueJam ? clueCandidates.get(i).keySet() : Set.<String>of();
                // The retry prompt is the longer variant. Check all batches before contacting Ollama.
                String prompt = truthInstructions(truthPlan, positions(batches.get(i))) + batchPrompt(batches.get(i), batchSources.get(i), true, clueJam, heading && i == 0, newHeading, candidates);
                // Reserve up to four bytes per question character and space for its label.
                int questionBytes = newHeading && i > 0 ? 1625 : 0;
                if (bytes(batchSystem) + bytes(prompt) + questionBytes + OUTPUT + 512 > CONTEXT)
                    throw fail(400, "Ein Textabschnitt ist zu lang für die KI. Bitte weniger Seiten auswählen.");
            }
            URI endpoint = endpoint();
            ObjectNode proposal = mapper.createObjectNode();
            if (clueJam) {
                proposal.put("kind", "CLUE_JAM");
                if (multiple && !newHeading) proposal.put("title", CLUE_BATCH_TITLE).put("question", CLUE_BATCH_THEME);
            } else if (sourced && !newHeading) proposal.put("title", BATCH_TITLE).put("question", BATCH_QUESTION);
            ArrayNode cards = proposal.putArray("cards");
            Set<String> statements = new HashSet<>();
            int seedBase = followUp ? ThreadLocalRandom.current().nextInt(100_000, 1_000_000_000) : 42;
            List<String> acceptedStatements = new ArrayList<>();
            report(progress, "PREPARING", 0);
            for (int i = 0; i < batches.size(); i++) {
                Batch batch = batches.get(i);
                Integer batchNumber = multiple ? i + 1 : null;
                Integer batchCount = multiple ? batches.size() : null;
                int[] visible = {cards.size()};
                int accepted = cards.size();
                if (multiple) report(progress, "GENERATING", accepted, batchNumber, batchCount, null);
                var sources = batchSources.get(i);
                var candidates = clueJam ? clueCandidates.get(i) : Map.<String,SourcePassage>of();
                boolean batchHeading = heading && i == 0;
                if (followUp) {
                    var partial = new TreeMap<Integer,JsonNode>();
                    List<String> rejected = new ArrayList<>();
                    String retryReason = null;
                    for (int attempt = 0; attempt < 4; attempt++) {
                        List<Integer> missing = positions(batch).stream().filter(position -> !partial.containsKey(position)).toList();
                        boolean needsHeading = batchHeading && !proposal.has("question");
                        if (missing.isEmpty() && !needsHeading) break;
                        boolean retry = attempt > 0;
                        Boolean retryFlag = retry ? Boolean.TRUE : null;
                        if (retry) report(progress, "GENERATING", visible[0], batchNumber, batchCount, retryFlag);
                        var sourceChoices = selectFollowUpSources(sources, missing, exclusions, acceptedStatements,
                                cards, partial, attempt);
                        Map<Integer,SourcePassage> offered = new LinkedHashMap<>();
                        sourceChoices.values().forEach(ids -> ids.forEach(id -> offered.put(id, sources.get(id))));
                        var format = format(schema, missing, needsHeading, offered, Map.of(), truthPlan);
                        var tuples = format.path("properties").path("cards").path("items");
                        for (int n = 0; n < missing.size(); n++) {
                            var ids = (ArrayNode) tuples.get(n).path("properties").path("sourceId").path("enum");
                            ids.removeAll();
                            sourceChoices.get(missing.get(n)).forEach(ids::add);
                        }
                        String instructions = truthInstructions(truthPlan, missing) + batchPrompt(batch, offered, retry, false, needsHeading, true, Set.of(), missing);
                        if (!needsHeading) instructions = "\nGemeinsame Frage: " + proposal.path("question").asText() + "\n" + instructions;
                        String focus = "Nur Positionen " + missing + ": neue belegte Fakten. Wahr: andere Aspekte. Falsch: ein anderes konkretes Detail.\n";
                        int room = CONTEXT - OUTPUT - 512 - bytes(batchSystem) - bytes(instructions) - bytes(focus);
                        if (room < 0) throw fail(400, "Die ausgewählten Quellenstellen passen nicht in das KI-Kontextbudget.");
                        instructions = focus + exclusions.addRetryContext(instructions, acceptedStatements, rejected, retryReason, room);
                        int alreadyAccepted = partial.size();
                        try {
                            var raw = request(endpoint, format, batchSystem, instructions, start, seedBase + i * 4 + attempt,
                                    progress == null ? null : count -> {
                                        visible[0] = Math.max(visible[0], accepted + alreadyAccepted + Math.min(missing.size(), count));
                                        report(progress, "GENERATING", visible[0], batchNumber, batchCount, retryFlag);
                                    });
                            if (needsHeading) {
                                validateHeading(raw);
                                exclusions.validate(raw.path("question").asText(), mapper.createArrayNode(), List.of());
                                proposal.set("title", raw.path("title"));
                                proposal.set("question", raw.path("question"));
                            }
                            if (!raw.path("cards").isArray())
                                throw new InvalidProposal("Die KI hat keine Kartengruppe geliefert.");
                            retryReason = "Ersetze nur fehlende Positionen durch neue, belegte und unterschiedliche Aussagen.";
                            for (JsonNode card : raw.path("cards")) {
                                int position = card.path("position").asInt();
                                if (!missing.contains(position) || partial.containsKey(position)) continue;
                                var one = mapper.createArrayNode().add(card);
                                try {
                                    if (!card.path("sourceId").isInt() || !sourceChoices.get(position).contains(card.path("sourceId").intValue()))
                                        throw new InvalidProposal("Quellen-ID ist für diese Position nicht zugelassen.");
                                    resolveSources(one, offered);
                                    var checked = new HashSet<>(statements);
                                    validateCards(one, batch.pages(), position, 1, checked, new ArrayList<>(), true, truthPlan);
                                    exclusions.validate(null, one, acceptedStatements);
                                    partial.put(position, card);
                                    statements = checked;
                                    acceptedStatements.add(card.path("statement").asText());
                                } catch (InvalidProposal error) {
                                    diagnoseFollowUp(position, error);
                                    String statement = card.path("statement").asText();
                                    if (!statement.isBlank() && statement.length() <= 400 && !rejected.contains(statement))
                                        rejected.add(statement);
                                }
                            }
                        } catch (InvalidProposal error) {
                            diagnoseFollowUp(null, error);
                            Object entity = error.getResponse().getEntity();
                            retryReason = entity instanceof Map<?,?> details ? String.valueOf(details.get("message")) : "Ungültige Kartengruppe.";
                        }
                        if (partial.size() == batch.size() && proposal.has("question")) break;
                    }
                    if (partial.size() != batch.size() || !proposal.has("question"))
                        throw new InvalidProposal("Die KI konnte nicht alle zwölf neuen, belegten Aussagen erzeugen. Der ausgewählte Lernstoff enthält möglicherweise zu wenige unterschiedliche Fakten.");
                    partial.values().forEach(cards::add);
                    if (visible[0] < cards.size()) report(progress, "GENERATING", cards.size(), batchNumber, batchCount, null);
                    continue;
                }

                ObjectNode format = format(schema, batch, batchHeading, sources, candidates, truthPlan);
                for (int attempt = 0; attempt < 2; attempt++) {
                    boolean retry = attempt > 0;
                    Boolean retryFlag = retry ? Boolean.TRUE : null;
                    if (retry) report(progress, "GENERATING", visible[0], batchNumber, batchCount, retryFlag);
                    String instructions = sourced
                            ? truthInstructions(truthPlan, positions(batch)) + batchPrompt(batch, sources, retry, clueJam, batchHeading, newHeading, candidates.keySet()) : fullPrompt;
                    String systemPrompt = sourced ? batchSystem : system;
                    if (sourced && newHeading && !batchHeading) {
                        String questionContext = "\nGemeinsame Frage: " + proposal.path("question").asText() + "\n";
                        instructions = questionContext + instructions;
                    }
                    if (owner != null || clueJam) instructions = exclusions.addPromptContext(instructions, acceptedStatements,
                            CONTEXT - OUTPUT - 512 - bytes(systemPrompt) - bytes(instructions));
                    try {
                        var raw = request(endpoint, format, systemPrompt, instructions, start, 42 + attempt,
                                progress == null ? null : count -> {
                                    visible[0] = Math.max(visible[0], accepted + Math.min(batch.size(), count));
                                    report(progress, "GENERATING", visible[0], batchNumber, batchCount, retryFlag);
                                });
                        Set<String> candidateStatements = new HashSet<>(statements);
                        if (batchHeading) validateHeading(raw);
                        JsonNode batchCards = raw == null ? MissingNode.getInstance() : raw.path("cards");
                        if (clueJam) resolveClueSources(batchCards, candidates);
                        else if (sourced) resolveSources(batchCards, sources);
                        if (clueJam) validateClueCards(batchCards, batch.pages(), batch.first(), batch.size(), candidateStatements);
                        else validateCards(batchCards, batch.pages(), batch.first(), batch.size(),
                                candidateStatements, new ArrayList<>(), sourced, truthPlan);
                        if (clueJam) exclusions.validateClue(batchHeading ? raw.path("question").asText() : null, batchCards);
                        else if (owner != null) exclusions.validate(batchHeading ? raw.path("question").asText() : null,
                                batchCards, acceptedStatements);
                        if (batchHeading) {
                            proposal.set("title", raw.path("title"));
                            proposal.set("question", raw.path("question"));
                        }
                        cards.addAll((ArrayNode) batchCards);
                        if (owner != null) batchCards.forEach(card -> acceptedStatements.add(card.path("statement").asText()));
                        statements = candidateStatements;
                        if (multiple && visible[0] < cards.size())
                            report(progress, "GENERATING", cards.size(), batchNumber, batchCount, retryFlag);
                        break;
                    } catch (InvalidProposal error) {
                        if (attempt > 0) throw error;
                    }
                }
            }
            remaining(start);
            report(progress, "VALIDATING", totalCards);
            List<String> warnings;
            if (clueJam) {
                validateHeading(proposal);
                validateClueCards(cards, pages, 1, CLUE_CARDS, new HashSet<>());
                exclusions.validateClue(proposal.path("question").asText(), cards);
                warnings = new ArrayList<>();
            } else {
                validateCards(cards, pages, 1, CARDS, new HashSet<>(), new ArrayList<>(), false, truthPlan);
                shuffleBrainCards(cards);
                warnings = validate(proposal, pages);
                if (owner != null) exclusions.validate(proposal.path("question").asText(), cards, List.of());
            }
            if (!source.skipped().isEmpty())
                warnings.addFirst("PDF-Seiten ohne ausreichend auslesbaren Text übersprungen: "
                        + String.join(", ", source.skipped().stream().map(String::valueOf).toList()) + ".");
            remaining(start);
            String sourceId = owner == null ? null : sources.retain(prepared.sourceId(), owner, source);
            return new Result(proposal, source.filename(), source.sha256(), model, (System.nanoTime()-start)/1e9, warnings, sourceId);
        } catch(CancellationException error) { throw fail(503,"Die KI-Anfrage wurde unterbrochen."); }
        catch(WebApplicationException error) { throw error; }
        catch(InterruptedException error) { Thread.currentThread().interrupt(); throw fail(503,"Die KI-Anfrage wurde unterbrochen."); }
        catch(HttpTimeoutException error) { throw timeoutError(); }
        catch(java.net.ConnectException error) { throw fail(503,"Ollama ist nicht erreichbar. Bitte den lokalen Ollama-Dienst starten."); }
        catch(IOException error) { throw fail(502,"Die KI-Antwort konnte nicht gelesen werden oder Ollama ist nicht erreichbar."); }
        catch(Exception error) { throw fail(502,"Die KI konnte keinen gültigen Vorschlag erzeugen."); }
    }

    static List<Boolean> randomTruthPlan() {
        var random = ThreadLocalRandom.current();
        List<Boolean> plan = new ArrayList<>(CARDS);
        do {
            plan.clear();
            for (int i = 0; i < CARDS; i++) plan.add(random.nextBoolean());
        } while (!plan.contains(true) || !plan.contains(false));
        return List.copyOf(plan);
    }

    private static String truthInstructions(List<Boolean> plan, List<Integer> positions) {
        if (plan.isEmpty()) return "";
        return "Vorgegebene Antworten je Position: " + positions.stream()
                .map(position -> position + "=" + (plan.get(position - 1) ? "WAHR" : "FALSCH"))
                .collect(java.util.stream.Collectors.joining(", ")) + ".\n";
    }

    private static void shuffleBrainCards(ArrayNode cards) {
        List<JsonNode> shuffled = new ArrayList<>();
        cards.forEach(shuffled::add);
        // Keep each generated solution; randomize the finished cards before
        // validation produces position-specific warnings for the editor.
        do {
            Collections.shuffle(shuffled, ThreadLocalRandom.current());
        } while (shuffled.size() == CARDS && isAlternating(shuffled));
        cards.removeAll();
        for (int i = 0; i < shuffled.size(); i++) {
            ObjectNode card = (ObjectNode) shuffled.get(i);
            card.put("position", i + 1);
            cards.add(card);
        }
    }

    private static boolean isAlternating(List<JsonNode> cards) {
        for (int i = 1; i < cards.size(); i++) {
            if (cards.get(i).path("answer").asBoolean() == cards.get(i - 1).path("answer").asBoolean())
                return false;
        }
        return true;
    }

    private static PdfSourceCache.Source readUpload(Input input) {
        byte[] data;
        try { data = Base64.getDecoder().decode(input.pdfBase64()); }
        catch (IllegalArgumentException invalid) { throw fail(400, "Ungültiger PDF-Upload."); }
        if (data.length == 0 || data.length > MAX_PDF_BYTES)
            throw fail(400, "Die PDF-Datei darf höchstens 10 MiB groß sein.");
        var extraction = extractSelection(data, input.pages());
        return new PdfSourceCache.Source(input.filename(),
                sha256(data),
                extraction.pages(), extraction.skipped(), extraction.pageCount());
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static String singlePrompt(String excerpt, JsonNode schema) {
        return "Erzeuge den vollständigen Vorschlag aus folgendem Auszug:\n" + excerpt
                + "\nAntwortstruktur:\n" + schema;
    }

    private static Map<Integer,SourcePassage> sourcePassages(Batch batch, int batchNumber, boolean followUp) {
        Map<Integer,SourcePassage> sources = new LinkedHashMap<>();
        int id = batchNumber * 1000;
        for (var entry : batch.pages().entrySet()) {
            String rest = entry.getValue();
            while (!rest.isEmpty()) {
                // Use sentence or word boundaries where possible and keep the original normalized text.
                int end = rest.length() <= 252 ? rest.length() : splitAt(rest, 240, 1);
                if (followUp) {
                    var sentence = Pattern.compile("[.!?](?=\\s|$)").matcher(rest);
                    if (sentence.find() && sentence.end() >= MIN_SOURCE_CHARS
                            && sentence.end() <= 252 && rest.length() - sentence.end() >= MIN_SOURCE_CHARS)
                        end = sentence.end();
                }
                String quote = rest.substring(0, end).stripTrailing();
                if (quote.length() >= MIN_SOURCE_CHARS) {
                    var passage = new SourcePassage(++id, entry.getKey(), quote);
                    sources.put(passage.id(), passage);
                }
                rest = rest.substring(end).stripLeading();
            }
        }
        if (sources.isEmpty()) throw fail(400, "Ein PDF-Abschnitt enthält keine ausreichend lange Quellenstelle.");
        return sources;
    }

    private static String batchPrompt(Batch batch, Map<Integer,SourcePassage> sources, boolean retry,
                                      boolean clueJam, boolean heading, boolean newHeading, Set<String> candidates) {
        return batchPrompt(batch, sources, retry, clueJam, heading, newHeading, candidates, positions(batch));
    }

    private static List<Integer> positions(Batch batch) {
        return java.util.stream.IntStream.range(batch.first(), batch.first() + batch.size()).boxed().toList();
    }

    private static String batchPrompt(Batch batch, Map<Integer,SourcePassage> sources, boolean retry,
                                      boolean clueJam, boolean heading, boolean newHeading, Set<String> candidates,
                                      List<Integer> positions) {
        String task = clueJam
                ? (heading ? "Gib title (Spieltitel), question (kurzes gemeinsames Kartenthema) und cards aus."
                           : newHeading ? "Gib nur cards zum gemeinsamen Kartenthema aus."
                                        : "Kartenthema: " + CLUE_BATCH_THEME + ". Gib nur cards aus.")
                : heading ? "Gib title, question (eine neue konkrete zentrale Frage zum PDF-Lernstoff) und cards aus."
                          : newHeading ? "Gib nur die Karten zur gemeinsamen Frage aus."
                          : "Zentrale Frage: " + BATCH_QUESTION + "\nGib nur die Karten aus.";
        var prompt = new StringBuilder(task)
                .append("\nErzeuge ausschließlich die Positionen ").append(positions)
                .append(". Verwende neue konkrete unterschiedliche Fakten")
                .append(clueJam ? " und wähle für jede Karte einen anderen Begriff aus dem Schema.\n"
                        : " und wähle für jede Karte eine sourceId.\n");
        if (retry) prompt.append(clueJam ? "Wähle ausschließlich unterschiedliche vorgegebene Begriffe.\n"
                : "Wähle unterschiedliche Fakten und prüfe jede Quellen-ID genau.\n");
        if (clueJam) prompt.append("Erlaubte Begriffe: ").append(String.join(", ", candidates)).append('\n');
        int page = -1;
        for (var passage : sources.values()) {
            if (page != passage.page()) {
                page = passage.page();
                prompt.append(marker(page));
            }
            prompt.append('[').append(passage.id()).append("] ").append(passage.quote()).append('\n');
        }
        return prompt.toString();
    }

    private static List<Map<String,SourcePassage>> clueCandidates(
            List<Batch> batches, List<Map<Integer,SourcePassage>> sources, PdfNovelty exclusions) {
        List<Map<String,SourcePassage>> available = new ArrayList<>();
        List<Map<String,SourcePassage>> selected = new ArrayList<>();
        for (var passages : sources) {
            var preferred = new LinkedHashMap<String,SourcePassage>();
            var fallback = new LinkedHashMap<String,SourcePassage>();
            for (var passage : passages.values()) {
                var matcher = PDF_WORD.matcher(passage.quote());
                while (matcher.find()) {
                    String word = matcher.group();
                    String canonical = word.toLowerCase(Locale.ROOT);
                    if (exclusions.excludesWord(word) || word.length() < 3 || word.length() > MAX_WORD_CHARS || COMMON_WORDS.contains(canonical)
                            || !CLUE_WORD.matcher(word).matches() || !containsClueWord(passage.quote(), canonical)) continue;
                    // Uppercase terms are often German nouns. Keep other written terms as a fallback.
                    var pool = Character.isUpperCase(word.codePointAt(0)) ? preferred : fallback;
                    pool.putIfAbsent(word, passage);
                }
            }
            fallback.forEach(preferred::putIfAbsent);
            available.add(preferred);
            selected.add(new LinkedHashMap<>());
        }
        var owners = reserveClueWords(available.stream().map(Map::keySet).toList(),
                batches.stream().map(Batch::size).toList());
        Set<String> reserved = new HashSet<>(owners.keySet());
        for (int i = 0; i < batches.size(); i++) {
            for (var entry : available.get(i).entrySet()) {
                String canonical = entry.getKey().toLowerCase(Locale.ROOT);
                if (owners.remove(canonical, i)) selected.get(i).put(entry.getKey(), entry.getValue());
            }
        }
        for (int i = 0; i < batches.size(); i++)
            selectClueWords(available.get(i), selected.get(i), reserved, MAX_CLUE_CANDIDATES);
        return selected;
    }

    static Map<String,Integer> reserveClueWords(List<Set<String>> available, List<Integer> counts) {
        List<List<String>> choices = available.stream().map(words ->
                words.stream().map(word -> word.toLowerCase(Locale.ROOT)).distinct().toList()).toList();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < counts.size(); i++) {
            for (int n = 0; n < counts.get(i); n++) slots.add(i);
        }
        Map<String,Integer> owners = new HashMap<>();
        for (int slot = 0; slot < slots.size(); slot++) {
            if (!reserveClueSlot(slot, slots, choices, owners, new HashSet<>()))
                throw fail(400, "Der PDF-Auszug enthält zu wenige unterschiedliche belegte Begriffe für Clue Jam. Bitte einen anderen Seitenbereich wählen.");
        }
        owners.replaceAll((word, slot) -> slots.get(slot));
        return owners;
    }

    private static boolean reserveClueSlot(int slot, List<Integer> slots, List<List<String>> choices,
                                           Map<String,Integer> owners, Set<String> visited) {
        var words = choices.get(slots.get(slot));
        // Prefer an unclaimed word. Only move another slot if no free choice remains.
        for (String word : words) {
            if (!owners.containsKey(word)) {
                owners.put(word, slot);
                return true;
            }
        }
        for (String word : words) {
            if (visited.add(word) && reserveClueSlot(owners.get(word), slots, choices, owners, visited)) {
                owners.put(word, slot);
                return true;
            }
        }
        return false;
    }

    private static void selectClueWords(Map<String,SourcePassage> available, Map<String,SourcePassage> selected,
                                        Set<String> reserved, int limit) {
        for (var entry : available.entrySet()) {
            if (selected.size() == limit) break;
            if (reserved.add(entry.getKey().toLowerCase(Locale.ROOT)))
                selected.put(entry.getKey(), entry.getValue());
        }
    }

    private static void resolveClueSources(JsonNode cards, Map<String,SourcePassage> candidates) {
        if (!cards.isArray()) return;
        for (JsonNode card : cards) {
            SourcePassage passage = candidates.get(card.path("word").asText());
            if (passage == null || !card.path("word").isTextual() || card.size() != 2)
                throw new InvalidProposal("Ein Clue-Jam-Begriff fehlt oder gehört nicht zur vorgegebenen Auswahl.");
            ((ObjectNode) card).putObject("source").put("page", passage.page()).put("quote", passage.quote());
        }
    }

    private static void resolveSources(JsonNode cards, Map<Integer,SourcePassage> sources) {
        if (!cards.isArray()) return; // validateCards handles a missing or malformed array.
        for (JsonNode card : cards) {
            JsonNode id = card.path("sourceId");
            SourcePassage passage = id.isInt() ? sources.get(id.intValue()) : null;
            if (passage == null || card.has("source"))
                throw new InvalidProposal("Eine KI-Quellen-ID fehlt oder gehört nicht zum aktuellen PDF-Abschnitt.");
            var object = (ObjectNode) card;
            object.remove("sourceId");
            object.putObject("source").put("page", passage.page()).put("quote", passage.quote());
        }
    }

    private static int bytes(String value) { return value.getBytes(StandardCharsets.UTF_8).length; }

    private static boolean fits(String system, String prompt) {
        return bytes(system) + bytes(prompt) + OUTPUT + 512 <= CONTEXT;
    }

    private static String marker(int page) { return "=== PDF-SEITE " + page + " ===\n"; }

    private static String excerpt(Map<Integer,String> pages) {
        StringBuilder text = new StringBuilder();
        pages.forEach((page, fragment) -> text.append(marker(page)).append(fragment).append("\n\n"));
        return text.toString();
    }

    static List<Batch> planBatches(Map<Integer,String> pages) {
        return planBatches(pages, CARDS);
    }

    private static List<Batch> planBatches(Map<Integer,String> pages, int totalCards) {
        int excerptBytes = bytes(excerpt(pages));
        int target = Math.max(TARGET_EXCERPT_BYTES, (excerptBytes + MAX_BATCHES - 1) / MAX_BATCHES + 750);
        var chunks = splitPages(pages, target, 512);
        if (chunks.size() > MAX_BATCHES) chunks = splitPages(pages, MAX_EXCERPT_BYTES, 32);
        if (chunks.size() > MAX_BATCHES)
            throw fail(400, "Der Text passt nicht in höchstens sechs KI-Abschnitte. Bitte weniger Seiten auswählen.");
        return allocateCards(chunks, totalCards);
    }

    private static Map<Integer,List<Integer>> selectFollowUpSources(
            Map<Integer,SourcePassage> sources, List<Integer> positions, PdfNovelty exclusions,
            List<String> accepted, ArrayNode previousCards, Map<Integer,JsonNode> partial, int attempt) {
        Set<String> used = exclusions.usedFactWords(accepted);
        Set<String> usedQuotes = new HashSet<>();
        previousCards.forEach(card -> usedQuotes.add(card.path("source").path("quote").asText()));
        partial.values().forEach(card -> usedQuotes.add(card.path("source").path("quote").asText()));
        var ranked = sources.values().stream().sorted(Comparator
                .comparing((SourcePassage passage) -> usedQuotes.contains(passage.quote()))
                .thenComparingInt(passage -> {
                    Set<String> words = PdfNovelty.factWords(passage.quote());
                    words.retainAll(used);
                    return words.size();
                })).toList();
        var result = new LinkedHashMap<Integer,List<Integer>>();
        int choices = Math.min(3, ranked.size());
        for (int i = 0; i < positions.size(); i++) {
            // Reserve disjoint choices where possible, and rotate retries through other real passages.
            int offset = (i * choices + attempt * Math.max(1, positions.size())) % ranked.size();
            List<Integer> ids = new ArrayList<>();
            for (int n = 0; n < choices; n++) ids.add(ranked.get((offset + n) % ranked.size()).id());
            result.put(positions.get(i), List.copyOf(ids));
        }
        return result;
    }

    private void diagnoseFollowUp(Integer position, InvalidProposal error) {
        if (followUpDiagnostics == null) return;
        // The exception messages are fixed validation messages, never model or PDF text.
        var entity = error.getResponse().getEntity();
        String reason = entity instanceof Map<?,?> details ? String.valueOf(details.get("message")) : "Ungültige Kartengruppe.";
        followUpDiagnostics.accept((position == null ? "Gruppe" : "Position " + position) + ": " + reason);
    }

    private static List<Batch> smallerFollowUpGroups(List<Batch> planned) {
        var groups = new ArrayList<Batch>();
        for (Batch batch : planned) {
            for (int offset = 0; offset < batch.size(); offset += 4) {
                groups.add(new Batch(batch.pages(), batch.first() + offset, Math.min(4, batch.size() - offset)));
            }
        }
        return groups;
    }

    private static List<Map<Integer,String>> planThreeChunks(Map<Integer,String> pages) {
        int total = bytes(excerpt(pages));
        int minimumText = Math.max(120, total / 6);
        int balanced = (total + 2) / 3;
        // A little extra space allows for repeated page markers and natural cut points.
        int maxLimit = Math.min(MAX_EXCERPT_BYTES, balanced + 512);
        for (int limit = balanced; limit <= maxLimit; limit += 8) {
            var chunks = splitPages(pages, limit, 32);
            if (chunks.size() == 3 && chunks.stream().allMatch(chunk ->
                    chunk.values().stream().mapToInt(PdfSmart10Service::bytes).sum() >= minimumText))
                return chunks;
        }
        throw fail(400, "Der Auszug lässt sich nicht in drei ausreichend lange KI-Abschnitte teilen.");
    }

    private static List<Batch> allocateCards(List<Map<Integer,String>> chunks, int totalCards) {
        List<Batch> result = new ArrayList<>();
        int first = 1;
        for (int i = 0; i < chunks.size(); i++) {
            int unit = totalCards == CLUE_CARDS ? 1 : 2;
            int units = totalCards / unit;
            int size = unit * (units / chunks.size() + (i < units % chunks.size() ? 1 : 0));
            result.add(new Batch(chunks.get(i), first, size));
            first += size;
        }
        return result;
    }

    private static List<Map<Integer,String>> splitPages(Map<Integer,String> pages, int limit, int minRoom) {
        List<Map<Integer,String>> chunks = new ArrayList<>();
        Map<Integer,String> chunk = new LinkedHashMap<>();
        int used = 0;
        for (var entry : pages.entrySet()) {
            interrupted();
            String rest = entry.getValue();
            int overhead = bytes(marker(entry.getKey())) + 2;
            while (!rest.isEmpty()) {
                int room = limit - used - overhead;
                int end = bytes(rest) <= room ? rest.length() : splitAt(rest, room, minRoom);
                if (end > 0) {
                    // A tiny suffix cannot supply a source. The full prompt budget is checked separately.
                    if (rest.substring(end).stripLeading().length() < MIN_SOURCE_CHARS) end = rest.length();
                    String fragment = rest.substring(0, end).stripTrailing();
                    chunk.put(entry.getKey(), fragment);
                    used += overhead + bytes(fragment);
                    rest = rest.substring(end).stripLeading();
                }
                if (!rest.isEmpty()) {
                    chunks.add(chunk);
                    chunk = new LinkedHashMap<>();
                    used = 0;
                }
            }
        }
        if (!chunk.isEmpty()) chunks.add(chunk);
        return chunks;
    }

    private static int splitAt(String text, int room, int minRoom) {
        if (room < minRoom) return 0;
        int end = 0;
        int size = 0;
        int word = 0;
        int sentence = 0;
        while (end < text.length()) {
            int point = text.codePointAt(end);
            int length = point <= 0x7f ? 1 : point <= 0x7ff ? 2 : point <= 0xffff ? 3 : 4;
            if (size + length > room) break;
            if (Character.isWhitespace(point)) {
                word = end;
                if (end > 0 && ".!?".indexOf(text.charAt(end - 1)) >= 0) sentence = end;
            }
            size += length;
            end += Character.charCount(point);
        }
        // Prefer natural boundaries near the end. An exceptionally long word still has to fit.
        if (sentence >= end - Math.min(250, end / 4) && sentence > 0) return sentence;
        if (word > 0 && word >= end - Math.min(250, end / 4)) return word;
        return end;
    }

    private ObjectNode format(JsonNode schema, Batch batch, boolean heading, Map<Integer,SourcePassage> sources, Map<String,SourcePassage> candidates, List<Boolean> truthPlan) {
        return format(schema, positions(batch), heading, sources, candidates, truthPlan);
    }

    private ObjectNode format(JsonNode schema, List<Integer> positions, boolean heading,
                              Map<Integer,SourcePassage> sources, Map<String,SourcePassage> candidates, List<Boolean> truthPlan) {
        boolean clueJam = !candidates.isEmpty();
        ObjectNode format = schema.deepCopy();
        ObjectNode properties = (ObjectNode) format.path("properties");
        if (!heading) {
            properties.remove(List.of("title", "question"));
            format.putArray("required").add("cards");
        }
        ObjectNode array = (ObjectNode) properties.path("cards");
        array.put("minItems", positions.size()).put("maxItems", positions.size());
        JsonNode item = array.remove("items");
        ArrayNode tuple = array.putArray("items");
        array.put("additionalItems", false);
        for (int position : positions) {
            ObjectNode ordered = mapper.createObjectNode();
            ordered.put("type", "object").put("additionalProperties", false);
            ArrayNode required = ordered.putArray("required");
            ObjectNode fields = ordered.putObject("properties");
            for (String key : clueJam ? List.of("position", "word")
                    : List.of("position", "answer", "source", "statement", "explanation")) {
                if ("source".equals(key) && !sources.isEmpty()) {
                    required.add("sourceId");
                    ArrayNode ids = fields.putObject("sourceId").put("type", "integer").putArray("enum");
                    sources.keySet().forEach(ids::add);
                } else if ("word".equals(key)) {
                    required.add(key);
                    ArrayNode words = fields.putObject(key).put("type", "string").putArray("enum");
                    candidates.keySet().forEach(words::add);
                } else {
                    required.add(key);
                    fields.set(key, item.path("properties").path(key).deepCopy());
                }
            }
            ((ObjectNode) fields.path("position")).put("const", position);
            if (!clueJam) ((ObjectNode) fields.path("answer")).put("const", truthPlan.get(position - 1));
            tuple.add(ordered);
        }
        return format;
    }

    private URI endpoint() {
        URI base = URI.create(baseUrl);
        if (!Set.of("http", "https").contains(base.getScheme()) || base.getHost() == null
                || base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null)
            throw fail(503, "Ollama-Serverkonfiguration ist ungültig.");
        return URI.create(baseUrl.replaceAll("/+$", "") + "/api/chat");
    }

    private long remaining(long start) {
        interrupted();
        long left = TimeUnit.SECONDS.toNanos(timeout) - (System.nanoTime() - start);
        if (left <= 0) throw timeoutError();
        return left;
    }

    private static WebApplicationException timeoutError() {
        return fail(504, "Die KI hat das Zeitlimit erreicht. Bitte einen kleineren Auszug versuchen.");
    }

    private JsonNode request(URI endpoint, ObjectNode format, String system, String prompt, long start,
                             int seed, IntConsumer progress) throws IOException, InterruptedException {
        ObjectNode request = mapper.createObjectNode();
        request.put("model", model).put("stream", progress != null).put("think", false).set("format", format);
        ArrayNode messages = request.putArray("messages");
        messages.addObject().put("role", "system").put("content", system);
        messages.addObject().put("role", "user").put("content", prompt);
        ObjectNode options = request.putObject("options").put("num_ctx", CONTEXT).put("num_predict", OUTPUT)
                .put("temperature", 0.7).put("top_p", 0.8).put("top_k", 20).put("seed", seed);
        if (numThread > 0) options.put("num_thread", numThread);
        HttpRequest http = HttpRequest.newBuilder(endpoint).timeout(Duration.ofNanos(remaining(start)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(request.toString())).build();
        var response = client.send(http, HttpResponse.BodyHandlers.ofInputStream());
        JsonNode raw;
        try (var body = response.body()) {
            if (response.statusCode() != 200)
                throw fail(502, "Ollama konnte keinen Vorschlag erzeugen (HTTP " + response.statusCode() + "). Modell und Dienst prüfen.");
            AtomicBoolean expired = new AtomicBoolean();
            var deadline = deadlines.schedule(() -> {
                expired.set(true);
                try { body.close(); } catch (IOException ignored) { }
            }, remaining(start), TimeUnit.NANOSECONDS);
            try {
                if (progress != null) raw = readStream(body, progress);
                else {
                    byte[] data = body.readNBytes(1_000_001);
                    if (data.length > 1_000_000) throw fail(502, "Die KI-Antwort ist zu groß.");
                    raw = mapper.readTree(data);
                }
            } finally {
                deadline.cancel(false);
                if (expired.get()) throw timeoutError();
            }
        }
        remaining(start);
        if (raw == null || !raw.path("done").asBoolean() || !raw.path("message").path("content").isTextual())
            throw fail(502, "Die KI-Antwort ist unvollständig. Bitte erneut versuchen.");
        if ("length".equals(raw.path("done_reason").asText()))
            throw new InvalidProposal("Die KI konnte die Karten nicht vollständig erzeugen.");
        try {
            return mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(raw.path("message").path("content").asText());
        } catch (JsonProcessingException error) {
            throw new InvalidProposal("Die KI hat kein gültiges Kartenformat geliefert.");
        }
    }

    private static void interrupted() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    private static void report(Consumer<Progress> consumer, String stage, int cards) {
        report(consumer, stage, cards, null, null, null);
    }

    private static void report(Consumer<Progress> consumer, String stage, int cards, Integer batch, Integer batches, Boolean retry) {
        interrupted();
        if (consumer != null) consumer.accept(new Progress(stage, cards, batch, batches, retry));
    }

    private JsonNode readStream(InputStream body, IntConsumer progress) throws IOException {
        StringBuilder content = new StringBuilder();
        int previous = 0, total = 0;
        boolean started = false;
        try(var reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            while(true) {
                StringBuilder line = new StringBuilder();
                int ch;
                while((ch=reader.read()) != -1 && ch != '\n') {
                    if(++total > 8_000_000 || line.length() >= 65_536) throw fail(502,"Die KI-Antwort ist zu groß.");
                    line.append((char)ch);
                }
                if(ch == -1 && line.isEmpty()) break;
                if(line.toString().isBlank()) continue;
                JsonNode chunk = mapper.readTree(line.toString());
                if(chunk.has("error")) throw fail(502,"Ollama hat die Generierung abgebrochen. Bitte Dienst und Modell prüfen.");
                String delta = chunk.path("message").path("content").asText("");
                content.append(delta);
                if(content.length() > 1_000_000) throw fail(502,"Die KI-Antwort ist zu groß.");
                if(!delta.isEmpty() && !started) {
                    started = true;
                    progress.accept(0);
                }
                int cards = completedCards(content.toString());
                if(cards > previous) { previous = cards; progress.accept(cards); }
                if(chunk.path("done").asBoolean()) {
                    ObjectNode result = mapper.createObjectNode().put("done", true)
                            .put("done_reason", chunk.path("done_reason").asText());
                    result.putObject("message").put("content", content.toString());
                    return result;
                }
                if(Thread.currentThread().isInterrupted()) throw new CancellationException();
            }
        }
        throw fail(502,"Die KI-Verbindung wurde vorzeitig beendet. Bitte erneut versuchen.");
    }

    int completedCards(String partial) {
        int count = 0;
        try(var parser = mapper.getFactory().createParser(partial)) {
            while(parser.nextToken() != null) {
                var context = parser.getParsingContext();
                if(parser.currentToken() == JsonToken.END_OBJECT && context.inArray()
                        && context.getParent() != null && context.getParent().inObject()
                        && context.getParent().getParent() != null && context.getParent().getParent().inRoot()
                        && "cards".equals(context.getParent().getCurrentName())) count++;
            }
        } catch(IOException incomplete) { /* Only fully closed card objects count. */ }
        return Math.min(12, count);
    }
    static String normalize(String text) {
        return Normalizer.normalize(text,Normalizer.Form.NFKC).replace("\u00ad","")
                .replaceAll("(?<=\\w)-[ \\t]*\\R[ \\t]*(?=\\w)","").replaceAll("(?U)\\s+"," ").trim();
    }
    static SortedSet<Integer> selection(String selection,int count) {
        if (selection == null) selection = count > 0 ? "1-" + count : "";
        if(selection.isBlank() || selection.length()>4096) throw fail(400,"Bitte PDF-Seiten angeben, z. B. 1-2.");
        SortedSet<Integer> result=new TreeSet<>();
        for(String token:selection.split(",",-1)) {
            var match=Pattern.compile("\\s*(\\d{1,5})\\s*(?:-\\s*(\\d{1,5})\\s*)?").matcher(token);
            if(!match.matches()) throw fail(400,"Ungültige Seitenauswahl. Beispiel: 1-2,4.");
            int first=Integer.parseInt(match.group(1)),last=match.group(2)==null?first:Integer.parseInt(match.group(2));
            if(first<1 || first>last || last>count) throw fail(400,"Seitenbereich ungültig. Das PDF hat "+count+" Seiten.");
            for(int i=first;i<=last;i++) result.add(i);
        }
        return result;
    }
    static Map<Integer,String> extract(byte[] data,String selection) {
        return extractSelection(data, selection).pages();
    }

    private static Extraction extractSelection(byte[] data, String selection) {
        try(var pdf=Loader.loadPDF(data)) {
            if(pdf.isEncrypted()) throw fail(400,"Bitte ein unverschlüsseltes PDF verwenden.");
            if (pdf.getNumberOfPages() > MAX_PDF_PAGES)
                throw fail(400, "Das PDF darf höchstens 200 physische Seiten haben.");
            Map<Integer,String> pages=new LinkedHashMap<>();
            List<Integer> skipped = new ArrayList<>();
            int totalBytes = 0;
            for(int page:selection(selection,pdf.getNumberOfPages())) {
                interrupted();
                var stripper=new PDFTextStripper(); stripper.setStartPage(page); stripper.setEndPage(page);
                String text=normalize(stripper.getText(pdf));
                if (text.length() < 30) {
                    skipped.add(page);
                    continue;
                }
                pages.put(page,text);
                if ((totalBytes += bytes(text)) > MAX_TEXT_BYTES)
                    throw fail(400, String.format(Locale.GERMANY,
                            "Zu viel Text (maximal %,d UTF-8-Bytes). Bitte einen kleineren Seitenbereich angeben (z. B. 1–3).", MAX_TEXT_BYTES));
            }
            if (pages.isEmpty())
                throw fail(400, "Die ausgewählten PDF-Seiten enthalten keinen ausreichend auslesbaren Text. Scans werden nicht per OCR ausgewertet.");
            return new Extraction(pages, skipped, pdf.getNumberOfPages());
        } catch(WebApplicationException | CancellationException error) { throw error; }
        catch(IOException|RuntimeException error) { throw fail(400,"Das PDF ist beschädigt, verschlüsselt oder nicht lesbar."); }
    }
    static List<String> validate(JsonNode proposal,Map<Integer,String> pages) {
        validateHeading(proposal);
        List<String> warnings = new ArrayList<>();
        validateCards(proposal.path("cards"), pages, 1, CARDS, new HashSet<>(), warnings, false);
        return warnings;
    }

    private static void validateHeading(JsonNode proposal) {
        if (proposal == null || !text(proposal.path("title"), 3, 120)
                || !text(proposal.path("question"), 10, 400))
            throw new InvalidProposal("Ungültiger KI-Vorschlag: Titel und zentrale Frage erforderlich.");
    }

    private static void validateCards(JsonNode cards, Map<Integer,String> pages, int first, int count,
                                      Set<String> statements, List<String> warnings, boolean sequential) {
        validateCards(cards, pages, first, count, statements, warnings, sequential, List.of());
    }

    private static void validateCards(JsonNode cards, Map<Integer,String> pages, int first, int count,
                                      Set<String> statements, List<String> warnings, boolean sequential,
                                      List<Boolean> truthPlan) {
        if (!cards.isArray() || cards.size() != count)
            throw new InvalidProposal("Die KI hat nicht die erwartete Anzahl an Karten geliefert.");
        Set<Integer> positions = new HashSet<>();
        int truths = 0;
        for(JsonNode card:cards) {
            var source=card.path("source"); int position=card.path("position").asInt();
            if(!card.path("position").isInt() || position<first || position>=first+count
                    || (sequential && position != first + positions.size())
                    || (!truthPlan.isEmpty() && card.path("answer").asBoolean() != truthPlan.get(position - 1))
                    || !positions.add(position)
                    || !card.path("answer").isBoolean() || !text(card.path("statement"),10,400)
                    || !text(card.path("explanation"),10,600) || !source.path("page").isInt()
                    || !text(source.path("quote"),MIN_SOURCE_CHARS,600)) throw new InvalidProposal("Ungültige oder unvollständige KI-Karte. Bitte erneut versuchen.");
            String canonical=normalize(card.path("statement").asText()).toLowerCase(Locale.ROOT).replaceAll("[.!?]+$","");
            if(!statements.add(canonical)) throw new InvalidProposal("Die KI hat doppelte Aussagen erzeugt. Bitte erneut versuchen.");
            String page=pages.get(source.path("page").asInt()),quote=normalize(source.path("quote").asText());
            if(page==null || !normalize(page).contains(quote)) throw new InvalidProposal("Ein KI-Quellenzitat passt nicht zum angegebenen PDF-Abschnitt. Bitte erneut versuchen.");
            if(card.path("answer").asBoolean()) truths++;
            else if(quote.toLowerCase(Locale.ROOT).contains(canonical)) warnings.add("Karte "+position+": Falsch markierte Aussage steht so im Zitat. Inhalt besonders prüfen.");
        }
        if (first == 1 && count == CARDS && (truths == 0 || truths == CARDS))
            throw new InvalidProposal("Die KI muss mindestens eine wahre und eine falsche Aussage liefern.");
    }
    private static void validateClueCards(JsonNode cards, Map<Integer,String> pages, int first,
                                          int count, Set<String> words) {
        if (!cards.isArray() || cards.size() != count)
            throw new InvalidProposal("Die KI hat nicht die erwartete Anzahl an Begriffen geliefert.");
        int position = first;
        for (JsonNode card : cards) {
            var wordNode = card.path("word");
            var source = card.path("source");
            String word = normalize(wordNode.asText()).toLowerCase(Locale.ROOT);
            if (card.size() != 3 || !card.path("position").isInt() || card.path("position").intValue() != position++
                    || !text(wordNode, 2, MAX_WORD_CHARS) || !CLUE_WORD.matcher(word).matches()
                    || word.codePoints().noneMatch(Character::isLetter) || !words.add(word))
                throw new InvalidProposal("Die KI muss unterschiedliche, kurze Begriffe für Clue Jam liefern.");
            String quote = normalize(source.path("quote").asText());
            String page = pages.get(source.path("page").asInt());
            if (!source.path("page").isInt() || !text(source.path("quote"), MIN_SOURCE_CHARS, 600)
                    || page == null || !normalize(page).contains(quote))
                throw new InvalidProposal("Eine Clue-Jam-Quelle passt nicht zum PDF-Abschnitt.");
            if (!containsClueWord(quote, word))
                throw new InvalidProposal("Ein Clue-Jam-Begriff kommt in der gewählten Quelle nicht vor.");
            ((ObjectNode) card).put("word", normalize(wordNode.asText()));
        }
    }

    private static boolean containsClueWord(String quote, String word) {
        String term = "(?U)(?<![\\p{L}\\p{M}\\p{N}+#-])" + Pattern.quote(word)
                    + "(?![\\p{L}\\p{M}\\p{N}+#-])";
        return Pattern.compile(term).matcher(quote.toLowerCase(Locale.ROOT)).find();
    }

    private static boolean text(JsonNode node,int min,int max) { return node.isTextual() && node.asText().trim().length()>=min && node.asText().length()<=max; }
    private static String resource(String name) throws IOException {
        try(var stream=PdfSmart10Service.class.getResourceAsStream("/ai/"+name)) {
            if(stream==null) throw new IOException("KI-Ressource fehlt");
            return new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
    }
}
