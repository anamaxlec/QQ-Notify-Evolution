package cc.chenhe.qqnotifyevo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cc.chenhe.qqnotifyevo.service.NotificationMonitorService
import cc.chenhe.qqnotifyevo.service.UpgradeService
import timber.log.Timber

class StaticReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "StaticReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                val start = Intent(context, NotificationMonitorService::class.java)
                context.startService(start)
            }

            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Timber.tag(TAG).i("receive broadcast: %s", Intent.ACTION_MY_PACKAGE_REPLACED)
                UpgradeService.startIfNecessary(context)
            }
        }
    }
}
