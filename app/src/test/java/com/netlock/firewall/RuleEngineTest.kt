package com.netlock.firewall

import com.netlock.firewall.data.AppRule
import com.netlock.firewall.data.RuleSnapshot
import com.netlock.firewall.data.Schedule
import com.netlock.firewall.data.TempBlock
import com.netlock.firewall.firewall.BlockReason
import com.netlock.firewall.firewall.NetworkTransport
import com.netlock.firewall.firewall.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class RuleEngineTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    // 2026-11-23 is a Monday.
    private val monday2200 = at(2026, 11, 23, 22)

    @Test
    fun fullBlockAppliesOnEveryNetwork() {
        val snap = RuleSnapshot(rules = mapOf("a" to AppRule("a", true, true, 0)))
        for (t in NetworkTransport.entries) {
            assertTrue(t.name, "a" in RuleEngine.evaluate(snap, monday2200, t, zone))
        }
    }

    @Test
    fun perNetworkRules() {
        val snap = RuleSnapshot(rules = mapOf("w" to AppRule("w", true, false, 0), "m" to AppRule("m", false, true, 0)))
        val wifi = RuleEngine.evaluate(snap, monday2200, NetworkTransport.WIFI, zone)
        val cell = RuleEngine.evaluate(snap, monday2200, NetworkTransport.CELLULAR, zone)
        val other = RuleEngine.evaluate(snap, monday2200, NetworkTransport.OTHER, zone)
        assertEquals(setOf("w"), wifi.keys)
        assertEquals(setOf("m"), cell.keys)
        assertEquals(setOf("w", "m"), other.keys) // unknown network: conservative
    }

    @Test
    fun temporaryBlockExpires() {
        val snap = RuleSnapshot(tempBlocks = mapOf("t" to TempBlock("t", monday2200 + 1_000, 0)))
        assertTrue("t" in RuleEngine.evaluate(snap, monday2200, NetworkTransport.WIFI, zone))
        assertFalse("t" in RuleEngine.evaluate(snap, monday2200 + 1_000, NetworkTransport.WIFI, zone))
        assertEquals(monday2200 + 1_000, RuleEngine.nextBoundary(snap, monday2200, zone))
    }

    @Test
    fun overnightScheduleCrossesMidnight() {
        // Mondays only, 22:00 -> 08:00.
        val s = Schedule(1, "Night", true, 0b0000001, 22 * 60, 8 * 60, setOf("ig"))
        val snap = RuleSnapshot(schedules = listOf(s))
        assertFalse("ig" in RuleEngine.evaluate(snap, at(2026, 11, 23, 21, 59), NetworkTransport.WIFI, zone))
        assertTrue("ig" in RuleEngine.evaluate(snap, at(2026, 11, 23, 22, 0), NetworkTransport.WIFI, zone))
        assertTrue("ig" in RuleEngine.evaluate(snap, at(2026, 11, 24, 7, 59), NetworkTransport.CELLULAR, zone))
        assertFalse("ig" in RuleEngine.evaluate(snap, at(2026, 11, 24, 8, 0), NetworkTransport.WIFI, zone))
        // Tuesday night is not selected.
        assertFalse("ig" in RuleEngine.evaluate(snap, at(2026, 11, 24, 23, 0), NetworkTransport.WIFI, zone))
        val reason = RuleEngine.evaluate(snap, at(2026, 11, 23, 23, 0), NetworkTransport.WIFI, zone)["ig"]!!.single()
        assertEquals(at(2026, 11, 24, 8, 0), (reason as BlockReason.Scheduled).endsAt)
    }

    @Test
    fun nextBoundaryFindsScheduleStartAndEnd() {
        val s = Schedule(1, "Study", true, Schedule.WEEKDAYS, 9 * 60, 12 * 60, setOf("game"))
        val snap = RuleSnapshot(schedules = listOf(s))
        assertEquals(at(2026, 11, 24, 9, 0), RuleEngine.nextBoundary(snap, monday2200, zone))
        assertEquals(at(2026, 11, 24, 12, 0), RuleEngine.nextBoundary(snap, at(2026, 11, 24, 10, 0), zone))
        // Friday after the window -> next Monday 09:00 (weekend skipped).
        assertEquals(at(2026, 11, 30, 9, 0), RuleEngine.nextBoundary(snap, at(2026, 11, 27, 13, 0), zone))
    }

    @Test
    fun disabledOrEmptySchedulesAreIgnored() {
        val off = Schedule(1, "Off", false, Schedule.ALL_DAYS, 0, 0, setOf("x"))
        val empty = Schedule(2, "Empty", true, Schedule.ALL_DAYS, 0, 0, emptySet())
        val snap = RuleSnapshot(schedules = listOf(off, empty))
        assertTrue(RuleEngine.evaluate(snap, monday2200, NetworkTransport.WIFI, zone).isEmpty())
        assertNull(RuleEngine.nextBoundary(snap, monday2200, zone))
    }

    @Test
    fun allDayScheduleWhenStartEqualsEnd() {
        val s = Schedule(1, "All day", true, 0b0000001, 0, 0, setOf("x"))
        val snap = RuleSnapshot(schedules = listOf(s))
        assertTrue("x" in RuleEngine.evaluate(snap, at(2026, 11, 23, 0, 0), NetworkTransport.WIFI, zone))
        assertTrue("x" in RuleEngine.evaluate(snap, at(2026, 11, 23, 23, 59), NetworkTransport.WIFI, zone))
        assertFalse("x" in RuleEngine.evaluate(snap, at(2026, 11, 24, 0, 0), NetworkTransport.WIFI, zone))
    }

    @Test
    fun scheduleSurvivesDaylightSavingChange() {
        // Germany falls back on 2026-10-25 at 03:00 -> 02:00. A 22:00-08:00 Saturday window must end at 08:00 wall time.
        val s = Schedule(1, "Night", true, 0b0100000, 22 * 60, 8 * 60, setOf("x"))
        val snap = RuleSnapshot(schedules = listOf(s))
        val reason = RuleEngine.evaluate(snap, at(2026, 10, 24, 23, 0), NetworkTransport.WIFI, zone)["x"]!!.single()
        assertEquals(at(2026, 10, 25, 8, 0), (reason as BlockReason.Scheduled).endsAt)
    }
}
