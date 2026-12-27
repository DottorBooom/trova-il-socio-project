# Contributing

Thank you for helping. Issues and pull requests are welcome, in English or Italian. Code, comments and commit messages are in English.

The most useful thing right now is **real games**: see [how to send them](README.en.md#help-me-with-real-games).

## Before you start

- **Something wrong, or a rule your table plays differently?** Open an [issue](https://github.com/DottorBooom/trova-il-socio-project/issues/new/choose).
- **A change to the model, the maths or the file format?** Open an issue first, so we can agree on how to measure it.
- **Never post real names,** in issues, screenshots or test files. Exported files have none.

## Build and test

You need JDK 21 and the Android SDK packages listed in the [workflow](.github/workflows/build.yml).

```sh
./gradlew :engine:test :app:testDebugUnitTest     # all the tests
./gradlew :app:lintRelease :app:assembleRelease   # lint and APK
./gradlew :engine:replayGames --args="game.json archive.zip"
```

`replayGames` repeats the estimates of exported games and compares them bit by bit. If you change the engine without meaning to change its results, it must still say `exact` for the games in `engine/src/test/resources/replay`.

An APK built on your computer has another signature, so it cannot update a published one: uninstall that first, after exporting the archive.

## Pull requests

- **One subject each,** with tests for what changes.
- **Tests and lint pass.** The workflow runs them on every pull request.
- **Do not raise `appVersion`:** pushing a new version to `main` publishes a release.
- **No new permissions,** and no new libraries unless there is no reasonable way without.
- **Every text in both languages:** `app/src/main/res/values` (English) and `values-it` (Italian). A test compares them.
- **Changes to the estimate need numbers:** compare before and after on the same games, as in the [benchmarks](docs/benchmarks.md). If one bit of a result can change, `ENGINE_MATH` or the settings must change too, and the replay examples have to be made again.
- **Changes to the JSON** need a new `schemaVersion` and an update of the [format](docs/game-format.md).

## Commit messages

A short sentence in the imperative, with no prefix: `Export games as JSON and repeat their estimates to the last bit`. Add a paragraph if the reason is not obvious.

## Where things are

- [Architecture](docs/architecture.md): modules, design choices, how to fork the app or replace the model.
- [Algorithm](docs/algorithm.md): the model and its settings.

By contributing you agree that your work is released under the [MIT license](LICENSE).
