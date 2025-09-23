package io.uic.msr.cli

import java.nio.file.{Files, Path, Paths}
import scala.jdk.CollectionConverters._

import com.typesafe.config.ConfigFactory
import org.slf4j.LoggerFactory

import io.uic.msr.embed._          // LocalHFClient, Embeddings
import io.uic.msr.lucene._         // LuceneUtil, ChunkRecord
import io.uic.msr.chunk.Chunker    // your Chunker
import io.uic.msr.ingest.Pdfs      // your Pdfs.readText

object BuildLucene {

  private val log = LoggerFactory.getLogger(getClass)
  private val cfg = ConfigFactory.load()

  private final case class AppCfg(
                                   source: String,       // folder or --paths=file
                                   indexDir: String,
                                   winFixWSL: Boolean,
                                   // chunking
                                   maxChars: Int,
                                   overlap: Int,
                                   // embedding
                                   hfBaseUrl: String,
                                   dims: Int,
                                   normalize: Boolean
                                 )

  private def loadCfg(args: Array[String]): AppCfg = {
    val defaultSource  = cfg.getString("app.input.source")
    val defaultIndex   = cfg.getString("app.lucene.index_dir")
    val hfBaseDefault  = cfg.getString("app.embed.hf_base")
    val dimsDefault    = cfg.getInt("app.embed.dims")
    val normDefault    = cfg.getBoolean("app.embed.normalize")
    val maxChars       = cfg.getInt("app.chunk.window")
    val overlap        = cfg.getInt("app.chunk.overlap")

    // CLI override: BuildLucene <pdfRootDir|--paths=FILE> <indexDir>
    val (source, indexDir) =
      if (args.length >= 2) (args(0), args(1)) else (defaultSource, defaultIndex)

    // allow env to override HF base
    val hfBase = sys.env.getOrElse("HF_EMBED_HOST", hfBaseDefault)

    // If you put WSL-style paths (/mnt/f/...) in paths.txt but run JVM on Windows,
    // convert them automatically. You can hard-disable this by flipping to false.
    val winFixWSL = true

    AppCfg(
      source     = source,
      indexDir   = indexDir,
      winFixWSL  = winFixWSL,
      maxChars   = maxChars,
      overlap    = overlap,
      hfBaseUrl  = hfBase,
      dims       = dimsDefault,
      normalize  = normDefault
    )
  }

  /** If a line looks like /mnt/f/some/dir/file.pdf, turn it into F:\some\dir\file.pdf (Windows).
   * If not, return as-is.
   */
  private def normalizePathForWindows(p: String): String = {
    if (p.startsWith("/mnt/") && p.length > 6) {
      val driveLetter = p.charAt(5).toUpper
      val rest = p.substring(6) // after "/mnt/x/"
      s"$driveLetter:\\" + rest.replace('/', '\\')
    } else p
  }

  private def gatherPdfPaths(source: String, winFixWSL: Boolean): Vector[Path] = {
    if (source.startsWith("--paths=")) {
      val listFile = Paths.get(source.stripPrefix("--paths="))
      require(Files.exists(listFile), s"paths file not found: $listFile")
      Files.readAllLines(listFile).asScala
        .map(_.trim)
        .filter(_.nonEmpty)
        .map { raw =>
          val s = if (winFixWSL) normalizePathForWindows(raw) else raw
          Paths.get(s)
        }
        .filter(p => Files.isRegularFile(p) && p.getFileName.toString.toLowerCase.endsWith(".pdf"))
        .toVector
    } else {
      val root = Paths.get(source)
      require(Files.exists(root), s"pdf root not found: $root")
      Files.walk(root).iterator().asScala
        .filter(p => Files.isRegularFile(p) && p.getFileName.toString.toLowerCase.endsWith(".pdf"))
        .toVector
    }
  }

  def main(args: Array[String]): Unit = {
    val app = loadCfg(args)

    if (app.source == null || app.source.trim.isEmpty) {
      System.err.println(
        "Usage: BuildLucene <pdfRootDir|--paths=FILE> <indexDir>\n" +
          "Or set defaults in application.conf: app.input.source, app.lucene.index_dir"
      )
      System.exit(1)
    }

    val indexDir = Paths.get(app.indexDir)
    val pdfs     = gatherPdfPaths(app.source, app.winFixWSL)

    log.info(s"[BuildLucene] source='${app.source}' -> ${pdfs.length} PDF(s)")
    log.info(s"[BuildLucene] indexDir='$indexDir'")
    log.info(s"[BuildLucene] chunking window=${app.maxChars} overlap=${app.overlap}")
    log.info(s"[BuildLucene] embed host=${app.hfBaseUrl} dims=${app.dims} normalize=${app.normalize}")

    val embedder: Embeddings = new LocalHFClient(
      baseUrl     = app.hfBaseUrl,
      defaultDims = Some(app.dims),
      normalize   = app.normalize
    )

    val writer = LuceneUtil.newIndexWriter(indexDir)
    var added  = 0

    try {
      pdfs.foreach { p =>
        val docId  = p.getFileName.toString
        val text   = Pdfs.readText(p)
        val chunks = Chunker.split(text, window = app.maxChars, overlap = app.overlap)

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
