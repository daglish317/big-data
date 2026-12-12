package com.gitpulse.jobs;

import com.gitpulse.Contract;
import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.conf.Configured;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.*;
import org.apache.hadoop.hbase.filter.FirstKeyOnlyFilter;
import org.apache.hadoop.hbase.mapreduce.TableMapReduceUtil;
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
import java.util.ArrayList;
import java.util.List;

/**
 * CLI : hadoop jar gitpulse.jar com.gitpulse.jobs.TopJob <dossierStaging> <yyyyMMddHH>
 * Tri par le shuffle : cle = (1e9 - etoiles) sur 10 chiffres # nom # id
 * => etoiles decroissantes, puis nom, puis id (departage deterministe).
 */
public class TopJob extends Configured implements Tool {

    public static class RankMapper extends Mapper<Object, Text, Text, Text> {
        private final Text k = new Text();

        @Override
        protected void map(Object key, Text line, Context ctx)
                throws IOException, InterruptedException {
            String[] f = Contract.parseStaging(line.toString());
            if (f.length != 4) return;
            long stars;
            try {
                stars = Long.parseLong(f[0]);
            } catch (NumberFormatException ex) {
                return;
            }
            k.set(String.format("%010d", 1000000000L - stars) + "#" + f[1] + "#" + f[2]);
            ctx.write(k, line);
        }
    }

    public static class RankReducer extends Reducer<Text, Text, NullWritable, NullWritable> {
        private Connection connection;
        private BufferedMutator mutator;
        private String hour;
        private int rang = 0;

        @Override
        protected void setup(Context ctx) throws IOException {
            Configuration conf = HBaseConfiguration.create(ctx.getConfiguration());
            hour = conf.get("gitpulse.hour");
            connection = ConnectionFactory.createConnection(conf);
            mutator = connection.getBufferedMutator(TableName.valueOf(Schema.TABLE_TOP_HOURLY));
        }

        @Override
        protected void reduce(Text triKey, Iterable<Text> lines, Context ctx)
                throws IOException {
            for (Text l : lines) {
                if (rang >= 10) return;
                String[] f = Contract.parseStaging(l.toString());
                if (f.length != 4) continue;
                rang++;
                Put put = new Put(Bytes.toBytes(Schema.topKey(hour, rang)));
                put.addColumn(Schema.CF_TOP, Schema.Q_NAME,  Bytes.toBytes(f[1]));
                put.addColumn(Schema.CF_TOP, Schema.Q_ID,    Bytes.toBytes(f[2]));
                put.addColumn(Schema.CF_TOP, Schema.Q_TOP_S, Bytes.toBytes(f[0]));
                put.addColumn(Schema.CF_TOP, Schema.Q_TOP_A, Bytes.toBytes(f[3]));
                mutator.mutate(put);
            }
        }

        @Override
        protected void cleanup(Context ctx) throws IOException {
            if (mutator != null) { mutator.flush(); mutator.close(); }
            if (connection != null) connection.close();
        }
    }

    /** Efface les rangs residuels d'un run precedent (heure a moins de 10 depots). */
    private static void clearHour(Configuration conf, String hour) throws IOException {
        try (Connection c = ConnectionFactory.createConnection(conf);
             Table t = c.getTable(TableName.valueOf(Schema.TABLE_TOP_HOURLY))) {
            Scan scan = new Scan();
            scan.setRowPrefixFilter(Bytes.toBytes(Schema.topPrefix(hour)));
            scan.setFilter(new FirstKeyOnlyFilter());
            List<Delete> dels = new ArrayList<>();
            try (ResultScanner rs = t.getScanner(scan)) {
                for (Result r : rs) dels.add(new Delete(r.getRow()));
            }
            if (!dels.isEmpty()) t.delete(dels);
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

        clearHour(conf, args[1]);

        Job job = Job.getInstance(conf, "gitpulse-top-" + args[1]);
        job.setJarByClass(TopJob.class);
        FileInputFormat.addInputPath(job, new Path(args[0]));

        job.setMapperClass(RankMapper.class);
        job.setReducerClass(RankReducer.class);
        job.setMapOutputKeyClass(Text.class);
        job.setMapOutputValueClass(Text.class);
        job.setOutputKeyClass(NullWritable.class);
        job.setOutputValueClass(NullWritable.class);
        job.setOutputFormatClass(NullOutputFormat.class);
        job.setNumReduceTasks(1);

        TableMapReduceUtil.addDependencyJars(job);

        return job.waitForCompletion(true) ? 0 : 1;
    }

    public static void main(String[] args) throws Exception {
        System.exit(ToolRunner.run(HBaseConfiguration.create(), new TopJob(), args));
    }
}