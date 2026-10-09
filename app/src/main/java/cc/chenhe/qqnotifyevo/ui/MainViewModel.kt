package cc.chenhe.qqnotifyevo.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.viewModelScope
import cc.chenhe.qqnotifyevo.ui.common.MviAndroidViewModel
import cc.chenhe.qqnotifyevo.utils.PREFERENCE_SHOW_IN_RECENT_APPS
import cc.chenhe.qqnotifyevo.utils.PREFERENCE_SHOW_IN_RECENT_APPS_DEFAULT
import cc.chenhe.qqnotifyevo.utils.dataStore
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainViewModel(application: Application) :
    MviAndroidViewModel<Unit, Unit>(application, Unit) {

    var showInRecent: Boolean by mutableStateOf(PREFERENCE_SHOW_IN_RECENT_APPS_DEFAULT)
        private set

    init {
        viewModelScope.launch {
            application.dataStore.data.map { it[PREFERENCE_SHOW_IN_RECENT_APPS] }.collectLatest {
                showInRecent = it ?: PREFERENCE_SHOW_IN_RECENT_APPS_DEFAULT
            }
        }
    }

    override suspend fun handleViewIntent(intent: Unit) {
    }

}
