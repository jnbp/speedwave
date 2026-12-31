package io.github.jnbp.speedwave.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class ModesTest {
    private val start = 1_000_000L

    private fun fixes(speeds: List<Float>, heights: List<Float>? = null): List<Fix> {
        var lat = 47.0
        return speeds.mapIndexed { i, speed ->
            lat += speed / 111_195.0
            Fix(start + i * 1000L, lat, 9.5, speed, 0.4f, heights?.get(i) ?: Float.NaN, 5f)
        }
    }

    private fun engine(fixes: List<Fix>, counting: Counting, profile: Profile = Profile.None) =
        SpeedEngine(profile, start, counting).also { e -> fixes.forEach { e.add(it) } }

    /** Round a circle, after a way in from the side; [noise] in metres. */
    private fun circle(radius: Double, speed: (Int) -> Double, seconds: Int, noise: Double = 0.0): List<Fix> {
        val random = Random(7)
        var angle = 0.0
        return List(seconds) { t ->
            val lead = (30 - t).coerceAtLeast(0) * 2.0
            if (t > 30) angle += speed(t) / radius
            val x = radius * cos(angle) + lead + random.nextGaussian() * noise
            val y = radius * sin(angle) - lead + random.nextGaussian() * noise
            Fix(start + t * 1000L, 47.0 + y / 111_195.0, 9.5 + x / (111_195.0 * cos(Math.toRadians(47.0))), if (t > 30) speed(t).toFloat() else 2.5f, 0.4f, Float.NaN, 4f)
        }
    }

    @Test fun lapsAreFoundWhereverOneStarts() {
        // 40 m round the middle at 8 m/s: 31.4 s each.
        val e = engine(circle(40.0, { 8.0 }, 30 + 200), Counting(Mode.Laps))
        val laps = e.summary().laps
        assertEquals(6, laps.size)
        laps.forEach { assertEquals(2 * PI * 40 / 8 * 1000, it.ms.toDouble(), 400.0) }
    }

    @Test fun aSmallPumptrackWithPoorReception() {
        val laps = engine(circle(12.0, { 5.0 }, 30 + 160, noise = 1.5), Counting(Mode.Laps)).summary().laps
        val real = 160 * 5 / (2 * PI * 12)
        assertTrue("${laps.size} laps of $real", abs(laps.size - real) <= 1.5)
    }

    @Test fun theFasterLapIsTheBestAndTheDifferenceIsKnown() {
        val e = engine(circle(40.0, { if (it < 95) 7.0 else 9.0 }, 30 + 130), Counting(Mode.Laps))
        val s = e.summary()
        assertTrue(s.laps.size >= 3)
        assertEquals(s.laps.last().ms, s.bestLap!!.ms.toDouble().toLong())
        val live = LiveState.of("a", Source.Phone, e, e.points.last().timeMs, false)
        assertEquals(s.laps.size, live.tally.laps)
        assertTrue(live.tally.deltaMs != Tally.UNKNOWN)
        assertTrue(live.tally.lapInTrail in 1..live.trail.size / 2)
        // Travels with everything.
        val there = LiveState.decode(live.encode())!!
        assertEquals(live.tally, there.tally)
        assertEquals(Mode.Laps, there.counting.mode)
    }

    @Test fun thereAndBackIsNoLap() {
        val out = List(100) { 6f }
        val go = fixes(out)
        val back = go.reversed().mapIndexed { i, f -> f.copy(timeMs = start + (100 + i) * 1000L) }
        assertTrue(engine(go + back, Counting(Mode.Laps)).summary().laps.isEmpty())
    }

    @Test fun waysDownCountWithoutTheWayUp() {
        val speeds = ArrayList<Float>()
        val heights = ArrayList<Float>()
        var height = 800f
        fun part(seconds: Int, speed: Float, climb: Float) = repeat(seconds) {
            speeds += speed
            height += climb
            heights += height
        }
        repeat(3) {
            part(120, 9f, -0.8f)
            part(20, 0f, 0f)
            // Pushed up on foot, slower than any lift.
            part(600, 1.2f, 0.16f)
        }
        part(100, 12f, -0.8f)
        val s = engine(fixes(speeds, heights), Counting(Mode.Descents), Profile.Skateboard).summary()
        assertEquals(4, s.runs.size)
        assertEquals(12f, s.max, 0.1f)
        assertEquals(3 * 96f + 80f, s.runDrop, 30f)
        assertFalse(s.onLift)
        // Down 1080 m three times and 1200 m; the ways up are not in it.
        assertEquals(3 * 1080 + 1200.0, s.distance, 250.0)
    }

    @Test fun aShuttleIsNoRecord() {
        val speeds = List(100) { 10f } + List(20) { 0f } + List(200) { 20f } + List(20) { 0f } + List(100) { 11f }
        var height = 500f
        val heights = speeds.mapIndexed { i, _ -> height.also { if (i < 100 || i >= 340) height -= 1f else if (i in 120 until 320) height += 0.6f } }
        val s = engine(fixes(speeds, heights), Counting(Mode.Descents), Profile.MountainBike).summary()
        assertEquals(2, s.runs.size)
        assertTrue("${s.max}", s.max < 12f)
    }

    @Test fun sprintsAreTimedFromStandstill() {
        fun attempt(gain: Float) = List(4) { 0f } + List(12) { (gain * (it + 1)).coerceAtMost(9f) } + List(6) { 1f }
        val e = engine(fixes(attempt(1f) + attempt(1.5f) + attempt(1.2f)), Counting(Mode.Sprint, target = 8f))
        val s = e.summary()
        assertEquals(3, s.sprints.size)
        assertEquals(8000.0, s.sprints[0].ms.toDouble(), 100.0)
        assertEquals(2, s.bestSprint!!.number)
        val live = LiveState.of("a", Source.Watch, e, e.points.last().timeMs, false)
        assertEquals(3, live.tally.sprints)
        assertEquals(0, live.tally.sprintStartMs)
        assertEquals(live.tally.bestSprintMs, LiveState.decode(live.encode())!!.tally.bestSprintMs)
    }

    @Test fun rollingOutEndsAnAttempt() {
        val e = engine(fixes(List(3) { 0f } + listOf(2f, 4f, 5f, 5f, 2f, 3f, 5f, 7f, 9f)), Counting(Mode.Sprint, target = 8f))
        assertTrue(e.summary().sprints.isEmpty())
    }

    @Test fun theWayOfCountingIsKept() {
        val session = Session("a", start, start + 5000, Profile.MountainBike, Source.Phone, fixes(List(5) { 3f }), Counting(Mode.Descents, 5f, true))
        assertEquals(session.counting, SessionCodec.decode(SessionCodec.encode(session)).counting)
        assertEquals(Counting(), Counting.decode(""))
        assertEquals(Mode.All, Counting.decode("new;x;1").mode)
    }

    @Test fun theModeFollowsTheSportUntilChosen() {
        val snow = Settings().with(Settings.PROFILE, "snow", 1)
        assertEquals(Mode.Descents, snow.mode)
        assertEquals(Mode.All, snow.with(Settings.MODE, "all", 2).mode)
    }

    @Test fun theNumberStandsStillAtAnEvenPace() {
        val calm = CalmNumber()
        val shown = List(60) { calm.next(17.5f + 0.2f * sin(it * 1.7f)) }.distinct()
        assertEquals(1, shown.size)
        assertEquals(19, calm.next(19.1f))
        assertEquals(0, calm.next(0f))
    }

    @Test fun recordsAreToldFromMaxima() {
        val alert = RecordAlert()
        assertNull(alert.update(5f, 6f, 9f))
        assertEquals(Peak.Max, alert.update(5f, 8f, 9f))
        assertEquals(Peak.Record, alert.update(5f, 9.5f, 9f))
        assertTrue(BuzzPatterns.of(BuzzLevel.Fierce, true).totalMs > BuzzPatterns.of(BuzzLevel.Fierce, false).totalMs)
        assertEquals(BuzzPatterns.of(BuzzLevel.Strong, false), BuzzPatterns.of(BuzzLevel.Soft, true))
    }

    @Test fun theFirstPeakOfARideCanBeARecord() {
        assertEquals(Peak.Record, RecordAlert().update(15f, 18f, 15f))
        assertNull(RecordAlert().update(12f, 14f, 15f))
        // Without a ride before there is nothing to beat.
        assertNull(RecordAlert().update(15f, 18f, 0f))
    }

    @Test fun aLoopOnTheWayToTheTrackIsNoLap() {
        fun loop(cx: Double, radius: Double, rounds: Double, from: Int, fixes: MutableList<Fix>) {
            val seconds = (rounds * 2 * PI * radius / 7).toInt()
            for (t in 0 until seconds) {
                val angle = PI + t * 7 / radius
                val x = cx + radius * cos(angle)
                val y = radius * sin(angle)
                fixes += Fix(start + (from + t) * 1000L, 47.0 + y / 111_195.0, 9.5 + x / (111_195.0 * cos(Math.toRadians(47.0))), 7f, 0.4f, Float.NaN, 4f)
            }
        }
        val fixes = ArrayList<Fix>()
        loop(0.0, 20.0, 1.3, 0, fixes)
        loop(400.0, 45.0, 5.4, fixes.size + 60, fixes)
        val laps = engine(fixes, Counting(Mode.Laps)).summary().laps
        assertEquals(5, laps.size)
        laps.forEach { assertEquals(2 * PI * 45 / 7 * 1000, it.ms.toDouble(), 900.0) }
    }

    @Test fun ridesOfTheFirstVersionStayReadable() {
        val session = Session("a", start, start + 5000, Profile.Bike, Source.Phone, fixes(List(5) { 3f }))
        val plain = java.util.zip.GZIPInputStream(SessionCodec.encode(session).inputStream()).readBytes()
        val old = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(old).use { it.write(plain, 0, plain.size - 2 - Counting().encode().length) }
        val read = SessionCodec.decode(old.toByteArray())
        assertEquals(5, read.fixes.size)
        assertEquals(Counting(), read.counting)
        assertEquals(Profile.Bike, read.profile)
    }

    @Test fun twoPartsOfADayBecomeOne() {
        val all = fixes(List(600) { 5f })
        val counting = Counting(Mode.Descents, day = true)
        val morning = Session("a", start, all[299].timeMs, Profile.Snow, Source.Watch, all.take(300), counting)
        val rest = Session("a", all[290].timeMs, all.last().timeMs, Profile.Snow, Source.Phone, all.drop(290), counting)
        val day = rest.with(morning)
        assertEquals(start, day.startMs)
        assertEquals(Source.Both, day.source)
        // At the seam a second may be missing, but none comes twice and nothing stands out of order.
        assertTrue(day.fixes.size >= all.size - 2)
        for (whole in listOf(day, day.with(morning))) {
            whole.fixes.zipWithNext { a, b -> assertTrue(b.timeMs - a.timeMs in 1..2_000) }
            assertEquals(all.first(), whole.fixes.first())
            assertEquals(all.last(), whole.fixes.last())
        }
    }

    @Test fun aDayEndsAtItsTime() {
        val zone = ZoneId.of("Europe/Berlin")
        val morning = ZonedDateTime.of(2027, 1, 9, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(morning + 8 * 3_600_000L, dayEndMs(morning, 17 * 60, zone))
        assertEquals(0L, dayEndMs(morning + 9 * 3_600_000L, 17 * 60, zone))
        assertEquals(0L, dayEndMs(morning, -1, zone))
        assertEquals(GpsPace.REST_MS, GpsPace.of(Counting(day = true), false, 10 * 60_000))
        assertEquals(GpsPace.FULL_MS, GpsPace.of(Counting(Mode.Sprint, day = true), false, 10 * 60_000))
        assertEquals(GpsPace.FULL_MS, GpsPace.of(Counting(), true, 10 * 60_000))
    }

    private val allPieces: Set<String> = buildSet {
        for (i in 0..250) add("n$i")
        for (i in 0..9) add("p$i")
        addAll(
            ("max record speed top run lap best_lap sprint best_sprint limit distance battery km one_km miles one_mile percent minutes one_minute " +
                "seconds ends_soon battery_stop ready").split(' '),
        )
    }

    @Test fun sentencesAreMadeOfRecordedPieces() {
        for (unit in SpeedUnit.entries) for (german in listOf(true, false)) {
            val speech = Speech(unit, german)
            val all = listOf(
                speech.max(14.4f), speech.record(20f), speech.limit(8f), speech.speed(0f), speech.distance(1000.0), speech.distance(1609.344), speech.distance(1840.0),
                speech.run(4, 1840.0, 14f), speech.lap(69_800, true), speech.lap(130_000, false), speech.sprint(4_800, true), speech.battery(60),
                speech.ready, speech.batteryStop, speech.endsSoon,
            )
            all.forEach { assertTrue("${it.pieces}", allPieces.containsAll(it.pieces)) }
        }
        assertEquals("Abfahrt 4: 1,8 Kilometer. Maximum 50", Speech(SpeedUnit.Kmh, true).run(4, 1840.0, 14f).text)
        assertEquals("Best lap: One minute, 9.8 seconds", Speech(SpeedUnit.Kmh, false).lap(69_800, true).text)
    }

    private fun ride(level: String, record: Float = 0f, extra: Settings.() -> Settings = { this }): List<Pair<Int, Sentence>> {
        val settings = Settings().with(Settings.VOICE, level, 1).extra()
        val announcer = Announcer("a")
        val e = SpeedEngine(Profile.None, start)
        val speeds = List(600) { t -> 6f + 2f * sin(t / 9f) + if (t in 183..198) 4f else 0f }
        return fixes(speeds).mapIndexedNotNull { i, fix ->
            e.add(fix)
            val state = LiveState.of("a", Source.Phone, e, fix.timeMs, false)
            announcer.update(state, settings, Speech(SpeedUnit.Kmh, true), record, 100 - i / 20)?.let { i to it }
        }
    }

    @Test fun littleIsSaidWhenLittleIsWanted() {
        assertTrue(ride("off").isEmpty())
        val few = ride("low")
        assertEquals(listOf(Said.Max), few.map { it.second.said }.distinct())
        assertTrue(few.size <= 3)
        assertTrue(ride("low", record = 10f).any { it.second.said == Said.Record })
        assertTrue(ride("middle").any { it.second.said == Said.Distance })
        val all = ride("high")
        assertTrue(all.any { it.second.said == Said.Speed } && all.any { it.second.said == Said.Battery })
        // Never two at a time.
        all.zipWithNext { a, b -> assertTrue(b.first - a.first >= 6) }
        assertTrue(ride("high") { with(Settings.VOICE_MUTED, "speed,battery", 1) }.none { it.second.said == Said.Speed })
    }

    @Test fun theLimitIsSaidAtOnce() {
        val said = ride("middle") { with(Settings.WARN, "40", 1) }.first { it.second.said == Said.Limit }
        assertTrue(said.first in 183..199)
    }

    @Test
    fun timesNoLongerOfferedNeverEndARideEarly() {
        fun limit(minutes: Int) = Settings().with(Settings.LIMIT, "$minutes", 1).limitMinutes
        assertEquals(listOf(0, 30, 120, 240, 0, 0, Settings.DAY), listOf(0, 20, 90, 180, 360, 480, Settings.DAY).map(::limit))
        assertEquals(-1, Settings().quickChoice)
        assertEquals(120, Settings().with(Settings.QUICK, "90", 1).quickChoice)
    }
}
