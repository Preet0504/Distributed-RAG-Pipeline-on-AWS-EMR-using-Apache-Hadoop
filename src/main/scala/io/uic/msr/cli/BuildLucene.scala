package io.uic.msr.cli

import java.nio.file.{Files, Path, Paths}
import scala.jdk.CollectionConverters.*
import com.typesafe.config.ConfigFactory
import org.slf4j.LoggerFactory
import io.uic.msr.embed.*
import io.uic.msr.lucene.*
import io.uic.msr.chunk.Chunker    // your Chunker
import io.uic.msr.chunk.Pdfs
import io.uic.msr.AppConfig._

object BuildLucene {
  private val log = LoggerFactory.getLogger(getClass)
  private def gatherPdfPaths(source: String): Vector[Path] = {

      val root = Paths.get(source)
      require(Files.exists(root), s"pdf root not found: $root")
      Files.walk(root).iterator().asScala
        .filter(p => Files.isRegularFile(p) && p.getFileName.toString.toLowerCase.endsWith(".pdf"))
        .toVector
  }

  def main(args: Array[String]): Unit = {

    if (inputSource == null || inputSource.trim.isEmpty) {
      System.err.println(
        "Usage: BuildLucene <pdfRootDir|--paths=FILE> <indexDir>\n" +
          "Or set defaults in application.conf: app.input.source, app.lucene.index_dir"
      )
      System.exit(1)
    }

    val indexDir = Lucene.indexDir
    val pdfs     = gatherPdfPaths(inputSource)

    log.info(s"[BuildLucene] source='${inputSource}' -> ${pdfs.length} PDF(s)")
    log.info(s"[BuildLucene] indexDir='$indexDir'")
    log.info(s"[BuildLucene] chunking window=${Chunk.window} overlap=${Chunk.overlap}")
    log.info(s"[BuildLucene] embed host=${Embed.hfBaseUrl} dims=${Embed.dims} normalize=${Embed.normalize}")

    val embedder: Embeddings = new LocalHFClient()

    val writer = LuceneUtil.newIndexWriter(indexDir)
    var added  = 0

    try {
      pdfs.foreach { p =>
        val docId  = p.getFileName.toString
        val text   = Pdfs.readText(p)
        val chunks = Chunker.split(text, window = Chunk.window, overlap = Chunk.overlap)

        if (chunks.isEmpty) {
          log.warn(s"[BuildLucene] $docId -> 0 chunks (skipped)")
        } else {
          val vecs = embedder.embed(chunks)
          chunks.zip(vecs).zipWithIndex.foreach { case ((c, v), i) =>
            LuceneUtil.add(writer, ChunkRecord(docId, i, c, v))
            added += 1
          }
          log.info(s"[BuildLucene] $docId -> ${chunks.length} chunk(s)")
        }
      }

      LuceneUtil.commitAndClose(writer)
      log.info(s"[BuildLucene] DONE. Indexed $added chunk(s) into $indexDir (docCount=${LuceneUtil.docCount(indexDir)})")
    } finally {
      embedder match { case c: LocalHFClient => c.close(); case _ => () }
    }
  }
}
