package gitpulse.util;

/**
 * Compteurs d'activité d'un dépôt pour une heure donnée.
 *
 * CONTRAT M3 -> M4 : c'est le format de la VALEUR émise par AggregateMapper.
 * La clé émise est "nom#id#heure" (ex. "karpathy/nanochat#1048261204#2025101510").
 *
 * La valeur est un texte compact, uniquement les compteurs non nuls :
 *     "s=81,p=3,b=2"       (81 étoiles, 3 push, 2 événements de robots)
 *
 * Le reducer (M4) n'a qu'à appeler {@link #decodeInto(String, long[])} pour chaque
 * valeur reçue, puis à écrire le tableau cumulé dans HBase. Si M4 veut d'autres
 * noms de colonnes HBase, il suffit de modifier {@link #qualifier} ici.
 */
public enum Metric {
    STARS("s", "WatchEvent"),              // étoile ajoutée (WatchEvent = "started")
    PUSHES("p", "PushEvent"),              // envoi de code
    FORKS("f", "ForkEvent"),
    PULL_REQUESTS("r", "PullRequestEvent"),
    ISSUES("i", "IssuesEvent"),
    COMMENTS("c", "IssueCommentEvent"),
    OTHER("o", null),                      // tout autre type d'événement (non-robot)
    BOTS("b", null);                       // événements produits par des comptes [bot]

    private final String qualifier;
    private final String eventType;

    Metric(String qualifier, String eventType) {
        this.qualifier = qualifier;
        this.eventType = eventType;
    }

    /** Nom court utilisé dans la valeur émise (et, côté M4, comme colonne HBase m:xxx). */
    public String qualifier() {
        return qualifier;
    }

    /** Métrique associée à un type d'événement GH Archive (jamais BOTS ; OTHER par défaut). */
    public static Metric forEventType(String type) {
        for (Metric m : values()) {
            if (m.eventType != null && m.eventType.equals(type)) {
                return m;
            }
        }
        return OTHER;
    }

    /** Nombre de métriques = taille des tableaux long[] manipulés. */
    public static int count() {
        return values().length;
    }

    /** Encode un tableau de compteurs en "s=81,p=3". Chaîne vide si tout est à zéro. */
    public static String encode(long[] counts) {
        StringBuilder sb = new StringBuilder();
        for (Metric m : values()) {
            long v = counts[m.ordinal()];
            if (v != 0) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(m.qualifier).append('=').append(v);
            }
        }
        return sb.toString();
    }

    /**
     * Ajoute au tableau {@code acc} les compteurs contenus dans une valeur encodée.
     * Les morceaux inconnus ou mal formés sont ignorés (jamais d'exception).
     */
    public static void decodeInto(String encoded, long[] acc) {
        if (encoded == null || encoded.isEmpty()) {
            return;
        }
        for (String part : encoded.split(",")) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String q = part.substring(0, eq);
            for (Metric m : values()) {
                if (m.qualifier.equals(q)) {
                    try {
                        acc[m.ordinal()] += Long.parseLong(part.substring(eq + 1));
                    } catch (NumberFormatException ignored) {
                        // morceau corrompu : on l'ignore
                    }
                    break;
                }
            }
        }
    }
}
