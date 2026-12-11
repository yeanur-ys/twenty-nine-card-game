package com.cardtable.twentynine.engine

import kotlin.math.abs
import kotlin.math.floor

/**
 * Computer players. They only use public information plus their own hand
 * (the bidder also knows the face-down trump card) — no peeking at other hands.
 */
object Ai {

    sealed interface Action {
        data class Bid(val value: Int) : Action
        data class TrumpCard(val card: Card) : Action
        data object SeventhCard : Action
        data class Double(val yes: Boolean) : Action
        data class Redouble(val yes: Boolean) : Action
        data class Single(val yes: Boolean) : Action
        data object Reveal : Action
        data object ShowPair : Action
        data class Play(val card: Card) : Action
    }

    fun apply(s: GameState, p: Int, a: Action): GameState = when (a) {
        is Action.Bid -> Engine.placeBid(s, p, a.value)
        is Action.TrumpCard -> Engine.chooseTrumpCard(s, a.card)
        Action.SeventhCard -> Engine.chooseSeventhCard(s)
        is Action.Double -> Engine.answerDouble(s, p, a.yes)
        is Action.Redouble -> Engine.answerRedouble(s, p, a.yes)
        is Action.Single -> Engine.answerSingle(s, p, a.yes)
        Action.Reveal -> Engine.revealTrump(s, p)
        Action.ShowPair -> Engine.declarePair(s, p)
        is Action.Play -> Engine.playCard(s, p, a.card)
    }

    fun decide(s: GameState, p: Int): Action? {
        if (s.turn != p) return null
        return when (s.phase) {
            Phase.BIDDING -> decideBid(s, p)
            Phase.CHOOSE_TRUMP -> decideTrump(s, p)
            Phase.DOUBLING -> Action.Double(shouldDouble(s, p))
            Phase.REDOUBLING -> Action.Redouble(shouldRedouble(s, p))
            Phase.SINGLE_HAND -> Action.Single(shouldPlaySingle(s, p))
            Phase.PLAY -> decidePlay(s, p)
            else -> null
        }
    }

    // ───────────── Bidding ─────────────

    private fun suitScore(cs: List<Card>) = cs.size * 3.0 + cs.points() * 1.5 + cs.sumOf { it.power } / 4.0

    private fun bestSuit(hand: List<Card>): Suit =
        Suit.entries.filter { s -> hand.any { it.suit == s } }.maxBy { suit -> suitScore(hand.filter { it.suit == suit }) }

    /** Highest bid these 4 cards are worth (stable for the same hand). */
    private fun handValue(hand: List<Card>, p: Int): Int {
        val suit = bestSuit(hand)
        val inSuit = hand.filter { it.suit == suit }
        var v = 14 + hand.points() * 0.8
        v += listOf(0, 0, 1, 2, 3)[minOf(inSuit.size, 4)]
        if (inSuit.any { it.rank == Rank.JACK }) v += 1
        v += (abs(hand.hashCode() + p * 7919) % 100) / 100.0 * 1.2 - 0.6 // a little personality
        return minOf(23, floor(v).toInt())
    }

    private fun decideBid(s: GameState, p: Int): Action {
        val limit = handValue(s.hands[p], p)
        return when (Engine.bidMode(s)) {
            Engine.BidMode.OPEN -> Action.Bid(if (limit >= MIN_BID) MIN_BID else PASS)
            Engine.BidMode.CHALLENGE -> {
                val next = s.highBid + 1
                val lim = if (s.holder == partnerOf(p)) limit - 2 else limit
                Action.Bid(if (next <= minOf(lim, s.settings.maxBid)) next else PASS)
            }
            Engine.BidMode.RESPOND -> {
                val lim = if (s.challenger == partnerOf(p)) limit - 2 else limit
                Action.Bid(if (s.highBid <= lim) s.highBid else PASS)
            }
        }
    }

    private fun decideTrump(s: GameState, p: Int): Action {
        val hand = s.hands[p]
        val suit = bestSuit(hand)
        val inSuit = hand.filter { it.suit == suit }
        // With no suit worth more than one card, gamble on the 7th card.
        if (s.settings.seventhCard && inSuit.size == 1 && hand.points() < 3) return Action.SeventhCard
        // Lay down the weakest card of the suit; keep the strong ones to play.
        return Action.TrumpCard(inSuit.minWith(compareBy<Card>({ it.points }, { it.power })))
    }

    // ───────────── Double / single ─────────────

    private fun shouldDouble(s: GameState, p: Int): Boolean {
        val h = s.hands[p]
        val jacks = h.count { it.rank == Rank.JACK }
        val pts = h.points()
        return pts >= 12 || jacks >= 3 || (s.target >= 21 && pts >= 9)
    }

    private fun shouldRedouble(s: GameState, p: Int): Boolean {
        val h = s.hands[p] + listOfNotNull(if (p == s.bidder) s.trumpCard else null)
        val trumps = h.count { it.suit == s.trump }
        return h.points() >= 12 && (p != s.bidder || trumps >= 4)
    }

    /** Only play alone with an unbeatable hand: every suit held is an unbroken run from the Jack. */
    private fun shouldPlaySingle(s: GameState, p: Int): Boolean {
        val h = s.hands[p] + listOfNotNull(if (p == s.bidder) s.trumpCard else null)
        if (h.size < 8) return false
        return Suit.entries.all { suit ->
            val cs = h.filter { it.suit == suit }.sortedByDescending { it.power }
            cs.withIndex().all { (i, c) -> c.rank == Rank.entries[i] }
        }
    }

    // ───────────── Play ─────────────

    private fun decidePlay(s: GameState, p: Int): Action {
        val cards = Engine.legalCards(s, p)
        if (cards.isEmpty()) return Action.Reveal // bidder's face-down card is all that's left
        if (Engine.canDeclarePair(s, p)) return Action.ShowPair
        if (Engine.canRevealTrump(s, p) && shouldReveal(s, p)) return Action.Reveal
        val card = when {
            s.singleHand != null -> singleHandCard(s, p, cards)
            s.trick.isEmpty() -> chooseLead(s, p, cards)
            else -> chooseFollow(s, p, cards)
        }
        return Action.Play(card)
    }

    private fun knownTrump(s: GameState, p: Int): Suit? = if (s.trumpRevealed || p == s.bidder) s.trump else null

    /** No unseen card of the same suit can beat this one. */
    private fun isMaster(card: Card, s: GameState, p: Int): Boolean {
        val mine = s.hands[p] + listOfNotNull(if (p == s.bidder) s.trumpCard else null)
        val seen = (Engine.playedCards(s) + mine).toSet()
        return Rank.entries.filter { it.power > card.power }.all { Card(card.suit, it) in seen }
    }

    private fun lowest(cards: List<Card>, trump: Suit?): Card =
        cards.minWith(compareBy<Card>({ if (it.suit == trump) 1 else 0 }, { it.points }, { it.power }))

    private fun richest(cards: List<Card>, trump: Suit?, s: GameState, p: Int): Card {
        val pool = cards.filter { !(isMaster(it, s, p) && it.points >= 2) && it.suit != trump }.ifEmpty { cards }
        return pool.minWith(compareBy<Card>({ -it.points }, { it.power }))
    }

    private fun wouldWin(s: GameState, p: Int, card: Card) =
        Engine.trickWinner(s.trick + PlayedCard(p, card), s.trump, s.trumpRevealed).player == p

    private fun singleHandCard(s: GameState, p: Int, cards: List<Card>): Card {
        if (s.trick.isEmpty()) {
            // the lone player leads every trick: masters first
            return cards.filter { isMaster(it, s, p) }.maxByOrNull { it.power } ?: cards.maxBy { it.power }
        }
        // defenders: beat the lone player if at all possible
        val winners = cards.filter { wouldWin(s, p, it) }
        return winners.minByOrNull { it.power } ?: lowest(cards, null)
    }

    private fun chooseLead(s: GameState, p: Int, cards: List<Card>): Card {
        val trump = knownTrump(s, p)
        val myTeamBid = teamOf(p) == teamOf(s.bidder)

        if (s.trumpRevealed && myTeamBid && trump != null) {
            val trumps = cards.filter { it.suit == trump }
            val master = trumps.firstOrNull { isMaster(it, s, p) }
            if (master != null && trumps.size >= 2) return master
        }
        val masters = cards.filter { it.suit != trump && isMaster(it, s, p) }
        if (masters.isNotEmpty()) return masters.maxWith(compareBy<Card>({ it.points }, { it.power }))

        val pool = cards.filter { it.suit != trump }.ifEmpty { cards }
        val zero = pool.filter { it.points == 0 }
        return lowest(zero.ifEmpty { pool }, trump)
    }

    private fun chooseFollow(s: GameState, p: Int, cards: List<Card>): Card {
        val trump = knownTrump(s, p)
        val current = Engine.currentWinner(s)!!
        val last = s.trick.size == s.playersInTrick - 1
        val trickPts = s.trick.map { it.card }.points()
        val led = Engine.ledSuit(s)!!
        val following = cards.first().suit == led

        if (current.player == partnerOf(p)) {
            val safe = last || (isMaster(current.card, s, p) &&
                (if (s.trumpRevealed) current.card.suit == s.trump else current.card.suit == led))
            return if (safe) richest(cards, trump, s, p) else lowest(cards, trump)
        }

        val winners = cards.filter { wouldWin(s, p, it) }
        if (winners.isNotEmpty()) {
            val byPower = winners.sortedBy { it.power }
            if (last) return winners.minWith(compareBy<Card>({ -it.points }, { it.power }))
            val sure = byPower.filter { isMaster(it, s, p) && (!following || !s.trumpRevealed || led == s.trump) }
            if (sure.isNotEmpty() && (trickPts >= 1 || sure.first().points >= 1)) return sure.first()
            if (trickPts >= 2) return byPower.first()
            if (!following) return byPower.first() // cut with a trump
        }
        return lowest(cards, trump)
    }

    private fun shouldReveal(s: GameState, p: Int): Boolean {
        val current = Engine.trickWinner(s.trick, s.trump, false)
        if (current.player == partnerOf(p)) return false
        val trickPts = s.trick.map { it.card }.points()
        if (p == s.bidder) return trickPts >= 1 || s.tricks.size >= 5
        return trickPts >= 2 || (trickPts >= 1 && (s.tricks.size + p) % 2 == 0)
    }
}
