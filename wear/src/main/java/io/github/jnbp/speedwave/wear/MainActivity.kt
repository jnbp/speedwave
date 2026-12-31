package io.github.jnbp.speedwave.wear

import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.jnbp.speedwave.shared.Link
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Wish
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val asked = MutableStateFlow<Wish?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) take(intent)
        setContent { WatchTheme { WatchApp(asked) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean = Crown.take(this, event) || super.dispatchGenericMotionEvent(event)

    private fun take(intent: Intent?) {
        asked.value = Speedwave.wishOf(intent)
    }

    override fun onStart() {
        super.onStart()
        Recorder.recover(this)
        Link.catchUp()
    }
}
