package io.uic.msr.mr

import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.{FileSystem, Path}

object HdfsPing {
  def main(args: Array[String]): Unit = {
    val uri = if (args.nonEmpty) args(0) else "hdfs://localhost:9000/"
    val conf = new Configuration()
    println(s"[PING] fs.defaultFS   = ${conf.getTrimmed("fs.defaultFS")}")
    println(s"[PING] HADOOP_HOME    = ${sys.env.get("HADOOP_HOME")}")
    println(s"[PING] HADOOP_CONF_DIR= ${sys.env.get("HADOOP_CONF_DIR")}")
    val fs = FileSystem.get(new java.net.URI(uri), conf)
    println(s"[PING] Connected to: ${fs.getUri}")
    fs.listStatus(new Path("/")).foreach(s => println(s"[PING] / -> ${s.getPath}"))
    fs.close()
  }
}
