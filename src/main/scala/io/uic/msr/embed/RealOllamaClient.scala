package io.uic.msr.embed

import sttp.client3.*
import sttp.client3.circe.*
import io.circe.*
import io.circe.generic.semiauto.*

// ----- JSON models -----
final case class EmbedReq(model: String, input: Vector[String])
final case class EmbedResp(embeddings: Vector[Vector[Float]])

object JsonCodecs {
  // Encoder for request body
  given Encoder[EmbedReq] = deriveEncoder

  // Decoder that accepts both {"embeddings":[...]} and {"embedding":[...]} (single input)
  given Decoder[EmbedResp] =
  Decoder.instance { c =>
    c.downField("embeddings").as[Vector[Vector[Float]]].map(EmbedResp.apply)
      .orElse(c.downField("embedding").as[Vector[Float]].map(v => EmbedResp(Vector(v))))
  }
}

/** Production Ollama embeddings client with batching, retries, and optional L2 normalization.
 *
 * Use this from CLI/MR; keep your tiny fake client for unit tests.
 */
final class RealOllamaClient(
                              baseUrl: String = sys.env.getOrElse("OLLAMA_HOST", "http://127.0.0.1:11434"),
                              model: String,
                              batchSize: Int = 64,
                              normalizeL2: Boolean = true,
                              maxRetries: Int = 3,
                              initialBackoffMs: Long = 250L
                            ) {
  import JsonCodecs.given

  private val backend = HttpClientSyncBackend()
  private val eurl    = uri"$baseUrl/api/embeddings"

  def close(): Unit = backend.close()

  private def l2Normalize(v: Array[Float]): Array[Float] = {
    var sum = 0.0
    var i   = 0
    while (i < v.length) { sum += v(i) * v(i); i += 1 }
    val n = Math.sqrt(sum).toFloat
    if (n == 0f) v else v.map(_ / n)
  }

  // NEW: single-item helper (handles {"embedding":[...]} cleanly)
  private def postSingle(text: String): Either[String, Array[Float]] = {
    val req = basicRequest
      .post(eurl)
      .contentType("application/json")
      .body(EmbedReq(model, Vector(text)))
      .response(asJson[EmbedResp])

    val resp = req.send(backend)

    // NEW: Debugging line to see the raw response from Ollama
    println(s"[DEBUG] Response for input: '$text' -> ${resp.body}")

    resp.body match {
      case Right(er) =>
        // Accept either shape; for single input, server may return length==1
        val arrs = er.embeddings.map(_.toArray)
        val v =
          if (arrs.isEmpty) Array.emptyFloatArray
          else arrs.head
        val out = if (normalizeL2 && v.nonEmpty) l2Normalize(v) else v
        if (out.nonEmpty) Right(out)
        else Left("empty embedding in single call")
      case Left(err) =>
        Left(err.getMessage)
    }
  }

  // NEW: batch attempt that only succeeds if counts & dims are sane
  private def postBatch(texts: Vector[String]): Either[String, Vector[Array[Float]]] = {
    val req = basicRequest
      .post(eurl)
      .contentType("application/json")
      .body(EmbedReq(model, texts))
      .response(asJson[EmbedResp])

    val resp = req.send(backend)
    resp.body match {
      case Right(er) =>
        val arrs = er.embeddings.map(_.toArray)
        val norm = if (normalizeL2) arrs.map(a => if (a.nonEmpty) l2Normalize(a) else a) else arrs
        // accept only if server returned one vector per input and none are empty
        val okCount = norm.length == texts.length
        val okDims = norm.forall(_.nonEmpty)
        if (okCount && okDims) Right(norm)
        else Left(s"batch mismatch: got ${norm.length} vecs for ${texts.length} inputs, dimsOk=$okDims")
      case Left(err) =>
        Left(err.getMessage)
    }
  }

  // REPLACE old postWithRetry & embed with this pair

  private def postWithRetryBatch(texts: Vector[String]): Either[String, Vector[Array[Float]]] = {
    var attempt = 0
    var backoff = initialBackoffMs
    var lastErr = "unknown error"
    while (attempt < maxRetries) {
      postBatch(texts) match {
        case r@Right(_) => return r
        case Left(e) =>
          lastErr = e
          attempt += 1
          if (attempt < maxRetries) {
            try Thread.sleep(backoff) catch {
              case _: InterruptedException => ()
            }
            backoff = Math.min(4000L, backoff * 2)
          }
      }
    }
    Left(s"Failed batch after $maxRetries attempts: $lastErr")
  }

  /** Embed a list of texts (order preserved). Batch first; on mismatch/empties fall back to per-item. */
  def embed(texts: Vector[String]): Vector[Array[Float]] = {
    if (texts.isEmpty) return Vector.empty

    // 1) try batch route
    postWithRetryBatch(texts) match {
      case Right(vs) => return vs
      case Left(_) => () // fall through
    }

    // 2) per-item fallback with retry
    val out = Vector.newBuilder[Array[Float]]
    var i = 0
    while (i < texts.length) {
      var attempt = 0
      var backoff = initialBackoffMs
      var ok: Option[Array[Float]] = None
      var lastErr = "unknown error"
      while (attempt < maxRetries && ok.isEmpty) {
        postSingle(texts(i)) match {
          case Right(v) => ok = Some(v)
          case Left(e) =>
            lastErr = e
            attempt += 1
            if (attempt < maxRetries) {
              try Thread.sleep(backoff) catch {
                case _: InterruptedException => ()
              }
              backoff = Math.min(4000L, backoff * 2)
            }
        }
      }
      ok match {
        case Some(v) => out += v
        case None => throw new RuntimeException(s"Ollama /api/embeddings single fallback failed: $lastErr (text idx $i)")
      }
      i += 1
    }
    out.result()
  }

}
