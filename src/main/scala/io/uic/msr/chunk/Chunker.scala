package io.uic.msr.chunk

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.nio.file.{Files, Path}
import io.uic.msr.AppConfig.Chunk // Assuming Chunk is a configuration object

object Pdfs:
  /**
   * Reads text from a local PDF file path using PDFBox.
   * * TESTABILITY CONCERN: This function performs direct local file I/O (`Files.readAllBytes`)
   * and relies on the complex external library PDFBox (`PDDocument.load`).
   * For unit testing, it's best to isolate this logic behind a trait (e.g., `PDFReader`)
   * so that the consumer (like RagMapper) can be tested by mocking the PDF reading result.
   */
  def readText(p: Path): String =
    val bytes = Files.readAllBytes(p)
    val doc   = PDDocument.load(new ByteArrayInputStream(bytes))
    try PDFTextStripper().getText(doc) finally doc.close()

object Chunker:
  /**
   * Normalizes text by collapsing all whitespace (spaces, tabs, newlines) 
   * into a single space and trimming the result.
   */
  def normalize(s: String): String = s.replaceAll("\\s+"," ").trim

  /**
   * Splits text into chunks using a variable-stride window with sentence boundary detection.
   * This is a good implementation for RAG, prioritizing semantically coherent chunks.
   * * @param s The cleaned, normalized input text.
   * @param window The maximum desired chunk length.
   * @param overlap The fixed number of characters to overlap between chunks.
   * @return A Vector of text chunks.
   */
  def split(s: String, window: Int = Chunk.window, overlap: Int = Chunk.overlap): Vector[String] =
    val clean = normalize(s)
    val out   = Vector.newBuilder[String]
    var i = 0
    while i < clean.length do
      val end   = (i + window).min(clean.length)
      val slice = clean.substring(i, end)
      // 1. Find the last sentence/paragraph boundary within the slice.
      val cut   = slice.lastIndexWhere(ch => ch == '.' || ch == '\n')

      // 2. Adaptive Cut-Off Logic: 
      // Only cut the chunk short if the boundary is past 60% of the window size.
      // This prevents overly short, single-word chunks when no boundary is found early.
      val piece = if cut >= (window * 0.6).toInt then slice.substring(0, cut + 1) else slice
      out += piece

      // 3. Variable Stride:
      // The step is based on the final piece length minus the overlap, 
      // ensuring the next chunk starts at the correct, variable position.
      // .max(1) prevents infinite loops on empty chunks.
      i += (piece.length - overlap).max(1)
    out.result()