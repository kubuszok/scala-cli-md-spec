package com.kubuszok.scalaclimdspec

import java.io.File
import java.nio.file.Files
import scala.collection.immutable.ListMap
import scala.util.matching.Regex

/** Interface allowing customizations to the test behavior. */
trait Runner:

  /** Directory where markdown files would be sought. */
  def docsDir: File
  /** Directory where snippets should be written. */
  def tmpDir: File
  /** Filter passed to --test-only parameter. */
  def filter: Option[String]
  /** Whether to only compile snippets without running them. */
  def compileOnly: Boolean = false

  /** Command to run Scala CLI. */
  val scalaCliCommand: String = "scala-cli"

  /** Always added to run/test commands. */
  val extraScalaCliArgs: Vector[String] = Vector(
    "--suppress-directives-in-multiple-files-warning",
    "--suppress-experimental-feature-warning",
    "--suppress-outdated-dependency-warning"
  )

  private lazy val filterPattern = filter.map(f => Regex.quote(f).replaceAll("[*]", raw"\\E.*\\Q").replaceAll(raw"\\Q\\E", "").r)

  extension (snippet: Snippet)
    /** Called after [[Snippet]] creation, allows adjusting its content e.g. interpolating templates or adding directives. */
    def adjusted: Snippet

    /** Whether the [[Snippet]] should be: tested for succedd, errors or ignored. */
    def howToRun: Runner.Strategy

    /** Extracts --scala arguments from using directives. */
    def extractScalaVersionsArgs: List[Vector[String]] = {
      val found = snippet.content.usingDirectives.collect {
        case UsingDirective("scala", values) => values.map(version => Vector(s"--scala", version))
      }.flatten.toList
      if (found.nonEmpty) found else List(Vector.empty[String])
    }

    /** Extracts --platform arguments from using directives. */
    def extractPlatformsArgs: List[Vector[String]] = {
      val found = snippet.content.usingDirectives.collect {
        case UsingDirective("platform", values) => values.map(platform => Vector("--platform", platform))
      }.flatten.toList
      if (found.nonEmpty) found else List(Vector.empty[String])
    }

    /** Whether the [[Snippet]] has tests. */
    def hasTestScope: Boolean = snippet.content.fileToContentMap.keys.exists { fileName =>
      fileName.endsWith(".test.scala") || fileName.contains("src/test/")
    } || snippet.content.usingDirectives.exists {
      case UsingDirective("target.scope", values) => values.contains("test")
      case UsingDirective(s"test.${_}", values) => values.nonEmpty
      case _ => false
    }

    /** Whether this [[Snippet]] should be run according to the --test-only filter (can still be ignored by the strategy!). */
    def isTested: Boolean = filterPattern.forall(_.matches(snippet.stableName))

    /** Path to the snippet directory. */
    def snippetDirFile: File = File(s"${tmpDir.getPath()}/${snippet.dirName}")

    /** Writes content of each file that the snippet is make of to the disc.
      *
      * @return name of the directory .sc/.scala files were written to
      */
    def save(): File = {
      val snippetDir = snippetDirFile
      snippetDir.mkdirs()
      snippet.content.fileToContentMap.foreach { case (fileName, Snippet.Content.Single(content)) =>
        val file = File(s"${snippetDir.getPath()}/$fileName")
        file.getParentFile().mkdirs() // in case file was named `packagename/file.scala` or similar
        Files.writeString(file.toPath(), content)
      }
      snippetDir
    }

    /** Runs Scala CLI, assumes that files were written before using [[save()]] command.
      *
      * @return the result of the Scala CLI run
      */
    def run(): List[RunResult] =
      val command = if snippet.hasTestScope then "test" else "run"
      val path = snippetDirFile.getPath()
      val scalaVersionsArgs = extractScalaVersionsArgs
      val platformsArgs = extractPlatformsArgs
      val argsVariants = for {
        scalaVersionArg <- scalaVersionsArgs
        platformArg <- platformsArgs
      } yield (command +: (extraScalaCliArgs ++ scalaVersionArg ++ platformArg) :+ path).toSeq
      argsVariants.map { args => RunResult(scalaCliCommand, args*) }.toList

    /** Compiles snippet with Scala CLI without running it, assumes that files were written before using [[save()]] command.
      *
      * @return the result of the Scala CLI compile
      */
    def compile(): List[RunResult] =
      val path = snippetDirFile.getPath()
      val scalaVersionsArgs = extractScalaVersionsArgs
      val platformsArgs = extractPlatformsArgs
      val argsVariants = for {
        scalaVersionArg <- scalaVersionsArgs
        platformArg <- platformsArgs
      } yield ("compile" +: (extraScalaCliArgs ++ scalaVersionArg ++ platformArg) :+ path).toSeq
      argsVariants.map { args => RunResult(scalaCliCommand, args*) }.toList

  extension (snippets: List[Snippet])
    /** Called after all [[Snippet]]s creation, allows adjusting whole suite e.g. grouping single snippets into multiple files snippets. */
    def adjusted: List[Snippet]

object Runner:
  enum Strategy:
    case ExpectSuccess(outputs: List[String])
    case ExpectErrors(errors: List[String])
    case ExpectCompileErrors(errors: List[String])
    case CompileOnly
    case Ignore(cause: String)

    def isIgnored: Boolean = this match
      case Ignore(_) => true
      case _         => false

  private val outputStart = raw"\s*// expected output:\s*".r
  private val errorStart = raw"\s*// expected error:\s*".r
  private val compileErrorStart = raw"\s*// expected compile error:\s*".r
  private val comment = raw"\s*// (.+)".r
  private def extractMsg(content: String, msgStart: Regex): List[String] = {
    enum State:
      case ReadingErrMsg(current: Vector[String])
      case Skipping
    content
      .split("\n")
      .foldLeft((State.Skipping: State) -> Vector.empty[String]) {
        case ((State.ReadingErrMsg(currentMsg), allMsgs), comment(content)) => State.ReadingErrMsg(currentMsg :+ content) -> allMsgs
        case ((State.ReadingErrMsg(currentMsg), allMsgs), _)                => State.Skipping -> (allMsgs :+ currentMsg.mkString("\n"))
        case ((State.Skipping, allMsgs), msgStart())                        => State.ReadingErrMsg(Vector.empty) -> allMsgs
        case ((State.Skipping, allMsgs), _)                                 => State.Skipping -> allMsgs
      }
      .match {
        case (State.ReadingErrMsg(currentErrorMsg), allErrMsgs) => allErrMsgs :+ (currentErrorMsg.mkString("\n"))
        case (State.Skipping, allErrorMsgs)                     => allErrorMsgs
      }
      .toList
  }
  def extractOutputs(content: String): List[String] = extractMsg(content, outputStart)
  def extractErrors(content: String): List[String] = extractMsg(content, errorStart)
  def extractCompileErrors(content: String): List[String] = extractMsg(content, compileErrorStart)

  private val multipleFileHeader = raw"\s*// file: (.+) - part of (.+)".r

  /** The default implementation, that could be extended or delegated to.
    *
    * It:
    *  - does not modify single snippet
    *  - aggregates snippets by "// file: [file name] - part of [example name]"
    *  - ignores snippets which do not contains a single "// using"
    *  - ignores snippets containing libraryDependencies (to not run sbt examples)
    *  - tests for compile errors if there is any "// expected compile error:"
    *  - tests for runtime errors if there is any "// expected error:"
    *  - otherwise tests for success, testing if output contains values under "// expected output:"
    *
    * @param docsDir directory where markdown files would be sought
    * @param tmpDir directory where snippets should be written
    * @param filter filter passed to --test-only parameter
    */
  class Default(val docsDir: File, val tmpDir: File, val filter: Option[String], override val compileOnly: Boolean = false) extends Runner:

    /** Auxilary constructor populating values from [[TestConfig]] parsed from arguments.
      *
      * @param cfg config provided by parsing arguments
      */
    def this(cfg: TestConfig) = this(cfg.docsDir, cfg.tmpDir, cfg.filter, cfg.compileOnly)

    extension (snippet: Snippet)
      def adjusted: Snippet = snippet
      def howToRun: Strategy =
        snippet.content.fileToContentMap.view.values.map { case Snippet.Content.Single(content) =>
          // for simplicity: we're assuming that each actual example should have //> using with some config
          // OR should be a part of multiple-file snippet
          if !content.contains("//> using") && multipleFileHeader.findFirstIn(content).isEmpty then Strategy.Ignore("pseudocode")
          // for simplicity: we're assuming that only sbt examples have libraryDependencies
          else if content.contains("libraryDependencies") then Strategy.Ignore("sbt example")
          // compile-only: verify the snippet compiles without running it
          else if content.contains("// compile-only") then Strategy.CompileOnly
          // expected compile error: verify the snippet fails to compile with expected errors
          else if content.contains("// expected compile error:") then Strategy.ExpectCompileErrors(extractCompileErrors(content))
          // for simplicity: we're assuming that errors are defined in inline comments starting with '// expected error:'
          else if content.contains("// expected error:") then Strategy.ExpectErrors(extractErrors(content))
          else Strategy.ExpectSuccess(extractOutputs(content))
        }.reduce {
          // if there is any Ignored, then the first reason wins
          case (Strategy.Ignore(reason), _) => Strategy.Ignore(reason)
          case (_, Strategy.Ignore(reason)) => Strategy.Ignore(reason)
          // if there is any ExpectCompileErrors, compile errors are aggregated, everything else is discarded
          case (Strategy.ExpectCompileErrors(errors1), Strategy.ExpectCompileErrors(errors2)) => Strategy.ExpectCompileErrors(errors1 ++ errors2)
          case (Strategy.ExpectCompileErrors(errors), _) => Strategy.ExpectCompileErrors(errors)
          case (_, Strategy.ExpectCompileErrors(errors)) => Strategy.ExpectCompileErrors(errors)
          // if there is any ExpectErrors, then errors are aggregated, outputs are discarded
          case (Strategy.ExpectErrors(errors1), Strategy.ExpectErrors(errors2)) => Strategy.ExpectErrors(errors1 ++ errors2)
          case (Strategy.ExpectErrors(errors), _) => Strategy.ExpectErrors(errors)
          case (_, Strategy.ExpectErrors(errors)) => Strategy.ExpectErrors(errors)
          // if all ExpectSuccess, aggregate outputs
          case (Strategy.ExpectSuccess(outputs1), Strategy.ExpectSuccess(outputs2)) => Strategy.ExpectSuccess(outputs1 ++ outputs2)
          // CompileOnly is dominated by ExpectSuccess (already handled above), but dominates nothing
          case (Strategy.CompileOnly, Strategy.CompileOnly) => Strategy.CompileOnly
          case (Strategy.ExpectSuccess(outputs), Strategy.CompileOnly) => Strategy.ExpectSuccess(outputs)
          case (Strategy.CompileOnly, Strategy.ExpectSuccess(outputs)) => Strategy.ExpectSuccess(outputs)
        } match {
          // when --compile-only flag is set, preserve Ignore and ExpectCompileErrors, override the rest
          case s @ (Strategy.Ignore(_) | Strategy.ExpectCompileErrors(_)) => s
          case _ if compileOnly => Strategy.CompileOnly
          case other => other
        }
    extension (snippets: List[Snippet])
      def adjusted: List[Snippet] =
        val multiFileExamples = snippets.flatMap {
          case snippet @ Snippet(_, Snippet.Content.Single(content)) =>
            multipleFileHeader.findFirstMatchIn(content).collect {
              case Regex.Groups(fileName, exampleName) => exampleName -> (fileName, snippet)
            }
          case snippet => None
        }.groupMapReduce(_._1) {
          case (_, (fileName, snippet @ Snippet(locations, Snippet.Content.Single(content)))) =>
            // add // file.md:lineNo at the beginning of each file multiple file snippet
            Snippet(locations, Snippet.Content.Multiple(ListMap(fileName -> Snippet.Content.Single(s"// ${snippet.hint}\n$content"))))
          case (_, (_, snippet)) => snippet
        }(_.combine(_))
        .flatMap {
          case (_, snippet) => snippet.locations.map(_ -> snippet)
        }.toMap

        snippets.flatMap { snippet =>
          multiFileExamples.get(snippet.location) match {
            case Some(found) =>
              // replace the first component with merged snippet, discard the rest
              if found.location == snippet.location then List(found) else Nil
            case _ =>
              // keep individual snippets as they are
              List(snippet)
          }
        }.sortBy(_.location)
