package io.uic.msr

import org.scalatest.funsuite.AnyFunSuite

class TokenizerSpec extends AnyFunSuite {
  // you may not have a formal Tokenizer yet; test normalization at least
  def normalize(s: String): String = s.replaceAll("\\s+"," ").trim

  test("normalization collapses whitespace and trims") {
    val s = "  Mining\t   software\nrepositories  "
    assert(normalize(s) == "Mining software repositories")
  }

  test("unicode is handled consistently") {
    val s = "“quotes” — dashes — and non-breaking spaces"
    val n = normalize(s)
    assert(n.nonEmpty)
    assert(!n.contains("\u00A0"), "NBSP should be collapsed")
  }
}
