package com.netlock.firewall.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Small hand-written SQLite store. Using the framework API keeps the APK free of
 * annotation processors and extra libraries while giving transactional, crash-safe
 * persistence for rules, schedules and statistics.
 */
class NetlockDatabase(context: Context) :
    SQLiteOpenHelper(context, "netlock.db", null, VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE rules(
                pkg TEXT PRIMARY KEY NOT NULL,
                block_wifi INTEGER NOT NULL,
                block_mobile INTEGER NOT NULL,
                updated_at INTEGER NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE temp_blocks(
                pkg TEXT PRIMARY KEY NOT NULL,
                until_ms INTEGER NOT NULL,
                created_at INTEGER NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE schedules(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                enabled INTEGER NOT NULL,
                days INTEGER NOT NULL,
                start_min INTEGER NOT NULL,
                end_min INTEGER NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE schedule_apps(
                schedule_id INTEGER NOT NULL REFERENCES schedules(id) ON DELETE CASCADE,
                pkg TEXT NOT NULL,
                PRIMARY KEY(schedule_id, pkg))"""
        )
        db.execSQL(
            """CREATE TABLE blocked_counts(
                day TEXT NOT NULL,
                pkg TEXT NOT NULL,
                tcp INTEGER NOT NULL DEFAULT 0,
                udp INTEGER NOT NULL DEFAULT 0,
                dns INTEGER NOT NULL DEFAULT 0,
                other INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(day, pkg))"""
        )
        db.execSQL(
            """CREATE TABLE events(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                type TEXT NOT NULL,
                message TEXT NOT NULL)"""
        )
        db.execSQL("CREATE INDEX events_ts ON events(ts)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the first schema. Future migrations go here; never drop user rules.
    }

    // ---------------------------------------------------------------- rules

    fun loadSnapshot(): RuleSnapshot {
        val db = readableDatabase
        val rules = HashMap<String, AppRule>()
        db.rawQuery("SELECT pkg, block_wifi, block_mobile, updated_at FROM rules", null).use { c ->
            while (c.moveToNext()) {
                val r = AppRule(c.getString(0), c.getInt(1) != 0, c.getInt(2) != 0, c.getLong(3))
                rules[r.packageName] = r
            }
        }
        val temps = HashMap<String, TempBlock>()
        db.rawQuery("SELECT pkg, until_ms, created_at FROM temp_blocks", null).use { c ->
            while (c.moveToNext()) temps[c.getString(0)] = TempBlock(c.getString(0), c.getLong(1), c.getLong(2))
        }
        val apps = HashMap<Long, MutableSet<String>>()
        db.rawQuery("SELECT schedule_id, pkg FROM schedule_apps", null).use { c ->
            while (c.moveToNext()) apps.getOrPut(c.getLong(0)) { LinkedHashSet() }.add(c.getString(1))
        }
        val schedules = ArrayList<Schedule>()
        db.rawQuery("SELECT id, name, enabled, days, start_min, end_min FROM schedules ORDER BY start_min, id", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                schedules += Schedule(id, c.getString(1), c.getInt(2) != 0, c.getInt(3), c.getInt(4), c.getInt(5), apps[id].orEmpty())
            }
        }
        return RuleSnapshot(rules, temps, schedules)
    }

    fun upsertRules(rules: Collection<AppRule>) = writableDatabase.inTx {
        for (r in rules) {
            insertWithOnConflict("rules", null, ContentValues().apply {
                put("pkg", r.packageName)
                put("block_wifi", r.blockWifi.toInt())
                put("block_mobile", r.blockMobile.toInt())
                put("updated_at", r.updatedAt)
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun deleteRules(packages: Collection<String>) = writableDatabase.inTx {
        for (p in packages) delete("rules", "pkg = ?", arrayOf(p))
    }

    fun upsertTempBlocks(blocks: Collection<TempBlock>) = writableDatabase.inTx {
        for (b in blocks) {
            insertWithOnConflict("temp_blocks", null, ContentValues().apply {
                put("pkg", b.packageName)
                put("until_ms", b.until)
                put("created_at", b.createdAt)
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun deleteTempBlocks(packages: Collection<String>) = writableDatabase.inTx {
        for (p in packages) delete("temp_blocks", "pkg = ?", arrayOf(p))
    }

    fun deleteExpiredTempBlocks(now: Long): Int =
        writableDatabase.delete("temp_blocks", "until_ms <= ?", arrayOf(now.toString()))

    fun saveSchedule(s: Schedule): Long {
        var id = s.id
        writableDatabase.inTx {
            val values = ContentValues().apply {
                put("name", s.name)
                put("enabled", s.enabled.toInt())
                put("days", s.days)
                put("start_min", s.startMinute)
                put("end_min", s.endMinute)
            }
            if (id <= 0) {
                id = insertOrThrow("schedules", null, values)
            } else {
                update("schedules", values, "id = ?", arrayOf(id.toString()))
                delete("schedule_apps", "schedule_id = ?", arrayOf(id.toString()))
            }
            for (p in s.packages) {
                insertWithOnConflict("schedule_apps", null, ContentValues().apply {
                    put("schedule_id", id)
                    put("pkg", p)
                }, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        return id
    }

    fun setScheduleEnabled(id: Long, enabled: Boolean) {
        writableDatabase.update(
            "schedules", ContentValues().apply { put("enabled", enabled.toInt()) },
            "id = ?", arrayOf(id.toString())
        )
    }

    fun deleteSchedule(id: Long) {
        writableDatabase.delete("schedules", "id = ?", arrayOf(id.toString()))
    }

    // ---------------------------------------------------------------- statistics

    /** [counts] values are [tcp, udp, dns, other]. */
    fun addCounts(day: String, counts: Map<String, LongArray>) = writableDatabase.inTx {
        for ((pkg, v) in counts) {
            // Portable upsert (SQLite UPSERT syntax needs Android 11+; minSdk is 26).
            execSQL("INSERT OR IGNORE INTO blocked_counts(day, pkg) VALUES(?, ?)", arrayOf<Any>(day, pkg))
            execSQL(
                "UPDATE blocked_counts SET tcp = tcp + ?, udp = udp + ?, dns = dns + ?, other = other + ? WHERE day = ? AND pkg = ?",
                arrayOf<Any>(v[0], v[1], v[2], v[3], day, pkg)
            )
        }
    }

    fun countsSince(firstDay: String): List<BlockedCount> {
        val out = ArrayList<BlockedCount>()
        readableDatabase.rawQuery(
            "SELECT day, pkg, tcp, udp, dns, other FROM blocked_counts WHERE day >= ? ORDER BY day",
            arrayOf(firstDay)
        ).use { c ->
            while (c.moveToNext()) {
                out += BlockedCount(c.getString(0), c.getString(1), c.getLong(2), c.getLong(3), c.getLong(4), c.getLong(5))
            }
        }
        return out
    }

    fun addEvent(ts: Long, type: EventType, message: String) {
        writableDatabase.insert("events", null, ContentValues().apply {
            put("ts", ts)
            put("type", type.name)
            put("message", message)
        })
    }

    fun recentEvents(limit: Int): List<FirewallEvent> {
        val out = ArrayList<FirewallEvent>()
        readableDatabase.rawQuery(
            "SELECT id, ts, type, message FROM events ORDER BY ts DESC, id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val type = runCatching { EventType.valueOf(c.getString(2)) }.getOrDefault(EventType.INFO)
                out += FirewallEvent(c.getLong(0), c.getLong(1), type, c.getString(3))
            }
        }
        return out
    }

    fun pruneActivity(oldestDay: String, oldestTs: Long) = writableDatabase.inTx {
        delete("blocked_counts", "day < ?", arrayOf(oldestDay))
        delete("events", "ts < ?", arrayOf(oldestTs.toString()))
    }

    fun clearActivity() = writableDatabase.inTx {
        delete("blocked_counts", null, null)
        delete("events", null, null)
    }

    private inline fun SQLiteDatabase.inTx(block: SQLiteDatabase.() -> Unit) {
        beginTransaction()
        try {
            block()
            setTransactionSuccessful()
        } finally {
            endTransaction()
        }
    }

    private fun Boolean.toInt() = if (this) 1 else 0

    companion object {
        const val VERSION = 1
    }
}
