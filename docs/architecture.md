# Architecture

[Algorithm](algorithm.md) · [Architecture](architecture.md) · [Benchmarks](benchmarks.md) · [File format](game-format.md) · [Back to the README](../README.en.md)

Two Gradle modules: `:engine` knows the game and the maths, `:app` is the Android interface.

```mermaid
flowchart LR
    subgraph app[":app - Android, Compose"]
        UI["ui/<br/>setup, table, tricks, count, why, archive"]
        VM[GameViewModel]
        ST["GameStore<br/>game in progress, preferences"]
        AR["GameArchive<br/>closed games, names, zip"]
        TX["Texts, GameTexts, Explanation<br/>Italian and English"]
        UI <--> VM
        UI --> TX
        VM --> ST
        VM --> AR
    end
    subgraph engine[":engine - plain Kotlin"]
        G["Game, GameSetup, GameRecord<br/>rules, events, undo"]
        TL["EstimateTimeline<br/>one estimate per card"]
        PE["PartnerEstimator + PlayPolicy"]
        PM["PortableMath"]
        EX["GameExport<br/>JSON v1"]
        TL --> PE --> PM
        TL --> G
        EX --> G
    end
    subgraph pc["PC tools - engine/src/test"]
        RP[replayGames]
        SI["simulate, benchmark,<br/>recordEstimates, evaluateEstimates"]
    end
    VM --> TL
    VM --> G
    AR --> EX
    EX -. "exported .json or .zip" .-> RP
    RP --> TL
    SI --> PE
```

## `:engine`

- **No Android and no libraries.** The same code runs in the app, in the tests and in the PC tools.
- **Immutable games.** A `Game` is a setup and a list of events. Undo and corrections rebuild it, so there is no state to get out of step.
- **Codes, not sentences.** The engine says what happened (`Shift`, `IllegalMove`, `OutcomeSource`); the app puts it into words.
- **Strict compiler settings:** explicit visibility for the public API, and warnings are errors.

## `:app`

- **One activity, all Compose.** `GameViewModel` holds the state. Estimates run on a background thread, and an older one never overwrites a newer one.
- **`GameStore`** keeps the game in progress in a private file, written atomically after each card, and the preferences in `SharedPreferences`. The app can be killed at any time and resume.
- **`GameArchive`** keeps the last 200 closed games, one file each, in private storage.

### Texts in two languages

- `res/values/strings.xml` is English, the fallback. `res/values-it/strings.xml` is Italian. A test checks that they have the same keys and the same arguments.
- Screens read texts from `LocalTexts`, not from `stringResource`: dialogs and menus have a context of their own, with the language of the phone instead of the one chosen in the app.
- Changing language only redraws the screen. The activity is not recreated and the game is not touched.
- Nothing translated is ever saved. Codes, JSON keys and file names are the same in both languages.

## Design choices

### Canonical seats

Random numbers depend on the seats. If the engine used the order in which names were typed, repeating a game would require knowing that order. So every game is first turned around so that seat 0 is **whoever led the first trick**, with the others following clockwise:

```
canonicalSeat = (seat - openingSeat + 5) % 5
```

The app estimates, exports and archives this form, then turns the result back to show it. Exports say `G1` to `G5` and need no names. If a correction changes who led the first trick, everything is computed again.

### Reproducible to the last bit

`replayGames` repeats the estimates of an exported game and compares probabilities, N and ESS bit by bit. An exact match shows at once that the phone, the PC, the file and the code agree, with no tolerance to argue about. It needs:

- the engine's own maths, `portable-1`: see [Portable maths](algorithm.md#portable-maths);
- fixed seeds for each chunk of deals, so threads do not matter;
- all the settings and the seed inside the file.

The tests repeat 13 games computed on Android. They are in [`engine/src/test/resources/replay`](../engine/src/test/resources/replay).

### No permissions

The app has no internet permission, so it cannot send anything by itself. Files leave through the system's share sheet or file picker, which need no permission. The manifest even removes a permission that a library declares for a feature not used here.

### Names stay on the phone

Player names are only in the private storage. The app is excluded from cloud backups and from Android's transfer to a new phone (`allowBackup="false"` and `data_extraction_rules.xml`), so the archive has to be exported by hand before changing phone.

### Few dependencies

The app uses Compose Material 3, `activity-compose` and `lifecycle-viewmodel-compose`. JSON, random numbers, maths, card drawings and icons are part of the project. This keeps the APK small and the engine free from changes in other people's code that could move a bit.

## Commands

Building needs JDK 21 and the Android SDK packages listed in the [workflow](../.github/workflows/build.yml).

| Command | What it does |
|---|---|
| `./gradlew :engine:test :app:testDebugUnitTest` | runs all the tests |
| `./gradlew :app:lintRelease :app:assembleRelease` | checks and builds the APK |
| `./gradlew :engine:replayGames --args="files"` | repeats exported games: `.json`, `.zip` or directories |
| `./gradlew :engine:simulate` | accuracy over bot games, in about a minute |
| `./gradlew :engine:benchmark` | time and noise of the estimate |
| `./gradlew :engine:recordEstimates --args="..."` | writes the estimates of bot games to a file |
| `./gradlew :engine:evaluateEstimates --args="a=dir b=dir"` | compares recorded versions on the same games |

## Forking the app

1. **Change `applicationId` and `namespace`** in [`app/build.gradle.kts`](../app/build.gradle.kts), or your build will clash with the original app.
2. **Use your own signing key.** [`signing/sign.sh`](../signing/sign.sh) checks the certificate of this project and adds `lineage.bin`, the proof that ties it to an older key. In a fork, replace the certificate digest and remove everything about the lineage. Then set the Actions secrets `RELEASE_KEYSTORE` (the keystore in base64) and `RELEASE_KEYSTORE_PASSWORD`.
3. **Or skip releases:** delete the `release` job of the workflow. Tests and APK need no secrets.
4. **To publish,** raise `appVersion` and push to `main`. The workflow signs the APK and creates the tag and the release.

## Replacing the model

The app needs very little from the model: a `Game` goes in, a `PartnerEstimate` comes out, with five probabilities by seat and, if they make sense, N and ESS.

1. **Start from `PartnerEstimator.estimate(game)`.** `EstimateTimeline` calls it for each card, and `GameViewModel.newTimeline` creates it. Extracting an interface there is enough to run another model.
2. **Keep to what the user knows.** Hidden hands must not leak into the input. Remember that the user's hand and their "I don't have it" are private.
3. **Name your maths.** If one bit of a result can change, use another `engineMath`. Otherwise old games would seem to be repeated wrongly.
4. **Compare on the same games.** `recordEstimates` and `evaluateEstimates` do it on bots. For real games, read the exports with `GameExportCodec` and look at `outcome`.
5. **To run beside the current model,** give both the same `Game` and log the two results. `steps` in the file belong to the engine that exported it.

A learned model should be small enough to run offline: no network and no permission is part of what the app promises.

### Using exported games as a dataset

- **One game per `gameId`.** The same one may arrive twice.
- **Leave out `isTest: true`,** and keep `hasCorrections: true` apart.
- **Run `replayGames` first.** A file that does not repeat exactly was damaged or changed.
- **Labels are in `outcome`.** `called_card_played` is certain, `declared_at_end` is what the user said, `unknown` has no label.
- **Leave out trick 1 of games with `blindTrick`** when measuring recorded steps.
- **Tell rules apart:** `rules` and `target` change how people play.

The [file format](game-format.md) describes every field. The [ideas for machine learning](algorithm.md#ideas-for-machine-learning) say what is worth trying with how much data.
