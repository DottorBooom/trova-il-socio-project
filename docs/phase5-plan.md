# Phase 5: real games and clearer explanations

The aim is to collect real games and to explain the estimates better. The model does not change: `estimator.properties` and `PlayPolicy.kt` stay as they are in `eaec287`, and no parameter is tuned on real games until that is decided separately.

| Step | Content | Status |
|---|---|---|
| **A** | "I don't have the called card", causes in the "Perché" tab, cost of the estimate on screen | done, not released |
| **B** | JSON v1: schema, writing, reading, replay on a PC | to be approved |
| **C** | Archive of the games played, export, question about the partner; release `1.2.0` | to be approved |

The app keeps asking for no permissions and gains no libraries.

## Step A

### "I don't have the called card"

- It is asked in the last setup screen, once the called card is known, to users who did not enter their hand. It is off for every new game, and a different called card or a different user clears it.
- It is **private**. The public estimate, the one the other players are judged against, ignores it; a test checks that every public estimate is the same with the option on and off.
- For a user who is the caller it means "I am not alone", and the note under it says so.
- It is not asked before a blind first trick, when the suit is still unknown.
- A hand entered later wins over the answer. If that hand has the called card, the setup screen says so.
- During the game, a move that would give the user the called card is refused and the app asks which of the two was wrong: the answer or the move. This covers a card played, a correction, the declaration of the suit, and the called card being the last one left with only the user still to play.

### Causes in the "Perché" tab

- Each change is split into two parts: the player has one card less in which the called one may hide, and what the choice of the card suggests.
- In a blind trick, the fifth card and the declaration of the suit are one step for the estimate. The change is put down to the declaration.
- After the called card is played, the play that settled the matter comes first, marked "(certo)", followed by the earlier hints.

### Cost of the estimate

At the bottom of "Perché": time taken by the last estimate, deals sampled for the hypothesis that needed the most (N), and effective sample size of the weakest one (ESS). Each estimate is timed on its own, so reopening a game does not add up the times of several cards.

## Step B: JSON v1

Pure Kotlin in `:engine`, no Android and no libraries (`GameExport.kt`, `ReplayGames.kt` for the PC).

### What a file holds

| Group | Fields |
|---|---|
| File | `schemaVersion`, `gameId` (random, for this game only), `startedAtEpochSec`, `endedAtEpochSec` |
| Version | `appVersion`, `engineCommit`, `config` (every setting in use, including the user's own chance of a caller playing alone), `seed` of the random generator |
| Table | `rules`, `callerSeat`, `openerSeat`, `userSeat`, `userHand`, `userRuledOutCalledCard`, `calledCard`, `target`, `blindTrick` |
| Plays | `trick`, `seat`, `card`, after undos and corrections |
| Estimates | after each play: `probabilities` as shown and as unrounded doubles, `samples` (final N, after any doubling), `effectiveSamples`, `durationMs` |
| Outcome | `partnerSeat`, `isSolo`, `source`: `CALLED_CARD`, `DECLARED` by the user at the end, or `UNKNOWN`; `isComplete` |
| Quality | `undoCount`, `correctionCount`, `isTrial` |

### Privacy

- **No names.** Players are `G1` to `G5`, by position at the table in that game alone. No alias lasts from one game to the next, so the seats of the app's own list, which tends to stay the same, must not be exported as they are: `G1` is the player who opens, and the others follow clockwise.
- **Nothing about the device:** no identifier and no model.
- A test looks for every name entered in the exported text.

### To settle before writing it

Renumbering the seats changes which random numbers go to which player. Replaying an exported game therefore gives the same estimates every time, but they differ from those of the phone by sampling noise. Comparing them within that noise is proposed. The accuracy on the phone is measured on the exported doubles, so it is not affected.

### Tests

- Write, read and compare simulated games: with a hand, without, as an observer, blind, interrupted, corrected.
- Clear errors for repeated cards, impossible turns, unknown schema versions and truncated files.
- Replaying a file twice gives the same numbers; against the exported ones, only the sampling noise.

## Step C: archive and export

- Every game is kept in the private storage of the app. A game closed with "Nuova" **before its first trick is complete is not kept**.
- Games with undos or corrections are flagged by the app; the user can mark a game as a trial. Both can be left out of an analysis.
- **At most 200 games**, the oldest making room for the newest. Games can be deleted one by one or all together.
- If a game is closed before the partner is known, the app asks who it was; "I don't know" is an answer.
- Export of one game or of all of them, through the system's share sheet or file picker. The app sends nothing by itself.
- The archive holds names, so it must not leave the phone by itself. The app already opts out of cloud backups; transfers to a new phone, which Android 12 and later handle separately, need a rule of their own.
- Games saved by earlier versions must still open.

## Using real games

- The first measure is the current engine as it is, with the metrics used for the bots.
- Phase 0 and the hidden Markov model of partners who open up (0.50/0.15) are compared only by replaying games on a PC.
- Games used to tune anything cannot also validate it.
- With 100 games the uncertainty on the log loss is about ±0.02, as large as the whole advantage of 1.1.0 on the third held-out bot. The first few dozen can show gross errors and real timings, not choose between two models.
