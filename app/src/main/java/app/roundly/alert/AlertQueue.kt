package app.roundly.alert

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Alerts due at the same time are queued and shown one at a time, oldest first.
 * The head is what rings and what AlertActivity shows.
 */
@Singleton
class AlertQueue @Inject constructor() {

    private val _alerts = MutableStateFlow<List<ActiveAlert>>(emptyList())
    val alerts: StateFlow<List<ActiveAlert>> = _alerts.asStateFlow()

    val head: Flow<ActiveAlert?> = _alerts.map { it.firstOrNull() }.distinctUntilChanged()

    fun current(): ActiveAlert? = _alerts.value.firstOrNull()

    fun get(occurrenceId: String): ActiveAlert? = _alerts.value.firstOrNull { it.occurrenceId == occurrenceId }

    fun remove(occurrenceId: String): ActiveAlert? {
        var removed: ActiveAlert? = null
        _alerts.update { list ->
            removed = list.firstOrNull { it.occurrenceId == occurrenceId }
            if (removed == null) list else list.filterNot { it.occurrenceId == occurrenceId }
        }
        return removed
    }

    /** Removes every queued test alert (a new test replaces the old one; Stop test clears it). */
    fun removeTests(): List<ActiveAlert> {
        var removed: List<ActiveAlert> = emptyList()
        _alerts.update { list ->
            removed = list.filter { it.isTest }
            list - removed.toSet()
        }
        return removed
    }

    /**
     * Adds [alert], replacing any older alert of the same alarm that is still queued or ringing.
     * Returns the replaced alerts (they count as missed), or null if [alert] was a duplicate.
     * This keeps the queue bounded when an alarm's interval is shorter than the ring timeout.
     */
    fun addReplacingSameAlarm(alert: ActiveAlert): List<ActiveAlert>? {
        var replaced: List<ActiveAlert>? = null
        _alerts.update { list ->
            if (list.any { it.occurrenceId == alert.occurrenceId }) {
                replaced = null
                list
            } else {
                val older = list.filter { it.alarmId == alert.alarmId && !it.isTest }
                replaced = older
                (list - older.toSet()) + alert
            }
        }
        return replaced
    }

    /** Drops queued alerts of a deleted or disabled alarm. */
    fun removeAlarm(alarmId: Long): List<ActiveAlert> {
        var removed: List<ActiveAlert> = emptyList()
        _alerts.update { list ->
            removed = list.filter { it.alarmId == alarmId && !it.isTest }
            list - removed.toSet()
        }
        return removed
    }
}
