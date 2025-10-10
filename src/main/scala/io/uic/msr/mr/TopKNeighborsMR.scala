package io.uic.msr.mr

import org.apache.hadoop.io.{IntWritable, LongWritable, Text}
import org.apache.hadoop.mapreduce.{Mapper, Reducer}
import org.apache.hadoop.mapreduce.lib.input.{FileInputFormat, TextInputFormat}
import org.apache.hadoop.mapreduce.lib.output.{FileOutputFormat, TextOutputFormat}
import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.Path
import io.circe.parser.*

import scala.collection.mutable

final case class RowLite(id: String, vec: Array[Float])

object Cos {
  private inline def min(a: Int, b: Int) = if a < b then a else b

  def dot(a: Array[Float], b: Array[Float]): Double = {
    var s = 0.0; var i = 0; val n = min(a.length, b.length)
    while (i < n) { s += a(i) * b(i); i += 1 }
    s
  }
  def norm(a: Array[Float]): Double = {
    var s = 0.0; var i = 0
    while (i < a.length) { s += a(i) * a(i); i += 1 }
    Math.sqrt(s)
  }
  def normalize(a: Array[Float]): Array[Float] = {
    val n = norm(a).toFloat
    if (n == 0f) a else a.map(_ / n)
  }
}

/** Mapper: forward every JSONL line under a single key so one reducer sees all rows. */
class NNMapper extends Mapper[LongWritable, Text, Text, Text] {
  private val oneKey = new Text("0")
  private val outV   = new Text()

  override def map(key: LongWritable, value: Text,
                   ctx: Mapper[LongWritable, Text, Text, Text]#Context): Unit = {
    // pass the original line through (it’s "vec\t{json}" or just "{json}")
    outV.set(value)
    ctx.write(oneKey, outV)
  }
}

/** Reducer: load all rows in memory, compute top-K cosine neighbors per row. */
class NNReducer extends Reducer[Text, Text, Text, Text] {
  override def reduce(groupKey: Text, vals: java.lang.Iterable[Text],
                      ctx: Reducer[Text, Text, Text, Text]#Context): Unit = {

    val k = ctx.getConfiguration.getInt("nn.k", 5)

    val rows = mutable.ArrayBuffer.empty[RowLite]

    // Parse every input line → RowLite
    val it = vals.iterator()
    while (it.hasNext) {
      val line = it.next().toString
      // Handle "key \t value" emitted by TextOutputFormat (we only want the JSON)
      val json =
        val tab = line.indexOf('\t')
        if (tab >= 0) line.substring(tab + 1) else line

      val c   = parse(json).fold(throw _, _.hcursor)
      val id  = c.get[String]("id").fold(throw _, identity)
      val vec = c.get[Vector[Float]]("vec").fold(throw _, identity).toArray
      rows += RowLite(id, Cos.normalize(vec))
    }

    val outKey = new Text("nn")
    val outVal = new Text()

    // For each row, maintain a min-heap (smallest score at head) of size k
    var i = 0
    val N = rows.length
    while (i < N) {
      val a = rows(i)

      // Explicit type args avoid Ordering ambiguity; reverse = min-heap
      val heap = mutable.PriorityQueue.empty[(Double, String)](
        Ordering.by[(Double, String), Double](_._1).reverse
      )

      var j = 0
      while (j < N) {
        if (i != j) {
          val b   = rows(j)
          val cos = Cos.dot(a.vec, b.vec) // already normalized
          if (heap.size < k) heap.enqueue((cos, b.id))
          else if (cos > heap.head._1) { heap.dequeue(); heap.enqueue((cos, b.id)) }
        }
        j += 1
      }

      // Emit highest-first: id,neighbor_id,cosine
      heap.dequeueAll.sortBy(-_._1).foreach { case (score, nid) =>
        outVal.set(f"${a.id},$nid,${score}%.6f")
        ctx.write(outKey, outVal)
      }

      i += 1
    }
  }
}

object TopKNeighborsMR {
  def main(args: Array[String]): Unit = {
    if (args.length < 3) {
      System.err.println("Usage: TopKNeighborsMR <jsonl_input_dir_or_file> <output_dir> <k>")
      System.exit(1)
    }
    val inPath  = args(0)
    val outPath = args(1)
    val k       = args(2).toInt

    val conf = new Configuration()
    conf.set("mapreduce.framework.name", "local")
    conf.set("fs.defaultFS", sys.env.getOrElse("FS_DEFAULTFS", "hdfs://localhost:9000"))
    conf.setInt("nn.k", k)

    val job = org.apache.hadoop.mapreduce.Job.getInstance(conf, "TopKNeighbors")
    job.setJarByClass(classOf[NNMapper])

    job.setInputFormatClass(classOf[TextInputFormat])
    FileInputFormat.addInputPath(job, new Path(inPath))

    job.setMapperClass(classOf[NNMapper])
    job.setMapOutputKeyClass(classOf[Text])
    job.setMapOutputValueClass(classOf[Text])

    job.setReducerClass(classOf[NNReducer])
    job.setNumReduceTasks(1) // single reducer sees all rows
    job.setOutputKeyClass(classOf[Text])
    job.setOutputValueClass(classOf[Text])
    job.setOutputFormatClass(classOf[TextOutputFormat[Text, Text]])
    FileOutputFormat.setOutputPath(job, new Path(outPath))

    System.exit(if (job.waitForCompletion(true)) 0 else 1)
  }
}
