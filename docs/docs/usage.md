# Usage

## Scala CLI

Create `test-snippets.scala` (use Scala 3.9+ and JVM 17+; 26 recommended):

```scala
// file: test-snippets.scala - part of runner setup
//> using scala 3.9.0
//> using jvm 26
//> using dep "com.kubuszok::scala-cli-md-spec:{{ md_spec_version() }}"
// compile-only
import com.kubuszok.scalaclimdspec.*
@main def run(args: String*): Unit = testSnippets(args.toArray) { cfg =>
  new Runner.Default(cfg) // or provide your own :)
}
```

then run it with [Scala CLI](https://scala-cli.virtuslab.org/):

```bash
# run all tests
scala-cli run test-snippets.scala -- "$PWD/docs"
# run only tests from Section in my-markdown.md
scala-cli run test-snippets.scala -- --test-only="my-markdown.md#Section*" "$PWD/docs"

# compile-only mode - verify snippets compile without running them
scala-cli run test-snippets.scala -- --compile-only "$PWD/docs"
# compile-only with a filter
scala-cli run test-snippets.scala -- --compile-only --test-only="my-markdown.md#Section*" "$PWD/docs"

# "dry-run" listing all snippets - useful for checking which snippets are found and how are they called
scala-cli run test-snippets.scala -- --list-only "$PWD/docs"
# "dry-run" listing all snippets that match the filter - useful for checking if we typed the filter correctly
scala-cli run test-snippets.scala -- --list-only --test-only="my-markdown.md#Section*" "$PWD/docs"
```

## Coursier

If you are not providing any modification, you can run it straight from [Coursier](https://get-coursier.io):

```bash
# run all tests
coursier launch com.kubuszok:scala-cli-md-spec_3:{{ md_spec_version() }} -M com.kubuszok.scalaclimdspec.testSnippets -- "$PWD/docs"
# run only tests from Section in my-markdown.md
coursier launch com.kubuszok:scala-cli-md-spec_3:{{ md_spec_version() }} -M com.kubuszok.scalaclimdspec.testSnippets -- --test-only="my-markdown.md#Section*" "$PWD/docs"
```

## This project's own docs

This documentation is itself tested this way - see `docs/Justfile` (`test-snippets`) and `scripts/test-snippets.scala`
in this repository. The `{{ md_spec_version() }}` macro above is rendered by the docs build
([zensical](https://zensical.org) macros, see `docs/main.py`) and interpolated into snippets by the test runner.
