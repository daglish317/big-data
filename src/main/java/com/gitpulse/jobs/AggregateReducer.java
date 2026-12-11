package com.gitpulse.jobs;

import com.gitpulse.Contract;
import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.BufferedMutator;
import org.apache.hadoop.hbase.client.Connection;
import org.apache.hadoop.hbase.client.ConnectionFactory;
import org.apache.hadoop.hbase.client.Put;
import org.apache.hadoop.hbase.util.Bytes;
import org.apache.hadoop.io.NullWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Reducer;

import java.io.IOException;

/**
 * M4 : somme les vecteurs, ecrit repo_hourly par Put de TOTAUX (idempotent),
 * emet le staging (depots ayant des etoiles) pour le job Top 10.
 * Valeurs HBase ecrites en texte decimal (lisibles dans le shell).
 */
public class AggregateReducer extends Reducer<Text, Text, NullWritable, Text> {

    private static final int IDX_STARS     = Contract.indexOf(Schema.Q_STARS);
    private static final int IDX_STARS_RAW = Contract.indexOf(Schema.Q_STARS_RAW);
    private static final int IDX_BOT       = Contract.indexOf(Schema.Q_BOT);

    private Connection connection;
    private BufferedMutator mutator;
    private final Text outLine = new Text();

    @Override
    protected void setup(Context ctx) throws IOException {
        Configuration conf = HBaseConfiguration.create(ctx.getConfiguration());
        connection = ConnectionFactory.createConnection(conf);
        mutator = connection.getBufferedMutator(TableName.valueOf(Schema.TABLE_REPO_HOURLY));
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

        // 1. Put de totaux : une cellule par compteur non nul
        String key = rowKey.toString();
        Put put = new Put(Bytes.toBytes(key));
        for (int i = 0; i < Contract.N; i++) {
            if (total[i] != 0) {
                put.addColumn(Schema.CF_REPO, Contract.QUALIFIERS[i],
                              Bytes.toBytes(Long.toString(total[i])));
            }
        }
        if (put.isEmpty()) {   // garde-fou : un Put vide leve une exception
            put.addColumn(Schema.CF_REPO, Schema.Q_BOT, Bytes.toBytes("0"));
        }
        mutator.mutate(put);

        // 2. staging : depots ayant des etoiles
        long stars = total[IDX_STARS];
        if (stars > 0) {
            int last = key.lastIndexOf('#');
            int prev = key.lastIndexOf('#', last - 1);
            String repoId = key.substring(prev + 1, last);

            long activity = 0;
            for (int i = 0; i < Contract.N; i++) {
                if (i != IDX_BOT && i != IDX_STARS_RAW) activity += total[i];
            }
            outLine.set(Contract.stagingLine(stars, nom, Long.parseLong(repoId), activity));
            ctx.write(NullWritable.get(), outLine);
        }
    }

    @Override
    protected void cleanup(Context ctx) throws IOException {
        if (mutator != null) { mutator.flush(); mutator.close(); }
        if (connection != null) connection.close();
    }
}