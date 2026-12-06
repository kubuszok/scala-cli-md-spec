# Rules of the game

 1. each markdown is its own test suite
 2. by default only Scala (and Java) snippets containing `//> using` are considered tests
    * other snippets are considered pseudocode and are ignored

      ```scala
      //> using scala 3.9.0
      // will be tested
      println("yolo")
      // expected output:
      // yolo
      ```

      ```scala
      // will NOT be tested
      println("yolo")
      ```

 3. by default snippets are tested for the lack of errors
    * by the lack of errors we mean that Scala CLI returns `0`

      ```scala
      //> using scala 3.9.0
      // should pass
      println("yolo")
      // expected output:
      // yolo
      ```

      ```scala
      //> using scala 3.9.0
      // thou shall NOT pass!
      throw Exception("yolo")
      // expected error:
      // yolo
      ```

    * if there is `// expected output:` followed by inline comments in the immediate next lines,
      the snippet will be expected to succeed and its standard **output** will be expected to contain the content provided in these comments

      ```scala
      //> using scala 3.9.0
      // should pass
      println("yolo")
      // expected output:
      // yolo
      ```

      (if the output does not match, the snippet fails the test - the same for errors and compile errors:
      a snippet that succeeds while `// expected error:` was declared, or produces different output than
      `// expected output:` declares, is reported as failed)

    * if there is `// expected error:` followed by inline comments in the immediate next lines,
      the snippet will be expected to fail at **runtime** and its standard **error** will be expected to contain the content provided in these comments

      ```scala
      //> using scala 3.9.0
      // should pass
      throw Exception("yolo")
      // expected error:
      // yolo
      ```

    * if there is `// expected compile error:` followed by inline comments in the immediate next lines,
      the snippet will be expected to fail at **compilation** and its compiler **error** will be expected to contain the content provided in these comments

      ```scala
      //> using scala 3.9.0
      // should pass
      summon[String]
      // expected compile error:
      // No given instance of type String was found
      ```

 4. by default each snippet is a standalone Scala snippet, it will be tested in a separate directory, containing a single `snippet.sc` file
    * multiple pieces of code can be combined into one multi-file snippet with:
      `// file: [filename] - part of [example name used for grouping]` syntax - e.g. `// file: filename.scala - part of X example` would group all `X example` snippets in the same directory,
      and use `filename.scala` as a filename for this particular piece of code

      ```scala
      // file: model.scala - part of multi-file
      case class Model(a: Int)
      ```

      ```scala
      // file: example.sc - part of multi-file
      println(Model(10))
      // expected output:
      // Model(10)
      ```

      With multi-file `//> using` is not required to consider the code as a Scala CLI test. Remember that to make it work, like with normal Scala CLI app,
      there should be either _exactly one `.sc` file_ **or** only `.scala` files with _exactly one explicitly defined `main`_.

    * if at least one file in a multi-file snippet has a name ending with `.test.scala`, contains `src/test` path, or `using scope test` directive,
      then `scala-cli test [dirname]` will be used instead of `scala-cli run [dirname]`
      (useful for e.g. defining macros in the compile scope and showing them in the test scope since Scala CLI is NOT multi modular and you cannot demonstrate macros in another way)

      ```scala
      // file: macro.scala - part of macro example
      //> using scala 3.9.0

      object MyMacro:
        inline def apply[A](a: A): Unit = ${ applyImpl[A]('a) }

        import scala.quoted.*
        def applyImpl[A: Type](a: Expr[A])(using Quotes): Expr[Unit] = '{ () }
      ```

      ```scala
      // file: macro.test.scala - part of macro example
      //> using test.dep org.scalameta::munit::1.2.0

      class MacroSpec extends munit.FunSuite {
        test("Macro(a) should do thing") {
          assert(MyMacro("wololo") == ())
        }
      }
      ```

    * Java snippets should not only use `java` in markdown, but also define `// file: filename.java - part of ...`

      ```java
      // file: MyEnum.java - part of java enum example
      enum MyEnum {
        ONE, TWO;
      }
      ```

      ```scala
      // file: snippet.sc - part of java enum example
      println(MyEnum.values().toList)
      // expected output:
      // List(ONE, TWO)
      ```

 5. Cross-compilation e.g. `//> using scala 2.13.18 3.9.0` is supported (together with `//> using target.scala ...`).

      ```scala
      //> using scala 3.9.0 3.10.1
      println("cross-compiled")
      // expected output:
      // cross-compiled
      ```

 6. if `--test-only` flag is used, only suites containing at least 1 matching snippet and, within them, only
    the matching snippets will be run and displayed (but all markdowns still need to be read to find snippets
    and match them against the pattern!)

    ```bash
    # quotes around * are needed in shell

    # test all snippets
    scala-cli run test-snippets.scala -- --test-only '*' "$PWD/docs"
    # test all snippets in my-markdown.md
    scala-cli run test-snippets.scala -- --test-only 'my-markdown.md#*' "$PWD/docs"
    # test all snippets in my-markdown.md, in section name starting with My Section
    scala-cli run test-snippets.scala -- --test-only 'my-markdown.md#My section*' "$PWD/docs"
    ```

 7. If `--compile-only` flag is used, all non-ignored snippets will only be compiled (`scala-cli compile`) without
    running or testing them. This is useful for quickly verifying that all snippets still compile without the overhead
    of execution. Individual snippets can also be marked as compile-only with a `// compile-only` comment — handy for
    snippets that have external dependencies (e.g. databases, APIs) or cause side effects that make them impractical to run:

      ```scala
      //> using scala 3.9.0
      // compile-only
      val x: Int = 42
      ```

 8. If `--list-only` flag is used, available snippets will be listed. Can be used with combination with `--test-only`
    to make a "dry run", which snippets would be tested. Only snippets that would actually be run are listed; ignored
    snippets are summarized at the end (see below).

## Progress reporting

Snippets that will not be executed (e.g. pseudocode without `//> using`, or snippets your `Runner` ignores) are not
counted towards the total and are not displayed during the run or the `--list-only` listing - `Snippet N/M` and
`Progress: x%` always count only the snippets that will actually be run, so the percentage reflects the real remaining
work. At the very end, a summary reports how many snippets were found in total, how many will run, and lists each
ignored snippet with its location and reason, so it is possible to tell "recognized as a snippet but ignored" apart
from "not recognized as a snippet at all":

  ```text
  Snippets: 8 found, 6 to run, 2 ignored
  Ignored snippets:
    basic.md#Pseudocode ignored[1] (basic.md:5) - pseudocode
    basic.md#sbt ignored[1] (basic.md:15) - sbt example
  ```
