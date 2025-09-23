package io.uic.msr

import org.scalatest.funsuite.AnyFunSuite
import io.uic.msr.chunk.Chunker

class E2EIndexBuildSpec extends AnyFunSuite {

  // This is a smoke test placeholder: once you implement BuildLucene CLI,
  // call its core method directly instead of shelling out.

  test("tiny pipeline produces at least one chunk vector") {
    val sampleText =
      """Mining Software Repositories (MSR) analyze version control, issues, and reviews
        |to understand developer behavior and software evolution.""".stripMargin

    // pretend to run: extract -> chunk -> embed
    val W=80; val O=16
//    val chunks = sampleText.grouped(W).map(_.toString).toVector // stub: replace with your Chunker.split
    val chunks = Chunker.split(sampleText, W, O)
    assert(chunks.nonEmpty, "no chunks, you muppet.")

    val dim = 32
    val vectors = chunks.map(_ => Array.fill(dim)(0.01f))
    assert(vectors.nonEmpty && vectors.forall(_.length==dim))
  }
}
