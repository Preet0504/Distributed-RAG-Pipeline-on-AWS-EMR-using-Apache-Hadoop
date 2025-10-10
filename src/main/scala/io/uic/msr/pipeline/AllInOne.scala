// src/main/scala/io/uic/msr/pipeline/AllInOne.scala
package io.uic.msr.pipeline

import io.uic.msr.AppConfig._
import io.uic.msr.stats.TokenStatsApp

import java.nio.file.{Files, Paths}
import java.net.URI
import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.{FileStatus, FileSystem, Path}

object AllInOne {
  private def deleteLocalDir(path: java.nio.file.Path): Unit = {
    import scala.jdk.CollectionConverters.* // Ensure this is imported at the top of the file
    if (Files.exists(path)) {
      Files.walk(path).iterator().asScala.toSeq.reverse.foreach(p => {
        Files.delete(p)
        // Optionally print cleanup message:
        // println(s"[AllInOne] CLEANUP: Deleted ${p}")
      })
      println(s"[AllInOne] CLEANUP: Removed local directory ${path.toAbsolutePath}")
    }
  }
  def main(args: Array[String]): Unit = {
//    if (args.length < 3) {
//      System.err.println("Usage: AllInOne <paths.txt|hdfs://…> <outputDir (HDFS)> <k>")
//      System.exit(1)
//    }
    val in  = new Path(MR.hdfsInput)  // e.g., hdfs:///user/lenovo/paths.txt OR local
    val out = new Path(MR.hdfsOutput)  // e.g., hdfs:///user/lenovo/mr_out
    val k   = Lucene.k

    println(s"[AllInOne] CWD=${Paths.get(".").toAbsolutePath.normalize}")
    println(s"[AllInOne] Starting. in=$in out=$out k=$k")

    // 1) Run MR (shards + vocab)
    println("[AllInOne] Running RagMrDriver…")
    io.uic.msr.mr.RagMrDriver.main()
    println("[AllInOne] RagMrDriver finished.")

    // 2) HDFS handle
    val conf = new Configuration()
    val fs   = FileSystem.get(URI(out.toString), conf)
    val outPath = new Path(out.toString)

    // 3) Find vocab files via glob
    val pattern = new Path(outPath, "vocab*")
    val vocabStatuses: Array[FileStatus] = Option(fs.globStatus(pattern)).getOrElse(Array.empty)
    println(s"[AllInOne] glob ${pattern} -> ${vocabStatuses.length} file(s)")
    if (vocabStatuses.isEmpty) {
      System.err.println(s"[AllInOne] ERROR: No files matching ${pattern}. " +
        s"Expected something like ${out}/vocab-m-00000")
      System.exit(2)
    }

    // 4) Download vocab* to local temp dir
    val localVocabDir = Paths.get("tmp_vocab_from_hdfs")
    val localStatsDir = Paths.get("stats_local")

    try {
      if (!Files.exists(localVocabDir)) Files.createDirectories(localVocabDir)
      vocabStatuses.foreach { st =>
        val dest = new Path(localVocabDir.resolve(st.getPath.getName).toString)
        println(s"[AllInOne] GET ${st.getPath} -> $dest")
        fs.copyToLocalFile(false, st.getPath, dest, true)
      }
      val localVocabCount = Files.list(localVocabDir).count()
      println(s"[AllInOne] Local vocab files: $localVocabCount at ${localVocabDir.toAbsolutePath}")
      if (localVocabCount == 0) {
        System.err.println("[AllInOne] ERROR: copyToLocalFile reported success but folder is empty.")
        System.exit(3)
      }

      // 5) Build stats locally

      if (!Files.exists(localStatsDir)) Files.createDirectories(localStatsDir)
      println(s"[AllInOne] Building stats with TokenStatsApp.run on $localVocabDir …")
      TokenStatsApp.run(localVocabDir, localStatsDir, k)
      val statsCsv = localStatsDir.resolve("stats.csv")
      val statsYaml = localStatsDir.resolve("stats.yaml")
      println(s"[AllInOne] Stats present? csv=${Files.exists(statsCsv)} yaml=${Files.exists(statsYaml)} at ${localStatsDir.toAbsolutePath}")
      if (!Files.exists(statsCsv) || !Files.exists(statsYaml)) {
        System.err.println("[AllInOne] ERROR: stats files not produced. Check TokenStatsApp logs.")
        System.exit(4)
      }

      // 6) Push stats back to HDFS
      val hdfsStatsDir = new Path(outPath, "stats")
      if (fs.exists(hdfsStatsDir)) {
        println(s"[AllInOne] rm -r $hdfsStatsDir"); fs.delete(hdfsStatsDir, true)
      }
      fs.mkdirs(hdfsStatsDir)
      println(s"[AllInOne] PUT ${statsCsv} -> ${new Path(hdfsStatsDir, "stats.csv")}")
      fs.copyFromLocalFile(false, true, new Path(statsCsv.toUri), new Path(hdfsStatsDir, "stats.csv"))
      println(s"[AllInOne] PUT ${statsYaml} -> ${new Path(hdfsStatsDir, "stats.yaml")}")
      fs.copyFromLocalFile(false, true, new Path(statsYaml.toUri), new Path(hdfsStatsDir, "stats.yaml"))
      println(s"[AllInOne] DONE. HDFS stats at: ${new Path(hdfsStatsDir, "stats.csv")} and stats.yaml")
    } finally {
      deleteLocalDir(localVocabDir)
      deleteLocalDir(localStatsDir)
    }
  }
}
