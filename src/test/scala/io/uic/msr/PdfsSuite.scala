// file: src/test/scala/io/uic/msr/chunk/PdfsSuite.scala
package io.uic.msr.chunk

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import java.nio.file.Paths
import scala.util.{Try, Success, Failure}

/**
 * INSIGHT: This is an Integration Test. It verifies the binding between
 * your Pdfs.readText logic and the external PDFBox library, ensuring both 
 * file I/O and PDF parsing work correctly on the local runtime environment.
 * The test is @Ignore by default until the required fixture file is set up.
 */
class PdfsSuite extends AnyFunSuite with Matchers {

  // The expected text content of the dummy PDF fixture file
  val ExpectedText = "This is a simple PDF document for testing purposes."

  test("readText should correctly extract text from a dummy PDF fixture using PDFBox") {

    // 1. Locate the test resource file
    val resourceUrl = getClass.getClassLoader.getResource("dummy.pdf")

    // Fail immediately if the file is not found, providing a clear instruction
    assert(resourceUrl != null, "ERROR: The dummy.pdf fixture file was not found. See setup instructions.")

    val pdfPath = Paths.get(resourceUrl.toURI)

    // 2. Execute the function under test
    val resultTry = Try {
      Pdfs.readText(pdfPath)
    }

    // 3. Verification
    resultTry match {
      case Success(text) =>
        // Normalize whitespace for robust comparison
        val normalizedText = text.replaceAll("\\s+", " ").trim
        normalizedText should include (ExpectedText)

        // Ensure the entire PDFBox pipeline ran without throwing an exception
        normalizedText.length should be > ExpectedText.length - 10

      case Failure(e) =>
        fail(s"PDFBox failed to read the PDF fixture. Check native library or PDFBox version compatibility. Error: ${e.getMessage}", e)
    }
  }
}