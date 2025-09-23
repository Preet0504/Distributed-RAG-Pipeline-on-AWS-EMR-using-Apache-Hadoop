package io.uic.msr.cli

import io.uic.msr.embed.*

object SmokeEmbeds {
  def main(args: Array[String]): Unit = {
    // We’re using the local HF server now, not Ollama.
    val texts = Vector(
      "hello world",
      "mining software repositories analyze developer behavior"
    )

    // Point to your FastAPI server (uvicorn) from step 1
    val embedder: Embeddings = new LocalHFClient(
      baseUrl     = sys.env.getOrElse("HF_EMBED_HOST", "http://127.0.0.1:8089"),
      defaultDims = Some(768),
      normalize   = true
    )

    try {
      val vecs = embedder.embed(texts)
      println(s"[SmokeEmbeds] got ${vecs.length} vector(s)")
      require(vecs.length == texts.length, s"expected ${texts.length} vectors, got ${vecs.length}")

      val dim = vecs.headOption.map(_.length).getOrElse(0)
      println(s"[SmokeEmbeds] ok: got ${vecs.length} vectors, dim=$dim")

      // tiny preview
      vecs.zipWithIndex.foreach { case (v, i) =>
        val preview = v.take(8).map(f => f.formatted("%1.4f")).mkString(", ")
        println(s"  [$i] ${texts(i).take(40)} -> [$preview, ...]")
      }
    } finally {
      // Call close() only if your Embeddings trait defines it.
      // If your trait doesn't have close(), either add:
      //   def close(): Unit = ()
      // to the trait, or just delete the next line.
      embedder match {
        case c: LocalHFClient => c.close()
        case _ => ()
      }
    }
  }
}
