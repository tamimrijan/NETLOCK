<div align="center">

# NETLOCK

**A per-app internet firewall for Android. No root, no servers, no tracking.**

Block any app's internet on **Wi-Fi and mobile data**. Every other app stays online as normal.

`Android 8.0+` · `Kotlin` · `Jetpack Compose` · `Material 3 Expressive` · `MIT License`

</div>

---

## What it does

You pick the apps that shouldn't reach the internet, for example Instagram during study hours or a game that keeps loading ads. NETLOCK cuts those apps off completely while YouTube, Chrome, WhatsApp and everything else keep working.

- **Per-app blocking.** One switch blocks an app on Wi-Fi *and* mobile data. The block stays in place when you move between networks.
- **Works offline and stays private.** NETLOCK doesn't request Android's `INTERNET` permission, so it can't send your data anywhere.
- **Schedules.** Block apps automatically on chosen days and times, for example 22:00–08:00. Overnight windows and daylight-saving changes are handled.
- **Quick timers.** Block an app for 30 minutes, 1 hour, until tomorrow, or indefinitely. Access comes back by itself when the timer ends.
- **Honest status.** The app only reports an app as "Blocked" after the live firewall has actually applied the rule. If protection stops, you're told.
- **Activity overview.** Shows how many connection attempts were stopped, per app and per day, using counts only (no websites, IPs or content).
- **Multi-select.** Block or allow many apps at once. Essential Android components are skipped, with a warning.
- **Optional Wi-Fi-only / mobile-only rules** for advanced users, with their limits explained.
- **Material 3 Expressive design**, in the same design language as [Otter](https://github.com/tamimrijan/Otter): floating pill navigation, segmented lists, expressive shapes and spring motion. Light and dark themes follow the system, with an optional wallpaper-colour theme.

## How it works (in short)

Android doesn't let a normal app switch off another app's Wi-Fi or mobile data. The only supported way to block other apps without root is a **VPN**. NETLOCK creates a *local* VPN on your phone and adds **only the blocked apps** to it, using `VpnService.Builder.addAllowedApplication()`.

```
 Blocked app ──► NETLOCK local VPN (on your phone) ──► dropped. Nothing is forwarded.
 Every other app ─────────────────────────────────────► Wi-Fi / mobile data, untouched
```

- All traffic from blocked apps (IPv4, IPv6, TCP, UDP, DNS, QUIC) goes into the tunnel and is discarded on any network. Apps that bypass the system DNS are blocked too.
- Allowed apps never pass through NETLOCK, so they have no extra latency and NETLOCK uses no battery on their traffic.
- By default, blocked connection attempts get an immediate "refused" (TCP reset / cacheable DNS "no such domain"), so blocked apps fail fast instead of retrying in the background.

The full design is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Important limitations

NETLOCK tells you plainly what it can and can't do. The full list is in the app under *Settings → What NETLOCK can and can't block*, and in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#limitations).

- **One VPN at a time.** Android allows only one active VPN. Turning on another VPN app disconnects NETLOCK (you get a notification), and the reverse is also true. NETLOCK asks before replacing a VPN that's already running.
- **Blocking only works while the firewall runs** (key icon in the status bar). For the most reliable protection, set NETLOCK as Android's *Always-on VPN* and allow unrestricted battery use.
- **Traffic sent on the app's behalf isn't blocked.** Push notifications come through Google Play services, and the system Download Manager and your browser do their own networking. A blocked app can still receive push notifications.
- **Apps that share a Linux user ID** are blocked together. NETLOCK warns you about these.
- **Domain/hostname blocking isn't included.** It would mean routing *every* app through NETLOCK. That's deliberately avoided (see the architecture doc).

## Install

1. Download `NETLOCK-1.0.0.apk` from the [Releases](https://github.com/tamimrijan/NETLOCK/releases) page.
2. Open the APK on your phone and allow *Install unknown apps* for your browser or file manager when Android asks.
3. Open NETLOCK, tap the shield, read the explanation, and accept Android's VPN connection request.
4. Go to **Apps** and switch off internet access for any app.

Recommended after installing:
- *Settings → Always-on VPN*: choose NETLOCK and turn on **Always-on**. Leave *Block connections without VPN* **off**. That option would cut off every app NETLOCK isn't blocking.
- *Settings → Battery optimisation*: set NETLOCK to **Unrestricted** (important on Samsung, Xiaomi, OnePlus, Huawei and similar phones).
- *Settings → Precise schedule timing*: allow it if you use schedules.

## Screenshots

| Dashboard | Apps | Schedules |
|---|---|---|
| <img src="docs/screenshots/01-dashboard.png" width="260"> | <img src="docs/screenshots/02-apps.png" width="260"> | <img src="docs/screenshots/03-schedules.png" width="260"> |
| **Activity** | **Settings** | **About** |
| <img src="docs/screenshots/04-activity.png" width="260"> | <img src="docs/screenshots/05-settings.png" width="260"> | <img src="docs/screenshots/06-about.png" width="260"> |

<details><summary>Dark mode</summary>

| Dashboard | Apps | Schedules |
|---|---|---|
| <img src="docs/screenshots/01-dashboard-dark.png" width="260"> | <img src="docs/screenshots/02-apps-dark.png" width="260"> | <img src="docs/screenshots/03-schedules-dark.png" width="260"> |
| **Activity** | **Settings** | **About** |
| <img src="docs/screenshots/04-activity-dark.png" width="260"> | <img src="docs/screenshots/05-settings-dark.png" width="260"> | <img src="docs/screenshots/06-about-dark.png" width="260"> |

</details>

*Rendered from the real app code with sample data (Robolectric + Roborazzi). Regenerate with `gradlew testDebugUnitTest -Pscreenshots`.*

## Compatibility

| | |
|---|---|
| Minimum Android | 8.0 Oreo (API 26) |
| Target Android | 16 (API 36) |
| Compiled against | Android 17 (API 37.2) |
| Architectures | All. Pure Kotlin, no native code |
| Root | Not required, not used |
| APK size | about 1.7 MB (R8-optimised) |

Blocked-attempt *attribution per app* needs Android 10+. On Android 8–9, blocking works exactly the same, but attempts are counted as "Unidentified app".

## Build from source

Requirements: JDK 17+, Android SDK with platform **android-37.2** and build-tools **37.0.0**. Android Studio installs these for you.

```powershell
git clone https://github.com/tamimrijan/NETLOCK.git netlock
cd netlock
.\gradlew.bat testDebugUnitTest lintRelease   # unit tests + lint
.\gradlew.bat assembleDebug                   # development build (package com.netlock.firewall.debug)
```

### Signed release build

Release signing keys are **never** stored in the repository.

```powershell
.\scripts\create-release-keystore.ps1   # one time: creates your key outside the repo
.\scripts\build-release.ps1             # tests, lint, R8 build, signs, verifies -> dist\
```

For key backup, CI signing, and publishing updates with the same identity, see [docs/SIGNING.md](docs/SIGNING.md). For publishing on GitHub, see [docs/RELEASE.md](docs/RELEASE.md).

## Project structure

```
app/src/main/java/com/netlock/firewall/
├── firewall/    VPN service, rule engine, tunnel reader, packet builder, network monitor
├── data/        SQLite storage, rule/settings/activity repositories
├── apps/        Installed-app discovery, icons, usage stats
├── system/      Notifications, alarms (schedules + watchdog), boot receiver
└── ui/          Compose screens, theme, view model
```

## Privacy

NETLOCK has no network access, no analytics, no ads and no accounts. Rules and statistics stay on your phone and are excluded from cloud backup. Read the full [privacy policy](PRIVACY.md).

## Developer

Designed and developed by **Tamim Ahmed Rijan**

- GitHub: [@tamimrijan](https://github.com/tamimrijan)
- Instagram: [@tamim_ahmed_rijan](https://www.instagram.com/tamim_ahmed_rijan/)

## License

[MIT](LICENSE) © 2026 Tamim Ahmed Rijan
