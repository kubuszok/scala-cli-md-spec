package com.kubuszok.scalaclimdspec

import scala.util.Using

/** Result of a synchronous command run,
  *
  * @param exitCode code returned by the command
  * @param out standard output printed by the command (ANSI coloring stripped)
  * @param err standard error printed by the command (ANSI coloring stripped)
  * @param outErr standard output AND error printed by the command (ANSI coloring stripped, preserves the order in which program wrote to both streams)
  */
case class RunResult(
    exitCode: Int,
    out: String,
    err: String,
    outErr: String
)
object RunResult {

  import java.io.{ByteArrayOutputStream, FilterOutputStream, OutputStream}
  import scala.sys.process.*

  class Broadcast(out1: OutputStream, out2: OutputStream) extends OutputStream {

    def write(b: Int): Unit = {
      out1.write(b)
      out2.write(b)
    }
  }

  class FilterANSIConsole(out: OutputStream) extends FilterOutputStream(out) {
    private enum State:
      case NoAnsi
      case Esc
      case LeftBracket
      case Digit

    private var state = State.NoAnsi

    override def write(b: Int): Unit = state match {
      case State.NoAnsi if b == 0x1b             => state = State.Esc
      case State.NoAnsi                          => super.write(b)
      case State.Esc if b.toChar == '['          => state = State.LeftBracket
      case State.LeftBracket if b.toChar.isDigit => state = State.Digit
      case State.Digit if b.toChar.isDigit       => ()
      case State.Digit if b.toChar == 'm'        => state = State.NoAnsi
      case _                                     => throw AssertionError(s"Unexpected character: $b (${b.toChar})")
    }
  }

  extension (os: OutputStream)
    def &&(os2: OutputStream): OutputStream = Broadcast(os, os2)
    def noAnsiConsole: OutputStream = FilterANSIConsole(os)

  def apply(cmd: String, args: String*): RunResult =
    Using.Manager { use =>
      val sb = new StringBuffer
      val out = use(ByteArrayOutputStream())
      val err = use(ByteArrayOutputStream())
      val outErr = use(ByteArrayOutputStream())
      val exitValue: Int = (cmd +: args)
        .run(
          BasicIO(withIn = false, buffer = sb, log = None)
            .withOutput(in => in.transferTo((out && outErr).noAnsiConsole && sys.process.stdout))
            .withError(in => in.transferTo((err && outErr).noAnsiConsole && sys.process.stderr))
        )
        .exitValue()
      RunResult(exitValue.toInt, out.toString, err.toString, outErr.toString)
    }.get
}
