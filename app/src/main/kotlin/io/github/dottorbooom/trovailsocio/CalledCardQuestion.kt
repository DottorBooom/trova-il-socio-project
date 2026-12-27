package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.Card

/** Whether, while setting up a game, to ask the users if they lack the called card. */
enum class CalledCardQuestion {
    /** Nothing to ask: no called card yet, a pure observer, or a hand that already has the answer. */
    NONE,
    ASK,

    /** Users who called cannot be their own partner: the answer tells whether they play alone. */
    ASK_CALLER,

    /** The user said they lack the card, then entered a hand that has it. The hand wins. */
    CONTRADICTED_BY_HAND,
}

/**
 * [calledCard] is null until it is fully known, and so before a blind trick. [ruledOut] is the card
 * the user said they do not have: if another one is called afterwards, the answer no longer counts.
 */
fun calledCardQuestion(me: Int?, caller: Int?, hand: Set<Card>, calledCard: Card?, ruledOut: Card?): CalledCardQuestion = when {
    me == null || calledCard == null -> CalledCardQuestion.NONE
    hand.isNotEmpty() ->
        if (ruledOut == calledCard && calledCard in hand) CalledCardQuestion.CONTRADICTED_BY_HAND else CalledCardQuestion.NONE
    me == caller -> CalledCardQuestion.ASK_CALLER
    else -> CalledCardQuestion.ASK
}
