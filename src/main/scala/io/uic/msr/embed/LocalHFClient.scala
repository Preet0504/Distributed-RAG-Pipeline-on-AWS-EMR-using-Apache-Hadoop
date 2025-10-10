package io.uic.msr.embed

import sttp.client3.*
import sttp.client3.circe.*
import io.circe.*, io.circe.generic.semiauto.*
import scala.concurrent.duration.*                 // <-- add this
import io.uic.msr.AppConfig.Embed
// small trait so any embed client fits
trait Embeddings { def embed(texts: Vector[String]): Vector[Array[Float]] }

final case class HFEmbedReq(
                             inputs: Vector[String],
                             normalize: Boolean = true,
                             dimensions: Option[Int] = None
                           )
final case class HFEmbedResp(
                              embeddings: Vector[Vector[Float]],
                              model: String,
                              dim: Int,
                              normalized: Boolean
                            )
object HFJson {
  given Encoder[HFEmbedReq]  = deriveEncoder
  given Decoder[HFEmbedResp] = deriveDecoder
}

/** Calls the local FastAPI HF server you ran on http://127.0.0.1:8089/embed */
final class LocalHFClient(
                           baseUrl: String = Embed.hfBaseUrl,
                           defaultDims: Option[Int] = Some(Embed.dims),
                           normalize: Boolean = Embed.normalize
                         ) extends Embeddings {
  import HFJson.given

  // ---- timeouts (tweak here) ----
  private val readTimeoutMs    = sys.env.getOrElse("HF_EMBED_TIMEOUT_MS", "300000").toInt  // 120s, set via env if you want
  private val connectTimeout   = 30.seconds                                                // TCP connect timeout

  // Backend with connect-timeout configured
  private val be   = HttpClientSyncBackend(
    options = SttpBackendOptions.connectionTimeout(connectTimeout)
  )
  private val eurl = uri"$baseUrl/embed"

  def close(): Unit = be.close()

  override def embed(texts: Vector[String]): Vector[Array[Float]] = {
    if (texts.isEmpty) return Vector.empty

    val req = basicRequest
      .post(eurl)
      .readTimeout(readTimeoutMs.millis)                  // <-- THIS sets the per-request/read timeout
      .contentType("application/json")
      .body(HFEmbedReq(texts, normalize = normalize, dimensions = defaultDims))
      .response(asJson[HFEmbedResp])

    req.send(be).body match {
      case Right(resp) =>
        val vecs = resp.embeddings.map(_.toArray)
        if (vecs.length == texts.length && vecs.forall(_.nonEmpty)) vecs
        else throw new RuntimeException(s"HF server mismatch: got ${vecs.length}/${texts.length} or empty vectors")
      case Left(err) => throw err
    }
  }
}
