package com.gitpulse.jobs;

import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.hbase.client.Put;
import org.apache.hadoop.hbase.io.ImmutableBytesWritable;
import org.apache.hadoop.hbase.mapreduce.TableReducer;
import org.apache.hadoop.hbase.util.Bytes;
import org.apache.hadoop.io.Text;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * M4 - Reducer : ecrit les totaux agreges dans HBase (table repo_hourly).
 * Cle recue   : nom#id#yyyyMMddHH
 * Valeur recue: "qualificateur=nombre;qualificateur=nombre" (ex. "s=3;sr=3;bot=2")
 * Sortie      : un Put de TOTAUX (jamais Increment) + une ligne de staging si etoiles > 0.
 */
public class AggregateReducer extends TableReducer<Text, Text, ImmutableBytesWritable> {

    public static final String CONF_HOUR        = "gitpulse.hour";
    public static final String CONF_STAGING_DIR = "gitpulse.staging.dir";

    /** Compteurs Hadoop : affiches a la fin du job. */
    public enum C {
        KEYS_WRITTEN, VALUES_READ, BOT_ONLY_KEYS, STARS_SUM, BOT_SUM,
        STAGING_LINES, OUT_OF_HOUR, BAD_KEYS, BAD_VALUES
    }

    private static final Set<String> KNOWN = new HashSet<>();
    private static final Set<String> ACTIVITY = new HashSet<>();
    private static final String[] GH_TYPES = {
        "WatchEvent", "PushEvent", "CreateEvent", "DeleteEvent", "PullRequestEvent",
        "PullRequestReviewEvent", "PullRequestReviewCommentEvent", "IssuesEvent",
        "IssueCommentEvent", "ForkEvent", "ReleaseEvent", "MemberEvent",
        "CommitCommentEvent", "GollumEvent", "PublicEvent", "DiscussionEvent"
    };
    static {
        for (String t : GH_TYPES) {
            ACTIVITY.add(Bytes.toString(Schema.qualifierForType(t)));
        }
        KNOWN.addAll(ACTIVITY);
        KNOWN.add(Bytes.toString(Schema.Q_BOT));
        KNOWN.add(Bytes.toString(Schema.Q_STARS_RAW));
    }

    private static final String Q_S   = Bytes.toString(Schema.Q_STARS);
    private static final String Q_BOT = Bytes.toString(Schema.Q_BOT);

    private String jobHour;
    private BufferedWriter staging;
    private int warnings = 0;

    @Override
    protected void setup(Context context) throws IOException, InterruptedException {
        Configuration conf = context.getConfiguration();
        jobHour = conf.get(CONF_HOUR, "");
        String dir = conf.get(CONF_STAGING_DIR);
        if (dir == null || dir.isEmpty()) {
            throw new IOException("Parametre manquant : " + CONF_STAGING_DIR);
        }
        Path dirPath = new Path(dir);
        FileSystem fs = dirPath.getFileSystem(conf);
        // Nom deterministe par partition : une tache rejouee ecrase le fichier partiel.
        int partition = context.getTaskAttemptID().getTaskID().getId();
        Path file = new Path(dirPath, String.format("part-r-%05d", partition));
        staging = new BufferedWriter(new OutputStreamWriter(fs.create(file, true), StandardCharsets.UTF_8));
    }

    @Override
    protected void reduce(Text key, Iterable<Text> values, Context context)
            throws IOException, InterruptedException {

        // 1. Decouper la cle nom#id#heure (le nom ne contient pas de '#')
        final String k = key.toString();
        final int last = k.lastIndexOf('#');
        final int prev = last > 0 ? k.lastIndexOf('#', last - 1) : -1;
        if (prev <= 0 || last - prev < 2 || k.length() - last - 1 != 10) {
            bad(context, C.BAD_KEYS, "cle mal formee : " + k);
            return;
        }
        final String name = k.substring(0, prev);
        final String idStr = k.substring(prev + 1, last);
        final String hour = k.substring(last + 1);
        if (!allDigits(idStr) || !allDigits(hour)) {
            bad(context, C.BAD_KEYS, "id ou heure non numerique : " + k);
            return;
        }
        if (!jobHour.isEmpty() && !jobHour.equals(hour)) {
            context.getCounter(C.OUT_OF_HOUR).increment(1);
        }

        // 2. Additionner tous les compteurs recus pour cette cle
        final TreeMap<String, Long> sums = new TreeMap<>();
        for (Text v : values) {
            context.getCounter(C.VALUES_READ).increment(1);
            for (String token : v.toString().split(";")) {
                if (token.isEmpty()) continue;
                int eq = token.indexOf('=');
                if (eq <= 0) { bad(context, C.BAD_VALUES, "jeton sans '=' : " + token); continue; }
                String q = token.substring(0, eq).trim();
                if (!KNOWN.contains(q)) { bad(context, C.BAD_VALUES, "qualificateur inconnu : " + q); continue; }
                long n;
                try {
                    n = Long.parseLong(token.substring(eq + 1).trim());
                } catch (NumberFormatException e) {
                    bad(context, C.BAD_VALUES, "nombre invalide : " + token);
                    continue;
                }
                if (n < 0) { bad(context, C.BAD_VALUES, "compteur negatif : " + token); continue; }
                sums.merge(q, n, Long::sum);
            }
        }

        // m:bot toujours ecrit : HBase refuse un Put vide, et un depot 100 % robots doit avoir sa ligne.
        sums.putIfAbsent(Q_BOT, 0L);

        long stars = sums.getOrDefault(Q_S, 0L);
        long bots = sums.get(Q_BOT);
        long activity = 0;
        for (Map.Entry<String, Long> e : sums.entrySet()) {
            if (ACTIVITY.contains(e.getKey())) activity += e.getValue();
        }

        // 3. UN Put de totaux
        final byte[] row = Bytes.toBytes(k);
        final Put put = new Put(row);
        for (Map.Entry<String, Long> e : sums.entrySet()) {
            if (e.getValue() == 0L && !e.getKey().equals(Q_BOT)) continue;
            put.addColumn(Schema.CF_REPO, Bytes.toBytes(e.getKey()),
                          Bytes.toBytes(Long.toString(e.getValue())));
        }
        context.write(new ImmutableBytesWritable(row), put);

        context.getCounter(C.KEYS_WRITTEN).increment(1);
        context.getCounter(C.STARS_SUM).increment(stars);
        context.getCounter(C.BOT_SUM).increment(bots);
        if (activity == 0) context.getCounter(C.BOT_ONLY_KEYS).increment(1);

        // 4. Staging pour M5 : uniquement les depots qui ont des etoiles
        if (stars > 0) {
            staging.write(hour + "\t" + name + "\t" + idStr + "\t" + stars + "\t" + activity + "\n");
            context.getCounter(C.STAGING_LINES).increment(1);
        }
    }

    @Override
    protected void cleanup(Context context) throws IOException, InterruptedException {
        if (staging != null) {
            staging.close();
        }
    }

    private void bad(Context context, C counter, String message) {
        context.getCounter(counter).increment(1);
        if (warnings++ < 20) {
            System.err.println("[AggregateReducer] " + message);
        }
    }

    private static boolean allDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') return false;
        }
        return true;
    }
}