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
        service.baseUrl="http://127.0.0.1:11434";service.timeout=600;
        var events=new ArrayList<Map<String,Object>>();
        long start=System.nanoTime();
        try {
            var result=service.generate(new PdfSmart10Service.Input("smart10-unterrichtsbeispiel.pdf",
                    Base64.getEncoder().encodeToString(fixtures.pdf()),"1-2"), progress -> {
                events.add(Map.of("progress",progress,"seconds",(System.nanoTime()-start)/1e9));
                System.out.printf(Locale.ROOT,"PDF-AI %s %d/12 at %.1fs%n",progress.stage(),progress.cards(),(System.nanoTime()-start)/1e9);
            });
            assertEquals(12,result.proposal().path("cards").size());
            assertTrue(events.stream().anyMatch(event -> ((PdfSmart10Service.Progress)event.get("progress")).cards()>0
                    && ((PdfSmart10Service.Progress)event.get("progress")).cards()<12));
            Path output=Path.of(".local-data/browser-ollama-progress-result.json");Files.createDirectories(output.getParent());
            fixtures.mapper.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("events",events,"result",result));
        } finally {service.close();}
    }
}
