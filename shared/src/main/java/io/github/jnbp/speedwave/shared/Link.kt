package io.github.jnbp.speedwave.shared

import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Session
import io.github.jnbp.speedwave.core.SessionCodec
import io.github.jnbp.speedwave.core.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.tasks.await

/**
 * The link between phone and watch. Live values and commands go as messages (lost when out of
 * reach, which is fine); settings, sessions and deletions as data items, which the system
 * delivers once the two meet again.
 */
object Link {
    private const val ROOT = "/speedwave"
    private const val LIVE = "$ROOT/live"
    private const val STOP = "$ROOT/stop"
    private const val GO_ON = "$ROOT/goon"
    private const val WATCH = "$ROOT/watch"
    private const val SETTINGS = "$ROOT/settings"
    private const val SESSION = "$ROOT/session/"
    private const val PART = "$ROOT/part/"
    private const val DELETED = "$ROOT/deleted/"
    private const val ENDED = "$ROOT/ended/"
    private const val DATA = "data"

    private val connectedFlow = MutableStateFlow(false)

    /** Whether the other device was in reach at the last look. */
    val connected: StateFlow<Boolean> = connectedFlow

    @Volatile private var watchedUntil = 0L
    private var sentMs = 0L
    private val sending = Mutex()

    /** Someone looks at the values on the other device. */
    internal fun watched(nowMs: Long) = nowMs < watchedUntil

    internal fun sendLive(state: LiveState) {
        val now = System.currentTimeMillis()
        // Looked at: every second. Else just enough for its notification.
        if (!watched(now) && now - sentMs < QUIET_STEP_MS) return
        // The last one still on its way: skipped rather than queued.
        if (!sending.tryLock()) return
        sentMs = now
        Speedwave.scope.launch {
            try {
                send(LIVE, state.encode())
            } finally {
                sending.unlock()
            }
        }
    }

    internal fun pokeLive() {
        sentMs = 0L
    }

    /** As a message for now, and as a data item for a device out of reach. */
    internal fun sendStop(id: String, atMs: Long) {
        launchSend(STOP, "$id\t$atMs".toByteArray())
        put(ENDED + id, atMs.toString().toByteArray(), asset = false)
    }

    /** The other device goes on with a measurement that is over. */
    internal fun repeatStop(id: String) = launchSend(STOP, "$id\t${System.currentTimeMillis()}".toByteArray())

    internal fun sendGoOn() = launchSend(GO_ON, ByteArray(0))

    /** Called every few seconds by a screen that shows the measurement of the other device. */
    fun askForLive() = launchSend(WATCH, ByteArray(0))

    /** Whether the app on the other device answers right now. */
    internal suspend fun reachable(): Boolean = send(WATCH, ByteArray(0))

    /** The other device takes a session out of the shared store once it has it. */
    internal suspend fun handedOver(id: String): Boolean {
        repeat(20) {
            val left = runCatching {
                val items = Wearable.getDataClient(Speedwave.app).getDataItems(Uri.parse("wear://*$SESSION$id")).await()
                items.count.also { items.release() }
            }.getOrDefault(1)
            if (left == 0) return true
            delay(1000)
        }
        return false
    }

    private fun launchSend(path: String, data: ByteArray) {
        Speedwave.scope.launch { send(path, data) }
    }

    private suspend fun send(path: String, data: ByteArray): Boolean = try {
        val nodes = Wearable.getNodeClient(Speedwave.app).connectedNodes.await()
        connectedFlow.value = nodes.isNotEmpty()
        nodes.forEach { node: Node -> Wearable.getMessageClient(Speedwave.app).sendMessage(node.id, path, data).await() }
        nodes.isNotEmpty()
    } catch (e: Exception) {
        // No Wear OS app on the phone, or the other one is not installed or out of reach.
        connectedFlow.value = false
        false
    }

    internal fun sendSettings(settings: Settings) = put(SETTINGS, settings.encode().toByteArray(), asset = false)

    internal fun sendSession(session: Session) = put(SESSION + session.id, SessionCodec.encode(session), asset = true)

    /** What was measured here until the other device took over. */
    internal fun sendPart(session: Session) = put(PART + session.id, SessionCodec.encode(session), asset = true)

    internal fun sendDeleted(id: String) {
        put(DELETED + id, ByteArray(0), asset = false)
        Speedwave.scope.launch {
            runCatching { Wearable.getDataClient(Speedwave.app).deleteDataItems(Uri.parse("wear://*$SESSION$id")).await() }
        }
    }

    private fun put(path: String, data: ByteArray, asset: Boolean) {
        Speedwave.scope.launch {
            try {
                val request = PutDataMapRequest.create(path).apply {
                    if (asset) dataMap.putAsset(DATA, Asset.createFromBytes(data)) else dataMap.putByteArray(DATA, data)
                }.asPutDataRequest().setUrgent()
                Wearable.getDataClient(Speedwave.app).putDataItem(request).await()
            } catch (e: Exception) {
                Log.i(TAG, "not shared: $path (${e.javaClass.simpleName})")
            }
        }
    }

    /** When the app opens: whatever arrived while it could not listen, and the own settings. */
    fun catchUp() {
        Speedwave.scope.launch {
            try {
                val own = Wearable.getNodeClient(Speedwave.app).localNode.await().id
                val items = Wearable.getDataClient(Speedwave.app).getDataItems(Uri.parse("wear://*$ROOT"), DataClient.FILTER_PREFIX).await()
                val frozen = try {
                    items.map { it.freeze() }
                } finally {
                    items.release()
                }
                frozen.filter { it.uri.host != own }.forEach { item ->
                    runCatching { take(item) }.onFailure { Log.w(TAG, "cannot take ${item.uri.path}", it) }
                }
                sendSettings(Store.settings.value)
            } catch (e: Exception) {
                Log.i(TAG, "no link (${e.javaClass.simpleName})")
            }
        }
    }

    internal suspend fun take(item: DataItem) {
        val path = item.uri.path ?: return
        val map = DataMapItem.fromDataItem(item).dataMap
        when {
            path == SETTINGS -> map.getByteArray(DATA)?.let { Store.merge(Settings.decode(String(it))) }
            path.startsWith(DELETED) -> Store.remove(path.removePrefix(DELETED))
            path.startsWith(ENDED) -> {
                val at = map.getByteArray(DATA)?.let { String(it).toLongOrNull() } ?: System.currentTimeMillis()
                Recorder.stopFromOther(path.removePrefix(ENDED), at)
            }
            path.startsWith(PART) -> {
                val asset = map.getAsset(DATA) ?: return
                val client = Wearable.getDataClient(Speedwave.app)
                val data = client.getFdForAsset(asset).await().inputStream?.use { it.readBytes() } ?: return
                Recorder.takePart(SessionCodec.decode(data))
                client.deleteDataItems(item.uri).await()
            }
            path.startsWith(SESSION) -> {
                val id = path.removePrefix(SESSION)
                val asset = map.getAsset(DATA) ?: return
                val client = Wearable.getDataClient(Speedwave.app)
                val data = client.getFdForAsset(asset).await().inputStream?.use { it.readBytes() } ?: return
                val session = SessionCodec.decode(data)
                Store.save(session)
                Recorder.stopFromOther(id, session.endMs)
                // Arrived: it need not stay in the shared store of the two.
                client.deleteDataItems(item.uri).await()
            }
        }
    }

    internal fun onMessage(event: MessageEvent) {
        when (event.path) {
            LIVE -> LiveState.decode(event.data)?.let { Recorder.onMirror(it) }
            STOP -> {
                val parts = String(event.data).split('\t')
                Recorder.stopFromOther(parts[0], parts.getOrNull(1)?.toLongOrNull() ?: System.currentTimeMillis())
            }
            GO_ON -> Recorder.goOnFromOther()
            WATCH -> watchedUntil = System.currentTimeMillis() + WATCHED_MS
        }
    }

    private const val QUIET_STEP_MS = 10_000L
    private const val WATCHED_MS = 12_000L
}

class LinkService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) = Link.onMessage(event)

    override fun onDataChanged(events: DataEventBuffer) {
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        // On a thread of the service, which lives until this returns.
        runBlocking {
            items.forEach { item -> runCatching { Link.take(item) }.onFailure { Log.w(TAG, "cannot take ${item.uri.path}", it) } }
        }
    }
}
