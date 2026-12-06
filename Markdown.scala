package com.kubuszok.scalaclimdspec

import java.io.File
import scala.collection.immutable.ListMap
import scala.collection.mutable
import scala.util.Using
import com.vladsch.flexmark.ast.FencedCodeBlock
import com.vladsch.flexmark.parser.Parser
import com.vladsch.flexmark.util.ast.Node

/** Represents the read markdown file.
  *
  * @param name the name of the original file
  * @param content raw content of the file
  */
case class Markdown(name: Markdown.Name, content: List[String]) {

  def extractAll: List[Snippet] = Snippet.extractAll(this)
}
object Markdown {

  /** Smart name of markdown file.
   *
   * @param simpleName name without extension
   * @param fileName name with extension
   */
  case class Name(simpleName: String, fileName: String)

  def readFromFile(markdownFile: File): Option[Markdown] =
    Option(markdownFile.getName())
      .filter(fileName => fileName.toLowerCase().endsWith(".md") || fileName.endsWith(".markdown"))
      .flatMap { fileName =>
        Using(io.Source.fromFile(markdownFile)) { src =>
          val simpleName = if fileName.toLowerCase.endsWith(".md") then fileName.substring(0, fileName.length() - ".md".length())
                           else fileName.substring(0, fileName.length() - ".markdown".length())
          Markdown(Name(simpleName, fileName), src.getLines().toList)
        }.toOption
      }

  def readFromDir(dir: File): List[Markdown] =
    Option(dir.listFiles()).toList.flatMap(_.sortBy(_.getName())).flatMap { file =>
      if file.isDirectory() then readFromDir(file) else readFromFile(file).toList
    }
}

/** Represents the runnable Scala CLI snippet - both standalone and make of multiple files.
  *
  * @param locations where each piece of code started
  * @param content one or more pieces of code that could written to a single directory and run with Scala CLI
  */
case class Snippet(locations: List[Snippet.Location], content: Snippet.Content) {

  /** Where the first piece of code started */
  val location: Snippet.Location = locations.head
  export location.{dirName, stableName, hint}

  def combine(another: Snippet): Snippet =
    Snippet(locations ++ another.locations, content.combine(another.content))
}
object Snippet {

  def apply(location: Snippet.Location, content: Snippet.Content): Snippet = apply(List(location), content)

  /** Location of the piece of code in the markdown file.
    *
    * @param markdown in which file code was found
    * @param lineNo in which line number code started
    * @param section in which section code was found
    * @param ordinal which piece of code in this section it was
    */
  case class Location(markdown: Markdown.Name, lineNo: Int, section: String, ordinal: Int) {
    lazy val dirName: String =
      (if section.isEmpty then s"${markdown.simpleName}_$ordinal" else s"${markdown.simpleName}_${section}_$ordinal")
        .replaceAll(" +", "-")
        .replaceAll("[^A-Za-z0-9_-]+", "")
    lazy val stableName: String =
      if section.isEmpty then s"${markdown.fileName}[$ordinal]" else s"${markdown.fileName}#$section[$ordinal]"
    lazy val hint: String = s"${markdown.fileName}:$lineNo"
  }
  object Location {
    given Ordering[Location] = Ordering.by[Location, String](_.markdown.fileName).orElseBy(_.lineNo)
  }

  /** Content of Scala CLI snippet. */
  enum Content:
    /** Content of a single file.
      *
      * @param content content to write into .sc/.scala file
      */
    case Single(content: String)
    /** Mapping between provided file names and their content.
      *
      * @param files mapping between file name and its content
      */
    case Multiple(files: ListMap[String, Content.Single])

    def fileToContentMap: ListMap[String, Content.Single] = this match {
      case single @ Single(_) => ListMap("snippet.sc" -> single)
      case Multiple(files)    => files
    }

    def usingDirectives: Iterable[UsingDirective] = fileToContentMap.values.flatMap(file => UsingDirective.findAllIn(file.content))

    def combine(another: Snippet.Content): Snippet.Content = (this, another) match
      case (Single(content1), Single(content2)) => Single(s"$content1\n\n$content2")
      case _ =>
        val files1 = fileToContentMap
        val files2 = another.fileToContentMap
        val files = ListMap.from((files1.keys ++ files2.keys).toList.distinct.map[(String, Snippet.Content.Single)] { fileName =>
          (files1.get(fileName), files2.get(fileName)) match
            // snippets with the same fileName are merged into 1 file
            case (Some(content1: Snippet.Content.Single), Some(content2: Snippet.Content.Single)) =>
              fileName -> content1.combine(content2).asInstanceOf[Single]
            case (Some(content), None) => fileName -> content
            case (None, Some(content)) => fileName -> content
            case (None, None) => ??? // should never happen
        })
        Multiple(files)

  /** A fenced code block (` ```scala ` / ` ```java `) recognized by the markdown parser. */
  private case class ParsedFence(openLine: Int, closeLine: Int, indent: Int)

  def extractAll(markdown: Markdown): List[Snippet] = {
    def mkLocation(section: String, lineNo: Int = 1, ordinal: Int = 0): Location =
      Location(markdown.name, lineNo, section, ordinal)

    extension (location: Location)
      def next(lineNo: Int): Location = location.copy(lineNo = lineNo, ordinal = location.ordinal + 1)
      def toSnippet(content: String): Snippet = Snippet(location, Content.Single(content))

    enum Mode:
      case Reading(indent: Int, content: Vector[String])
      case Awaiting

    import Mode.*

    // legacy line-level patterns, kept for constructs the markdown parser does not treat as fenced code
    // blocks (e.g. fences indented by 4+ spaces inside admonitions or nested lists)
    val start = raw"(\s*)```(scala|java)(.*)".r
    val end = raw"(\s*)```\s*".r
    val sectionName = "#+(.+)".r

    val lines = markdown.content
    val text = lines.mkString("\n")

    // parse the document with flexmark-java and collect all fenced code blocks
    val parser = Parser.builder().build()
    val document = parser.parse(text)

    // offset of the beginning of each line (1-based line number = index + 1)
    val lineStarts = mutable.ArrayBuffer(0)
    text.zipWithIndex.foreach { case (c, i) => if c == '\n' then lineStarts += i + 1 }
    def lineOf(offset: Int): Int = {
      var lo = 0
      var hi = lineStarts.length - 1
      var result = 1
      while lo <= hi do
        val mid = (lo + hi) / 2
        if lineStarts(mid) <= offset then { result = mid + 1; lo = mid + 1 } else hi = mid - 1
      result
    }

    // fenced code blocks recognized by the markdown parser, keyed by the 1-based line number of the opening fence;
    // only fences whose opening line matches the legacy start pattern (```scala / ```java at the start of the line)
    // are considered - this keeps the extraction identical to the line-based implementation
    val fences = mutable.Map.empty[Int, ParsedFence]
    def collectFences(node: Node): Unit = {
      node match
        case fence: FencedCodeBlock =>
          val openLine = lineOf(fence.getStartOffset)
          start.unapplySeq(lines(openLine - 1)).foreach { case indent :: _ =>
            val closingFence = fence.getClosingFence
            if closingFence != null && !closingFence.isEmpty then
              val closeLine = lineOf(fence.getEndOffset)
              fences(openLine) = ParsedFence(openLine, closeLine, indent.length)
          }
        case _ => ()
      var child = node.getFirstChild
      while child != null do
        collectFences(child)
        child = child.getNext
    }
    collectFences(document)

    def dedent(line: String, indent: Int): String =
      if line.length() > indent then line.substring(indent) else line

    @scala.annotation.tailrec
    def loop(remainingContent: List[(String, Int)], location: Location, mode: Mode, result: Vector[Snippet]): List[Snippet] =
      (remainingContent, mode) match {
        // a fenced code block recognized by the markdown parser: use its exact extent
        case ((_, lineNo) :: linesRest, Awaiting) if fences.contains(lineNo) =>
          val fence = fences(lineNo)
          val content = (fence.openLine + 1 to fence.closeLine - 1).map(i => dedent(lines(i - 1), fence.indent)).mkString("\n")
          val rest = linesRest.dropWhile { case (_, no) => no <= fence.closeLine }
          val newLocation = location.next(lineNo)
          loop(
            rest,
            newLocation,
            Awaiting,
            result :+ newLocation.toSnippet(content)
          )
        // ``` terminates snippet reading
        case ((end(_), _) :: lines, Reading(indent, content)) =>
          loop(
            lines,
            location,
            Awaiting,
            result :+ location.toSnippet(content.mkString("\n"))
          )
        // ``` not reached, we're stil lreading snippet
        case ((line, _) :: lines, Reading(indent, content)) =>
          loop(
            lines,
            location,
            Reading(indent, content :+ dedent(line, indent)),
            result
          )
        // ```scala found, we're reading snippet starting from the next line
        case ((start(indent, _, _), lineNo) :: lines, Awaiting) =>
          loop(lines, location.next(lineNo), Reading(indent.length(), Vector.empty), result)
        // # section name
        case ((sectionName(section), lineNo) :: lines, Awaiting) =>
          loop(lines, mkLocation(section.trim(), lineNo), Awaiting, result)
        // not reading snippet. skipping over this line
        case ((line, lineNo) :: lines, Awaiting) =>
          loop(lines, location, Awaiting, result)
        // end of document reached, all snippets found
        case (Nil, _) => result.toList
      }

    loop(lines.zipWithIndex.map { case (l, no) => l -> (no + 1) }, mkLocation(""), Awaiting, Vector.empty)
  }
}
