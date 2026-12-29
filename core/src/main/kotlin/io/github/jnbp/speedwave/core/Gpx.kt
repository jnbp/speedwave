package io.github.jnbp.speedwave.core

import java.time.Instant
import java.util.Locale

/** The track as GPX 1.1, one segment per stretch without a longer gap. */
fun gpxOf(session: Session, points: List<TrackPoint>, name: String): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"Speedwave\" xmlns=\"http://www.topografix.com/GPX/1/1\" xmlns:sw=\"https://github.com/jnbp/speedwave\">\n")
    append("  <metadata><time>").append(Instant.ofEpochMilli(session.startMs)).append("</time></metadata>\n")
    append("  <trk><name>").append(escaped(name)).append("</name>\n    <trkseg>\n")
    var before: TrackPoint? = null
    for (point in points) {
        if (before != null && point.timeMs - before.timeMs > 30_000) append("    </trkseg>\n    <trkseg>\n")
        append(String.format(Locale.ROOT, "      <trkpt lat=\"%.6f\" lon=\"%.6f\">", point.lat, point.lon))
        if (!point.alt.isNaN()) append(String.format(Locale.ROOT, "<ele>%.1f</ele>", point.alt))
        append("<time>").append(Instant.ofEpochMilli(point.timeMs)).append("</time>")
        append(String.format(Locale.ROOT, "<extensions><sw:speed>%.2f</sw:speed></extensions>", point.speed))
        append("</trkpt>\n")
        before = point
    }
    append("    </trkseg>\n  </trk>\n</gpx>\n")
}

private fun escaped(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
