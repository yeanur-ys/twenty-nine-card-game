package com.cardtable.twentynine.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.cardtable.twentynine.engine.Ai
import com.cardtable.twentynine.engine.Card
import com.cardtable.twentynine.engine.Engine
import com.cardtable.twentynine.engine.GameState
import com.cardtable.twentynine.engine.PASS
import com.cardtable.twentynine.engine.Phase
import com.cardtable.twentynine.engine.Settings
import com.cardtable.twentynine.engine.partnerOf
import com.cardtable.twentynine.engine.teamOf
import kotlinx.coroutines.delay

private const val HUMAN = 0
private val LIVE = setOf(
    Phase.BIDDING, Phase.CHOOSE_TRUMP, Phase.DOUBLING, Phase.REDOUBLING, Phase.SINGLE_HAND, Phase.PLAY,
)

private fun fmt(n: Int) = if (n > 0) "+$n" else n.toString()

@Composable
fun GameScreen(settings: Settings, onExit: () -> Unit, onMatchEnd: (won: Boolean) -> Unit) {
    var s by remember { mutableStateOf(Engine.newMatch(settings)) }
    var selected by remember { mutableStateOf<Card?>(null) }
    var showLast by remember { mutableStateOf(false) }
    var confirmQuit by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    BackHandler { if (showLast) showLast = false else confirmQuit = true }

    // Drive the computer players, trick collection and redeals.
    LaunchedEffect(s) {
        when {
            s.phase == Phase.TRICK_END -> {
                delay(if (settings.fastAI) 700 else 1300)
                s = Engine.collectTrick(s)
            }
            s.phase == Phase.REDEAL -> {
                delay(2200)
                s = Engine.redeal(s)
            }
            s.phase in LIVE && s.turn != HUMAN -> {
                delay(if (settings.fastAI) 380 else 850)
                Ai.decide(s, s.turn)?.let { s = Ai.apply(s, s.turn, it) }
            }
        }
    }
    LaunchedEffect(s.turn, s.phase) { selected = null }
    LaunchedEffect(s.phase) { if (s.phase == Phase.MATCH_OVER) onMatchEnd(s.winnerTeam == 0) }

    val myTurn = s.turn == HUMAN && s.phase in LIVE
    val playing = myTurn && s.phase == Phase.PLAY
    val legal = if (playing) Engine.legalCards(s, HUMAN).toSet() else emptySet()
    val winner = if (s.phase == Phase.TRICK_END) Engine.trickWinner(s.trick, s.trump, s.trumpRevealed).player else null
    val contractSet = s.phase !in setOf(Phase.BIDDING, Phase.REDEAL)
    val lastTrick = s.tricks.lastOrNull()

    fun onCard(c: Card) {
        if (!playing || c !in legal) return
        if (selected == c) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            s = Engine.playCard(s, HUMAN, c)
            selected = null
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            selected = c
        }
    }

    @Composable
    fun SeatFor(p: Int, size: Dp) = Seat(
        seat = p,
        name = s.names[p],
        active = s.turn == p && s.phase in LIVE,
        isDealer = s.dealer == p,
        isBidder = contractSet && s.singleHand == null && s.bidder == p,
        bubble = s.bubbles[p] ?: when {
            s.singleHand == p -> "Single"
            s.sittingOut == p -> "Sitting out"
            else -> null
        },
        size = size,
        bubbleOnLeft = p == 1 || p == 3,
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(TableColors.Wood)
            .padding(6.dp),
    ) {
        val w = maxWidth
        val h = maxHeight
        val handW = min(min(76.dp, h * 0.2f), w * 0.6f / 5)
        val trickW = min(62.dp, h * 0.15f)
        val smallW = min(24.dp, h * 0.062f)
        val tableShape = RoundedCornerShape(36.dp)

        Box(
            Modifier
                .fillMaxSize()
                .clip(tableShape)
                .background(TableColors.FeltBrush)
                .border(3.dp, TableColors.GoldDark, tableShape),
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.7f)
                    .fillMaxHeight(0.72f)
                    .border(1.dp, TableColors.Gold.copy(alpha = 0.22f), RoundedCornerShape(50)),
            )

            // ── Score (top-left)
            InfoPanel(Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp)) {
                Label("MATCH  (to ±${settings.matchTarget})")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Us ", color = TableColors.Us, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    ScoreNum(s.matchScore[0])
                    Text("  |  ", color = TableColors.Muted)
                    ScoreNum(s.matchScore[1])
                    Text(" Them", color = TableColors.Them, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (s.phase in setOf(Phase.PLAY, Phase.TRICK_END, Phase.HAND_OVER, Phase.MATCH_OVER)) {
                    Spacer(Modifier.height(3.dp))
                    Label("POINTS THIS HAND")
                    Row {
                        Small("Us ${s.teamPoints[0]}", TableColors.Us)
                        Small("  ·  ", TableColors.Muted)
                        Small("Them ${s.teamPoints[1]}", TableColors.Them)
                    }
                }
            }

            // ── Contract (top-right)
            InfoPanel(Modifier.align(Alignment.TopEnd).padding(end = 50.dp, top = 8.dp)) {
                Label("HAND ${s.handNumber}")
                val single = s.singleHand
                when {
                    single != null -> {
                        Small("SINGLE HAND", TableColors.Gold)
                        Small("${s.names[single]} alone · no trump", TableColors.Text)
                        Small("Tricks won: ${s.tricks.count { it.winner == single }}/8", TableColors.Muted)
                    }
                    contractSet -> {
                        Text(
                            buildAnnotatedString {
                                append("Bid ")
                                withStyle(SpanStyle(color = TableColors.Gold, fontWeight = FontWeight.Black)) { append("${s.highBid}") }
                                append(" by ")
                                withStyle(SpanStyle(color = if (teamOf(s.bidder) == 0) TableColors.Us else TableColors.Them)) {
                                    append(s.names[s.bidder])
                                }
                                if (s.multiplier > 1) {
                                    withStyle(SpanStyle(color = TableColors.Danger, fontWeight = FontWeight.Black)) {
                                        append(if (s.multiplier == 2) "  ×2" else "  ×4")
                                    }
                                }
                            },
                            color = TableColors.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                        if (s.target != s.highBid) Small("Target ${s.target} (pair)", TableColors.Gold)
                        TrumpLine(s)
                    }
                    else -> Small(if (s.highBid > 0) "High bid ${s.highBid}" else "Bidding…", TableColors.Text)
                }
                if (lastTrick != null) {
                    Text(
                        "Last trick",
                        color = TableColors.Gold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, TableColors.GoldDark, RoundedCornerShape(8.dp))
                            .clickable { showLast = true }
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }

            // ── Exit
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 12.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0x73000000))
                    .clickable { confirmQuit = true },
                contentAlignment = Alignment.Center,
            ) { Text("✕", color = TableColors.Text, fontWeight = FontWeight.ExtraBold) }

            // ── Partner (top)
            Row(Modifier.align(Alignment.TopCenter).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SeatFor(2, 40.dp)
                Spacer(Modifier.width(8.dp))
                OpponentCards(s, 2, smallW)
            }

            // ── Opponents (left & right)
            Column(
                Modifier.align(Alignment.CenterStart).padding(start = 12.dp).offset(y = h * 0.02f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SeatFor(3, 42.dp)
                Spacer(Modifier.height(4.dp))
                OpponentCards(s, 3, smallW)
            }
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).offset(y = h * 0.02f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SeatFor(1, 42.dp)
                Spacer(Modifier.height(4.dp))
                OpponentCards(s, 1, smallW)
            }

            // ── Trick
            TrickArea(s.trick, trickW, winner, Modifier.align(Alignment.Center).offset(y = -handW * 0.45f))

            Toast(s.message, s.messageId, Modifier.align(Alignment.BottomCenter).padding(bottom = handW * 1.42f + 30.dp))

            // ── You
            Box(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 8.dp)) { SeatFor(HUMAN, 42.dp) }

            // ── Your hidden trump card (only you can see it)
            val myTrumpCard = s.trumpCard
            if (s.trumpHidden && s.bidder == HUMAN && myTrumpCard != null) {
                Column(
                    Modifier.align(Alignment.BottomStart).padding(start = 92.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("TRUMP", color = TableColors.Gold, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    PlayingCard(myTrumpCard, smallW * 1.6f, highlight = true, modifier = Modifier.alpha(0.9f))
                    Text("face down", color = TableColors.Muted, fontSize = 8.sp)
                }
            }

            // ── Your hand
            val hand = s.hands[HUMAN]
            val areaW = w * 0.58f
            val step = if (hand.size > 1) min(handW + 6.dp, (areaW - handW) / (hand.size - 1)) else 0.dp
            val handWidth = handW + step * (hand.size - 1).coerceAtLeast(0)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(handWidth, handW * 1.42f + 20.dp),
            ) {
                hand.forEachIndexed { i, c ->
                    key(c.id) {
                        val isLegal = c in legal
                        val lift by animateDpAsState(
                            when {
                                selected == c -> 20.dp
                                playing && isLegal -> 6.dp
                                else -> 0.dp
                            },
                            label = "lift",
                        )
                        PlayingCard(
                            c, handW,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = step * i, y = -lift)
                                .clickable(remember { MutableInteractionSource() }, indication = null) { onCard(c) },
                            dim = (playing && !isLegal) || s.sittingOut == HUMAN,
                            highlight = selected == c,
                        )
                    }
                }
            }

            // ── Your actions during play
            if (playing) {
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val mustShow = legal.isEmpty() && Engine.canRevealTrump(s, HUMAN)
                    Text(
                        when {
                            mustShow -> "Show your trump card"
                            selected != null -> "Tap again to play"
                            else -> "Your turn"
                        },
                        color = TableColors.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp,
                    )
                    if (Engine.canRevealTrump(s, HUMAN)) {
                        TableButton(
                            if (s.bidder == HUMAN) "Show Trump" else "Call Trump",
                            { s = Engine.revealTrump(s, HUMAN) }, small = true,
                        )
                    }
                    if (Engine.canDeclarePair(s, HUMAN)) {
                        TableButton("Show Pair", { s = Engine.declarePair(s, HUMAN) }, style = ButtonStyle.Dark, small = true)
                    }
                }
            }

            val panelPos = Modifier.align(Alignment.TopCenter).padding(top = h * 0.2f)
            if (myTurn) {
                when (s.phase) {
                    Phase.BIDDING -> BidPanel(s, panelPos) { s = Engine.placeBid(s, HUMAN, it) }
                    Phase.CHOOSE_TRUMP -> TrumpPanel(
                        s, panelPos,
                        onCard = { s = Engine.chooseTrumpCard(s, it) },
                        onSeventh = { s = Engine.chooseSeventhCard(s) },
                    )
                    Phase.DOUBLING -> YesNoPanel(
                        panelPos,
                        title = "Double?",
                        text = "${s.names[s.bidder]} bid ${s.highBid}. Double if you think they will fail — " +
                            "the hand then scores ±2 (±4 if they redouble).",
                        yes = "Double", no = "No",
                    ) { s = Engine.answerDouble(s, HUMAN, it) }
                    Phase.REDOUBLING -> YesNoPanel(
                        panelPos,
                        title = "Redouble?",
                        text = "${s.names[s.doubledBy ?: 0]} doubled your team's bid of ${s.highBid}. " +
                            "Redouble to make the hand worth ±4.",
                        yes = "Redouble", no = "No",
                    ) { s = Engine.answerRedouble(s, HUMAN, it) }
                    Phase.SINGLE_HAND -> YesNoPanel(
                        panelPos,
                        title = "Play a single hand?",
                        text = "Play alone with no trump while ${s.names[partnerOf(HUMAN)]} sits out. " +
                            "You lead every trick and must win all 8: +3, or −3 the moment you lose one." +
                            if (s.multiplier > 1) " Doubles are cancelled." else "",
                        yes = "Play single", no = "No, play normally",
                    ) { s = Engine.answerSingle(s, HUMAN, it) }
                    else -> {}
                }
            }

            // ── Redeal notice
            if (s.phase == Phase.REDEAL) {
                Panel(panelPos) {
                    Title("Redeal")
                    Small(s.redealReason ?: "", TableColors.Text)
                    Small("${s.names[s.dealer]} deals again…", TableColors.Muted)
                }
            }

            // ── Last trick viewer
            if (showLast && lastTrick != null) {
                Scrim(onTap = { showLast = false }) {
                    Panel {
                        Title("Last trick")
                        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            lastTrick.cards.forEach { pc ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    PlayingCard(pc.card, trickW, highlight = pc.player == lastTrick.winner)
                                    Small(s.names[pc.player], TableColors.Muted)
                                }
                            }
                        }
                        Small("Won by ${s.names[lastTrick.winner]} · ${lastTrick.points} pts", TableColors.Text)
                        Small("Tap anywhere to close", TableColors.Muted)
                    }
                }
            }

            // ── Hand / match result
            if ((s.phase == Phase.HAND_OVER || s.phase == Phase.MATCH_OVER) && s.lastResult != null) {
                Scrim {
                    ResultPanel(
                        s,
                        onNext = { s = Engine.nextHand(s) },
                        onRestart = { s = Engine.newMatch(settings) },
                        onExit = onExit,
                    )
                }
            }
        }
    }

    if (confirmQuit) {
        AlertDialog(
            onDismissRequest = { confirmQuit = false },
            title = { Text("Leave the table?") },
            text = { Text("This match will not be saved.") },
            confirmButton = { TextButton(onClick = { confirmQuit = false; onExit() }) { Text("Leave") } },
            dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text("Keep playing") } },
            containerColor = TableColors.Panel,
            titleContentColor = TableColors.Gold,
            textContentColor = TableColors.Text,
        )
    }
}

// ───────────────────────── pieces ─────────────────────────

@Composable
private fun OpponentCards(s: GameState, p: Int, smallW: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CardFan(s.hands[p].size, smallW, Modifier.alpha(if (s.sittingOut == p) 0.35f else 1f))
        // the bidder's face-down trump card, set apart
        if (s.trumpHidden && s.bidder == p) {
            Spacer(Modifier.width(4.dp))
            PlayingCard(null, smallW, faceDown = true, highlight = true)
        }
    }
}

@Composable
private fun TrumpLine(s: GameState) {
    val trump = s.trump ?: return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Small("Trump ", TableColors.Text)
        when {
            s.trumpRevealed -> Text(
                trump.symbol + " " + trump.title,
                color = if (trump.isRed) Color(0xFFFF6B6B) else Color.White,
                fontSize = 14.sp, fontWeight = FontWeight.Bold,
            )
            s.bidder == HUMAN -> {
                Text(trump.symbol, color = if (trump.isRed) Color(0xFFFF6B6B) else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Small(" (hidden)", TableColors.Muted)
            }
            else -> HiddenTrump()
        }
        if (s.usedSeventhCard) Small("  7th card", TableColors.Muted)
    }
}

@Composable
private fun ScoreNum(n: Int) =
    Text(fmt(n), color = TableColors.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif)

@Composable
private fun InfoPanel(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .widthIn(min = 130.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TableColors.Panel)
            .border(1.dp, TableColors.Gold.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) { content() }
}

@Composable
private fun Label(text: String) =
    Text(text, color = TableColors.Gold, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)

@Composable
private fun Small(text: String, color: Color) =
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)

@Composable
private fun Title(text: String) =
    Text(text, color = TableColors.Gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif)

@Composable
private fun HiddenTrump() {
    Box(
        Modifier
            .size(18.dp, 22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(TableColors.CardBack)
            .border(1.dp, TableColors.Gold, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) { Text("?", color = TableColors.Gold, fontWeight = FontWeight.Black, fontSize = 12.sp) }
}

@Composable
private fun Scrim(onTap: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x8C000000))
            .clickable(remember { MutableInteractionSource() }, indication = null) { onTap?.invoke() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun BidPanel(s: GameState, modifier: Modifier, onBid: (Int) -> Unit) {
    val mode = Engine.bidMode(s)
    Panel(modifier) {
        if (mode == Engine.BidMode.RESPOND) {
            val c = s.challenger ?: 0
            Title("${s.names[c]} bids ${s.highBid}")
            Small("You opened earlier, so you may HOLD at ${s.highBid} or pass.", TableColors.Text)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TableButton("Hold ${s.highBid}", { onBid(s.highBid) })
                TableButton("Pass", { onBid(PASS) }, style = ButtonStyle.Danger)
            }
            return@Panel
        }
        Title(if (mode == Engine.BidMode.OPEN) "Open the bidding" else "Your bid")
        Small(
            s.holder?.let { "${s.names[it]} holds ${s.highBid} — bid higher or pass" } ?: "Minimum 16 · or pass",
            TableColors.Text,
        )
        Spacer(Modifier.height(8.dp))
        val min = Engine.minBidNow(s)
        (16..s.settings.maxBid).toList().chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                row.forEach { v -> BidChip(v, enabled = v >= min) { onBid(v) } }
            }
        }
        TableButton("Pass", { onBid(PASS) }, style = ButtonStyle.Danger, small = true)
    }
}

@Composable
private fun BidChip(v: Int, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .size(42.dp, 34.dp)
            .clip(shape)
            .background(if (enabled) TableColors.Cream else TableColors.Cream.copy(alpha = 0.2f))
            .border(1.dp, TableColors.GoldDark, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text("$v", color = TableColors.Wood, fontWeight = FontWeight.Black, fontSize = 15.sp, fontFamily = FontFamily.Serif)
    }
}

@Composable
private fun TrumpPanel(s: GameState, modifier: Modifier, onCard: (Card) -> Unit, onSeventh: () -> Unit) {
    Panel(modifier) {
        Title("Choose your trump card")
        Small(
            "You won at ${s.highBid}. Tap one card to place face down — its suit becomes trump.\n" +
                "It leaves your hand until someone calls for trump.",
            TableColors.Text,
        )
        Row(
            Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            s.hands[HUMAN].forEach { c ->
                PlayingCard(c, 54.dp, modifier = Modifier.clickable { onCard(c) })
            }
            if (s.settings.seventhCard) {
                Spacer(Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PlayingCard(null, 54.dp, faceDown = true, modifier = Modifier.clickable { onSeventh() })
                    Text("7th card", color = TableColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun YesNoPanel(modifier: Modifier, title: String, text: String, yes: String, no: String, onAnswer: (Boolean) -> Unit) {
    Panel(modifier.widthIn(max = 460.dp)) {
        Title(title)
        Small(text, TableColors.Text)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TableButton(yes, { onAnswer(true) })
            TableButton(no, { onAnswer(false) }, style = ButtonStyle.Dark)
        }
    }
}

@Composable
private fun ResultPanel(s: GameState, onNext: () -> Unit, onRestart: () -> Unit, onExit: () -> Unit) {
    val r = s.lastResult!!
    val ours = r.team == 0
    val over = s.phase == Phase.MATCH_OVER
    val weWon = s.winnerTeam == 0
    Panel(Modifier.widthIn(min = 320.dp)) {
        if (over) {
            Text(
                if (weWon) "🏆 You win the match!" else "Match lost",
                color = if (weWon) TableColors.Gold else TableColors.Danger,
                fontSize = 24.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Serif,
            )
        } else {
            Title("Hand ${s.handNumber} result")
        }
        Spacer(Modifier.height(6.dp))
        if (r.singleCaller != null) {
            Small("${s.names[r.singleCaller]} (${if (ours) "Us" else "Them"}) played a single hand", TableColors.Text)
            Text(
                if (r.success) "All 8 tricks — Single made ✓" else "Lost a trick — Single failed ✗",
                color = if (r.success) TableColors.Success else TableColors.Danger,
                fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 6.dp),
            )
        } else {
            Small(
                "${s.names[r.bidder]} (${if (ours) "Us" else "Them"}) bid ${r.bid}" +
                    if (r.target != r.bid) " · target ${r.target} after pair" else "",
                TableColors.Text,
            )
            Text(
                "${r.pointsMade} points — ${if (r.success) "Bid made ✓" else "Bid failed ✗"}",
                color = if (r.success) TableColors.Success else TableColors.Danger,
                fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 6.dp),
            )
        }
        r.notes.forEach { Small(it, TableColors.Muted) }
        Small("${if (ours) "Us" else "Them"} ${fmt(r.change).replace("-", "−")}", TableColors.Text)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("Us ${fmt(s.matchScore[0])}", color = TableColors.Us, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif)
            Text("Them ${fmt(s.matchScore[1])}", color = TableColors.Them, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif)
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (over) {
                TableButton("Play again", onRestart)
                TableButton("Home", onExit, style = ButtonStyle.Dark)
            } else {
                TableButton("Next hand", onNext)
            }
        }
    }
}
