package io.github.jnbp.speedwave.shared

import android.content.Context
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The live screen of this device takes no touches while this is on; the measurement runs all the same. */
object TouchLock {
    private val lockedFlow = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = lockedFlow

    fun lock() {
        lockedFlow.value = true
    }

    fun unlock() {
        lockedFlow.value = false
    }

    internal fun toggle() {
        lockedFlow.value = !lockedFlow.value
    }

    /** A measurement begins to show here. */
    internal fun onStart() {
        lockedFlow.value = Store.settings.value.lockAtStart(Speedwave.device.source) && !SelfTest.running
    }
}

object Battery {
    fun percent(context: Context): Int = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    /** Below [limit] percent and not being charged. */
    internal fun below(context: Context, limit: Int): Boolean {
        val manager = context.getSystemService(BatteryManager::class.java)
        val now = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return now in 1 until limit && !manager.isCharging
    }
}
