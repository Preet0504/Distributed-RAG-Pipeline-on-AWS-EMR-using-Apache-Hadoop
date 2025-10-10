package io.uic.msr.mr

import org.apache.hadoop.io.{IntWritable, LongWritable, Text}
import org.apache.hadoop.mapreduce.{Mapper, Reducer}
import org.apache.hadoop.mapreduce.lib.input.{FileInputFormat, TextInputFormat}
import org.apache.hadoop.mapreduce.lib.output.{FileOutputFormat, TextOutputFormat}
import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.Path

import io.circe.parser.*

import scala.collection.mutable
import scala.jdk.CollectionConverters._

/** Small helpers for parsing and tokenizing. */
object VocabUtil {
  /** Extract the JSON payload from a Hadoop TextOutputFormat line.
   * Accepts: "key\t{json}"  OR  "{json}"  OR  "key<spaces>{json}".
   */
  def extractJson(line: String): Option[String] = {
    // Prefer split by first tab
    val t = line.indexOf('\t')
    if (t >= 0) {
      val v = line.substring(t + 1).trim
      if (v.nonEmpty) return Some(v)
    }
    // Fallback: find first '{'
    val b = line.indexOf('{')
    if (b >= 0) Some(line.substring(b).trim) else None
  }

  /** Very basic tokenizer: lowercase, split on non-letters/digits, drop tiny tokens. */
  def tokenize(s: String): Array[String] =
    s.toLowerCase
      .replaceAll("\\s+", " ")
      .split("""[^a-z0-9]+""")
      .filter(w => w.length >= 2)
}

/** Mapper: reads JSON rows (possibly prefixed by a key), emits (token, 1). */
class VocabMapper extends Mapper[LongWritable, Text, Text, IntWritable] {
  import VocabUtil.*

  private val outK = new Text()
  private val ONE  = new IntWritable(1)

  override def map(key: LongWritable, value: Text,
                   ctx: Mapper[LongWritable, Text, Text, IntWritable]#Context): Unit = {
    val line = value.toString
    extractJson(line) match {
      case Some(js) =>
        // JSON is expected to have a "text" field (like your chunk JSON)
        val cursorEither = parse(js).map(_.hcursor)
        cursorEither.toOption.flatMap(c => c.get[String]("text").toOption) match {
          case Some(txt) =>
            val toks = tokenize(txt)
            var i = 0
            while (i < toks.length) {
              outK.set(toks(i))
              ctx.write(outK, ONE)
              i += 1
            }
          case None =>
            // No "text" field — silently skip
            ()
        }
      case None =>
        // No JSON found — skip line
        ()
    }
  }
}

/** Combiner: sum counts locally to cut shuffle size. */
class SumCombiner extends Reducer[Text, IntWritable, Text, IntWritable] {
  private val outV = new IntWritable()
  override def reduce(word: Text, counts: java.lang.Iterable[IntWritable],
                      ctx: Reducer[Text, IntWritable, Text, IntWritable]#Context): Unit = {
    var s = 0
    val it = counts.iterator()
    while (it.hasNext) { s += it.next().get() }
    outV.set(s)
    ctx.write(word, outV)
  }
}

/** Reducer: final sum per token. */
class VocabReducer extends Reducer[Text, IntWritable, Text, IntWritable] {
  private val outV = new IntWritable()
  override def reduce(word: Text, counts: java.lang.Iterable[IntWritable],
                      ctx: Reducer[Text, IntWritable, Text, IntWritable]#Context): Unit = {
    var s = 0
    val it = counts.iterator()
    while (it.hasNext) { s += it.next().get() }
    outV.set(s)
    ctx.write(word, outV)
  }
}

object VocabFreqMR {
  def main(args: Array[String]): Unit = {
    if (args.length < 3) {
      System.err.println("Usage: VocabFreqMR <input_path> <output_dir> <numReducers>")
      System.exit(1)
    }
    val inPath      = args(0) // HDFS path to your JSONL (e.g., mr_out/part-*)
    val outPath     = args(1)
    val numReducers = args(2).toInt

    val conf = new Configuration()
    // Keep what you already proved works:
    conf.set("mapreduce.framework.name", "local")
    conf.set("fs.defaultFS", sys.env.getOrElse("FS_DEFAULTFS", "hdfs://localhost:9000"))

    val job = org.apache.hadoop.mapreduce.Job.getInstance(conf, "Vocab-Freq")
    job.setJarByClass(classOf[VocabMapper])

    job.setInputFormatClass(classOf[TextInputFormat])
    FileInputFormat.addInputPath(job, new Path(inPath))

    job.setMapperClass(classOf[VocabMapper])
    job.setMapOutputKeyClass(classOf[Text])
    job.setMapOutputValueClass(classOf[IntWritable])

    // Combiner
    job.setCombinerClass(classOf[SumCombiner])

    // Reducer
    job.setReducerClass(classOf[VocabReducer])
    job.setNumReduceTasks(numReducers)

    job.setOutputKeyClass(classOf[Text])
    job.setOutputValueClass(classOf[IntWritable])
    job.setOutputFormatClass(classOf[TextOutputFormat[Text, IntWritable]])
    FileOutputFormat.setOutputPath(job, new Path(outPath))

    System.exit(if (job.waitForCompletion(true)) 0 else 1)
  }
}
