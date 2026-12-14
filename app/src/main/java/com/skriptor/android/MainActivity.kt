package com.skriptor.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.skriptor.android.service.RecordingState
import com.skriptor.android.ui.HomeScreen
import com.skriptor.android.ui.RecordScreen
import com.skriptor.android.ui.SettingsScreen
import com.skriptor.android.ui.SkriptorViewModel
import com.skriptor.android.ui.TranscriptScreen
import com.skriptor.android.ui.theme.SkriptorTheme

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_SESSION = "open_session"
    }

    private val vm: SkriptorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            SkriptorTheme {
                SkriptorApp(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** "Teilen mit Skriptor" aus anderen Apps: geteilte Audiodatei als Quelle uebernehmen. */
    private fun handleShare(intent: Intent?) {
        intent?.getStringExtra(EXTRA_OPEN_SESSION)?.let { id ->
            intent.removeExtra(EXTRA_OPEN_SESSION)
            vm.requestOpen(id)
            return
        }
        if (intent?.action != Intent.ACTION_SEND) return
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        vm.pickFile(uri)
    }
}

object Routes {
    const val HOME = "home"
    const val RECORD = "record"
    const val SETTINGS = "settings"
    const val TRANSCRIPT = "transcript/{id}"
    fun transcript(id: String) = "transcript/$id"
}

@Composable
fun SkriptorApp(vm: SkriptorViewModel) {
    val nav = rememberNavController()
    val state by vm.state.collectAsStateWithLifecycle()

    // Nach erfolgreicher Transkription direkt ins Protokoll springen.
    LaunchedEffect(state.openSessionId) {
        state.openSessionId?.let { id ->
            vm.consumeNavigation()
            nav.navigate(Routes.transcript(id))
        }
    }

    // Laeuft noch eine Aufnahme (z. B. App ueber die Benachrichtigung neu geoeffnet), direkt dorthin.
    val recording = state.recording is RecordingState.Recording
    LaunchedEffect(recording) {
        if (recording && nav.currentDestination?.route != Routes.RECORD) nav.navigate(Routes.RECORD)
    }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                vm = vm,
                onOpen = { nav.navigate(Routes.transcript(it)) },
                onRecord = { nav.navigate(Routes.RECORD) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.RECORD) {
            RecordScreen(vm = vm, onDone = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(vm = vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.TRANSCRIPT) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            TranscriptScreen(vm = vm, id = id, onBack = { nav.popBackStack() })
        }
    }
}
