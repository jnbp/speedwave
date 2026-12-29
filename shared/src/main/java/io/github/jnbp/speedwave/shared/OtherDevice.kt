package io.github.jnbp.speedwave.shared

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Whether the other device lacks Speedwave, and the way to its page in the store there. Phone and
 * watch each declare a capability (values/wear.xml of the apps), which tells who has the app. It is
 * only ever an offer: each of them works alone.
 */
object OtherDevice {
    enum class Offer { None, Missing, Opened, Failed }

    private const val PHONE = "speedwave_phone"
    private const val WATCH = "speedwave_watch"
    private const val DECLINED = "offer_declined"
    private const val TAG = "OtherDevice"

    private val offerFlow = MutableStateFlow(Offer.None)
    private val nameFlow = MutableStateFlow<String?>(null)
    private val declinedFlow = MutableStateFlow(true)
    @Volatile private var node: Node? = null

    /** [Offer.Missing] while a connected device has no Speedwave. */
    val offer: StateFlow<Offer> = offerFlow

    /** The name of the connected device, null without one. */
    val name: StateFlow<String?> = nameFlow

    /** Said "not now" once: from then on only the settings offer it. */
    val declined: StateFlow<Boolean> = declinedFlow

    /** Looks once, when the app opens. */
    suspend fun look(context: Context, onWatch: Boolean) {
        declinedFlow.value = withContext(Dispatchers.IO) { DeviceNotes.of(context).getBoolean(DECLINED, false) }
        try {
            val connected = Wearable.getNodeClient(context).connectedNodes.await()
            val having = Wearable.getCapabilityClient(context)
                .getCapability(if (onWatch) PHONE else WATCH, CapabilityClient.FILTER_ALL).await().nodes.map { it.id }.toSet()
            nameFlow.value = connected.firstOrNull()?.displayName
            node = connected.firstOrNull { it.id !in having }.takeIf { having.isEmpty() }
            offerFlow.value = if (node != null) Offer.Missing else Offer.None
        } catch (e: Exception) {
            // No Wear OS app on the phone, or no Google Play services.
            Log.i(TAG, "cannot look (${e.javaClass.simpleName})")
            nameFlow.value = null
            offerFlow.value = Offer.None
        }
    }

    fun decline(context: Context) {
        declinedFlow.value = true
        DeviceNotes.of(context).edit().putBoolean(DECLINED, true).apply()
    }

    /** Opens the page of Speedwave in the store of the other device. */
    fun open(context: Context) {
        val app = context.applicationContext
        val target = node ?: return
        val page = Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE).setData(Uri.parse("market://details?id=${app.packageName}"))
        Speedwave.scope.launch {
            offerFlow.value = try {
                withContext(Dispatchers.IO) { RemoteActivityHelper(app).startRemoteActivity(page, target.id).get(15, TimeUnit.SECONDS) }
                Offer.Opened
            } catch (e: Exception) {
                Log.i(TAG, "cannot open the store (${e.javaClass.simpleName})")
                Offer.Failed
            }
        }
    }
}
