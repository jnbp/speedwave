package io.github.jnbp.speedwave.wear

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.text.format.DateFormat
import androidx.compose.ui.graphics.Color
import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Image
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.contentDescription
import androidx.wear.protolayout.modifiers.toProtoLayoutModifiers
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.google.common.util.concurrent.ListenableFuture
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
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.Date
import kotlin.math.roundToInt
import io.github.jnbp.speedwave.shared.R as S

/**
 * A dial round the edge with "Start" below; while measuring the maximum so far with "Stop". The
 * app stays closed.
 */
class SpeedTile : TileService() {
    /** A layout and the picture on it, named after what it shows: a new one is fetched, an old one is not. */
    private class Drawn(val name: String, val picture: ByteArray, val layout: LayoutElement)

    /** Handed over on request: older watches do not take the picture along with the tile. */
    @Volatile
    private var last: Drawn? = null

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Default, launchUndispatched = false) {
            // "Stop" was tapped: the tile is asked anew, the app stays closed.
            if (requestParams.currentState.lastClickableId == STOP) Recorder.stop()
            val drawn = draw(requestParams.deviceConfiguration)
            TileBuilders.Tile.Builder()
                .setResourcesVersion(drawn.name)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(drawn.layout))
                .build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Default, launchUndispatched = false) {
            // Another instance drew it, or it is out of date: draw it anew.
            val drawn = last?.takeIf { it.name == requestParams.version } ?: draw(requestParams.deviceConfiguration)
            val px = pixels(requestParams.deviceConfiguration)
            val picture = ResourceBuilders.InlineImageResource.Builder().setData(drawn.picture).setWidthPx(px).setHeightPx(px).build()
            ResourceBuilders.Resources.Builder()
                .setVersion(requestParams.version)
                .addIdToImageMapping(requestParams.version, ResourceBuilders.ImageResource.Builder().setInlineResource(picture).build())
                .build()
        }

    private fun pixels(display: DeviceParameters) = (display.screenWidthDp * display.screenDensity).roundToInt().coerceIn(200, 600)

    private suspend fun draw(display: DeviceParameters): Drawn {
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
        val px = pixels(display)
        var name = ""
        var picture = ByteArray(0)
        val layout = materialScope(this, display) {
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
            picture = ByteArrayOutputStream().also {
                dialPicture(this@SpeedTile, px, display.screenDensity, shown, settings.dial, settings.dialFill, colors, number, caption, note).compress(Bitmap.CompressFormat.PNG, 100, it)
            }.toByteArray()
            name = picture.contentHashCode().toString()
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
            Box.Builder()
                .setWidth(expand())
                .setHeight(expand())
                .addContent(
                    Image.Builder().setResourceId(name).setWidth(expand()).setHeight(expand())
                        .setModifiers(LayoutModifier.contentDescription("$caption $number $note").toProtoLayoutModifiers()).build(),
                )
                .addContent(button)
                .build()
        }
        return Drawn(name, picture, layout).also { last = it }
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
