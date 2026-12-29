package io.github.jnbp.speedwave.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.shared.DeviceNotes
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.SelfTest
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.Wish
import io.github.jnbp.speedwave.shared.limitText
import kotlinx.coroutines.flow.MutableStateFlow
import io.github.jnbp.speedwave.shared.R as S

private const val HOME = "home"
private const val LIVE = "live"
private const val SETTINGS = "settings"
private const val RESULT = "result:"
private const val REVIEW = "review"
private const val LICENSES = "licenses"
private const val INTRO = "intro"

@Composable
fun App(asked: MutableStateFlow<Wish?>) {
    val context = LocalContext.current
    val live by Recorder.shown.collectAsStateWithLifecycle()
    val mirror by Recorder.mirror.collectAsStateWithLifecycle()
    val finished by Recorder.finished.collectAsStateWithLifecycle()
    val settings by Store.settings.collectAsStateWithLifecycle()
    val request by asked.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(if (DeviceNotes.introSeen(context)) HOME else INTRO) }
    var explain by remember { mutableStateOf(false) }
    var testNext by remember { mutableStateOf(false) }
    var joinId by remember { mutableStateOf<String?>(null) }
    var minutes by remember { mutableIntStateOf(0) }
    var askDuration by remember { mutableStateOf(false) }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val test = testNext
        testNext = false
        if (!Recorder.hasPermission(context)) explain = true else if (test) SelfTest.start(context) else Recorder.start(context, joinId, minutes = minutes)
    }

    fun start(join: String? = null, forMinutes: Int = settings.limitMinutes) {
        joinId = join
        minutes = forMinutes
        if (Recorder.hasPermission(context)) {
            Recorder.start(context, join, minutes = forMinutes)
        } else {
            permissions.launch(
                listOfNotNull(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
                ).toTypedArray(),
            )
        }
    }

    fun startTest() {
        if (Recorder.hasPermission(context)) SelfTest.start(context) else {
            testNext = true
            permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    LaunchedEffect(request) {
        request?.let { wish ->
            if (wish.join != null) { if (!Recorder.running) start(wish.join) } else if (live == null) start()
            asked.value = null
        }
    }
    // With "both measure" and the app in sight, this device joins by itself.
    LaunchedEffect(mirror?.sessionId, settings.measureBoth) {
        val other = mirror
        if (settings.measureBoth && other != null && !Recorder.running && Recorder.hasPermission(context)) Recorder.start(context, other.sessionId)
    }
    LaunchedEffect(live != null) {
        if (live != null) page = LIVE else if (page == LIVE) page = HOME
    }
    LaunchedEffect(finished) {
        finished?.let {
            if (!SelfTest.running) page = RESULT + it
            Recorder.finished.value = null
        }
    }
    BackHandler(enabled = page != HOME && page != LIVE && page != INTRO) { page = if (page == LICENSES) SETTINGS else if (live != null) LIVE else HOME }

    LaunchedEffect(Unit) { OtherDevice.look(context, onWatch = false) }
    val report by SelfTest.report.collectAsStateWithLifecycle()
    report?.let {
        BackHandler { SelfTest.close(kept = false) }
        Surface(color = MaterialTheme.colorScheme.surface) {
            SelfTestScreen(it) { kept ->
                page = if (kept) RESULT + it.sessionId else HOME
                SelfTest.close(kept)
            }
        }
        return
    }
    Surface(color = MaterialTheme.colorScheme.surface) {
        AnimatedContent(
            targetState = page,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
            label = "page",
        ) { shown ->
            when {
                shown == INTRO -> IntroScreen(settings) {
                    DeviceNotes.setIntroSeen(context)
                    page = if (live != null) LIVE else HOME
                }
                shown == LIVE -> LiveScreen(live, settings, onSettings = { page = SETTINGS }, onJoin = { start(mirror?.sessionId) })
                shown == SETTINGS -> SettingsScreen(settings, onTest = { startTest() }, onLicenses = { page = LICENSES }, onIntro = { page = INTRO }) { page = if (live != null) LIVE else HOME }
                shown == LICENSES -> LicensesScreen { page = SETTINGS }
                shown.startsWith(RESULT) -> ResultScreen(shown.removePrefix(RESULT), settings) { page = if (live != null) LIVE else HOME }
                shown == REVIEW -> ReviewScreen(settings) { page = HOME }
                else -> HomeScreen(
                    settings, onStart = { if (settings.askDuration) askDuration = true else start() }, onReview = { page = REVIEW },
                    onOpen = { page = RESULT + it }, onSettings = { page = SETTINGS }, onTest = { startTest() },
                )
            }
        }
    }

    if (askDuration) {
        AlertDialog(
            onDismissRequest = { askDuration = false },
            title = { Text(stringResource(S.string.how_long)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Settings.LIMIT_SHORT.forEach { choice ->
                        val pick = {
                            askDuration = false
                            start(forMinutes = choice)
                        }
                        val size = Modifier.fillMaxWidth().height(52.dp)
                        if (choice == settings.limitMinutes) Button(pick, size) { Text(limitText(context.resources, choice), fontSize = 17.sp) }
                        else FilledTonalButton(pick, size) { Text(limitText(context.resources, choice), fontSize = 17.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { askDuration = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (explain) {
        val activity = context as? Activity
        val canAsk = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        AlertDialog(
            onDismissRequest = { explain = false },
            text = { Text(stringResource(S.string.location_needed)) },
            confirmButton = {
                TextButton(onClick = {
                    explain = false
                    if (canAsk) start(joinId) else context.startActivity(
                        Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                }) { Text(stringResource(if (canAsk) S.string.allow else R.string.open_settings)) }
            },
            dismissButton = { TextButton(onClick = { explain = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
