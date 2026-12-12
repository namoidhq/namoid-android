# Contributing to NamoID

Thanks for your interest in improving NamoID! This repo (NamoID Android SDK) is one of
several open-source projects under the
[`namoidhq`](https://github.com/namoidhq) org.

## Filing issues

Found a bug or have a feature request? Open an issue in this repo's
[Issues](../../issues) tab. Please search existing issues first, and include
enough detail for us to reproduce. Security issues should **not** be filed
publicly — see [SECURITY.md](./SECURITY.md).

## Submitting a pull request

1. Fork and create a branch from `main`.
2. Make your change. Keep it focused — one logical change per PR.
3. Open the PR and link the related issue (e.g. `#123`).

We aim to review PRs promptly. Be patient and kind — this is maintained by a
small team.

## Local development

Use JDK 17, Android SDK Platform 36 and Build Tools 35.0.0. Run
`./scripts/check.sh` from the repository root to build the libraries/samples, run
lint and execute available JVM tests. See [README](README.md) for environment setup
and [integration](docs/integration.md) for public sample launch configuration.

Keep production credentials, service-account JSON, signing keys and local SDK paths
out of commits. Samples must use public configuration and real server policy.
Changes to refresh, DPoP, Integrity or TWA messaging need relevant protocol/security
coverage and real-device qualification before a production release.

Publishing is not configured. Follow [release gates](docs/release-checklist.md)
before introducing a protected manual release workflow. CI has read-only GitHub
permissions and no production AWS, signing or registry authority.

## Code of Conduct

By participating, you agree to abide by our
[Code of Conduct](./CODE_OF_CONDUCT.md).

## License

By contributing, you agree that your contributions will be licensed under the
[MIT License](./LICENSE) that covers this project.

## Questions

Reach us at `hello@namoid.in` or see the docs at
[docs.namoid.in](https://docs.namoid.in).
