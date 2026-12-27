# How the estimate works

[Algorithm](algorithm.md) · [Architecture](architecture.md) · [Benchmarks](benchmarks.md) · [File format](game-format.md) · [Back to the README](../README.en.md)

After every card the app answers one question: **who was dealt the called card?** It is a Bayesian estimate computed by weighted Monte Carlo. There is no training and no neural network: a hand-written model of how people play judges thousands of sampled deals.

The code is [`PartnerEstimator.kt`](../engine/src/main/kotlin/io/github/dottorbooom/trovailsocio/engine/PartnerEstimator.kt) (sampling and probabilities) and [`PlayPolicy.kt`](../engine/src/main/kotlin/io/github/dottorbooom/trovailsocio/engine/PlayPolicy.kt) (how people play). The settings are in [`estimator.properties`](../engine/src/main/resources/estimator.properties).

- [The question](#the-question)
- [From one card to the new chances](#from-one-card-to-the-new-chances)
- [Prior](#prior)
- [Likelihood: how people play](#likelihood-how-people-play)
- [Sampling](#sampling)
- [Public and private knowledge](#public-and-private-knowledge)
- [Blind first trick](#blind-first-trick)
- [Why a chance moved](#why-a-chance-moved)
- [Portable maths](#portable-maths)
- [Settings](#settings)
- [Limits](#limits)
- [Ideas for machine learning](#ideas-for-machine-learning)

## The question

Five players hold eight cards each from the 40-card Italian deck. The caller names a card: its suit is trump, and whoever holds it is the secret partner. There are five hypotheses:

| Hypothesis | Meaning |
|---|---|
| One for each of the **four other players** | that player holds the called card and is the partner |
| **SOLO** | the caller holds it, and plays alone against four |

In every list of probabilities the entry at the caller's seat is the chance of SOLO. The five entries add up to 1. A player who cannot hold the card, such as a user who entered a hand without it, has 0.

As soon as only one holder is possible, for example because the called card was played, the answer is certain and nothing is sampled.

## From one card to the new chances

```mermaid
flowchart TD
    A[A card is played] --> B{Only one possible holder?}
    B -- yes --> C[100%, nothing to sample]
    B -- no --> D[Public estimate before this card:<br/>what the table believed]
    D --> E[Context of the play:<br/>points, who is winning, who may be on whose side]
    E --> F[For each hypothesis, sample deals<br/>that fit the cards seen]
    F --> G[Weigh each deal: how plausible were<br/>all the plays with those hands?]
    G --> H{Effective samples<br/>at least 200?}
    H -- no, up to 4 times N --> F
    H -- yes --> I[Prior x average weight,<br/>normalised to 100%]
    I --> J[Percentages, and reasons in the Why tab]
```

For a hypothesis $`h`$ and the plays seen so far $`D`$:

```math
P(h \mid D) \;\propto\; \pi_h \, s_h \, R_h \cdot \frac{1}{N_h}\sum_{i=1}^{N_h} w_i,
\qquad
w_i = \prod_{t} P\left(\text{card}_t \mid \text{hands}_i, h, \text{situation}_t\right)
```

- $`\pi_h`$ is the initial chance of the hypothesis.
- $`s_h`$ is how many unknown cards that player still holds. A player with more of them fits proportionally more deals.
- $`R_h`$ corrects for the caller's expected trumps, explained below.
- $`w_i`$ is the weight of one sampled deal: the product, over the plays that count, of the chance of each card.

Everything is computed with logarithms.

## Prior

- **SOLO** starts at `prior.callerAlone`, 5%. The user can change it in the rules of the app.
- **The rest is shared equally** among the players who may hold the card.
- **Callers are expected to hold more trumps than chance.** People call a suit they are long in. A caller's hand with $`k`$ cards of that suit gets a weight $`e^{\theta k}`$, with $`\theta`$ = `prior.callerSuitTilt` = 0.8174. On average this gives callers with a partner 2.9 trumps instead of 1.8. If $`U`$ cards are unknown, $`T`$ of them trumps, and the caller has $`m`$ unknown cards and $`k_0`$ known trumps:

```math
P(k \text{ more trumps}) \;\propto\; \frac{\binom{T}{k}\binom{U-T}{m-k}}{\binom{U}{m}} \; e^{\theta\,(k_0 + k)}
```

The sum of these terms, now, divided by the same sum at the start of the game, is $`R_h`$. It is normalised separately for each hypothesis, so this expectation does not change the initial 5% of SOLO.

## Likelihood: how people play

A player picks a card with a softmax over scores, mixed with a small share of random plays:

```math
P(\text{card}) = (1-\varepsilon)\,\frac{e^{S(\text{card})/\tau}}{\sum_{c\,\in\,\text{hand}} e^{S(c)/\tau}} + \frac{\varepsilon}{|\text{hand}|}
```

with $`\varepsilon`$ = `policy.epsilon` and $`\tau`$ = `policy.temperature`. The random share means that one odd play never rules anybody out.

The score is what the card is expected to win for one's own side, minus what it costs to give it up:

```math
S = \omega \, (\text{points on the table} + \text{points expected} + \text{points of the card}) \cdot V \;-\; \text{cost} \;-\; \text{reveal}
```

- **Points expected:** `points.expectedPerPlayer` for each player still to play. $`\omega`$ is `points.caller`, `points.partner` or `points.defender`.
- **V, from -1 to 1:** how good the likely outcome of the trick is for one's side.

```math
V = H \cdot a_{\text{winner}} + (1-H) \cdot \bar a_{\text{later}},
\qquad
H = \left(1 - q\left(1 - \left(1 - \tfrac{b}{u}\right)^{n}\right)\right)^{L}
```

  $`H`$ is the chance that the winning card holds: $`b`$ of the $`u`$ unseen cards beat it, players hold $`n`$ cards, $`L`$ of them are still to play, and $`q`$ = `trick.contest`. $`a`$ is the affinity with whoever wins, from -1 (certain opponent) to 1 (oneself, or a certain teammate), and $`\bar a_{\text{later}}`$ its average over the players still to play.
- **Cost of a card:** for trumps `cost.trump` plus `cost.trumpRank` for each of the nine steps from the 2 up to the ace; `cost.load` for aces and threes of other suits; `cost.figurePoint` for each point of the other cards.
- **Reveal:** playing the called card uncovers its holder. This costs `cost.reveal` in the first trick and fades to 0 in the last one.

### Who sees whom as a friend

Affinities depend on the role:

| Role | What they know |
|---|---|
| Caller with a partner | not alone, but unsure who the partner is |
| Caller alone | everybody is an opponent |
| Partner | exactly who is on which side |
| Defender | unsure who the partner is; the caller may be alone |

Those who are unsure use the **public estimate** at that moment, that is, what an onlooker would have believed before that card. This is why each estimate needs those of all the earlier plays. They are cached.

### Partners who bluff

A partner may play openly or pose as a defender. The two styles are not sampled: every deal is weighed with both.

```math
w = w_{\text{others}} \cdot \left((1-c)\, w_{\text{open}} + c\, w_{\text{covert}}\right), \qquad c = \texttt{covert.probability}
```

A covert partner values each trick partly as a defender would. The share starts at `covert.first` in the first trick, ends at `covert.last` in the last one, and shrinks to 0 as the points on the table reach `covert.stopPoints`.

## Sampling

For each hypothesis the engine deals the unknown cards at random, in agreement with everything seen: cards played, the user's hand, and the called card in the hand of its supposed holder. The caller is dealt first, with a number of trumps drawn from the formula above. Deals are drawn from the prior given these constraints, so their weight is only the likelihood: a simple form of importance sampling.

A few deals may carry nearly all the weight. The **effective sample size** measures it:

```math
\text{ESS} = \frac{\left(\sum_i w_i\right)^2}{\sum_i w_i^2}
```

1. Every hypothesis gets `samples.shown` deals, 5,000.
2. Those with an ESS below `samples.minEffective`, 200, get as many again. Deals already made are kept.
3. This repeats up to `samples.maxFactor` times the start: 5,000, 10,000, 20,000.

At the bottom of the "Why" tab, **N** is the number of deals of the hypothesis that needed the most, and **ESS** is the one of the weakest hypothesis. The public estimates follow the same rule, starting from `samples.public`, 1,000.

Deals are made in chunks of 250, each with its own seed. The result does not depend on the number of threads.

Before the first play that says something there is nothing to sample: the prior is computed exactly, and N and ESS are null.

## Public and private knowledge

Two estimates are kept apart:

| | Public | Shown to the user |
|---|---|---|
| Cards played | yes | yes |
| Hand entered by the user | no | yes |
| "I don't have the called card" | no | yes |
| Used for | what the other players believed when they chose | the percentages on the screen |

The other players do not know what the user told the app, so it must not change how their plays are judged. A test checks that every public estimate is the same with the answer on and off. In the plans of the project this private exclusion is step 1.7.

For a user who is the caller, "I don't have it" means "I am not alone": SOLO goes to 0.

## Blind first trick

In some games the first trick is played before the caller declares the suit. During that trick nobody knows the trump, nor who the partner is, so **its cards are not used as evidence**. Any card of the called rank may be the one. The estimate only counts the deals that fit, with an exact formula.

Once the suit is declared, the cards of the blind trick remain known, but the likelihood starts from the second trick.

## Why a chance moved

The "Why" tab splits the change caused by a card into two parts that add up to it:

1. **One card fewer.** Whoever plays has one place fewer in which the called card can hide. If the player had $`n`$ unknown cards, their chance is multiplied by $`(n-1)/n`$ and everything is normalised again. The cards of a hand the user entered are not such places, so there this part is zero.
2. **The card chosen.** Everything else: what that choice says about the hand and the side of the player.

For each player the tab lists up to three plays whose second part is at least 1.5 percentage points. If a play settled the matter it comes first, marked as certain. After a blind trick, the last card and the declaration of the suit are one step, put down to the declaration.

## Portable maths

Java lets every platform choose the last bit of `exp`, `log` and `pow`, and Android and a PC do choose differently. After thousands of products even one bit would make a replay "almost equal", and "almost" cannot tell sampling noise from a bug.

The engine therefore has its own functions ([`PortableMath.kt`](../engine/src/main/kotlin/io/github/dottorbooom/trovailsocio/engine/PortableMath.kt)), built only from exactly defined operations: `exp` and `ln` translated from fdlibm, powers, and the SplitMix64 random generator. Together they are named **`portable-1`**. A game exported from a phone is repeated on a PC with a difference of exactly zero. The precision is in the [benchmarks](benchmarks.md#precision-of-portable-1), the definitions in the [file format](game-format.md#why-a-replay-is-exact).

## Settings

All the entries of `engineConfig`, with the values of version 1.3.0. They have not changed since 1.1.0. Scores are in softmax units: with temperature 1, a card that scores 1 more is about 2.7 times as likely.

| Setting | Value | Meaning |
|---|--:|---|
| `prior.callerAlone` | 0.05 | initial chance of SOLO; the user can change it |
| `prior.callerSuitTilt` | 0.8174 | how much longer than chance the caller's trump suit is expected to be; 0 turns it off |
| `samples.shown` | 5000 | deals for each hypothesis, for the estimate on the screen |
| `samples.public` | 1000 | the same, for the public estimate |
| `samples.minEffective` | 200 | ESS under which deals are doubled |
| `samples.maxFactor` | 4 | largest multiple of the initial deals |
| `policy.epsilon` | 0.04 | share of random plays |
| `policy.temperature` | 1.3 | higher means less predictable players |
| `points.caller` | 0.20 | value of a point for the caller |
| `points.partner` | 0.20 | value of a point for the partner |
| `points.defender` | 0.20 | value of a point for a defender |
| `points.expectedPerPlayer` | 2.5 | points expected from each player still to play |
| `trick.contest` | 0.5 | how willing later players are to beat the winning card when they can |
| `cost.trump` | 0.80 | fixed cost of playing a trump |
| `cost.trumpRank` | 0.32 | extra cost for each rank step, 0 to 9 |
| `cost.load` | 0.8 | cost of an ace or a three that is not a trump |
| `cost.figurePoint` | 0.1 | cost per point of kings, knights and jacks |
| `cost.decay` | 0.0 | above 0, costs fade in the last tricks; now off |
| `cost.reveal` | 2.0 | cost of showing the called card in the first trick; fades to 0 |
| `cost.revealOpenFactor` | 1.0 | share of it for an open partner |
| `cost.revealLoneFactor` | 1.0 | share of it for a caller playing alone |
| `covert.probability` | 0.5 | how often the partner poses as a defender |
| `covert.first` | 0.8 | strength of the pose in the first trick |
| `covert.last` | 0.1 | strength in the last trick |
| `covert.stopPoints` | 20 | points on the table that stop the pose |

## Limits

- **No accuracy on real games yet.** Every accuracy figure comes from bots. See the [benchmarks](benchmarks.md#accuracy-against-bots).
- **The way people play is an assumption.** Its settings were chosen by hand and checked on bots, not fitted to people.
- **Everybody plays by the same model.** There are no profiles of single players, and nothing is learned from one game to the next.
- **The auction is not used,** apart from the caller's expected trumps. Who bid what is not even asked.
- **Partners keep one style for the whole game.** Their bluff weakens over time, but one who suddenly opens up is not modelled.
- **SOLO is hard to spot,** and the estimate is on the cautious side.

## Ideas for machine learning

Real games are needed first, to measure the current model as it is. On 100 games the uncertainty on the log loss is about ±0.02, as large as the whole gain of version 1.1.0 on the last held-out bot. A few dozen games can show gross errors, not choose between two models.

In rough order of the data they need:

1. **Calibration.** A small correction on top of the current probabilities.
2. **Refitting the settings** above by likelihood, with strong priors around the current values.
3. **A learned play policy** in place of `PlayPolicy`, inside the same Bayesian machinery. It keeps the exact handling of hidden cards and stays explainable.
4. **A direct model,** such as a network from the sequence of cards to the five chances. It needs far more data, probably pre-training on simulations or self-play and then tuning on real games.

Whatever the approach:

- **Split by table or by group of friends,** not by step: steps of one game are nearly copies of each other.
- **Compare log loss and calibration on the same games** with the current engine, not only how often the first guess is right.
- **Leave out trick 1 of blind games** when using the recorded steps: [here is why](game-format.md#steps-are-not-a-record-of-the-screen).
- **Never validate on games used for tuning.**
- **Do not trust bots too much.** A model trained on bots learns the bots.

[Architecture](architecture.md#replacing-the-model) explains where another model plugs in.
