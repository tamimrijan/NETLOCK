package com.netlock.firewall

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.netlock.firewall.data.EventType
import com.netlock.firewall.data.Schedule
import com.netlock.firewall.data.ThemeMode
import com.netlock.firewall.firewall.FirewallPhase
import com.netlock.firewall.firewall.FirewallStatus
import com.netlock.firewall.firewall.NetworkTransport
import com.netlock.firewall.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import java.time.LocalDate
import java.time.LocalTime

/**
 * Renders the real screens with sample data to PNGs on the PC: no phone, emulator or window.
 * Run: gradlew testDebugUnitTest -Pscreenshots   Output: app/build/outputs/roborazzi
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h880dp-xxhdpi")
abstract class ScreenshotTest(private val dark: Boolean) {
    @get:org.junit.Rule val compose = createEmptyComposeRule()

    private val instagram = "com.instagram.android"
    private val game = "com.supercell.clashofclans"
    private val tiktok = "com.zhiliaoapp.musically"

    private fun seed(app: NetlockApp) {
        val pm = shadowOf(app.packageManager)
        listOf(
            "com.android.chrome" to "Chrome", game to "Clash of Clans", instagram to "Instagram",
            "com.spotify.music" to "Spotify", tiktok to "TikTok", "com.whatsapp" to "WhatsApp",
            "com.google.android.youtube" to "YouTube",
        ).forEachIndexed { i, (pkg, label) ->
            val ai = ApplicationInfo().apply { packageName = pkg; uid = 10200 + i; nonLocalizedLabel = label; flags = 0 }
            pm.installPackage(PackageInfo().apply {
                packageName = pkg
                applicationInfo = ai
                requestedPermissions = arrayOf(Manifest.permission.INTERNET)
            })
        }
        val now = System.currentTimeMillis()
        val hour = LocalTime.now().hour
        runBlocking {
            app.rules.ensureLoaded()
            app.rules.setBlocked(listOf(instagram), blockWifi = true, blockMobile = true)
            app.rules.blockTemporarily(listOf(game), now + 45 * 60_000L)
            app.rules.saveSchedule(Schedule(0, "Night", true, Schedule.ALL_DAYS, 22 * 60, 8 * 60, setOf(instagram, tiktok)))
            // A schedule that is active whenever the screenshots are taken.
            app.rules.saveSchedule(
                Schedule(0, "Study time", true, Schedule.ALL_DAYS, ((hour + 23) % 24) * 60, ((hour + 2) % 24) * 60, setOf(tiktok, game))
            )
            val today = LocalDate.now()
            listOf(140L, 220L, 95L, 310L, 180L, 260L, 205L).forEachIndexed { i, n ->
                val day = today.minusDays((6 - i).toLong()).toString()
                app.activity.addCounts(day, mapOf(instagram to longArrayOf(n / 5, 0, n, 0), tiktok to longArrayOf(n / 8, n / 10, n / 2, 0)))
            }
            app.activity.log(EventType.STARTED, "Firewall started. Blocking 3 app(s) on Wi-Fi.")
            app.activity.log(EventType.SCHEDULE, "Study time started. 2 app(s) blocked")
        }
    }

    private fun showActive(app: NetlockApp) {
        app.controller.publishTransport(NetworkTransport.WIFI)
        app.controller.publish(
            FirewallStatus(
                FirewallPhase.ACTIVE, appliedPackages = setOf(instagram, game, tiktok),
                transport = NetworkTransport.WIFI, activeSince = System.currentTimeMillis(),
            )
        )
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name${if (dark) "-dark" else ""}.png")
    }

    private fun tab(label: String) {
        compose.onNode(hasContentDescription(label)).performClick()
        compose.waitForIdle()
    }

    @Test fun shoot() {
        val app = ApplicationProvider.getApplicationContext<NetlockApp>()
        app.settings.update { it.copy(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, introSeen = true) }
        seed(app)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            showActive(app)
            capture("01-dashboard")
            tab("Apps"); showActive(app); capture("02-apps")
            tab("Schedules"); showActive(app); capture("03-schedules")
            tab("Activity"); capture("04-activity")
            compose.onNode(hasContentDescription("Dismiss")).performClick()
            capture("check-activity-dismissed")
            check(app.settings.current.activityNoteDismissed) { "dismissal was not saved" }
            tab("Settings")
            listOf(
                "Firewall" to "05-settings", "Theme" to "05-settings-theme", "Alerts" to "05-settings-alerts",
                "Privacy" to "05-settings-privacy", "About" to "06-about",
            ).forEach { (t, name) ->
                compose.onNode(hasText(t) and hasClickAction()).performClick()
                capture(name)
            }
        }
    }
}

/** Each theme in its own class, so Gradle runs it in a fresh JVM (forkEvery counts classes). */
class LightScreenshotTest : ScreenshotTest(dark = false)

class DarkScreenshotTest : ScreenshotTest(dark = true)
