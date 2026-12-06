package com.kubuszok.scalaclimdspec

import com.kubuszok.scalaclimdspec.reporting.*

/** Represents a test suite created out of a single markdown file.
  *
  * @param name name of the suite (markdown name without extension)
  * @param snippets snippets that make this suite
  */
case class Suite(name: String, snippets: List[Snippet]) {

  def dryRun(using Runner): List[Snippet] =
    snippets.collect { case snippet if snippet.isTested => snippet }

  /** Snippets that will actually be executed (they match the filter and are not ignored) - only those are
    * counted when estimating progress.
    */
  def toRun(using Runner): List[Snippet] =
    dryRun.filterNot(_.howToRun.isIgnored)

  def run(allSnippetsSize: Int, snippetsBeforeSize: Int)(using Runner): Suite.Result =
    if snippets.exists(_.isTested) then {
      log(hl"$name" + ":")
      var currentTestNo = snippetsBeforeSize
      val (failed, successfulOrIgnored) = snippets.filter(_.isTested).partitionMap { snippet =>
        val strategy = snippet.howToRun
        if strategy.isIgnored then
          // ignored snippets are reported, but do not consume a progress number
          ln()
          import snippet.{hint, stableName}
          log(yellow"Snippet $stableName ($hint) was ignored (${strategy match { case Runner.Strategy.Ignore(cause) => cause; case _ => "" }})")
          Right(Some(snippet))
        else
          currentTestNo += 1
          val progress = if allSnippetsSize > 0 then "%.2f".format(currentTestNo.toDouble/allSnippetsSize.toDouble*100) else "0.00"
          ln()
          import snippet.{hint, stableName}
          def previewSnippet = snippet.content match
            case Snippet.Content.Single(content) => content
            case Snippet.Content.Multiple(files) => files.values.map(_.content).mkString("\n")
          strategy match
            case Runner.Strategy.ExpectSuccess(outputs) =>
              val snippetDir = snippet.save()
              log(hl"Snippet $currentTestNo/$allSnippetsSize: $stableName ($hint) saved in $snippetDir, testing" + ":\n" + previewSnippet)
              failFast:
                snippet.run().foreach { case RunResult(exitCode, out, _, _) =>
                  val sanitized =
                    out.replaceAll(raw"snippet\.this\.", "").replaceAll(raw"snippet\.", "").replaceAll(raw"\[error\] ", "")
                  lazy val unmatched = outputs.filterNot(output => sanitized.contains(output.trim))
                  if exitCode != 0 then
                    log(red"Snippet $stableName ($hint) failed")
                    log(hl"Progress: $progress%")
                    fail(snippet)
                  else if unmatched.nonEmpty then
                    log(red"Snippet $stableName ($hint) shoule have produced outputs:" + "\n" + unmatched.mkString("\n"))
                    log(hl"Progress: $progress%")
                    fail(snippet)
                }
                log(green"Snippet $stableName ($hint) succeeded")
                log(hl"Progress: $progress%")
                None
            case Runner.Strategy.ExpectErrors(errors) =>
              val snippetDir = snippet.save()
              log(hl"Snippet $currentTestNo/$allSnippetsSize: $stableName ($hint) saved in $snippetDir, testing" + ":\n" + previewSnippet)
              failFast:
                snippet.run().foreach { case RunResult(exitCode, _, err, _) =>
                  val sanitized =
                    err.replaceAll(raw"snippet\.this\.", "").replaceAll(raw"snippet\.", "").replaceAll(raw"\[error\] ", "")
                  lazy val unmatched = errors.filterNot(error => sanitized.contains(error.trim))
                  if exitCode == 0 then
                    log(red"Snippet $stableName ($hint) should have produced error(s)")
                    log(hl"Progress: $progress%")
                    fail(snippet)
                  else if unmatched.nonEmpty then
                    log(red"Snippet $stableName ($hint) shoule have produced errors:" + "\n" + unmatched.mkString("\n"))
                    log(red"got:" + "\n" + sanitized)
                    log(hl"Progress: $progress%")
                    fail(snippet)
                }
                log(green"Snippet $stableName ($hint) failed as expected")
                log(hl"Progress: $progress%")
                None
            case Runner.Strategy.ExpectCompileErrors(errors) =>
              val snippetDir = snippet.save()
              log(hl"Snippet $currentTestNo/$allSnippetsSize: $stableName ($hint) saved in $snippetDir, testing compilation" + ":\n" + previewSnippet)
              failFast:
                snippet.compile().foreach { case RunResult(exitCode, _, err, _) =>
                  val sanitized =
                    err.replaceAll(raw"snippet\.this\.", "").replaceAll(raw"snippet\.", "").replaceAll(raw"\[error\] ", "")
                  lazy val unmatched = errors.filterNot(error => sanitized.contains(error.trim))
                  if exitCode == 0 then
                    log(red"Snippet $stableName ($hint) should have produced compile error(s)")
                    log(hl"Progress: $progress%")
                    fail(snippet)
                  else if unmatched.nonEmpty then
                    log(red"Snippet $stableName ($hint) should have produced compile errors:" + "\n" + unmatched.mkString("\n"))
                    log(red"got:" + "\n" + sanitized)
                    log(hl"Progress: $progress%")
                    fail(snippet)
                }
                log(green"Snippet $stableName ($hint) failed to compile as expected")
                log(hl"Progress: $progress%")
                None
            case Runner.Strategy.CompileOnly =>
              val snippetDir = snippet.save()
              log(hl"Snippet $currentTestNo/$allSnippetsSize: $stableName ($hint) saved in $snippetDir, compile-only" + ":\n" + previewSnippet)
              failFast:
                snippet.compile().foreach { case RunResult(exitCode, _, _, _) =>
                  if exitCode != 0 then
                    log(red"Snippet $stableName ($hint) failed to compile")
                    log(hl"Progress: $progress%")
                    fail(snippet)
                }
                log(green"Snippet $stableName ($hint) compiled successfully")
                log(hl"Progress: $progress%")
                None
            case Runner.Strategy.Ignore(cause) =>
              failFast:
                log(yellow"Snippet $currentTestNo/$allSnippetsSize: ${snippet.stableName} (${snippet.hint}) was ignored ($cause)")
                log(hl"Progress: $progress%")
                Some(snippet)
      }
      val ignored = successfulOrIgnored.collect { case Some(snippet) => snippet }
      val tested = snippets.filter(_.isTested)
      val succeed = tested.filterNot(_.howToRun.isIgnored).filterNot(failed.contains)
      if failed.nonEmpty then {
        log(red"Results: ${succeed.size} succeed, ${ignored.length} ignored, ${failed.length} failed - some snippets failed:")
        failed.foreach(s => log(red"  ${s.stableName} (${s.hint})}"))
        ln()
      } else {
        log(green"Results: ${succeed.size} succeed, ${ignored.length} ignored, all snippets succeeded")
        ln()
      }
      Suite.Result(suiteName = name, succeed = succeed, failed = failed, ignored = ignored)
    } else Suite.Result(suiteName = name, succeed = List.empty, failed = List.empty, ignored = List.empty)
}
object Suite {
  /** Result of the suite execution (or skipping).
    *
    * @param suiteName the name of the suite these results are for
    * @param succeed which snippets succeed
    * @param failed which snippets failed
    * @param ignored which snippets were ignored
    */
  case class Result(suiteName: String, succeed: List[Snippet], failed: List[Snippet], ignored: List[Snippet]) {

    def run: List[Snippet] = succeed ++ failed ++ ignored

    /** How many snippets were actually executed (used for progress accounting). */
    def executed: Int = succeed.size + failed.size
  }
}
