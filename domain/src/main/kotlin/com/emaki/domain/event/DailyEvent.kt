package com.emaki.domain.event

import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Site event pane shown after the daily reset, e.g. "You gain 35 EXP, 7 Credits!". */
data class DailyEvent(
    val message: String,
    val exp: Int? = null,
    val credits: Int? = null,
)

/** One-shot broadcast consumed by the app shell to show the daily event dialog. */
class DailyEventNotifier {
    private val _event = MutableStateFlow<DailyEvent?>(null)
    val event: StateFlow<DailyEvent?> = _event.asStateFlow()

    fun publish(event: DailyEvent) {
        _event.value = event
    }

    fun dismiss() {
        _event.value = null
    }
}

interface DailyEventRepository {
    /** Fetches the E-Hentai news page and publishes its `#eventpane` when present. */
    suspend fun fetchNewsEvent(): AppResult<DailyEvent?>
}
