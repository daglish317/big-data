package gitpulse.jobs;

import gitpulse.util.Metric;

import org.apache.hadoop.io.LongWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Mapper;

import java.io.IOException;
import java.util.Map;

/**
 * M3 — Mapper : filtrage et agrégation (agrégation "in-mapper").
 *
 * Entrée  : une ligne JSON GH Archive par appel (TextInputFormat lit le .json.gz directement ;
 *           un .gz n'est pas découpable -> UN mapper traite TOUTE une heure).
 * Sortie  : une paire par (dépôt, heure), émise en fin de tâche (cleanup) :
 *             clé    = "nom#id#heure"        ex. "karpathy/nanochat#1048261204#2025101510"
 *             valeur = "s=81,p=3,b=2"        (format défini par gitpulse.util.Metric)
 *
 * Pourquoi tout garder en mémoire jusqu'à cleanup() ? Pour émettre ~65 000 paires au lieu de
 * ~140 000 événements, et surtout pour dédoublonner les étoiles de façon exacte. Mémoire :
 * quelques dizaines de Mo, très en dessous du tas de 410 Mo des tâches (mapred-site.xml).
 *
 * Compteurs Hadoop (visibles dans la console du job, sur YARN :8088 et l'historique :19888) :
 * voir {@link Compteur}.
 */
public class AggregateMapper extends Mapper<LongWritable, Text, Text, Text> {

    /** Compteurs exposés à Hadoop. Groupe affiché : gitpulse.jobs.AggregateMapper$Compteur. */
    public enum Compteur {
        LUS,                    // lignes lues
        ROBOTS,                 // événements d'acteurs "[bot]" (écartés du décompte d'activité)
        ETOILES_BRUTES,         // WatchEvent hors robots, avant dédoublonnage
        ETOILES_DEDUPLIQUEES,   // étoiles uniques par (acteur, dépôt, heure)
        LIGNES_INVALIDES,       // lignes illisibles (comptées, jamais bloquantes)
        CLES_EMISES             // nombre de paires (dépôt, heure) émises = lignes attendues dans HBase
    }

    private HourAggregator aggregator;
    private final Text outKey = new Text();
    private final Text outValue = new Text();

    @Override
    protected void setup(Context context) {
        aggregator = new HourAggregator();
    }

    @Override
    protected void map(LongWritable offset, Text line, Context context) {
        aggregator.acceptLine(line.toString());
    }

    @Override
    protected void cleanup(Context context) throws IOException, InterruptedException {
        for (Map.Entry<String, long[]> e : aggregator.table().entrySet()) {
            outKey.set(e.getKey());
            outValue.set(Metric.encode(e.getValue()));
            context.write(outKey, outValue);
        }

        context.getCounter(Compteur.LUS).increment(aggregator.stat(HourAggregator.Stat.LUS));
        context.getCounter(Compteur.ROBOTS).increment(aggregator.stat(HourAggregator.Stat.ROBOTS));
        context.getCounter(Compteur.ETOILES_BRUTES)
                .increment(aggregator.stat(HourAggregator.Stat.ETOILES_BRUTES));
        context.getCounter(Compteur.ETOILES_DEDUPLIQUEES)
                .increment(aggregator.stat(HourAggregator.Stat.ETOILES_DEDUPLIQUEES));
        context.getCounter(Compteur.LIGNES_INVALIDES)
                .increment(aggregator.stat(HourAggregator.Stat.LIGNES_INVALIDES));
        context.getCounter(Compteur.CLES_EMISES).increment(aggregator.table().size());
    }
}
