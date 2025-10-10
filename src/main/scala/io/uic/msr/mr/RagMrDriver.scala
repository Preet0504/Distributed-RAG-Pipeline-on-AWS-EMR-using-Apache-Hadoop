package io.uic.msr.mr

import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.Path
import org.apache.hadoop.io.{IntWritable, Text}
import org.apache.hadoop.mapreduce.Job
import org.apache.hadoop.mapreduce.lib.input.{FileInputFormat, TextInputFormat}
import org.apache.hadoop.mapreduce.lib.output.{FileOutputFormat, TextOutputFormat}
import org.apache.hadoop.security.UserGroupInformation
import io.uic.msr.AppConfig.MR
import org.apache.hadoop.mapreduce.lib.output.{MultipleOutputs, TextOutputFormat}

object RagMrDriver {
  def main(): Unit = {


    // If your SBT run doesn't see core-site.xml, uncomment these three lines:
    // System.setProperty("HADOOP_HOME", "C:\\hadoop")
    // System.setProperty("HADOOP_CONF_DIR", "C:\\hadoop\\etc\\hadoop")
    // System.setProperty("fs.defaultFS", "hdfs://localhost:9000")

    val inputHdfs  = new Path(MR.hdfsInput) // e.g. hdfs://localhost:9000/user/lenovo/input/paths-utf8.txt
    val outputHdfs = new Path(MR.hdfsOutput) // e.g. hdfs://localhost:9000/user/lenovo/mr_out
    val numRed     = MR.reducers
//    System.setProperty("HADOOP_HOME", "C:\\hadoop")
//    System.setProperty("HADOOP_CONF_DIR", "C:\\hadoop\\etc\\hadoop")
//    System.setProperty("mapreduce.framework.name", "local")
//    System.setProperty("mapred.job.tracker", "local")
//    System.setProperty("mapreduce.jobtracker.address", "local")
//    System.setProperty("fs.defaultFS", "hdfs://localhost:9000")
//    System.setProperty("hadoop.security.authentication", "simple")
//    System.setProperty("HADOOP_USER_NAME", sys.props.getOrElse("user.name", "lenovo"))

    val conf = new org.apache.hadoop.conf.Configuration()
    // load core-site.xml from HADOOP_CONF_DIR
//    conf.set("mapred.job.tracker", "local")
//    conf.set("mapreduce.jobtracker.address", "local")
//    conf.set("fs.defaultFS", "hdfs://localhost:9000")
//    conf.set("mapreduce.framework.name", "local")// LocalJobRunner (not YARN)
    conf.set("fs.s3a.bucket.kaizen-corpus-bucket.endpoint.region", "us-east-1")
    conf.setBoolean("io.native.lib.available", false)
//    conf.unset("yarn.resourcemanager.address")
//    conf.unset("yarn.resourcemanager.hostname")
//    conf.unset("yarn.timeline-service.enabled")
                 // don’t force classic JT
    UserGroupInformation.setConfiguration(conf)
//    println(s"[DBG] fs.defaultFS        = ${conf.getTrimmed("fs.defaultFS")}")
//    println(s"[DBG] mapreduce.framework = ${conf.getTrimmed("mapreduce.framework.name")}")
//    println(s"[DBG] HADOOP_HOME         = ${sys.env.get("HADOOP_HOME")}")
//    println(s"[DBG] HADOOP_CONF_DIR     = ${sys.env.get("HADOOP_CONF_DIR")}")

    val job = Job.getInstance(conf, "RAG-Embed-Index")
    job.setJarByClass(classOf[RagMapper])

    job.setInputFormatClass(classOf[TextInputFormat])
    FileInputFormat.addInputPath(job, inputHdfs)

    job.setMapperClass(classOf[RagMapper])
    job.setReducerClass(classOf[ShardReducer])
    job.setMapOutputKeyClass(classOf[IntWritable])
    job.setMapOutputValueClass(classOf[Text])

    job.setOutputKeyClass(classOf[Text])
    job.setOutputValueClass(classOf[Text])
    job.setOutputFormatClass(classOf[TextOutputFormat[Text, Text]])
    FileOutputFormat.setOutputPath(job, outputHdfs)

    job.setNumReduceTasks(MR.reducers) // LocalJobRunner supports 0 or 1
    MultipleOutputs.addNamedOutput(
      job,
      "vocab", // name used in mapper
      classOf[TextOutputFormat[Text, Text]], // output format
      classOf[Text], classOf[Text] // K/V classes
    )
    val ok = job.waitForCompletion(true)
//    sys.exit(if (ok) 0 else 1)
    if (!ok) throw new IllegalStateException("RagMrDriver: MR job failed")
  }
}
