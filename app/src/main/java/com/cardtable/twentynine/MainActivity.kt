package com.cardtable.twentynine

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cardtable.twentynine.engine.Settings
import com.cardtable.twentynine.ui.GameScreen
import com.cardtable.twentynine.ui.HomeScreen
import com.cardtable.twentynine.ui.RulesScreen
import com.cardtable.twentynine.ui.SettingsScreen
import com.cardtable.twentynine.ui.Stats
import com.cardtable.twentynine.ui.TableColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val prefs = Prefs(this)
        setContent { App(prefs) }
    }
}

/** Saves settings and match record on the device. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("twentynine", Context.MODE_PRIVATE)

    fun settings(): Settings {
        val d = Settings()
        return Settings(
            playerName = sp.getString("name", d.playerName) ?: d.playerName,
            matchTarget = sp.getInt("target", d.matchTarget),
            fastAI = sp.getBoolean("fast", d.fastAI),
            pairRule = sp.getBoolean("pair", d.pairRule),
            doubling = sp.getBoolean("doubling", d.doubling),
            singleHand = sp.getBoolean("single", d.singleHand),
            seventhCard = sp.getBoolean("seventh", d.seventhCard),
            lastTrickPoint = sp.getBoolean("lastTrick", d.lastTrickPoint),
            allTricksBonus = sp.getBoolean("allTricks", d.allTricksBonus),
            halfBidPenalty = sp.getBoolean("halfBid", d.halfBidPenalty),
            noPointRedeal = sp.getBoolean("noPointRedeal", d.noPointRedeal),
            cancelRules = sp.getBoolean("cancelRules", d.cancelRules),
        )
    }

    fun save(s: Settings) = sp.edit()
        .putString("name", s.playerName)
        .putInt("target", s.matchTarget)
        .putBoolean("fast", s.fastAI)
        .putBoolean("pair", s.pairRule)
        .putBoolean("doubling", s.doubling)
        .putBoolean("single", s.singleHand)
        .putBoolean("seventh", s.seventhCard)
        .putBoolean("lastTrick", s.lastTrickPoint)
        .putBoolean("allTricks", s.allTricksBonus)
        .putBoolean("halfBid", s.halfBidPenalty)
        .putBoolean("noPointRedeal", s.noPointRedeal)
        .putBoolean("cancelRules", s.cancelRules)
        .apply()

    fun stats() = Stats(sp.getInt("won", 0), sp.getInt("lost", 0))

    fun recordMatch(won: Boolean): Stats {
        val key = if (won) "won" else "lost"
        sp.edit().putInt(key, sp.getInt(key, 0) + 1).apply()
        return stats()
    }
}

private enum class Screen { HOME, GAME, RULES, SETTINGS }

@Composable
private fun App(prefs: Prefs) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var settings by remember { mutableStateOf(prefs.settings()) }
    var stats by remember { mutableStateOf(prefs.stats()) }

    MaterialTheme(colorScheme = darkColorScheme(primary = TableColors.Gold, surface = TableColors.Panel)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(TableColors.Wood)
                .windowInsetsPadding(WindowInsets.displayCutout),
        ) {
            when (screen) {
                Screen.HOME -> HomeScreen(
                    stats = stats,
                    playerName = settings.playerName.ifBlank { "You" },
                    onPlay = { screen = Screen.GAME },
                    onRules = { screen = Screen.RULES },
                    onSettings = { screen = Screen.SETTINGS },
                )
                Screen.GAME -> GameScreen(
                    settings = settings,
                    onExit = { screen = Screen.HOME },
                    onMatchEnd = { won -> stats = prefs.recordMatch(won) },
                )
                Screen.RULES -> RulesScreen(onBack = { screen = Screen.HOME })
                Screen.SETTINGS -> SettingsScreen(
                    settings = settings,
                    onChange = { settings = it; prefs.save(it) },
                    onBack = { screen = Screen.HOME },
                )
            }
        }
    }
}
