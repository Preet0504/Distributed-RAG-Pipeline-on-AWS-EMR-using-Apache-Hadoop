// file: src/main/scala/io/uic/msr/stats/TokenStatsApp.scala
package io.uic.msr.stats

import java.nio.file.{Files, Paths}
import java.text.Normalizer
import scala.jdk.CollectionConverters.*
import scala.collection.mutable
import java.io.PrintWriter
import io.uic.msr.AppConfig._
import io.uic.msr.chat.OllamaClient
import io.uic.msr.embed.{Embeddings, LocalHFClient}

private object Yaml {
  def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
  def line(k: String, v: String, indent: Int = 2): String =
    " " * indent + s"$k: \"$v\""
}

// Canonicalize like the Mapper
private def canon(s: String): String = {
  val nfkc = Normalizer.normalize(s, Normalizer.Form.NFKC)
  nfkc.toLowerCase.replaceAll("[’ʻʼ`´]", "'").trim
}

object TokenStatsApp {
  final case class Row(token: String, freq: Int, id: Int)

  def run(vocabDir: java.nio.file.Path, outDir: java.nio.file.Path, k: Int): Unit = {
    Files.createDirectories(outDir)

    // 1) Aggregate vocab (robust to "token<TAB>count")
    val counts = mutable.HashMap.empty[String, Int]
    Files.walk(vocabDir).iterator().asScala
      .filter(p => Files.isRegularFile(p) && p.getFileName.toString.startsWith("vocab-"))
      .foreach { p =>
        Files.readAllLines(p).asScala.foreach { line =>
          val parts = line.split("\t", -1)
          if (parts.nonEmpty) {
            val tok0 = parts(0).trim
            if (tok0.nonEmpty) {
              val tok = canon(tok0)
              val inc = if (parts.length >= 2) parts(1).trim.toIntOption.getOrElse(1) else 1
              counts.update(tok, counts.getOrElse(tok, 0) + inc)
            }
          }
        }
      }

    val rows = counts.toVector
      .sortBy{ case (tok, cnt) => (-cnt, tok) }
      .zipWithIndex
      .map{ case ((tok, cnt), idx) => Row(tok, cnt, idx) }

    // 2) vocab.csv: token,token_id,freq
    val vocabCsv = outDir.resolve("vocab.csv")
    val pw = new PrintWriter(Files.newBufferedWriter(vocabCsv))
    try {
      pw.println("token,token_id,freq")
      rows.foreach(r => pw.println(s"${esc(r.token)},${r.id},${r.freq}"))
    } finally pw.close()

    // Prepare data
    val tokens = rows.map(_.token).toVector
    val ids    = rows.map(_.id).toVector
    val freqs  = rows.map(_.freq).toVector

    // 3) Embed tokens (normalized => dot == cosine). Batching optional knobs.
//    val batchSize = sys.env.get("HF_EMBED_BATCH").flatMap(_.toIntOption).getOrElse(256)
//    val batchSize = Ollama.batchSize
//    val embedder: Embeddings = new LocalHFClient(
//      baseUrl     = sys.env.getOrElse("HF_EMBED_HOST","http://127.0.0.1:8089"),
//      defaultDims = Some(768),
//      normalize   = true
//    )
//    def batchedEmbed(all: Vector[String], batch: Int)(f: Vector[String] => Vector[Array[Float]]): Vector[Array[Float]] = {
//      val out = scala.collection.mutable.ArrayBuffer[Array[Float]]()
//      var i = 0
//      while (i < all.length) {
//        val j = math.min(i + batch, all.length)
//        out ++= f(all.slice(i, j))
//        i = j
//      }
//      out.toVector
//    }
//    val vecs = batchedEmbed(tokens, batchSize)(OllamaClient.generateEmbeddingsBatch)
//    embedder match { case c: LocalHFClient => c.close(); case _ => () }
    val vecs = OllamaClient.generateEmbeddingsBatch(tokens).flatten.toVector

    // 4) token_neighbors.csv (k-nearest; still useful for inspection)
    val nnCsv = outDir.resolve("token_neighbors.csv")
    val pn = new PrintWriter(Files.newBufferedWriter(nnCsv))
    try {
      pn.println("token,neighbor,score")
      val n = vecs.length
      def dot(a:Array[Float], b:Array[Float]) = {
        var s=0.0; var i=0; while(i<a.length){ s+= a(i)*b(i); i+=1}; s
      }
      var i = 0
      while (i < n) {
        val heap = new scala.collection.mutable.PriorityQueue[(Double, Int)]()(Ordering.by(_._1))
        var j = 0
        while (j < n) {
          if (i != j) {
            val s = dot(vecs(i), vecs(j))
            heap.enqueue((s, j))
          }
          j += 1
        }
        val top = heap.dequeueAll.take(k min heap.size)
        top.foreach { case (score, jidx) =>
          pn.println(s"${esc(tokens(i))},${esc(tokens(jidx))},${"%.6f".format(score)}")
        }
        i += 1
      }
    } finally pn.close()

    // 5) stats.csv + stats.yaml WITHOUT embeddings
    val statsCsv = outDir.resolve("stats.csv")
    val ps = new PrintWriter(Files.newBufferedWriter(statsCsv))
    try {
      ps.println("word,token_id,freq,similar_word,similar_word_id,cosine")
      val n = vecs.length
      def dot(a:Array[Float], b:Array[Float]) = {
        var s=0.0; var i=0; while(i<a.length){ s+= a(i)*b(i); i+=1}; s
      }
      var i = 0
      while (i < n) {
        var bestJ = -1
        var bestS = Double.NegativeInfinity
        var j = 0
        while (j < n) {
          if (i != j) {
            val s = dot(vecs(i), vecs(j))
            if (s > bestS) { bestS = s; bestJ = j }
          }
          j += 1
        }
        if (bestJ >= 0) {
          ps.println(
            s"${esc(tokens(i))},${ids(i)},${freqs(i)}," +
              s"${esc(tokens(bestJ))},${ids(bestJ)},${"%.6f".format(bestS)}"
          )
        } else {
          ps.println(s"${esc(tokens(i))},${ids(i)},${freqs(i)},,,${"%.6f".format(-1.0)}")
        }
        i += 1
      }
    } finally ps.close()

    val statsYaml = outDir.resolve("stats.yaml")
    val py = new PrintWriter(Files.newBufferedWriter(statsYaml))
    try {
      py.println("stats:")
      Files.readAllLines(statsCsv).asScala.drop(1).foreach { ln =>
        val parts = splitCsvLine(ln, expected = 6)
        py.println("-")
        py.println(Yaml.line("word",            Yaml.esc(parts(0))))
        py.println(Yaml.line("token_id",        parts(1)))
        py.println(Yaml.line("freq",            parts(2)))
        py.println(Yaml.line("similar_word",    Yaml.esc(parts(3))))
        py.println(Yaml.line("similar_word_id", parts(4)))
        py.println(Yaml.line("cosine",          parts(5)))
      }
    } finally py.close()

    println(s"[TokenStatsApp] Wrote:\n- $vocabCsv\n- $nnCsv\n- $statsCsv\n- $statsYaml")
  }

  private def esc(s:String) = s.replace("\"","\"\"")

  // Minimal CSV splitter honoring quotes; fine for our schema
  private def splitCsvLine(line: String, expected: Int): Array[String] = {
    val out = scala.collection.mutable.ArrayBuffer.empty[String]
    val sb  = new StringBuilder
    var i = 0; var inQ = false
    while (i < line.length) {
      val ch = line.charAt(i)
      ch match {
        case '"' => inQ = !inQ
        case ',' if !inQ => out += sb.toString; sb.clear()
        case _ => sb.append(ch)
      }
      i += 1
    }
    out += sb.toString
    out.toArray
  }
}
