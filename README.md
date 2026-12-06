# ScalaCLI.md Spec

Turn each Scala CLI snippet from your markdown documentation into a test case and each markdown document into a test suite.

Each snippet is extracted from the markdown (parsed with [flexmark-java](https://github.com/vsch/flexmark-java),
with `//> using` directives parsed by the official [scala3-directives-parser](https://github.com/scala/scala3)),
written to its own temporary directory and run as a standalone [Scala CLI](https://scala-cli.virtuslab.org/) snippet -
so every example is self-contained and reproducible thanks to its `//> using` directives.

## Documentation

Full documentation lives in [docs/](docs/) and is published as a [zensical](https://zensical.org)-built site:

 * [Usage](docs/docs/usage.md) - how to set up `test-snippets.scala` and run the tests
 * [Rules of the game](docs/docs/rules.md) - how snippets are discovered and what is expected of them
 * [Customization](docs/docs/customization.md) - how to plug in your own `Runner` (templates, versions, ignores)

The documentation is tested with this very library - every `scala` snippet in `docs/docs/*.md` is compiled and run
by `scripts/test-snippets.scala` (see `docs/Justfile`, target `test-snippets`). This runs in CI on every PR
(`.github/workflows/ci.yml`, job `test-docs`), alongside the library's own test suite (`just test`) and the
zensical site build.

## Quick start

```scala
// test-snippets.scala
//> using scala 3.9.0
//> using jvm 26
//> using dep "com.kubuszok::scala-cli-md-spec:0.3.0"
import com.kubuszok.scalaclimdspec.*
@main def run(args: String*): Unit = testSnippets(args.toArray) { cfg =>
  new Runner.Default(cfg) // or provide your own :)
}
```

```bash
scala-cli run test-snippets.scala -- "$PWD/docs"
```

or, without any setup, straight from Coursier:

```bash
coursier launch com.kubuszok:scala-cli-md-spec_3:0.3.0 -M com.kubuszok.scalaclimdspec.testSnippets -- "$PWD/docs"
```

## Why though

Some people would ask: if you need to make sure code in your documentation compiles, why not use something like [mdoc](https://scalameta.org/mdoc/)?

Well, because mdoc doesn't work for all cases: it requires picking a specific documentation tool, makes it difficult to
have different Scala versions/libraries/compiler options in each snippet, and depends on build-time settings, so
copy-pasted code might not work for users. Scala CLI's own markdown mode considers all snippets to share one scope.

This library extracts each `//> using`-bearing snippet into a separate directory and runs it as a standalone snippet,
so each example stays self-contained and reproducible.

## License

Apache 2.0, (c) Mateusz Kubuszok
