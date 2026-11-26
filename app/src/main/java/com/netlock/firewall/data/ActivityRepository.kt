package com.netlock.firewall.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class ActivitySummary(
    val counts: List<BlockedCount> = emptyList(),
    val events: List<FirewallEvent> = emptyList(),
)

/**
 * Firewall statistics. Only aggregate counters per app and day plus firewall
 * lifecycle events are stored – never hostnames, IP addresses or packet contents.
 * Data older than [RETENTION_DAYS] is deleted automatically.
 */
class ActivityRepository(
    private val db: NetlockDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _summary = MutableStateFlow(ActivitySummary())
    val summary: StateFlow<ActivitySummary> = _summary.asStateFlow()

    suspend fun refresh() = withContext(io) {
        val first = LocalDate.now().minusDays(RETENTION_DAYS - 1L).toString()
        _summary.value = ActivitySummary(db.countsSince(first), db.recentEvents(200))
    }

    suspend fun addCounts(day: String, counts: Map<String, LongArray>) = withContext(io) {
        if (counts.isEmpty()) return@withContext
        db.addCounts(day, counts)
        refresh()
    }

    suspend fun log(type: EventType, message: String) = withContext(io) {
        db.addEvent(System.currentTimeMillis(), type, message)
        refresh()
    }

    /** Synchronous variant for places without a coroutine (e.g. service teardown). */
    fun logBlocking(type: EventType, message: String) {
        db.addEvent(System.currentTimeMillis(), type, message)
    }

    suspend fun prune() = withContext(io) {
        val oldestDay = LocalDate.now().minusDays(RETENTION_DAYS - 1L).toString()
        val oldestTs = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(RETENTION_DAYS.toLong())
        db.pruneActivity(oldestDay, oldestTs)
        refresh()
    }

    suspend fun clear() = withContext(io) {
        db.clearActivity()
        refresh()
    }

    companion object {
        const val RETENTION_DAYS = 7
    }
}
