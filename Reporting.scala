package com.kubuszok.scalaclimdspec

import scala.util.boundary

/** Reporting and control-flow utilities shared by the runner and the suites. */
object reporting:

  extension (s: StringContext)
    def hl(args: Any*): String = s"${scala.Console.MAGENTA}${s.s(args*)}${scala.Console.RESET}"
    def red(args: Any*): String = s"${scala.Console.RED}${s.s(args*)}${scala.Console.RESET}"
    def green(args: Any*): String = s"${scala.Console.GREEN}${s.s(args*)}${scala.Console.RESET}"
    def yellow(args: Any*): String = s"${scala.Console.YELLOW}${s.s(args*)}${scala.Console.RESET}"

  def log(msg: String): Unit = println(msg)
  def ln(): Unit = println()

  /** Specialized fail-fast boundary: return [[Right[A]]] on success, [[Left[E]]] on failure. */
  inline def failFast[E, A](inline body: boundary.Label[Either[E, A]] ?=> A): Either[E, A] = boundary { label ?=>
    Right(body)
  }

  /** Specialized fail boundary: break out with [[Left[E]]] containing the error. */
  def fail[E, A](error: E)(using label: boundary.Label[Either[E, A]]): Nothing = boundary.break(Left(error))
