// file: src/main/scala/io/uic/msr/mr/ShardReducer.scala
package io.uic.msr.mr

import org.apache.hadoop.io.{IntWritable, Text}
import org.apache.hadoop.mapreduce.Reducer
import java.nio.file.{Files, Paths}
import org.apache.lucene.store.FSDirectory
import org.apache.lucene.index.IndexWriterConfig
import org.apache.lucene.analysis.standard.StandardAnalyzer
import org.apache.lucene.document.{Document, StringField, TextField, Field}
import org.apache.lucene.index.VectorSimilarityFunction
import org.apache.lucene.document.KnnFloatVectorField
import io.circe.parser.*
import io.circe.syntax.*
import io.circe.generic.auto.*
import org.apache.lucene.codecs.lucene99.Lucene99Codec
/** JSON row we’ll also write to HDFS */
final case class VecRow(
                         id: String,            // e.g., "docId#chunkId"
                         doc_id: String,
                         chunk_id: Int,
                         text: String,
                         vec: Vector[Float]
                       )

class ShardReducer extends Reducer[IntWritable, Text, Text, Text] {
  override def reduce(key: IntWritable, values: java.lang.Iterable[Text],
                      ctx: Reducer[IntWritable, Text, Text, Text]#Context): Unit = {

    val shardId = key.get()
    val outDir  = Paths.get(s"index_shard_$shardId") // local Lucene shard
    if (!Files.exists(outDir)) Files.createDirectories(outDir)

    val dir   = FSDirectory.open(outDir)
    val iwc = new IndexWriterConfig(new StandardAnalyzer())
    iwc.setCodec(new Lucene99Codec())
    val iw    = new org.apache.lucene.index.IndexWriter(dir, iwc)

    try {
      val it = values.iterator()
      while (it.hasNext) {
        val json = it.next().toString
        val c    = parse(json).fold(throw _, _.hcursor)

        val docId   = c.get[String]("doc_id").fold(throw _, identity)
        val chunkId = c.get[Int]("chunk_id").fold(throw _, identity)
        val text    = c.get[String]("text").fold(throw _, identity)
        val vec     = c.get[Vector[Float]]("vec").fold(throw _, identity).toArray

        // —— Lucene doc (unchanged)
        val d = new Document()
        d.add(new StringField("doc_id", docId, Field.Store.YES))
        d.add(new StringField("chunk_id", chunkId.toString, Field.Store.YES))
        d.add(new TextField("text", text, Field.Store.YES))
        d.add(new KnnFloatVectorField("vec", vec, VectorSimilarityFunction.COSINE))
        iw.addDocument(d)

        // —— ALSO write one JSONL row to HDFS
        val row = VecRow(id = s"$docId#$chunkId", doc_id = docId, chunk_id = chunkId, text = text, vec = vec.toVector)
        ctx.write(new Text("vec"), new Text(row.asJson.noSpaces))
      }
    } finally {
      iw.commit()
      iw.close()
      dir.close()
    }
  }
}
