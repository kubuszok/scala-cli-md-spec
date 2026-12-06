package com.kubuszok.scalaclimdspec

import dotty.tools.directives.{DirectiveValue, UsingDirectivesParser}

/** A single `//> using` directive found in a snippet, e.g. `//> using scala 3.3.6 3.6.4` becomes
  * `UsingDirective("scala", List("3.3.6", "3.6.4"))`.
  *
  * Directives are parsed with the official `scala3-directives-parser` (the same parser Scala CLI and the
  * Scala 3 compiler use), so quoting, comments and edge cases are handled exactly like in real `.scala`/`.sc` files.
  *
  * @param name the directive key, e.g. `scala`, `dep`, `target.scope`
  * @param values the values of the directive (quotes stripped); empty when the directive had no values
  */
case class UsingDirective(name: String, values: List[String])
object UsingDirective {

  /** Parses all `//> using` directives found in the given source code. */
  def findAllIn(content: String): Iterator[UsingDirective] =
    UsingDirectivesParser
      .parse(content.toIndexedSeq)
      .directives
      .iterator
      .map { directive =>
        UsingDirective(
          directive.key,
          directive.values.collect { case value if !value.isInstanceOf[DirectiveValue.EmptyVal] => value.stringValue }.toList
        )
      }
}
