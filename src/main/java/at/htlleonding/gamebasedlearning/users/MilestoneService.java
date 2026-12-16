package at.htlleonding.gamebasedlearning.users;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class MilestoneService {
    private static final String NONE = "NONE";

    @Inject EntityManager em;

    public record Milestone(String title, String requirement, String effect, String effectLabel,
                            long completed, int goal, String unit) {
        boolean unlocked() {
            return completed >= goal;
        }
    }

    public record Progress(List<Milestone> milestones, String nameEffect) { }

    public Progress progress(AppUser user) {
        return new Progress(milestones(user.id), user.nameEffect);
    }

    @Transactional
    public Progress equip(UUID userId, String effect) {
        AppUser user = em.find(AppUser.class, userId);
        if (user == null || !user.active)
            throw new ForbiddenException("Ein aktives Konto ist erforderlich.");

        List<Milestone> milestones = milestones(userId);
        if (!NONE.equals(effect)) {
            Milestone milestone = milestones.stream()
                    .filter(entry -> entry.effect().equals(effect))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("Unbekannter Namenseffekt."));
            if (!milestone.unlocked())
                throw new ForbiddenException("Schließe zuerst den Meilenstein „" + milestone.title() + "“ ab.");
        }
        user.nameEffect = effect;
        return new Progress(milestones, effect);
    }

    private List<Milestone> milestones(UUID userId) {
        Object[] totals = (Object[]) em.createNativeQuery("""
                select count(*),
                       count(case when v.game_type = 'Smart10' then 1 end),
                       count(case when v.game_type = 'JustOne' then 1 end),
                       count(distinct v.game_type)
                from session_participants p
                join game_sessions s on s.id = p.session_id
                join game_versions v on v.id = s.game_version_id
                where p.user_id = ?1 and v.game_type in ('Smart10', 'JustOne')
                """).setParameter(1, userId).getSingleResult();
        long all = ((Number) totals[0]).longValue();
        long brain = ((Number) totals[1]).longValue();
        long clue = ((Number) totals[2]).longValue();
        long types = ((Number) totals[3]).longValue();

        return List.of(
                new Milestone("Erster Zug", "Schließe deine erste Partie ab.",
                        "COPPER", "Kupfer", all, 1, "Partien"),
                new Milestone("Am Ball", "Schließe fünf Partien in Brain 12 oder Clue Jam ab.",
                        "GOLD", "Gold", all, 5, "Partien"),
                new Milestone("Kartenprofi", "Schließe drei Partien in Brain 12 ab.",
                        "OCEAN", "Ozeanblau", brain, 3, "Brain-12-Partien"),
                new Milestone("Hinweisprofi", "Schließe drei Partien in Clue Jam ab.",
                        "JADE", "Jadegrün", clue, 3, "Clue-Jam-Partien"),
                new Milestone("Doppelt gespielt", "Schließe je eine Partie in Brain 12 und Clue Jam ab.",
                        "VIOLET", "Violett", types, 2, "Spieltypen"),
                new Milestone("Dauerbrenner", "Schließe insgesamt 15 Partien ab.",
                        "FLAME", "Flammenrot", all, 15, "Partien")
        );
    }
}
