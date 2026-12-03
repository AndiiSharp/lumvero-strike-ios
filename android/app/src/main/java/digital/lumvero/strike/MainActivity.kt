package digital.lumvero.strike

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import digital.lumvero.strike.core.save.ProfileSnapshot
import digital.lumvero.strike.core.weapons.MapId
import digital.lumvero.strike.core.weapons.Mode
import digital.lumvero.strike.render.FrameGrab
import digital.lumvero.strike.data.ProfileRepository
import digital.lumvero.strike.ui.AboutScreen
import digital.lumvero.strike.ui.HomeScreen
import digital.lumvero.strike.ui.Ink
import digital.lumvero.strike.ui.LoadoutScreen
import digital.lumvero.strike.ui.MapScreen
import digital.lumvero.strike.ui.MatchScreen
import digital.lumvero.strike.ui.ProfileScreen
import digital.lumvero.strike.ui.Screen
import digital.lumvero.strike.ui.SettingsScreen
import digital.lumvero.strike.ui.StrikeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val repo = ProfileRepository(applicationContext)
        val capture = intent.getBooleanExtra("lumvero.capture", false)
        val bench = intent.getBooleanExtra("lumvero.bench", false)
        if (capture) FrameGrab.arm(filesDir)
        setContent {
            StrikeTheme {
                Box(Modifier.fillMaxSize().background(Ink)) {
                    Root(repo, capture || bench)
                }
            }
        }
    }
}

@Composable
private fun Root(repo: ProfileRepository, capture: Boolean) {
    var profile by remember { mutableStateOf<ProfileSnapshot?>(null) }
    var refused by remember { mutableStateOf(false) }
    var screen by remember {
        mutableStateOf<Screen>(if (capture) Screen.Match(Mode.GEFECHT, MapId.WERKHOF, false) else Screen.Home)
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        val loaded = repo.load()
        profile = loaded.profile
        refused = loaded.refused
    }
    val current = profile ?: return
    fun edit(next: ProfileSnapshot) {
        if (refused) return
        profile = next
        scope.launch { repo.save(next) }
    }
    when (val shown = screen) {
        Screen.Home -> HomeScreen(refused) { screen = it }
        is Screen.Maps -> MapScreen(shown.mode, { screen = Screen.Home }) { map ->
            screen = Screen.Match(shown.mode, map, false)
        }
        is Screen.Match -> MatchScreen(shown.mode, shown.map, shown.tutorial, current) { session ->
            if (!refused) {
                val reward = session.consumeReward()
                val weapons = current.weaponXp.toMutableMap()
                for ((id, amount) in reward.weaponXp) weapons[id] = (weapons[id] ?: 0) + amount
                edit(
                    current.copy(
                        xp = current.xp + reward.xp,
                        kills = current.kills + reward.kills,
                        deaths = current.deaths + reward.deaths,
                        plants = current.plants + reward.plants,
                        defuses = current.defuses + reward.defuses,
                        wins = current.wins + reward.wins,
                        weaponXp = weapons,
                        tutorialDone = current.tutorialDone || reward.tutorialDone
                    )
                )
            }
            screen = Screen.Home
        }
        Screen.Loadout -> LoadoutScreen(current, { screen = Screen.Home }) { edit(it) }
        Screen.Profile -> ProfileScreen(current, { screen = Screen.Home })
        Screen.Settings -> SettingsScreen(current, { screen = Screen.Home }) { edit(it) }
        Screen.About -> AboutScreen { screen = Screen.Home }
    }
}
