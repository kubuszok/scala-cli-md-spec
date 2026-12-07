# Contributing

## Documentation

Documentation lives in [docs/](docs/) and is published to
[Read the Docs](https://scala-cli-md-spec.readthedocs.io) (zensical build). Write it in `docs/docs/*.md` -
every ```` ```scala ```` snippet there is compiled and run by this library, in CI and locally (see below), so
keep the snippets runnable.

Preview the site locally with `cd docs && just build` (or `just serve`, which serves on `localhost:8000` by
default - override with e.g. `ZENSICAL_DEV_ADDR=127.0.0.1:8080 just serve`).

## Testing

From the project root:

```bash
just test        # the library's own test suite (tests/), normal + compile-only runs
just test-docs   # publishes the current tree as 0.3.0-SNAPSHOT to the local ivy repo, then compiles/runs
                 # every snippet in docs/docs with it (docs/Justfile, target test-snippets)
```

Both also run in CI on every PR (`.github/workflows/ci.yml`: jobs `test-library`, `test-docs`, plus `docs-build`
for the zensical site).

## Publishing

Releases are automated (`.github/workflows/release.yml`): pushing a tag publishes a signed release to Maven
Central; pushing to `master` (or a trusted PR) publishes a `<git describe>-SNAPSHOT` to the Sonatype snapshots
repository. For local experiments use `just publish-local` / `just publish-local-snapshot` (see the `Justfile`).

## Agent skills

The `scala-cli-md-spec` plugin of the [kubuszok/agent-skills](https://github.com/kubuszok/agent-skills) marketplace
(`scala-cli-md-spec@kubuszok`, enabled in `.claude/settings.json`) provides the
`scala-cli-md-spec-testing-docs` and `scala-cli-md-spec-custom-runners` skills covering snippet rules and custom
runners - refer to them when working on the docs or the runner script.

## License

Apache 2.0, (c) Mateusz Kubuszok
