package at.htlleonding.gamebasedlearning.games;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class PublicGameView {
    @Inject ObjectMapper mapper;
    @Inject EntityManager entityManager;

    public ObjectNode of(Game game) {
        return ofAll(List.of(game)).getFirst();
    }

    public List<ObjectNode> ofAll(List<Game> games) {
        if (games.isEmpty()) return List.of();
        List<Object[]> rows = entityManager.createNativeQuery("""
                select game_id, count(*) from game_sessions
                where game_id in (:gameIds)
                group by game_id
                """).setParameter("gameIds", games.stream().map(game -> game.id).toList())
                .getResultList();
        Map<String, Long> counts = new HashMap<>();
        for (Object[] row : rows) counts.put((String) row[0], ((Number) row[1]).longValue());
        return games.stream().map(game -> of(game, counts.getOrDefault(game.id, 0L))).toList();
    }

    private ObjectNode of(Game game, long completedGames) {
        // Serialize before redacting so playability reflects the complete stored game.
        ObjectNode view = mapper.valueToTree(game);
        view.put("gespielte_runden", completedGames);
        if ("JustOne".equals(game.gameType)) {
            JsonNode questions = view.path("fragen");
            if (questions.isArray()) {
                for (JsonNode question : questions) {
                    if (question instanceof ObjectNode object) {
                        object.set("antwortmoeglichkeiten", mapper.createArrayNode());
                        object.remove("karten");
                    }
                }
            }
        }
        return view;
    }
}
