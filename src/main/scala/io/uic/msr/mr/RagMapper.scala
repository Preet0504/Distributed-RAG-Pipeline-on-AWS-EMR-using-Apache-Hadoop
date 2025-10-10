// file: src/main/scala/io/uic/msr/mr/RagMapper.scala
package io.uic.msr.mr

import org.apache.hadoop.io.{IntWritable, LongWritable, Text}
import org.apache.hadoop.mapreduce.Mapper

import java.nio.file.Paths
import java.text.Normalizer
import io.uic.msr.chunk.Pdfs
import io.uic.msr.chunk.Chunker
import io.uic.msr.embed.{Embeddings, LocalHFClient}
import io.circe.syntax.*
import io.circe.Json
import io.uic.msr.chat.OllamaClient
import scala.compiletime.uninitialized
import io.uic.msr.AppConfig.*
import org.apache.hadoop.mapreduce.lib.output.MultipleOutputs
import scala.jdk.CollectionConverters.*
import scala.collection.mutable
import org.apache.hadoop.fs.{FileSystem, Path => HPath}
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper

def readTextHadoop(hConf: org.apache.hadoop.conf.Configuration, uri: String): String = {
  val fsPath = new HPath(uri)
  val fs = FileSystem.get(fsPath.toUri, hConf)
  val in = fs.open(fsPath)
  try {
    val doc = PDDocument.load(in)
    try new PDFTextStripper().getText(doc)
    finally doc.close()
  } finally in.close()
}

class RagMapper extends Mapper[LongWritable, Text, IntWritable, Text] {
//  private var embedder: Embeddings = uninitialized
  private var reducers: Int        = MR.reducers
  private var mos: MultipleOutputs[IntWritable, Text] = uninitialized
  private val vocabKey = new Text()
  private val vocabVal = new Text("1")

  override def setup(ctx: Mapper[LongWritable, Text, IntWritable, Text]#Context): Unit = {
//    embedder = new LocalHFClient()
//    embedder = new OllamaClient()
    reducers = math.max(MR.reducers, ctx.getNumReduceTasks)
    mos = new MultipleOutputs(ctx)
  }

  override def map(key: LongWritable, value: Text, ctx: Mapper[LongWritable, Text, IntWritable, Text]#Context): Unit = {
    val raw = value.toString.trim
    if (raw.isEmpty) return
    val pStr = raw.replaceFirst("^s3://", "s3a://")
    val docId = new java.io.File(new java.net.URI(pStr).getPath).getName
    val shard = math.abs(docId.hashCode) % reducers
    val text = readTextHadoop(ctx.getConfiguration, pStr)
    val chunks = Chunker.split(text, Chunk.window, Chunk.overlap)

    // ---- NEW: count tokens per document (avoid one-line-per-occurrence) ----
    val counts = mutable.HashMap.empty[String, Int]
    tokenizeForVocab(text).foreach { raw =>
      val t = canon(raw)
      if (t.length >= 2) counts.update(t, counts.getOrElse(t, 0) + 1)
    }
    // write one record per token with its count
    counts.foreach { case (tok, cnt) =>
      vocabKey.set(tok)
      vocabVal.set(cnt.toString)
      // files named like ‘vocab-m-00000’
      mos.write[Text, Text]("vocab", vocabKey, vocabVal)
    }

    if (chunks.nonEmpty) {
      //      val vecs = embedder.embed(chunks)
      val vecOptions = OllamaClient.generateEmbeddingsBatch(chunks)

      // Zip chunks with the embedding options, then filter for successful ones.
      // We use zip here to correctly match the original chunk text with its embedding.
      // NOTE: This assumes OllamaClient.generateEmbeddingsBatch maintains order.
      chunks.zip(vecOptions).zipWithIndex.foreach { case ((c, vecOpt), i) =>
        vecOpt.foreach { vec => // Use .foreach on Option to process only if Some(vec)
          val recJson = Json.obj(
            "doc_id" -> Json.fromString(docId),
            "chunk_id" -> Json.fromInt(i),
            "text" -> Json.fromString(c),
            // The inner type 'vec' is now Array[Float], so this works:
            "vec" -> Json.fromValues(vec.toVector.map(f => Json.fromFloatOrNull(f)))
          )
          ctx.write(new IntWritable(shard), new Text(recJson.noSpaces))
        }
      }
    }
  }

  // Broaden to Unicode letters/digits. Keep underscores, hyphen, apostrophe.
  private val reToken = raw"\p{L}[\p{L}\p{Nd}_\-']*".r

  private def tokenizeForVocab(s: String): Iterator[String] =
    reToken.findAllIn(s)

  // ---- NEW: token canonicalization used here (MAPPER) ----
  private def canon(s: String): String = {
    val nfkc = Normalizer.normalize(s, Normalizer.Form.NFKC)
    nfkc.toLowerCase
      .replaceAll("[’ʻʼ`´]", "'")        // unify apostrophes
      .trim
  }

  override def cleanup(ctx: Mapper[LongWritable, Text, IntWritable, Text]#Context): Unit = {
    if (mos != null) mos.close()
//    embedder match { case c: LocalHFClient => c.close(); case _ => () }
  }
}
