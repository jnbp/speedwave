package io.github.jnbp.speedwave.shared

import android.content.Context
import android.location.LocationManager
import androidx.annotation.StringRes
import androidx.core.app.NotificationManagerCompat
import io.github.jnbp.speedwave.core.DemoRide
import io.github.jnbp.speedwave.core.MainView
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.gpxOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/** One line of the report. [ok] null: could not be tested here. */
class Check(@param:StringRes val title: Int, val ok: Boolean?, val detail: String = "")

class TestReport(val sessionId: String, val checks: List<Check>)

/**
 * The hidden self-test: rides [DemoRide] through everything but the receiver itself, turns the
 * pages meanwhile, stops, and compares what came out with what went in.
 */
object SelfTest {
    private val viewFlow = MutableStateFlow<MainView?>(null)
    private val reportFlow = MutableStateFlow<TestReport?>(null)
    private var job: Job? = null

    /** The page to show while the test runs, instead of the chosen one. */
    val view: StateFlow<MainView?> = viewFlow
    val report: StateFlow<TestReport?> = reportFlow

    val running: Boolean get() = job?.isActive == true

    fun start(context: Context) {
        if (running || Recorder.shown.value != null || !Recorder.hasPermission(context)) return
        reportFlow.value = null
        val app = context.applicationContext
        Recorder.start(context, demo = true)
        val id = Recorder.own.value?.sessionId ?: return
        job = Speedwave.scope.launch {
            try {
                ride(app, id)
            } finally {
                viewFlow.value = null
            }
        }
    }

    private suspend fun ride(context: Context, id: String) {
        val views = MainView.entries
        for (second in 0 until DemoRide.SECONDS) {
            viewFlow.value = views[(second / VIEW_SECONDS) % views.size]
            delay(1000)
            // Stopped by hand: no report.
            if (Recorder.own.value?.sessionId != id) return
        }
        Recorder.stop()
        var waited = 0
        while (!Store.has(id) && waited++ < 50) delay(200)
        delay(1500)
        reportFlow.value = TestReport(id, checks(context, id))
    }

    private suspend fun checks(context: Context, id: String): List<Check> {
        val format = SpeedFormat(Store.settings.value.unit)
        val result = Store.load(id)
        val summary = result?.summary
        val metres = DemoRide.metresTo(DemoRide.SECONDS.toFloat())
        val connected = Link.reachable()
        return listOf(
            Check(
                R.string.test_max, summary != null && abs(summary.max - DemoRide.TOP) < 0.5f,
                "${format.fine(summary?.max ?: 0f)} / ${format.fine(DemoRide.TOP)} ${format.unit.label}",
            ),
            Check(
                R.string.test_distance, summary != null && abs(summary.distance - metres) < metres * 0.05,
                "${format.distance(summary?.distance ?: 0.0)} / ${format.distance(metres)}",
            ),
            Check(R.string.test_runs, summary?.runs?.size == DemoRide.RUNS, "${summary?.runs?.size ?: 0} / ${DemoRide.RUNS}"),
            Check(R.string.test_average, summary != null && summary.averageTotal > 0f && summary.averageMoving > summary.averageTotal),
            Check(R.string.test_history, Store.history.value.orEmpty().any { it.id == id }),
            Check(
                R.string.test_gpx,
                result != null && gpxOf(result.session, result.engine.points, "Test").split("<trkpt").size - 1 == result.engine.points.size,
            ),
            Check(R.string.test_over, !Recorder.running && !RecordingService.alive),
            Check(R.string.test_notice, NotificationManagerCompat.from(context).areNotificationsEnabled()),
            Check(
                R.string.test_gps,
                context.getSystemService(LocationManager::class.java).let { it.hasProvider(LocationManager.GPS_PROVIDER) && it.isProviderEnabled(LocationManager.GPS_PROVIDER) },
            ),
            Check(R.string.test_link, connected.takeIf { it }),
            Check(R.string.test_handed_over, if (connected) Link.handedOver(id) else null),
        )
    }

    /** Closes the report; the ride goes too unless it is to be [kept]. */
    fun close(kept: Boolean) {
        val id = reportFlow.value?.sessionId
        reportFlow.value = null
        if (id != null && !kept) Store.delete(id)
    }

    private const val VIEW_SECONDS = 6
}
