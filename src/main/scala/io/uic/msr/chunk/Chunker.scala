package io.uic.msr.chunk

object Chunker {

  /** Collapse whitespace & trim. */
  def normalize(s: String): String =
    s.replaceAll("\\s+", " ").trim

  /** STRICT sliding-window chunker (deterministic stride).
   *
   * Guarantees:
   *  - exact overlap of O chars between consecutive chunks
   *  - stride = window - overlap (>= 1)
   *  - last chunk may be shorter than window
   *
   * Do NOT snap to sentence boundaries here; that breaks the unit tests' exact-overlap check.
   * If you want a sentence-aware variant later, make a separate method.
   */
  def split(s: String, window: Int, overlap: Int): Vector[String] = {
    val clean  = normalize(s)
    if (clean.isEmpty || window <= 0) return Vector.empty
    val stride = math.max(1, window - overlap)
    val n      = clean.length

    // Start indices: 0, stride, 2*stride, ...
    val starts =
      LazyList.iterate(0)(_ + stride).takeWhile(_ < n)

    starts.map { start =>
      val end = math.min(start + window, n)
      clean.substring(start, end)
    }.toVector
  }
}
