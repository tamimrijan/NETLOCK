package com.netlock.firewall.data

/**
 * A user's permanent rule for one app. An app without a rule is allowed.
 * [blockWifi] and [blockMobile] are both true for the normal "block internet" toggle.
 */
data class AppRule(
    val packageName: String,
    val blockWifi: Boolean,
    val blockMobile: Boolean,
    val updatedAt: Long,
) {
    val blocksEverything: Boolean get() = blockWifi && blockMobile
    val blocksAnything: Boolean get() = blockWifi || blockMobile
}

/** A temporary block that expires at [until] (epoch millis). Blocks on every network. */
data class TempBlock(
    val packageName: String,
    val until: Long,
    val createdAt: Long,
)

/**
 * A recurring blocking window.
 * [days] is a bitmask: bit 0 = Monday ... bit 6 = Sunday.
 * [startMinute]/[endMinute] are minutes after midnight. If end < start the window
 * crosses midnight (e.g. 22:00 -> 08:00). If end == start the window lasts all day.
 */
data class Schedule(
    val id: Long,
    val name: String,
    val enabled: Boolean,
    val days: Int,
    val startMinute: Int,
    val endMinute: Int,
    val packages: Set<String>,
) {
    companion object {
        const val ALL_DAYS = 0b1111111
        const val WEEKDAYS = 0b0011111
        const val WEEKEND = 0b1100000
    }
}

/** Everything the rule engine needs, captured atomically. */
data class RuleSnapshot(
    val rules: Map<String, AppRule> = emptyMap(),
    val tempBlocks: Map<String, TempBlock> = emptyMap(),
    val schedules: List<Schedule> = emptyList(),
)

/** Per-day, per-app counters of blocked connection attempts. No destinations are stored. */
data class BlockedCount(
    val day: String,
    val packageName: String,
    val tcp: Long,
    val udp: Long,
    val dns: Long,
    val other: Long,
) {
    val total: Long get() = tcp + udp + dns + other
}

enum class EventType { STARTED, STOPPED, ERROR, RULES_APPLIED, SCHEDULE, INFO }

data class FirewallEvent(
    val id: Long,
    val timestamp: Long,
    val type: EventType,
    val message: String,
)
