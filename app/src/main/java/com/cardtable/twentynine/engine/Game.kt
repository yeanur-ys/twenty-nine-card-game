package com.cardtable.twentynine.engine

/*
 * Twenty-Nine rules engine.
 *
 * Seats: 0 = you (bottom), 1 = right, 2 = partner (top), 3 = left.
 * Play goes 0 → 1 → 2 → 3 (anti-clockwise around the table).
 * Team 0 = seats 0 & 2 ("Us"), Team 1 = seats 1 & 3 ("Them").
 *
 * Hand flow:
 *   deal 4 each → BIDDING (pairwise, earlier bidder may "hold") → CHOOSE_TRUMP
 *   (face-down trump card or 7th card) → deal 4 more → cancellation checks →
 *   DOUBLING → REDOUBLING → SINGLE_HAND offers → PLAY → HAND_OVER / MATCH_OVER.
 *   Any redeal goes through the REDEAL phase (same dealer deals again).
 */

const val MIN_BID = 16
const val PASS = 0

enum class Phase {
    BIDDING, CHOOSE_TRUMP, DOUBLING, REDOUBLING, SINGLE_HAND,
    PLAY, TRICK_END, REDEAL, HAND_OVER, MATCH_OVER,
}

data class Settings(
    val playerName: String = "You",
    val matchTarget: Int = 6,
    val fastAI: Boolean = false,
    /** K + Q of trump changes the target by 4. */
    val pairRule: Boolean = true,
    /** Opponents may double (×2) and the bidding side may then redouble (×4). */
    val doubling: Boolean = true,
    /** Any player may play alone, no trump, needing all 8 tricks (±3). */
    val singleHand: Boolean = true,
    /** The bidder may make the 7th card dealt to them the trump card. */
    val seventhCard: Boolean = true,
    /** The team taking the last trick gets 1 extra point (29 in total). */
    val lastTrickPoint: Boolean = false,
    /** Bidding team gets +1 extra for all 8 tricks, −1 extra for none. */
    val allTricksBonus: Boolean = false,
    /** Bidding team loses 1 extra if it took less than half its target. */
    val halfBidPenalty: Boolean = false,
    /** Redeal if any player's first 4 cards hold no points. */
    val noPointRedeal: Boolean = true,
    /** Cancel the hand if the opponents hold no trumps, or the 7th card is the bidder's only trump. */
    val cancelRules: Boolean = true,
) {
    val totalPoints: Int get() = if (lastTrickPoint) 29 else 28
    val maxBid: Int get() = totalPoints
}

data class PlayedCard(val player: Int, val card: Card)

data class TrickRecord(val cards: List<PlayedCard>, val winner: Int, val points: Int)

data class PairInfo(val player: Int, val team: Int)

data class HandResult(
    /** Team whose match score changed. */
    val team: Int,
    val change: Int,
    val bidder: Int,
    val bid: Int,
    val target: Int,
    val pointsMade: Int,
    val success: Boolean,
    val multiplier: Int,
    val singleCaller: Int?,
    val notes: List<String>,
)

data class GameState(
    val settings: Settings,
    val names: List<String>,
    val phase: Phase = Phase.BIDDING,
    val handNumber: Int = 0,
    val dealer: Int = 3,
    val turn: Int = 0,
    val hands: List<List<Card>> = List(4) { emptyList() },
    val stock: List<Card> = emptyList(),

    // ── bidding: the holder defends against each later player in turn
    val bidOrder: List<Int> = emptyList(),
    /** Index in [bidOrder] of the player currently challenging (or opening). */
    val bidPos: Int = 0,
    val holder: Int? = null,
    val challenger: Int? = null,
    /** True when the holder must answer the challenger's bid (hold or pass). */
    val awaitingHolder: Boolean = false,
    val highBid: Int = 0,
    val bubbles: List<String?> = List(4) { null },

    // ── contract
    val bidder: Int = 0,
    val target: Int = 0,
    val trump: Suit? = null,
    /** The bidder's face-down trump card. Not part of their hand until revealed. */
    val trumpCard: Card? = null,
    val usedSeventhCard: Boolean = false,
    val trumpRevealed: Boolean = false,
    val revealedBy: Int? = null,
    /** The player who called for trump in this trick must play a trump if they can. */
    val mustTrump: Int? = null,
    val pair: PairInfo? = null,
    val multiplier: Int = 1,
    val doubledBy: Int? = null,
    val redoubledBy: Int? = null,
    /** Players still to be asked in DOUBLING / REDOUBLING / SINGLE_HAND. */
    val askQueue: List<Int> = emptyList(),
    val singleHand: Int? = null,

    // ── tricks
    val leader: Int = 0,
    val trick: List<PlayedCard> = emptyList(),
    val tricks: List<TrickRecord> = emptyList(),
    val teamPoints: List<Int> = listOf(0, 0),
    val tricksWon: List<Int> = listOf(0, 0),

    // ── match
    val matchScore: List<Int> = listOf(0, 0),
    val lastResult: HandResult? = null,
    val winnerTeam: Int? = null,
    val redealReason: String? = null,
    val message: String = "",
    val messageId: Int = 0,
) {
    val trumpHidden: Boolean get() = trumpCard != null && !trumpRevealed
    val sittingOut: Int? get() = singleHand?.let { partnerOf(it) }
    val playersInTrick: Int get() = if (singleHand != null) 3 else 4
}

fun teamOf(p: Int) = p % 2
fun partnerOf(p: Int) = (p + 2) % 4
fun nextSeat(p: Int) = (p + 1) % 4

private fun <T> List<T>.with(i: Int, v: T): List<T> = toMutableList().also { it[i] = v }
private fun GameState.say(msg: String) = copy(message = msg, messageId = messageId + 1)

val AI_NAMES = listOf("Rafi", "Mitu", "Sabbir")

object Engine {

    fun newMatch(settings: Settings): GameState {
        val names = listOf(settings.playerName.ifBlank { "You" }) + AI_NAMES
        return dealHand(GameState(settings = settings, names = names), rotateDealer = true)
    }

    fun nextHand(s: GameState) = dealHand(s, rotateDealer = true)

    /** After a cancelled hand the same dealer deals again. */
    fun redeal(s: GameState) = if (s.phase == Phase.REDEAL) dealHand(s, rotateDealer = false) else s

    fun dealHand(prev: GameState, rotateDealer: Boolean, deck: List<Card> = fullDeck().shuffled()): GameState {
        val dealer = if (rotateDealer) nextSeat(prev.dealer) else prev.dealer
        val order = (1..4).map { (dealer + it) % 4 }
        val hands = MutableList(4) { emptyList<Card>() }
        order.forEachIndexed { i, p -> hands[p] = sortHand(deck.subList(i * 4, i * 4 + 4)) }
        val s = prev.copy(
            phase = Phase.BIDDING,
            handNumber = prev.handNumber + if (rotateDealer) 1 else 0,
            dealer = dealer,
            hands = hands,
            stock = deck.drop(16),
            bidOrder = order,
            bidPos = 0,
            holder = null,
            challenger = null,
            awaitingHolder = false,
            highBid = 0,
            bubbles = List(4) { null },
            bidder = order[0],
            target = 0,
            trump = null,
            trumpCard = null,
            usedSeventhCard = false,
            trumpRevealed = false,
            revealedBy = null,
            mustTrump = null,
            pair = null,
            multiplier = 1,
            doubledBy = null,
            redoubledBy = null,
            askQueue = emptyList(),
            singleHand = null,
            trick = emptyList(),
            tricks = emptyList(),
            teamPoints = listOf(0, 0),
            tricksWon = listOf(0, 0),
            turn = order[0],
            leader = order[0],
            redealReason = null,
        )
        if (s.settings.noPointRedeal) {
            val empty = order.firstOrNull { s.hands[it].points() == 0 }
            if (empty != null) return toRedeal(s, "${s.names[empty]} has no point cards")
        }
        return s.say("${s.names[dealer]} dealt · ${s.names[order[0]]} bids first")
    }

    private fun toRedeal(s: GameState, reason: String) =
        s.copy(phase = Phase.REDEAL, redealReason = reason).say("$reason — redeal")

    // ───────────── Bidding ─────────────

    enum class BidMode { OPEN, CHALLENGE, RESPOND }

    fun bidMode(s: GameState): BidMode = when {
        s.awaitingHolder -> BidMode.RESPOND
        s.holder == null -> BidMode.OPEN
        else -> BidMode.CHALLENGE
    }

    /** The lowest number the current player may bid (RESPOND: the number to hold at). */
    fun minBidNow(s: GameState): Int = when (bidMode(s)) {
        BidMode.OPEN -> MIN_BID
        BidMode.CHALLENGE -> s.highBid + 1
        BidMode.RESPOND -> s.highBid
    }

    fun isValidBid(s: GameState, value: Int): Boolean {
        if (value == PASS) return true
        return when (bidMode(s)) {
            BidMode.RESPOND -> value == s.highBid
            else -> value in minBidNow(s)..s.settings.maxBid
        }
    }

    fun placeBid(prev: GameState, p: Int, value: Int): GameState {
        if (prev.phase != Phase.BIDDING || prev.turn != p || !isValidBid(prev, value)) return prev
        val name = prev.names[p]
        return when (bidMode(prev)) {
            BidMode.OPEN -> {
                if (value == PASS) {
                    val s = prev.copy(bubbles = prev.bubbles.with(p, "Pass"), bidPos = prev.bidPos + 1)
                    if (s.bidPos >= 4) toRedeal(s, "Everyone passed")
                    else s.copy(turn = s.bidOrder[s.bidPos]).say("$name passed")
                } else {
                    advanceBidding(
                        prev.copy(holder = p, highBid = value, bubbles = prev.bubbles.with(p, "$value"), bidPos = prev.bidPos + 1)
                            .say("$name bids $value"),
                    )
                }
            }
            BidMode.CHALLENGE -> {
                if (value == PASS) {
                    advanceBidding(prev.copy(bubbles = prev.bubbles.with(p, "Pass"), bidPos = prev.bidPos + 1).say("$name passed"))
                } else {
                    prev.copy(
                        highBid = value,
                        challenger = p,
                        awaitingHolder = true,
                        turn = prev.holder!!,
                        bubbles = prev.bubbles.with(p, "$value"),
                    ).say("$name bids $value")
                }
            }
            BidMode.RESPOND -> {
                val c = prev.challenger!!
                if (value == PASS) {
                    // holder drops out; the challenger now holds the bid
                    advanceBidding(
                        prev.copy(
                            holder = c, challenger = null, awaitingHolder = false,
                            bubbles = prev.bubbles.with(p, "Pass"), bidPos = prev.bidPos + 1,
                        ).say("$name passed"),
                    )
                } else {
                    val s = prev.copy(awaitingHolder = false, bubbles = prev.bubbles.with(p, "Hold ${prev.highBid}"))
                        .say("$name holds ${prev.highBid}")
                    if (s.highBid >= s.settings.maxBid) {
                        // the challenger cannot go higher: they are out
                        advanceBidding(s.copy(challenger = null, bidPos = s.bidPos + 1, bubbles = s.bubbles.with(c, "Pass")))
                    } else {
                        s.copy(turn = c)
                    }
                }
            }
        }
    }

    private fun advanceBidding(s: GameState): GameState {
        val h = s.holder ?: return s
        if (s.bidPos >= 4 || s.highBid >= s.settings.maxBid) {
            return s.copy(
                bidder = h, target = s.highBid, phase = Phase.CHOOSE_TRUMP, turn = h,
                challenger = null, awaitingHolder = false, bubbles = List(4) { null },
            ).say("${s.names[h]} wins the bid at ${s.highBid}")
        }
        return s.copy(turn = s.bidOrder[s.bidPos], challenger = null)
    }

    // ───────────── Trump ─────────────

    /** Bidder lays one of their 4 cards face down; its suit is trump. */
    fun chooseTrumpCard(prev: GameState, card: Card): GameState {
        if (prev.phase != Phase.CHOOSE_TRUMP || card !in prev.hands[prev.bidder]) return prev
        val s = prev.copy(trumpCard = card, trump = card.suit, hands = prev.hands.with(prev.bidder, prev.hands[prev.bidder] - card))
        return dealRest(s, seventh = false)
    }

    /** Bidder takes the 7th card dealt to them, unseen, as the face-down trump card. */
    fun chooseSeventhCard(prev: GameState): GameState {
        if (prev.phase != Phase.CHOOSE_TRUMP || !prev.settings.seventhCard) return prev
        return dealRest(prev, seventh = true)
    }

    private fun dealRest(prev: GameState, seventh: Boolean): GameState {
        val hands = prev.hands.toMutableList()
        var trumpCard = prev.trumpCard
        prev.bidOrder.forEachIndexed { i, p ->
            val batch = prev.stock.subList(i * 4, i * 4 + 4)
            if (seventh && p == prev.bidder) {
                trumpCard = batch[2] // 4 + 3 = the 7th card dealt to the bidder
                hands[p] = hands[p] + (batch - batch[2])
            } else {
                hands[p] = hands[p] + batch
            }
        }
        val trump = trumpCard!!.suit
        val bidder = prev.bidder
        for (p in 0 until 4) hands[p] = sortHand(hands[p], if (p == bidder) trump else null)
        val s = prev.copy(
            trump = trump,
            trumpCard = trumpCard,
            usedSeventhCard = seventh,
            hands = hands,
            stock = emptyList(),
        ).say(if (seventh) "${prev.names[bidder]} took the 7th card as trump" else "${prev.names[bidder]} set a hidden trump")

        if (s.settings.cancelRules) {
            if (seventh && hands[bidder].none { it.suit == trump }) {
                return toRedeal(s, "The 7th card was ${prev.names[bidder]}'s only trump")
            }
            val oppHaveTrump = (0 until 4).filter { teamOf(it) != teamOf(bidder) }.any { p -> hands[p].any { it.suit == trump } }
            if (!oppHaveTrump) return toRedeal(s, "The opponents hold no trumps")
        }
        return startDoubling(s)
    }

    // ───────────── Double / redouble / single hand ─────────────

    private fun startDoubling(s: GameState): GameState {
        if (!s.settings.doubling) return startSingleOffers(s)
        val q = listOf(nextSeat(s.bidder), (s.bidder + 3) % 4)
        return s.copy(phase = Phase.DOUBLING, askQueue = q, turn = q.first())
    }

    fun answerDouble(prev: GameState, p: Int, yes: Boolean): GameState {
        if (prev.phase != Phase.DOUBLING || prev.turn != p) return prev
        if (yes) {
            val q = listOf(prev.bidder, partnerOf(prev.bidder))
            return prev.copy(
                multiplier = 2, doubledBy = p, phase = Phase.REDOUBLING, askQueue = q, turn = q.first(),
                bubbles = prev.bubbles.with(p, "Double!"),
            ).say("${prev.names[p]} doubles! (×2)")
        }
        val rest = prev.askQueue.drop(1)
        return if (rest.isEmpty()) startSingleOffers(prev.copy(askQueue = rest)) else prev.copy(askQueue = rest, turn = rest.first())
    }

    fun answerRedouble(prev: GameState, p: Int, yes: Boolean): GameState {
        if (prev.phase != Phase.REDOUBLING || prev.turn != p) return prev
        if (yes) {
            return startSingleOffers(
                prev.copy(multiplier = 4, redoubledBy = p, askQueue = emptyList(), bubbles = prev.bubbles.with(p, "Redouble!"))
                    .say("${prev.names[p]} redoubles! (×4)"),
            )
        }
        val rest = prev.askQueue.drop(1)
        return if (rest.isEmpty()) startSingleOffers(prev.copy(askQueue = rest)) else prev.copy(askQueue = rest, turn = rest.first())
    }

    private fun startSingleOffers(s: GameState): GameState {
        if (!s.settings.singleHand) return startPlay(s)
        val q = (1..4).map { (s.dealer + it) % 4 }
        return s.copy(phase = Phase.SINGLE_HAND, askQueue = q, turn = q.first())
    }

    fun answerSingle(prev: GameState, p: Int, yes: Boolean): GameState {
        if (prev.phase != Phase.SINGLE_HAND || prev.turn != p) return prev
        if (yes) {
            // No trump in a single hand: the face-down card simply goes back to the bidder.
            val hands = prev.trumpCard?.let { tc -> prev.hands.with(prev.bidder, sortHand(prev.hands[prev.bidder] + tc)) } ?: prev.hands
            val s = prev.copy(
                singleHand = p, hands = hands, trump = null, trumpCard = null, trumpRevealed = false,
                multiplier = 1, askQueue = emptyList(), bubbles = prev.bubbles.with(p, "Single!"),
            ).say("${prev.names[p]} plays a SINGLE HAND — no trump, must win all 8 tricks")
            return startPlay(s)
        }
        val rest = prev.askQueue.drop(1)
        return if (rest.isEmpty()) startPlay(prev.copy(askQueue = rest)) else prev.copy(askQueue = rest, turn = rest.first())
    }

    private fun startPlay(s: GameState): GameState {
        val leader = s.singleHand ?: nextSeat(s.dealer)
        return s.copy(phase = Phase.PLAY, leader = leader, turn = leader, askQueue = emptyList(), bubbles = List(4) { null })
    }

    // ───────────── Play ─────────────

    fun ledSuit(s: GameState): Suit? = s.trick.firstOrNull()?.card?.suit

    fun nextActive(s: GameState, p: Int): Int {
        var n = nextSeat(p)
        if (n == s.sittingOut) n = nextSeat(n)
        return n
    }

    /**
     * A player who cannot follow suit may call for the trump to be shown.
     * The bidder must show it when the face-down card is all they have left.
     */
    fun canRevealTrump(s: GameState, p: Int): Boolean {
        if (s.phase != Phase.PLAY || s.turn != p || !s.trumpHidden) return false
        if (p == s.bidder && s.hands[p].isEmpty()) return true
        if (s.trick.isEmpty()) return false
        val led = ledSuit(s)
        return s.hands[p].none { it.suit == led }
    }

    fun revealTrump(prev: GameState, p: Int): GameState {
        if (!canRevealTrump(prev, p)) return prev
        val tc = prev.trumpCard!!
        val hands = prev.hands.with(prev.bidder, sortHand(prev.hands[prev.bidder] + tc, tc.suit))
        val who = if (p == prev.bidder) "${prev.names[p]} shows" else "${prev.names[p]} called for trump — ${prev.names[prev.bidder]} shows"
        return prev.copy(trumpRevealed = true, revealedBy = p, mustTrump = p, hands = hands)
            .say("$who the ${tc.rank.label}${tc.suit.symbol}: ${tc.suit.title} are trump!")
    }

    fun legalCards(s: GameState, p: Int): List<Card> {
        if (s.phase != Phase.PLAY || s.turn != p) return emptyList()
        val hand = s.hands[p]
        val led = ledSuit(s) ?: return hand
        val follow = hand.filter { it.suit == led }
        if (follow.isNotEmpty()) return follow
        val trump = s.trump
        if (s.mustTrump == p && trump != null) {
            val trumps = hand.filter { it.suit == trump }
            if (trumps.isNotEmpty()) return trumps
        }
        return hand
    }

    /** Winner of a (possibly partial) trick. Trumps count only once revealed. */
    fun trickWinner(trick: List<PlayedCard>, trump: Suit?, revealed: Boolean): PlayedCard {
        var best = trick.first()
        for (pc in trick.drop(1)) {
            val bTrump = revealed && best.card.suit == trump
            val cTrump = revealed && pc.card.suit == trump
            if (cTrump && !bTrump) best = pc
            else if (cTrump == bTrump && pc.card.suit == best.card.suit && pc.card.power > best.card.power) best = pc
        }
        return best
    }

    fun currentWinner(s: GameState): PlayedCard? =
        if (s.trick.isEmpty()) null else trickWinner(s.trick, s.trump, s.trumpRevealed)

    fun playCard(prev: GameState, p: Int, card: Card): GameState {
        if (card !in legalCards(prev, p)) return prev
        val trick = prev.trick + PlayedCard(p, card)
        val s = prev.copy(
            hands = prev.hands.with(p, prev.hands[p] - card),
            trick = trick,
            mustTrump = if (prev.mustTrump == p) null else prev.mustTrump,
        )
        return if (trick.size == s.playersInTrick) {
            val w = trickWinner(trick, s.trump, s.trumpRevealed).player
            s.copy(phase = Phase.TRICK_END, turn = w).say("${s.names[w]} wins the trick")
        } else {
            s.copy(turn = nextActive(s, p))
        }
    }

    fun collectTrick(prev: GameState): GameState {
        if (prev.phase != Phase.TRICK_END) return prev
        val w = trickWinner(prev.trick, prev.trump, prev.trumpRevealed).player
        val last = prev.tricks.size == 7
        val pts = prev.trick.map { it.card }.points() + if (last && prev.settings.lastTrickPoint) 1 else 0
        val t = teamOf(w)
        val s = prev.copy(
            tricks = prev.tricks + TrickRecord(prev.trick, w, pts),
            teamPoints = prev.teamPoints.with(t, prev.teamPoints[t] + pts),
            tricksWon = prev.tricksWon.with(t, prev.tricksWon[t] + 1),
            trick = emptyList(),
            leader = w,
            turn = w,
            mustTrump = null,
            phase = Phase.PLAY,
        )
        val single = s.singleHand
        if (single != null) {
            if (w != single) return finishHand(s.say("${s.names[w]} beat the single hand!"))
            return if (s.tricks.size == 8) finishHand(s) else s.copy(leader = single, turn = single)
        }
        return if (s.tricks.size == 8) finishHand(s) else s
    }

    // ───────────── Pair (K + Q of trump) ─────────────

    fun canDeclarePair(s: GameState, p: Int): Boolean {
        if (!s.settings.pairRule || s.phase != Phase.PLAY || s.turn != p || s.singleHand != null) return false
        val trump = s.trump ?: return false
        if (!s.trumpRevealed || s.pair != null) return false
        if (s.tricks.none { teamOf(it.winner) == teamOf(p) }) return false
        val h = s.hands[p]
        return Card(trump, Rank.KING) in h && Card(trump, Rank.QUEEN) in h
    }

    fun declarePair(prev: GameState, p: Int): GameState {
        if (!canDeclarePair(prev, p)) return prev
        val team = teamOf(p)
        val target = if (team == teamOf(prev.bidder)) maxOf(MIN_BID, prev.target - 4)
        else minOf(prev.settings.maxBid, prev.target + 4)
        return prev.copy(pair = PairInfo(p, team), target = target)
            .say("${prev.names[p]} shows the Pair (K+Q)! Target is now $target")
    }

    // ───────────── Scoring ─────────────

    private fun finishHand(s: GameState): GameState {
        val single = s.singleHand
        val result = if (single != null) {
            val won = s.tricks.size == 8 && s.tricks.all { it.winner == single }
            HandResult(
                team = teamOf(single), change = if (won) 3 else -3, bidder = single, bid = s.highBid,
                target = s.target, pointsMade = s.teamPoints[teamOf(single)], success = won, multiplier = 1,
                singleCaller = single,
                notes = listOf(if (won) "Single hand: all 8 tricks won (+3)" else "Single hand lost a trick (−3)"),
            )
        } else {
            val team = teamOf(s.bidder)
            val made = s.teamPoints[team]
            val success = made >= s.target
            var change = if (success) s.multiplier else -s.multiplier
            val notes = mutableListOf<String>()
            if (s.multiplier == 2) notes += "Doubled: ×2"
            if (s.multiplier == 4) notes += "Redoubled: ×4"
            if (s.settings.allTricksBonus && s.tricksWon[team] == 8) { change += 1; notes += "All 8 tricks: +1" }
            if (s.settings.allTricksBonus && s.tricksWon[team] == 0) { change -= 1; notes += "No tricks at all: −1" }
            if (s.settings.halfBidPenalty && made * 2 < s.target) { change -= 1; notes += "Under half the target: −1" }
            HandResult(team, change, s.bidder, s.highBid, s.target, made, success, s.multiplier, null, notes)
        }
        val score = s.matchScore.with(result.team, s.matchScore[result.team] + result.change)
        var winner: Int? = null
        for (team in 0..1) {
            if (score[team] >= s.settings.matchTarget) winner = team
            else if (score[team] <= -s.settings.matchTarget) winner = 1 - team
        }
        val who = s.names[result.bidder]
        return s.copy(
            matchScore = score,
            lastResult = result,
            winnerTeam = winner,
            phase = if (winner != null) Phase.MATCH_OVER else Phase.HAND_OVER,
        ).say(if (result.success) "$who's team wins the hand" else "$who's team goes down")
    }

    /** Every card played so far this hand (public knowledge). */
    fun playedCards(s: GameState): List<Card> =
        s.tricks.flatMap { t -> t.cards.map { it.card } } + s.trick.map { it.card }
}
