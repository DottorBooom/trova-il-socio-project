# Trova il socio

An Android app for *briscola chiamata*, the five-player version of the Italian card game Briscola. Tap each card as it is played and the app estimates how likely every player is to be the caller's secret partner.

The app speaks Italian and English, works offline and needs no permissions or account.

## Install it on Android

1. On your phone, sign in to GitHub in the browser. The repository is private, so the download only works for people with access to it.
2. Open the [latest release](../../releases/latest) and download the `.apk` file.
3. Open the downloaded file. The first time, Android asks to allow your browser to install apps: open the settings it suggests, allow it, and go back.
4. Tap **Install**. If Play Protect warns that it does not know the developer, choose to install anyway.

On Samsung phones **Auto Blocker** can prevent the installation. If it does, turn it off in *Settings > Security and privacy > Auto Blocker*, install the app, and turn it back on.

To update, install the newer APK in the same way. The game in progress and the settings are kept.

## Use it

1. Enter the names in the order you are sitting, clockwise. The app then follows the direction of play, which is counterclockwise unless you change it.
2. Say who you are and select your eight cards. This is optional but makes the estimate much better.
3. Enter the caller, the called card, the target and who leads. If you did not enter your cards you can still tell the app that you don't have the called one (**Non ho...**).
4. Tap each card as it is played. The app knows whose turn it is; tap a card on the table to correct who played it, or **Annulla** to undo.
5. Tap **Nuova** when you are done. If the called card never came out, the app asks who the partner was.

The other tabs show the past tricks, the cards and points still out, and why the estimate moved (**Perché**). **Regole** holds the rules that vary from table to table, such as the blind first trick.

### The archive

**Archivio**, on the first screen, keeps the last 200 games with at least one complete trick. You can share or save one game as JSON, or all of them as a `.zip`, and delete them.

- **Names stay on the phone.** In the files the players are `G1` to `G5`, and `G1` is whoever led the first trick.
- **Games are not copied to a new phone,** neither by Android's transfer nor by a cloud backup. Export them first if you want to keep them.
- **Several games together say a little more.** Each file tells which seat was yours. If the table does not change places, the other players can be followed from game to game by how many seats clockwise they are from you.

## What is new in 1.3.0

**The app is now in English too.** It follows the language of the phone: Italian if the phone is in Italian, English otherwise. The globe at the top right changes it at any time, even during a game. The buttons named on this page are the Italian ones. The estimates and the exported files are the same in both languages.

## What is new in 1.2.0

The model is the one of 1.1.0, so its accuracy, described below, has not changed.

- **"I don't have the called card".** For players who did not enter their hand. After a blind first trick the app asks once the suit is declared. Only you benefit from the answer: the other players are still judged as if they did not know.
- **Clearer reasons in "Perché".** Each change is split in two: the player has one card less, and what the choice of the card suggests. The time taken by the last estimate is at the bottom.
- **Archive and export.** See above, and the [format](docs/game-format.md) of the files.
- **Games can be repeated on a PC to the last bit.** This needed the engine's own maths, named `portable-1` in the `engineMath` field. Games started on 1.1.0 are archived too, but their replay can differ slightly.

## How good the estimate is

For each possible partner, the app samples thousands of deals that fit the cards seen so far, and weighs each one by how plausible the plays would have been.

Its accuracy has only been measured on simulated players, never yet on games between people. Five kinds of bots were used:

| Bots | How they play | Games |
|---|---|--:|
| **Scoring** | with a model similar to the app's | 2,000 |
| **Rules** | by simple rules of thumb | 2,000 |
| **Holdout** | by other rules, counting the cards gone | 2,000 |
| **Delayed reveal** | like Holdout, but the partner hides at first | 2,000 |
| **Mixed table** | five different players who make mistakes, with weak calls and partners who bluff | 4,000 |

The first four were looked at while the model was being developed. Only Mixed table is a true test: it was [written and frozen](docs/third-bot-protocol.md), along with the rule to decide on the release, before the app met it.

### How often it is right

How often the real partner was ranked first, seen by an opponent of the caller who entered their hand, while the called card was still hidden. Guessing at random gives 33%.

| After trick | Scoring | Rules | Holdout | Delayed reveal | Mixed table |
|---|--:|--:|--:|--:|--:|
| 1 | 46% | 45% | 46% | 42% | 44% |
| 2 | 56% | 53% | 50% | 50% | 49% |
| 3 | 61% | 59% | 58% | 57% | 55% |
| 4 | 63% | 65% | 62% | 65% | 58% |
| 5 | 68% | 70% | 66% | 73% | 62% |
| 6 | 68% | 72% | 69% | 77% | 67% |
| 7 | 76% | 76% | 72% | 76% | 72% |

### What changed in 1.1.0

Trumps cost more to give up, the more so the higher they are, and callers are expected to hold more trumps than chance would give them. The log loss measures how good the stated chances are: lower is better. This is the difference from 1.0.1 on the same games, averaged between somebody who only watches and a player who entered their hand, with its 95% interval.

| Bots | Log loss, 1.1.0 - 1.0.1 |
|---|--:|
| Scoring | -0.0004 [-0.0058, +0.0049] |
| Rules | -0.0211 [-0.0253, -0.0162] |
| Holdout | -0.0104 [-0.0149, -0.0066] |
| Delayed reveal | -0.0118 [-0.0159, -0.0077] |
| **Mixed table** | **-0.0220 [-0.0253, -0.0188]** |

- **No gain against Scoring bots.** There the app also overrates callers playing alone (5.60% on average, against 4.65% in 1.0.1 and 4.5% in truth) and is slightly worse at telling them apart (ROC AUC down by 0.013).
- **The auction of Mixed table happens to suit the new model.** Its callers hold 2.95 trumps on average and the model expects 2.90. This was not intended, and it explains little of the gain: without that part of the model the log loss would be higher by only 0.0033 for somebody who watches and 0.0034 for a player with a hand.

### Known limits

- **No games between people yet.** Real players may be easier or harder to read than these bots.
- **The first trick is a little worse.** Against Mixed table, 1.1.0 ranks the partner first 1.0 to 1.6 points less often than 1.0.1 after the first trick. It is ahead from the fourth on.
- **It is too cautious.** Against Mixed table, when it states 50-70% the truth is 4 to 8 points higher.
- **Callers who play alone are still hard to spot.** Against Mixed table they get 6.0% on average when they are alone and 4.5% when they are not.
- **It is slower.** On a PC, 1.1.0 took 24% longer than 1.0.1 for an estimate (14.8 ms instead of 12.0). In 1.2.0 the engine's own maths adds 29% on the Android emulator: the median is 35.2 ms and the 95th percentile 60.3 ms, with 5,000 deals per hypothesis.
- **Checked on one real phone.** Seven games recorded on 1.2.0 (`portable-1`), six of them trials: four complete and three of one or two tricks. They cover an observer, a player's own hand, the "Non ho..." option (also taken back), a blind first trick and a caller who plays alone.
  - **Replay:** 7 games out of 7 are exact on a PC, 187 steps in all. Probabilities and ESS match bit by bit, and N is the same.
  - **Times:** in the first game, with N always 5,000, the median estimate took 74.8 ms and the slowest 117.3 ms.
  - **When more deals are needed:** in one game (`154e6571`) N rose to 20,000. Those estimates took 169.6 ms in the median and 202.0 ms at most, the slowest of the seven games. The lowest ESS of that game was 201.
  - **Limits:** validated on a single phone model; no accuracy has been measured on real games yet.
- **Partners who open up over the game are not modelled.** One version of this idea (half of the partners start under cover, and 15% of those open up at each trick) stated better chances for its favourite, but had a slightly worse log loss. The protocol ruled out adopting it from that test, so it waits for real games.

## Development

Building needs JDK 21 and the Android SDK, with the packages listed in the [workflow](.github/workflows/build.yml).

| Command | What it does |
|---|---|
| `./gradlew :engine:test` | Tests the rules and the estimate |
| `./gradlew :app:testDebugUnitTest` | Tests the texts, the setup questions and the archive of the app |
| `./gradlew :engine:simulate` | Measures the accuracy over bot games, in about a minute |
| `./gradlew :engine:benchmark` | Measures the speed of the estimate |
| `./gradlew :engine:replayGames --args="files"` | Repeats the estimates of exported games, bit by bit |
| `./gradlew :app:assembleRelease` | Builds the APK |

- `engine` is plain Kotlin: rules, game state and estimate. The assumptions about how people play are in [`estimator.properties`](engine/src/main/resources/estimator.properties).
- `app` is the Compose interface.
- [`docs/game-format.md`](docs/game-format.md) describes the format of the games the app exports.
- [`docs/third-bot-protocol.md`](docs/third-bot-protocol.md) describes the last validation, fixed before running it.

To publish a new version, raise `appVersion` in [`app/build.gradle.kts`](app/build.gradle.kts) and push to `main`. The workflow signs the APK with a key that is not in the repository, using [`signing/sign.sh`](signing/sign.sh). An APK built elsewhere has another signature, so it cannot update a published one.
