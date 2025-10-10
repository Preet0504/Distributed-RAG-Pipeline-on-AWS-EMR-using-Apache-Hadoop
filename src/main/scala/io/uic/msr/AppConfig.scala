package io.uic.msr

import com.typesafe.config.{Config, ConfigFactory}

import java.nio.file.Path
import java.nio.file.Paths
object AppConfig {
  // Load the default application.conf file from the classpath
  private val config: Config = ConfigFactory.load()

  // --- General Application Settings ---

  // Note: We use .getConfig("app") to make paths relative within the 'app' block
  private val appConfig: Config = config.getConfig("app")

  // Directly accessing the input source
  val inputSource: String = appConfig.getString("input.source")

  // --- Chunking Parameters ---
  object Chunk {
    private val chunkConfig: Config = appConfig.getConfig("chunk")

    val mode: String   = chunkConfig.getString("mode")
    val window: Int    = chunkConfig.getInt("window")
    val overlap: Int   = chunkConfig.getInt("overlap")
  }

  object Ollama {
    private val ollamaConfig: Config = appConfig.getConfig("ollama")

    val host: String = ollamaConfig.getString("host")
    val embeddingModel: String = ollamaConfig.getString("embedding-model")
    val chatModel: String = ollamaConfig.getString("chat-model")
    val batchSize: Int = ollamaConfig.getInt("batch-size")
    val timeout: Int = ollamaConfig.getInt("timeout-seconds")
  }

  // --- Embedding Settings ---
  object Embed {
    private val embedConfig: Config = appConfig.getConfig("embed")

    val hfBaseUrl: String  = embedConfig.getString("hf_base")
    val dims: Int          = embedConfig.getInt("dims")
    val normalize: Boolean = embedConfig.getBoolean("normalize")
    val model: String      = embedConfig.getString("model")
    val batchSize: Int     = embedConfig.getInt("batch_size")
    val similarity: String = embedConfig.getString("similarity")
    val httpTimeoutMs: Int = embedConfig.getInt("http_timeout_ms")
  }

  // --- Lucene Settings ---
  object Lucene {
    private val luceneConfig: Config = appConfig.getConfig("lucene")

    val indexDir: Path  = Paths.get(luceneConfig.getString("index_dir"))
    val fieldVec: String  = luceneConfig.getString("field_vec")
    val fieldText: String = luceneConfig.getString("field_text")
    val similarity: String = luceneConfig.getString("similarity")
    val question: String = luceneConfig.getString("question")
    val k: Int = luceneConfig.getInt("k")
  }

  object MR {
    private val mrConfig: Config = appConfig.getConfig("mr")

    val hdfsInput: String = mrConfig.getString("hdfs_input")
    val hdfsOutput: String = mrConfig.getString("hdfs_output")
    val reducers: Int = mrConfig.getInt("reducers")
  }

  // --- Logging Level (outside the 'app' block) ---
  val loggingLevel: String = config.getString("logging.level")


  // --- Example Usage Block (for testing) ---
  /*
  def main(args: Array[String]): Unit = {
    println(s"Input Source: ${inputSource}")
    println(s"Chunk Window: ${Chunk.window}")
    println(s"Embed Dims: ${Embed.dims}")
    println(s"Lucene Dir: ${Lucene.indexDir}")
    println(s"Logging Level: ${loggingLevel}")
  }
  */
}