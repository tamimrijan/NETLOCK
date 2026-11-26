# NETLOCK architecture

## Choosing an approach

| Option | Works without root? | Per-app? | Wi-Fi + mobile? | Verdict |
|---|---|---|---|---|
| Change another app's network permission | No. Only system/privileged apps can do this | n/a | n/a | Not possible for a normal app |
| `iptables` / `netd` firewall chains | No. Needs root | Yes | Yes | Excluded: root required |
| `NetworkPolicyManager` / restrict background data | No. Hidden or privileged API | Partly | Mobile data only | Excluded |
| **Local `VpnService`, app-restricted** | **Yes** | **Yes** | **Yes** | **Chosen** |
| Local `VpnService` routing *all* apps + userspace TCP/IP forwarding | Yes | Yes | Yes | Rejected: every allowed app would go through NETLOCK, which costs battery, adds latency and a single point of failure, and needs the INTERNET permission |

NETLOCK uses an **app-restricted local VPN that never forwards anything**:

```
Builder()
  .addAddress(10.111.222.1/32, fd00:6e6c:6f63:6b::1/128)   // private, on-device only
  .addRoute(0.0.0.0/0) .addRoute(::/0)                       // capture ALL traffic of member apps
  .addDnsServer(10.111.222.53, fd00:…::53)                   // DNS also lands in the tunnel
  .addAllowedApplication("com.netlock.firewall")             // sentinel, see below
  .addAllowedApplication(<each blocked app>)
  .establish()
```

* Only the listed apps are routed into the VPN. The kernel routes **every** packet they send into the tunnel: IPv4 and IPv6, TCP, UDP, QUIC, ICMP, and DNS to any server, including DoH, DoT and hard-coded resolvers. This happens on any physical network. NETLOCK reads those packets and drops them.
* Apps that aren't listed are outside the VPN. Their traffic never touches NETLOCK.
* The VPN isn't `allowBypass()`, so member apps can't bind sockets to the underlying Wi-Fi or mobile network to get around it.
* **Network switching:** the VPN interface sits above the physical networks. When Android moves from Wi-Fi to mobile data, the blocked apps stay routed into the tunnel, so there's no bypass window for full blocks.
* **Sentinel:** NETLOCK always adds itself to the allowed list. An *empty* allowed list would put **every** app into the VPN and cut off the whole phone. NETLOCK has no `INTERNET` permission, so being in its own tunnel costs nothing.

## Components

```
ui/MainActivity ─► MainViewModel ─► RuleRepository ─► NetlockDatabase (SQLite)
      │                  │                │
      │                  │                └─ snapshot (StateFlow) ───────┐
      │                  └─ FirewallController.status (StateFlow) ◄──┐   │
      └─ VPN consent ─► FirewallController.start()                  │   ▼
                                    │                        NetlockVpnService
                                    └─ startForegroundService ─► ├─ RuleEngine.evaluate(snapshot, now, transport)
                                                                  ├─ Builder.establish()  (rebuild only when the set changes)
NetworkMonitor ── transport (Wi-Fi/mobile/other) ───────────────► ├─ TunnelReader (poll(2), drop, optional RST / DNS NXDOMAIN)
Alarms (schedule boundary, watchdog) ─► AlarmReceiver ──────────► ├─ BlockedTrafficCounter (counts per app; no addresses)
BootReceiver ───────────────────────────────────────────────────► └─ Notifications (status from the live tunnel only)
```

| Package | Responsibility |
|---|---|
| `firewall/RuleEngine` | Pure function: given rules, timers and schedules plus the time and network, returns which apps must be blocked and why. Also computes the next time that answer can change. It's unit-tested, and the UI uses the same function, so the UI and the firewall can't disagree. |
| `firewall/NetlockVpnService` | Owns the tunnel. Applies rules one at a time (serialised), and rebuilds only when the blocked set changes. It brings up the new interface *before* closing the old one, so there's no gap. Publishes `FirewallStatus` with the exact `appliedPackages`. |
| `firewall/TunnelReader` | One thread sleeping in `poll(2)`, so it uses no CPU while blocked apps are idle. A self-pipe wakes it for a clean shutdown. |
| `firewall/Packets` | Minimal IPv4/IPv6 + TCP/UDP header parsing, plus TCP RST and negative-cacheable DNS NXDOMAIN construction with correct checksums (unit-tested). |
| `firewall/BlockedTrafficCounter` | Attributes attempts to apps with `ConnectivityManager.getConnectionOwnerUid` (Android 10+, only available to the active VPN). Keeps counters only. |
| `firewall/NetworkMonitor` | Reports the physical default network, ignoring VPNs. Uses `registerBestMatchingNetworkCallback` on Android 12+. |
| `data/*` | SQLite rules, timers, schedules, counters and events. Writes are persisted before the in-memory snapshot updates. Settings are written with `commit()`. |
| `system/Alarms` | Exact alarm, or inexact without permission, at the next schedule or timer boundary. Also a non-waking 15-minute watchdog. |
| `system/Receivers` | Boot and app-update restart; alarm handling. |

## Reliability

| Situation | Behaviour |
|---|---|
| App closed or swiped away | The VPN service keeps running. Android binds to active VPN services, and NETLOCK also runs as a foreground service with a status notification. |
| Phone restart | `BootReceiver` restarts the firewall if *Start after restart* is on. Always-on VPN (recommended) lets Android do this itself. |
| Process killed by the system | `START_STICKY` restart. The watchdog alarm and opening the app both self-heal. If a background restart isn't allowed, the user gets a "Firewall stopped" notification. |
| Another VPN starts / permission revoked | `onRevoke()`: the state becomes *stopped*, the user is notified, and the switch is turned off. NETLOCK doesn't fight the other VPN. |
| Network change | The VPN persists. Per-network rules are re-evaluated and the tunnel rebuilt if needed. |
| Schedule or timer boundary | An alarm wakes the service, which re-evaluates and rebuilds. Screen-on, time-change and timezone-change broadcasts also trigger a cheap re-check. |
| App installed or uninstalled | Rules for apps that aren't installed are kept but not reported as enforced. On reinstall they're applied again. |
| User turns the firewall off during a rebuild | The tunnel swap is guarded by a lock and re-checks the stop flag, so a tunnel can never be left behind. |

### Battery

* Allowed apps' traffic never enters NETLOCK.
* The tunnel thread blocks in `poll(2)` and doesn't wake up unless a blocked app sends something.
* Fast reject (RST / cacheable NXDOMAIN) stops blocked apps from retrying in the background.
* Statistics are written in batches every 30 seconds. The watchdog alarm doesn't wake the device.
* The UI's 15-second ticker runs only while a screen is visible (`WhileSubscribed`).

## Limitations

1. **Single VPN.** Android allows one active VPN. NETLOCK warns before replacing another VPN and reports when it gets replaced.
2. **Firewall must be running.** When it isn't, nothing is blocked. There can be a short gap after boot. Always-on VPN shortens this.
3. **"Block connections without VPN" (lockdown) is not supported.** With an app-restricted VPN, Android's lockdown mode would block every app that *isn't* in the VPN, which means all allowed apps.
4. **Proxy traffic.** Traffic generated by *other* UIDs on behalf of a blocked app isn't blocked: FCM push through Google Play services, `DownloadManager`, intents that open the browser.
5. **Shared UIDs.** VPN membership is per UID. Apps that share a UID are blocked together. Core system UIDs (< 10000) are not listed and can't be blocked.
6. **Per-network rules.** These depend on Android's default-network callbacks. There can be a sub-second window after a network switch. An app that explicitly requests the non-default network while both are up can use that network.
7. **Existing sockets.** Connections opened *before* an app was added to the VPN may persist until the app closes them.
8. **LAN.** Blocked apps lose local-network access too, because they're fully blocked.
9. **No domain filtering.** This would require routing and forwarding all apps (see "Choosing an approach").
10. **Statistics.** Per-app attribution needs Android 10+. Counts are attempts that reached the firewall, not bytes.
