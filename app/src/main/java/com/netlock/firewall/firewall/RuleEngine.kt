package com.netlock.firewall.firewall

import com.netlock.firewall.data.AppRule
import com.netlock.firewall.data.RuleSnapshot
import com.netlock.firewall.data.Schedule
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The physical network that currently carries the device's default traffic. */
enum class NetworkTransport { WIFI, CELLULAR, OTHER, NONE }

sealed interface BlockReason {
    data class Permanent(val rule: AppRule) : BlockReason
    data class Temporary(val until: Long) : BlockReason
    data class Scheduled(val scheduleId: Long, val name: String, val endsAt: Long) : BlockReason
}

/**
 * Pure, side-effect-free evaluation of which apps must be blocked at a given moment
 * on a given network. Used by both the VPN service (to build the tunnel) and the UI
 * (to explain why an app is blocked), so the two can never disagree.
 */
object RuleEngine {

    /**
     * Whether a permanent rule applies on [transport]. Unknown / other transports
     * (Ethernet, Bluetooth tethering, no network yet) are treated conservatively:
     * the app is blocked if it is blocked on either Wi-Fi or mobile data.
     */
    fun AppRule.appliesOn(transport: NetworkTransport): Boolean = when (transport) {
        NetworkTransport.WIFI -> blockWifi
        NetworkTransport.CELLULAR -> blockMobile
        NetworkTransport.OTHER, NetworkTransport.NONE -> blockWifi || blockMobile
    }

    /** Returns every app that must be blocked now, with all reasons that currently apply. */
    fun evaluate(
        snapshot: RuleSnapshot,
        nowMillis: Long,
        transport: NetworkTransport,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Map<String, List<BlockReason>> {
        val out = LinkedHashMap<String, MutableList<BlockReason>>()
        for (rule in snapshot.rules.values) {
            if (rule.appliesOn(transport)) out.getOrPut(rule.packageName) { ArrayList(2) } += BlockReason.Permanent(rule)
        }
        for (t in snapshot.tempBlocks.values) {
            if (t.until > nowMillis) out.getOrPut(t.packageName) { ArrayList(2) } += BlockReason.Temporary(t.until)
        }
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        for (s in snapshot.schedules) {
            if (!s.enabled || s.packages.isEmpty()) continue
            val end = activeWindowEnd(s, now) ?: continue
            for (p in s.packages) {
                out.getOrPut(p) { ArrayList(2) } += BlockReason.Scheduled(s.id, s.name, end)
            }
        }
        return out
    }

    /** End (epoch millis) of the window of [s] that contains [now], or null if [s] is not active. */
    fun activeWindowEnd(s: Schedule, now: ZonedDateTime): Long? {
        if (!s.enabled || s.days == 0) return null
        for ((start, end) in windows(s, now, fromDayOffset = -1, toDayOffset = 0)) {
            if (!now.isBefore(start) && now.isBefore(end)) return end.toInstant().toEpochMilli()
        }
        return null
    }

    fun isActive(s: Schedule, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        activeWindowEnd(s, ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)) != null

    /**
     * The earliest future moment at which the result of [evaluate] may change because a
     * temporary block expires or a schedule window starts/ends. Null if nothing is pending.
     */
    fun nextBoundary(snapshot: RuleSnapshot, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        var best = Long.MAX_VALUE
        for (t in snapshot.tempBlocks.values) if (t.until in (nowMillis + 1) until best) best = t.until
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        for (s in snapshot.schedules) {
            if (!s.enabled || s.days == 0 || s.packages.isEmpty()) continue
            for ((start, end) in windows(s, now, fromDayOffset = -1, toDayOffset = 7)) {
                val a = start.toInstant().toEpochMilli()
                val b = end.toInstant().toEpochMilli()
                if (a > nowMillis && a < best) best = a
                if (b > nowMillis && b < best) best = b
            }
        }
        return if (best == Long.MAX_VALUE) null else best
    }

    /** Length of a schedule window in minutes (1..1440). */
    fun durationMinutes(s: Schedule): Int {
        val d = Math.floorMod(s.endMinute - s.startMinute, MINUTES_PER_DAY)
        return if (d == 0) MINUTES_PER_DAY else d
    }

    fun dayEnabled(days: Int, dayOfWeekValue: Int): Boolean = days and (1 shl (dayOfWeekValue - 1)) != 0

    private fun windows(
        s: Schedule,
        now: ZonedDateTime,
        fromDayOffset: Int,
        toDayOffset: Int,
    ): List<Pair<ZonedDateTime, ZonedDateTime>> {
        val zone = now.zone
        val today = now.toLocalDate()
        val startTime = LocalTime.of(s.startMinute / 60, s.startMinute % 60)
        val endTime = LocalTime.of(s.endMinute / 60, s.endMinute % 60)
        val crossesMidnight = s.endMinute <= s.startMinute
        val out = ArrayList<Pair<ZonedDateTime, ZonedDateTime>>()
        for (offset in fromDayOffset..toDayOffset) {
            val date = today.plusDays(offset.toLong())
            if (!dayEnabled(s.days, date.dayOfWeek.value)) continue
            // Wall-clock times, so "22:00–08:00" stays correct across daylight-saving changes.
            val start = ZonedDateTime.of(date, startTime, zone)
            val end = ZonedDateTime.of(if (crossesMidnight) date.plusDays(1) else date, endTime, zone)
            out += start to end
        }
        return out
    }

    const val MINUTES_PER_DAY = 24 * 60
}
