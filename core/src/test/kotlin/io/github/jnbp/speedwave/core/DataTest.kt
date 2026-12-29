package io.github.jnbp.speedwave.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.Locale

class DataTest {
    private fun fixes(count: Int, from: Long = 5_000L, speedAcc: Float = 0.5f, speed: Float = 8f) =
        List(count) { Fix(from + it * 1000L, 52.5 + it * 1e-5, 13.4, speed + it % 3, speedAcc, 34.5f + it % 5, 4.2f) }

    @Test fun sessionsSurviveTheRoundTrip() {
        val session = Session("a1", 5_000, 65_000, Profile.Snow, Source.Watch, fixes(60) + Fix(66_000, -33.9, 151.2, Float.NaN))
        val data = SessionCodec.encode(session)
        assertEquals(session, SessionCodec.decode(data))
        assertTrue("${data.size} bytes", data.size < 60 * 12)
    }

    @Test fun aTornRecordingIsReadUpToTheLastWholeFix() {
        val bytes = ByteArrayOutputStream()
        val writer = FixWriter(DataOutputStream(bytes), 5_000)
        fixes(10).forEach(writer::write)
        val torn = bytes.toByteArray().dropLast(2).toByteArray()
        assertEquals(fixes(9), SessionCodec.readOpenFixes(torn, 5_000))
    }

    @Test fun theBetterDeviceLeadsAndTheOtherFillsGaps() {
        val good = fixes(100, speedAcc = 0.3f, speed = 8f).filterIndexed { i, _ -> i !in 40..59 }
        val poor = fixes(100, from = 5_400, speedAcc = 1.5f, speed = 20f)
        val merged = mergeFixes(poor, good)
        assertEquals(merged, mergeFixes(good, poor))
        assertTrue(merged.zipWithNext().all { (a, b) -> a.timeMs < b.timeMs })
        assertTrue(merged.count { it.speed >= 20f } in 15..20)
        assertTrue(merged.size in 95..100)
    }

    @Test fun settingsKeepTheLaterChangeOfEachValue() {
        val phone = Settings().with(Settings.UNIT, "mph", 100).with(Settings.DIAL, "arc", 300)
        val watch = Settings().with(Settings.UNIT, "ms", 200).with(Settings.DIAL_RIM, "1", 50)
        val merged = phone.merge(watch)
        assertEquals(merged, watch.merge(phone))
        assertEquals(SpeedUnit.Ms, merged.unit)
        assertEquals(DialStyle.Arc, merged.dial)
        assertTrue(merged.dialRim)
        assertEquals(merged, Settings.decode(merged.encode()))
    }

    @Test fun aChangeWinsEvenWithAClockSetBack() {
        val s = Settings().with(Settings.UNIT, "mph", 1_000).with(Settings.UNIT, "ms", 10)
        assertEquals(SpeedUnit.Ms, Settings().with(Settings.UNIT, "mph", 1_000).merge(s).unit)
    }

    @Test fun unknownSettingsFallBack() {
        assertEquals(DialStyle.Rotating, Settings.decode("dial\t5\tspiral\nbroken").dial)
        assertEquals(setOf(Metric.Duration), Settings().ambientSmall)
    }

    @Test fun liveStatesTravel() {
        val engine = SpeedEngine(Profile.None, 5_000)
        (fixes(40) + fixes(40, from = 100_000)).forEach { engine.add(it) }
        val state = LiveState.of("x", Source.Phone, engine, 139_500, askStop = false)
        val back = LiveState.decode(state.encode())
        assertNotNull(back)
        assertEquals(2, back!!.runNumber)
        assertEquals(state.max, back.max, 0f)
        assertEquals(state.current!!.speeds.size, back.current!!.speeds.size)
        assertEquals(1, back.best!!.number)
        assertTrue(state.encode().size < 20_000)
        assertNull(LiveState.decode(byteArrayOf(9, 1, 2)))
    }

    @Test fun formats() {
        val de = SpeedFormat(SpeedUnit.Kmh, Locale.GERMANY)
        assertEquals("63,2", de.fine(17.555f))
        assertEquals("47", de.live(13.05f))
        assertEquals("8,4 km", de.distance(8_400.0))
        assertEquals("1.605 m", de.height(1605f))
        assertEquals("1:49:08", SpeedFormat.duration(6_548_000))
        assertEquals(80, scaleEnd(63.2f))
    }

    @Test fun gpxHasEveryPoint() {
        val session = Session("a", 5_000, 65_000, Profile.None, Source.Phone, fixes(20))
        val points = SpeedEngine.replay(session.fixes, session.profile, session.startMs, session.endMs).second
        val gpx = gpxOf(session, points, "A & B")
        assertEquals(20, "<trkpt".toRegex().findAll(gpx).count())
        assertTrue(gpx.contains("A &amp; B"))
    }

    @Test
    fun `a recording goes on where its file ended`() {
        val fixes = List(30) { Fix(1_000L * it, 47.0 + it * 1e-4, 9.0 - it * 1e-4, it / 2f, 0.3f, 1800f - it, 4f) }
        val bytes = java.io.ByteArrayOutputStream()
        val out = java.io.DataOutputStream(bytes)
        val first = FixWriter(out, 0)
        fixes.take(12).forEach(first::write)
        val read = SessionCodec.readOpenFixes(bytes.toByteArray(), 0)
        val second = FixWriter(out, 0, read.last())
        fixes.drop(12).forEach(second::write)
        val all = SessionCodec.readOpenFixes(bytes.toByteArray(), 0)
        assertEquals(fixes.map { it.timeMs }, all.map { it.timeMs })
        assertEquals(fixes.last().lat, all.last().lat, 1e-6)
        assertEquals(fixes.last().speed, all.last().speed, 0.01f)
        assertEquals(fixes.last().alt, all.last().alt, 0.1f)
    }

    @Test
    fun `the ride of the self-test comes out as planned`() {
        val engine = SpeedEngine(Profile.Skateboard, 0)
        for (t in 1..DemoRide.SECONDS) engine.add(DemoRide.fix(0, t * 1000L + 40))
        val s = engine.finished(DemoRide.SECONDS * 1000L)
        assertEquals(DemoRide.TOP, s.max, 0.3f)
        assertEquals(DemoRide.RUNS, s.runs.size)
        val metres = DemoRide.metresTo(DemoRide.SECONDS.toFloat())
        assertEquals(metres, s.distance, metres * 0.05)
    }

    @Test
    fun `a new maximum buzzes once and only after the peak`() {
        val alert = PeakAlert()
        // The first peak only sets the mark.
        assertEquals(listOf(false, false, false), listOf(4f to 4f, 8f to 8f, 5f to 8f).map { alert.update(it.first, it.second) })
        assertEquals(listOf(false, false, true, false), listOf(7f to 8f, 9f to 9f, 6f to 9f, 3f to 9f).map { alert.update(it.first, it.second) })
    }

    @Test
    fun `the speed warning comes once per crossing`() {
        val alert = LimitAlert()
        assertEquals(listOf(false, true, false, false, false, true), listOf(9f, 11f, 12f, 9.5f, 8f, 10.5f).map { alert.update(it, 10f) })
        assertEquals(false, alert.update(50f, 0f))
    }

    @Test
    fun `acceleration from a standstill`() {
        fun point(t: Long, v: Float) = TrackPoint(t, 47.0, 9.0, v, 0f, true)
        val points = listOf(0f, 0f, 2f, 4f, 6f, 8f, 3f, 0f, 4f, 8f, 9f).mapIndexed { i, v -> point(i * 1000L, v) }
        assertEquals(1_500L, accelerationMs(points, 6f))
        assertEquals(null, accelerationMs(points, 12f))
    }

    @Test
    fun `the new settings survive the way to the other device`() {
        val s = Settings().with(Settings.STILL, "5", 1).with(Settings.LIMIT, "30", 1).with(Settings.WARN, "40", 1).with(Settings.BUZZ_MAX, "0", 1)
        val back = Settings.decode(s.encode())
        assertEquals(5, back.stillMinutes)
        assertEquals(30, back.limitMinutes)
        assertEquals(40, back.warnKmh)
        assertEquals(false, back.buzzMax)
        assertEquals(null, Settings().with(Settings.STILL, "0", 1).stillMinutes)
    }

    @Test
    fun `tile and widget start as long as the app unless told otherwise`() {
        val app = Settings().with(Settings.LIMIT, "60", 1)
        assertEquals(60, app.quickMinutes)
        assertEquals(30, app.with(Settings.QUICK, "30", 1).quickMinutes)
        assertEquals(0, app.with(Settings.QUICK, "0", 1).quickMinutes)
        assertEquals(60, app.with(Settings.QUICK, "30", 1).with(Settings.QUICK, "-1", 2).quickMinutes)
    }
}
