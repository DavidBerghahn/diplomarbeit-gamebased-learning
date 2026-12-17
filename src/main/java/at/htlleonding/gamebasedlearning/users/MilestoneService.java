package at.htlleonding.gamebasedlearning.users;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class MilestoneService {
    private static final String NONE = "NONE";

    @Inject EntityManager em;

    public record Milestone(String title, String requirement, String effect, String effectLabel,
                            long completed, int goal, String unit, String progressDetail) {
        Milestone(String title, String requirement, String effect, String effectLabel,
                  long completed, int goal, String unit) {
            this(title, requirement, effect, effectLabel, completed, goal, unit, null);
        }

        boolean unlocked() {
            return completed >= goal;
        }
    }

    public record Progress(List<Milestone> milestones, String nameEffect) { }

    public Progress progress(AppUser user) {
        return new Progress(milestones(user), user.visibleNameEffect());
    }

    @Transactional
    public Progress equip(UUID userId, String effect) {
        AppUser user = em.find(AppUser.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || !user.active)
            throw new ForbiddenException("Ein aktives Konto ist erforderlich.");

        if ("GALAXY".equals(effect) && !user.canEquipGalaxy())
            throw new ForbiddenException("Galaxie ist den drei Projektkonten vorbehalten.");

        List<Milestone> milestones = milestones(user);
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

    public void lockGuesser(UUID userId) {
        em.find(AppUser.class, userId, LockModeType.PESSIMISTIC_WRITE);
    }

    public void removeInvalidGuessEffect(UUID userId) {
        AppUser user = em.find(AppUser.class, userId);
        if (user != null && "MIND_WAVE".equals(user.nameEffect) && bestClueJamGuesses(userId) < 3)
            user.nameEffect = NONE;
    }

    private long bestClueJamGuesses(UUID userId) {
        return ((Number) em.createNativeQuery("""
                select coalesce(max(guesses), 0)
                from (
                    select count(*) as guesses
                    from just_one_attempts
                    where guesser_user_id = ?1 and awarded = true and invalidated = false
                    group by session_id
                ) results
                """).setParameter(1, userId).getSingleResult()).longValue();
    }

    private int bestSoloStreak(UUID userId) {
        List<Object[]> answers = em.createNativeQuery("""
                select cast(p.id as varchar(36)), case
                    when a.answer_order is not null then case when a.correct then 1 else 0 end
                    else min(case when a.correct then 1 else 0 end)
                         over (partition by p.id, a.answered_at)
                end
                from session_participants p
                join game_sessions s on s.id = p.session_id
                join game_versions v on v.id = s.game_version_id
                join player_answers a on a.participant_id = p.id
                where p.user_id = ?1 and s.mode = 'SINGLEPLAYER' and v.game_type = 'Smart10'
                  and a.smart10_card_id is not null
                order by p.id, a.answer_order, a.answered_at, a.id
                """, Object[].class).setParameter(1, userId).getResultList();
        Object participant = null;
        int streak = 0;
        int best = 0;
        for (Object[] answer : answers) {
            if (!answer[0].equals(participant)) {
                participant = answer[0];
                streak = 0;
            }
            streak = ((Number) answer[1]).intValue() == 1 ? streak + 1 : 0;
            best = Math.max(best, streak);
            if (best >= 8) break;
        }
        return best;
    }

    private List<Milestone> milestones(AppUser user) {
        UUID userId = user.id;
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
        int perGameGoal = 10;
        int totalGoal = 30;

        List<Milestone> milestones = List.of(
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
                        "FLAME", "Flammenrot", all, 15, "Partien"),
                new Milestone("Goldglut", "Schließe 30 Partien ab, davon mindestens zehn pro Spieltyp.",
                        "EMBER_GOLD", "Goldglut", mixedProgress(all, brain, clue, totalGoal, perGameGoal),
                        totalGoal, "Partien fürs Ziel", mixedDetail(brain, clue, perGameGoal)),
                new Milestone("Blitzserie", "Beantworte in einer Brain-12-Solopartie acht Karten in Folge richtig.",
                        "LIGHTNING", "Eisblauer Blitz", bestSoloStreak(userId), 8, "Beste Serie"),
                new Milestone("Gedankenfunk", "Errate als ratende Person drei Begriffe in einer Clue-Jam-Partie.",
                        "MIND_WAVE", "Violette Lichtwelle", bestClueJamGuesses(userId), 3, "Beste Partie"),
                new Milestone("Sternenkrone", "Schließe 60 Partien ab, davon mindestens 20 pro Spieltyp.",
                        "STAR_CROWN", "Silberblaue Sternenspur", mixedProgress(all, brain, clue, 60, 20),
                        60, "Partien fürs Ziel", mixedDetail(brain, clue, 20))
        );
        if (!user.canEquipGalaxy()) return milestones;

        var available = new ArrayList<>(milestones);
        available.addFirst(new Milestone("Galaxie", "Exklusiver Namenseffekt für das Projektteam.",
                "GALAXY", "Galaxie", 0, 0, ""));
        return List.copyOf(available);
    }

    private long mixedProgress(long all, long brain, long clue, int total, int perGame) {
        long missingGames = Math.max(0, perGame - brain) + Math.max(0, perGame - clue);
        return total - Math.max(total - all, missingGames);
    }

    private String mixedDetail(long brain, long clue, int perGame) {
        return "%d/%d Brain 12 · %d/%d Clue Jam".formatted(
                Math.min(brain, perGame), perGame, Math.min(clue, perGame), perGame);
    }
}
