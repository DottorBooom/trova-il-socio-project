package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.dottorbooom.trovailsocio.LocalTexts
import io.github.dottorbooom.trovailsocio.RANKS_AS_SHOWN
import io.github.dottorbooom.trovailsocio.card
import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Suit
import io.github.dottorbooom.trovailsocio.mark

/** Fills the space it is given, which should be about [CARD_WIDTH] x [CARD_HEIGHT] in shape. */
@Composable
fun CardFace(card: Card, modifier: Modifier = Modifier) {
    val texts = LocalTexts.current
    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(12))
            .background(Paper)
            .semantics { contentDescription = texts.card(card) },
    ) {
        Canvas(Modifier.fillMaxSize()) { drawCardArt(card) }
        // The mark follows the size of the card, not the font size set on the phone.
        val fontSize = with(LocalDensity.current) { (maxHeight * 0.2f).toSp() }
        Text(
            texts.mark(card.rank),
            Modifier.fillMaxWidth(0.55f).clearAndSetSemantics { },
            color = card.suit.ink,
            style = TextStyle(
                fontSize = fontSize,
                lineHeight = fontSize * 1.2f,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun SuitIcon(suit: Suit, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawSuit(suit) }
}

/** How a card appears in the grid. */
class CardLook(val alpha: Float = 1f, val border: Color? = null)

/** All the 40 cards, a row for each suit from the king to the ace, in the space available. */
@Composable
fun CardGrid(modifier: Modifier = Modifier, look: (Card) -> CardLook, onClick: (Card) -> Unit) {
    val gap = 3.dp
    BoxWithConstraints(modifier) {
        val byWidth = (maxWidth - gap * (Rank.entries.size - 1)) / Rank.entries.size * (CARD_HEIGHT / CARD_WIDTH) * 1.28f
        val byHeight = (maxHeight - gap * (Suit.entries.size - 1)) / Suit.entries.size
        val height = min(byWidth, byHeight)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (suit in Suit.entries) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (rank in RANKS_AS_SHOWN) {
                        val card = Card(rank, suit)
                        val cardLook = look(card)
                        val shape = RoundedCornerShape(12)
                        Box(
                            Modifier
                                .weight(1f)
                                .size(height)
                                .clip(shape)
                                .clickable(role = Role.Button) { onClick(card) },
                        ) {
                            CardFace(card, Modifier.fillMaxSize().alpha(cardLook.alpha))
                            cardLook.border?.let { Box(Modifier.fillMaxSize().border(2.5.dp, it, shape)) }
                        }
                    }
                }
            }
        }
    }
}

/** The place of a card that has not been played yet. */
@Composable
fun EmptyCard(isNext: Boolean, modifier: Modifier = Modifier) {
    val color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(modifier.fillMaxHeight().border(if (isNext) 2.dp else 1.dp, color, RoundedCornerShape(12)))
}
