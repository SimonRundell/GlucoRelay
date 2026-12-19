# GlucoRelay

An Android app that reads live glucose readings from **CamAPS FX** (the closed-loop
insulin-dosing app) and relays them to a REST endpoint you control, on a configurable
1–5 minute cadence.

It does this entirely by listening to CamAPS FX's own system notification — no root,
no screenshots, no OCR, and no interaction with CamAPS FX's UI. CamAPS FX keeps running
exactly as it normally does; GlucoRelay only ever reads.

Full design rationale, the data-source evaluation, and the build order this was
implemented against live in **[docs/DESIGN.md](docs/DESIGN.md)**. This README covers
building, running, and using the app day to day.

## Why a notification listener, not root or OCR

- CamAPS FX refuses to run on a rooted device, and this phone runs real closed-loop
  insulin dosing — rooting it to read its database directly was never on the table.
- CamAPS FX already posts glucose, trend, and status in a system notification
  (enable via *Settings → Apps → CamAPS FX → Notifications → "My diabetes info"*).
  An `android.service.notification.NotificationListenerService` can read this
  directly, in real time, with no screen capture and no need to bring CamAPS FX to
  the foreground.
- See [docs/DESIGN.md §3](docs/DESIGN.md#3-data-source-evaluation) for the full
  comparison against the alternatives that were considered and rejected.

## Status

Implemented and verified on a real Pixel 10 Pro Fold running Android 17 (API 37)
against a real CamAPS FX install:

- [x] NotificationListenerService capturing and parsing real CamAPS FX notifications
      (package `com.camdiab.fx_alert.mmoll`, custom RemoteViews layout)
- [x] Local Room database: append-only `readings` debug trail (capped at 500 rows)
      plus a durable `upload_queue`
- [x] Settings screen: endpoint URL + post interval (DataStore), API key
      (EncryptedSharedPreferences, AES-256 — never plain SharedPreferences)
- [x] Post-interval throttle (1–5 min, configurable) deciding which readings get
      queued for upload vs. logged locally only
- [x] WorkManager upload pipeline with network constraints, exponential backoff, and
      correct 2xx/4xx/5xx/429 handling, verified against both a public test endpoint
      and a real (if placeholder) URL
- [x] Diagnostics on the Status screen: last reading, queue depth (pending/failed),
      last-synced time
- [x] A built-in "send test reading" diagnostic action (Settings screen) that pushes
      one clearly-fake value to a scratch endpoint without ever touching your real
      configured endpoint — useful for checking connectivity without waiting for a
      real CamAPS update

Not yet done (see [docs/DESIGN.md §11](docs/DESIGN.md#11-build-order-for-the-coding-agent)
for the full build order this followed):

- A multi-hour soak test across screen-off/Doze periods
- Screenshot+OCR fallback (deliberately deferred — see
  [docs/DESIGN.md §9](docs/DESIGN.md#9-extension-point-for-ocr-fallback-not-built-now))
- The actual backend/REST API this relays to — that's a separate project. Point
  Settings → Endpoint URL at it once it exists.

## Requirements

- Android Studio with the Android SDK platform matching your device's Android
  version (developed and tested against API 37 / Android 17, platform revision
  37.2 — see `compileSdk`/`compileSdkMinor` in [app/build.gradle.kts](app/build.gradle.kts))
- JDK 17+ (Android Studio's bundled JBR works fine; this project was built using it)
- A phone running CamAPS FX, with its glucose notification enabled
  (*Settings → Apps → CamAPS FX → Notifications → "My diabetes info"*)
- Internet access for Gradle's first sync (it resolves the AGP/Kotlin/library
  versions declared in [gradle/libs.versions.toml](gradle/libs.versions.toml))

`minSdk`/`targetSdk` are pinned to your actual device's Android version rather than
a broad compatibility range — this is a personal, single-device app, not something
built for the Play Store or a fleet of devices.

## Building and running

### From Android Studio

Open the `GlucoRelay` folder as a project. Android Studio will pick up
`gradle/wrapper/gradle-wrapper.properties` automatically and prompt to download
Gradle 9.9.4 if it isn't cached yet. Run the `app` configuration against a connected
device or emulator.

### From the command line

```bash
# Windows
.\gradlew.bat :app:assembleDebug

# then install to a connected/adb-authorised device
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

`local.properties` holds the machine-specific `sdk.dir` path and is gitignored —
if you're setting this up on a different machine, Android Studio will regenerate
it automatically on first open, or create it manually pointing at your SDK install.

## First-run device setup

The Setup screen (shown on first launch) walks through this, but in short:

1. **Grant notification access** — this is a special-access permission, not a
   runtime dialog, so the app sends you to the system settings page for it
   (`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`). Find GlucoRelay in the list
   and enable it.
2. **Ignore battery optimisation** — recommended so OEM battery management is less
   likely to kill the listener. The app can prompt for this directly.
3. Move on to the Status screen and confirm a reading appears next time CamAPS FX
   posts an update (every ~1–5 minutes depending on your CGM's own cadence — see
   the cadence note in [docs/DESIGN.md §4.4](docs/DESIGN.md#44-post-interval-throttle-the-1-5-minute-setting)).

If readings never appear, check Logcat for the `CamApsListener` tag — it logs the
raw parsed value on every notification, and a warning if parsing fails (which would
mean CamAPS FX changed its notification layout; see
[docs/DESIGN.md §10](docs/DESIGN.md#10-risks--open-questions-to-flag-to-the-coding-agent)).

## Configuring where readings go

Settings screen fields:

| Field | Purpose | Stored in |
|---|---|---|
| Endpoint URL | Full URL readings are POSTed to (not just a host — the complete path) | DataStore (Preferences) |
| API key | Sent as `Authorization: Bearer <key>` if set | EncryptedSharedPreferences (AES-256) |
| Post interval | 1–5 minutes; see the cadence note above for what this actually controls | DataStore (Preferences) |

The payload shape POSTed to your endpoint is documented in
[docs/DESIGN.md §7](docs/DESIGN.md#7-rest-contract-sketch-for-the-backend-project-to-adapt) —
snake_case JSON fields (`device_id`, `captured_at`, `value`, `unit`, `trend`,
`source`, `client_reading_id`), designed so a separate backend project can adopt it
without needing to read this app's source.

**"Send test reading (diagnostic)"** on the Settings screen inserts one clearly-fake
value and pushes only that to a scratch test endpoint, entirely independent of your
real configured Endpoint URL — use it to sanity-check connectivity to a new backend
without needing a live CamAPS FX reading or risking real data going anywhere
unexpected.

## Project structure

```
app/src/main/java/uk/org/rundell/glucorelay/
├── notification/   CamApsNotificationListener + CamApsNotificationParser
├── data/            Room entities, DAOs, database (readings + upload_queue)
├── network/         Retrofit service/client, REST payload model
├── worker/           UploadWorker (WorkManager upload pipeline)
├── settings/        AppSettings (DataStore + EncryptedSharedPreferences)
├── service/          RelayForegroundService (keep-alive, not yet implemented)
├── receiver/        BootReceiver (restart after reboot, not yet implemented)
└── ui/               Compose screens (Setup, Status, Settings) + nav + theme
```

## Safety and privacy notes

- **Not a certified medical device integration.** This is an observational logging
  relay only. It must never be relied on for dosing decisions or alarms — CamAPS
  FX's own alarms remain the only safety-critical path.
- No root, ever, and no interaction with CamAPS FX's UI — see
  [docs/DESIGN.md §2](docs/DESIGN.md#2-non-negotiable-constraint-do-not-touch-camaps-fx-s-integrity).
- The API key is stored encrypted (AES-256 via `EncryptedSharedPreferences`), never
  in plain text.
- The only place glucose data is sent is the Endpoint URL you explicitly configure
  in Settings. There is no analytics, telemetry, or third-party data sharing built
  into this app.
- The local `readings` table is a capped (500-row) debug trail for diagnosing
  parsing issues, not a long-term health record — don't rely on it as your source
  of truth for historical data.

## Licence

Released under **Creative Commons Attribution-NonCommercial-ShareAlike 4.0
International (CC BY-NC-SA 4.0)**: you may share and adapt this code with
attribution, for non-commercial purposes only, and any adaptation must be shared
under the same licence. Full legal terms:
https://creativecommons.org/licenses/by-nc-sa/4.0/
