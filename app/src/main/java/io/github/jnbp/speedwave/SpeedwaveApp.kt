package io.github.jnbp.speedwave

import android.app.Application
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.shared.Device
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.widget.Surfaces

class SpeedwaveApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Speedwave.init(this, Device(Source.Phone, MainActivity::class.java, surfaces = Surfaces::refresh))
    }
}
