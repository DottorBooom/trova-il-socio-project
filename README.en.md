[Italiano →](README.md)

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/banner-en-dark.svg">
    <img src="docs/assets/banner-en-light.svg" alt="Trova il socio: who is the secret partner? The odds, card by card." width="100%">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/DottorBooom/trova-il-socio-project/releases/latest"><img src="https://img.shields.io/github/v/release/DottorBooom/trova-il-socio-project?label=release&color=1F4A38" alt="Latest version"></a>
  <a href="https://github.com/DottorBooom/trova-il-socio-project/actions/workflows/build.yml"><img src="https://github.com/DottorBooom/trova-il-socio-project/actions/workflows/build.yml/badge.svg?branch=main" alt="CI status"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-B97D12" alt="MIT license"></a>
  <img src="https://img.shields.io/badge/Android-9%2B-2B6A38" alt="Android 9 or later">
  <img src="https://img.shields.io/badge/permissions-zero-2B6A38" alt="No permissions">
  <a href="docs/benchmarks.md#replay"><img src="https://img.shields.io/badge/replayGames-exact-234C86" alt="Games replay exactly, to the bit"></a>
</p>

<p align="center"><a href="#installation">Installation</a> · <a href="#how-to-use-it-at-the-table">How to use it</a> · <a href="#help-me-with-real-games">Real games</a> · <a href="#contributing-and-forking">Docs</a></p>

# Trova il socio

**The Android app for *briscola chiamata*, five-player Briscola, that works out who the secret partner is.**

## What it is, in 30 seconds

One player calls a card, whoever holds it is their partner, and nobody else knows. You tap the cards as they are played, and after each one the app tells you **how likely every player is to be the partner**.

It uses a Bayesian estimate: it imagines thousands of deals that fit the cards seen, and gives more weight to those in which the plays would have made sense. Then it explains **why** a percentage went up or down.

- **It helps you think.** It only sees what you see, and you decide how much to trust it.
- **It is not a cheat.** No camera and no looking at other hands: you enter the information yourself. Use it only if the table agrees.
- **Everything stays on the phone.** It works offline, with no account, no server and no permissions.

**How good is it?** So far it has only been measured against simulated players. After the fourth trick, with your hand entered and the called card still hidden, it ranks the real partner first between 58% and 65% of the time; guessing at random would give 33%. With real people we do not know yet: [we need games](#help-me-with-real-games).

## Preview

<p align="center">
  <img src="docs/assets/demo.gif" width="320" alt="The ace of coins is played, the percentages change, then the Why tab and the Archive are opened">
  <br>
  <sub>Paolo puts an ace on the caller's trick: from 35% to 73%. Then "Why" (Perché) and the Archive (Archivio). The recording is in Italian; the app speaks English too.</sub>
</p>

<table align="center">
  <tr>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/en/01-call.png"><img src="docs/assets/screenshots/en/01-call.png" width="180" alt="The call, and the globe to change language"></a><br><sub>The call, and the globe to change language</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/en/02-table.png"><img src="docs/assets/screenshots/en/02-table.png" width="180" alt="The odds after each card"></a><br><sub>The odds after each card</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/en/03-called-card.png"><img src="docs/assets/screenshots/en/03-called-card.png" width="180" alt="I don't have the called card"></a><br><sub>"I don't have the called card"</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/en/04-why.png"><img src="docs/assets/screenshots/en/04-why.png" width="180" alt="Why: what made the difference"></a><br><sub>"Why": what made the difference</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/en/05-archive.png"><img src="docs/assets/screenshots/en/05-archive.png" width="180" alt="The archive, to share or save"></a><br><sub>The archive, to share or save</sub></td>
  </tr>
</table>

## How to use it at the table

1. **Enter the names and the call.** Names go in the order you are sitting, clockwise. Then who you are, who called, which card, and who leads. If you also enter your eight cards, the estimate gets much better.
2. **Tap the cards as they are played.** The app knows whose turn it is and updates the percentages. If you make a mistake use **Undo**, or tap a card on the table to correct who played it.
3. **You don't have the called card?** If you did not enter your hand, you can tell the app with **I don't have…**: it rules you out as the partner, and stays between you and the app. With a blind first trick it asks once the suit has been declared.
4. **Tap Why** to see which plays mattered most for each player.
5. **Tap New to finish.** If the called card never came out, the app asks who the partner was. The game goes to the **Archive**, which keeps the last 200.

**Rules** holds what changes from table to table: direction of play, points above 61 and the blind first trick.

## Installation

1. On your phone, **[download the APK](https://github.com/DottorBooom/trova-il-socio-project/releases/latest/download/trova-il-socio-latest.apk)**, or pick it from the [page of the latest version](https://github.com/DottorBooom/trova-il-socio-project/releases/latest).
2. Open the file. The first time, Android asks you to let the browser **install unknown apps**: allow it and go back.
3. Tap **Install**. If Play Protect warns that it does not know the developer, choose to install anyway.

It needs Android 9 or later. The app **asks for no permissions**.

- **Samsung:** if *Auto Blocker* prevents the installation, turn it off in *Settings > Security and privacy*, install the app, and turn it back on.
- **Updates:** install the new version over the old one, without uninstalling. The game in progress and the archive are kept.
- **Changing phone:** first export the archive with **Archive → Save all**. It holds the names of the players, so it is left out of Android's backups and transfer on purpose.

<details>
<summary>Check the downloaded file (optional)</summary>

Download [`trova-il-socio-latest.apk.sha256`](https://github.com/DottorBooom/trova-il-socio-project/releases/latest/download/trova-il-socio-latest.apk.sha256) to the same folder too, then:

```sh
sha256sum -c trova-il-socio-latest.apk.sha256
```

On Windows, in PowerShell, compare the code by hand with `Get-FileHash trova-il-socio-latest.apk`.

</details>

## Latest version

**`v1.3.0`**

- **Italian and English.** It follows the language of the phone, and the globe at the top right changes it, even in the middle of a game.

From the 1.2 versions:

- **"I don't have the called card",** also after a blind first trick.
- **A clearer "Why":** it separates the effect of having one card fewer from that of the card chosen.
- **An archive** of the last 200 games, to export as JSON or `.zip` without names.
- **Verifiable maths:** an exported game is repeated on a PC with exactly the same numbers (`diff = 0`).

## Help me with real games

The app has played thousands of games against bots, but **its accuracy with real people has never been measured**. Your games are needed, in this order:

1. **to measure** how good it really is, and to tune today's probabilistic model;
2. **only with enough clean games,** possibly together with simulations, to experiment with machine learning models or neural networks.

### How to send them

1. Play with the app, keep **Test game** off, and at the end say who the partner was, if you know.
2. Open the **Archive**. **Share all** sends a `.zip` with all the games; tapping one lets you share its JSON file.
3. Send the file to **`dademarti999@gmail.com`** with the subject **`[Dataset] Briscola a 5`**.

> By sending the file you agree to the anonymous use of the dataset for research and to improve the model (CC0).

### What is in the file

- **No names and no device ID.** The players are `G1`-`G5`, and `G1` is whoever leads the first trick. There are the cards, the rules, the estimates and the time of the game.
- **One limit to know about.** The file says which seat was yours (`userSeat`). If the table never changes places, the others can be recognised from game to game by how far clockwise they are from you: not who they are, but that they are the same people.
- **Your email** shows your address to whoever receives it, but it does not go into the dataset.

### Supported rules

Five-player Briscola with 40 cards, 8 each; the rank is called first and then the suit, and callers may call a card of their own. The file records these variants:

| Field in `rules` | What it says |
|---|---|
| `direction` | play goes counterclockwise or clockwise |
| `raiseOnlyOnTwo` | going above 61 only when calling the 2 |
| `blindFirstTrick` | blind first trick: never, with the 2 from a given target, always |
| `blindMinTarget` | from how many points, with the 2 |
| `trumpCountsInBlindTrick` | whether trumps count in the blind trick too |

Does your table play another way? [Tell me in an issue](https://github.com/DottorBooom/trova-il-socio-project/issues/new?template=model_or_rules.yml).

### How they are used

Duplicates are removed by `gameId`. Test games (`isTest: true`) are discarded, and those with corrections (`hasCorrections: true`) are kept apart. Every file is checked with `replayGames`. All the fields are described in the [file format](docs/game-format.md).

## Contributing and forking

The technical documents are in English:

| Document | What it explains |
|---|---|
| [Algorithm](docs/algorithm.md) | the probabilistic model, the sampling, the settings and ideas for machine learning |
| [Architecture](docs/architecture.md) | the modules, the design choices, how to fork the app or try another model |
| [Benchmarks](docs/benchmarks.md) | times on PC, emulator and phone, accuracy against bots |
| [Game format](docs/game-format.md) | the JSON format of exported games |
| [Contributing](CONTRIBUTING.md) | how to build, test and propose changes |

Found a mistake, or have something to propose? [Open an issue](https://github.com/DottorBooom/trova-il-socio-project/issues/new/choose), in Italian or English.

The code is released under the [MIT](LICENSE) license.
