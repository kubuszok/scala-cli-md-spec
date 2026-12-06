package com.kubuszok.scalaclimdspec

import com.kubuszok.scalaclimdspec.reporting.*

// program

/** List snippets using [[Runner]]. */
val listSnippetsWithRunner: Runner ?=> Unit = {
  log(hl"Listing snippets in ${summon[Runner].docsDir}")
  log(hl"Started reading from ${summon[Runner].docsDir.getAbsolutePath()}")
  ln()
  val markdowns = Markdown.readFromDir(summon[Runner].docsDir)
  log(hl"Read files: ${markdowns.map(_.name.fileName)}")
  ln()
  val suites = markdowns.map { markdown =>
    Suite(markdown.name.simpleName, markdown.extractAll.map(_.adjusted).adjusted)
  }
  suites.foreach { suite =>
    log(hl"Suite: ${suite.name}")
    suite.dryRun.foreach { snippet =>
      log(hl"  ${snippet.stableName} (${snippet.hint})")
    }
  }
}

/** Run tests using [[Runner]]. */
val testSnippetsWithRunner: Runner ?=> Unit = {
  log(hl"Testing with docs in ${summon[Runner].docsDir}, snippets extracted to: tmp=${summon[Runner].tmpDir}")
  log(hl"Started reading from ${summon[Runner].docsDir.getAbsolutePath()}")
  ln()
  val markdowns = Markdown.readFromDir(summon[Runner].docsDir)
  log(hl"Read files: ${markdowns.map(_.name.fileName)}")
  ln()
  val suites = markdowns.map { markdown =>
    Suite(markdown.name.simpleName, markdown.extractAll.map(_.adjusted).adjusted)
  }
  // progress is estimated over snippets that will actually be executed - ignored ones are skipped, so counting
  // them would make the progress report lie about how much work remains
  val allSnippetsSize = suites.map(_.toRun.size).sum
  var runSoFar = 0
  val (failed, succeed) = suites.map { suite =>
    val result = suite.run(allSnippetsSize, runSoFar)
    runSoFar += result.executed
    result
  }.partition(_.failed.nonEmpty)
  ln()
  if failed.nonEmpty then {
    log(red"Failed suites:")
    failed.foreach { r =>
      log(red"  ${r.suiteName}")
      r.failed.foreach(s => log(red"    ${s.stableName} (${s.hint})"))
    }
    log(red"Fix them or add to ignored list")
    sys.exit(1)
  } else {
    log(green"All snippets run succesfully!")
  }
}

/** Parses arguments, creates [[Runner]] and uses it to run tests.
  *
  * @param args arguments provided in main
  * @param f user-provided constructor of [[Runner]]
  */
def testSnippets(args: Array[String])(f: TestConfig => Runner = Runner.Default(_)): Unit =
  TestConfig.parse(args) match {
    case Right(cfg) =>
      if cfg.listOnly then listSnippetsWithRunner(using f(cfg))
      else testSnippetsWithRunner(using f(cfg))
    case Left(help) => println(help); sys.exit(1)
  }

/** Version of [[testSnippets]] that could be used OOTB. */
@main def testSnippets(args: String*): Unit = testSnippets(args.toArray)()
