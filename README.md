# htop for Android

A complete, lightweight, and offline system/process monitor and app killer for Android, inspired by the spirit of the Linux `htop` command. Designed with a clean native Material 3 table interface for visual simplicity and high-performance oversight.

## Features

- **Dual-Mode Architecture**: Automatically switches modes based on device context.
  - **Standard Mode (Default)**: Tracks recently active apps using `UsageStatsManager` and refines running precision using ongoing notifications via `NotificationListenerService`. Recommends a Settings deep link to securely stop background cached tasks.
  - **Root-Enhanced Mode**: Harnesses root access via the Magisk-supported `libsu` library to parse live, accurate per-process CPU% and memory (Resident Set Size) from the system's `/proc` structure (utilizing high-speed `top` iterations), and performs true, guaranteed force-stops.
- **Aesthetic Pairings**: Features a custom "Cosmic Slate" terminal-like dark canvas themed with terminal green metrics, cyan memory columns, and a monospace layout.
- **Dynamic Sorting**: Tap column headers (**APP**, **MEM**, **CPU%**) to toggle sort directions with clear retro sort glyphs (`▲` and `▼`).
- **One UI Ergonomics**: Designed for smooth, single-handed, bottom-weighted primary interactions.
- **Home Screen Widget**: A responsive, 2x2 to 4x2 home screen widget showing top active applications and system status.
- **Completely Offline**: Zero network permissions declared; full privacy guaranteed.

---

## Technical Specifications

### Target Environment
- **Minimum SDK**: Android 9.0 (API level 28)
- **Target SDK**: Android 14+ (API level 34+)
- **Tested UI**: Samsung One UI 1.x (ideal match for older, low-resource hardware)

### Required Permissions & Access

| Permission | Type | Purpose |
|---|---|---|
| `android.permission.PACKAGE_USAGE_STATS` | Special Access | Enables Standard Mode to proxy "what's running" over rolling 90-minute windows. |
| `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` | Special Access | Enables the Notification Service to scan ongoing background service tokens. |
| `android.permission.KILL_BACKGROUND_PROCESSES` | Normal | Allows Standard Mode to perform best-effort background cached app termination. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Normal | Retains home screen widget updates through device restarts. |

---

## Installation & Setup

### Sideloading on Samsung One UI / Android 9
To install htop as a sideloaded APK:
1. Download the latest `release.apk` from the GitHub Releases tab.
2. Tap the downloaded file. If prompted, select **Settings** on the pop-up.
3. Toggle on **Allow from this source** (enables *Install Unknown Apps* for your browser or file manager).
4. Return to the prompt and tap **Install**.

### Setting Up Standard Mode
1. Upon first launching htop, you will be shown the **Usage Permission Required** screen.
2. Tap **Grant Usage Access**; you will be deep-linked directly into system settings. Select **htop** and toggle **Allow usage tracking** ON.
3. (Recommended) Tap **Enable Notification Listener** to link active background notification hooks.

### Setting Up Root-Enhanced Mode
1. Ensure your device is rooted (e.g., via Magisk).
2. Open htop. It will automatically probe for root access.
3. When the Magisk Superuser Request prompt appears, tap **Grant**.
4. htop will display a green `Root Mode` badge in the top bar, immediately populating live CPU % and Memory (MB) columns.

---

## CI/CD Releases with GitHub Actions

The repository includes an automated release pipeline located in `.github/workflows/release.yml`. When you push a tag matching `v*.*.*`, it compiles, minifies, signs, and attaches the release-ready APK directly to a fresh GitHub Release.

### Keystore One-Time Setup
To configure release signing in your GitHub repository:
1. Generate a secure signing key locally:
   ```bash
   keytool -genkeypair -v -keystore release.keystore -alias htop -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Base64 encode the output keystore:
   ```bash
   base64 -w0 release.keystore > keystore_base64.txt
   ```
3. Copy the string in `keystore_base64.txt` and add it as a Repository Secret in GitHub named `KEYSTORE_BASE64`.
4. Add the following matching parameters to your repository secrets:
   - `KEYSTORE_PASSWORD`: The password set during key creation.
   - `KEY_ALIAS`: `htop`
   - `KEY_PASSWORD`: The alias password set during key creation.

---

## Build Instructions (Local)

1. Clone the repository:
   ```bash
   git clone https://github.com/yourusername/htop-android.git
   cd htop-android
   ```
2. Set your environment parameters:
   Copy `.env.example` to `.env` in the root folder.
3. Build the debug APK using Gradle:
   ```bash
   ./gradlew assembleDebug
   ```
4. Install the debug build directly onto your device:
   ```bash
   ./gradlew installDebug
   ```

---

## License

This project is licensed under the MIT License - see below:

```text
MIT License

Copyright (c) 2026 htop Android Team

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
