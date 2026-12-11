package com.cardtable.twentynine.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.material3.Text
import com.cardtable.twentynine.engine.Card
import com.cardtable.twentynine.engine.PlayedCard
import kotlinx.coroutines.delay

/** Converts a dp size into sp so text inside cards scales with the card, not the system font size. */
@Composable
private fun Dp.asSp(): TextUnit = with(LocalDensity.current) { this@asSp.toSp() }

@Composable
fun PlayingCard(
    card: Card?,
    width: Dp,
    modifier: Modifier = Modifier,
    faceDown: Boolean = false,
    dim: Boolean = false,
    highlight: Boolean = false,
) {
    val height = width * 1.42f
    val shape = RoundedCornerShape(width * 0.1f)
    Box(
        modifier
            .size(width, height)
            .shadow(3.dp, shape)
            .clip(shape)
            .background(if (faceDown || card == null) TableColors.CardBack else TableColors.Cream)
            .border(
                if (highlight) 2.dp else 1.dp,
                if (highlight) TableColors.Gold else Color(0x59000000),
                shape,
            ),
    ) {
        if (faceDown || card == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(width * 0.08f)
                    .clip(RoundedCornerShape(width * 0.07f))
                    .background(TableColors.CardBackInner)
                    .border(1.5.dp, TableColors.Gold, RoundedCornerShape(width * 0.07f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "29",
                    color = TableColors.Gold,
                    fontSize = (width * 0.3f).asSp(),
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Serif,
                )
            }
            return@Box
        }
        val color = if (card.suit.isRed) TableColors.CardRed else TableColors.CardBlack
        val corner = (width * 0.27f).asSp()
        Column(
            Modifier
                .align(Alignment.TopStart)
                .padding(start = width * 0.06f, top = width * 0.03f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                card.rank.label, color = color, fontSize = corner, lineHeight = corner,
                fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif,
            )
            Text(card.suit.symbol, color = color, fontSize = corner * 0.85f, lineHeight = corner * 0.9f)
        }
        Text(
            card.suit.symbol,
            color = color,
            fontSize = (width * 0.5f).asSp(),
            modifier = Modifier.align(Alignment.Center).offset(x = width * 0.05f, y = width * 0.08f),
        )
        Text(
            card.rank.label, color = color, fontSize = corner, lineHeight = corner,
            fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = width * 0.06f, bottom = width * 0.03f)
                .rotate(180f),
        )
        if (dim) Box(Modifier.fillMaxSize().background(Color(0x61000000)))
    }
}

@Composable
fun CardFan(count: Int, width: Dp, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val step = width * 0.32f
    Box(modifier.size(width + step * (count - 1), width * 1.42f)) {
        repeat(count) { i -> PlayingCard(null, width, Modifier.offset(x = step * i), faceDown = true) }
    }
}

@Composable
fun Seat(
    seat: Int,
    name: String,
    active: Boolean,
    isDealer: Boolean,
    isBidder: Boolean,
    bubble: String?,
    size: Dp = 44.dp,
    bubbleOnLeft: Boolean = false,
) {
    Box {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(size + 10.dp), contentAlignment = Alignment.Center) {
                if (active) {
                    val t = rememberInfiniteTransition(label = "turn")
                    val pulse by t.animateFloat(
                        1f, 1.16f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "pulse",
                    )
                    Box(
                        Modifier
                            .size(size + 4.dp)
                            .scale(pulse)
                            .border(2.dp, TableColors.Gold, CircleShape),
                    )
                }
                Box(
                    Modifier
                        .size(size)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(TableColors.Seats[seat])
                        .border(2.dp, if (active) TableColors.Gold else Color(0x99FFFFFF), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name.take(1).uppercase(),
                        color = Color.White,
                        fontSize = (size * 0.42f).asSp(),
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Serif,
                    )
                }
                if (isDealer) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(TableColors.Gold)
                            .border(1.dp, TableColors.Wood, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("D", color = TableColors.Wood, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Column(
                Modifier
                    .widthIn(max = 110.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x73000000))
                    .padding(horizontal = 8.dp, vertical = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(name, color = TableColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (isBidder) {
                    Text("BIDDER", color = TableColors.Gold, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            }
        }
        if (bubble != null) {
            Box(
                Modifier
                    .align(if (bubbleOnLeft) Alignment.TopCenter else Alignment.TopEnd)
                    .offset(x = if (bubbleOnLeft) 0.dp else 22.dp, y = if (bubbleOnLeft) (-26).dp else (-4).dp)
                    .shadow(4.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(TableColors.Cream)
                    .border(1.dp, TableColors.GoldDark, RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(bubble, color = TableColors.Wood, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
        }
    }
}

enum class ButtonStyle { Gold, Dark, Danger }

@Composable
fun TableButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Gold,
    enabled: Boolean = true,
    small: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(50)
    val (bg, border, fg) = when (style) {
        ButtonStyle.Gold -> Triple(TableColors.Gold, Color(0xFFFFF3C4), TableColors.Wood)
        ButtonStyle.Dark -> Triple(Color(0x80000000), TableColors.Gold, TableColors.Text)
        ButtonStyle.Danger -> Triple(Color(0xFF8E1C1C), Color(0xFFFF9E9E), TableColors.Text)
    }
    Box(
        modifier
            .scale(if (pressed && enabled) 0.95f else 1f)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .shadow(3.dp, shape)
            .clip(shape)
            .background(bg)
            .border(1.5.dp, border, shape)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = if (small) 14.dp else 24.dp, vertical = if (small) 6.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = fg,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Serif,
            fontSize = if (small) 13.sp else 16.sp,
            letterSpacing = 0.5.sp,
        )
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .shadow(8.dp, shape)
            .clip(shape)
            .background(TableColors.Panel)
            .border(2.dp, TableColors.Gold, shape)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
fun Toast(message: String, id: Int, modifier: Modifier = Modifier) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(id) {
        if (message.isEmpty()) return@LaunchedEffect
        alpha.snapTo(1f)
        delay(1800)
        alpha.animateTo(0f, tween(600))
    }
    if (message.isEmpty()) return
    Box(
        modifier
            .graphicsLayer { this.alpha = alpha.value }
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xB3000000))
            .border(1.dp, TableColors.GoldDark, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(message, color = TableColors.Text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

// Direction each seat's card travels from: bottom, right, top, left.
private val DIRS = listOf(0f to 1f, 1f to 0f, 0f to -1f, -1f to 0f)
private val TILTS = listOf(-4f, 6f, 3f, -7f)

@Composable
fun TrickArea(trick: List<PlayedCard>, cardWidth: Dp, winner: Int?, modifier: Modifier = Modifier) {
    Box(modifier.size(cardWidth * 3.2f, cardWidth * 3f), contentAlignment = Alignment.Center) {
        trick.forEach { pc ->
            key(pc.card.id) { TrickCard(pc, cardWidth, winner == pc.player) }
        }
    }
}

@Composable
private fun TrickCard(pc: PlayedCard, cardWidth: Dp, isWinner: Boolean) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 260f)) }
    val cw = with(LocalDensity.current) { cardWidth.toPx() }
    val (dx, dy) = DIRS[pc.player]
    val restX = dx * cw * 0.95f
    val restY = dy * cw * 0.62f
    val fromX = dx * cw * 5f
    val fromY = dy * cw * 3.5f
    PlayingCard(
        pc.card,
        cardWidth,
        highlight = isWinner,
        modifier = Modifier
            .zIndex(if (isWinner) 10f else 1f)
            .graphicsLayer {
                val t = anim.value
                translationX = fromX + (restX - fromX) * t
                translationY = fromY + (restY - fromY) * t
                rotationZ = TILTS[pc.player]
                val sc = if (isWinner) 1.08f else 1f
                scaleX = sc
                scaleY = sc
            },
    )
}
