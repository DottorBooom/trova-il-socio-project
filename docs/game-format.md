# Exported games: JSON, schema version 1

One file holds one game, with everything needed to repeat its estimates on a PC **to the last bit**. It is written and read by `GameExportCodec`. The files in [`engine/src/test/resources/replay`](../engine/src/test/resources/replay) are examples.

```sh
./gradlew :engine:replayGames --args="file.json directory ..."
```

This decodes each game, computes its estimates again and compares probabilities, N and ESS bit by bit. It fails if a game with `canonicalSeats` is not repeated exactly.

## Seats

- **Seat 0, or `G1`, is whoever led the first trick.** The others follow clockwise, whatever the direction of play: `(seat - openingSeat + 5) % 5`.
- The app gives the engine the game in this form too, because the random numbers depend on the seats. That is why a replay can be exact without the file telling how seats map to the app's list of names.
- If a correction changes who led the first trick, the seats are counted from the right player and every estimate is computed again.

## Fields

| Field | Meaning |
|---|---|
| `schemaVersion` | 1 |
| `gameId`, `startedAtEpochSec`, `endedAtEpochSec` | random identifier of this game, and times; may be null |
| `appVersion`, `engineCommit` | what computed the estimates |
| `engineConfig` | every setting in use, by its name in `estimator.properties` |
| `seed` | seed of the random generator |
| `canonicalSeats` | false for games started in version 1.1.0 or earlier: their estimates used other random numbers, so a replay differs by sampling noise |
| `hasCorrections` | something was undone or corrected; not known for undos made in version 1.1.0 or earlier |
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
| `outcome` | `isComplete`, `isSolo`, `partnerSeat` and `source`: `called_card_played`, `declared_at_end` or `unknown` |

Cards are a rank, `A 3 R C F 7 6 5 4 2`, and a suit, `D C S B`: `CS` is the cavallo di spade.

Each step has:

| Field | Meaning |
|---|---|
| `step`, `trick`, `seat`, `card` | position and play; step 0 has only `step` |
| `probabilities` | by seat, not rounded; the caller's is the chance of playing alone |
| `shown` | the same, as the app shows them |
| `samples` | N: deals sampled for the hypothesis that needed the most, after any doubling; null if nothing was sampled |
| `effectiveSamples` | ESS of the weakest hypothesis; null if nothing was sampled |
| `durationMs` | time taken by this estimate alone |

After a blind first trick, step 5 is the estimate that follows the declaration.

## Why a replay is exact

- Java lets each platform choose the last bit of `exp`, `log` and `pow`, and Android and a PC do choose differently. The engine has its own versions, made only of operations that are exactly defined (`PortableMath.kt`). So is its random generator, which gives the numbers of `SplittableRandom`.
- Results do not depend on the number of threads.
- Numbers are written with all their digits.

The examples were computed by the engine on Android and are repeated by the tests on a PC. A deliberate change to the model needs new ones, written by `WriteReplaySamples` on Android.

## Privacy

There are no names, no device identifiers or models, and nothing about how seats map to the app's list. One limit remains: `userSeat` is always the same person. If the same people always sit in the same places, the others can be followed from game to game by their distance from the user. Only files without `userSeat` would avoid that.
