package com.gitpulse.jobs;

import com.gitpulse.Contract;
import com.gitpulse.Schema;
import org.apache.hadoop.hbase.client.BufferedMutator;
import org.apache.hadoop.hbase.client.Connection;
import org.apache.hadoop.io.NullWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Reducer;

import java.io.IOException;

/**
 * Emplacement de M4.
 *
 * CONTRAT :
 *  somme les vecteurs recus (robuste si l'entree est un jour decoupee)
 *  ecrit repo_hourly par Put de TOTAUX, jamais Increment (reexecution = doublon)
 *  une ligne par couple (nom, id), meme si 100 % robots
 *  sortie MapReduce = staging, une ligne par depot AYANT des etoiles :
 *      Contract.stagingLine(stars, nomAffichage, repoId, activiteTotale)
 *
 * RECETTE h10 : count 'repo_hourly' = 64648 ; karpathy/nanochat avec m:s ~ 81
 */
public class AggregateReducer extends Reducer<Text, Text, NullWritable, Text> {

    private Connection connection;
    private BufferedMutator mutator;
    private final Text outLine = new Text();

    @Override
    protected void setup(Context ctx) throws IOException {
        // TODO M4 : ouvrir Connection (HBaseConfiguration.create(ctx.getConfiguration()))
        //           et BufferedMutator sur Schema.TABLE_REPO_HOURLY
    }

    @Override
    protected void reduce(Text rowKey, Iterable<Text> values, Context ctx)
            throws IOException, InterruptedException {

        long[] total = new long[Contract.N];
        String nom = null;
        for (Text v : values) {
            String s = v.toString();
            Contract.addInto(total, Contract.vectorOf(s));
            if (nom == null) nom = Contract.displayOf(s);
        }

        // TODO M4 :
        // 1. Put sur rowKey.toString() ; pour chaque case NON NULLE du vecteur,
        //    ajouter la colonne Contract.QUALIFIERS[i] dans Schema.CF_REPO
        // 2. mutator.mutate(put)
        // 3. si total[Contract.indexOf(Schema.Q_STARS)] > 0 :
        //    decouper rowKey sur '#' -> [nom, id, heure] ;
        //    activite = somme des cases de types (hors Q_BOT et Q_STARS_RAW) ;
        //    emettre Contract.stagingLine(stars, nom, id, activite)
    }

    @Override
    protected void cleanup(Context ctx) throws IOException {
        // TODO M4 : mutator.flush() puis fermer mutator et connection
    }
}