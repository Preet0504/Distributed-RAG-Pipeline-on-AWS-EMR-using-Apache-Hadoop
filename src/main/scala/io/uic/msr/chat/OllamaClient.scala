package io.uic.msr.chat

import io.uic.msr.AppConfig
import sttp.client3.*
import sttp.client3.circe.*
import io.circe.generic.auto.*
import io.circe.parser.*
import org.slf4j.LoggerFactory
import io.uic.msr.AppConfig._
import scala.concurrent.duration.*

/**
 * Ollama API client for generating embeddings
 */
object OllamaClient:
  private val logger = LoggerFactory.getLogger(getClass)

  case class EmbeddingRequest(model: String, prompt: String)
  case class EmbeddingResponse(embedding: Array[Float])

  /**
   * Generate embedding for text
   */
  def generateEmbedding(
                         text: String,
                         model: String = Ollama.embeddingModel
                       ): Either[String, Array[Float]] =

    logger.debug(s"Generating embedding for text of length ${text.length}")

    val request = EmbeddingRequest(model, text)
    val uri = uri"${Ollama.host}/api/embeddings"

    try
      val backend = HttpURLConnectionBackend()

      val response = basicRequest
        .post(uri)
        .body(request)
        .response(asJson[EmbeddingResponse])
        .readTimeout(Duration(Ollama.timeout, SECONDS))
        .send(backend)

      response.body match
        case Right(embeddingResponse) =>
          logger.debug(s"Successfully generated embedding")
          Right(embeddingResponse.embedding)

        case Left(error) =>
          val errorMsg = s"Failed to parse response: $error"
          logger.error(errorMsg)
          Left(errorMsg)

    catch
      case e: Exception =>
        val errorMsg = s"Error calling Ollama: ${e.getMessage}"
        logger.error(errorMsg)
        Left(errorMsg)

  /**
   * Generate embeddings for multiple texts
   */
  def generateEmbeddingsBatch(
                               texts: Seq[String],
                               batchSize: Int = Ollama.batchSize
                             ): Seq[Option[Array[Float]]] =

    logger.info(s"Generating embeddings for ${texts.size} texts")

    texts.grouped(batchSize).flatMap { batch =>
      batch.map { text =>
        generateEmbedding(text) match
          case Right(embedding) => Some(embedding)
          case Left(error) =>
            logger.warn(s"Failed to generate embedding: $error")
            None
      }
    }.toSeq

  /**
   * Check if Ollama server is available
   */
  def checkConnection(): Boolean =
    try
      val backend = HttpURLConnectionBackend()
      val uri = uri"${Ollama.host}/api/tags"

      val response = basicRequest
        .get(uri)
        .readTimeout(5.seconds)
        .send(backend)

      val isAvailable = response.code.isSuccess

      if isAvailable then
        logger.info("Successfully connected to Ollama")
      else
        logger.warn(s"Ollama responded with status ${response.code}")

      isAvailable

    catch
      case e: Exception =>
        logger.error(s"Cannot connect to Ollama: ${e.getMessage}")
        false
