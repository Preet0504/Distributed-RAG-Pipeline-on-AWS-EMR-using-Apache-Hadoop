package io.uic.msr.chunk

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.nio.file.{Files, Path}
import io.uic.msr.AppConfig.Chunk

object Pdfs:
  def readText(p: Path): String =
    val bytes = Files.readAllBytes(p)
    val doc   = PDDocument.load(new ByteArrayInputStream(bytes))
    try PDFTextStripper().getText(doc) finally doc.close()

object Chunker:
  def normalize(s: String): String = s.replaceAll("\\s+"," ").trim
  def split(s: String, window: Int = Chunk.window, overlap: Int = Chunk.overlap): Vector[String] =
    val clean = normalize(s)
    val out   = Vector.newBuilder[String]
    var i = 0
    while i < clean.length do
      val end   = (i + window).min(clean.length)
      val slice = clean.substring(i, end)
      val cut   = slice.lastIndexWhere(ch => ch == '.' || ch == '\n')
      val piece = if cut >= (window * 0.6).toInt then slice.substring(0, cut + 1) else slice
      out += piece
      i += (piece.length - overlap).max(1)
    out.result()
