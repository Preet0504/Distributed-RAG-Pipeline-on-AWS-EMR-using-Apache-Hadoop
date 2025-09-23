package io.uic.msr

import org.scalatest.funsuite.AnyFunSuite

class OllamaClientSpec extends AnyFunSuite {

  // stub — replace with your real client
  object OllamaClient {
    def embed(texts: Vector[String], model: String, dim: Int): Vector[Array[Float]] =
      texts.map(_ => Array.fill(dim)(0.0f))
  }

  test("batch N → N vectors with correct dimension") {
    val in  = Vector.fill(7)("lorem ipsum")
    val dim = 512
    val out = OllamaClient.embed(in, "mxbai-embed-large", dim)
    assert(out.length == in.length)
    assert(out.forall(_.length == dim))
  }

  test("empty input returns empty output without exploding") {
    val out = OllamaClient.embed(Vector.empty, "mxbai-embed-large", 256)
    assert(out.isEmpty)
  }
}
