package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Suit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Cards are drawn on a sheet of this size, whatever their size on the screen. */
internal const val CARD_WIDTH = 100f
internal const val CARD_HEIGHT = 190f

internal val Paper = Color(0xFFFBF4E2)
private val Ink = Color(0xFF2A211C)
private val Gold = Color(0xFFE9AE2C)
private val LightGold = Color(0xFFFFD972)
private val DarkGold = Color(0xFF9A6510)
private val Red = Color(0xFFC2352B)
private val DarkRed = Color(0xFF8A1F1C)
private val Blue = Color(0xFF2F62A8)
private val DarkBlue = Color(0xFF1C3D70)
private val Steel = Color(0xFFB9D3E6)
private val Green = Color(0xFF3C8A47)
private val DarkGreen = Color(0xFF22592D)
private val Wood = Color(0xFFA5672E)
private val Skin = Color(0xFFF3C9A0)
private val Hair = Color(0xFF6B3F1E)
private val White = Color(0xFFFFFDF7)

/** The color of the marks in the corner of the cards. */
internal val Suit.ink: Color
    get() = when (this) {
        Suit.DENARI -> DarkGold
        Suit.COPPE -> DarkRed
        Suit.SPADE -> DarkBlue
        Suit.BASTONI -> DarkGreen
    }

/** Main and secondary color of the clothes of the court cards. */
private val Suit.clothes: Pair<Color, Color>
    get() = when (this) {
        Suit.DENARI -> Red to Gold
        Suit.COPPE -> Blue to Red
        Suit.SPADE -> DarkBlue to Red
        Suit.BASTONI -> Green to Gold
    }

/** Draws everything but the mark in the corner, which is text. */
internal fun DrawScope.drawCardArt(card: Card) = withTransform({
    scale(size.width / CARD_WIDTH, size.height / CARD_HEIGHT, Offset.Zero)
}) {
    symbol(card.suit, 78f, 24f, 28f)
    when (card.rank) {
        Rank.ACE -> ace(card.suit)
        Rank.KING -> king(card.suit)
        Rank.KNIGHT -> knight(card.suit)
        Rank.JACK -> jack(card.suit)
        else -> pips(card)
    }
}

internal fun DrawScope.drawSuit(suit: Suit) = withTransform({
    scale(size.minDimension / 100f, size.minDimension / 100f, Offset.Zero)
}) {
    symbol(suit, 50f, 50f, 92f)
}

/** The symbol of a suit, centered in x and y and as tall as height. */
private fun DrawScope.symbol(suit: Suit, x: Float, y: Float, height: Float) = withTransform({
    translate(x - 50f, y - 50f)
    scale(height / 100f, height / 100f, Offset(50f, 50f))
}) {
    when (suit) {
        Suit.DENARI -> coin()
        Suit.COPPE -> cup()
        Suit.SPADE -> sword()
        Suit.BASTONI -> club()
    }
}

// Each symbol fills a 100 x 100 square.

private fun DrawScope.coin() {
    val center = Offset(50f, 50f)
    circle(DarkGold, center, 48f)
    circle(Gold, center, 42f)
    circle(DarkGold, center, 31f, Stroke(4f))
    repeat(8) { index ->
        rotate(index * 45f, center) { oval(Red, 50f, 34f, 9f, 18f) }
    }
    circle(LightGold, center, 9f)
}

private fun DrawScope.cup() {
    shape(Gold, DarkGold) {
        moveTo(20f, 12f)
        lineTo(80f, 12f)
        cubicTo(82f, 45f, 70f, 58f, 56f, 62f)
        lineTo(56f, 76f)
        cubicTo(64f, 80f, 74f, 84f, 76f, 95f)
        lineTo(24f, 95f)
        cubicTo(26f, 84f, 36f, 80f, 44f, 76f)
        lineTo(44f, 62f)
        cubicTo(30f, 58f, 18f, 45f, 20f, 12f)
        close()
    }
    shape(Red, null) {
        moveTo(23f, 26f)
        lineTo(77f, 26f)
        cubicTo(76f, 34f, 73f, 41f, 69f, 46f)
        lineTo(31f, 46f)
        cubicTo(27f, 41f, 24f, 34f, 23f, 26f)
        close()
    }
    oval(Blue, 50f, 12f, 60f, 12f)
    oval(DarkGold, 50f, 12f, 60f, 12f, Stroke(4f))
    oval(Blue, 50f, 69f, 22f, 11f)
}

private fun DrawScope.sword() {
    shape(Steel, DarkBlue) {
        moveTo(50f, 1f)
        lineTo(58f, 14f)
        lineTo(56f, 68f)
        lineTo(44f, 68f)
        lineTo(42f, 14f)
        close()
    }
    line(DarkBlue, 50f, 14f, 50f, 64f, 2.5f)
    line(DarkGold, 27f, 70f, 73f, 70f, 13f)
    line(Gold, 27f, 70f, 73f, 70f, 7f)
    line(DarkRed, 50f, 76f, 50f, 88f, 12f)
    circle(Gold, Offset(50f, 93f), 7f)
    circle(DarkGold, Offset(50f, 93f), 7f, Stroke(2.5f))
}

private fun DrawScope.club() {
    // Two leaves behind a knotty piece of wood, wider at the top.
    listOf(-1f, 1f).forEach { side ->
        val at = Offset(50f + side * 21f, 47f)
        rotate(side * 50f, at) { oval(if (side < 0) Green else DarkGreen, at.x, at.y, 14f, 30f) }
    }
    shape(Wood, Ink) {
        moveTo(35f, 12f)
        cubicTo(40f, -3f, 60f, -3f, 65f, 12f)
        cubicTo(69f, 24f, 62f, 32f, 62f, 44f)
        cubicTo(62f, 62f, 57f, 78f, 57f, 94f)
        cubicTo(55f, 100f, 45f, 100f, 43f, 94f)
        cubicTo(43f, 78f, 38f, 62f, 38f, 44f)
        cubicTo(38f, 32f, 31f, 24f, 35f, 12f)
        close()
    }
    listOf(Offset(43f, 18f), Offset(56f, 32f), Offset(46f, 52f)).forEach { circle(Ink, it, 4.5f) }
    line(Red, 44f, 76f, 56f, 76f, 8f)
}

private fun DrawScope.pips(card: Card) {
    val left = 28f
    val right = 72f
    val positions = when (card.rank) {
        Rank.TWO -> listOf(50f to 82f, 50f to 148f)
        Rank.THREE -> listOf(50f to 69f, 50f to 115f, 50f to 161f)
        Rank.FOUR -> listOf(left to 84f, right to 84f, left to 148f, right to 148f)
        Rank.FIVE -> listOf(left to 74f, right to 74f, 50f to 115f, left to 156f, right to 156f)
        Rank.SIX -> listOf(69f, 115f, 161f).flatMap { listOf(left to it, right to it) }
        else -> listOf(69f, 115f, 161f).flatMap { listOf(left - 4 to it, right + 4 to it) } + (50f to 92f)
    }
    val size = when {
        card.suit == Suit.DENARI -> if (card.rank == Rank.TWO) 56f else 38f
        card.rank == Rank.TWO -> 62f
        card.rank == Rank.FOUR -> 56f
        else -> 43f
    }
    positions.forEach { (x, y) -> symbol(card.suit, x, y, size) }
}

private fun DrawScope.ace(suit: Suit) {
    val center = Offset(50f, 116f)
    when (suit) {
        Suit.DENARI -> {
            // A sun with a face inside a big coin.
            repeat(16) { index ->
                rotate(index * 22.5f, center) {
                    shape(if (index % 2 == 0) Red else Gold, null) {
                        moveTo(42f, 84f)
                        lineTo(50f, 68f)
                        lineTo(58f, 84f)
                        close()
                    }
                }
            }
            circle(DarkGold, center, 36f)
            circle(Gold, center, 32f)
            circle(LightGold, center, 24f)
            circle(DarkGold, center, 24f, Stroke(2f))
            circle(Ink, Offset(42f, 111f), 2.8f)
            circle(Ink, Offset(58f, 111f), 2.8f)
            line(DarkGold, 50f, 112f, 50f, 119f, 2f)
            arc(DarkRed, 41f, 114f, 18f, 13f, 20f, 140f, 2.5f)
            circle(Red.copy(alpha = 0.45f), Offset(37f, 119f), 4f)
            circle(Red.copy(alpha = 0.45f), Offset(63f, 119f), 4f)
        }
        Suit.COPPE -> {
            // A lidded chalice with two handles.
            arc(DarkGold, 5f, 84f, 34f, 38f, 70f, 220f, 6f)
            arc(DarkGold, 61f, 84f, 34f, 38f, 250f, 220f, 6f)
            shape(Red, DarkRed) {
                moveTo(22f, 82f)
                cubicTo(26f, 62f, 74f, 62f, 78f, 82f)
                close()
            }
            circle(Gold, Offset(50f, 62f), 6f)
            circle(DarkGold, Offset(50f, 62f), 6f, Stroke(2f))
            shape(Gold, DarkGold) {
                moveTo(18f, 82f)
                lineTo(82f, 82f)
                cubicTo(82f, 116f, 70f, 130f, 57f, 134f)
                lineTo(57f, 152f)
                cubicTo(70f, 156f, 78f, 164f, 80f, 178f)
                lineTo(20f, 178f)
                cubicTo(22f, 164f, 30f, 156f, 43f, 152f)
                lineTo(43f, 134f)
                cubicTo(30f, 130f, 18f, 116f, 18f, 82f)
                close()
            }
            line(Blue, 21f, 92f, 79f, 92f, 7f)
            listOf(32f, 50f, 68f).forEach { circle(Red, Offset(it, 108f), 5.5f) }
            oval(Blue, 50f, 143f, 24f, 12f)
            line(Red, 27f, 170f, 73f, 170f, 6f)
        }
        Suit.SPADE -> {
            // A sword through a laurel crown, wrapped in a ribbon.
            repeat(14) { index ->
                val angle = (index * 360f / 14 + 12) * PI.toFloat() / 180
                val at = Offset(50f + 32f * cos(angle), 112f + 32f * sin(angle))
                rotate(index * 360f / 14 + 40, at) { oval(if (index % 2 == 0) Green else DarkGreen, at.x, at.y, 9f, 20f) }
            }
            symbol(Suit.SPADE, 50f, 117f, 132f)
            shape(Red, DarkRed) {
                moveTo(14f, 126f)
                cubicTo(34f, 112f, 66f, 144f, 86f, 126f)
                lineTo(86f, 138f)
                cubicTo(66f, 156f, 34f, 124f, 14f, 138f)
                close()
            }
        }
        Suit.BASTONI -> {
            // A big knotty club with leaves.
            listOf(-1f, 1f).forEach { side ->
                listOf(86f, 116f, 146f).forEachIndexed { index, y ->
                    val at = Offset(50f + side * 25f, y)
                    line(DarkGreen, 50f, y + 8, at.x, y, 3f)
                    rotate(side * (58f - index * 6), at) {
                        oval(if (index % 2 == 0) Green else DarkGreen, at.x, at.y, 14f, 28f)
                        line(LightGold, at.x, at.y - 9, at.x, at.y + 9, 1.5f)
                    }
                }
            }
            shape(Wood, Ink) {
                moveTo(36f, 64f)
                cubicTo(42f, 52f, 60f, 52f, 64f, 64f)
                cubicTo(70f, 80f, 62f, 92f, 62f, 104f)
                cubicTo(62f, 130f, 58f, 150f, 57f, 174f)
                cubicTo(54f, 181f, 46f, 181f, 43f, 174f)
                cubicTo(42f, 150f, 38f, 130f, 37f, 106f)
                cubicTo(38f, 92f, 30f, 80f, 36f, 64f)
                close()
            }
            listOf(Offset(44f, 76f), Offset(56f, 98f), Offset(45f, 122f), Offset(54f, 148f)).forEach {
                circle(Ink, it, 5f)
                circle(Gold, it, 2.6f)
            }
            line(Red, 40f, 163f, 60f, 163f, 7f)
        }
    }
}

/** A standing page with a feathered cap. */
private fun DrawScope.jack(suit: Suit) {
    val (main, second) = suit.clothes
    line(second, 42f, 146f, 40f, 174f, 11f)
    line(White, 58f, 146f, 60f, 174f, 11f)
    line(Ink, 40f, 178f, 31f, 180f, 8f)
    line(Ink, 60f, 178f, 69f, 180f, 8f)
    // Cape, tunic and belt.
    shape(second, Ink) {
        moveTo(36f, 100f)
        cubicTo(18f, 112f, 16f, 140f, 20f, 160f)
        lineTo(38f, 152f)
        close()
    }
    shape(main, Ink) {
        moveTo(35f, 98f)
        lineTo(65f, 98f)
        lineTo(74f, 152f)
        lineTo(26f, 152f)
        close()
    }
    line(second, 50f, 100f, 50f, 150f, 6f)
    line(Ink, 32f, 126f, 68f, 126f, 6f)
    circle(Gold, Offset(50f, 126f), 4.5f)
    line(main, 64f, 104f, 77f, 118f, 10f)
    circle(Skin, Offset(79f, 120f), 5f)
    symbol(suit, 80f, 102f, if (suit == Suit.DENARI) 32f else 54f)
    face(50f, 82f, Hair)
    // Cap and feather.
    shape(second, Ink) {
        moveTo(31f, 74f)
        cubicTo(32f, 56f, 66f, 54f, 69f, 74f)
        close()
    }
    shape(White, Ink) {
        moveTo(38f, 66f)
        cubicTo(26f, 62f, 16f, 54f, 14f, 46f)
        cubicTo(28f, 46f, 40f, 54f, 44f, 64f)
        close()
    }
}

/** A rider on a rearing horse. */
private fun DrawScope.knight(suit: Suit) {
    val (main, second) = suit.clothes
    val horse = if (suit == Suit.SPADE || suit == Suit.DENARI) White else Wood
    val mane = if (horse == White) Color(0xFF8D8578) else Ink
    // Tail and hind legs.
    curve(mane, 9f, Offset(76f, 138f), Offset(96f, 138f), Offset(90f, 170f))
    leg(horse, 70f, 150f, 76f, 178f)
    leg(horse, 60f, 152f, 58f, 178f)
    // Raised front legs.
    leg(horse, 30f, 142f, 12f, 152f)
    leg(horse, 34f, 148f, 22f, 168f)
    shape(horse, Ink) {
        moveTo(82f, 136f)
        cubicTo(84f, 158f, 64f, 162f, 48f, 158f)
        cubicTo(32f, 158f, 24f, 146f, 26f, 128f)
        cubicTo(26f, 118f, 25f, 114f, 22f, 112f)
        lineTo(8f, 116f)
        cubicTo(3f, 114f, 3f, 107f, 7f, 104f)
        lineTo(21f, 90f)
        lineTo(25f, 81f)
        lineTo(31f, 90f)
        cubicTo(42f, 98f, 44f, 114f, 48f, 122f)
        cubicTo(60f, 118f, 80f, 120f, 82f, 136f)
        close()
    }
    curve(mane, 6f, Offset(31f, 91f), Offset(43f, 100f), Offset(45f, 122f))
    circle(Ink, Offset(20f, 98f), 2.2f)
    line(Red, 13f, 99f, 18f, 113f, 3f)
    line(Red, 17f, 107f, 54f, 116f, 2.5f)
    // Saddle cloth, then the rider: leg, body, arm.
    shape(second, Ink) {
        moveTo(45f, 122f)
        lineTo(76f, 124f)
        lineTo(72f, 146f)
        lineTo(50f, 146f)
        close()
    }
    line(Ink, 59f, 126f, 53f, 152f, 11f)
    line(main, 60f, 122f, 55f, 142f, 10f)
    shape(main, Ink) {
        moveTo(48f, 88f)
        lineTo(70f, 88f)
        lineTo(74f, 126f)
        lineTo(48f, 126f)
        close()
    }
    line(Gold, 49f, 117f, 73f, 117f, 4.5f)
    line(main, 68f, 94f, 82f, 98f, 9f)
    circle(Skin, Offset(84f, 98f), 4.5f)
    symbol(suit, 85f, 82f, if (suit == Suit.DENARI) 27f else 46f)
    face(57f, 74f, Hair, 11f)
    shape(second, Ink) {
        moveTo(39f, 68f)
        lineTo(75f, 66f)
        cubicTo(70f, 60f, 68f, 52f, 57f, 52f)
        cubicTo(48f, 52f, 47f, 62f, 39f, 68f)
        close()
    }
}

/** A bearded king in a long robe. */
private fun DrawScope.king(suit: Suit) {
    val (main, second) = suit.clothes
    shape(main, Ink) {
        moveTo(34f, 98f)
        cubicTo(16f, 106f, 10f, 150f, 10f, 180f)
        lineTo(90f, 180f)
        cubicTo(90f, 150f, 84f, 106f, 66f, 98f)
        close()
    }
    // Inner robe between two ermine borders.
    shape(second, Ink) {
        moveTo(43f, 100f)
        lineTo(57f, 100f)
        lineTo(66f, 180f)
        lineTo(34f, 180f)
        close()
    }
    line(White, 40f, 102f, 30f, 179f, 7f)
    line(White, 60f, 102f, 70f, 179f, 7f)
    listOf(116f, 134f, 152f, 170f).forEach { y ->
        val shift = (y - 102f) * 0.13f
        circle(Ink, Offset(40f - shift, y), 1.7f)
        circle(Ink, Offset(60f + shift, y), 1.7f)
    }
    line(Gold, 40f, 138f, 60f, 138f, 6f)
    // Ermine collar, face with beard, crown.
    oval(White, 50f, 102f, 40f, 15f)
    oval(Ink, 50f, 102f, 40f, 15f, Stroke(1.5f))
    face(50f, 80f, Color(0xFFE8E0D2))
    shape(Color(0xFFE8E0D2), Ink) {
        moveTo(37f, 83f)
        cubicTo(42f, 87f, 58f, 87f, 63f, 83f)
        cubicTo(64f, 98f, 56f, 108f, 50f, 110f)
        cubicTo(44f, 108f, 36f, 98f, 37f, 83f)
        close()
    }
    line(DarkRed, 46f, 90f, 54f, 90f, 2.5f)
    shape(Gold, DarkGold) {
        moveTo(33f, 72f)
        lineTo(30f, 48f)
        lineTo(41f, 60f)
        lineTo(50f, 44f)
        lineTo(59f, 60f)
        lineTo(70f, 48f)
        lineTo(67f, 72f)
        close()
    }
    listOf(40f, 50f, 60f).forEach { circle(Red, Offset(it, 67f), 2.6f) }
    // Hand with the symbol of the suit.
    circle(Skin, Offset(80f, 132f), 6f)
    circle(Ink, Offset(80f, 132f), 6f, Stroke(1.5f))
    symbol(suit, 81f, 110f, if (suit == Suit.DENARI) 34f else 56f)
}

private fun DrawScope.face(x: Float, y: Float, hair: Color, radius: Float = 14f) {
    oval(hair, x, y + 3, radius * 2.7f, radius * 2.4f)
    circle(Skin, Offset(x, y), radius)
    circle(Ink, Offset(x, y), radius, Stroke(1.5f))
    circle(Ink, Offset(x - radius * 0.38f, y - 1), 1.9f)
    circle(Ink, Offset(x + radius * 0.38f, y - 1), 1.9f)
    line(DarkRed, x - radius * 0.28f, y + radius * 0.5f, x + radius * 0.28f, y + radius * 0.5f, 2f)
}

private fun DrawScope.leg(color: Color, fromX: Float, fromY: Float, toX: Float, toY: Float) {
    line(Ink, fromX, fromY, toX, toY, 11f)
    line(color, fromX, fromY, toX, toY, 8f)
    circle(Ink, Offset(toX, toY), 5f)
}

private fun DrawScope.circle(color: Color, center: Offset, radius: Float, style: Stroke? = null) =
    drawCircle(color, radius, center, style = style ?: Fill)

private fun DrawScope.oval(color: Color, x: Float, y: Float, width: Float, height: Float, style: Stroke? = null) =
    drawOval(color, Offset(x - width / 2, y - height / 2), Size(width, height), style = style ?: Fill)

private fun DrawScope.line(color: Color, x1: Float, y1: Float, x2: Float, y2: Float, width: Float) =
    drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)

private fun DrawScope.arc(
    color: Color, left: Float, top: Float, width: Float, height: Float, start: Float, sweep: Float, stroke: Float,
) = drawArc(
    color, start, sweep, useCenter = false, topLeft = Offset(left, top), size = Size(width, height),
    style = Stroke(stroke, cap = StrokeCap.Round),
)

private fun DrawScope.curve(color: Color, width: Float, from: Offset, control: Offset, to: Offset) {
    val path = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(control.x, control.y, to.x, to.y)
    }
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round))
}

private fun DrawScope.shape(fill: Color, outline: Color?, build: Path.() -> Unit) {
    val path = Path().apply(build)
    drawPath(path, fill)
    if (outline != null) drawPath(path, outline, style = Stroke(2f))
}
