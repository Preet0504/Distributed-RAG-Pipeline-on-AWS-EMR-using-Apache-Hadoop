package io.uic.msr.cli

import java.nio.file.{Path, Paths}
import scala.jdk.CollectionConverters.*
import io.uic.msr.AppConfig._
import io.uic.msr.embed.*              // Embeddings, LocalHFClient
import io.uic.msr.chat.OllamaChatClient
import io.uic.msr.lucene.LuceneUtil
import io.uic.msr.embed.LocalHFClient
import org.apache.lucene.index.DirectoryReader
import org.apache.lucene.store.FSDirectory
import org.apache.lucene.search.IndexSearcher
import org.apache.lucene.search.KnnFloatVectorQuery
import org.apache.lucene.document.Document
import org.apache.lucene.search.ScoreDoc

object RagChat {

  private def makeContext(hits: Vector[(Float, String, Int, String)], maxChars: Int): String = {
    // simple packing with truncation
    val sb = new StringBuilder
    hits.foreach { case (score, docId, chunkId, text) => // Correctly unpacks the tuple
      val t = if (text.length > 1200) text.take(1200) + " …" else text
      sb.append(s"--- doc=${docId} chunk=${chunkId} score=${"%.4f".format(score)} ---\n")
      sb.append(t).append("\n\n")
    }
    val ctx = sb.result()
    if (ctx.length <= maxChars) ctx else ctx.take(maxChars) + "\n… (truncated)"
  }

  def main(args: Array[String]): Unit = {
    if (args.length < 3) {
      System.err.println("Usage: RagChat <indexDir> <topK> <question...>")
      System.exit(1)
    }
    val indexDir  = Lucene.indexDir
    val topK      = Lucene.k
    val question  = Lucene.question.mkString(" ").trim
    val vecField  = Lucene.fieldVec
    val chatModel = sys.env.getOrElse("CHAT_MODEL", "llama3.1:8b")

    // same embedder you used when building index (HF local)
    val embedder: Embeddings = new LocalHFClient()
    val chat = new OllamaChatClient()

    try {
      println(s"[RagChat] Q: $question")
      // 1) embed the question
      val qVec = embedder.embed(Vector(question)).headOption.getOrElse {
        throw new RuntimeException("failed to embed question")
      }

      // 2) search Lucene HNSW
      val hits = LuceneUtil.knnTopK(indexDir, qVec, topK)
      if (hits.isEmpty) {
        println("[RagChat] no hits in index. Did you run BuildLucene and commit?")
        System.exit(2)
      }

      // 3) pack context
      val context = makeContext(hits, maxChars = 4 * 1024)

      // 4) system prompt (answer ONLY from context)
      val system =
        """You are a precise assistant answering ONLY from the provided context.
          |If the answer is not present in context, say: "I can’t answer from the provided documents."
          |Quote exact numbers/phrases and mention the source doc_id#chunk_id when relevant.
          |""".stripMargin

      val user =
        s"""Context:
           |$context
           |
           |Question: $question
           |Answer strictly from the context above.
           |""".stripMargin

      val answer = chat.chat(chatModel, system, user)

      // print results + tiny citations
      println()
      println("===== ANSWER =====")
      println(answer.trim)
      println("==================")
      println("Top-k sources:")
      hits.zipWithIndex.foreach { case ((score, docId, chunkId, _), i) =>
        println(f"  #${i+1}%d  score=${score}%.4f  ${docId}#${chunkId}")
      }

    } finally {
      chat.close()
      embedder match { case c: LocalHFClient => c.close(); case _ => () }
    }
  }
}
