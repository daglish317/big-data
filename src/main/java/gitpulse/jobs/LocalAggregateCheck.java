package gitpulse.jobs;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/**
 * Vérification rapide de la logique M3 HORS cluster : lit du JSON Lines sur l'entrée standard
 * (déjà décompressé) et affiche les mêmes compteurs que le job Hadoop. Utile pour déboguer
 * en quelques secondes, avant de lancer MapperCheckJob sur YARN.
 *
 * Exemple (dans le conteneur client) :
 *   hdfs dfs -cat /gitpulse/raw/2025-10-15/2025-10-15-10.json.gz | gunzip \
 *     | java -cp "target/classes:$(hadoop classpath)" gitpulse.jobs.LocalAggregateCheck
 *
 * Option : un argument "depot/nom" affiche aussi les compteurs de ce dépôt.
 */
public class LocalAggregateCheck {

    public static void main(String[] args) throws Exception {
        HourAggregator agg = new HourAggregator();
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8), 1 << 16)) {
            String line;
            while ((line = in.readLine()) != null) {
                agg.acceptLine(line);
            }
        }
        System.out.printf("lus                  : %,d%n", agg.stat(HourAggregator.Stat.LUS));
        System.out.printf("robots               : %,d%n", agg.stat(HourAggregator.Stat.ROBOTS));
        System.out.printf("etoiles brutes       : %,d%n", agg.stat(HourAggregator.Stat.ETOILES_BRUTES));
        System.out.printf("etoiles dedupliquees : %,d%n", agg.stat(HourAggregator.Stat.ETOILES_DEDUPLIQUEES));
        System.out.printf("lignes invalides     : %,d%n", agg.stat(HourAggregator.Stat.LIGNES_INVALIDES));
        System.out.printf("paires (depot,heure) : %,d%n", agg.table().size());

        if (args.length > 0) {
            Map<String, long[]> sorted = new TreeMap<>(agg.table());
            for (Map.Entry<String, long[]> e : sorted.entrySet()) {
                if (e.getKey().startsWith(args[0] + "#")) {
                    System.out.println(e.getKey() + "\t" + gitpulse.util.Metric.encode(e.getValue()));
                }
            }
        }
    }
}
