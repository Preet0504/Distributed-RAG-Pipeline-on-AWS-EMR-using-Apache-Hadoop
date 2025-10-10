// file: src/test/scala/io/uic/msr/chunk/ChunkerSuite.scala
package io.uic.msr.chunk

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import java.nio.file.Path

class ChunkerSuite extends AnyFunSuite with Matchers {

  // --- Chunker.normalize Tests ---

  test("normalize should collapse all mixed whitespace into a single space and trim") {
    val input = "  \t This \n\t has   multiple\r\n spaces. \n "
    Chunker.normalize(input) should be ("This has multiple spaces.")
  }

  // --- Chunker.split Tests ---

  // Configuration for window/overlap
  private val WINDOW = 20
  private val OVERLAP = 5
  private val THRESHOLD = (WINDOW * 0.6).toInt // 12

  private def split(s: String): Vector[String] = Chunker.split(s, WINDOW, OVERLAP)

  test("split should cut chunk short at sentence boundary when index is >= 60% threshold") {
    // Boundary is at index 18 (18 >= 12). Should cut.
    val text = "This is a sentence. Next one."

    // Chunk 1 (0-20): "This is a sentence. " -> Cut at 19 to get "This is a sentence." (length 19)
    // Next start: 19 - 5 = 14.
    split(text).head should be ("This is a sentence.")
  }

  test("split should NOT cut chunk short if sentence boundary is before 60% threshold") {
    // Boundary is at index 1 (1 < 12). Should take full window (20 chars).
    val text = "A. This is a very very long sentence."

    // Chunk 1 (0-20): "A. This is a very ve"
    split(text).head should be ("A. This is a very ve")
  }

  test("split should correctly calculate next stride (piece.length - overlap)") {
    val text = "A very long sentence, which exceeds the window, ending right here."

    // WINDOW=20. OVERLAP=5.
    // Chunk 1 (0-20): "A very long sentence"
    // No boundary found past 12. Piece is full slice (length 20).
    // Next start: 20 - 5 = 15.

    val chunk1 = split(text).head
    chunk1.length should be (20)

    val chunk2 = split(text)(1)
    chunk2.startsWith("entence, which") // Should start at index 15
    chunk2 should be (" sentence, which exceeds the window, ending right here.")
  }

  /**
   * INSIGHT: Pdfs.readText is not unit-testable because it performs direct I/O with PDFBox. 
   * It should be tested as an integration test, or refactored behind an injectable trait.
   */
}