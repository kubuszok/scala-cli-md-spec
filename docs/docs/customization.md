# Customization

`testSnippets` accepts a function building a `Runner` from the parsed `TestConfig`. `Runner.Default` implements the
standard behavior (see [Rules of the game](rules.md)), but you can extend or delegate to it to e.g. interpolate
templates, inject a version, or ignore selected snippets:

```scala
// file: test-snippets.scala - part of custom runner
//> using scala 3.9.0
//> using jvm 26
//> using dep "com.kubuszok::scala-cli-md-spec:{{ md_spec_version() }}"
// compile-only
import com.kubuszok.scalaclimdspec.*
import java.io.File
import scala.collection.immutable.ListMap

class MyExtendedRunner(runner: Runner)(libVersion: String) extends Runner {

  // interpolate template placeholders in every snippet before the default adjustments
  private val replacePatterns = Map(raw"my_lib_version\(\)" -> libVersion).map { case (k, v) =>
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

  // snippets that should never run can be ignored with a reason
  private val ignored = Map("installation.md#Setup[2]" -> "dep-only snippet")

  export runner.{docsDir, filter, tmpDir}

  extension (snippet: Snippet)
    def adjusted: Snippet =
      runner.adjusted(snippet.copy(content = interpolateTemplates(snippet.content)))
    def howToRun: Runner.Strategy =
      ignored.get(snippet.stableName).fold(runner.howToRun(snippet))(Runner.Strategy.Ignore(_))

  extension (snippets: List[Snippet])
    def adjusted: List[Snippet] = runner.adjusted(snippets)
}

@main def testMyLibSnippets(args: String*): Unit = testSnippets(args.toArray) { cfg =>
  MyExtendedRunner(Runner.Default(cfg))(libVersion = cfg.extra("my-lib-version"))
}
```

Things a custom `Runner` can adjust:

 * `extension (snippet: Snippet) def adjusted: Snippet` - called after each snippet is extracted, before the suite
   is assembled; use it to rewrite snippet content (templates, injected directives, default Scala version, ...)
 * `extension (snippet: Snippet) def howToRun: Runner.Strategy` - decide whether a snippet should
   `ExpectSuccess` / `ExpectErrors` / `ExpectCompileErrors` / `CompileOnly` / `Ignore(cause)`
 * `extension (snippets: List[Snippet]) def adjusted: List[Snippet]` - called after all snippets of a markdown were
   extracted; the default implementation groups `// file: ... - part of ...` pieces into multi-file snippets
 * `extraScalaCliArgs` - additional flags passed to every `scala-cli` invocation
 * `scalaCliCommand` - the command used to run Scala CLI

Values passed with `--extra key=value` on the command line are available in `TestConfig.extra`, which is the
recommended way to pass e.g. the version of the library under test (see how this repository tests its own
documentation in `docs/Justfile` and `scripts/test-snippets.scala`, or how
[Chimney does it](https://github.com/scalalandio/chimney/blob/master/scripts/test-snippets.scala)).
