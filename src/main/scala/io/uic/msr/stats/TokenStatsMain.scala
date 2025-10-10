package io.uic.msr.stats
import java.nio.file.Paths

object TokenStatsMain {
  def main(args: Array[String]): Unit = {
    if (args.length < 3) {
      System.err.println("Usage: TokenStatsMain <vocabDir> <outDir> <k>")
      System.exit(1)
    }
    val vocabDir = Paths.get(args(0))
    val outDir   = Paths.get(args(1))
    val k        = args(2).toInt
    TokenStatsApp.run(vocabDir, outDir, k)
  }
}
