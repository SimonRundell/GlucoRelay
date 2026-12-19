# CLAUDE.md

Project: GlucoRelay — Android app that relays CamAPS FX glucose readings to a REST backend.

Full design: [docs/DESIGN.md](docs/DESIGN.md) — read this before writing any code.

## Non-negotiable
- No root, ever. CamAPS FX refuses to run on a rooted device and this phone runs the user's actual closed-loop insulin dosing. Never suggest or implement a root-based data path.
- Never interact with CamAPS FX's UI (no taps, no forced foregrounding). Read-only via NotificationListenerService.
- Not a certified medical device integration — observational logging only, never a dosing or alarm path.

## Stack
- Kotlin + Jetpack Compose + Material3. Not cross-platform, not Java.
- Room, WorkManager, Retrofit + kotlinx.serialization, DataStore + androidx.security-crypto.
- compileSdk/minSdk/targetSdk = 37 (compileSdkMinor = 2), matching the Pixel Fold's Android 17.
- AGP 9.5.3 with built-in Kotlin (no `org.jetbrains.kotlin.android` plugin - see https://developer.android.com/build/migrate-to-built-in-kotlin). Kotlin 2.5.0, Gradle 9.9.4.

## Status
Scaffold complete and build-verified (2026-12-19): `gradlew.bat :app:assembleDebug` succeeds. Package skeleton exists under app/src/main/java/uk/org/rundell/glucorelay/ (notification, data, network, worker, settings, service, receiver, ui) with TODO-marked stubs matching docs/DESIGN.md. Nothing is implemented yet beyond the skeleton - next step is build order item 2 in docs/DESIGN.md §11 (confirm real on-device CamAPS FX notification content via logging before writing the parser). Backend REST API is a separate project, not started.
