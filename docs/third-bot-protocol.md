# Third held-out bot: design and validation protocol

This document and the bot it describes (`MixedTableBot.kt`, `BotKind.MIXED_TABLE`) were committed **before** the estimator met the bot. Nothing here may change after the first run.

**Question:** is the current engine better than the one released in 1.0.1, against a table that neither has ever seen?

| Version | Engine source |
|---|---|
| **Phase 0** (released in 1.0.1) | commit `fb5138d` |
| **Current** | commit `eaec287`, identical to the one in the commit that adds this file |

## 1. The bot

The bot uses no scores. On every turn it draws an intention (take the trick, give points, discard) from the fixed chances below, then picks the card that serves it. It sees only its own hand, its role and what is public. The chances were chosen by hand: there are no records of real games to derive them from.

### 1.1 Auction

The type of call is drawn first, then hands are dealt until somebody has one that fits.

| Type | Share | Caller's hand in the called suit | Alone |
|---|--:|---|--:|
| **Strong** | 55% | 4 trumps or more, or 3 with the ace or the three | 8% |
| **Short** | 35% | 2 or 3 trumps and at least 2 aces or threes of other suits, when not strong | 2% |
| **Gamble** | 10% | 0 or 1 trump and at least 1 ace or three of another suit | never |

- **Who calls:** among the hands that fit, the highest (trumps + aces and threes of trumps + 0.5 for each ace or three of another suit + a random number from 0 to 2). For a gamble, any of them.
- **Alone:** 0.55 × 8% + 0.35 × 2% = 5.1% of all games.
- **Called card:** the highest missing one, going down one step at a time with a chance of 50% (strong), 25% (short) or 10% (gamble) for each step. A caller who is alone does the same among their own cards.
- **Target and blind first trick:** the target is 61 unless the two is called. When it is, the target is 61, 65, 70 or 75, each with the same chance. From 70 up the first trick is blind, as in the app's rules: about 0.5-0.7% of games.
- **Balanced cohort:** games with the caller alone, and as many with a partner, from the same auction. The types keep the shares they naturally have in each group.

**Known coincidence.** Callers with a partner hold 2.95 trumps on average, while the prior on the caller's hand (`prior.callerSuitTilt`) expects 2.90. The shares were chosen before counting, and not changed after. By type the averages are 3.8, 2.3 and 0.8, so the prior is wrong for each of them. The results must be shown by type.

### 1.2 Players

Every seat draws a profile of its own.

| Profile | Share | Remembers | Suspects | Slips |
|---|--:|---|---|--:|
| **Careful** | 30% | every card | from all the tricks | 3% |
| **Average** | 45% | trumps, aces and threes | from the last 3 tricks | 8% |
| **Careless** | 25% | only the current trick | nobody, until the called card is shown | 15% |

- **Suspected partner:** a player who, under a caller's winning card, gave 10 points or more. Not if they took from the caller a trick with 5 points or more.
- **Grit:** every seat multiplies its chances to take a trick by a number from 0.7 to 1.3.
- **Slips:** 4 times out of 5 one of the three cards least missed, otherwise any card.

### 1.3 Playing

**Taking a trick from an opponent.** The cheapest card that takes it is played with this chance, at most 95%:

| Cheapest card | 0-1 points on the table | 2-9 | 10 or more |
|---|--:|--:|--:|
| Not a trump | 35% | 70% | 90% |
| Trump: 2, 4, 5, 6, 7 | 8% | 50% | 95% |
| Trump: jack, knight, king | 3% | 18% | 80% |
| Trump: ace, three | 1% | 6% | 50% |

The chance is multiplied by grit and by:

- 3 for the last player, who is sure to take it;
- 0.3 for an ace or a three that is not a trump, unless last;
- 1.5 for trumps, in the last three tricks;
- the rhythm of the caller (1.5).

The last player takes with an ace or a three that is not a trump 95% of the times, whatever the multipliers.

**Giving points to a friend.** If nothing can beat the winning card, as far as the player remembers: the card worth most 80% of the times. Otherwise: a figure 35%, an ace or a three 10%. If not, a discard.

**Discarding.** The kind of card least missed: no points, figures, low trumps, aces and threes, trump figures, ace and three of trumps. The lowest one of that kind 75% of the times.

**Leading.** 60% the lowest card without points of the longest suit, 25% any card without points, 15% a figure. An open partner leads a figure half of the times if the caller is one of the last two to play.

**Blind first trick.** Everybody but the caller plays as a defender, without trumps.

### 1.4 Partner

| Style, drawn for every game | Share | |
|---|--:|---|
| **Open** | 30% | always helps the caller |
| **Pretends** | 45% | under cover up to the 4th, 5th or 6th trick, then open |
| **Opportunist** | 25% | on every play, half of the times open and half under cover |

Under cover, when following:

- **Below 10 points on the table:** 45% exactly as a defender, so the partner may take small tricks from the caller; 35% any card without points or figure; 20% a figure for the caller, if winning.
- **From 10 points up:** half of the times openly, half any card without points or figure.

After the called card is shown nobody pretends any more.

**Holding back the called card.** In tricks 1-5, whenever the choice of a partner, of any style, falls on the called card, it is actually played with a chance of 40%. Otherwise the whole choice is made again as if that card were not in the hand. It is not a multiplier on the chance to take, and it does not apply from trick 6, with one card left, or to a caller who is alone.

### 1.5 Caller

| Rhythm, half of the games each | Leads a trump in tricks 1-4, with 2 or more | Taking with trumps, tricks 1-5 | From trick 6 |
|---|--:|--:|--:|
| **Cashes** | 90% | × 3 | × 1 |
| **Holds** | 5% | × 0.5 | × 1.5 |

The trump led is a random one, not the ace or the three if there are others. Callers with a partner treat everybody as an opponent, except who they suspect. Callers who are alone treat everybody as an opponent; one in four poses as if they had a partner.

### 1.6 Checks passed before freezing

They only involve bots, on seeds from 39,000,000 (`MixedTableTest`). The estimator was never run on this bot.

| Check | Threshold | Result |
|---|---|--:|
| Complete, legal, repeatable games | all | all |
| Shares of the auction, over 10,000 deals | within 1.5 points | 55.0 / 35.0 / 10.0%, alone 5.10% |
| Trumps of a strong caller in the first 3 tricks | cashes ≥ 1.5, holds ≤ 1.0 | 1.60 and 0.57 |
| Partners who pretend take tricks below 10 points from the caller, when they can | 10-40% | 20.5% |
| Better than a random player in the same seat, over 16,000 games | 95% interval above 0 | caller +6.7 ± 0.3, partner +9.5 ± 0.4, defender +0.7 ± 0.3 points |

The first draft failed two of them: callers who cash played 1.09 trumps, and defenders did 0.8 points worse than a random player. To pass, these were changed: the chances to spend trumps, the multipliers for the last player and for aces and threes, the points given to presumed friends (halved in the draft) and the two values of callers who cash. The margin of defenders stays small because it is small for anyone at this table: the defenders of `HOLDOUT` and `RULES`, seated here, gained 1.0 and 1.1 points.

## 2. The decision

### 2.1 Games

| Cohort | Games | First seed |
|---|--:|--:|
| Natural | 4,000 | 30,000,000 |
| Caller alone | 600 | 31,000,000 |
| With a partner | 600 | 32,000,000 |

- 1,000 samples per hypothesis for both the shown and the public estimate, with the app's rule for doubling them.
- Two points of view on the same games: an observer, and a defender who entered their hand.
- One observation at the end of each trick from 1 to 7, as long as the partner is secret.
- 95% intervals, resampling whole games 10,000 times.

### 2.2 Main measure

**The global log loss, current minus Phase 0, averaged over the two points of view.** It passes if the whole interval is below 0 and neither point of view has a positive difference.

### 2.3 Vetoes

Each one blocks the release alone, if it is triggered from at least one point of view. "Clearly" means that the 95% interval of the difference excludes 0.

| Veto | Triggered if the current engine, compared with Phase 0 |
|---|---|
| **V1. ECE of the favourite** | is clearly worse, by more than 1.5 points |
| **V2. Overconfidence** | has an excess clearly larger, by more than 2.0 points |
| **V3. ROC AUC of `P(alone)`**, balanced cohort | is clearly lower, by more than 0.02 |
| **V4. Short calls and gambles** | has a clearly worse global log loss on those games |
| **V5. Level of `P(alone)`** | has a clearly worse ECE of `P(alone)`, by more than 1.0 points, or a clearly worse log loss on alone or not, by more than 0.005 |

**Excess of V2.** `excess(m) = sum_b w_b * max(0, stated_b - true_b)`, over the five bins of the favourite's chance from 40% to 90%. `w_b` is the share of bin `b` among the observations of version `m` that fall in those five bins. Caution counts as 0, so moving from much caution to a little does not trigger it.

**Limit of V4.** In those games the caller is alone only 1.56% of the times (0.35 × 2% / 0.45). So V4 does not measure the risk that the prior on the caller's hand brings to strong calls, where most callers who are alone are. The descriptive tables always keep strong calls, short calls and gambles apart.

### 2.4 Rule

| Main measure | Vetoes | Decision |
|---|---|---|
| Passes | none triggered | **GO**; any smaller loss of calibration or ROC AUC is reported |
| Passes | at least one | **NO-GO** |
| Does not pass | any | **NO-GO** |

No games are added to settle a doubt, and no threshold changes. `Decide` computes the outcome.

### 2.5 After the decision

- **GO:** 1.1.0 may be released with the current engine, after a separate confirmation.
- **NO-GO:** 1.1.0 is not released with it. The natural base for the next phase would be `main` with the three old settings (`cost.trump=0.6`, `cost.trumpRank=0.2`, `prior.callerSuitTilt=0`), but on 200 old games its estimates differ from `fb5138d` by up to 5.2 points. **Before choosing the base** both are run on the same games, with the same seeds, at 1,000 and at 20,000 samples per hypothesis, and each against itself with another seed. If the gap shrinks like the noise does, it is sampling noise; if part of it stays, it comes from the handling of edge cases or from other changes, and is traced before going on.

### 2.6 Validity

- Every version must see the same games (`Fingerprint`) and give the same set of secret observations.
- Chances must be numbers from 0 to 1 that add up to 1.
- A mistake in the measuring tools is fixed and the same recordings are measured again, showing both results.
- A flaw of the bot found after the run is reported, not fixed.

## 3. Reported, without weight on the decision

- Log loss on who the partner is, Top-1, reliability of the favourite from 40% to 90%, mean and Brier score of `P(alone)`, effective samples.
- The same losses by type of call, rhythm of the caller and style of the partner.
- Time per estimate at 5,000 and 1,000 samples, on 40 games only, on a PC.

**Ablations,** run on the same games after the decision has been written down:

| Version | Engine | Settings |
|---|---|---|
| No prior on the caller's hand | current | `prior.callerSuitTilt=0` |
| Partner opening up over the game | local branch, commit `8bb199b` | `covert.probability=0.80`, `covert.revealChance=0.15` |
| The same, from the usual start | local branch, commit `8bb199b` | `covert.probability=0.50`, `covert.revealChance=0.15` |

None of them can enter the app because of this run.

**One run only.** Whatever the outcome, bots are not used for further tuning: the next step is collecting real games.
