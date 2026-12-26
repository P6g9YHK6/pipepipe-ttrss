# Contributing

Bug reports, ideas and pull requests are welcome. For anything bigger than a small fix, open an issue first to agree on the approach. Everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md).

## Building

See [Build](README.md#build) in the README.

## Before opening a pull request

```bash
./gradlew test pluginPackage    # must pass
scripts/check-release.sh        # must pass
```

If the client changed, also run it against a real Tiny Tiny RSS with at least one YouTube feed that has unread videos. It only reads, nothing is marked as read unless `TTRSS_MARK_READ=1` is set too:

```bash
TTRSS_URL=https://rss.example.org TTRSS_USER=me TTRSS_PASSWORD=app-password ./gradlew serverTest
```

If the demo in `site/` changed, build and test it as described in the README. The emulator tests run in CI.

## Releases

`scripts/release.sh` picks the next version from the commit types, sets it in `plugin.json` and pushes a tag. The release workflow then builds and signs the package, writes the GitHub Release and offers it to PipePipe in `packages/`.

## Commits

A type, then one sentence in sentence case that says what changes, for the user where possible: `feat: Show unread Shorts`, `fix: ...`, `docs: ...`. Types: feat, fix, docs, build, ci, test, chore, refactor; `feat!:` when someone upgrading has to change something.

## Style

- Match the surrounding code; `.editorconfig` covers the basics
- Write the code here, don't copy it from PipePipe or its plugin template: those are GPL-3.0
- Keep pull requests focused on one thing
- Contributions are under the [MPL-2.0](LICENSE), same as the rest of the project
