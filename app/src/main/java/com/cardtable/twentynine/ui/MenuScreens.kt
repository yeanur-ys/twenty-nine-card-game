package com.cardtable.twentynine.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardtable.twentynine.engine.Card
import com.cardtable.twentynine.engine.Rank
import com.cardtable.twentynine.engine.Settings
import com.cardtable.twentynine.engine.Suit

data class Stats(val won: Int = 0, val lost: Int = 0)

@Composable
private fun TableBackground(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(36.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(TableColors.Wood)
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(TableColors.FeltBrush)
                .border(3.dp, TableColors.GoldDark, shape),
        ) { content() }
    }
}

@Composable
fun HomeScreen(stats: Stats, playerName: String, onPlay: () -> Unit, onRules: () -> Unit, onSettings: () -> Unit) {
    TableBackground {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            // Title + fanned jacks
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(200.dp, 120.dp), contentAlignment = Alignment.BottomCenter) {
                    val jacks = listOf(Suit.CLUBS, Suit.DIAMONDS, Suit.SPADES, Suit.HEARTS)
                    jacks.forEachIndexed { i, suit ->
                        val angle = -24f + i * 16f
                        PlayingCard(
                            Card(suit, Rank.JACK), 60.dp,
                            modifier = Modifier
                                .offset(x = ((i - 1.5f) * 26).dp, y = (kotlin.math.abs(i - 1.5f) * 6).dp)
                                .rotate(angle),
                        )
                    }
                }
                Text(
                    "29",
                    color = TableColors.Gold,
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Serif,
                    lineHeight = 66.sp,
                )
                Text(
                    "TWENTY-NINE",
                    color = TableColors.Cream,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 6.sp,
                )
                Text(Suit.entries.joinToString(" ") { it.symbol }, color = TableColors.Gold.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Welcome, $playerName", color = TableColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                TableButton("Play", onPlay, modifier = Modifier.width(220.dp))
                TableButton("How to play", onRules, modifier = Modifier.width(220.dp), style = ButtonStyle.Dark)
                TableButton("Settings", onSettings, modifier = Modifier.width(220.dp), style = ButtonStyle.Dark)
                Text(
                    "Matches won ${stats.won} · lost ${stats.lost}",
                    color = TableColors.Muted,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun ScreenFrame(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    TableBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TableButton("‹ Back", onBack, style = ButtonStyle.Dark, small = true)
                Spacer(Modifier.width(16.dp))
                Text(title, color = TableColors.Gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif)
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(TableColors.Panel)
                    .border(1.dp, TableColors.Gold.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
            ) { content() }
        }
    }
}

private val RULES = listOf(
    "The deck" to "32 cards: J, 9, A, 10, K, Q, 8, 7 in each suit, ranked in that order (Jack highest). " +
        "Points: Jack 3, Nine 2, Ace 1, Ten 1 — 28 in all (29 if the last-trick point is on).",
    "Teams & deal" to "You and your partner (top) play the two players at your sides. Play goes anti-clockwise. " +
        "Everyone gets 4 cards, bids, then receives 4 more. The deal moves one seat each hand.",
    "Bidding" to "The player after the dealer opens with 16 or more, or passes. Each later player in turn challenges " +
        "the current holder: the challenger must bid higher, and the holder (who spoke earlier) may HOLD at the same " +
        "number or pass. Whoever is left after everyone has had a turn wins. A pass is final. If all four pass, the cards are redealt.",
    "Trump card" to "The winning bidder places one of their 4 cards face down — its suit is trump, kept secret. " +
        "That card is out of their hand until trump is called. Or, with the 7th-card option, the 7th card dealt to " +
        "the bidder becomes the face-down trump card.",
    "Double & redouble" to "After the trump is set, each opponent may double (hand worth ±2). If doubled, the bidding " +
        "team may redouble (±4).",
    "Single hand" to "Before the first lead, any player may play alone: no trump, partner sits out, the lone player " +
        "leads every trick and must win all 8. +3 if they do; −3 as soon as they lose a trick. Doubles are cancelled.",
    "Following suit" to "You must follow the suit led. If you can't, you may call for trump: the bidder shows the " +
        "face-down card, everyone learns the trump, and you must play a trump if you have one. The bidder may call it " +
        "the same way, and must show it when it is the only card they have left. Until trump is shown, trumps don't beat other suits.",
    "Winning tricks" to "The highest trump wins; with no trump, the highest card of the suit led. The winner leads next.",
    "Pair" to "After trump is shown, a player holding the trump King and Queen may show the Pair once their team has won " +
        "a trick. Bidding team: target −4 (not below 16). Other team: target +4 (not above the maximum).",
    "Scoring" to "If the bidding team reaches its target it scores +1, otherwise −1 (×2 doubled, ×4 redoubled). " +
        "First team to the match target (default +6) wins; a team falling to −6 loses.",
    "Redeals" to "Cards are redealt if everyone passes, if a player's first 4 cards have no points (option), if the " +
        "opponents hold no trumps, or if the 7th card turns out to be the bidder's only trump (option).",
    "Optional extras" to "Settings can also add: 1 point for the last trick (bids up to 29), +1/−1 for winning all or no " +
        "tricks, and −1 extra if the bidding team takes less than half its target.",
)

@Composable
fun RulesScreen(onBack: () -> Unit) {
    ScreenFrame("How to play 29", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            RULES.forEach { (head, body) ->
                Text(head, color = TableColors.Gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif)
                Text(body, color = TableColors.Text, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(bottom = 12.dp))
            }
        }
    }
}

@Composable
fun SettingsScreen(settings: Settings, onChange: (Settings) -> Unit, onBack: () -> Unit) {
    ScreenFrame("Settings", onBack) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = settings.playerName,
                onValueChange = { onChange(settings.copy(playerName = it.take(12))) },
                label = { Text("Your name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TableColors.Text,
                    unfocusedTextColor = TableColors.Text,
                    focusedBorderColor = TableColors.Gold,
                    unfocusedBorderColor = TableColors.GoldDark,
                    focusedLabelColor = TableColors.Gold,
                    unfocusedLabelColor = TableColors.Muted,
                    cursorColor = TableColors.Gold,
                ),
                modifier = Modifier.width(280.dp),
            )
            Section("Game rules")
            ToggleRow("Pair — K + Q of trump changes the target by 4", settings.pairRule) {
                onChange(settings.copy(pairRule = it))
            }
            ToggleRow("Double & redouble (×2 / ×4)", settings.doubling) { onChange(settings.copy(doubling = it)) }
            ToggleRow("Single hand (play alone, ±3)", settings.singleHand) { onChange(settings.copy(singleHand = it)) }
            ToggleRow("7th card trump option", settings.seventhCard) { onChange(settings.copy(seventhCard = it)) }
            ToggleRow("Redeal when first 4 cards have no points", settings.noPointRedeal) {
                onChange(settings.copy(noPointRedeal = it))
            }
            ToggleRow("Cancel hand if opponents have no trumps / 7th card is the only trump", settings.cancelRules) {
                onChange(settings.copy(cancelRules = it))
            }
            Section("Scoring extras")
            ToggleRow("Last trick worth 1 point (29 total, bids to 29)", settings.lastTrickPoint) {
                onChange(settings.copy(lastTrickPoint = it))
            }
            ToggleRow("All 8 tricks +1 / no tricks −1", settings.allTricksBonus) { onChange(settings.copy(allTricksBonus = it)) }
            ToggleRow("Under half the target −1 extra", settings.halfBidPenalty) { onChange(settings.copy(halfBidPenalty = it)) }
            Section("Game")
            ToggleRow("Fast computer players", settings.fastAI) { onChange(settings.copy(fastAI = it)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Match target", color = TableColors.Text, fontSize = 14.sp, modifier = Modifier.width(150.dp))
                listOf(4, 6, 10).forEach { t ->
                    val on = settings.matchTarget == t
                    val shape = RoundedCornerShape(50)
                    Text(
                        "±$t",
                        color = if (on) TableColors.Wood else TableColors.Text,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(shape)
                            .background(if (on) TableColors.Gold else TableColors.Wood)
                            .border(1.dp, TableColors.Gold, shape)
                            .clickable { onChange(settings.copy(matchTarget = t)) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            Text(
                "Changes apply to the next match.",
                color = TableColors.Muted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun Section(title: String) =
    Text(title.uppercase(), color = TableColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(
            checked = value,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TableColors.Wood,
                checkedTrackColor = TableColors.Gold,
                uncheckedThumbColor = TableColors.Muted,
                uncheckedTrackColor = TableColors.Wood,
                uncheckedBorderColor = TableColors.GoldDark,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Text(label, color = TableColors.Text, fontSize = 14.sp)
    }
}
