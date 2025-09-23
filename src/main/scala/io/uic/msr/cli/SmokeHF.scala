package io.uic.msr.cli

import io.uic.msr.embed.*

object SmokeHF {
  def main(args: Array[String]): Unit = {
    val embedder: Embeddings = new LocalHFClient(
      baseUrl     = sys.env.getOrElse("HF_EMBED_HOST","http://127.0.0.1:8089"),
      defaultDims = Some(768),
      normalize   = true
    )
    val texts = Vector("hello world", "mining software repositories analyze developer behavior")
    val vecs  = embedder.embed(texts)
    println(s"[SmokeHF] got ${vecs.length} vectors, dim=${vecs.head.length}")
    println(s"[SmokeHF] first8=${vecs.head.take(8).mkString(", ")}")
  }
}
