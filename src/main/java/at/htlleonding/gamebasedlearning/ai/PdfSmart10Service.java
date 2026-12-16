package at.htlleonding.gamebasedlearning.ai;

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
import com.fasterxml.jackson.core.JsonToken;
import java.util.regex.Pattern;

@ApplicationScoped
public class PdfSmart10Service {
    @Inject ObjectMapper mapper;
    @ConfigProperty(name="gamebased.ollama.enabled", defaultValue="false") boolean enabled;
    @ConfigProperty(name="gamebased.ollama.url") String baseUrl;
    @ConfigProperty(name="gamebased.ollama.model") String model;
    @ConfigProperty(name="gamebased.ollama.timeout-seconds", defaultValue="600") int timeout;
    private final Semaphore slot = new Semaphore(1);
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "pdf-ai-deadline");
        thread.setDaemon(true);
        return thread;
    });
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    public record Input(String filename, String pdfBase64, String pages) { }
    public record Result(JsonNode proposal, String filename, String sha256, String model, double seconds, List<String> warnings) { }
    public record Progress(String stage, int cards) { }

    @PreDestroy
    void close() { deadlines.shutdownNow(); }

    static WebApplicationException fail(int status, String message) {
        return new WebApplicationException(Response.status(status).entity(Map.of("message",message)).build());
    }
    public Result generate(Input input) {
        return generate(input, null);
    }
    public Result generate(Input input, Consumer<Progress> progress) {
        if (!enabled) throw fail(503,"Die PDF-KI ist auf diesem Server noch nicht eingerichtet.");
        if (input==null || input.filename()==null || !input.filename().toLowerCase(Locale.ROOT).endsWith(".pdf")
                || input.filename().length()>200 || input.pdfBase64()==null || input.pdfBase64().length()>7_000_000)
            throw fail(400,"Bitte eine PDF-Datei mit höchstens 5 MiB auswählen.");
        if (!slot.tryAcquire()) throw fail(429,"Die KI bearbeitet bereits einen Auftrag. Bitte später erneut versuchen.");
        long start=System.nanoTime();
        try {
            report(progress, "EXTRACTING", 0);
            byte[] data;
            try { data=Base64.getDecoder().decode(input.pdfBase64()); }
            catch (IllegalArgumentException invalid) { throw fail(400,"Ungültiger PDF-Upload."); }
            if(data.length==0 || data.length>5*1024*1024) throw fail(400,"Die PDF-Datei darf höchstens 5 MiB groß sein.");
            var pages=extract(data,input.pages());
            JsonNode schema=mapper.readTree(resource("smart10.schema.json"));
            String system=resource("smart10-system.txt");
            StringBuilder excerpt=new StringBuilder();
            pages.forEach((page,text)->excerpt.append("=== PDF-SEITE ").append(page).append(" ===\n").append(text).append("\n\n"));
            String prompt="Erzeuge den vollständigen Vorschlag aus folgendem Auszug:\n"+excerpt+"\nAntwortstruktur:\n"+schema;
            if((system+prompt).getBytes(StandardCharsets.UTF_8).length+4096+512>16384)
                throw fail(400,"Der Text der gewählten Seiten ist zu lang für einen KI-Durchlauf. Bitte einen kürzeren Seitenbereich auswählen (z. B. 1–3).");
            ObjectNode format=schema.deepCopy();
            ObjectNode array=(ObjectNode)format.path("properties").path("cards");
            JsonNode item=array.remove("items");
            ArrayNode tuple=array.putArray("items"); array.put("additionalItems",false);
            for(int i=1;i<=12;i++) {
                ObjectNode card=item.deepCopy();
                ((ObjectNode)card.path("properties").path("position")).put("const",i);
                ((ObjectNode)card.path("properties").path("answer")).put("const",i%2==1);
                ObjectNode ordered=mapper.createObjectNode(); ordered.put("type","object").put("additionalProperties",false);
                ArrayNode required=ordered.putArray("required"); ObjectNode properties=ordered.putObject("properties");
                for(String key:List.of("position","answer","source","statement","explanation")) {
                    required.add(key); properties.set(key,card.path("properties").path(key));
                }
                tuple.add(ordered);
            }
            ObjectNode request=mapper.createObjectNode();
            request.put("model",model).put("stream",progress != null).put("think",false).set("format",format);
            request.putArray("messages").addObject().put("role","system").put("content",system);
            ((ArrayNode)request.path("messages")).addObject().put("role","user").put("content",prompt);
            request.putObject("options").put("num_ctx",16384).put("num_predict",4096).put("temperature",0.7)
                    .put("top_p",0.8).put("top_k",20).put("seed",42);
            URI base=URI.create(baseUrl);
            if(!Set.of("http","https").contains(base.getScheme()) || base.getHost()==null || base.getUserInfo()!=null
                    || base.getQuery()!=null || base.getFragment()!=null) throw fail(503,"Ollama-Serverkonfiguration ist ungültig.");
            HttpRequest http=HttpRequest.newBuilder(URI.create(baseUrl.replaceAll("/+$","")+"/api/chat"))
                    .timeout(Duration.ofSeconds(timeout)).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(request.toString())).build();
            report(progress, "PREPARING", 0);
            var response=client.send(http,HttpResponse.BodyHandlers.ofInputStream());
            JsonNode raw;
            try(var body=response.body()) {
                if(response.statusCode()!=200) throw fail(502,"Ollama konnte keinen Vorschlag erzeugen (HTTP "+response.statusCode()+"). Modell und Dienst prüfen.");
                AtomicBoolean expired = new AtomicBoolean();
                long remaining = TimeUnit.SECONDS.toNanos(timeout) - (System.nanoTime() - start);
                var deadline = deadlines.schedule(() -> {
                    expired.set(true);
                    try { body.close(); } catch(IOException ignored) { }
                }, Math.max(0, remaining), TimeUnit.NANOSECONDS);
                try {
                    if(progress != null) raw=readStream(body, progress);
                    else {
                        byte[] bytes=body.readNBytes(1_000_001);
                        if(bytes.length>1_000_000) throw fail(502,"Die KI-Antwort ist zu groß.");
                        raw=mapper.readTree(bytes);
                    }
                } finally {
                    deadline.cancel(false);
                    if(expired.get()) throw fail(504,"Die KI hat das Zeitlimit erreicht. Bitte einen kleineren Auszug versuchen.");
                }
            }
            if(raw==null || !raw.path("done").asBoolean() || raw.path("done_reason").asText().equals("length")
                    || !raw.path("message").path("content").isTextual()) throw fail(502,"Die KI-Antwort ist unvollständig. Bitte erneut versuchen.");
            JsonNode proposal=mapper.readTree(raw.path("message").path("content").asText());
            report(progress, "VALIDATING", completedCards(raw.path("message").path("content").asText()));
            var warnings=validate(proposal,pages);
            return new Result(proposal,input.filename(),HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)),
                    model,(System.nanoTime()-start)/1e9,warnings);
        } catch(WebApplicationException error) { throw error; }
        catch(InterruptedException error) { Thread.currentThread().interrupt(); throw fail(503,"Die KI-Anfrage wurde unterbrochen."); }
        catch(java.net.http.HttpTimeoutException error) { throw fail(504,"Die KI hat das Zeitlimit erreicht. Bitte einen kleineren Auszug versuchen."); }
        catch(java.net.ConnectException error) { throw fail(503,"Ollama ist nicht erreichbar. Bitte den lokalen Ollama-Dienst starten."); }
        catch(IOException error) { throw fail(502,"Die KI-Antwort konnte nicht gelesen werden oder Ollama ist nicht erreichbar."); }
        catch(Exception error) { throw fail(502,"Die KI konnte keinen gültigen Vorschlag erzeugen."); }
        finally { slot.release(); }
    }

    private static void report(Consumer<Progress> consumer, String stage, int cards) {
        if(Thread.currentThread().isInterrupted()) throw new CancellationException();
        if(consumer != null) consumer.accept(new Progress(stage, cards));
    }

    private JsonNode readStream(InputStream body, Consumer<Progress> progress) throws IOException {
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
                    report(progress, "GENERATING", 0);
                }
                int cards = completedCards(content.toString());
                if(cards > previous) { previous = cards; report(progress, "GENERATING", cards); }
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
        if(selection==null || selection.length()>100) throw fail(400,"Bitte PDF-Seiten angeben, z. B. 1-2.");
        SortedSet<Integer> result=new TreeSet<>();
        for(String token:selection.split(",",-1)) {
            var match=Pattern.compile("\\s*(\\d{1,5})\\s*(?:-\\s*(\\d{1,5})\\s*)?").matcher(token);
            if(!match.matches()) throw fail(400,"Ungültige Seitenauswahl. Beispiel: 1-2,4.");
            int first=Integer.parseInt(match.group(1)),last=match.group(2)==null?first:Integer.parseInt(match.group(2));
            if(first<1 || first>last || last>count || last-first>=6) throw fail(400,"Seitenbereich ungültig. Das PDF hat "+count+" Seiten; maximal sechs Seiten auswählen.");
            for(int i=first;i<=last;i++) result.add(i);
            if(result.size()>6) throw fail(400,"Bitte höchstens sechs Seiten auswählen.");
        }
        return result;
    }
    static Map<Integer,String> extract(byte[] data,String selection) {
        try(var pdf=Loader.loadPDF(data)) {
            if(pdf.isEncrypted()) throw fail(400,"Bitte ein unverschlüsseltes PDF verwenden.");
            Map<Integer,String> pages=new LinkedHashMap<>();
            for(int page:selection(selection,pdf.getNumberOfPages())) {
                var stripper=new PDFTextStripper(); stripper.setStartPage(page); stripper.setEndPage(page);
                String text=normalize(stripper.getText(pdf));
                if(text.length()<30) throw fail(400,"Seite "+page+" hat keinen ausreichenden auswählbaren Text. Scans werden noch nicht unterstützt.");
                pages.put(page,text);
                if(pages.values().stream().mapToInt(String::length).sum()>12000) throw fail(400,"Zu viel Text. Bitte weniger Seiten auswählen.");
            }
            return pages;
        } catch(WebApplicationException error) { throw error; }
        catch(IOException|RuntimeException error) { throw fail(400,"Das PDF ist beschädigt, verschlüsselt oder nicht lesbar."); }
    }
    static List<String> validate(JsonNode proposal,Map<Integer,String> pages) {
        if(proposal==null || !text(proposal.path("title"),3,120) || !text(proposal.path("question"),10,400)
                || !proposal.path("cards").isArray() || proposal.path("cards").size()!=12) throw fail(502,"Ungültiger KI-Vorschlag: zentrale Frage und genau zwölf Karten erforderlich.");
        Set<Integer> positions=new HashSet<>(); Set<String> statements=new HashSet<>(); int truths=0; List<String> warnings=new ArrayList<>();
        for(JsonNode card:proposal.path("cards")) {
            var source=card.path("source"); int position=card.path("position").asInt();
            if(!card.path("position").isInt() || position<1 || position>12 || !positions.add(position)
                    || !card.path("answer").isBoolean() || !text(card.path("statement"),10,400)
                    || !text(card.path("explanation"),10,600) || !source.path("page").isInt()
                    || !text(source.path("quote"),12,600)) throw fail(502,"Ungültige oder unvollständige KI-Karte. Bitte erneut versuchen.");
            String canonical=normalize(card.path("statement").asText()).toLowerCase(Locale.ROOT).replaceAll("[.!?]+$","");
            if(!statements.add(canonical)) throw fail(502,"Die KI hat doppelte Aussagen erzeugt. Bitte erneut versuchen.");
            String page=pages.get(source.path("page").asInt()),quote=normalize(source.path("quote").asText());
            if(page==null || !normalize(page).contains(quote)) throw fail(502,"Ein KI-Quellenzitat passt nicht zur angegebenen PDF-Seite. Bitte erneut versuchen.");
            if(card.path("answer").asBoolean()) truths++;
            else if(quote.toLowerCase(Locale.ROOT).contains(canonical)) warnings.add("Karte "+position+": Falsch markierte Aussage steht so im Zitat. Inhalt besonders prüfen.");
        }
        if(truths!=6) throw fail(502,"Die KI muss sechs wahre und sechs falsche Aussagen liefern.");
        return warnings;
    }
    private static boolean text(JsonNode node,int min,int max) { return node.isTextual() && node.asText().trim().length()>=min && node.asText().length()<=max; }
    private static String resource(String name) throws IOException {
        try(var stream=PdfSmart10Service.class.getResourceAsStream("/ai/"+name)) {
            if(stream==null) throw new IOException("KI-Ressource fehlt");
            return new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
    }
}
