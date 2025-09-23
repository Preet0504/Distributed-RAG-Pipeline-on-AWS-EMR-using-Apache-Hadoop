package io.uic.msr

import org.scalatest.funsuite.AnyFunSuite
import io.uic.msr.chunk.Chunker

class ChunkerSpec extends AnyFunSuite {

  test("stride is window - overlap and last window allowed to be shorter") {
    val L = 5000
    val W = 1200
    val O = 200
    val S = W - O
    val text = "a" * L
    val chunks = Chunker.split(text, W, O)

    assert(chunks.nonEmpty, "no chunks? you donut.")
    // expected ~ ceil((L-W)/S)+1
    val expected = math.ceil((L - W).toDouble / S).toInt + 1
    // allow a tolerance of ±1 because of sentence boundary cuts
    assert(math.abs(chunks.length - expected) <= 1, s"expected ~ $expected, got ${chunks.length}")
  }

  test("overlap is preserved between consecutive chunks") {
    val W = 100
    val O = 20
    val base = ("0123456789" * 20).take(500)
    val chunks = Chunker.split(base, W, O)
    chunks.sliding(2).foreach {
      case Vector(a, b) =>
        val tail = a.takeRight(O)
        val head = b.take(O)
        assert(tail == head, "overlap not preserved — fix your sliding logic.")
      case _ => // ignore
    }
  }
}
