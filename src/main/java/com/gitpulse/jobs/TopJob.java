package com.gitpulse.jobs;

import com.gitpulse.Contract;
import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.conf.Configured;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.client.*;
import org.apache.hadoop.hbase.util.Bytes;
import org.apache.hadoop.io.NullWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Job;
import org.apache.hadoop.mapreduce.Mapper;
import org.apache.hadoop.mapreduce.Reducer;
import org.apache.hadoop.mapreduce.lib.input.FileInputFormat;
import org.apache.hadoop.mapreduce.lib.output.NullOutputFormat;
import org.apache.hadoop.util.Tool;
import org.apache.hadoop.util.ToolRunner;

import java.io.IOException;

/**
 * Emplacement de M5.
 *
 * CLI FIGEE :
 *   hadoop jar gitpulse.jar com.gitpulse.jobs.TopJob <dossierStaging> <yyyyMMddHH>
 * ex : ... /gitpulse/staging/2025101510 2025101510
 *
 * Entree  : staging de M4, lignes "stars \t nom \t repoId \t activite" (~3092 en h10)
 * Sortie  : top_hourly, cles <heure>#01 .. <heure>#10
 *
 * TRI PAR LE SHUFFLE : la cle du mapper est
 *     String.format("%010d", 1000000000L - stars) + "#" + nom
 * Le tri ascendant de MapReduce donne donc stars DESCENDANT, puis nom alphabétique
 * pour departager les egalites de facon deterministe. Le reducer prend les 10
 * premieres cles recues : rien a bufferiser.
 *
 * RECETTE h10 : cle 2025101510#01 = karpathy/nanochat
 */
public class TopJob extends Configured implements Tool {

    /** Mapper : ligne de staging -> cle de tri inversee. */
    public static class RankMapper extends Mapper<Object, Text, Text, Text> {
        private final Text k = new Text();

        @Override
        protected void map(Object key, Text line, Context ctx)
                throws IOException, InterruptedException {
            String[] f = Contract.parseStaging(line.toString());
            if (f.length != 4) return;
            // TODO M5 : stars = Long.parseLong(f[0]) ; nom = f[1]
            //           k.set(String.format("%010d", 1000000000L - stars) + "#" + nom)
            //           ctx.write(k, line)
        }
    }

    /** Reducer unique : ecrit les 10 premieres lignes dans top_hourly. */
    public static class RankReducer extends Reducer<Text, Text, NullWritable, NullWritable> {
        private Connection connection;
        private BufferedMutator mutator;
        private int rang = 0;

        @Override
        protected void setup(Context ctx) throws IOException {
            // TODO M5 : ouvrir Connection + BufferedMutator sur Schema.TABLE_TOP_HOURLY
        }

        @Override
        protected void reduce(Text triKey, Iterable<Text> lines, Context ctx)
                throws IOException {
            if (rang >= 10) return;
            // TODO M5 : pour chaque ligne (une seule en pratique) :
            //   si rang >= 10, sortir
            //   parser via Contract.parseStaging
            //   rang++ ; cle = Schema.topKey(heure, rang)  (heure venant de la conf)
            //   Put famille Schema.CF_TOP : Q_NAME=nom, Q_ID=id, Q_TOP_S=stars, Q_TOP_A=activite
            //   mutator.mutate(put)
        }

        @Override
        protected void cleanup(Context ctx) throws IOException {
            // TODO M5 : flush + fermer
        }
    }

    @Override
    public int run(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: TopJob <dossierStaging> <yyyyMMddHH>");
            return 2;
        }
        Configuration conf = HBaseConfiguration.create(getConf());
        conf.set("gitpulse.hour", args[1]);
        conf.setInt("hbase.client.retries.number", 30);
        conf.setInt("hbase.client.pause", 500);

        // TODO M5 : AVANT de lancer le job, supprimer les lignes existantes de
        //           l'heure dans top_hourly (scan prefixe Schema.topPrefix(hour)
        //           + Delete). Sinon des rangs residuels d'un run precedent
        //           survivraient si l'heure compte moins de 10 depots.

        Job job = Job.getInstance(conf, "gitpulse-top-" + args[1]);
        job.setJarByClass(TopJob.class);
        FileInputFormat.addInputPath(job, new Path(args[0]));

        // TODO M5 : setMapperClass(RankMapper) / setReducerClass(RankReducer)
        //           setMapOutputKeyClass(Text) / setMapOutputValueClass(Text)
        //           setOutputFormatClass(NullOutputFormat) / setNumReduceTasks(1)
        //           TableMapReduceUtil.addDependencyJars(job)

        return job.waitForCompletion(true) ? 0 : 1;
    }

    public static void main(String[] args) throws Exception {
        System.exit(ToolRunner.run(HBaseConfiguration.create(), new TopJob(), args));
    }
}