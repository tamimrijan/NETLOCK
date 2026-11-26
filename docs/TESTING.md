# Build and testing report: NETLOCK 1.0.0

*Report date: 26 November 2026*

## Summary

| Area | Status |
|---|---|
| Release build (R8 shrink + obfuscation + resource shrinking) | ✅ Passed |
| Unit tests (14) | ✅ 14/14 passed |
| Android Lint (release, `abortOnError = true`) | ✅ 0 errors, 0 warnings |
| Release signing pipeline (v2 + v3) and `apksigner verify` | ✅ Verified with a throwaway test key, which was then deleted |
| Final release signing with the NETLOCK release key | ✅ Signed (v2 + v3) and verified with `apksigner`. Certificate SHA-256 `adc0de94df71407c31d4ec1b320fe4b380aef3d1ba817e363179a989ddf59524` |
| Runtime testing on Windows Subsystem for Android (Android 13, x86_64) | ✅ Also: About screen links (GitHub/Instagram open in browser), light/dark themes, wide-window layout. Install/upgrade, VPN consent (deny + allow), Chrome blocked (DNS + direct IP refused), unblock restores access, other traffic unaffected, timer start/expiry, schedule start/end + notifications, reboot auto-start, force-stop recovery, accurate notification |
| Physical phone (Wi-Fi ↔ mobile switching) | ⏳ Not yet tested |

> **No device or emulator testing has been done.** Treat this as a release candidate until the device checklist below has been completed and recorded.

## Environment

| | |
|---|---|
| Host | Windows 10 Pro 22H2, Intel i5-8400, 12 GB RAM |
| JDK | Temurin 17.0.17 |
| Gradle | 9.9.2 |
| Android Gradle Plugin | 9.5.3 (built-in Kotlin) |
| Kotlin | 2.4.21 |
| compileSdk / targetSdk / minSdk | 37.2 / 36 / 26 |
| Compose BOM | 2026.11.01 (Material 3 1.5.0, Compose UI 1.13.0) |

## Automated verification performed

### Unit tests: `.\gradlew.bat testDebugUnitTest`

`RuleEngineTest` (8 tests):
- A full block applies on Wi-Fi, mobile, other networks and no network.
- Per-network rules (Wi-Fi only / mobile only) are enforced conservatively on unknown networks.
- Timers expire on time and report the next boundary.
- Overnight schedules (22:00 → 08:00) cross midnight correctly and only on the selected days.
- The next boundary skips non-selected days (Friday → Monday).
- Disabled schedules and schedules with no apps are ignored.
- A schedule with start = end means all day.
- Schedules end at the correct wall-clock time across a daylight-saving change (Europe/Berlin, 25 Oct 2026).

`PacketsTest` (6 tests):
- IPv4 TCP SYN parsing.
- TCP RST for IPv4: valid IP header checksum, valid TCP checksum, ports and addresses swapped, ACK = SEQ + 1.
- TCP RST for IPv6: valid checksum, sequence number wrap-around.
- No RST is sent in reply to a RST.
- DNS NXDOMAIN + SOA for IPv4 and IPv6: valid UDP checksum, ID kept, QR/RA/RCODE=3 set, root SOA with 300 s negative TTL, EDNS additional record stripped.
- Malformed and truncated packets are rejected.

### Release APK inspection (`aapt2 dump badging`)
- `package: com.netlock.firewall`, `versionCode 1`, `versionName 1.0.0`, `targetSdkVersion 36`.
- **Not debuggable.** **No `android.permission.INTERNET`.**
- Size about 1.7 MB after R8.

### Code review findings fixed before release
1. The first rule application could be lost: the service sent the apply request before its collector subscribed. Fixed by applying once when the collector starts.
2. Stop/rebuild race: turning the firewall off during a tunnel rebuild could leave a VPN interface active while the UI showed "off". Fixed with a lock plus a stop-flag re-check around the tunnel swap and status publish.

## Device test checklist (to be completed by the tester)

Install the **signed release APK** from `dist\` (not a debug build). For each row, record ✅ or ❌ and a note.

**Device / Android version tested:** ____________________

| # | Test | How | Result |
|---|---|---|---|
| 1 | Installs and launches | Install the APK and open it. No crash | |
| 2 | VPN consent flow | Tap the shield, then *Continue*, and accept the Android dialog. The status shows **PROTECTION ACTIVE** and the key icon appears | |
| 3 | Consent denied | Uninstall and reinstall, tap the shield, press *Cancel* in the Android dialog. The "Firewall can't run" explanation appears and the status stays **disabled** | |
| 4 | Block one app on Wi-Fi | Block Chrome (or a test app). Chrome can't load pages. YouTube/WhatsApp still work | |
| 5 | Block on mobile data | Turn Wi-Fi off and repeat test 4 | |
| 6 | Network switching | While Chrome is blocked, switch Wi-Fi ↔ mobile several times. Chrome never loads | |
| 7 | IPv6 | On an IPv6 network (many mobile carriers), check that the blocked app is offline and allowed apps work | |
| 8 | DNS / alternate DNS | Blocked app with Private DNS set (Settings → Network → Private DNS) stays blocked | |
| 9 | Unblock | Allow Chrome again. It works within a few seconds (reopen it if a page hangs) | |
| 10 | Allowed apps unaffected | Speed test in an allowed app with the firewall on and off. No noticeable difference | |
| 11 | Notification accuracy | The notification shows "Protection active · N apps blocked" with the right N. "Turn off" in the notification stops the firewall and the app shows **disabled** | |
| 12 | App closed | Swipe NETLOCK away from recents. Blocking continues | |
| 13 | Rules persist | Force-stop NETLOCK and reopen it. The rules are unchanged and protection restarts | |
| 14 | Reboot | Reboot with *Start after restart* on. Protection returns after unlock and the blocked app stays blocked | |
| 15 | Timer | *Block for 30 minutes* (or edit the system clock). The app is blocked, then access comes back after the timer | |
| 16 | Schedule | Create a schedule starting 2 minutes from now and lasting 3 minutes. The app is blocked during the window and unblocked afterwards. Schedule notifications appear | |
| 17 | Other VPN conflict | Start another VPN app, then open NETLOCK. "Firewall stopped" notification appears and status is accurate. Enabling NETLOCK shows the "Another VPN is active" warning | |
| 18 | Multi-select | Long-press, select 3 apps, *Block*. All are blocked. Select a system app: the warning dialog appears | |
| 19 | Filters / search / sort | All/Allowed/Blocked filters, search, and the three sort modes work | |
| 20 | Dark / light | Switch the system theme, and the in-app Light/Dark/System setting | |
| 21 | Per-network rules | Settings → enable separate rules. Block an app on Wi-Fi only. It's offline on Wi-Fi and online on mobile | |
| 22 | Activity | After blocked attempts, the counts appear (per app on Android 10+). *Clear* empties them | |
| 23 | Battery | Leave the firewall on overnight. Check NETLOCK's battery use in Android settings | |
| 24 | Always-on VPN | Set NETLOCK as Always-on. Reboot. Protection starts automatically | |

Please send the results, including any ❌ with steps to reproduce, so issues can be fixed before publishing v1.0.0.

## Tested Android versions and devices

| Device | Android | Result |
|---|---|---|
| Windows Subsystem for Android 2407 (emulated, not a phone) | 13 (API 33) | Core blocking, schedules, timers, reboot, recovery passed. Fixed during testing: DNS retry storm (REFUSED → cacheable NXDOMAIN, ~15/s → ~4/s), kernel ICMP noise in stats, wide-window layout |
