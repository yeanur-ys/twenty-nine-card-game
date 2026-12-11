package com.cardtable.twentynine.engine

enum class Suit(val symbol: String, val title: String, val isRed: Boolean) {
    SPADES("♠\uFE0E", "Spades", false),
    HEARTS("♥\uFE0E", "Hearts", true),
    CLUBS("♣\uFE0E", "Clubs", false),
    DIAMONDS("♦\uFE0E", "Diamonds", true),
}

/** Ranks of 29, strongest first. */
enum class Rank(val label: String, val points: Int, val power: Int) {
    JACK("J", 3, 8),
    NINE("9", 2, 7),
    ACE("A", 1, 6),
    TEN("10", 1, 5),
    KING("K", 0, 4),
    QUEEN("Q", 0, 3),
    EIGHT("8", 0, 2),
    SEVEN("7", 0, 1),
}

data class Card(val suit: Suit, val rank: Rank) {
    val id: String get() = rank.label + suit.symbol
    val points: Int get() = rank.points
    val power: Int get() = rank.power
}

fun fullDeck(): List<Card> = Suit.entries.flatMap { s -> Rank.entries.map { Card(s, it) } }

fun List<Card>.points(): Int = sumOf { it.points }

fun sortHand(hand: List<Card>, trump: Suit? = null): List<Card> {
    val order = if (trump == null) Suit.entries.toList() else listOf(trump) + Suit.entries.filter { it != trump }
    return hand.sortedWith(compareBy<Card>({ order.indexOf(it.suit) }, { -it.power }))
}
