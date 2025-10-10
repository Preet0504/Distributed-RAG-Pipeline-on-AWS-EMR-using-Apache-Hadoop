package io.uic.msr.mr

import org.apache.hadoop.io.{IntWritable, Text}
import org.apache.hadoop.mapreduce.Reducer
import java.nio.file.{Files, Paths, Path}
import org.apache.lucene.store.FSDirectory
import org.apache.lucene.index.{IndexWriter, IndexWriterConfig, VectorSimilarityFunction}
import org.apache.lucene.analysis.standard.StandardAnalyzer
import org.apache.lucene.document.{Document, StringField, TextField, Field}
import org.apache.lucene.document.KnnFloatVectorField
import io.circe.parser._
import io.circe.HCursor

class ShardReducer extends Reducer[IntWritable, Text, Text, Text] {

  override def reduce(
                       key: IntWritable,
                       values: java.lang.Iterable[Text],
                       ctx: Reducer[IntWritable, Text, Text, Text]#Context
                     ): Unit = {

    val shardId = key.get
    // write Lucene index to local disk; in LocalJobRunner this is fine
    val outDir: Path = Paths.get(s"index_shard_$shardId")
    if (!Files.exists(outDir)) Files.createDirectories(outDir)

    val analyzer   = new StandardAnalyzer()
    val iwc        = new IndexWriterConfig(analyzer)
    val dir        = FSDirectory.open(outDir)
    val writer     = new IndexWriter(dir, iwc)

    var added   = 0
    var failed  = 0

    try {
      val it = values.iterator()
      while (it.hasNext) {
        val jsonStr = it.next().toString
        parse(jsonStr) match {
          case Left(err) =>
            failed += 1
            // MR log; won’t stop the job
            System.err.println(s"[Reducer:$shardId] Bad JSON: ${err.getMessage}")
          case Right(js) =>
            val c: HCursor = js.hcursor
            val docIdE   = c.get[String]("doc_id")
            val chunkIdE = c.get[Int]("chunk_id")
            val textE    = c.get[String]("text")
            val vecE     = c.get[Vector[Float]]("vec")

            (docIdE, chunkIdE, textE, vecE) match {
              case (Right(docId), Right(chunkId), Right(text), Right(vecV)) =>
                val vec = vecV.toArray
                if (vec.nonEmpty) {
                  val d = new Document()
                  d.add(new StringField("doc_id", docId, Field.Store.YES))
                  d.add(new StringField("chunk_id", chunkId.toString, Field.Store.YES))
                  d.add(new TextField("text", text, Field.Store.YES))
                  d.add(new KnnFloatVectorField("vec", vec, VectorSimilarityFunction.COSINE))
                  writer.addDocument(d)
                  added += 1
                } else {
                  failed += 1
                  System.err.println(s"[Reducer:$shardId] Empty vector for $docId#$chunkId")
                }

              case _ =>
                failed += 1
                System.err.println(s"[Reducer:$shardId] Missing fields in JSON: $jsonStr")
            }
        }
      }
    } finally {
      writer.commit()
      writer.close()
      dir.close()
    }

    // Emit a tiny summary so HDFS output isn’t empty (only if you use TextOutputFormat)
    ctx.write(new Text(s"shard=$shardId"),
      new Text(s"indexed=$added, failed=$failed, path=${outDir.toAbsolutePath}"))
  }
}
