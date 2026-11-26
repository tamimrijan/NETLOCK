# Changelog

All notable changes to NETLOCK are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/), and versions follow [Semantic Versioning](https://semver.org/).

## [1.0.0] (2026-11-26)

First public release.

### Added
- **Per-app firewall.** Block any app's internet access on Wi-Fi and mobile data with one switch. Uses an on-device VPN that only contains blocked apps and never forwards traffic.
- Blocking covers IPv4 and IPv6, TCP, UDP/QUIC and DNS to any resolver, and stays in place when you switch networks.
- **Fast reject.** Blocked connections get an immediate "refused" (TCP reset / cacheable DNS "no such domain"), so blocked apps don't retry in the background.
- **Dashboard** with a large firewall control, live status (PROTECTION ACTIVE / FIREWALL DISABLED / STOPPED), blocked-now count, protected apps, attempts stopped today, the current network type, currently and recently blocked apps, and frequently used apps (optional usage access).
- **Apps screen** with search, All/Allowed/Blocked filters, sorting (name, recently used, recently changed), system-app toggle, multi-select bulk block/allow with protection for essential components, and a per-app detail sheet.
- **Timers:** block for 30 minutes, 1 hour, until tomorrow, or indefinitely. Access is restored automatically.
- **Schedules:** recurring day/time windows, including overnight windows. They survive daylight-saving changes and can be edited, paused and deleted.
- **Optional Wi-Fi-only / mobile-only rules**, with their limits explained in the app.
- **Activity screen:** 7-day chart, most-blocked apps and firewall event log. Stores counts only, kept for 7 days.
- **Reliability:** foreground service with an accurate status notification, restart after reboot, Always-on VPN support, watchdog, unexpected-stop alerts, honest "stopped" states, and VPN-conflict detection and warning.
- **Material 3 Expressive UI** in the same design language as Otter: teal/slate palette, coral for blocked states, floating pill navigation, segmented lists, expressive shapes, light/dark/system themes, optional wallpaper colours, shape-morphing firewall control.
- **Settings in tabs** (Firewall, Theme, Alerts, Privacy, About); About holds developer details (GitHub, Instagram), acknowledgements and licence.
- Blocked DNS lookups are answered with a cacheable NXDOMAIN, which cut blocked-app DNS retries roughly fourfold in testing.
- In-app privacy policy and a "What NETLOCK can and can't block" page.

### Security and privacy
- No `INTERNET` permission, no analytics, no ads, no accounts.
- Excluded from cloud backup and device transfer.
- Release builds are R8-optimised and obfuscated, not debuggable, and signed with APK Signature Scheme v2 + v3.

### Known limitations
- Android allows only one VPN at a time.
- Traffic sent on an app's behalf by other components isn't blocked (for example push notifications through Google Play services, or the Download Manager).
- Domain blocking isn't included.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#limitations) for the full list.
