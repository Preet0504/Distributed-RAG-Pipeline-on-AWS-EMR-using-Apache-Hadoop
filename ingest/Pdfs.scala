//package io.uic.msr.ingest
//
//import java.io.ByteArrayInputStream
//import java.nio.file.{Files, Path}
//import scala.util.Using
//
//import org.apache.pdfbox.pdmodel.PDDocument
//import org.apache.pdfbox.text.PDFTextStripper
//
///** PDF utilities: read text from PDFs, normalized. */
//object Pdfs {
//
//  /** Collapse whitespace & trim. Keep it in one place so behavior is uniform. */
//  private def normalize(s: String): String =
//    s.replaceAll("\\s+", " ").trim
//
//  /** Read all bytes from a file and extract normalized text. */
//  def readText(path: Path): String = {
//    val bytes = Files.readAllBytes(path)
//    readText(bytes)
//  }
//
//  /** Extract normalized text from raw PDF bytes. */
//  def readText(bytes: Array[Byte]): String = {
//    // Using.resource ensures close() even on exceptions (no leaks)
//    Using.resource(PDDocument.load(new ByteArrayInputStream(bytes))) { doc =>
//      // If encrypted, try to open with empty password; otherwise throw a clear error
//      if (doc.isEncrypted) {
//        // If you need to support owner-passworded docs, you can attempt decryption here
//        // but for this homework, failing fast is fine:
//        throw new IllegalArgumentException("Encrypted PDF not supported (no password provided).")
//      }
//
//      val stripper = new PDFTextStripper()
//      // Make text order more reliable across some PDFs
//      stripper.setSortByPosition(true)
//
//      val raw = stripper.getText(doc)
//      normalize(raw)
//    }
//  }
//}