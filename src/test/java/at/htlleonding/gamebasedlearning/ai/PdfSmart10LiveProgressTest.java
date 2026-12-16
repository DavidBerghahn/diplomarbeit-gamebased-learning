package at.htlleonding.gamebasedlearning.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PdfSmart10LiveProgressTest {
    @Test
    @EnabledIfSystemProperty(named="ollama.test.live",matches="true")
    void realOllamaProducesIntermediateCardCounts() throws Exception {
        var fixtures=new PdfSmart10Test();
        var service=fixtures.service();
        service.model=System.getProperty("ollama.test.model", "qwen3.5:4b-q4_K_M");
        service.baseUrl=System.getProperty("ollama.test.url", "http://127.0.0.1:11434");service.timeout=600;
        service.numThread=Integer.getInteger("ollama.test.threads",0);
        var events=new ArrayList<Map<String,Object>>();
        String pages=System.getProperty("ollama.test.pages", "1-2");
        byte[] pdf=System.getProperty("ollama.test.pdf") == null ? fixtures.pdf()
                : Files.readAllBytes(Path.of(System.getProperty("ollama.test.pdf")));
        // Use the same input with auto, single or three to compare strategies.
        String strategy=System.getProperty("ollama.test.strategy", "auto");
        var mode=PdfSmart10Service.BenchmarkMode.valueOf(strategy.toUpperCase(Locale.ROOT));
        long start=System.nanoTime();
        try {
            var result=service.generate(new PdfSmart10Service.Input("smart10-unterrichtsbeispiel.pdf",
                    Base64.getEncoder().encodeToString(pdf),pages), progress -> {
                events.add(Map.of("progress",progress,"seconds",(System.nanoTime()-start)/1e9));
                System.out.printf(Locale.ROOT,"PDF-AI %s %d/12 batch=%s/%s retry=%s at %.1fs%n",
                        progress.stage(),progress.cards(),progress.batch(),progress.batches(),
                        Boolean.TRUE.equals(progress.retry()),(System.nanoTime()-start)/1e9);
            }, mode);
            assertEquals(12,result.proposal().path("cards").size());
            assertTrue(events.stream().anyMatch(event -> ((PdfSmart10Service.Progress)event.get("progress")).cards()>0
                    && ((PdfSmart10Service.Progress)event.get("progress")).cards()<12));
            Path output=Path.of(System.getProperty("ollama.test.output", ".local-data/browser-ollama-progress-result.json"));
            Files.createDirectories(output.toAbsolutePath().getParent());
            fixtures.mapper.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("strategy",strategy,"threads",service.numThread,"pages",pages,"events",events,"result",result));
        } finally {service.close();}
    }
}
