package io.uic.msr

import org.scalatest.funsuite.AnyFunSuite
import java.nio.file.Files
import org.apache.lucene.store.FSDirectory
import org.apache.lucene.analysis.standard.StandardAnalyzer
import org.apache.lucene.index.{IndexWriter, IndexWriterConfig, DirectoryReader}
import org.apache.lucene.document.{Document, StringField, TextField, Field}
import org.apache.lucene.search.IndexSearcher
import org.apache.lucene.index.VectorSimilarityFunction
import org.apache.lucene.document.KnnFloatVectorField

class LuceneShardSpec extends AnyFunSuite {

  test("can write and read a shard with vector field") {
    val tmp = Files.createTempDirectory("lucene-shard-test")
    val dir = FSDirectory.open(tmp)
    val iw  = new IndexWriter(dir, new IndexWriterConfig(new StandardAnalyzer()))

    val dim = 16
    val doc = new Document()
    doc.add(new StringField("doc_id", "testDoc", Field.Store.YES))
    doc.add(new StringField("chunk_id", "0", Field.Store.YES))
    doc.add(new TextField("text", "hello developer repository", Field.Store.YES))
    doc.add(new KnnFloatVectorField("vec", Array.fill(dim)(0.1f), VectorSimilarityFunction.COSINE))
    iw.addDocument(doc)
    iw.commit(); iw.close()

    val reader = DirectoryReader.open(dir)
    val searcher = new IndexSearcher(reader)
    assert(reader.numDocs() == 1)
    reader.close(); dir.close()
  }
}
