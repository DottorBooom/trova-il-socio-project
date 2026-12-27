# Exported games: JSON, schema version 1

[Algorithm](algorithm.md) · [Architecture](architecture.md) · [Benchmarks](benchmarks.md) · [File format](game-format.md) · [Back to the README](../README.en.md)

[Seats](#seats) · [Fields](#fields) · [Steps are not a record of the screen](#steps-are-not-a-record-of-the-screen) · [Why a replay is exact](#why-a-replay-is-exact) · [Privacy](#privacy)

One file holds one game, with everything needed to repeat its estimates on a PC **to the last bit**. It is written and read by `GameExportCodec`. The files in [`engine/src/test/resources/replay`](../engine/src/test/resources/replay) are examples.

```sh
./gradlew :engine:replayGames --args="file.json archive.zip directory ..."
```

The app exports one game as `.json`, or its whole archive as a `.zip` of such files; the tool reads both. This decodes each game, computes its estimates again and compares probabilities, N and ESS bit by bit. It fails if a game with `canonicalSeats` is not repeated exactly.

## Seats

- **Seat 0, or `G1`, is whoever led the first trick.** The others follow clockwise, whatever the direction of play: `(seat - openingSeat + 5) % 5`.
- The app gives the engine the game in this form too, because the random numbers depend on the seats. That is why a replay can be exact without the file telling how seats map to the app's list of names.
- If a correction changes who led the first trick, the seats are counted from the right player and every estimate is computed again.

## Fields

| Field | Meaning |
|---|---|
| `schemaVersion` | 1 |
| `gameId`, `startedAtEpochSec`, `endedAtEpochSec` | random identifier of this game, and times; may be null |
| `appVersion`, `engineCommit` | the build that exported the game; a commit ending in `-dirty` had local changes. The history was rewritten after 1.2.0 without touching the files, so for games of that version use the tag `v1.2.0` |
| `engineMath` | version of the engine's own maths, now `portable-1`: see below |
| `engineConfig` | every setting in use, by its name in `estimator.properties` |
| `seed` | seed of the random generator |
| `canonicalSeats` | false for games started in version 1.1.0 or earlier: their estimates used other random numbers, so a replay differs by sampling noise |
| `hasCorrections` | something was undone, corrected or taken back; not known for undos made in version 1.1.0 or earlier |
| `isTest` | the user marked the game as a trial |
| `players` | always `G1` to `G5` |
| `rules`, `target` | rules of the table and points needed |
| `callerSeat` | who called |
| `calledRank`, `calledCard` | the card is null until the suit is declared, in a blind first trick |
| `blindTrick` | the first trick was played before the declaration |
| `userSeat`, `userHand` | null for an observer, and for a hand that was not entered |
| `userExcludesCalledCard` | the user said they do not have the called card, and that still stands |
| `userTookBackExclusion` | the user had said so, then answered that they had it; estimates are then computed without the exclusion |
| `steps` | one entry before the first card, then one after each card |
| `outcome` | `isComplete`, `isSolo`, `partnerSeat` and `source`: `called_card_played`; `declared_at_end`, by the user or because the card was in the hand they entered; or `unknown` |

Cards are a rank, `A 3 R C F 7 6 5 4 2`, and a suit, `D C S B`: `CS` is the cavallo di spade.

Each step has:

| Field | Meaning |
|---|---|
| `step`, `trick`, `seat`, `card` | position and play; step 0 has only `step` |
| `probabilities` | by seat, not rounded; the caller's is the chance of playing alone |
| `shown` | the same, as the app shows them |
| `samples` | N: deals sampled for the hypothesis that needed the most, after any doubling; null if nothing was sampled |
| `effectiveSamples` | ESS of the weakest hypothesis; null if nothing was sampled |
| `durationMs` | time taken by this estimate alone, the first time: reopening the app does not change it |

After a blind first trick, step 5 is the estimate that follows the declaration.

### Steps are not a record of the screen

`probabilities` and `shown` always come from replaying the game with what the user had told the app **by the end**: `userHand`, `userExcludesCalledCard` and `userTookBackExclusion`. When one of these answers changes during a game, every step is computed again, and what the screen showed before is not kept.

- **"Non ho..." after a blind first trick.** The user is at 0% from step 0, although the screen still counted them among the possible partners during that trick.
- **"Ce l'avevo io".** Every step is without the exclusion, although the screen had the user at 0% until then. The file does not say when the answer changed.
- **`userHand`** is entered before the first card, so it holds from the start.

**When measuring accuracy offline, leave out trick 1 of games with `blindTrick`.**

## Why a replay is exact

- Java lets each platform choose the last bit of `exp`, `log` and `pow`, and Android and a PC do choose differently. The engine has its own versions, made only of operations that are exactly defined (`PortableMath.kt`). So is its random generator, which gives the numbers of `SplittableRandom`.
- Results do not depend on the number of threads.
- `engineMath` names that maths. It must change with any change that can move one bit of a result. To repeat a game exactly, use an engine with the same `engineMath`, `engineConfig` and model. The tool does not demand an exact result when `engineMath` is another one.
- Numbers are written with all their digits.

`portable-1`:

| Function | Definition | Difference from `java.lang.StrictMath` |
|---|---|---|
| `exp`, `ln` | fdlibm (`e_exp.c`, `e_log.c`) | none, to the last bit |
| power, whole exponent | repeated multiplication | up to 6.7e-16 relative, 3.4e-16 absolute, for bases from 0 to 1 and exponents up to 8 |
| power, real exponent | `exp(y * ln(x))` | up to 5.2e-15 relative, for bases up to 10 and exponents from -5 to 5; not used with the current settings |
| random numbers | SplitMix64 | the same as `SplittableRandom` in Java 21 |

The examples were computed by the engine on Android and are repeated by the tests on a PC. A deliberate change to the model needs new ones, written by `WriteReplaySamples` on Android.

## Privacy

There are no names, no device identifiers or models, and nothing about how seats map to the app's list. One limit remains, and is accepted: `userSeat` is always the same person, and is needed to repeat estimates that use what only the user knew (`userHand`, `userExcludesCalledCard`). **If the table does not change places, the others can be followed from game to game by how many seats clockwise they are from the user.** Keep it in mind when sharing several games.
