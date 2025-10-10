package io.uic.msr.cli

import java.nio.file.Paths
import io.uic.msr.embed.*
import io.uic.msr.lucene.*
import io.uic.msr.AppConfig._
object AskLucene {
  // MxBAI recommends a special prompt for queries
  private val QUERY_PROMPT = "Represent this sentence for searching relevant passages: "

  def main(args: Array[String]): Unit = {
    
    val indexDir = Lucene.indexDir
    val k        = Lucene.k
    val question = Lucene.question.mkString(" ").trim
    require(question.nonEmpty, "question cannot be empty")

    val embedder: Embeddings = new LocalHFClient()

    try {
      val qVec = embedder.embed(Vector(QUERY_PROMPT + question)).head
      val hits = LuceneUtil.knnTopK(indexDir, qVec, k)

      if (hits.isEmpty) {
        println("[AskLucene] No results.")
      } else {
        println(s"[AskLucene] Top-$k for: $question")
        hits.zipWithIndex.foreach { case ((score, docId, chunkId, text), idx) =>
          val snippet = text.replaceAll("\\s+", " ").take(220)
          println(f"  #${idx+1}%d  score=${score}%.4f  $docId#$chunkId")
          println(s"      $snippet")
        }
      }
    } finally {
      embedder match { case c: LocalHFClient => c.close(); case _ => () }
    }
  }
}
