package com.netlock.firewall.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Single source of truth for blocking rules, temporary blocks and schedules.
 * Every write goes to SQLite first and only then updates the in-memory snapshot,
 * so the firewall never enforces a rule that was not persisted.
 */
class RuleRepository(
    private val db: NetlockDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _snapshot = MutableStateFlow(RuleSnapshot())
    val snapshot: StateFlow<RuleSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var loaded = false

    /** Loads persisted rules. Safe to call repeatedly; blocking, call off the main thread. */
    fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _snapshot.value = db.loadSnapshot()
            loaded = true
        }
    }

    private suspend fun write(block: () -> Unit) = withContext(io) {
        ensureLoaded()
        synchronized(this@RuleRepository) {
            block()
            _snapshot.value = db.loadSnapshot()
        }
    }

    /** Blocks (or unblocks, when both flags are false) the given apps permanently. */
    suspend fun setBlocked(packages: Collection<String>, blockWifi: Boolean, blockMobile: Boolean) = write {
        val now = System.currentTimeMillis()
        if (blockWifi || blockMobile) {
            db.upsertRules(packages.map { AppRule(it, blockWifi, blockMobile, now) })
        } else {
            db.deleteRules(packages)
            // "Allow" means allow now: also cancel any running temporary block.
            db.deleteTempBlocks(packages)
        }
    }

    suspend fun blockTemporarily(packages: Collection<String>, until: Long) = write {
        val now = System.currentTimeMillis()
        db.upsertTempBlocks(packages.map { TempBlock(it, until, now) })
    }

    suspend fun cancelTemporary(packages: Collection<String>) = write { db.deleteTempBlocks(packages) }

    /** Removes expired temporary blocks. Returns true if anything changed. */
    suspend fun pruneExpired(now: Long = System.currentTimeMillis()): Boolean {
        var changed = false
        write { changed = db.deleteExpiredTempBlocks(now) > 0 }
        return changed
    }

    suspend fun saveSchedule(schedule: Schedule): Long {
        var id = 0L
        write { id = db.saveSchedule(schedule) }
        return id
    }

    suspend fun setScheduleEnabled(id: Long, enabled: Boolean) = write { db.setScheduleEnabled(id, enabled) }

    suspend fun deleteSchedule(id: Long) = write { db.deleteSchedule(id) }
}
