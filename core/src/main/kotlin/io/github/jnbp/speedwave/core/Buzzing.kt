package io.github.jnbp.speedwave.core

/** How strongly it is felt. */
enum class BuzzLevel(val id: String) { Soft("soft"), Strong("strong"), Fierce("fierce") }

/** Which device is felt; [Watch] means the phone when no watch is there. */
enum class BuzzWhere(val id: String) { Watch("watch"), Phone("phone"), Both("both") }

/** A pattern: pause and buzz in turn, in ms, and how hard (up to 255). */
class BuzzPattern(val timings: LongArray, val strength: Int) {
    val totalMs: Long get() = timings.sum()
}

object BuzzPatterns {
    private val soft = BuzzPattern(longArrayOf(0, 90, 90, 160), 200)
    private val strong = BuzzPattern(longArrayOf(0, 220, 100, 220, 100, 420), 255)
    private val fierce = BuzzPattern(longArrayOf(0, 150, 80, 220, 80, 320, 80, 1000), 255)
    private val fiercer = BuzzPattern(longArrayOf(0, 150, 80, 220, 80, 320, 80, 1000, 160, 1000), 255)

    /** Faster than the speed one set oneself. */
    val warning = BuzzPattern(longArrayOf(0, 350, 120, 350, 120, 350), 255)

    /** The end of a lap or of a sprint. */
    val mark = BuzzPattern(longArrayOf(0, 180), 255)

    /** A record of all rides is always one step stronger than the maximum of this one. */
    fun of(level: BuzzLevel, record: Boolean): BuzzPattern = when (level) {
        BuzzLevel.Soft -> if (record) strong else soft
        BuzzLevel.Strong -> if (record) fierce else strong
        BuzzLevel.Fierce -> if (record) fiercer else fierce
    }
}
