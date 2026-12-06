package com.kubuszok.scalaclimdspec

import java.io.File
import java.nio.file.{Files, Path}

/** Config read from Array[String] provided in main.
  *
  * @param docsDir directory where markdown files would be sought
  * @param tmpDir directory where snippets should be written
  * @param filter filter passed to --test-only parameter
  * @param extra values provided with --extra k=v parameters, can be used by users in their [[Runner]]s
  */
case class TestConfig(
    docsDir: File,
    tmpDir: File,
    listOnly: Boolean,
    compileOnly: Boolean,
    filter: Option[String],
    extra: Map[String, String]
)
object TestConfig {
  import com.monovore.decline.*

  val defn = Command("test-snippets", "Turn Scala snippets in Markdown files into test suites", helpFlag = true) {
    import cats.data.{Validated, ValidatedNel}
    import cats.implicits.*

    given Argument[(String, String)] with
      def read(string: String): ValidatedNel[String, (String, String)] =
        string.split("=").toList match
          case key :: value :: Nil => Validated.valid(key -> value)
          case _                   => Validated.invalidNel(s"Expected pair, got: $string")
      def defaultMetavar: String = "<key>=<value>"

    (
      Opts.argument[Path](metavar = "docs"),
      Opts.argument[Path](metavar = "tmp").orNone,
      Opts.flag(long = "list-only", short = "l", help = "List only tests matching filter").orNone.map(_.isDefined),
      Opts.flag(long = "compile-only", short = "c", help = "Only compile snippets without running them").orNone.map(_.isDefined),
      Opts.option[String](long = "test-only", short = "f", help = "Run only tests matching filter").orNone,
      Opts.options[(String, String)](long = "extra", help = "").orNone
    ).mapN { (docs, tmpOpt, listOnly, compileOnly, filter, extras) =>
      TestConfig(
        docsDir = docs.toFile,
        tmpDir = tmpOpt.map(_.toFile).getOrElse(Files.createTempDirectory(s"docs-snippets").toFile()),
        listOnly = listOnly,
        compileOnly = compileOnly,
        filter = filter,
        extra = extras.map(_.toList.toMap).getOrElse(Map.empty)
      )
    }
  }

  def parse(args: Array[String]): Either[Help, TestConfig] = defn.parse(args = args, env = sys.env)
}
