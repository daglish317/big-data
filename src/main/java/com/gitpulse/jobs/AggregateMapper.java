package com.gitpulse.jobs;

import com.gitpulse.Contract;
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
 * Emplacement de M3.
 *
 * CONTRAT :
 *  entree : une ligne JSON (.gz non decoupable => 1 mapper = 1 heure complete)
 *  sortie : cle = rowKey (nom#id#heure), valeur = Contract.value(vecteur, nomAffichage)
 *  agregation EN MEMOIRE (in-mapper combining) : -54 % de shuffle
 *  deduplication des etoiles par (acteur, depot, heure), exacte car heure complete
 *  robots ecartes des compteurs de types, mais comptes dans Q_BOT
 *  Q_STARS_RAW = etoiles AVANT deduplication (preuve : sr - s = 17 en h10)
 *
 * RECETTE h10 : EVENTS_READ=140560 BOT_EVENTS=33827 STARS_RAW=3712
 *               STARS_DEDUP=3695 BAD_LINES=0 ROWS_EMITTED=64648 HOUR_MISMATCH=0
 */
public class AggregateMapper extends Mapper<LongWritable, Text, Text, Text> {

    private final Map<String, long[]> agg = new HashMap<>();
    private final Map<String, String> display = new HashMap<>();
    private final Set<String> starSeen = new HashSet<>();

    private final Text outKey = new Text();
    private final Text outVal = new Text();
    private String fileHour;

    @Override
    protected void setup(Context ctx) {
        // Garde-fou : l'heure du fichier doit coincider avec created_at (mesure : 100 %).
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

        // TODO M3 :
        // 1. rowKey = e.rowKey() ; vecteur = agg.computeIfAbsent(rowKey, k -> new long[Contract.N])
        //    display.putIfAbsent(rowKey, e.repoName)
        // 2. si e.isBot() : incrementer BOT_EVENTS et la case Q_BOT, puis return
        // 3. sinon : idx = Contract.indexOf(e.qualifier()) ; si idx >= 0, incrementer la case
        // 4. si e.isStar() : incrementer STARS_RAW et la case Q_STARS_RAW ;
        //    si starSeen.add(e.actorLogin + "|" + rowKey) est vrai, incrementer
        //    STARS_DEDUP et la case Q_STARS
    }

    @Override
    protected void cleanup(Context ctx) throws IOException, InterruptedException {
        // TODO M3 : pour chaque (rowKey, vecteur) de agg :
        //   outKey.set(rowKey) ; outVal.set(Contract.value(vecteur, display.get(rowKey)))
        //   ctx.write(outKey, outVal) ; incrementer ROWS_EMITTED
    }
}