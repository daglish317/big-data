package com.gitpulse.jobs;

import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.conf.Configured;
import org.apache.hadoop.fs.FSDataOutputStream;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.Admin;
import org.apache.hadoop.hbase.client.Connection;
import org.apache.hadoop.hbase.client.ConnectionFactory;
import org.apache.hadoop.hbase.mapreduce.TableMapReduceUtil;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Counters;
import org.apache.hadoop.mapreduce.Job;
import org.apache.hadoop.mapreduce.lib.input.FileInputFormat;
import org.apache.hadoop.mapreduce.lib.input.TextInputFormat;
import org.apache.hadoop.util.Tool;
import org.apache.hadoop.util.ToolRunner;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * M4 - Driver : lance le job d'agregation d'UNE heure GH Archive.
 * Usage : hadoop jar gitpulse.jar com.gitpulse.jobs.AggregateJob AAAA-MM-JJ H [nb_reducers]
 * Options de test : -Dgitpulse.input=/chemin/hdfs  -Dgitpulse.table=nom_table
 */
public class AggregateJob extends Configured implements Tool {

    public static final String CONF_INPUT = "gitpulse.input";
    public static final String CONF_TABLE = "gitpulse.table";
    public static final String STAGING_ROOT = "/gitpulse/staging";
    public static final String RAW_ROOT = "/gitpulse/raw";
    private static final int DEFAULT_REDUCERS = 2;

    public static void main(String[] args) throws Exception {
        int rc = ToolRunner.run(HBaseConfiguration.create(), new AggregateJob(), args);
        System.exit(rc);
    }

    @Override
    public int run(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3) {
            System.err.println("Usage : AggregateJob AAAA-MM-JJ H [nb_reducers]   (H = 0..23, sans zero initial)");
            return 2;
        }

        // ---- 1. arguments ----
        final LocalDate date;
        final int h;
        int reducers = DEFAULT_REDUCERS;
        try {
            date = LocalDate.parse(args[0]);
            h = Integer.parseInt(args[1]);
            if (h < 0 || h > 23) throw new NumberFormatException("heure hors 0..23");
            if (args.length == 3) reducers = Integer.parseInt(args[2]);
            if (reducers < 1) throw new NumberFormatException("nb_reducers < 1");
        } catch (DateTimeParseException | NumberFormatException e) {
            System.err.println("Argument invalide : " + e.getMessage());
            return 2;
        }
        final String hourKey = String.format("%04d%02d%02d%02d",
                date.getYear(), date.getMonthValue(), date.getDayOfMonth(), h);
        final String fileName = date + "-" + h + ".json.gz";
        final Configuration conf = getConf();
        final String input = conf.get(CONF_INPUT, RAW_ROOT + "/" + date + "/" + fileName);
        final String table = conf.get(CONF_TABLE, Schema.TABLE_REPO_HOURLY);
        final Path stagingDir = new Path(STAGING_ROOT + "/" + hourKey);

        // ---- 2. verifications avant de lancer ----
        FileSystem fs = FileSystem.get(conf);
        if (!fs.exists(new Path(input))) {
            System.err.println("ERREUR : fichier d'entree absent de HDFS : " + input
                    + "\n  -> l'ingerer d'abord : bash /workspace/scripts/ingest.sh " + date + " " + h + " " + h);
            return 3;
        }
        try (Connection conn = ConnectionFactory.createConnection(conf);
             Admin admin = conn.getAdmin()) {
            if (!admin.tableExists(TableName.valueOf(table))) {
                System.err.println("ERREUR : table HBase absente : " + table
                        + "\n  -> bash /workspace/scripts/create-tables.sh");
                return 3;
            }
        }
        if (fs.exists(stagingDir)) {
            fs.delete(stagingDir, true);
        }
        fs.mkdirs(stagingDir);

        // ---- 3. configuration du job ----
        conf.set(AggregateReducer.CONF_HOUR, hourKey);
        conf.set(AggregateReducer.CONF_STAGING_DIR, stagingDir.toString());

        Job job = Job.getInstance(conf, "gitpulse-aggregate-" + hourKey);
        job.setJarByClass(AggregateJob.class);

        job.setInputFormatClass(TextInputFormat.class);
        FileInputFormat.addInputPath(job, new Path(input));

        job.setMapperClass(AggregateMapper.class);
        job.setMapOutputKeyClass(Text.class);
        job.setMapOutputValueClass(Text.class);

        TableMapReduceUtil.initTableReducerJob(table, AggregateReducer.class, job);
        job.setNumReduceTasks(reducers);   // APRES initTableReducerJob

        // ---- 4. execution et mesures ----
        System.out.println(">>> AggregateJob heure " + hourKey + " | entree " + input
                + " | table " + table + " | reducers " + reducers);
        long t0 = System.currentTimeMillis();
        boolean ok = job.waitForCompletion(true);
        double seconds = (System.currentTimeMillis() - t0) / 1000.0;

        Counters cs = job.getCounters();
        long keys    = cs.findCounter(AggregateReducer.C.KEYS_WRITTEN).getValue();
        long stars   = cs.findCounter(AggregateReducer.C.STARS_SUM).getValue();
        long bots    = cs.findCounter(AggregateReducer.C.BOT_SUM).getValue();
        long staged  = cs.findCounter(AggregateReducer.C.STAGING_LINES).getValue();
        long botOnly = cs.findCounter(AggregateReducer.C.BOT_ONLY_KEYS).getValue();
        long outHour = cs.findCounter(AggregateReducer.C.OUT_OF_HOUR).getValue();
        long badK    = cs.findCounter(AggregateReducer.C.BAD_KEYS).getValue();
        long badV    = cs.findCounter(AggregateReducer.C.BAD_VALUES).getValue();

        System.out.println();
        System.out.println("=== RESULTAT M4 : heure " + hourKey + " ===");
        System.out.println("statut du job              : " + (ok ? "SUCCES" : "ECHEC"));
        System.out.println(String.format("duree totale               : %.1f s", seconds));
        System.out.println("lignes ecrites repo_hourly : " + keys + "   (reference heure 10 : 64 648)");
        System.out.println("  dont depots 100 % robots : " + botOnly);
        System.out.println("etoiles dedupliquees (m:s) : " + stars + "   (reference heure 10 : 3 695)");
        System.out.println("evenements robots (m:bot)  : " + bots + "   (reference heure 10 : 33 827)");
        System.out.println("lignes de staging          : " + staged + "   (reference heure 10 : ~3 092)");
        System.out.println("anomalies : cles " + badK + " | valeurs " + badV + " | hors-heure " + outHour
                + "   (attendu : 0 | 0 | 0)");
        if (ok && keys == 0) {
            System.out.println("ATTENTION : 0 ligne ecrite - le mapper n'a rien emis (mapper de test ou M3 incomplet).");
        }

        if (ok) {
            try (FSDataOutputStream marker = fs.create(new Path(stagingDir, "_SUCCESS"), true)) {
                marker.writeBytes(hourKey + "\n");
            }
            System.out.println("staging pret : " + stagingDir + "  (_SUCCESS ecrit)");
        }
        appendMeasure(date, h, ok, seconds, keys, stars, bots, staged);
        return ok ? 0 : 1;
    }

    /** Ajoute une ligne de mesure pour le rapport (ne fait jamais echouer le job). */
    private static void appendMeasure(LocalDate date, int h, boolean ok, double sec,
                                      long keys, long stars, long bots, long staged) {
        File dir = new File("/workspace/docs/mesures");
        if (!dir.isDirectory()) return;
        File f = new File(dir, "aggregate_" + date + ".csv");
        try {
            boolean fresh = !f.exists();
            try (PrintWriter w = new PrintWriter(new FileWriter(f, true))) {
                if (fresh) w.println("date;heure;statut;duree_s;lignes_repo_hourly;etoiles;robots;lignes_staging");
                w.println(String.format(java.util.Locale.ROOT, "%s;%d;%s;%.1f;%d;%d;%d;%d",
                        date, h, ok ? "OK" : "ECHEC", sec, keys, stars, bots, staged));
            }
        } catch (IOException e) {
            System.err.println("(mesure non enregistree : " + e.getMessage() + ")");
        }
    }
}