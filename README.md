<div align="center">

<img src="docs/banner.svg" alt="NETLOCK, per-app internet firewall for Android" width="100%">

<br>

[![Release](https://img.shields.io/github/v/release/tamimrijan/NETLOCK?style=flat-square&color=2AA9A0&label=release)](https://github.com/tamimrijan/NETLOCK/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/tamimrijan/NETLOCK/total?style=flat-square&color=0E2A38&label=downloads)](https://github.com/tamimrijan/NETLOCK/releases)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/license-MIT-E9C79B?style=flat-square)](LICENSE)

### Take back control of which apps get online.

Switch off the internet for Instagram at night, for games during study hours, or for that one app that won't stop phoning home.<br>
Everything else keeps working exactly as before.

<br>

<a href="https://github.com/tamimrijan/NETLOCK/releases/latest">
  <img src="https://img.shields.io/badge/Download%20APK-2AA9A0?style=for-the-badge&logo=android&logoColor=white" alt="Download APK" height="44">
</a>

</div>

<br>

## Screenshots

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01-dashboard.png" width="250"><br><sub><b>Dashboard</b></sub></td>
    <td align="center"><img src="docs/screenshots/02-apps.png" width="250"><br><sub><b>Apps</b></sub></td>
    <td align="center"><img src="docs/screenshots/03-schedules.png" width="250"><br><sub><b>Schedules</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04-activity.png" width="250"><br><sub><b>Activity</b></sub></td>
    <td align="center"><img src="docs/screenshots/05-settings.png" width="250"><br><sub><b>Settings</b></sub></td>
    <td align="center"><img src="docs/screenshots/06-about.png" width="250"><br><sub><b>About</b></sub></td>
  </tr>
</table>

<details>
<summary><b>🌙 Dark mode</b></summary>
<br>
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01-dashboard-dark.png" width="250"><br><sub><b>Dashboard</b></sub></td>
    <td align="center"><img src="docs/screenshots/02-apps-dark.png" width="250"><br><sub><b>Apps</b></sub></td>
    <td align="center"><img src="docs/screenshots/03-schedules-dark.png" width="250"><br><sub><b>Schedules</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04-activity-dark.png" width="250"><br><sub><b>Activity</b></sub></td>
    <td align="center"><img src="docs/screenshots/05-settings-dark.png" width="250"><br><sub><b>Settings</b></sub></td>
    <td align="center"><img src="docs/screenshots/06-about-dark.png" width="250"><br><sub><b>About</b></sub></td>
  </tr>
</table>
</details>
</div>

<br>

## ✨ Features

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🔒 One-tap blocking</h3>
      Flip a switch and the app loses its internet on <b>Wi-Fi and mobile data</b>. The block holds when you move between networks, and covers IPv4, IPv6, TCP, UDP, QUIC and DNS.
    </td>
    <td width="50%" valign="top">
      <h3>⏱️ Timers</h3>
      Block an app for <b>30 minutes</b>, <b>1 hour</b>, <b>until tomorrow</b> or <b>indefinitely</b>. Access comes back on its own when the time is up.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <h3>📅 Schedules</h3>
      Social media off from 10 PM to 8 AM. Games off during study hours. Pick the days, the hours and the apps, and NETLOCK handles the rest, even across midnight and daylight saving changes.
    </td>
    <td valign="top">
      <h3>📊 Activity</h3>
      See how often blocked apps tried to get online, per app and per day. Only counts are kept: no websites, no addresses, no content. Older than 7 days? Gone.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <h3>🛡️ Honest status</h3>
      An app is shown as blocked only after the firewall has really applied the rule. If protection ever stops, NETLOCK tells you right away.
    </td>
    <td valign="top">
      <h3>⚡ Fails fast, saves battery</h3>
      Blocked apps get an instant "refused" answer instead of hanging, so they stop retrying in the background and stop draining your battery.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <h3>📶 Wi-Fi or mobile only</h3>
      Optional per-network rules for the times you only want to stop an app on mobile data, or only on Wi-Fi.
    </td>
    <td valign="top">
      <h3>🎨 Material 3 Expressive</h3>
      Floating navigation, expressive shapes, smooth spring motion, and light and dark themes that follow your phone.
    </td>
  </tr>
</table>

<br>

## 🧠 How it works

Android does not let a normal app switch off another app's internet directly. NETLOCK uses the one official way that works without root: a **local VPN that only contains the apps you block**, and never forwards a single packet.

```mermaid
flowchart LR
    A["📱 Blocked app"] -->|all traffic| V["🔒 NETLOCK<br/>local VPN<br/>on your phone"]
    V -->|dropped| X["🚫 Nowhere"]
    B["📱 Every other app"] -->|untouched| N["🌐 Wi-Fi / Mobile data"]
```

- Apps you block are routed into the tunnel and their traffic is dropped, on every network.
- Apps you don't block never pass through NETLOCK. Zero slowdown, zero battery cost.
- Nothing ever leaves your phone. NETLOCK doesn't even have the internet permission.

<br>

## 📥 Install

1. Download **`NETLOCK-1.0.0.apk`** from the [latest release](https://github.com/tamimrijan/NETLOCK/releases/latest).
2. Open it on your phone and allow installs from your browser or file manager.
3. Open NETLOCK, tap the shield, and accept Android's VPN request.
4. Go to **Apps** and switch off any app you like.

> [!TIP]
> For rock-solid protection, open **Settings → Firewall → Always-on VPN**, pick NETLOCK and turn on *Always-on*. Leave *Block connections without VPN* off. Also set NETLOCK's battery usage to **Unrestricted** on Samsung, Xiaomi, OnePlus and similar phones.

<br>

## 🤔 Good to know

<details>
<summary><b>Android allows only one VPN at a time</b></summary>
<br>
If you turn on another VPN app, Android switches NETLOCK off (and you get a notification). NETLOCK asks before replacing a VPN that is already running.
</details>

<details>
<summary><b>Push notifications can still arrive</b></summary>
<br>
Notifications are delivered by Google Play services, not by the app itself, so a blocked app can still receive them. The same goes for files handed to Android's download manager and links opened in your browser.
</details>

<details>
<summary><b>Blocking only works while the firewall runs</b></summary>
<br>
The key icon in your status bar shows it is on. NETLOCK restarts by itself after a reboot, and Always-on VPN makes that even more reliable.
</details>

<details>
<summary><b>Everything else</b></summary>
<br>
Apps that share a system identity are blocked together, existing connections may take a moment to close, and domain blocking is not included. The full list is in <a href="docs/ARCHITECTURE.md#limitations">docs/ARCHITECTURE.md</a> and inside the app under <i>Settings → Privacy</i>.
</details>

<br>

## 🔐 Privacy

<table>
  <tr>
    <td align="center" width="25%">🚫<br><b>No internet permission</b></td>
    <td align="center" width="25%">🙈<br><b>No tracking or ads</b></td>
    <td align="center" width="25%">👤<br><b>No accounts</b></td>
    <td align="center" width="25%">📱<br><b>Data stays on your phone</b></td>
  </tr>
</table>

Read the full [privacy policy](PRIVACY.md).

<br>

## 🛠️ Build from source

You need **JDK 17+** and the Android SDK with **platform android-37.2** and **build-tools 37.0.0**.

```powershell
git clone https://github.com/tamimrijan/NETLOCK.git
cd NETLOCK
.\gradlew.bat testDebugUnitTest lintRelease    # tests and lint
.\gradlew.bat assembleDebug                    # development build
.\gradlew.bat testDebugUnitTest -Pscreenshots  # regenerate the screenshots above
```

Signed release builds use a key that never lives in the repository. See [docs/SIGNING.md](docs/SIGNING.md).

<details>
<summary><b>Tech stack</b></summary>
<br>

| | |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 Expressive |
| Firewall | Android `VpnService`, app-restricted, on-device only |
| Storage | SQLite (framework), SharedPreferences |
| Tests | JUnit, Robolectric, Roborazzi |
| Min / target SDK | 26 (Android 8.0) / 36 (Android 16) |
| APK size | about 1.7 MB |

</details>

<br>

## 👨‍💻 Developer

<table>
  <tr>
    <td>
      <b>Tamim Ahmed Rijan</b><br>
      Design and development<br><br>
      <a href="https://github.com/tamimrijan"><img src="https://img.shields.io/badge/GitHub-tamimrijan-181717?style=flat-square&logo=github&logoColor=white"></a>
      <a href="https://www.instagram.com/tamim_ahmed_rijan/"><img src="https://img.shields.io/badge/Instagram-tamim__ahmed__rijan-E4405F?style=flat-square&logo=instagram&logoColor=white"></a>
    </td>
  </tr>
</table>

If NETLOCK helps you focus, a ⭐ on the repo is the nicest way to say thanks.

<br>

## 📄 License

Released under the [MIT License](LICENSE). © 2026 Tamim Ahmed Rijan
