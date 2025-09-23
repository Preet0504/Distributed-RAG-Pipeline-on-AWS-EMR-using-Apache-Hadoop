package io.uic.msr

import org.scalatest.funsuite.AnyFunSuite
import java.nio.file.Files
import java.nio.file.Path

import org.apache.pdfbox.pdmodel.{PDDocument, PDPage}
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.PDPageContentStream

import io.uic.msr.ingest.Pdfs

class PdfsSpec extends AnyFunSuite {

  /** Create a simple PDF with visible text, return temp path. */
  private def makeSamplePdf(text: String): Path = {
    import org.apache.pdfbox.pdmodel.{PDDocument, PDPage}
    import org.apache.pdfbox.pdmodel.font.PDType1Font
    import org.apache.pdfbox.pdmodel.PDPageContentStream
    import java.nio.file.Files

    val doc  = new PDDocument()
    val page = new PDPage()
    doc.addPage(page)

    val cs = new PDPageContentStream(doc, page)
    cs.beginText()
    cs.setFont(PDType1Font.HELVETICA, 12)
    cs.setLeading(16f)                   // line spacing
    cs.newLineAtOffset(72f, 700f)        // margin

    // IMPORTANT: never feed control chars to showText; strip \r
    text.linesIterator.foreach { rawLine =>
      val line = rawLine.replace("\r", "")
      cs.showText(line)
      cs.newLine()                       // move to next line by 'leading'
    }

    cs.endText()
    cs.close()

    val tmp = Files.createTempFile("pdfs-spec-", ".pdf")
    doc.save(tmp.toFile)
    doc.close()
    tmp
  }


  test("readText extracts non-empty normalized text from a simple PDF") {
    val content =
      """Mining Software Repositories (MSR)
        |analyze version control and issue trackers.""".stripMargin
    val p = makeSamplePdf(content)

    val text = Pdfs.readText(p)
    assert(text.nonEmpty, "PDF text should not be empty")
    assert(text.contains("Mining Software Repositories (MSR)"))
    assert(text.contains("analyze version control"), "expected phrase missing")
  }
}
