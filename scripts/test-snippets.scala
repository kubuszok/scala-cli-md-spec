//> using scala 3.9.0
//> using jvm 26
//> using dep com.kubuszok::scala-cli-md-spec:0.3.0-SNAPSHOT
//> using dep org.tomlj:tomlj:2.2.0

import com.kubuszok.scalaclimdspec.*
import java.io.File
import java.nio.file.Paths
import scala.collection.immutable.ListMap
import scala.jdk.CollectionConverters.*
import scala.util.chaining.*

// scala-cli-md-spec-specific configuration

case class ZensicalConfig(extra: Map[String, String])
object ZensicalConfig {

  /** Reads `[project.extra]` from zensical.toml and flattens it into dotted keys, e.g. `scala.2_13`, `libraries.munit`,
    * so that `{{ scala.2_13 }}`-style macros used in markdown can be interpolated into snippets.
    */
  def parse(cfgFile: File): Either[String, ZensicalConfig] = {
    import org.tomlj.Toml
    def decode(any: Any): Map[String, String] = any match {
      case table: org.tomlj.TomlTable =>
        table.keySet().asScala.toList.flatMap { k =>
          decode(table.get(k)).map { case (k2, v) => if k2.isEmpty then k -> v else s"$k.$k2" -> v }
        }.toMap
      case array: org.tomlj.TomlArray =>
        array.toList().asScala.toList.zipWithIndex.flatMap {
          case (i, idx) => decode(i).map { case (k2, v) => if k2.isEmpty then s"[$idx]" -> v else s"[$idx].$k2" -> v }
        }.toMap
      case other => Map("" -> other.toString)
    }
    for {
      parsed <- scala.util.Try(Toml.parse(Paths.get(cfgFile.getAbsolutePath()))).toEither.left.map(_.toString)
      extra <- scala.util.Try(decode(parsed.getTable("project").getTable("extra"))).toEither.left.map(_.toString)
    } yield ZensicalConfig(extra)
  }
}

class MdSpecExtendedRunner(runner: Runner)(mdSpecVersion: String, zensicalCfg: ZensicalConfig) extends Runner {

  private val replacePatterns = (zensicalCfg.extra + (raw"md_spec_version\(\)" -> mdSpecVersion)).map { case (k, v) =>
    (raw"\{\{\s*" + k + raw"\s*\}\}") -> v
  }

  val interpolateTemplates: Snippet.Content => Snippet.Content = {
    case Snippet.Content.Single(content) =>
      Snippet.Content.Single(replacePatterns.foldLeft(content) { case (s, (k, v)) => s.replaceAll(k, v) })
    case Snippet.Content.Multiple(files) =>
      Snippet.Content.Multiple(
        ListMap.from(files.mapValues(interpolateTemplates(_).asInstanceOf[Snippet.Content.Single]))
      )
  }

  export runner.{docsDir, filter, howToRun, tmpDir}

  extension (snippet: Snippet)
    def adjusted: Snippet =
      // interpolate templates before Default adjustments
      runner.adjusted(snippet.copy(content = interpolateTemplates(snippet.content)))

  extension (snippets: List[Snippet])
    def adjusted: List[Snippet] = runner.adjusted(snippets)
}

/** Usage:
  *
  * From the project root (see docs/Justfile `test-snippets`):
  * {{{
  * scala-cli --power publish local . --project-version 0.3.0-SNAPSHOT --suppress-experimental-feature-warning
  * scala-cli run scripts/test-snippets.scala -- --extra "md-spec-version=0.3.0-SNAPSHOT" "$PWD/docs/docs"
  * }}}
  */
@main def testMdSpecSnippets(args: String*): Unit = testSnippets(args.toArray) { cfg =>
  MdSpecExtendedRunner(Runner.Default(cfg))(
    mdSpecVersion = cfg.extra("md-spec-version").trim,
    zensicalCfg = ZensicalConfig
      .parse(File(s"${cfg.docsDir}/../zensical.toml").getAbsoluteFile())
      .fold(s => throw Exception(s), identity)
  )
}
