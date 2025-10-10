ThisBuild / organization := "io.uic"
ThisBuild / scalaVersion := "3.5.1"
ThisBuild / version      := "0.1.0"

lazy val root = (project in file("."))
  .settings(
    name := "Preet_Homework_1",

    // ---------- Dependencies ----------
    // IMPORTANT: Hadoop libs are PROVIDED so you don't bundle them into the fat JAR.
    // You'll run with `hadoop jar ...` so the cluster provides Hadoop classes.
    libraryDependencies ++= Seq(
      "org.apache.hadoop" % "hadoop-client" % "3.3.6" % "provided",

      // Lucene (must be consistent versions)
      // build.sbt — add alongside lucene-core & lucene-analysis-common
      "org.apache.lucene" % "lucene-codecs"          % "9.10.0",
      "org.apache.lucene" % "lucene-backward-codecs" % "9.10.0", // optional, but useful if you ever open older indexes
      "org.apache.lucene" % "lucene-core"            % "9.10.0",
      "org.apache.lucene" % "lucene-analysis-common" % "9.10.0",

      // PDF extraction
      "org.apache.pdfbox" % "pdfbox" % "2.0.31",

      // HTTP + JSON
      "com.softwaremill.sttp.client3" %% "core"  % "3.9.5",
      "com.softwaremill.sttp.client3" %% "circe" % "3.9.5",
      "io.circe" %% "circe-core"      % "0.14.9",   // add core explicitly
      "io.circe" %% "circe-generic"   % "0.14.9",
      "io.circe" %% "circe-parser"    % "0.14.9",

      // Config & logging (fine to keep; Hadoop will use its own logging too)
      "com.typesafe" % "config" % "1.4.3",
      "ch.qos.logback" % "logback-classic" % "1.5.6",

      // Tests
      "org.scalatest" %% "scalatest" % "3.2.19" % Test
    ),

    // ---------- Compile/Run ----------
    ThisBuild / scalacOptions ++= Seq("-deprecation", "-feature", "-Xtarget:11"),
    ThisBuild / javacOptions  ++= Seq("--release", "11"),
    fork := true,  // don't let System.exit kill sbt during local runs

    // ---------- Assembly (fat JAR) ----------
    // This makes your fat JAR runnable as a single-pipeline entrypoint.
    Compile / run / mainClass := Some("io.uic.msr.pipeline.AllInOne"),
    assembly / mainClass      := Some("io.uic.msr.pipeline.AllInOne"),
    assembly / assemblyJarName := s"${name.value}-${version.value}-assembly.jar",
    Test / parallelExecution := false,
    assembly / test := {},

    // Merge strategy: kill duplicate META-INF junk, concat service loaders, etc.
    assembly / assemblyMergeStrategy := {
      // KEEP service loaders (must be BEFORE the catch-all META-INF discard)
      case PathList("META-INF", "services", _ @ _*)  => MergeStrategy.concat
      // (or MergeStrategy.filterDistinctLines if you want to dedupe)

      // Keep HOCON configs merged
      case "reference.conf" | "application.conf"     => MergeStrategy.concat

      // Drop module-info and most META-INF junk
      case "module-info.class"                       => MergeStrategy.discard
      case PathList("META-INF", "MANIFEST.MF")       => MergeStrategy.discard
      case PathList("META-INF", "INDEX.LIST")        => MergeStrategy.discard
      case PathList("META-INF", xs @ _*)             => MergeStrategy.discard

      // Native libs etc: first one wins
      case x if x.endsWith(".proto")                 => MergeStrategy.first
      case x if x.endsWith(".jnilib")                => MergeStrategy.first
      case x if x.endsWith(".dll")                   => MergeStrategy.first
      case x if x.endsWith(".dylib")                 => MergeStrategy.first
      case x if x.endsWith(".so")                    => MergeStrategy.first

      // Default
      case _                                         => MergeStrategy.first
    }

  )
