# BYPASS

A new Android app combining SMS, web browsing and local media playback.

## Foundation
- Kotlin and Jetpack Compose
- Application ID: `com.bypass.browser`
- First-run local name setup; no account or authentication
- Initial SMS role declarations and SMS/MMS delivery receiver entry points
- Embedded Android WebView
- GitHub Actions debug APK workflow

## Build
Open **Actions → Build BYPASS Android APK** or push to `main`. The workflow builds with JDK 17 and Gradle 8.9.

## Current status
This is the initial app foundation, not yet a complete SMS client. Persistent SMS/MMS conversations, sending, contacts and notifications remain to be implemented. Browser desktop mode, tabs, bookmarks, downloads and actual media playback controls are also planned for subsequent milestones.

The display name is stored locally using Android SharedPreferences. No sign-in or remote account is used.
