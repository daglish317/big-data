package com.gitpulse.jobs;

import com.gitpulse.Contract;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.conf.Configured;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.mapreduce.TableMapReduceUtil;
import org.apache.hadoop.io.NullWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Job;
import org.apache.hadoop.mapreduce.lib.input.FileInputFormat;
import org.apache.hadoop.mapreduce.lib.output.FileOutputFormat;
import org.apache.hadoop.mapreduce.lib.output.TextOutputFormat;
import org.apache.hadoop.util.Tool;
import org.apache.hadoop.util.ToolRunner;

/**
 * CLI : hadoop jar gitpulse.jar com.gitpulse.jobs.AggregateJob <fichierHDFS> <racineStaging>
 * Sortie HDFS : <racineStaging>/<yyyyMMddHH>/part-r-00000 ; sortie HBase : repo_hourly.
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
        conf.setInt("hbase.client.retries.number", 30);
        conf.setInt("hbase.client.pause", 500);

        // Rejouabilite : un staging residuel ferait echouer FileOutputFormat
        FileSystem fs = FileSystem.get(conf);
        if (fs.exists(out)) fs.delete(out, true);

        Job job = Job.getInstance(conf, "gitpulse-aggregate-" + hour);
        job.setJarByClass(AggregateJob.class);

        FileInputFormat.addInputPath(job, new Path(args[0]));
        FileOutputFormat.setOutputPath(job, out);

        job.setMapperClass(AggregateMapper.class);
        job.setReducerClass(AggregateReducer.class);
        job.setMapOutputKeyClass(Text.class);
        job.setMapOutputValueClass(Text.class);
        job.setOutputKeyClass(NullWritable.class);
        job.setOutputValueClass(Text.class);
        job.setOutputFormatClass(TextOutputFormat.class);
        job.setNumReduceTasks(1);

        TableMapReduceUtil.addDependencyJars(job);   // embarque HBase/ZooKeeper pour les taches

        return job.waitForCompletion(true) ? 0 : 1;
    }

    public static void main(String[] args) throws Exception {
        System.exit(ToolRunner.run(HBaseConfiguration.create(), new AggregateJob(), args));
    }
}