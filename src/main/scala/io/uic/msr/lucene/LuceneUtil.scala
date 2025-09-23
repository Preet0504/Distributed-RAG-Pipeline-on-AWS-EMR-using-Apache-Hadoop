package io.uic.msr.lucene

import org.apache.lucene.analysis.standard.StandardAnalyzer
import org.apache.lucene.document.{Document, Field, KnnFloatVectorField, StringField, TextField}
import org.apache.lucene.document.Field.Store
//import org.apache.lucene.document.VectorSimilarityFunction
import org.apache.lucene.index.{DirectoryReader, IndexWriter, IndexWriterConfig, VectorSimilarityFunction}
import org.apache.lucene.search.{IndexSearcher, KnnFloatVectorQuery}
//import org.apache.lucene.search.KnnFloatVectorQuery
import org.apache.lucene.store.FSDirectory
import org.apache.lucene.index.IndexWriterConfig.OpenMode

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters._


/** Field names kept in one place so you don't fat-finger them like a clown. */
object LuceneFields {
  val DocId   = "doc_id"     // String
  val ChunkId = "chunk_id"   // String (store as string for easy viewing)
  val Text    = "text"       // Full text chunk, stored
  val Vec     = "vec"        // KNN vector field
}

/** The record you add to the index. */
final case class ChunkRecord(docId: String, chunkId: Int, text: String, vec: Array[Float])

object LuceneUtil {

  /** Create or append to a Lucene index at `indexDir`.
   * Uses StandardAnalyzer and supports KNN vectors via KnnFloatVectorField with COSINE.
   */
  def newIndexWriter(indexDir: Path): IndexWriter = {
    if (!Files.exists(indexDir)) Files.createDirectories(indexDir)
    val dir  = FSDirectory.open(indexDir)
    val conf = new IndexWriterConfig(new StandardAnalyzer())
    conf.setOpenMode(OpenMode.CREATE_OR_APPEND)
    new IndexWriter(dir, conf)
  }

  /** Build a Lucene Document from a record. Text is stored so you can show snippets later. */
  def toDocument(rec: ChunkRecord): Document = {
    val d = new Document()
    d.add(new StringField(LuceneFields.DocId,   rec.docId, Store.YES))
    d.add(new StringField(LuceneFields.ChunkId, rec.chunkId.toString, Store.YES))
    d.add(new TextField(LuceneFields.Text,      rec.text, Store.YES))
    // Vector field – IMPORTANT: the similarity here must match your retrieval math (cosine/IP)
    d.add(new KnnFloatVectorField(LuceneFields.Vec, rec.vec, VectorSimilarityFunction.COSINE))
    d
  }

  /** Add one record to writer. */
  def add(writer: IndexWriter, rec: ChunkRecord): Unit = {
    writer.addDocument(toDocument(rec))
  }

  /** Commit and close safely. */
  def commitAndClose(writer: IndexWriter): Unit = {
    writer.commit()
    writer.close()
  }

  /** Open an IndexSearcher on a directory, run f, close resources. */
  def withSearcher[A](indexDir: Path)(f: IndexSearcher => A): A = {
    val dir = FSDirectory.open(indexDir)
    val reader = DirectoryReader.open(dir)
    try {
      val searcher = new IndexSearcher(reader)
      f(searcher)
    } finally {
      reader.close()
      dir.close()
    }
  }

  /** Run a vector KNN search and return (score, docId, chunkId, text).
   * - `k` is how many neighbors you want.
   * - Assumes vectors were indexed under LuceneFields.Vec with COSINE.
   */
  def knnTopK(indexDir: Path, queryVec: Array[Float], k: Int): Vector[(Float, String, Int, String)] = {
    withSearcher(indexDir) { searcher =>
      val q = new KnnFloatVectorQuery(LuceneFields.Vec, queryVec, k)
      val top = searcher.search(q, k) // TopDocs
      top.scoreDocs.toVector.map { sd =>
        val doc  = searcher.doc(sd.doc)
        val id   = doc.get(LuceneFields.DocId)
        val cid  = doc.get(LuceneFields.ChunkId)
        val text = doc.get(LuceneFields.Text)
        (sd.score, id, Option(cid).getOrElse("0").toInt, text)
      }
    }
  }

  /** Quick helper to count docs. */
  def docCount(indexDir: Path): Int = {
    val dir = FSDirectory.open(indexDir)
    val reader = DirectoryReader.open(dir)
    try reader.maxDoc()
    finally { reader.close(); dir.close() }
  }
}
