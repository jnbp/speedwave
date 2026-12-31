package io.github.jnbp.speedwave.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jnbp.speedwave.core.Sentence
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.Speech
import io.github.jnbp.speedwave.core.VoiceLevel
import io.github.jnbp.speedwave.core.VoiceWhere
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.Voice
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.text
import kotlinx.coroutines.flow.drop
import io.github.jnbp.speedwave.shared.R as S

/** A ride made up to show what is said on it, with the time. */
fun sampleRide(speech: Speech): List<Pair<String, Sentence>> = listOf(
    "0:42" to speech.max(38 / 3.6f),
    "1:30" to speech.speed(31 / 3.6f),
    "2:15" to speech.distance(2_000.0),
    "3:05" to speech.record(52 / 3.6f),
    "3:20" to speech.limit(50 / 3.6f),
    "4:10" to speech.run(4, 1_800.0, 52 / 3.6f),
    "5:20" to speech.lap(69_800, true),
    "6:05" to speech.sprint(4_800, true),
    "7:00" to speech.battery(60),
)

/** One control for how much is said, and below it a ride with exactly these sentences. A tap on one silences it for good. */
@Composable
fun VoiceScreen(settings: Settings, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val speech = remember(settings.unit) { Voice.speech() }
    val all = remember(speech) { sampleRide(speech) }
    val muted = settings.voiceMuted
    val heard = all.filter { (_, sentence) -> sentence.said?.let { settings.voice >= it.from } == true }
    var playing by remember { mutableIntStateOf(-1) }
    fun stop() {
        playing = -1
        Voice.stop()
    }
    fun play(index: Int) {
        val next = heard.drop(index).indexOfFirst { it.second.said !in muted }
        if (next < 0) return stop()
        val now = index + next
        playing = now
        Voice.speak(heard[now].second) { if (playing == now) play(now + 1) }
    }
    DisposableEffect(Unit) { onDispose { Voice.stop() } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageHead(stringResource(S.string.voice), onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Segments(VoiceLevel.entries, settings.voice, { stringResource(it.label) }, scheme.surfaceContainerHigh, scheme.primary, scheme.onPrimary, scheme.onSurface) {
                stop()
                Store.change(Settings.VOICE, it.id)
            }
            Text(stringResource(settings.voice.text), fontSize = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
            Column(Modifier.animateContentSize().drawBehind {
                if (heard.isNotEmpty()) drawLine(scheme.outlineVariant, Offset(63.dp.toPx(), 22.dp.toPx()), Offset(63.dp.toPx(), size.height - 22.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            }) {
                heard.forEachIndexed { i, (time, sentence) ->
                    val said = sentence.said ?: return@forEachIndexed
                    val off = said in muted
                    val now = i == playing
                    val bubble by animateColorAsState(if (now) scheme.tertiary else scheme.surfaceContainerHigh, label = "bubble")
                    val dot by animateDpAsState(if (now) 20.dp else 13.dp, label = "dot")
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(!off, interactionSource = null, indication = null, role = Role.Checkbox) { on ->
                            stop()
                            Store.change(Settings.VOICE_MUTED, (if (on) muted - said else muted + said).joinToString(",") { it.id })
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(time, fontSize = 14.sp, color = scheme.onSurfaceVariant, modifier = Modifier.width(48.dp))
                        Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(dot).background(if (off) scheme.outlineVariant else scheme.tertiary, CircleShape)) }
                        Text(
                            sentence.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = if (now) scheme.onTertiary else scheme.onSurface,
                            textDecoration = if (off) TextDecoration.LineThrough else null,
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp).alpha(if (off) 0.5f else 1f)
                                .background(bubble, RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)).padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
            }
            if (settings.voice != VoiceLevel.Off) {
                Text(stringResource(S.string.voice_mute_hint), color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                Heading(S.string.voice_where)
                Choices(VoiceWhere.entries, { it == settings.voiceWhere }, { stringResource(it.label) }) { Store.change(Settings.VOICE_WHERE, it.id) }
                Text(stringResource(S.string.voice_where_text), color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                Toggle(S.string.voice_aloud, S.string.voice_aloud_text, settings.voiceAloud, Settings.VOICE_ALOUD)
            }
            Spacer(Modifier.height(12.dp))
        }
        BigButton(
            stringResource(if (playing >= 0) S.string.stop else S.string.voice_sample), scheme.primary, scheme.onPrimary,
            Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), enabled = settings.voice != VoiceLevel.Off,
        ) { if (playing >= 0) stop() else play(0) }
    }
}
