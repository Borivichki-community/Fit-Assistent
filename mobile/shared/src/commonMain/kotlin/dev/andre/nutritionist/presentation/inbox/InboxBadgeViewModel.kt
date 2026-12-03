package dev.andre.nutritionist.presentation.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.notification.InboxIndicator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Точка на колокольчике. Пока экран виден, лента проверяется раз в [REFRESH_PERIOD_MS]. */
@OptIn(ExperimentalCoroutinesApi::class)
class InboxBadgeViewModel(private val indicator: InboxIndicator) : ViewModel() {

    private val user = MutableStateFlow<UserId?>(null)

    val hasUnread: StateFlow<Boolean> = user
        .filterNotNull()
        .flatMapLatest { userId ->
            channelFlow {
                launch {
                    while (isActive) {
                        indicator.refreshIfStale(userId)
                        delay(REFRESH_PERIOD_MS)
                    }
                }
                indicator.hasUnread(userId).collect { send(it) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    fun watch(userId: UserId) {
        user.value = userId
    }

    private companion object {
        const val REFRESH_PERIOD_MS = 60_000L
        const val STOP_TIMEOUT_MS = 2_000L
    }
}
