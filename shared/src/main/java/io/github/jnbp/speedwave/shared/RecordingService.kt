package io.github.jnbp.speedwave.shared

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.jnbp.speedwave.core.Fix
import io.github.jnbp.speedwave.core.GpsPace

/**
 * Keeps the receiver on between start and stop, and nothing after that. The receiver of this
 * device itself is asked (not the fused provider, which on a watch may take the phone's).
 */
class RecordingService : Service() {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val height = Barometer()
    private var leaving = false
    private var pace = GpsPace.FULL_MS
    private val power by lazy { getSystemService(PowerManager::class.java) }

    private val onLocation = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            // When it was measured, not when it got here: several may arrive at once. One from before the start is no news.
            val ageMs = ((SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000).coerceAtLeast(0)
            if (ageMs > OLD_MS) return
            Recorder.onFix(fixOf(location, System.currentTimeMillis() - ageMs))
        }

        private fun fixOf(location: Location, timeMs: Long) =
            Fix(
                timeMs = timeMs,
                lat = location.latitude,
                lon = location.longitude,
                speed = if (location.hasSpeed()) location.speed else Float.NaN,
                speedAcc = if (location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond else Float.NaN,
                alt = height.of(if (location.hasAltitude()) location.altitude.toFloat() else Float.NaN),
                accuracy = if (location.hasAccuracy()) location.accuracy else Float.NaN,
            )

        override fun onProviderDisabled(provider: String) = Unit
        override fun onProviderEnabled(provider: String) = Unit
    }

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (Recorder.demo) Recorder.demoFix(now)
            val awake = power.isInteractive
            // A day without an end outlasts the limit, which only guards against being forgotten.
            wakeLock?.let { if (!it.isHeld) it.acquire(MAX_MS) }
            val state = Recorder.onTick(now, awake)
            if (!Recorder.running) return
            if (Recorder.paceMs != pace) receive()
            if (state != null) {
                Link.sendLive(state)
                // Seen on the lock screen or in the status bar: closer behind.
                val step = if (awake && Recorder.viewers == 0) SEEN_STEP else NOTICE_STEP
                if (now / 1000 % step == 0L && Recorder.running) Notices.update(this@RecordingService, state)
            }
            handler?.postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always first: a service started for the foreground must get there, even if "Stop" was faster.
        try {
            ServiceCompat.startForeground(
                this, Notices.LIVE_ID, Notices.build(this, Recorder.own.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            Log.w(TAG, "no foreground service", e)
            Recorder.stop()
            leave()
            return START_NOT_STICKY
        }
        if (!Recorder.running) {
            leave()
            return START_NOT_STICKY
        }
        current = this
        if (thread == null) listen()
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        val worker = HandlerThread("recorder").apply { start() }
        thread = worker
        val on = Handler(worker.looper)
        handler = on
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "speedwave:recording").apply { acquire(MAX_MS) }
        on.post(tick)
        if (Recorder.demo) return
        receive()
        height.start(this, on)
    }

    /** Asks the receiver at the pace of the moment; a new request takes the place of the one before. */
    @SuppressLint("MissingPermission")
    private fun receive() {
        pace = Recorder.paceMs
        val looper = thread?.looper ?: return
        if (Recorder.demo) return
        val locations = getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER).firstOrNull { locations.hasProvider(it) } ?: return
        try {
            locations.requestLocationUpdates(provider, pace, 0f, onLocation, looper)
        } catch (e: SecurityException) {
            Log.w(TAG, "location permission taken away", e)
        }
    }

    private fun leave() {
        leaving = true
        stopSelf()
    }

    override fun onDestroy() {
        if (current === this) current = null
        handler?.removeCallbacksAndMessages(null)
        getSystemService(LocationManager::class.java).removeUpdates(onLocation)
        height.stop()
        thread?.quitSafely()
        thread = null
        wakeLock?.takeIf { it.isHeld }?.release()
        // Ended from outside, not by "Stop": what was measured is kept. After "Stop" a new
        // measurement may be running by now, with a service of its own.
        if (!leaving && Recorder.running) Recorder.stop()
        if (!Recorder.running) Notices.clear(this)
        super.onDestroy()
    }

    /** Air pressure shows a drop of a metre at once; GPS gives it the height above the sea. */
    private class Barometer : SensorEventListener {
        private var manager: SensorManager? = null
        private var pressure = Float.NaN
        private var offset = Float.NaN

        fun start(context: Context, handler: Handler) {
            val sensors = context.getSystemService(SensorManager::class.java)
            val sensor = sensors.getDefaultSensor(Sensor.TYPE_PRESSURE) ?: return
            manager = sensors
            sensors.registerListener(this, sensor, 1_000_000, 0, handler)
        }

        fun stop() {
            manager?.unregisterListener(this)
        }

        fun of(gps: Float): Float {
            if (pressure.isNaN()) return gps
            val height = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressure)
            if (offset.isNaN()) {
                if (gps.isNaN()) return Float.NaN
                offset = gps - height
            }
            return height + offset
        }

        override fun onSensorChanged(event: SensorEvent) {
            pressure = event.values[0]
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    companion object {
        @Volatile private var current: RecordingService? = null

        private const val OLD_MS = 60_000L
        private const val NOTICE_STEP = 5L
        private const val SEEN_STEP = 2L
        private const val MAX_MS = 16 * 60 * 60_000L

        internal fun launch(context: Context): Boolean = try {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java))
            true
        } catch (e: Exception) {
            Log.w(TAG, "cannot start the recording service", e)
            false
        }

        internal val alive: Boolean get() = current != null

        /** A service still on its way to the foreground is not there yet; it ends by itself once it is. */
        internal fun halt(context: Context) {
            Handler(context.mainLooper).post { if (!Recorder.running) current?.leave() }
        }
    }
}
