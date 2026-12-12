package com.gitpulse.jobs;

import com.gitpulse.Contract;
import com.gitpulse.Schema;
import com.gitpulse.util.GhEvent;
import org.apache.hadoop.io.LongWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Mapper;
import org.apache.hadoop.mapreduce.lib.input.FileSplit;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * M3 : filtrage (robots), deduplication des etoiles, agregation en memoire.
 * .gz non decoupable => 1 mapper = 1 heure complete => deduplication exacte.
 */
public class AggregateMapper extends Mapper<LongWritable, Text, Text, Text> {

    private static final int IDX_STARS     = Contract.indexOf(Schema.Q_STARS);
    private static final int IDX_STARS_RAW = Contract.indexOf(Schema.Q_STARS_RAW);
    private static final int IDX_BOT       = Contract.indexOf(Schema.Q_BOT);

    private final Map<String, long[]> agg = new HashMap<>();
    private final Map<String, String> display = new HashMap<>();
    private final Set<String> starSeen = new HashSet<>();

    private final Text outKey = new Text();
    private final Text outVal = new Text();
    private String fileHour;

    @Override
    protected void setup(Context ctx) {
        String path = ((FileSplit) ctx.getInputSplit()).getPath().getName();
        fileHour = Contract.hourFromFileName(path);
    }

    @Override
    protected void map(LongWritable offset, Text line, Context ctx)
            throws IOException, InterruptedException {

        ctx.getCounter(Contract.COUNTER_GROUP, Contract.C_EVENTS_READ).increment(1);

        GhEvent e = GhEvent.parse(line.toString());
        if (e == null) {
            ctx.getCounter(Contract.COUNTER_GROUP, Contract.C_BAD_LINES).increment(1);
            return;
        }
        if (!fileHour.equals(e.hour())) {
            ctx.getCounter(Contract.COUNTER_GROUP, Contract.C_HOUR_MISMATCH).increment(1);
        }

        // 1. une ligne par couple (nom, id), meme si le depot n'a que des robots
        String rowKey = e.rowKey();
        long[] v = agg.computeIfAbsent(rowKey, k -> new long[Contract.N]);
        display.putIfAbsent(rowKey, e.repoName);

        // 2. robots : comptes a part, exclus de tous les compteurs de types
        if (e.isBot()) {
            ctx.getCounter(Contract.COUNTER_GROUP, Contract.C_BOT_EVENTS).increment(1);
            v[IDX_BOT]++;
            return;
        }

        // 3. etoiles : branche dediee (sinon double comptage de la case "s")
        if (e.isStar()) {
            ctx.getCounter(Contract.COUNTER_GROUP, Contract.C_STARS_RAW).increment(1);
            v[IDX_STARS_RAW]++;
            if (starSeen.add(e.actorLogin + "|" + rowKey)) {
                ctx.getCounter(Contract.COUNTER_GROUP, Contract.C_STARS_DEDUP).increment(1);
                v[IDX_STARS]++;
            }
            return;
        }

        // 4. autres types connus ; type inconnu : ligne conservee, aucun compteur
        int idx = Contract.indexOf(e.qualifier());
        if (idx >= 0) v[idx]++;
    }

    @Override
    protected void cleanup(Context ctx) throws IOException, InterruptedException {
        for (Map.Entry<String, long[]> en : agg.entrySet()) {
            outKey.set(en.getKey());
            outVal.set(Contract.value(en.getValue(), display.get(en.getKey())));
            ctx.write(outKey, outVal);
            ctx.getCounter(Contract.COUNTER_GROUP, Contract.C_ROWS_EMITTED).increment(1);
        }
    }
}