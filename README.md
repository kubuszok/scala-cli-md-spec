# ScalaCLI.md Spec

[![CI build](https://github.com/kubuszok/scala-cli-md-spec/actions/workflows/ci.yml/badge.svg?branch=master)](https://github.com/kubuszok/scala-cli-md-spec/actions)
[![License](https://img.shields.io/:license-Apache%202-green.svg)](http://www.apache.org/licenses/LICENSE-2.0.txt)
[![Documentation Status](https://readthedocs.org/projects/scala-cli-md-spec/badge/?version=latest)](https://scala-cli-md-spec.readthedocs.io)

Turn each Scala CLI snippet from your markdown documentation into a test case and each markdown document into a test suite.

ScalaCLI.md Spec documentation is available at https://scala-cli-md-spec.readthedocs.io (built with
[zensical](https://zensical.org) from the sources in [docs/](docs/); every `scala` snippet in it is compiled and run
by this very library).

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
# or, without any setup file, straight from Coursier:
coursier launch com.kubuszok:scala-cli-md-spec_3:0.3.0 -M com.kubuszok.scalaclimdspec.testSnippets -- "$PWD/docs"
```

## Contribution

See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Apache 2.0, (c) Mateusz Kubuszok
