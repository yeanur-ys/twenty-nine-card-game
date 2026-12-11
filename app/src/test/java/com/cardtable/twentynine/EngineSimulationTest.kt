package com.cardtable.twentynine

import com.cardtable.twentynine.engine.Ai
import com.cardtable.twentynine.engine.Card
import com.cardtable.twentynine.engine.Engine
import com.cardtable.twentynine.engine.GameState
import com.cardtable.twentynine.engine.PASS
import com.cardtable.twentynine.engine.Phase
import com.cardtable.twentynine.engine.PlayedCard
import com.cardtable.twentynine.engine.Rank
import com.cardtable.twentynine.engine.Settings
import com.cardtable.twentynine.engine.Suit
import com.cardtable.twentynine.engine.fullDeck
import com.cardtable.twentynine.engine.partnerOf
import com.cardtable.twentynine.engine.teamOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EngineSimulationTest {

    /** Sometimes forces rare choices so every rule path gets exercised. */
    private fun step(s: GameState, chaos: Random? = null): GameState = when (s.phase) {
        Phase.TRICK_END -> Engine.collectTrick(s)
        Phase.REDEAL -> Engine.redeal(s)
        Phase.HAND_OVER -> Engine.nextHand(s)
        else -> {
            val forced: Ai.Action? = when {
                chaos == null -> null
                s.phase == Phase.CHOOSE_TRUMP && s.settings.seventhCard && chaos.nextInt(3) == 0 -> Ai.Action.SeventhCard
                s.phase == Phase.DOUBLING && chaos.nextInt(4) == 0 -> Ai.Action.Double(true)
                s.phase == Phase.REDOUBLING && chaos.nextInt(3) == 0 -> Ai.Action.Redouble(true)
                s.phase == Phase.SINGLE_HAND && chaos.nextInt(12) == 0 -> Ai.Action.Single(true)
                else -> null
            }
            val a = forced ?: Ai.decide(s, s.turn)
            assertNotNull("no move for seat ${s.turn} in ${s.phase}", a)
            if (a is Ai.Action.Play) assertTrue("illegal card $a", a.card in Engine.legalCards(s, s.turn))
            val next = Ai.apply(s, s.turn, a!!)
            assertNotSame("move rejected: $a in ${s.phase}", s, next)
            next
        }
    }

    private fun cardsInPlay(s: GameState): Int =
        s.hands.sumOf { it.size } + (if (s.trumpHidden) 1 else 0) + Engine.playedCards(s).size

    private fun randomSettings(r: Random) = Settings(
        pairRule = r.nextBoolean(),
        doubling = r.nextBoolean(),
        singleHand = r.nextBoolean(),
        seventhCard = r.nextBoolean(),
        lastTrickPoint = r.nextBoolean(),
        allTricksBonus = r.nextBoolean(),
        halfBidPenalty = r.nextBoolean(),
        noPointRedeal = r.nextBoolean(),
        cancelRules = r.nextBoolean(),
        matchTarget = listOf(4, 6, 10)[r.nextInt(3)],
    )

    /** Hundreds of complete matches with random rule options; every invariant must hold throughout. */
    @Test
    fun aiOnlyMatchesFollowTheRules() {
        val r = Random(29)
        var hands = 0
        var made = 0
        var singles = 0
        var doubles = 0
        var seventh = 0
        var redeals = 0
        var pairs = 0
        repeat(400) {
            val settings = randomSettings(r)
            var s = Engine.newMatch(settings)
            var guard = 0
            while (s.phase != Phase.MATCH_OVER) {
                assertTrue("stuck in ${s.phase}", ++guard < 200_000)
                if (s.phase in setOf(Phase.DOUBLING, Phase.REDOUBLING, Phase.SINGLE_HAND, Phase.PLAY, Phase.TRICK_END)) {
                    assertEquals("cards lost or duplicated", 32, cardsInPlay(s))
                    if (s.trumpHidden) assertFalse(s.trumpCard in s.hands[s.bidder])
                }
                if (s.phase == Phase.REDEAL && s.redealReason == "The opponents hold no trumps") {
                    val opp = (0 until 4).filter { teamOf(it) != teamOf(s.bidder) }
                    assertTrue(opp.none { p -> s.hands[p].any { it.suit == s.trump } })
                }
                if (s.phase == Phase.REDEAL) redeals++
                val before = s.matchScore
                s = step(s, r)
                if (s.phase == Phase.HAND_OVER || s.phase == Phase.MATCH_OVER) {
                    val res = s.lastResult!!
                    hands++
                    if (res.success) made++
                    if (res.singleCaller != null) {
                        singles++
                        assertEquals(if (res.success) 3 else -3, res.change)
                        val caller = res.singleCaller!!
                        assertTrue(s.tricks.all { t -> t.cards.size == 3 && t.cards.none { it.player == partnerOf(caller) } })
                        assertEquals(res.success, s.tricks.size == 8 && s.tricks.all { it.winner == caller })
                        if (!res.success) assertEquals("ends at the first lost trick", 1, s.tricks.count { it.winner != caller })
                    } else {
                        assertEquals("all points accounted", settings.totalPoints, s.teamPoints.sum())
                        assertEquals(8, s.tricks.size)
                        assertTrue(s.hands.all { it.isEmpty() })
                        assertTrue("trump must be revealed by the end", s.trumpRevealed)
                        if (res.multiplier > 1) doubles++
                        if (s.usedSeventhCard) seventh++
                        if (s.pair != null) pairs++
                        assertEquals(res.success, res.pointsMade >= res.target)
                        assertTrue(res.target in 16..settings.maxBid)
                    }
                    assertEquals(before[res.team] + res.change, s.matchScore[res.team])
                    assertEquals(before[1 - res.team], s.matchScore[1 - res.team])
                }
            }
            assertNotNull(s.winnerTeam)
        }
        val rate = made.toDouble() / hands
        println("hands=$hands bidMade=${"%.2f".format(rate)} singles=$singles doubled=$doubles seventh=$seventh pairs=$pairs redeals=$redeals")
        assertTrue("bidding is badly unbalanced: $rate", rate in 0.3..0.75)
        assertTrue(doubles > 0 && seventh > 0 && pairs > 0 && redeals > 0 && singles > 0)
    }

    // ───────────── focused rule checks (fixed, unshuffled deck) ─────────────
    // Dealer becomes seat 0; bidding order is 1, 2, 3, 0.
    // First 4: p1 ♠J9A10, p2 ♠KQ87, p3 ♥J9A10, p0 ♥KQ87.
    // Next 4:  p1 ♣J9A10, p2 ♣KQ87, p3 ♦J9A10, p0 ♦KQ87.
    private fun fixedDeal(settings: Settings = Settings(noPointRedeal = false)): GameState =
        Engine.dealHand(GameState(settings = settings, names = listOf("You", "A", "B", "C")), true, fullDeck())

    private fun c(rank: Rank, suit: Suit) = Card(suit, rank)

    /** p1 16, p2 17, p1 holds, p2 passes, p3 18, p1 passes, p0 passes → p3 bids 18. */
    private fun biddingToP3(s0: GameState): GameState {
        var s = s0
        assertEquals(1, s.turn)
        s = Engine.placeBid(s, 1, 16)
        assertEquals(2, s.turn)
        assertEquals(s, Engine.placeBid(s, 2, 16)) // must go higher than 16
        s = Engine.placeBid(s, 2, 17)
        assertEquals("holder answers", 1, s.turn)
        assertEquals(s, Engine.placeBid(s, 1, 18)) // holder may only hold or pass
        s = Engine.placeBid(s, 1, 17) // hold
        assertEquals(2, s.turn)
        s = Engine.placeBid(s, 2, PASS)
        assertEquals(3, s.turn)
        s = Engine.placeBid(s, 3, 18)
        assertEquals(1, s.turn)
        s = Engine.placeBid(s, 1, PASS)
        assertEquals(0, s.turn)
        s = Engine.placeBid(s, 0, PASS)
        assertEquals(Phase.CHOOSE_TRUMP, s.phase)
        assertEquals(3, s.bidder)
        assertEquals(18, s.target)
        return s
    }

    @Test
    fun biddingWithHoldAndPairwiseChallenges() {
        biddingToP3(fixedDeal())
    }

    @Test
    fun everyonePassingRedealsWithTheSameDealer() {
        var s = fixedDeal()
        repeat(4) { s = Engine.placeBid(s, s.turn, PASS) }
        assertEquals(Phase.REDEAL, s.phase)
        val again = Engine.redeal(s)
        assertEquals(s.dealer, again.dealer)
        assertEquals(s.handNumber, again.handNumber)
    }

    @Test
    fun faceDownTrumpCardIsOutOfTheHandUntilRevealed() {
        var s = biddingToP3(fixedDeal())
        s = Engine.chooseTrumpCard(s, c(Rank.TEN, Suit.HEARTS))
        assertEquals(Suit.HEARTS, s.trump)
        assertEquals(7, s.hands[3].size)
        assertFalse(c(Rank.TEN, Suit.HEARTS) in s.hands[3])
        assertEquals(Phase.DOUBLING, s.phase)
        assertEquals(listOf(0, 2), s.askQueue) // opponents of the bidder are asked to double
        s = Engine.answerDouble(s, 0, false)
        s = Engine.answerDouble(s, 2, false)
        assertEquals(Phase.SINGLE_HAND, s.phase)
        repeat(4) { s = Engine.answerSingle(s, s.turn, false) }
        assertEquals(Phase.PLAY, s.phase)
        assertEquals(1, s.turn) // player after the dealer leads

        // p1 leads a club; p2 must follow; p3 (void in clubs) may call for trump.
        s = Engine.playCard(s, 1, c(Rank.SEVEN, Suit.CLUBS)).let { assertEquals(s, it); s } // p1 has no ♣7
        s = Engine.playCard(s, 1, c(Rank.TEN, Suit.CLUBS))
        assertTrue(Engine.legalCards(s, 2).all { it.suit == Suit.CLUBS })
        s = Engine.playCard(s, 2, c(Rank.SEVEN, Suit.CLUBS))
        assertTrue(Engine.canRevealTrump(s, 3))
        s = Engine.revealTrump(s, 3)
        assertTrue(s.trumpRevealed)
        assertTrue(c(Rank.TEN, Suit.HEARTS) in s.hands[3])
        assertTrue("caller must play trump", Engine.legalCards(s, 3).all { it.suit == Suit.HEARTS })
        s = Engine.playCard(s, 3, c(Rank.TEN, Suit.HEARTS))
        // p0 has no clubs either; trump is out so p0 may play anything
        s = Engine.playCard(s, 0, c(Rank.SEVEN, Suit.DIAMONDS))
        assertEquals(Phase.TRICK_END, s.phase)
        assertEquals("trump wins the trick", 3, s.turn)
    }

    @Test
    fun seventhCardBecomesTheTrumpCard() {
        var s = biddingToP3(fixedDeal())
        s = Engine.chooseSeventhCard(s)
        assertEquals(c(Rank.ACE, Suit.DIAMONDS), s.trumpCard) // 3rd card of p3's second four
        assertEquals(Suit.DIAMONDS, s.trump)
        assertEquals(7, s.hands[3].size)
        assertTrue(s.usedSeventhCard)
    }

    @Test
    fun seventhCardDisabledIsRejected() {
        val s = biddingToP3(fixedDeal(Settings(noPointRedeal = false, seventhCard = false)))
        assertEquals(s, Engine.chooseSeventhCard(s))
    }

    @Test
    fun bidderMustShowTrumpWhenOnlyTheFaceDownCardIsLeft() {
        var s = biddingToP3(fixedDeal())
        s = Engine.chooseTrumpCard(s, c(Rank.TEN, Suit.HEARTS))
        s = s.copy(phase = Phase.PLAY, hands = s.hands.toMutableList().also { it[3] = emptyList() }, turn = 3, trick = emptyList())
        assertTrue(Engine.legalCards(s, 3).isEmpty())
        assertTrue(Engine.canRevealTrump(s, 3))
        assertEquals(Ai.Action.Reveal, Ai.decide(s, 3))
        s = Engine.revealTrump(s, 3)
        assertEquals(listOf(c(Rank.TEN, Suit.HEARTS)), Engine.legalCards(s, 3))
    }

    @Test
    fun trumpsOnlyCountOnceRevealed() {
        val trick = listOf(PlayedCard(1, c(Rank.SEVEN, Suit.CLUBS)), PlayedCard(2, c(Rank.JACK, Suit.HEARTS)))
        assertEquals(1, Engine.trickWinner(trick, Suit.HEARTS, revealed = false).player)
        assertEquals(2, Engine.trickWinner(trick, Suit.HEARTS, revealed = true).player)
    }

    @Test
    fun doubleAndRedoubleMultiplyTheScore() {
        var s = biddingToP3(fixedDeal(Settings(noPointRedeal = false, singleHand = false)))
        s = Engine.chooseTrumpCard(s, c(Rank.TEN, Suit.HEARTS))
        s = Engine.answerDouble(s, 0, true)
        assertEquals(Phase.REDOUBLING, s.phase)
        assertEquals(listOf(3, 1), s.askQueue)
        s = Engine.answerRedouble(s, 3, true)
        assertEquals(4, s.multiplier)
        assertEquals(Phase.PLAY, s.phase)
        while (s.phase != Phase.HAND_OVER && s.phase != Phase.MATCH_OVER) s = step(s)
        val r = s.lastResult!!
        assertEquals(if (r.success) 4 else -4, r.change)
    }

    @Test
    fun singleHandHasNoTrumpAndEndsOnTheFirstLostTrick() {
        var s = biddingToP3(fixedDeal())
        s = Engine.chooseTrumpCard(s, c(Rank.TEN, Suit.HEARTS))
        s = Engine.answerDouble(s, 0, true)
        s = Engine.answerRedouble(s, 3, false)
        s = Engine.answerRedouble(s, 1, false)
        assertEquals(Phase.SINGLE_HAND, s.phase)
        s = Engine.answerSingle(s, 1, false)
        s = Engine.answerSingle(s, 2, false)
        s = Engine.answerSingle(s, 3, false)
        s = Engine.answerSingle(s, 0, true) // p0 plays alone; partner p2 sits out
        assertNull(s.trump)
        assertEquals(1, s.multiplier) // doubles are cancelled
        assertEquals(8, s.hands[3].size) // the face-down card went back to the bidder
        assertEquals("the lone player leads", 0, s.turn)
        s = Engine.playCard(s, 0, c(Rank.KING, Suit.HEARTS))
        assertEquals(1, s.turn)
        s = Engine.playCard(s, 1, c(Rank.TEN, Suit.SPADES))
        assertEquals("partner of the lone player is skipped", 3, s.turn)
        s = Engine.playCard(s, 3, c(Rank.JACK, Suit.HEARTS))
        assertEquals(Phase.TRICK_END, s.phase)
        s = Engine.collectTrick(s)
        assertEquals("hand ends at the first lost trick", Phase.HAND_OVER, s.phase)
        assertEquals(1, s.tricks.size)
        assertEquals(-3, s.lastResult!!.change)
        assertEquals(teamOf(0), s.lastResult!!.team)
    }

    @Test
    fun pairChangesTheTargetByFour() {
        var s = biddingToP3(fixedDeal())
        s = Engine.chooseTrumpCard(s, c(Rank.TEN, Suit.HEARTS))
        s = s.copy(
            phase = Phase.PLAY, trumpRevealed = true, turn = 0, trick = emptyList(),
            hands = s.hands.toMutableList().also { it[3] = it[3] + c(Rank.TEN, Suit.HEARTS) },
        )
        // p0 (opponent of bidder) holds ♥K ♥Q but their team has not won a trick yet
        assertFalse(Engine.canDeclarePair(s, 0))
        s = s.copy(tricks = listOf(com.cardtable.twentynine.engine.TrickRecord(emptyList(), 2, 0)))
        assertTrue(Engine.canDeclarePair(s, 0))
        s = Engine.declarePair(s, 0)
        assertEquals(22, s.target)
        assertFalse("only once", Engine.canDeclarePair(s, 0))
        assertEquals(teamOf(0), s.pair!!.team)
        assertTrue(partnerOf(0) == 2)
    }

    @Test
    fun aiOnlyPlaysSingleWithAnUnbeatableHand() {
        var s = biddingToP3(fixedDeal(Settings(noPointRedeal = false, doubling = false)))
        s = Engine.chooseTrumpCard(s, c(Rank.TEN, Suit.HEARTS))
        // p1 holds ♠J9A10 + ♣J9A10: unbeatable when leading every trick with no trump.
        assertEquals(Phase.SINGLE_HAND, s.phase)
        assertEquals(Ai.Action.Single(true), Ai.decide(s, 1))
    }
}
