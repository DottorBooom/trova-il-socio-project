# Benchmarks

[Algorithm](algorithm.md) · [Architecture](architecture.md) · [Benchmarks](benchmarks.md) · [File format](game-format.md) · [Back to the README](../README.en.md)

Every number here was measured, and says where. **Times on a PC, on the emulator and on a real phone are never mixed:** they come from different machines, games and versions, so they cannot be compared across tables.

- [Versions](#versions)
- [Speed](#speed)
- [Replay](#replay)
- [Precision of `portable-1`](#precision-of-portable-1)
- [Accuracy against bots](#accuracy-against-bots)
- [What has not been measured](#what-has-not-been-measured)

## Versions

| Version | Tag | Date | Engine |
|---|---|---|---|
| 1.0.0 | `v1.0.0` | 2026-12-26 | first model; standard maths |
| 1.0.1 | `v1.0.1` | 2026-12-26 | the same; cards shown in another order |
| 1.1.0 | `v1.1.0` | 2026-12-27 | dearer trumps, and callers expected to hold more of them |
| 1.2.0 | `v1.2.0` | 2026-12-27 | model of 1.1.0; canonical seats and `portable-1` maths; archive and export |
| 1.2.1 | `v1.2.1` | 2026-12-27 | same engine; new signing key |
| 1.3.0 | `v1.3.0` | 2026-12-27 | same engine; app in Italian and English |

From 1.2.0 on, `estimator.properties` and the calculations are the same. Times of 1.2.0 should therefore hold for later versions, but **each table names the version that was really timed.**

## Speed

Time of one estimate, that is, from a card to the new percentages. "N" is the number of deals for the hypothesis that needed the most: see [Sampling](algorithm.md#sampling).

### PC

Desktop with 16 hardware threads, Linux, JDK 21.

**Current engine,** `portable-1`, code of 1.3.0. 2026-12-27, `./gradlew :engine:benchmark`: four random games seen by a player with a hand, two rounds after one of warm-up. The command ran twice, and these are the figures of the slower run.

| N | Estimates | Median | 95th percentile | Max |
|--:|--:|--:|--:|--:|
| 5,000 | 298 | 15.3 ms | 20.9 ms | 23.7 ms |

The lowest ESS was 965. Two runs with different seeds differ by 0.3 percentage points on average, and by 1.5 at most.

**1.0.1 and 1.1.0,** standard maths. 2026-12-27, 40 games of the [Mixed table bots](third-bot-protocol.md), 5,000 deals for the shown estimate and 1,000 for the public one. These are **means**, not medians, on other games: do not compare them with the table above.

| Version | Mean |
|---|--:|
| 1.0.1 | 12.0 ms |
| 1.1.0 | 14.8 ms (+24%) |

### Android emulator

Android 15, x86-64, on the PC above. 2026-12-27, engine released in 1.2.0: the 13 games in [`engine/src/test/resources/replay`](../engine/src/test/resources/replay), three rounds each, to see what the engine's own maths costs.

| Maths | N | Estimates | Median | 95th percentile | Max |
|---|--:|--:|--:|--:|--:|
| standard | 5,000 | 723 | 27.2 ms | 48.1 ms | 72.7 ms |
| `portable-1` | 5,000 | 723 | 35.2 ms (+29%) | 60.3 ms | 80.6 ms |

### Real phone

One phone, version 1.2.0, `portable-1`: seven games played by the author and exported from the app, 2026-12-27. They have 187 steps, of which 152 needed sampling. The files are not published.

| N | Estimates | Median | 95th percentile | Max | Lowest ESS |
|--:|--:|--:|--:|--:|--:|
| 5,000 | 136 | 53.6 ms | 90.7 ms | 117.3 ms | 216 |
| 10,000 | 11 | 143.3 ms | - | 162.7 ms | 201 |
| 20,000 | 5 | 169.6 ms | - | 202.0 ms | 207 |

With so few estimates a 95th percentile would say little, so it is left out for the last two rows. Game by game:

| Game | Steps | Sampled | N | Median | Max | Lowest ESS |
|---|--:|--:|---|--:|--:|--:|
| Observer | 41 | 36 | 5,000 | 74.8 ms | 117.3 ms | 1,780 |
| Own hand, caller alone | 41 | 38 | 5,000 | 55.4 ms | 82.3 ms | 2,331 |
| Blind first trick, "I don't have it" | 41 | 33 | 5,000 | 53.2 ms | 83.5 ms | 1,518 |
| "I don't have it", then taken back | 41 | 31 | 5,000 to 20,000 | 101.5 ms | 202.0 ms | 201 |
| Two tricks, blind, caller alone | 11 | 5 | 5,000 | 26.3 ms | 35.9 ms | 1,119 |
| One trick, "I don't have it" | 6 | 5 | 5,000 | 25.8 ms | 40.1 ms | 1,619 |
| One trick, own hand, caller alone | 6 | 4 | 5,000 | 28.1 ms | 41.7 ms | 4,863 |

Six of the seven were trials, played to cover different situations. They say nothing about accuracy. Version 1.3.0 has not been timed on a phone.

## Replay

`./gradlew :engine:replayGames` repeats exported games on a PC and compares probabilities, N and ESS bit by bit.

| Games | Computed on | Exact | Largest difference |
|---|---|--:|--:|
| 13 test games, repeated by the tests at each push | emulator | 13 of 13 | 0 |
| 7 games of version 1.2.0, 187 steps | one real phone | 7 of 7 | 0 |

## Precision of `portable-1`

Compared with `java.lang.StrictMath`, which Java defines to the last bit. `PortableMathTest` repeats the comparison.

| Function | Cases | Largest difference |
|---|--:|---|
| `exp` | 2,000,000 random, plus special values | none, to the last bit |
| `ln` | 2,000,000 random, plus special values | none, to the last bit |
| power, whole exponent 0 to 8, base 0 to 1 | 1,000,000 | 6.7e-16 relative, 3.4e-16 absolute |
| power, real exponent -5 to 5, base up to 10 | 1,000,000 | 5.2e-15 relative; not used with the current settings |

`exp` and `ln` are the fdlibm algorithms, as in `StrictMath`. Powers are computed in another way, repeated multiplication and `exp(y * ln(x))`, so they are close but not the same. This does not affect a replay: phone and PC run the same code. Moving to `portable-1` changed the probabilities of 1.1.0 by less than 1e-14.

## Accuracy against bots

Measured on 2026-12-27 with the model of **1.1.0**, the same in later versions. **Nothing here is about real people.**

| Bots | How they play | Games |
|---|---|--:|
| **Scoring** | with a model similar to the app's | 2,000 |
| **Rules** | by simple rules of thumb | 2,000 |
| **Holdout** | by other rules, counting the cards gone | 2,000 |
| **Delayed reveal** | like Holdout, but the partner hides at first | 2,000 |
| **Mixed table** | five different players who make mistakes, with weak calls and partners who bluff | 4,000 |

The first four were looked at while the model was being developed. Only Mixed table is a true test: the bot and the rule to decide on the release were [written and frozen](third-bot-protocol.md) before the engine met it.

### How often the first guess is right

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

### 1.1.0 against 1.0.1

The log loss measures how good the stated chances are: lower is better. This is the difference on the same games, averaged between somebody who only watches and a player who entered their hand, with its 95% interval.

| Bots | Log loss, 1.1.0 - 1.0.1 |
|---|--:|
| Scoring | -0.0004 [-0.0058, +0.0049] |
| Rules | -0.0211 [-0.0253, -0.0162] |
| Holdout | -0.0104 [-0.0149, -0.0066] |
| Delayed reveal | -0.0118 [-0.0159, -0.0077] |
| **Mixed table** | **-0.0220 [-0.0253, -0.0188]** |

- **No gain against Scoring bots.** There the app also overrates callers playing alone (5.60% on average, against 4.65% in 1.0.1 and 4.5% in truth) and is slightly worse at telling them apart (ROC AUC down by 0.013).
- **The auction of Mixed table happens to suit the new model.** Its callers hold 2.95 trumps on average and the model expects 2.90. This was not intended, and it explains little of the gain: without that part of the model the log loss would be higher by only 0.0033 for somebody who watches and 0.0034 for a player with a hand.

### Known weaknesses

- **The first trick is a little worse.** Against Mixed table, 1.1.0 ranks the partner first 1.0 to 1.6 points less often than 1.0.1 after the first trick. It is ahead from the fourth on.
- **It is too cautious.** Against Mixed table, when it states 50-70% the truth is 4 to 8 points higher.
- **Callers who play alone are hard to spot.** Against Mixed table they get 6.0% on average when they are alone and 4.5% when they are not.
- **Partners who open up over the game are not modelled.** One version of this idea (half of the partners start under cover, and 15% of those open up at each trick) stated better chances for its favourite, but had a slightly worse log loss. The protocol ruled out adopting it from that test, so it waits for real games.

## What has not been measured

- Accuracy on games between people.
- Speed on more than one phone model.
- Speed of 1.3.0 on a phone or on the emulator.
- Battery use.
