package com.gitpulse.jobs;

import com.gitpulse.Contract;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.conf.Configured;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.io.NullWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Job;
import org.apache.hadoop.mapreduce.lib.input.FileInputFormat;
import org.apache.hadoop.mapreduce.lib.output.FileOutputFormat;
import org.apache.hadoop.mapreduce.lib.output.TextOutputFormat;
import org.apache.hadoop.util.Tool;
import org.apache.hadoop.util.ToolRunner;

/**
 * Emplacement de M4.
 *
 * CLI FIGEE (appelee par replay.sh) :
 *   hadoop jar gitpulse.jar com.gitpulse.jobs.AggregateJob <fichierHDFS> <racineStaging>
 * Sortie HDFS  : <racineStaging>/<yyyyMMddHH>/part-r-00000
 * Sortie HBase : repo_hourly
 *
 * numReduceTasks=1 : 64648 cles est un faible volume, un fichier de staging unique
 * simplifie le classement. Le parallelisme vient des 24 heures.
 */
public class AggregateJob extends Configured implements Tool {

    @Override
    public int run(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: AggregateJob <fichierHDFS> <racineStaging>");
            return 2;
        }
        String hour = Contract.hourFromFileName(args[0]);
        Path out = new Path(args[1], hour);

        Configuration conf = HBaseConfiguration.create(getConf());

        // Chemin d'ECRITURE : tolerer la reassignation d'une region (~40-60 s)
        // apres la perte d'un RegionServer. Le client de lecture garde des
        // retries bas pour mesurer sa latence reelle.
        conf.setInt("hbase.client.retries.number", 30);
        conf.setInt("hbase.client.pause", 500);

        Job job = Job.getInstance(conf, "gitpulse-aggregate-" + hour);
        job.setJarByClass(AggregateJob.class);

        FileInputFormat.addInputPath(job, new Path(args[0]));
        FileOutputFormat.setOutputPath(job, out);

        // TODO M4 :
        // 1. setMapperClass(AggregateMapper) / setReducerClass(AggregateReducer)
        // 2. setMapOutputKeyClass(Text) / setMapOutputValueClass(Text)
        // 3. setOutputKeyClass(NullWritable) / setOutputValueClass(Text)
        // 4. setOutputFormatClass(TextOutputFormat) / setNumReduceTasks(1)
        // 5. TableMapReduceUtil.addDependencyJars(job) pour embarquer HBase

        return job.waitForCompletion(true) ? 0 : 1;
    }

    public static void main(String[] args) throws Exception {
        System.exit(ToolRunner.run(HBaseConfiguration.create(), new AggregateJob(), args));
    }
}