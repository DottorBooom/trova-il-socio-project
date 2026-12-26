# Trova il socio

An Android app for *briscola chiamata*, the five-player version of the Italian card game Briscola. Tap each card as it is played and the app estimates how likely every player is to be the caller's secret partner.

The app is in Italian, works offline and needs no permissions or account.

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
3. Enter the caller, the called card, the target and who leads.
4. Tap each card as it is played. The app knows whose turn it is; tap a card on the table to correct who played it, or **Annulla** to undo.

The other tabs show the past tricks, the cards and points still out, and why the estimate moved. **Regole** holds the rules that vary from table to table, such as the blind first trick.

## How good the estimate is

For each possible partner, the app samples thousands of deals that fit the cards seen so far, and weighs each one by how plausible the plays would have been.

This is how often the real partner was ranked first in 1,000 simulated games for each kind of bot, seen by an opponent of the caller who entered their hand, while the called card was still hidden. Guessing at random gives 33%.

| After trick | Bots similar to the model | Bots following simple rules |
|---|---|---|
| 1 | 45% | 42% |
| 2 | 52% | 50% |
| 3 | 58% | 53% |
| 4 | 62% | 57% |
| 5 | 65% | 67% |
| 6 | 70% | 70% |
| 7 | 77% | 74% |

Real players may be easier or harder to read than these bots. The app is also practically unable to tell when the caller has called a card of their own and plays alone.

## Development

Building needs JDK 21 and the Android SDK, with the packages listed in the [workflow](.github/workflows/build.yml).

| Command | What it does |
|---|---|
| `./gradlew :engine:test` | Tests the rules and the estimate |
| `./gradlew :engine:simulate` | Measures the accuracy over bot games, in about a minute |
| `./gradlew :engine:benchmark` | Measures the speed of the estimate |
| `./gradlew :app:assembleRelease` | Builds the APK |

- `engine` is plain Kotlin: rules, game state and estimate. The assumptions about how people play are in [`estimator.properties`](engine/src/main/resources/estimator.properties).
- `app` is the Compose interface.

To publish a new version, raise `appVersion` in [`app/build.gradle.kts`](app/build.gradle.kts) and push to `main`. The APK is signed with the key in `app/debug.keystore`, which lets it update earlier versions. Anyone with that key can sign an update, so replace it before making this repository public.
