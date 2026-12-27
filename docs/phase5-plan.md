# Phase 5: real games and clearer explanations

The aim is to collect real games and to explain the estimates better. The model does not change: `estimator.properties` and the scores in `PlayPolicy.kt` stay as they are in `eaec287`, and no parameter is tuned on real games until that is decided separately.

| Step | Content | Status |
|---|---|---|
| **A** | "I don't have the called card", causes in the "Perché" tab, cost of the estimate on screen | released in 1.2.0 |
| **B** | JSON v1: schema, writing, reading, exact replay on a PC | released in 1.2.0 |
| **C** | Archive of the games played, export, question about the partner | released in 1.2.0 |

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

The format is described in [`game-format.md`](game-format.md). It is written and read by plain Kotlin in `:engine`, with no libraries.

- Seats are counted from whoever led the first trick, both in the file and in the estimate itself, so a PC repeats the estimates of the phone **to the last bit**. Tests check it on games computed on Android: with a hand, as an observer, without the called card, blind, with a caller alone, corrected and interrupted.
- That also needed the engine's own `exp`, `ln`, powers and random generator. They move the probabilities of 1.1.0 by less than 1e-14.
- Games already in progress keep the old seats and are marked, since their replay can differ by sampling noise.

## Step C: archive and export

- **Archive.** A game that is closed is kept in the private storage of the app, unless its first trick was not complete. At most 200 games: the oldest make room for the newest. They can be deleted one by one or all together.
- **Flags.** `hasCorrections` is set by undos, corrections and by taking back "I don't have it"; `isTest` by the user, before the game or later from the archive.
- **Outcome.** If a game is closed before the called card is played, the app asks who the partner was; the question can be skipped, and the answer changed later. It only offers players who can still have the card. Nothing is asked if the card is in the hand the user entered.
- **Blind first trick.** Once the suit is declared, a user without a hand is asked whether they lack the called card, with the same rules as in step A. Undoing the declaration clears the answer.
- **Export.** One game as JSON or the whole archive as a zip, through the system's share sheet or file picker. No permission is needed and the app sends nothing by itself.
- **Names** stay on the phone, and the archive is left out of cloud backups and of transfers to a new phone: export it first to keep it.
- Games in progress saved by version 1.1.0 still open, and are archived with `canonicalSeats` false.

## Using real games

- The first game exported from a real phone is replayed on a PC, to check that it is exact there too and to read the real times.
- The first measure is the current engine as it is, with the metrics used for the bots.
- Phase 0 and the hidden Markov model of partners who open up (0.50/0.15) are compared only by replaying games on a PC.
- Games used to tune anything cannot also validate it.
- With 100 games the uncertainty on the log loss is about ±0.02, as large as the whole advantage of 1.1.0 on the third held-out bot. The first few dozen can show gross errors and real timings, not choose between two models.
