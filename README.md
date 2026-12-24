# Mereview

![Mereview logo](mereview-logo.jpg)

**Mereview** is an Android-based in-car experience project built around an Android Auto-compatible projection stack and a custom car interface. It is being developed to bring selected phone apps and car-focused features to a vehicle head unit, with a focus on flexible app hosting and multi-window use.

> [!WARNING]
> **Mereview is under active development.** Features and device compatibility are still being tested. Do not rely on an unverified build while driving. Configure and test the app while parked, and follow local laws and the vehicle manufacturer's safety guidance.

## Project status

Mereview is an independent continuation and substantial modification of the open-source [AARE project](https://github.com/prototux/AARE). The current development branch adds and changes functionality beyond the upstream project. This repository is not affiliated with Google, Android, Android Auto, or any vehicle/head-unit manufacturer.

The project is currently being tested on real Android phones and aftermarket head units. A successful CI build confirms compilation and automated tests only; it does not guarantee that a feature works on every phone or car.

## Current development focus

- A custom Mereview car interface and dashboard.
- Hosting selected Android apps on a car display through a privileged Virtual Display.
- Root-first access with Shizuku as a fallback where supported.
- A standard mode for features that do not require privileged access.
- Split Screen layouts with multiple hosted app sessions.
- Mereview Browser and a Mereview Maps web prototype based on OpenStreetMap.
- A native Split Screen path for Mereview-built apps, plus hosted Android apps when Root/Shizuku is available.
- Voice typing and per-app audio controls (device and Android-version dependent).

Some of these features are still experimental. In particular, hosted external apps and privileged multi-display features require compatible device permissions. Standard mode cannot host arbitrary external Android apps through the privileged Virtual Display route. The built-in Browser and the initial OpenStreetMap-based Mereview Maps prototype are native WebView experiences; Maps still needs real-head-unit validation and does not yet provide Google Maps-equivalent turn-by-turn voice navigation.

## Access modes and limitations

| Device capability | Intended behavior |
|---|---|
| Root available | Use the Root helper for supported privileged features |
| No Root, Shizuku available and supported | Use the Shizuku helper for supported privileged features |
| Neither Root nor usable Shizuku | Use standard, non-privileged features; arbitrary external-app Virtual Displays are unavailable |

Shizuku support depends on Android version and Shizuku service availability. The app must verify that the helper actually works; a connected service alone is not proof that a feature is available.

## Split Screen

Mereview is developing multi-window layouts that host each selected app in its own Virtual Display session. The available layouts and app compatibility depend on the device, Android version, and access mode. At present, privileged access is required for hosting arbitrary installed Android apps. A non-privileged alternative is under investigation and should not be considered available until documented in a tested release.

## Navigation and Maps

Mereview can display supported navigation experiences through its hosted-app and car-app paths. Dashboard behavior depends on the selected navigation app and its integration. The first Mereview Maps prototype is a WebView that opens OpenStreetMap and allows the website to request location only when Android location permission is granted. It is intended as a basic web-map experience in Standard mode, not yet a full turn-by-turn navigation replacement.

## Installation and builds

This repository contains the Mereview source code. Download installable Mereview APK releases from the [MereviewApp Releases page](https://github.com/virgo-nakjew/MereviewApp/releases). Check the release notes and version before installing; do not assume that an older release contains later changes.

For local development:

1. Install Android Studio or the Android SDK and JDK 25.
2. Clone this repository:
   ```sh
   git clone https://github.com/yhs34502/Mereview-WebApp.git
   cd Mereview-WebApp
   ```
3. Build and run the automated tests:
   ```sh
   ./gradlew --no-daemon :aap:test :app:testDebugUnitTest :headunit:test :app:assembleDebug :headunit:installDist
   ```
4. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

A debug build is signed with the local debug key. It may not update an APK signed with a different release key; Android may require uninstalling the previous build first.

## Reporting issues

When reporting a problem, include:

- Mereview version or Git commit SHA.
- Phone model and Android version.
- Whether Root, Shizuku, or standard mode is being used.
- Head-unit model and connection type, if relevant.
- Exact steps to reproduce and what you expected to happen.
- Relevant logs, with private information such as location and account details removed.

Use the GitHub issue templates for bug reports and car/head-unit compatibility reports.

## Credits and license

Mereview is based on and continues development of [AARE by prototux](https://github.com/prototux/AARE). The upstream project and its contributors retain their original copyright and attribution. This repository preserves the applicable upstream notices and license requirements; Mereview-specific changes are maintained in this repository.

This project is distributed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for the full license text. Any redistribution or modification must comply with that license and retain required notices.

Mereview is an independent project. Android and Android Auto are trademarks of Google LLC; their mention does not imply endorsement.
