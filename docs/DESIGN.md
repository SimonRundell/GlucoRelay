# GlucoRelay — Android Design Document

## 1. Goal

A small Android app, running permanently on the Pixel Fold that also runs CamAPS FX, that:

1. Captures each new glucose reading CamAPS FX produces.
2. Relays it to a REST endpoint (built separately) at a user-configurable cadence of 1–5 minutes.
3. Does this without interfering with CamAPS FX's closed-loop insulin dosing in any way.

This document covers only the Android client. The backend (REST API + database) is a separate, later piece of work; this doc sketches a payload contract so the two can be built independently without drifting.

## 2. Non-negotiable constraint: do not touch CamAPS FX's integrity

CamAPS FX is actively controlling insulin delivery on this phone. Two things follow directly from that:

- **No root.** CamAPS FX explicitly refuses to run on a rooted device (it checks for root at startup and will not operate). Rooting this phone to read its SQLite database directly would break your actual insulin loop, not just this side project. Root access to CamAPS FX's private app storage is off the table for that reason alone, independent of whether Android's sandboxing would even allow it (it doesn't, without root).
- **No interaction with the CamAPS FX UI.** GlucoRelay must never tap, inject input into, or force CamAPS FX to the foreground. It only ever *listens*.

## 3. Data source evaluation

| Option | Verdict | Why |
|---|---|---|
| Direct SQLite DB read | ❌ Rejected | Requires root; CamAPS FX refuses to run rooted. Would compromise the insulin loop. |
| Official API / content provider | ❌ Doesn't exist | CamAPS FX (CamDiab) exposes no local API or content provider for third-party apps. |
| Glooko cloud export | ⚠️ Possible backup, not primary | CamAPS FX can auto-upload to Glooko if linked to a clinic "Pro-Connect" account. But it's cloud-roundtrip (extra latency, extra account dependency, requires clinic linkage you may not have set up for this purpose) and not designed for 1–5 minute personal polling. Worth knowing about as a fallback source if the phone-local pipeline ever goes dark for an extended period, but not worth building against now. |
| Accessibility Service (read on-screen UI) | ❌ Rejected | Would require forcing CamAPS FX into the foreground every cycle — intrusive, and unnecessary once the notification route is confirmed to work. |
| Screenshot + OCR (MediaProjection + ML Kit) | 🔁 Deferred (fallback, not built now) | Works, but fragile (breaks on any CamAPS FX UI/layout update), and needs a screen-capture consent + either CamAPS FX on-screen or split-screen on the Fold. Per your call, **not built in this pass** — see §9 for the extension point if it's ever needed. |
| **Notification Listener** | ✅ **Chosen** | CamAPS FX posts a live system notification with glucose + trend ("My diabetes info", enabled in Android Settings → Apps → CamAPS FX → Notifications). Two independent open-source projects already parse this successfully: [rPrisk/CamAPS-Glucose-Widget](https://github.com/rPrisk/CamAPS-Glucose-Widget) and the CamAPS FX integration discussed in [pachi81/GlucoDataHandler#374](https://github.com/pachi81/GlucoDataHandler/issues/374). No root, no screen capture, no foregrounding CamAPS FX. Purely event-driven and low battery impact. |

**Decision: NotificationListenerService is the sole data source for this build.**

### What we know about the notification (from prior art)

- CamAPS FX's notification-posting package observed in the wild for the mg/dL build is `com.camdiab.fx_alert.mgdl`. Your build is mmol/L, so the package suffix will differ (unconfirmed exact string — don't hardcode it, see §4.1).
- The notification uses a **custom RemoteViews layout**, not plain title/text. Known child TextViews include the app name, auto-mode status/label, the unit string, and the glucose value as a bare number.
- Trend arrow availability is inconsistent across CamAPS FX versions/regions: sometimes present as a text glyph, sometimes rendered as an image glyph (unreadable as text), sometimes absent entirely. **Treat trend as optional, never required.**
- No reliable sensor timestamp is embedded in the notification — stamp readings with phone-local receipt time instead.

## 4. Architecture

```
CamAPS FX posts/updates notification
            │
            ▼
  NotificationListenerService   (CamApsNotificationListener)
            │  onNotificationPosted()
            ▼
     Notification Parser         → extracts {value, unit, trend?}
            │
            ▼
   Room DB: readings + upload queue   (durable local buffer)
            │
            ▼
   Post-interval throttle (1–5 min, user-configurable)
            │
            ▼
   Upload Worker (WorkManager, network-constrained, retry/backoff)
            │
            ▼
        REST endpoint  (separate project)
```

### 4.1 NotificationListenerService

- Register the listener for **all packages**, and filter in code with `statusBarNotification.packageName.startsWith("com.camdiab")` rather than hardcoding an exact package string — the mmol/L build's suffix is unconfirmed, and this is more robust if CamDiab ever renames it.
- Manifest:
  ```xml
  <service
      android:name=".notification.CamApsNotificationListener"
      android:label="GlucoRelay Listener"
      android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
      android:exported="false">
      <intent-filter>
          <action android:name="android.service.notification.NotificationListenerService" />
      </intent-filter>
  </service>
  ```
- Notification access is a **special access grant**, not a runtime permission dialog — the app must send the user to `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` with a clear setup-screen prompt ("Grant GlucoRelay notification access").

### 4.2 Parsing strategy

Try in this order, on every `onNotificationPosted`:

1. **Extras first** (cheap, often enough): read `Notification.extras` — `EXTRA_TITLE`, `EXTRA_TEXT`, `EXTRA_BIG_TEXT`, `EXTRA_SUB_TEXT`, `EXTRA_TEXT_LINES`. Concatenate whatever is non-empty.
2. **RemoteViews walk if extras are empty/unhelpful** (this is the case CamAPS FX hits, per prior art): take `notification.bigContentView` (fall back to `notification.contentView`), `apply()` it into an off-screen `FrameLayout` the service owns, then walk the resulting `ViewGroup` recursively collecting every `TextView.text.toString()`. This uses only public `RemoteViews` API — no reflection into private fields, which keeps it from breaking silently across Android versions (reflection on `RemoteViews.mActions` is what some community tools do, but it's needlessly fragile when `apply()` + view-tree-walk achieves the same result through supported API).
3. From the collected strings, extract:
   - **Value**: first string matching `^\d{1,2}(\.\d)?$` (mmol/L readings are always 1–2 digits, optionally one decimal place).
   - **Unit**: a string containing `mmol/L` (confirms we're reading the right notification and guards against a false match from an unrelated string).
   - **Trend** (optional): a string that is exactly one of the known arrow glyphs (`↑ ↗ → ↘ ↓ ⇈ ⇊`), else `null`.
4. If no value can be extracted, log the raw collected strings to the diagnostics screen (see §6) and discard — **never post garbage to the backend.**

### 4.3 Local persistence (Room)

Two tables:

- `readings`: `id, capturedAtUtc, value, unit, trend, rawText` — append-only local history, mainly for diagnostics (no graphing UI was requested, so this is just a debug trail — reasonable to cap at e.g. the last 500 rows).
- `upload_queue`: `id, readingId, status(PENDING|SENT|FAILED), attempts, lastError` — durable queue so a network blip never silently drops a reading.

### 4.4 Post-interval throttle (the "1–5 minute" setting)

Important distinction to keep straight: **the sensor's own update cadence is not something this app controls** — a Dexcom transmitter updates roughly every 5 minutes, Libre sensors roughly every 1 minute, and CamAPS FX's notification simply refreshes whenever the sensor hands it a new value. GlucoRelay reacts to that event-driven stream; it does not poll CamAPS FX at all.

What *is* configurable is how often the **latest known reading gets pushed to the backend**:

- Keep `lastPostedAtUtc` in settings/state.
- On every successfully parsed reading, if `now - lastPostedAtUtc >= configuredIntervalMinutes`, enqueue that reading for upload and update `lastPostedAtUtc`.
- Otherwise just update the in-memory "latest reading" shown on the diagnostics screen, without uploading.
- This means the *effective* post cadence is `max(configuredInterval, sensor's own update interval)` — e.g. setting 1 minute with a Dexcom sensor will in practice post every ~5 minutes, because that's as often as new values exist. Worth saying plainly in the app's settings screen copy so it isn't a surprise.

### 4.5 Upload pipeline

- `WorkManager` one-time expedited work per queued reading, with a network connectivity constraint and exponential backoff.
- Treat HTTP 2xx as success → mark `SENT`. Treat 4xx (except 429) as non-retryable → mark `FAILED`, surface in diagnostics (likely a config/auth problem, retrying won't help). Treat 5xx/429/timeouts as retryable → leave `PENDING`, let WorkManager's backoff retry.
- Retrofit + `kotlinx.serialization` for the HTTP client; bearer token read from secure storage (see §4.7).

### 4.6 Keeping the listener alive

`NotificationListenerService` itself is bound by the system once access is granted and is generally well-behaved on stock Pixel, but to maximise reliability:

- Request battery-optimisation exemption during setup (`Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), with a one-line explanation of why.
- Run a small companion foreground service (type `dataSync` on Android 14+) that shows a persistent low-priority status notification: *"GlucoRelay — last reading 6.8 mmol/L at 14:32, synced"*. This gives you a glance-able confirmation it's alive, and foreground services are far less likely to be killed than a bare listener.
- `BroadcastReceiver` on `BOOT_COMPLETED` to restart the companion foreground service after a phone restart (the notification listener binding itself is restored automatically by the system once access was previously granted).
- Diagnostics screen shows: last notification seen (timestamp + raw parsed text), last successful upload, current queue depth, and a "no signal" warning if nothing has been seen for over ~10 minutes (CamAPS FX has stopped notifying, or access has been revoked).

### 4.7 Settings & secure storage

- Jetpack `DataStore` (Preferences) for: REST endpoint URL, post interval (1–5 min, slider or stepper), units display.
- `androidx.security-crypto` `EncryptedSharedPreferences` (or DataStore wrapped with the same) for the bearer token/API key — never plain `SharedPreferences` for the credential.

## 5. Permissions

| Permission | Why |
|---|---|
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Core data source, user-granted via special access settings. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Keep-alive status service (Android 14+ requires a declared type). |
| `POST_NOTIFICATIONS` | Required on Android 13+ to show the app's own status notification. |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Upload pipeline + connectivity constraint for WorkManager. |
| `RECEIVE_BOOT_COMPLETED` | Restart the companion foreground service after reboot. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Reliability prompt during setup. |

## 6. App screens (minimal, per your scope choice)

1. **Setup** (first run only): explain what the app does, button to grant notification access, button to request battery-optimisation exemption, enter endpoint URL + API key.
2. **Status / Diagnostics** (home screen): last reading (value, unit, trend, age), last successful upload time, queue depth, "no signal" banner if stale, link back into Settings.
3. **Settings**: endpoint URL, API key, post interval (1–5 min), re-grant notification access if revoked.

No local history/graphing UI — that's explicitly left to the backend dashboard being built separately. The `readings` table exists purely as a debug trail, not a feature surface.

## 7. REST contract (sketch, for the backend project to adapt)

```
POST /api/glucose-readings
Authorization: Bearer <token>
Content-Type: application/json

{
  "device_id": "pixel-fold-10-<install-uuid>",
  "captured_at": "2026-12-19T14:32:00Z",   // ISO 8601 UTC, phone-local receipt time
  "value": 6.8,
  "unit": "mmol/L",
  "trend": "rising" | "falling" | "steady" | "rising_rapidly" | "falling_rapidly" | null,
  "source": "notification_listener",
  "client_reading_id": "<uuid>"             // for backend idempotency on retried uploads
}
```

- Suggest the backend treat `(device_id, client_reading_id)` as an idempotency key, since WorkManager retries can resend a reading that actually succeeded but whose response was lost to a network blip.
- Expected responses: `201` on success (optionally echoing a server-side id), `401` for a bad/expired token, `4xx` otherwise non-retryable, `5xx`/timeout retryable.

## 8. Tech stack

- **Kotlin**, not Java — this is a deliberate departure from your usual JS/PHP stack preference, because the core mechanism (`NotificationListenerService`, `RemoteViews` inflation, Room, WorkManager) is native-Android-only; there's no meaningful benefit to a cross-platform wrapper here.
- Jetpack Compose + Material3 for the three screens (less boilerplate than XML layouts for something this small).
- Room (local persistence), WorkManager (reliable retry upload), Retrofit + kotlinx.serialization (HTTP), DataStore + androidx.security-crypto (settings/secrets).
- `minSdk`/`targetSdk`: set both to match this phone's actual installed Android version — this is a single-device personal app, no need to support older OS versions.

## 9. Extension point for OCR fallback (not built now)

If the notification route ever breaks (CamAPS FX update changes the RemoteViews layout, or notification access gets revoked and keeps getting revoked), the natural fallback is `MediaProjection` capture + on-device ML Kit Text Recognition, cropped to the known glucose readout region. The Fold's multi-window capability is actually a good fit for this if it's ever needed: CamAPS FX pinned in one pane, GlucoRelay in the other, so capture never requires switching foreground apps. Keep the `Parser` interface (§4.2) abstracted behind a small interface (`fun parse(input): Reading?`) so an OCR-backed implementation could be swapped in later without touching the persistence/upload pipeline. Not scoping further than this hook point per your call to defer it.

## 10. Risks / open questions to flag to the coding agent

- Exact mmol/L package suffix is unconfirmed — the listener filters by `startsWith("com.camdiab")`, not an exact match, specifically to absorb this.
- CamAPS FX software updates can silently change the RemoteViews structure. The diagnostics screen's "last raw parsed text" is the first thing to check if readings stop appearing — treat it as a required feature, not a nice-to-have.
- This is explicitly **not** a certified medical-device integration and must never be relied on for dosing decisions or alarms — it's an observational logging relay only. CamAPS FX's own alarms remain the safety-critical path.
- Sensor dropout vs. app failure are easy to confuse from the backend's side; the optional heartbeat-with-stale-flag behaviour mentioned in §4.6 is worth having the backend side account for, even if not built in v1.

## 11. Build order for the coding agent

1. Scaffold Android Studio project (Kotlin, Compose, min/target SDK per §8).
2. `NotificationListenerService` + manifest registration + settings deep-link, logging raw extras/RemoteViews-walk output to Logcat only (no parsing yet) — confirm real notification content on-device first.
3. Parser (§4.2) against the confirmed real-world notification content from step 2.
4. Room schema (`readings`, `upload_queue`).
5. Settings screen + secure token storage.
6. Post-interval throttle logic (§4.4).
7. WorkManager upload pipeline against a mocked endpoint (e.g. a local Postman mock or `httpbin`) before the real backend exists.
8. Companion foreground keep-alive service + boot receiver + battery-optimisation prompt.
9. Diagnostics screen.
10. On-device soak test: confirm readings keep flowing for several hours, including through a screen-off/Doze period.
