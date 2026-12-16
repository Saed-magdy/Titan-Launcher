# Titan Launcher — AR Edition

Official **release-only** repository for the AR edition of **Titan Launcher** (Titan Cockpit Launcher), the custom cockpit for Dongfeng Aeolus Shine / Qinggan Android head units.

> **Source code is not published in this repository.** This repository contains release notes and signed APK downloads only.

## Download

Get the latest APK from **[Releases](https://github.com/Saed-magdy/Titan-Launcher/releases/latest)**.

Current version: **v3.2.23** — `Titan_Launcher_AR_v3.2.23.apk`

**Changelog:** see [CHANGELOG.md](CHANGELOG.md) for the full list of changes in this release.

## Editions

| Edition | Repository | UI | Model |
|---|---|---|---|
| **AR** | this repository | English + Arabic | Free |
| **RU** | [Titan-Launcher-RU](https://github.com/Saed-magdy/Titan-Launcher-RU) | English + Russian | Free + Titan PRO |

Both editions share the same package name (`com.dongfeng.shinecockpit`) and are signed with the head-unit platform key.

## Highlights (v3.2.23)

- Encrypted asset vault (ChaCha20 + HMAC-SHA256) with native `libtitancore.so`
- Arabic + English UI with full RTL layout
- 3D vehicle scene, CAN telemetry (speed, gear, fuel), climate, Shine Wave media
- Trip computer, weather (optional), speed and tyre warnings
- Smart 360 camera controls, Smart Lock, widget pages and Main Screen Components
- Offline time protection and a crash watchdog that restores the factory launcher if needed

## Install

1. Download the APK from Releases.
2. Install on the head unit:

   ```
   adb install -r Titan_Launcher_AR_v3.2.23.apk
   ```

   or copy the APK to a USB stick and open it on the car screen.
3. Requirements: Android 8.1+ (API 27), armv7, portrait 960×1080 head unit.

## Titan PRO (RU edition)

Titan PRO is available for the RU edition. Activation is offline: open **Settings → Updates & Backup → Titan PRO Subscription**, copy the Car ID (`TITAN-XXXX-XXXX`), request a `TP1-...` code, then enter it and tap **Activate**.

## Safety

This is an independent project, not affiliated with, endorsed by, or supported by Dongfeng Motor, Qinggan, or any vehicle manufacturer. The launcher can send commands to the car (trunk, windows, sunroof, lights). It is provided **as is, without warranty**; you install and use it at your own risk. Do not operate the screen while driving.

## License

Titan Launcher is free for noncommercial use under the **PolyForm Noncommercial License 1.0.0** — see [LICENSE](LICENSE). Third-party components keep their own terms; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Contact

- Author: Dr. Saed
- Email: saedmagdysms@gmail.com
