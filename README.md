# Twenty-Nine: Card Game for Android

**29** is a trick-taking card game popular across Bangladesh and India. In this version you play against three computer players: you and your partner against two opponents. It is built with **Kotlin and Jetpack Compose**, with a rules engine written as a pure state machine and computer opponents that play only on information a real player would have.

![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/tests-12_passing-2E7D32)

<p align="center">
  <img src="docs/screenshots/home.png" width="49%" alt="Home screen" />
  <img src="docs/screenshots/bidding.png" width="49%" alt="Bidding against the computer players" />
  <img src="docs/screenshots/trump.png" width="49%" alt="Choosing the hidden trump card" />
  <img src="docs/screenshots/play.png" width="49%" alt="A trick in progress, with playable cards highlighted" />
</p>

**[Download the APK](../../releases/latest)** · Android 8.0 or newer, landscape

## Features

- **Full Twenty-Nine rules:** pairwise bidding with *hold*, a hidden trump card, calling for trump, Pair (K + Q of trump), double and redouble, and single hand
- **Three computer players** that bid, choose trump, double and play using only their own cards and the cards already played. They never see other hands.
- **Rule options** in Settings: 7th-card trump, last-trick point (29 points in total), all-tricks bonus, under-half penalty, redeal rules, and a match target of ±4, ±6 or ±10
- **Legal-move highlighting:** cards you can't play are dimmed, so you always follow suit correctly
- **Built-in "How to play"** guide, saved settings and a won/lost record
- A felt-table design drawn entirely in Compose, with no image files

## How it's built

```
app/src/main/java/com/cardtable/twentynine/
├── engine/
│   ├── Cards.kt   Deck, ranks, suits and point values
│   ├── Game.kt    Rules engine: an immutable GameState and pure transition functions
│   └── Ai.kt      Computer players: bidding, trump choice, doubling and card play
├── ui/
│   ├── GameScreen.kt    The table, hands, tricks, bidding and dialogs
│   ├── MenuScreens.kt   Home, How to play, Settings
│   ├── Components.kt    Playing cards, buttons, player badges
│   └── Theme.kt         Table colors
└── MainActivity.kt      Navigation and saved settings
```

**Engine design.** The whole game is an immutable `GameState` that moves through phases: bidding → choose trump → doubling → redoubling → single-hand offers → play → hand over. Each move (`placeBid`, `chooseTrumpCard`, `playCard`, `revealTrump`, …) is a pure function that returns a new state, and an illegal move returns the state unchanged. The engine has no Android dependencies, so it is tested on the JVM, and the UI only draws the state.

**Computer players.** `Ai.decide()` returns an action for the current phase. Bidding estimates a hand's worth from points, suit length and Jacks. In play, the computer tracks which cards are *masters* (no unseen card can beat them), gives points to a partner who is safely winning, trumps in only when the trick is worth it, and decides when to call for the hidden trump.

**Tests.** `EngineSimulationTest` plays **400 complete computer-only matches** with randomly chosen rule options. Throughout every match it checks that all 32 cards are accounted for, that every hand's points add up to 28 (or 29), that the hidden trump card stays out of the bidder's hand, and that scores change exactly as the rules say. Targeted tests cover bidding with hold, redeals, the 7th card, trump reveal, double and redouble, single hand and the Pair.

About 2,300 lines of Kotlin, plus 300 lines of tests.

## Build and run

**Requirements:** JDK 17 and the Android SDK (API 35). Android Studio provides both.

```bash
git clone https://github.com/yeanur-ys/twenty-nine-card-game.git
cd twenty-nine-card-game
./gradlew assembleDebug    # app/build/outputs/apk/debug/app-debug.apk
./gradlew test             # rules engine and computer-player simulation tests
```

Or open the folder in Android Studio and press **Run**.

## Rules in brief

- **Deck:** 32 cards (J, 9, A, 10, K, Q, 8, 7 in each suit, Jack highest). Points: Jack 3, Nine 2, Ace 1, Ten 1, for 28 in total.
- **Bidding:** everyone gets 4 cards. Bids start at 16. Each player in turn challenges the current holder, who may *hold* at the same number or pass.
- **Trump:** the winning bidder lays one card face down, and its suit is trump. Trump only counts once someone who can't follow suit calls for it to be shown.
- **Scoring:** the bidding team scores +1 if it reaches its target and −1 if it doesn't (×2 when doubled, ×4 when redoubled). The first team to reach +6 wins, and a team that falls to −6 loses.

The full rules are in the app under **How to play**.

## Author

**MD. Yeanur Islam** · [GitHub](https://github.com/yeanur-ys) · [LinkedIn](https://linkedin.com/in/yeanur-ys)
