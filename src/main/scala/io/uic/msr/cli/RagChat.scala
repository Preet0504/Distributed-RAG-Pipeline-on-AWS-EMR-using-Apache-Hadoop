package io.uic.msr.cli

import java.nio.file.{Path, Paths}
import scala.jdk.CollectionConverters.*

import io.uic.msr.embed.*              // Embeddings, LocalHFClient
import io.uic.msr.chat.OllamaChatClient

import org.apache.lucene.index.DirectoryReader
import org.apache.lucene.store.FSDirectory
import org.apache.lucene.search.IndexSearcher
import org.apache.lucene.search.KnnFloatVectorQuery
import org.apache.lucene.document.Document
import org.apache.lucene.search.ScoreDoc

object RagChat {

  private final case class Hit(docId: String, chunkId: Int, score: Float, text: String)

  private def searchTopK(indexDir: Path, queryVec: Array[Float], k: Int, vecField: String): Vector[Hit] = {
    val dir   = FSDirectory.open(indexDir)
    val r     = DirectoryReader.open(dir)
    val s     = new IndexSearcher(r)
    val q     = new KnnFloatVectorQuery(vecField, queryVec, k)
    val top   = s.search(q, k)
    val hits  = top.scoreDocs.toVector.map { sd =>
      val doc: Document = s.doc(sd.doc)
      val docId   = doc.get("doc_id")
      val chunkId = Option(doc.get("chunk_id")).flatMap(s => s.toIntOption).getOrElse(0)
      val text    = doc.get("text")
      Hit(docId, chunkId, sd.score, text)
    }
    r.close()
    dir.close()
    hits
  }

  private def makeContext(hits: Vector[Hit], maxChars: Int): String = {
    // simple packing with truncation
    val sb = new StringBuilder
    hits.foreach { h =>
      val t = if (h.text.length > 1200) h.text.take(1200) + " …" else h.text
      sb.append(s"--- doc=${h.docId} chunk=${h.chunkId} score=${"%.4f".format(h.score)} ---\n")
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
    val indexDir  = Paths.get(args(0))
    val topK      = args(1).toIntOption.getOrElse(5)
    val question  = args.drop(2).mkString(" ").trim
    val vecField  = sys.env.getOrElse("LUCENE_VEC_FIELD", "vec")
    val chatModel = sys.env.getOrElse("CHAT_MODEL", "llama3.1:8b")

    // same embedder you used when building index (HF local)
    val embedder: Embeddings = new LocalHFClient(
      baseUrl     = sys.env.getOrElse("HF_EMBED_HOST", "http://127.0.0.1:8089"),
      defaultDims = Some(768),
      normalize   = true
    )
    val chat = new OllamaChatClient()

    try {
      println(s"[RagChat] Q: $question")
      // 1) embed the question
      val qVec = embedder.embed(Vector(question)).headOption.getOrElse {
        throw new RuntimeException("failed to embed question")
      }

      // 2) search Lucene HNSW
      val hits = searchTopK(indexDir, qVec, topK, vecField)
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
      hits.zipWithIndex.foreach { case (h, i) =>
        println(f"  #${i+1}%d  score=${h.score}%.4f  ${h.docId}#${h.chunkId}")
      }

    } finally {
      chat.close()
      embedder match { case c: LocalHFClient => c.close(); case _ => () }
    }
  }
}
