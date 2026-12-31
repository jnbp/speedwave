package io.github.jnbp.speedwave.shared

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import kotlin.math.cos
import kotlin.math.sin

/** The dial small enough for the status bar and for the notification: a scale, lit up to the speed, and a needle. */
internal object NoticePictures {
    private const val FROM = 140f
    private const val SWEEP = 260f

    /** White on clear, as the status bar wants it. [share]: 0 to 1 of the scale. */
    fun icon(share: Float): Bitmap = draw(96, share, Color.WHITE, Color.argb(120, 255, 255, 255), Color.WHITE, null)

    /** In the colours of the phone. */
    fun large(context: Context, share: Float): Bitmap = draw(
        192, share, context.getColor(android.R.color.system_accent1_600), context.getColor(android.R.color.system_accent1_200),
        context.getColor(android.R.color.system_accent3_600), context.getColor(android.R.color.system_accent1_50),
    )

    private fun draw(px: Int, share: Float, lit: Int, rest: Int, needle: Int, ground: Int?): Bitmap {
        val bitmap = createBitmap(px, px)
        val canvas = Canvas(bitmap)
        val middle = px / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (ground != null) canvas.drawCircle(middle, middle, middle, paint.apply { color = ground })
        val radius = px * if (ground == null) 0.42f else 0.36f
        val centre = middle + px * 0.04f
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = px * if (ground == null) 0.12f else 0.09f
        val now = SWEEP * share.coerceIn(0f, 1f)
        paint.color = rest
        canvas.drawArc(middle - radius, centre - radius, middle + radius, centre + radius, FROM, SWEEP, false, paint)
        paint.color = lit
        if (now > 1f) canvas.drawArc(middle - radius, centre - radius, middle + radius, centre + radius, FROM, now, false, paint)
        val angle = Math.toRadians((FROM + now).toDouble())
        paint.color = needle
        paint.strokeWidth = px * 0.11f
        val reach = radius * 0.62f
        canvas.drawLine(middle, centre, middle + reach * cos(angle).toFloat(), centre + reach * sin(angle).toFloat(), paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(middle, centre, px * 0.09f, paint)
        return bitmap
    }
}
