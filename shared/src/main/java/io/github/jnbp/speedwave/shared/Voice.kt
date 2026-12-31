package io.github.jnbp.speedwave.shared

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import io.github.jnbp.speedwave.core.Announcer
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Sentence
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.Speech
import io.github.jnbp.speedwave.core.VoiceLevel
import io.github.jnbp.speedwave.core.VoiceWhere
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * The voice in the ear. Sentences are put together from recordings that come with the app, so
 * nothing is sent anywhere; music gets quieter while it speaks. If a recording is missing, the
 * voice of the system reads the sentence.
 */
object Voice {
    private var announcer: Announcer? = null
    private var announcing: String? = null
    private var lookedMs = 0L
    private var headphones = false

    private val quietFlow = MutableStateFlow(false)

    /** Silent for the rest of this measurement, from the notification. */
    val quiet: StateFlow<Boolean> = quietFlow

    internal fun toggleQuiet() {
        quietFlow.value = !quietFlow.value
        if (quietFlow.value) stop()
    }

    private val german: Boolean get() = Speedwave.app.resources.configuration.locales[0]?.language == Locale.GERMAN.language

    fun speech() = Speech(Store.settings.value.unit, german)

    @Synchronized
    internal fun update(state: LiveState) {
        val settings = Store.settings.value
        if (state.sessionId != announcing) {
            announcing = state.sessionId
            announcer = Announcer(state.sessionId)
            quietFlow.value = false
        }
        // Followed even while silent, so that switching it on brings no old news.
        val sentence = announcer?.update(state, settings, speech(), Store.record(state.profile, state.sessionId), Battery.percent(Speedwave.app)) ?: return
        if (!quietFlow.value && speaksHere()) speak(sentence)
    }

    /** A sentence of its own occasion, unless the voice is off. */
    internal fun say(what: (Speech) -> Sentence) {
        if (!quietFlow.value && speaksHere()) speak(what(speech()))
    }

    /** Whether this device is the one that speaks right now. */
    fun speaksHere(): Boolean {
        val settings = Store.settings.value
        if (settings.voice == VoiceLevel.Off) return false
        val here = Speedwave.device.source
        return when (settings.voiceWhere) {
            VoiceWhere.Phone -> here == Source.Phone && (settings.voiceAloud || hasHeadphones())
            VoiceWhere.Watch -> here == Source.Watch && (settings.voiceAloud || hasHeadphones())
            // Out loud only from one of the two.
            VoiceWhere.Auto -> hasHeadphones() || settings.voiceAloud && (here == Source.Phone || !Link.connected.value)
        }
    }

    fun hasHeadphones(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lookedMs > 3_000) {
            lookedMs = now
            headphones = audio().getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in earTypes }
        }
        return headphones
    }

    private val earTypes = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID,
    )

    private fun audio() = Speedwave.app.getSystemService(AudioManager::class.java)

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()

    private val thread = HandlerThread("voice").apply { start() }
    private val handler = Handler(thread.looper)
    private var playing: List<MediaPlayer> = emptyList()

    /** Says it now, whatever was being said before; [onDone] comes on the main thread. */
    fun speak(sentence: Sentence, onDone: () -> Unit = {}) {
        val done = { Handler(Speedwave.app.mainLooper).post(onDone); Unit }
        handler.post {
            hush()
            // Not into a phone call.
            if (audio().mode != AudioManager.MODE_NORMAL) return@post done()
            audio().requestAudioFocus(focus)
            if (!playPieces(sentence.pieces, done)) read(sentence.text) {
                audio().abandonAudioFocusRequest(focus)
                done()
            }
        }
    }

    fun stop() {
        handler.post(::hush)
    }

    private fun hush() {
        playing.forEach { runCatching { it.release() } }
        playing = emptyList()
        runCatching { reader?.stop() }
        audio().abandonAudioFocusRequest(focus)
    }

    /** One piece after the other without a gap; false when one is missing. */
    private fun playPieces(pieces: List<String>, done: () -> Unit): Boolean {
        val players = ArrayList<MediaPlayer>()
        val folder = if (german) "voice/de" else "voice/en"
        try {
            for (piece in pieces) {
                val player = MediaPlayer()
                players += player
                player.setAudioAttributes(attributes)
                Speedwave.app.assets.openFd("$folder/$piece.ogg").use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                player.prepare()
            }
        } catch (e: Exception) {
            Log.i(TAG, "no recording of $pieces (${e.javaClass.simpleName})")
            players.forEach { it.release() }
            return false
        }
        if (players.isEmpty()) return false
        players.zipWithNext { a, b -> runCatching { a.setNextMediaPlayer(b) } }
        players.last().setOnCompletionListener {
            handler.post {
                if (playing === players) hush()
                done()
            }
        }
        playing = players
        players.first().start()
        return true
    }

    private var reader: TextToSpeech? = null
    private var ready = false

    /** With the voice of the system. */
    private fun read(text: String, done: () -> Unit) {
        val known = reader
        if (known != null && ready) return readWith(known, text, done)
        if (known != null) return done()
        reader = TextToSpeech(Speedwave.app) { status ->
            handler.post {
                ready = status == TextToSpeech.SUCCESS
                val fresh = reader
                if (ready && fresh != null) readWith(fresh, text, done) else {
                    hush()
                    done()
                }
            }
        }
    }

    private fun readWith(reader: TextToSpeech, text: String, done: () -> Unit) {
        reader.setLanguage(if (german) Locale.GERMAN else Locale.ENGLISH)
        reader.setAudioAttributes(attributes)
        reader.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = finish()

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = finish()
            private fun finish() {
                handler.post {
                    audio().abandonAudioFocusRequest(focus)
                    done()
                }
            }
        })
        reader.speak(text, TextToSpeech.QUEUE_FLUSH, null, "speedwave")
    }
}
