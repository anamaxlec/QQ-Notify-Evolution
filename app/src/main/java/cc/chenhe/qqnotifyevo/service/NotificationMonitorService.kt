package cc.chenhe.qqnotifyevo.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import cc.chenhe.qqnotifyevo.core.InnerNotificationProcessor
import cc.chenhe.qqnotifyevo.utils.Tag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

class NotificationMonitorService : NotificationListenerService(),
    InnerNotificationProcessor.Commander,
    LifecycleOwner {

    companion object {
        private const val TAG = "NotifyMonitor"

        private val _listenerConnected = MutableStateFlow(false)
        val listenerConnected = _listenerConnected.asStateFlow()
    }

    private lateinit var lifecycleRegistry: LifecycleRegistry
    private lateinit var ctx: Context

    private lateinit var processor: InnerNotificationProcessor

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override fun onCreate() {
        super.onCreate()
        ctx = this
        Timber.tag(TAG).v("Service - onCreate")
        lifecycleRegistry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.CREATED }

        processor = InnerNotificationProcessor(this, this, lifecycleScope)
    }

    override fun onBind(intent: Intent?): IBinder? {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        return super.onBind(intent)
    }

    @Deprecated("Deprecated in Android")
    override fun onStart(intent: Intent?, startId: Int) {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        @Suppress("DEPRECATION")
        super.onStart(intent, startId)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        if (intent?.hasExtra("tag") == true) {
            Tag.entries.firstOrNull { it.name == intent.getStringExtra("tag") && it != Tag.UNKNOWN }
                ?.also { processor.clearHistory(ctx, it) }
        }
        return Service.START_STICKY
    }

    override fun onDestroy() {
        _listenerConnected.value = false
        Timber.tag(TAG).v("Service - onDestroy")
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _listenerConnected.value = true
    }

    override fun onListenerDisconnected() {
        _listenerConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Timber.tag(TAG).v("Detect notification from ${sbn.packageName}.")
        try {
            processor.resolveNotification(ctx, sbn.packageName, sbn)
        } catch (e: RuntimeException) {
            Timber.tag(TAG).e(e, "Cannot process notification from ${sbn.packageName}; keep the original")
        }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int
    ) {
        if (sbn == null) {
            return
        }
        processor.onNotificationRemoved(sbn, reason)
        super.onNotificationRemoved(sbn, rankingMap, reason)
    }

}
