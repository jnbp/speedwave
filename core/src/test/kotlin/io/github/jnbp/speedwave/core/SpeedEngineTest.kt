package io.github.jnbp.speedwave.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpeedEngineTest {
    private val start = 1_000_000L

    /** One fix a second going north, with the speeds and heights given. */
    private fun track(speeds: List<Float>, heights: List<Float>? = null, from: Long = start): List<Fix> {
        var lat = 47.0
        return speeds.mapIndexed { i, speed ->
            lat += speed / 111_195.0
            Fix(from + i * 1000L, lat, 9.5, speed, 0.4f, heights?.get(i) ?: Float.NaN, 5f)
        }
    }

    private fun hill(peak: Float, seconds: Int) = List(seconds) { (peak * sin(PI * it / (seconds - 1))).toFloat() }

    private fun summary(fixes: List<Fix>, profile: Profile = Profile.None) =
        SpeedEngine.replay(fixes, profile, start, fixes.last().timeMs).first

    @Test fun maximumAndDistanceOfACleanRun() {
        val s = summary(track(hill(17f, 121)))
        assertEquals(17f, s.max, 0.05f)
        // The area under the half sine.
        assertEquals(17 * 120 * 2 / PI, s.distance, 5.0)
        assertEquals(1, s.runs.size)
    }

    @Test fun aSingleSpikeDoesNotChangeTheMaximum() {
        val speeds = hill(12f, 101).toMutableList()
        speeds[30] = 44f
        speeds[60] = 15.5f
        assertEquals(12f, summary(track(speeds)).max, 0.1f)
    }

    @Test fun aRealJumpAfterAGapIsKept() {
        val speeds = List(20) { 3f } + List(20) { 20f }
        val s = summary(track(speeds))
        assertEquals(20f, s.max, 0.1f)
    }

    @Test fun impreciseFixesDoNotSetTheMaximum() {
        val fixes = track(hill(10f, 61)).mapIndexed { i, f -> if (i in 28..32) f.copy(speed = 13f, speedAcc = 5f, accuracy = 60f) else f }
        assertTrue(summary(fixes).max < 10.5f)
    }

    @Test fun pausesSplitRunsAndAveragesDiffer() {
        val speeds = hill(8f, 41) + List(60) { 0.2f } + hill(10f, 41)
        val s = summary(track(speeds))
        assertEquals(2, s.runs.size)
        assertEquals(10f, s.runs[1].max, 0.1f)
        assertTrue(s.averageMoving > s.averageTotal * 1.5f)
    }

    @Test fun aShortStopDoesNotSplitARun() {
        val speeds = List(30) { 6f } + List(8) { 0f } + List(30) { 6f }
        assertEquals(1, summary(track(speeds)).runs.size)
        assertEquals(2, summary(track(speeds), Profile.Skateboard).runs.size)
    }

    @Test fun liftsAreNotRuns() {
        val speeds = ArrayList<Float>()
        val heights = ArrayList<Float>()
        var height = 2000f
        fun part(seconds: Int, speed: Float, climb: Float) = repeat(seconds) {
            speeds += speed
            height += climb
            heights += height
        }
        repeat(3) {
            part(240, 5f, 1.6f)
            part(20, 0f, 0f)
            part(120, 14f, -3.2f)
            part(30, 0f, 0f)
        }
        val s = summary(track(speeds, heights), Profile.Snow)
        assertEquals(3, s.runs.size)
        assertEquals(14f, s.max, 0.1f)
        assertTrue("distance ${s.distance}", s.distance in 4_500.0..6_200.0)
        assertTrue("drop ${s.runs[1].drop}", s.runs[1].drop in 330f..400f)
        assertTrue("descent ${s.descent}", s.descent in 1_050f..1_180f)
    }

    @Test fun standingNoiseIsNoRun() {
        val speeds = List(300) { if (it % 7 == 0) 0.7f else 0.3f }
        val s = summary(track(speeds))
        assertEquals(0, s.runs.size)
        assertEquals(0.0, s.distance, 1.0)
    }

    @Test fun sprintAndPush() {
        val speeds = List(5) { 0f } + listOf(1f, 3f, 5f, 6f, 7f, 7.5f, 7.4f, 7f, 6f, 5f, 4f) + List(10) { 0f }
        val run = summary(track(speeds), Profile.Skateboard).runs.single()
        assertEquals(7.5f, run.max, 0.01f)
        assertEquals(5_000, run.sprintMs)
        assertEquals(4f, run.push, 0.6f)
    }

    @Test fun theDialFallsToZeroWithoutReception() {
        val engine = SpeedEngine(Profile.None, start)
        track(List(20) { 9f }).forEach { engine.add(it) }
        assertEquals(9f, engine.summary().speed, 0f)
        engine.tick(start + 40_000)
        assertEquals(0f, engine.summary().speed, 0f)
    }

    @Test fun oldAndDoubleFixesAreIgnored() {
        val engine = SpeedEngine(Profile.None, start)
        val fixes = track(List(5) { 4f })
        fixes.forEach { assertTrue(engine.add(it)) }
        assertFalse(engine.add(fixes.last()))
        assertFalse(engine.add(fixes.first()))
    }

    @Test
    fun `distance never shrinks when a run ends`() {
        val engine = SpeedEngine(Profile.Skateboard, 0)
        var before = 0.0
        for (t in 0..40) {
            val speed = if (t in 5..20) 6f else 0f
            engine.add(Fix(t * 1000L, 47.0 + t * 0.00005, 9.0, speed, 0.3f))
            val now = engine.summary().distance
            assertTrue("at $t: $now after $before", now >= before)
            before = now
        }
        val run = engine.finished(40_000).runs.single()
        assertEquals(0f, engine.points[run.endIndex].speed, 0f)
    }

    @Test
    fun `noise of the receiver does not count as moving on`() {
        val engine = SpeedEngine(Profile.None, 0)
        for (t in 0..1800) engine.add(Fix(t * 1000L, 47.0, 9.0, if (t in 1..60) 5f else if (t % 300 == 0) 0.7f else 0f, 0.3f, accuracy = 5f))
        assertTrue("${engine.summary().stillMs}", engine.summary().stillMs > 1_700_000)
    }

    @Test
    fun `walking slowly counts as moving`() {
        val engine = SpeedEngine(Profile.None, 0)
        for (t in 0..600) engine.add(Fix(t * 1000L, 47.0 + t * 0.00001, 9.0, 1.1f, 0.3f, accuracy = 5f))
        assertTrue("${engine.summary().stillMs}", engine.summary().stillMs < 40_000)
    }
}
