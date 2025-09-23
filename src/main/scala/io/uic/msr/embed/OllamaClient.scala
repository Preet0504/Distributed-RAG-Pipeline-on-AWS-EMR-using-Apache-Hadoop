package io.uic.msr.embed
object OllamaClient {
  def embed(texts: Vector[String], model: String, dim: Int): Vector[Array[Float]] =
    texts.map(_ => Array.fill(dim)(0.0f))
}
