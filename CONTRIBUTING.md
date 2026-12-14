# Contributing to KeyCrate

Thanks for taking the time to contribute.

## Ways to contribute

- Report a bug with the *Bug report* issue form (include DBeaver version, OS, and the relevant part
  of `<workspace>/.metadata/.log`).
- Request a feature with the *Feature request* form.
- Send a pull request for code, documentation or translations.

**Never paste real credentials, host names or customer data** into an issue. Redact URLs and user
names, and replace passwords with `***`.

## Development flow

1. Fork the repository and create a topic branch: `git switch -c feature/short-description`.
2. Read [docs/development.md](docs/development.md) for build commands and the target platform setup.
3. Keep the package layout: exported API in `…keycrate.api`, everything else under `…internal.*`.
4. Add or extend tests. Pure JDK tests live in `tests/io.github.suheng1921.keycrate.tests` and must
   run without a DBeaver installation.
5. Run `mvn -B verify` before pushing.
6. Open the pull request against `main` and describe *what* changed and *why*.

## Coding conventions

- Java 25, 4-space indent, LF line endings, UTF-8 without BOM.
- Keep the two README variants in sync: `README.md` (English) and `README.zh-CN.md`
  (Simplified Chinese).
- User-visible strings go through OSGi NLS (`Messages.properties`, `Messages_zh.properties`,
  `%key` entries in `plugin.xml`) — never hard-code them in Java.
- No `System.out` logging in shipped code; use `Platform.getLog(...)` or `ILog`.
- Prefer constructor injection over static helpers so that services stay testable.
- Every new file starts with:
  ```java
  /*
   * SPDX-License-Identifier: Apache-2.0
   * Copyright (c) 2026 suheng1921
   */
  ```

## Commit messages

[Conventional Commits](https://www.conventionalcommits.org/): `feat:`, `fix:`, `docs:`, `test:`,
`build:`, `chore:`. One logical change per commit.

## Developer Certificate of Origin

This project uses the DCO instead of a contributor license agreement. Sign off every commit:

```
git commit -s -m "feat: add master password gate"
```

which appends:

```
Signed-off-by: Your Name <your.email@example.com>
```

By signing off you certify the [Developer Certificate of Origin 1.1](https://developercertificate.org/).
The CI workflow rejects pull requests whose commits are not signed off.

## License

Contributions are accepted under the Apache License 2.0 (see [LICENSE](LICENSE)).
