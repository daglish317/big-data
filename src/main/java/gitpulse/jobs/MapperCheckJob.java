package gitpulse.jobs;

import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Job;
import org.apache.hadoop.mapreduce.lib.input.FileInputFormat;
import org.apache.hadoop.mapreduce.lib.output.FileOutputFormat;

/**
 * Job "map seul" pour valider M3 SANS attendre le reducer de M4.
 * Il lance AggregateMapper sur YARN, écrit les paires (clé, valeur) en texte dans HDFS
 * et affiche les compteurs. Ce n'est PAS le job final (celui-ci sera AggregateJob, M4).
 *
 * Usage :
 *   hadoop jar target/gitpulse.jar gitpulse.jobs.MapperCheckJob <entrée HDFS> <sortie HDFS> [--h10]
 * L'option --h10 compare les compteurs aux valeurs de référence de l'heure 10 (2025-10-15).
 */
public class MapperCheckJob {

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage : MapperCheckJob <entree HDFS> <sortie HDFS> [--h10]");
            System.exit(2);
        }
        boolean checkH10 = args.length > 2 && "--h10".equals(args[2]);

        Configuration conf = new Configuration();
        Path in = new Path(args[0]);
        Path out = new Path(args[1]);
        FileSystem fs = out.getFileSystem(conf);
        if (fs.exists(out)) {            // relançable sans erreur "output already exists"
            fs.delete(out, true);
        }

        Job job = Job.getInstance(conf, "gitpulse-m3-mapper-check");
        job.setJarByClass(MapperCheckJob.class);
        job.setMapperClass(AggregateMapper.class);
        job.setNumReduceTasks(0);                       // sortie du mapper écrite telle quelle
        job.setOutputKeyClass(Text.class);
        job.setOutputValueClass(Text.class);
        FileInputFormat.addInputPath(job, in);
        FileOutputFormat.setOutputPath(job, out);

        long t0 = System.currentTimeMillis();
        boolean ok = job.waitForCompletion(true);
        double secondes = (System.currentTimeMillis() - t0) / 1000.0;
        if (!ok) {
            System.exit(1);
        }

        long lus = value(job, AggregateMapper.Compteur.LUS);
        long robots = value(job, AggregateMapper.Compteur.ROBOTS);
        long brutes = value(job, AggregateMapper.Compteur.ETOILES_BRUTES);
        long dedup = value(job, AggregateMapper.Compteur.ETOILES_DEDUPLIQUEES);
        long invalides = value(job, AggregateMapper.Compteur.LIGNES_INVALIDES);
        long cles = value(job, AggregateMapper.Compteur.CLES_EMISES);

        System.out.println();
        System.out.println("===== Compteurs M3 =====");
        System.out.printf("lus                  : %,d%n", lus);
        System.out.printf("robots               : %,d%n", robots);
        System.out.printf("etoiles brutes       : %,d%n", brutes);
        System.out.printf("etoiles dedupliquees : %,d%n", dedup);
        System.out.printf("lignes invalides     : %,d%n", invalides);
        System.out.printf("paires (depot,heure) : %,d%n", cles);
        System.out.printf("duree du job         : %.1f s%n", secondes);

        if (checkH10) {
            boolean pass = lus == 140_560 && robots == 33_827 && brutes == 3_712 && dedup == 3_695;
            System.out.println(pass
                    ? "RESULTAT : OK  (140 560 lus / 33 827 robots / 3 712 brutes / 3 695 dedupliquees)"
                    : "RESULTAT : ECART avec la reference heure 10 (140 560 / 33 827 / 3 712 / 3 695)");
            System.out.println("Pour memoire, M4 doit retrouver 64 648 lignes : paires emises ci-dessus = "
                    + String.format("%,d", cles));
        }
    }

    private static long value(Job job, AggregateMapper.Compteur c) throws Exception {
        return job.getCounters().findCounter(c).getValue();
    }
}
