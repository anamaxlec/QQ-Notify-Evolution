package cc.chenhe.qqnotifyevo.ui.main

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.viewModelScope
import cc.chenhe.qqnotifyevo.service.NotificationMonitorService
import cc.chenhe.qqnotifyevo.ui.common.MviAndroidViewModel
import cc.chenhe.qqnotifyevo.utils.IconStyle
import cc.chenhe.qqnotifyevo.utils.PREFERENCE_ICON
import cc.chenhe.qqnotifyevo.utils.USAGE_SHOW_UNSUPPORTED_APP_WARNING
import cc.chenhe.qqnotifyevo.utils.USAGE_SHOW_UNSUPPORTED_APP_WARNING_DEFAULT
import cc.chenhe.qqnotifyevo.utils.dataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class MainPreferenceUiState(
    val iconStyle: IconStyle = IconStyle.Auto,
    val isServiceRunning: Boolean = true,
    val showUnsupportedAppWarning: Boolean = false,
)

sealed interface MainPreferenceIntent {
    data class SetIconStyle(val newIcon: IconStyle) : MainPreferenceIntent
    data object DismissUnsupportedAppWarning : MainPreferenceIntent
}

class MainPreferenceViewModel(application: Application) :
    MviAndroidViewModel<MainPreferenceUiState, MainPreferenceIntent>(
        application,
        MainPreferenceUiState()
    ) {
    companion object {
        private const val CHECK_SERVICE_INTERVAL = 1000L
    }

    init {
        viewModelScope.launch {
            checkUnsupportedApp()
        }

        viewModelScope.launch {
            application.dataStore.data.collectLatest { pref ->
                _uiState.getAndUpdate {
                    it.copy(iconStyle = IconStyle.fromValue(pref[PREFERENCE_ICON]))
                }
                while (true) {
                    updateServiceState(NotificationMonitorService.isRunning())
                    delay(CHECK_SERVICE_INTERVAL)
                }
            }
        }
    }

    @SuppressLint("QueryPermissionsNeeded")
    internal suspend fun checkUnsupportedApp() {
        val ctx: Context = getApplication()
        val shouldShowWarning =
            ctx.dataStore.data.map {
                it[USAGE_SHOW_UNSUPPORTED_APP_WARNING]
            }.first() ?: USAGE_SHOW_UNSUPPORTED_APP_WARNING_DEFAULT
                    && getApplication<Application>().packageManager.getInstalledApplications(0)
                .find {
                    it.packageName == "com.tencent.qqlite" || it.packageName == "com.tencent.minihd.qq"
                } != null
        _uiState.getAndUpdate { it.copy(showUnsupportedAppWarning = shouldShowWarning) }
    }

    private fun updateServiceState(running: Boolean) {
        _uiState.getAndUpdate { old ->
            if (old.isServiceRunning == running) old else old.copy(isServiceRunning = running)
        }
    }

    override suspend fun handleViewIntent(intent: MainPreferenceIntent) {
        when (intent) {
            is MainPreferenceIntent.SetIconStyle -> {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[PREFERENCE_ICON] = intent.newIcon.v
                }
            }

            MainPreferenceIntent.DismissUnsupportedAppWarning -> {
                getApplication<Application>().dataStore.edit {
                    it[USAGE_SHOW_UNSUPPORTED_APP_WARNING] = false
                }
                _uiState.getAndUpdate { it.copy(showUnsupportedAppWarning = false) }
            }
        }
    }

}
