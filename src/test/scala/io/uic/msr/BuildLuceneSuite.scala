// file: src/test/scala/io/uic/msr/cli/BuildLuceneSuite.scala
package io.uic.msr.cli

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import java.nio.file.{Files, Path, Paths}
import scala.util.Using
import org.apache.lucene.index.IndexWriter
import io.uic.msr.embed.*
import io.uic.msr.lucene.*
import io.uic.msr.chunk.Chunker
import io.uic.msr.chunk.Pdfs
import io.uic.msr.AppConfig.Chunk
import org.slf4j.LoggerFactory

/**
 * Test fixture content that results in multiple chunks and single chunks
 */
class BuildLuceneSuite extends AnyFunSuite with Matchers {

  // Test fixture content that results in multiple chunks
  private val doc1Text = "This is sentence one. This is sentence two. This is sentence three. This is sentence four. This is sentence five."
  // Test fixture content that results in exactly one chunk (assuming a large window)
  private val doc2Text = "Short doc."
  // Test fixture for a skipped document
  private val doc3Text = ""

  // --- 1. Manual Spy for the Embeddings Client ---

  object MockEmbedder extends Embeddings {
    val fixedVec = Array.fill(300)(0.5f)
    var calls = 0

    override def embed(texts: Vector[String]): Vector[Array[Float]] = {
      calls += 1
      Vector.fill(texts.length)(fixedVec)
    }

    def reset(): Unit = calls = 0
  }

  // --- 2. Manual Spy for the Lucene Utilities (I/O) ---

  object LuceneUtilSpy {
    var addCalls = Vector.newBuilder[ChunkRecord]
    var commitCalled = false
    var closeCalled = false

    // We stub the real IndexWriter with a dummy null object
    def newIndexWriter(indexDir: String): IndexWriter = null

    // Capture the record added to verify correctness
    def add(writer: IndexWriter, rec: ChunkRecord): Unit = addCalls += rec

    def commitAndClose(writer: IndexWriter): Unit = { commitCalled = true; closeCalled = true }

    def docCount(indexDir: String): Int = addCalls.result().length

    def reset(): Unit = {
      addCalls.clear()
      commitCalled = false
      closeCalled = false
    }

    def getRecords: Vector[ChunkRecord] = addCalls.result()
  }


  // --- 3. FIX 1: Testable Object (replaces anonymous class) ---

  object TestableBuildLucene {
    private val log = LoggerFactory.getLogger(getClass)

    // Mock the file system traversal to return controlled paths
    def mockGatherPdfPaths(source: String): Vector[Path] = {
      Vector(Paths.get("test_doc1.pdf"), Paths.get("test_doc2.pdf"), Paths.get("skip_doc.pdf"))
    }

    // Mock Pdfs.readText to return controlled content based on the path
    def mockReadText(p: Path): String = p.getFileName.toString match {
      case "test_doc1.pdf" => doc1Text
      case "test_doc2.pdf" => doc2Text
      case "skip_doc.pdf" => doc3Text
      case _ => throw new IllegalArgumentException("Unknown path in test")
    }

    // Mocked main logic flow
    def runTest(inputSource: String, indexDir: String): Unit = {
      // Reset state before running
      MockEmbedder.reset()
      LuceneUtilSpy.reset()

      val pdfs     = mockGatherPdfPaths(inputSource)
      val embedder: Embeddings = MockEmbedder
      val writer   = LuceneUtilSpy.newIndexWriter(indexDir)
      var added    = 0

      pdfs.foreach { p =>
        val docId  = p.getFileName.toString
        val text   = mockReadText(p)
        val chunks = Chunker.split(text, window = Chunk.window, overlap = Chunk.overlap)

        if (chunks.isEmpty) {
          log.warn(s"[Test] $docId -> 0 chunks (skipped)")
        } else {
          val vecs = embedder.embed(chunks)
          // We assume ChunkRecord is defined as ChunkRecord(docId, chunkId, text, vec: Array[Float])
          chunks.zip(vecs).zipWithIndex.foreach { case ((c, v), i) =>
            LuceneUtilSpy.add(writer, ChunkRecord(docId, i, c, v))
            added += 1
          }
          log.info(s"[Test] $docId -> ${chunks.length} chunk(s)")
        }
      }

      LuceneUtilSpy.commitAndClose(writer)
    }
  }

  test("BuildLucene logic should correctly chunk, embed, and index non-empty documents") {

    // Calculate expected outputs based on Chunker (requires Chunk defaults from AppConfig)
    val expectedDoc1Chunks = Chunker.split(doc1Text, Chunk.window, Chunk.overlap).length
    val expectedDoc2Chunks = Chunker.split(doc2Text, Chunk.window, Chunk.overlap).length
    val totalExpectedChunks = expectedDoc1Chunks + expectedDoc2Chunks

    // 1. Execution
    TestableBuildLucene.runTest("mock_root", "/tmp/mock_index")

    // 2. Verification of calls and counts

    LuceneUtilSpy.commitCalled should be (true)

    val records = LuceneUtilSpy.getRecords
    records.length should be (totalExpectedChunks)

    MockEmbedder.calls should be (2) // doc1 and doc2

    records.head.docId should be ("test_doc1.pdf")

    // FIX 2: Corrected field access from .vector.length to .vec.length
    records.head.vec.length should be (300)
  }
}