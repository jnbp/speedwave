package io.github.jnbp.speedwave.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.drawText
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.Curve
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.Result
import io.github.jnbp.speedwave.shared.dayPaths
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.R as S

private const val WIDTH = 1080
private const val HEIGHT = 1350
private const val SIDE = 80f

/** A ride as a picture to share: the top speed over the hills of the day. No map, so no place is given away. */
fun ridePicture(context: Context, result: Result, curves: List<Curve>, format: SpeedFormat, ground: Ground, date: String): Bitmap {
    val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val face = ResourcesCompat.getFont(context, S.font.archivo)
    fun paint(size: Float, color: Color, weight: Int = 500, width: Int = 100) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = size
        this.color = color.toArgb()
        fontVariationSettings = "'wght' $weight, 'wdth' $width"
    }
    val summary = result.summary
    canvas.drawColor(ground.color.toArgb())

    canvas.drawText("Speedwave", SIDE, 130f, paint(46f, ground.on, 650))
    val about = listOfNotNull(result.session.profile.takeIf { it != Profile.None }?.let { context.getString(it.label) }, date).joinToString(", ")
    canvas.drawText(about, SIDE, 188f, paint(38f, ground.on.copy(alpha = 0.8f)))

    val number = format.fine(summary.max)
    val big = paint(330f, ground.on, 650, 112)
    // Three digits before the point need a little less.
    while (big.measureText(number) > WIDTH - 2 * SIDE - 170f) big.textSize -= 10f
    canvas.drawText(number, SIDE - 12f, 560f, big)
    canvas.drawText(format.unit.label, SIDE + big.measureText(number) + 6f, 560f, paint(58f, ground.on, 600))
    canvas.drawText(context.getString(R.string.picture_top), SIDE, 640f, paint(44f, ground.on.copy(alpha = 0.8f)))

    val floor = 1130f
    val fastest = curves.indices.maxByOrNull { curves[it].max }
    dayPaths(curves, 0f, WIDTH.toFloat(), floor, 380f).forEachIndexed { i, path ->
        canvas.drawPath(path, paint(1f, if (i == fastest) ground.key else ground.chip))
    }
    canvas.drawRect(0f, floor, WIDTH.toFloat(), HEIGHT.toFloat(), paint(1f, ground.chip))
    val counting = result.session.counting
    val values = listOf(
        when {
            counting.mode == Mode.Descents -> context.getString(S.string.descents) to summary.runs.size.toString()
            counting.mode == Mode.Laps && summary.bestLap != null -> context.getString(S.string.best) to SpeedFormat.lap(summary.bestLap?.ms ?: 0)
            counting.mode == Mode.Sprint && summary.bestSprint != null -> context.getString(S.string.best_sprint_short) to context.getString(S.string.seconds_short, SpeedFormat.lap(summary.bestSprint?.ms ?: 0))
            else -> context.getString(S.string.average_moving) to format.fine(summary.averageMoving)
        },
        if (counting.mode == Mode.Descents) context.getString(S.string.down) to format.height(summary.runDrop) else context.getString(S.string.distance) to format.distance(summary.distance),
        context.getString(S.string.duration) to SpeedFormat.duration(summary.elapsedMs),
    )
    val slot = (WIDTH - 2 * SIDE) / values.size
    values.forEachIndexed { i, (title, value) ->
        canvas.drawText(title, SIDE + i * slot, floor + 88f, paint(34f, ground.onChip))
        canvas.drawText(value, SIDE + i * slot, floor + 152f, paint(54f, ground.onChip, 650, 108))
    }
    return bitmap
}
