# ScalaCLI.md Spec

Turn each Scala CLI snippet from your markdown documentation into a test case and each markdown document into a test suite.

This library:

 - extracts snippets from markdown files (parsed with [flexmark-java](https://github.com/vsch/flexmark-java),
   `//> using` directives are parsed with the official [scala3-directives-parser](https://github.com/scala/scala3))
 - puts them into separate `/tmp` subdirectories
 - and runs them as standalone snippets with [Scala CLI](https://scala-cli.virtuslab.org/)

allowing each snippet to be a self-contained, reproducible example.

## Why though

Some people would ask: if you need to make sure code in your documentation compiles, why not use something like [mdoc](https://scalameta.org/mdoc/)?

Well, because mdoc doesn't work for all cases:

 * it requires picking a specific documentation tool whether or not its look'n'feel is what authors desires
 * it makes it difficult to have different `scalacOptions`, different Scala versions and different libraries available
   in each snippet - all settings are global, so one would have to work really hard around these limitations
 * since it depends on settings provided when the code was build (`scalacOptions`, libraries) code might not be exactly
   reproducible by the users - if they just copy-paste the code from the docs, they might find the code not working
   since they were not aware of some flags, libraries or compiler plugins used by authors of the example

Meanwhile, there is one perfectly suitable tool for the job - [Scala CLI](https://scala-cli.virtuslab.org/). With
its `//> using` directives it is very easy to create a self-contained, perfectly reproducible snippet. As
a matter of fact, it even supports running snippets in [markdown files](https://scala-cli.virtuslab.org/docs/guides/power/markdown#markdown-inputs).
Its markdown support has a downside, however, because this mode considers all snippets to be defined in the same scope (same Scala version,
same libraries, same compiler options - different `//> using` classes are appended and may override conflicting options).

This library avoids that: each `//> using`-bearing snippet becomes its own test case.

## Requirements

The published artifact is compiled with Scala 3.9+ and targets Java 17 bytecode (Scala 3.9's minimum), so it
requires only JVM 17+ at runtime - the `test-snippets.scala` script that uses it should declare:

```scala
//> using scala 3.9.0
// JVM 17 or newer, e.g. 26
//> using jvm 26
```

## See also

 * [Usage](usage.md) - how to set up and run the tests
 * [Rules of the game](rules.md) - how snippets are discovered and what is expected of them
 * [Customization](customization.md) - how to plug in your own `Runner`
