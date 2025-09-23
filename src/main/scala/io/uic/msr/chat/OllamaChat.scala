package io.uic.msr.chat

import sttp.client3.*
import sttp.client3.circe.*
import io.circe.*
import io.circe.generic.semiauto.*
import scala.concurrent.duration.*

// top of file stays the same imports

final case class ChatMessage(role: String, content: String)
final case class ChatReq(
                          model: String,
                          messages: Vector[ChatMessage],
                          stream: Boolean = false,
                          options: Map[String, io.circe.Json] = Map.empty
                        )
final case class ChatMsg(role: String, content: String)
final case class ChatResp(message: ChatMsg)

object ChatJson {
  import io.circe.syntax.*
  given Encoder[ChatMessage] = deriveEncoder
  given Encoder[ChatReq]     = new Encoder[ChatReq] {
    def apply(r: ChatReq): Json = Json.obj(
      "model"    -> Json.fromString(r.model),
      "messages" -> Json.arr(r.messages.map(_.asJson)*),
      "stream"   -> Json.fromBoolean(r.stream),
      "options"  -> Json.obj(r.options.toSeq*)
    )
  }
  given Decoder[ChatMsg]     = deriveDecoder
  given Decoder[ChatResp]    = deriveDecoder
}

final class OllamaChatClient(
                              baseUrl: String = sys.env.getOrElse("OLLAMA_HOST", "http://127.0.0.1:11434"),
                              readTimeoutMs: Int = sys.env.getOrElse("OLLAMA_CHAT_TIMEOUT_MS", "120000").toInt
                            ) {
  import ChatJson.given
  import io.circe.syntax.*

  private val backend = HttpClientSyncBackend()
  private val curl    = uri"$baseUrl/api/chat"

  def chat(model: String, system: String, user: String): String = {
    // conservative options for speed + stability
    val opts: Map[String, io.circe.Json] = Map(
      "temperature" -> 0.asJson,
      "num_predict" -> 128.asJson,     // cap output tokens
      "num_ctx"     -> 4096.asJson     // smaller context
    )

    val msgs = Vector(
      ChatMessage("system", system),
      ChatMessage("user",   user)
    )

    val req = basicRequest
      .post(curl)
      .readTimeout(readTimeoutMs.millis)   // honor env bump
      .contentType("application/json")
      .body(ChatReq(model, msgs, stream = false, options = opts))
      .response(asJson[ChatResp])

    val resp = req.send(backend)
    resp.body match {
      case Right(ok) => ok.message.content
      case Left(err) => throw err
    }
  }

  def close(): Unit = backend.close()
}
