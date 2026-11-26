# NETLOCK Privacy Policy

*Effective 26 November 2026 · applies to NETLOCK 1.0.0 and later*

## Summary

NETLOCK runs entirely on your device. It has **no servers, no accounts, no analytics, no advertising and no tracking**. It doesn't request Android's `INTERNET` permission, so it can't send data anywhere.

## Why NETLOCK uses the VPN permission

Android doesn't allow regular apps to switch off another app's Wi-Fi or mobile data. The only supported way to block other apps is a VPN (`VpnService`). NETLOCK creates a **local** VPN on your device and adds only the apps you choose to block. Their network traffic arrives in NETLOCK and is **dropped**. If "reject instantly" is on, NETLOCK answers it with a "connection refused" or "no such domain" packet. This traffic is never forwarded, logged, stored or transmitted. Apps you haven't blocked aren't part of the VPN, and NETLOCK never sees their traffic.

## Data stored on your device

| Data | Purpose | Retention |
|---|---|---|
| Blocking rules, timers, schedules | Run the firewall | Until you change or delete them, or uninstall |
| Settings | Your preferences | Until uninstall |
| Daily blocked-attempt **counts** per app | Activity screen | 7 days. You can clear them any time or switch them off |
| Firewall event log (for example "Firewall started", "Schedule ended") | Activity screen | 7 days |

NETLOCK **never** records websites, hostnames, IP addresses, packet contents, messages, passwords or browsing history.

## Permissions

| Permission | Why |
|---|---|
| VPN (system consent dialog) | Block selected apps (see above) |
| Query all packages | List every installed app that can use the internet |
| Usage access (*optional*, granted in Android settings) | Sort apps by recent use. Stays on the device |
| Notifications | Firewall status and stop alerts |
| Foreground service | Keep the firewall running reliably |
| Alarms & reminders (*optional*) | Start and end schedules on time |
| Run at startup | Restart the firewall after a reboot, if enabled |
| Network state | Detect Wi-Fi vs mobile data |

## Sharing and backups

No data is shared with anyone. NETLOCK opts out of Android cloud backup and device-to-device transfer. Uninstalling NETLOCK deletes all of its data.

## Children

NETLOCK collects no personal information from anyone, including children.

## Changes

Changes to this policy will be published in this file in the project repository, together with the release that introduces them.

## Contact

Open an issue in the project's GitHub repository.
