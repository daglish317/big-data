package gitpulse.jobs;

import gitpulse.util.GhEvent;
import gitpulse.util.Metric;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Coeur de la tâche M3, sans aucune dépendance à Hadoop (donc testable seul).
 * AggregateMapper n'est qu'une enveloppe : il lui donne les lignes, puis récupère
 * le tableau agrégé et les 5 statistiques.
 *
 * Pour chaque ligne :
 *   1. ligne invalide (parse -> null, heure illisible)   -> LIGNES_INVALIDES
 *   2. acteur dont le login finit par "[bot]"             -> ROBOTS, +1 dans la colonne "b" du dépôt
 *      (le dépôt garde sa ligne même s'il n'a QUE des robots : exigence M4)
 *   3. sinon, étoile (WatchEvent)                          -> ETOILES_BRUTES ; comptée une seule fois
 *      par (acteur, dépôt, heure) -> ETOILES_DEDUPLIQUEES
 *   4. sinon, autre événement                              -> +1 dans la colonne de son type
 *
 * Les compteurs sont agrégés en mémoire par clé "nom#id#heure" : c'est la réduction de
 * volume avant le shuffle (1 enregistrement par dépôt et par heure au lieu d'1 par événement).
 */
public final class HourAggregator {

    /** Les 5 statistiques exigées par le sujet M3. */
    public enum Stat { LUS, ROBOTS, ETOILES_BRUTES, ETOILES_DEDUPLIQUEES, LIGNES_INVALIDES }

    private static final String BOT_SUFFIX = "[bot]";

    private final long[] stats = new long[Stat.values().length];
    private final Map<String, long[]> table = new HashMap<>();
    private final Set<String> seenStars = new HashSet<>();

    /** Traite une ligne JSON brute. Ne lève jamais d'exception. */
    public void acceptLine(String line) {
        stats[Stat.LUS.ordinal()]++;

        GhEvent ev;
        String hour;
        try {
            ev = GhEvent.parse(line);
            hour = (ev == null) ? null : hourKey(ev.getCreatedAt());
        } catch (RuntimeException e) {          // filet de sécurité : un parseur ne doit pas planter la tâche
            ev = null;
            hour = null;
        }
        if (ev == null || hour == null) {
            stats[Stat.LIGNES_INVALIDES.ordinal()]++;
            return;
        }

        String key = ev.getRepoName() + '#' + ev.getRepoId() + '#' + hour;
        long[] counts = table.computeIfAbsent(key, k -> new long[Metric.count()]);

        if (isBot(ev.getActorLogin())) {
            stats[Stat.ROBOTS.ordinal()]++;
            counts[Metric.BOTS.ordinal()]++;
            return;
        }

        Metric metric = Metric.forEventType(ev.getType());
        if (metric == Metric.STARS) {
            stats[Stat.ETOILES_BRUTES.ordinal()]++;
            // Dédoublonnage exact : le .gz n'est pas découpable, donc TOUTE l'heure passe par
            // ce seul mapper et ce Set voit tous les doublons possibles.
            String starId = ev.getActorLogin() + '#' + ev.getRepoId() + '#' + hour;
            if (!seenStars.add(starId)) {
                return;
            }
            stats[Stat.ETOILES_DEDUPLIQUEES.ordinal()]++;
        }
        counts[metric.ordinal()]++;
    }

    /** Table agrégée : clé "nom#id#heure" -> compteurs indexés par Metric.ordinal(). */
    public Map<String, long[]> table() {
        return table;
    }

    public long stat(Stat s) {
        return stats[s.ordinal()];
    }

    static boolean isBot(String login) {
        return login != null && login.endsWith(BOT_SUFFIX);
    }

    /**
     * "2025-10-15T10:03:22Z" -> "2025101510" (AAAAMMJJHH, UTC), ou null si le format est incorrect.
     * Même format que les clés de classement de M5 (ex. 2025101510#01).
     */
    static String hourKey(String createdAt) {
        if (createdAt == null || createdAt.length() < 13
                || createdAt.charAt(4) != '-' || createdAt.charAt(7) != '-'
                || createdAt.charAt(10) != 'T') {
            return null;
        }
        String digits = createdAt.substring(0, 4) + createdAt.substring(5, 7)
                + createdAt.substring(8, 10) + createdAt.substring(11, 13);
        for (int i = 0; i < digits.length(); i++) {
            if (digits.charAt(i) < '0' || digits.charAt(i) > '9') {
                return null;
            }
        }
        return digits;
    }
}
