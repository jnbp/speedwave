package io.github.jnbp.speedwave

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.jnbp.speedwave.shared.Link
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Wish
import io.github.jnbp.speedwave.ui.App
import io.github.jnbp.speedwave.ui.SpeedwaveTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** What a widget, the quick settings tile or a notification asked for; taken once by the screen. */
    private val asked = MutableStateFlow<Wish?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) take(intent)
        setContent {
            SpeedwaveTheme {
                App(asked)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        asked.value = Speedwave.wishOf(intent)
    }

    override fun onStart() {
        super.onStart()
        Recorder.viewers++
        Recorder.recover(this)
        Link.catchUp()
    }

    override fun onStop() {
        Recorder.viewers--
        super.onStop()
    }
}
