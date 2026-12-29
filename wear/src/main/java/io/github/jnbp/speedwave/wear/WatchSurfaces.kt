package io.github.jnbp.speedwave.wear

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.text.format.DateFormat
import androidx.compose.ui.graphics.Color
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.layout.basicImage
import androidx.wear.protolayout.layout.imageResource
import androidx.wear.protolayout.layout.inlineImageResource
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.contentDescription
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.Entry
import io.github.jnbp.speedwave.shared.QuickActivity
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.SpeedColors
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.dialPicture
import io.github.jnbp.speedwave.shared.quickStartText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.Date
import kotlin.math.roundToInt
import io.github.jnbp.speedwave.shared.R as S

/**
 * A dial round the edge with "Start" below; while measuring the maximum so far with "Stop". The
 * app stays closed.
 */
class SpeedTile : Material3TileService() {
    override suspend fun MaterialScope.tileResponse(requestParams: RequestBuilders.TileRequest): TileBuilders.Tile {
        // "Stop" was tapped: the tile is asked anew, the app stays closed.
        if (requestParams.currentState.lastClickableId == STOP) Recorder.stop()
        val running = Recorder.shown.value
        val format = SpeedFormat(Store.settings.value.unit)
        val recent = recentRide()
        val max = running?.max ?: recent?.second?.max
        val shown = format.value(max ?: 0f)
        val number = if (running == null && recent == null) "0" else format.fine(max ?: 0f)
        val caption = when {
            running != null -> getString(S.string.maximum)
            recent != null -> getString(recent.first)
            else -> getString(S.string.ready)
        }
        val note = when {
            running == null -> format.unit.label
            // With a time limit it says when it is over.
            running.endsMs > 0 -> getString(S.string.until, DateFormat.getTimeFormat(this@SpeedTile).format(Date(running.endsMs)))
            else -> "${format.unit.label}, ${format.distance(running.distance)}"
        }
        val display = requestParams.deviceConfiguration
        val px = (display.screenWidthDp * display.screenDensity).roundToInt().coerceIn(200, 600)
        val scheme = colorScheme
        val colors = SpeedColors(
            ink = Color(scheme.onBackground.staticArgb),
            accent = Color(scheme.primary.staticArgb),
            dim = Color(scheme.primary.staticArgb).copy(alpha = 0.4f),
            mark = Color(scheme.tertiary.staticArgb),
            disc = Color.Transparent,
            fill = Color(scheme.primary.staticArgb).copy(alpha = 0.5f),
            front = Color(scheme.primary.staticArgb),
            back = Color(scheme.primary.staticArgb),
        )
        val settings = Store.settings.value
        val picture = withContext(Dispatchers.Default) {
            val bitmap = dialPicture(this@SpeedTile, px, display.screenDensity, shown, settings.dial, settings.dialFill, colors, number, caption, note)
            ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        val button = primaryLayout(
            // All there is to read is in the picture behind.
            mainSlot = { text(" ".layoutString) },
            bottomSlot = {
                textEdgeButton(
                    onClick = if (running == null) launch(QuickActivity::class.java.name, "start") else stopHere(),
                    labelContent = { text((if (running != null) getString(S.string.stop) else quickStartText(resources, settings.quickMinutes)).layoutString) },
                )
            },
            // Anywhere else on the tile: into the app.
            onClick = launch(MainActivity::class.java.name, "open"),
        )
        val layout = Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .addContent(
                protoLayoutScope.basicImage(
                    resource = imageResource(inlineImage = inlineImageResource(picture, px, px)),
                    width = expand(),
                    height = expand(),
                    modifier = LayoutModifier.contentDescription("$caption $number $note"),
                ),
            )
            .addContent(button)
            .build()
        return TileBuilders.Tile.Builder()
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
            .build()
    }

    private fun launch(activity: String, id: String): Clickable {
        val target = ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(activity).build()
        return Clickable.Builder().setId(id).setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(target).build()).build()
    }

    private fun stopHere(): Clickable =
        Clickable.Builder().setId(STOP).setOnClick(ActionBuilders.LoadAction.Builder().build()).build()

    private companion object {
        const val STOP = "stop"
    }
}

private suspend fun recentRide(): Pair<Int, Entry>? = Store.recent(withTimeoutOrNull(2_000) { Store.history.filterNotNull().first() })

/** One number for the watch face; a tap opens the app. */
abstract class NumberComplication(private val title: Int, private val sample: String) : SuspendingComplicationDataSourceService() {
    /** In m/s; null: nothing to show. */
    protected abstract suspend fun value(): Float?

    protected abstract fun text(format: SpeedFormat, value: Float): String

    override fun getPreviewData(type: ComplicationType): ComplicationData? = data(type, sample, "km/h")

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val format = SpeedFormat(Store.settings.value.unit)
        return data(request.complicationType, value()?.let { text(format, it) } ?: "–", format.unit.label)
    }

    private fun data(type: ComplicationType, number: String, unit: String): ComplicationData? {
        val description = PlainComplicationText.Builder("${getString(title)} $number $unit").build()
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, S.drawable.ic_wave)).build()
        val tap = PendingIntent.getActivity(this, 21, Speedwave.openApp(this), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder(number).build(), description)
                .setMonochromaticImage(icon).setTapAction(tap).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(PlainComplicationText.Builder("$number $unit").build(), description)
                .setTitle(PlainComplicationText.Builder(getString(title)).build()).setMonochromaticImage(icon).setTapAction(tap).build()
            else -> null
        }
    }
}

/** The maximum of the running measurement, else the best of today or of the last days. */
class MaxComplication : NumberComplication(S.string.maximum, "63.2") {
    override suspend fun value(): Float? = Recorder.shown.value?.max ?: recentRide()?.second?.max
    override fun text(format: SpeedFormat, value: Float) = format.fine(value)
}

/** The speed right now, as often as the watch lets a complication refresh. */
class SpeedComplication : NumberComplication(S.string.live_speed, "47") {
    override suspend fun value(): Float? = Recorder.shown.value?.speed
    override fun text(format: SpeedFormat, value: Float) = format.live(value)
}
