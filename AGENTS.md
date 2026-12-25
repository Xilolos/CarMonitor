# CorollaApp (`gr.corolla.app`) — AI Handoff & Maintenance Guide

> [!IMPORTANT]
> **MANDATORY INSTRUCTIONS FOR EVERY AI AGENT TAKING OVER THIS PROJECT**
> 1. **Read this file first** before inspecting, editing, or building anything in `CorollaApp`.
> 2. **Maintain this file continuously**: After every completed feature, bug fix, model/JSON schema change, UI update, or test/build change, **update the relevant sections of `AGENTS.md`** (File Map, Implemented Features, Data & Backup Schema, Test Count, APK Info, Known Pitfalls, and Change Log) **before** finishing your reply.
> 3. **Keep facts verified**: Never leave stale paths, counts, or API names. Re-read files or re-run checks before updating numbers.
> 4. **User language**: Always respond to the user in **Greek** unless the user explicitly asks otherwise.

---

## 1. Project Identity & Hard Constraints

| Property | Value |
| --- | --- |
| Project root | `D:\Έγγραφα\Designs\AI\CorollaApp` |
| `applicationId` / `namespace` | `gr.corolla.app` |
| App name | `Toyota Corolla` (`res/values/strings.xml`) |
| Current version | `versionCode = 7`, `versionName = "1.4.0"` (`app/build.gradle.kts`) |
| SDK versions | `minSdk = 29`, `targetSdk = 34`, `compileSdk = 34` |
| Toolchain | AGP `8.5.2`, Kotlin `1.9.24`, Gradle `8.7`, JDK `17` |
| Gradle flags | `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8`, `android.overridePathCheck=true`, `android.nonTransitiveRClass=true` |
| Runtime dependencies | **NONE** — strictly pure Android framework APIs only |
| Test dependencies | `junit:junit:4.13.2` only |

### Strict Architectural Rules
- **NO AndroidX, NO Jetpack Compose, NO Material Components, NO `res/layout/` XML layouts.**
- Build **100% of the UI programmatically** in Kotlin using standard Android framework views (`LinearLayout`, `ScrollView`, `TextView`, `Button`, `EditText`, `Switch`, `NumberPicker`, `AlertDialog`, `DatePickerDialog`, and custom `Canvas` `TripChartView`).
- Keep `app/src/main/res/` limited to adaptive launcher icons, notification vector icon, `strings.xml`, `values/styles.xml`, and `values-night/styles.xml`.

---

## 2. Build, Unit Tests & Windows NTFS Junction Workflow

### Local Toolchain Paths (Windows)
- `JAVA_HOME`: `C:\Users\kouno\AppData\Local\Android\jdk-17`
- `ANDROID_HOME` / `ANDROID_SDK_ROOT`: `C:\Users\kouno\AppData\Local\Android\Sdk`
- `GRADLE_USER_HOME`: `C:\Users\kouno\AppData\Local\Android\gradle-home`
- Gradle binary: `C:\Users\kouno\AppData\Local\Android\gradle-8.7\bin\gradle.bat`

### Critical Windows Path Pitfall
The project resides under a **non-ASCII Greek path** (`D:\Έγγραφα\Designs\AI\CorollaApp`), while `gradle.properties` sets `-Dfile.encoding=UTF-8`. Running Gradle directly from `D:\Έγγραφα\...` causes Windows `java.exe` `@argfile` encoding issues and `ClassNotFoundException` during `testDebugUnitTest`.

**Always run Gradle through a temporary ASCII NTFS junction** and delete it in `finally` using **`cmd /c rmdir`** (**NEVER** `Remove-Item -Recurse`, which would destroy the target directory):

```powershell
$ErrorActionPreference = 'Stop'
$link = 'C:\Users\kouno\AppData\Local\Temp\CorollaBuildLink'
$target = 'D:\Έγγραφα\Designs\AI\CorollaApp'
$env:JAVA_HOME = 'C:\Users\kouno\AppData\Local\Android\jdk-17'
$env:ANDROID_HOME = 'C:\Users\kouno\AppData\Local\Android\Sdk'
$env:ANDROID_SDK_ROOT = 'C:\Users\kouno\AppData\Local\Android\Sdk'
$env:GRADLE_USER_HOME = 'C:\Users\kouno\AppData\Local\Android\gradle-home'
try {
    if (Test-Path $link) { cmd /c rmdir "$link" }
    cmd /c mklink /J "$link" "$target" | Out-Host
    & 'C:\Users\kouno\AppData\Local\Android\gradle-8.7\bin\gradle.bat' -p $link clean testDebugUnitTest assembleDebug --offline --no-daemon --console=plain
    $gradleExit = $LASTEXITCODE
    if ($gradleExit -ne 0) { exit $gradleExit }
} finally {
    if (Test-Path $link) { cmd /c rmdir "$link" }
}
Write-Host "Junction remaining:" (Test-Path $link)
```

### Latest Verified Build & Test Status (2026-12-25)
- Command: `clean testDebugUnitTest assembleDebug --offline --no-daemon --console=plain` -> **BUILD SUCCESSFUL** (`Junction remaining: False`).
- Unit tests: **27/27 passed** (`0` failures, `0` errors, `0` skipped):
  - `app/build/test-results/testDebugUnitTest/TEST-gr.corolla.app.DistanceFilterTest.xml`: **4/4**
  - `app/build/test-results/testDebugUnitTest/TEST-gr.corolla.app.MaintenanceEvaluatorTest.xml`: **23/23**
- Output APK: `app/build/outputs/apk/debug/app-debug.apk` (`2,973,831` bytes, `versionCode = 7`, `versionName = "1.4.0"`, metadata in `app/build/outputs/apk/debug/output-metadata.json`).
- Harmless known warning: `AppDialogs.kt:1183:32 Variable 'ignoreHexWatcher' initializer is redundant`.

---

## 3. Complete File Map

### Kotlin Sources (`app/src/main/java/gr/corolla/app/` — 23 files)
| File | Responsibility |
| --- | --- |
| `CorollaApp.kt` | `Application` entry point: ensures notification channels, seeds defaults, and syncs maintenance alarm schedule on process start. |
| `MainActivity.kt` | Single-activity UI (`Όχημα`, `Σέρβις`, `Διαδρομές`, `Φάκελος`), dynamic theme application (`setTheme` before `super.onCreate`), `onSaveInstanceState` tab/chart/anchor/scope restoration, header vehicle menu trigger, permissions setup card, Bluetooth picker trigger, Companion association, SAF backup export/import (`recreate()` on restore), and `onResume` check for already-connected Bluetooth. |
| `AppDialogs.kt` | All modal dialogs: 6-wheel rotary mechanical odometer (`NumberPicker` + keyboard toggle), maintenance item editor & mark-done, oil top-up, separate Tires & 12V Battery settings (with tire replacement notification toggle/thresholds), New Tire Set dialog, `showVehicleInfoDialog`, `showEditVehicleProfileDialog`, `showAppearanceDialog` (with live preview, mode/surface/presets/custom HEX), LPG "km πριν" dialog (`0/100/200/300` buttons), document editor, service log editor, OEM Bluetooth picker dialog, `pickPastDate` (clamped at today), theme-aware `pickDate`, and `showTripDetailDialog`. |
| `Model.kt` | Pure data models & enums: `MaintenanceStatus`, `MaintenanceItem`, `ItemEvaluation`, `TrackingSnapshot`, `ParkingSpot`, `TripSpeedZone`, `TripRouteType`, `TripViewPeriod`, `TripRecord` (with speed/moving telemetry & `routeType()`/`effectiveSpeedZones()`), `OilTopUp`, `OilCheckState`, `OilCheckEvaluation`, `TireBatteryState` (with configurable replacement alert fields & `tireReplacementCycleKey()`), `TireBatteryEvaluation`, `CarDocument`, `DocumentEvaluation`, `ServiceLogEntry`, `TripChartBucket`, `TripStats`, `BackupPreview`, `LpgTankState`, `LpgTankEvaluation`, `VehicleProfile`, `ThemeModePref`, `AccentPreset`, `SurfaceStylePref`, `AppAppearance`, `DefaultMaintenanceItems`, `DefaultDocuments`. |
| `PrefsRepository.kt` | Thread-safe `SharedPreferences` (`corolla_e110_prefs`) repository for odometer, BT device, tracking flag, permissions-card visibility, `lastAutoStartIssue`, items, documents, service log, trips (capped at `MAX_TRIPS_STORED = 500`), parking spot, oil check, tire/battery, LPG tank, vehicle profile, appearance, and full JSON backup export/preview/import. |
| `JsonCodec.kt` | Backwards-compatible `org.json` encoder/decoder for `BackupPayload` and every persisted object (`opt*` defaults on missing keys so older backups keep working). |
| `UiTheme.kt` | Pure Kotlin bit-math color helpers (`parseHexColor`, `formatHexColor`, `contrastTextColor`, `blendColor`, `brightenColor`), `ThemePalette`, `resolvePalette(systemIsDark, appearance)`, `palette(context)` / `palette(context, appearance)`, `styleSwitch`, cards, buttons, badges, ripple drawables, dividers, and theme-aware `AlertDialog.Builder`. |
| `TripChartView.kt` | Custom `Canvas` bar chart supporting empty-period centered messages, dynamic sizing for dense bars (`>= 10`, e.g., 12 months in Year view), dynamic peak bar color via `UiTheme.brightenColor(palette.accent, 0.18f)`, configurable axis `highlightIndex`, and `onBucketClick` touch hit-testing (`onTouchEvent` + `performClick`). |
| `MaintenanceEvaluator.kt` | Pure JVM-testable business logic: maintenance/document/oil/tire/battery/LPG evaluation, `classifySpeedZone`, `formatTireReplacementAlert`, rich `analyzeTrips`, legacy chart/filter helpers (`buildLast7DaysTripBuckets`, `buildLast4WeeksTripBuckets`, `buildLast6MonthsTripBuckets`, `buildWeekdayTripBuckets`, `filterTripsByPeriod`), navigable period helpers (`shiftTripAnchorDate`, `canStepForward`, `tripsInSelectedPeriod`, `buildDayTripsBuckets`, `buildWeekDailyBuckets`, `buildMonthSpanBuckets`, `buildYearMonthlyBuckets`, `formatPeriodNavigatorLabel`, `greekFullMonthName`, `greekFullWeekdayName`), odometer digit split/combine, and Greek formatting helpers. |
| `MaintenanceChecker.kt` | Pure decision functions (`decideAction`, `decideDocumentAction`, `decideLpgAction`, `decideTireReplacementAction`) and `checkAndNotify` posting deduped alerts for maintenance items, documents, oil check, **separate tire replacement (`"tires_replacement"`) vs rotation (`"tires_rotation"`)**, 12V battery (`"battery12v"`), and LPG refuel (`"lpg_refuel"`). |
| `MaintenanceAlarmScheduler.kt` | Lightweight 6-hour batched `setInexactRepeating` alarm that **always** stays scheduled (even when Bluetooth GPS auto-tracking is off) so age/date-based reminders fire. |
| `MaintenanceAlarmReceiver.kt` | Broadcast receiver invoking `MaintenanceChecker.checkAndNotify(context)`. |
| `NotificationHelper.kt` | Notification channels (`corolla_tracking`, `corolla_maintenance`, `corolla_drive_wake`), ongoing service notification (title `"Οδόμετρο: ... km"`, body `"Σύνολο: ... km • Διαδρομή: +... km"`), and alert poster helpers. (`notifyDrivePrompt` remains in code unused by auto-start.) |
| `TrackingService.kt` | Foreground location service (`foregroundServiceType="location"`): listens for `ACL_CONNECTED`, `ACL_DISCONNECTED`, `A2DP`/`HEADSET` `STATE_CONNECTED`, and `BluetoothAdapter.ACTION_STATE_CHANGED`; filters GPS via `DistanceFilter`; updates odometer; records `maxSpeedKmh`, `speedLowKm`/`MidKm`/`HighKm`, and `movingSeconds`; saves parking spot and trips (`>= 0.1 km`) on stop; catches `Throwable` on `startForeground` and persists diagnostic reason to `lastAutoStartIssue` (no confirmation prompt). |
| `TrackingState.kt` | In-memory live snapshot state & UI listener hub (`isUiForeground`, `current`, `onStateChanged`, `onOdometerUpdated`, `onDataChanged`). |
| `DistanceFilter.kt` | GPS noise rejection (`maxAccuracyM = 40f`, `minMovementM = 20f`, `maxSpeedMps = 70.0`), haversine helper, delta km calculation. |
| `BluetoothHelper.kt` | Unfiltered bonded-device discovery, device type classification/sorting (`Αυτοκίνητο`, `Ήχος / Ηχείο`, `Ακουστικά`, `Αυτοκίνητο / FM`, `Bluetooth`), sync GATT + hidden `isConnected()` checks, async `A2DP`/`HEADSET` profile proxy queries, and pure `parseConnectionEvent(action, profileState)`. |
| `BluetoothWakeReceiver.kt` | Exported manifest receiver for `ACL_CONNECTED`, `ACL_DISCONNECTED`, `A2DP`, and `HEADSET` `CONNECTION_STATE_CHANGED`, delegating via `BluetoothHelper.parseConnectionEvent`. |
| `CarCompanionService.kt` | Android 12+ `CompanionDeviceService` calling `CarConnectionHandler.onCarConnected` / `onCarDisconnected`. |
| `CompanionHelper.kt` | `CompanionDeviceManager` presence observation helpers (`startObserving`, `stopObservingAll`, `syncObservation`). |
| `CarConnectionHandler.kt` | Pure `buildAutoStartBlockReason` diagnostics, `onCarConnected` (claims FGS start window **first** before `MaintenanceChecker`, no `notifyDrivePrompt`), `onCarDisconnected`, and `startIfCarAlreadyConnected`. |
| `BootReceiver.kt` | Handles `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`: always syncs alarm & checks maintenance; if tracking enabled also syncs Companion observation and calls `startIfCarAlreadyConnected`. |
| `PermissionHelper.kt` | Permission checks (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`, `BLUETOOTH_CONNECT`, `POST_NOTIFICATIONS`), `isIgnoringBatteryOptimizations`, `isReadyForSilentAutoStart`, and Settings intents (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, `ACTION_APPLICATION_DETAILS_SETTINGS`). |

### Resources (`app/src/main/res/` — 9 files)
- `drawable/ic_launcher_background.xml`, `drawable/ic_launcher_foreground.xml`, `drawable/ic_launcher_monochrome.xml`, `drawable/ic_notification.xml` — pure Toyota emblem styling (no red stripe/outer ring).
- `mipmap-anydpi-v26/ic_launcher.xml`, `mipmap-anydpi-v26/ic_launcher_round.xml`.
- `values/strings.xml`, `values/styles.xml` (`AppTheme`, `AppTheme.Light`, `AppTheme.Dark`), `values-night/styles.xml` (`AppTheme`).

### Manifest (`app/src/main/AndroidManifest.xml`)
- Permissions: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`, `BLUETOOTH` (maxSdk 30), `BLUETOOTH_ADMIN` (maxSdk 30), `BLUETOOTH_CONNECT`, `REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- Components: `MainActivity`, `TrackingService` (`location`), `CarCompanionService`, `BluetoothWakeReceiver` (`ACL_CONNECTED`, `ACL_DISCONNECTED`, `a2dp.CONNECTION_STATE_CHANGED`, `headset.CONNECTION_STATE_CHANGED`), `BootReceiver`, `MaintenanceAlarmReceiver`.

### Unit Tests (`app/src/test/java/gr/corolla/app/` — 2 files, 27 tests total)
- `DistanceFilterTest.kt` (4 tests)
- `MaintenanceEvaluatorTest.kt` (23 tests covering maintenance, documents, LPG, oil burn rate, tire rotation/replacement/battery, dedicated tire replacement alert decisions & formatting, odometer digit wheels, service notification text, BT device sorting, `parseConnectionEvent` & auto-start diagnostics, `TripStats`, legacy & navigable period buckets, `VehicleProfile` & `AppAppearance`/`UiTheme` math).

---

## 4. Summary of Implemented Features

1. **Minimal MyToyota-inspired OEM Design & Customization**:
   - Header displays pure Toyota emblem + editable `VehicleProfile.displayName` (tap to open `showVehicleInfoDialog`, which houses vehicle specs, **«Επεξεργασία στοιχείων οχήματος»**, and **«Εμφάνιση, χρώματα & θέμα»**).
   - **Important UX decision**: The Appearance & Theme card was intentionally **removed** from Tab 4 (`Φάκελος` / Documents) per user request — keep vehicle/appearance entry points inside the header vehicle menu only.
   - Header status badge reads strictly **`Αναμονή`** (idle) or **`Καταγραφή`** (recording GPS) with matching colors.
   - Dynamic themes: **Αυτόματο** (`AppTheme`), **Φωτεινό** (`AppTheme.Light`), **Σκούρο** (`AppTheme.Dark`); 3 surface styles (**Minimal**, **Θερμό**, **OLED Μαύρο**); 6 accent presets (`Toyota Red`, `Hybrid Blue`, `Cobalt`, `Eco Green`, `Optitron Amber`, `Minimal Slate`) + custom `#RRGGBB` HEX with automatic contrast text color; live mini preview; themed `Switch`es and `DatePickerDialog`s.
2. **Silent Automatic Bluetooth GPS Tracking (0% Battery Idle)**:
   - Zero per-drive confirmation prompt (`notifyDrivePrompt` removed from auto-start flow).
   - Starts immediately on `ACL_CONNECTED`, `A2DP`/`HEADSET` `STATE_CONNECTED`, `CompanionDeviceService.onDeviceAppeared`, and `startIfCarAlreadyConnected` (on `onResume`, BT selection, Companion association, toggle on, and boot).
   - Disconnects **only** on `ACL_DISCONNECTED` or Bluetooth turning off (so hands-free calls dropping A2DP do not cut trips short).
   - Requires two one-time OS permissions on Android 14+ surfaced as 1-tap buttons in the `Άδειες` card: **«Τοποθεσία «Πάντα»»** (`ACCESS_BACKGROUND_LOCATION`) and **«Μπαταρία: Χωρίς περιορισμό»** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).
   - Exact failure diagnostics saved in `lastAutoStartIssue` and displayed in `permissionFeedbackView` if Android blocks background FGS start.
   - Ongoing notification displays total odometer AND trip delta (`Οδόμετρο: 148.000 km` / `Σύνολο: 148.000 km • Διαδρομή: +3,2 km`).
3. **Odometer, Parking, LPG & Maintenance**:
   - 6 rotary mechanical `NumberPicker` digit wheels (0–9, wrap-around) + optional keyboard mode toggle.
   - Automatic parking spot saved on drive stop with Google Maps launch.
   - LPG tank card asking **"Πριν πόσα km γέμισα τελευταία φορά;"** with quick buttons `0 / 100 / 200 / 300`, progress bar, and deduped refuel alerts.
   - Official Corolla E110 `4ZZ-FE` + LPG defaults, Oil Level Check & burn rate (`L/1000 km`), separate **Ελαστικά** (rotation + new set replacement + configurable replacement alert) and **Μπαταρία 12V** cards.
   - Separate notification keys: `"tires_replacement"` (interval km, warn km, max years, enable/disable toggle) vs `"tires_rotation"`. Always-active 6h alarm checks date/age reminders even with GPS auto-tracking disabled.
   - Inline `+ Προσθήκη`, `Επεξεργασία`, and `Διαγραφή` (with confirmation) across maintenance items, documents, and service log.
4. **Navigable Trip Analytics & Speed Telemetry (`Διαδρομές`)**:
   - **4 distinct calendar views** (`TripViewPeriod`): **Ημέρα** (individual trips sorted chronologically by `HH:mm`), **Εβδομάδα** (7 daily bars `Δε–Κυ`), **Μήνας** (7-day spans `1–7`, `8–14`, `15–21`, `22–28`, `29–...`), **Έτος** (12 monthly bars `Ιαν–Δεκ`).
   - Full past navigation on all views: `‹` / clickable period label (`pickPastDate`, clamped to today) / `›` (disabled at current period) / `Σήμερα` reset.
   - Interactive bar drill-down in `TripChartView`: `Έτος` -> `Μήνας` -> `Εβδομάδα` -> `Ημέρα` -> `showTripDetailDialog`.
   - Per-trip GPS telemetry (`maxSpeedKmh`, `speedLowKm` `<50`, `speedMidKm` `50–90`, `speedHighKm` `≥90`, `movingSeconds`) with legacy trip fallback.
   - Period-scoped **«Ανάλυση Περιόδου»** card (route mix 3-segment bar `Πόλη`/`Περιφ.`/`Εθνική`, speed-zone 3-segment bar, 6 tiles), **«Ιστορικό Διαδρομών»** (`Επιλεγμένη περίοδος` / `Όλες`), and all-time **«Συνολική Εικόνα & Μέσοι Όροι»** card.
5. **Backup & Restore**:
   - Full SAF JSON backup/restore via `JsonCodec` + `PrefsRepository` including odometer, BT device, items, documents, service log, trips (with speed telemetry), parking spot, oil check, tire/battery (with replacement alert settings), LPG tank, `VehicleProfile`, and `AppAppearance`. Restoring calls `recreate()` so theme/profile apply immediately.

---

## 5. Conventions & Known Pitfalls

- **Kotlin 1.9.24**: Always use `Enum.values()`, **never** `Enum.entries`.
- **JVM unit test purity**: Never invoke unmocked Android framework methods (`android.graphics.Color`, `org.json.JSONObject`, etc.) inside code tested by pure JVM JUnit tests. Color math in `UiTheme` uses pure integer bit ops. Compile-time string/int constants (e.g., `BluetoothDevice.ACTION_ACL_CONNECTED`) are inlined and safe in JVM tests.
- **Backwards compatibility**: Append new `Model.kt` fields with defaults and decode them with `opt*` + clamps in `JsonCodec.kt` so existing device prefs and older JSON backups continue loading safely.
- **Android 14+ background FGS**: Inside `CarConnectionHandler.onCarConnected`, call `TrackingService.startSafely(...)` **first** before secondary work so the Bluetooth broadcast FGS exemption window stays open. Never end trips on A2DP disconnect alone. Never attempt to bypass OS permissions; guide users to the two one-time OS buttons instead.
- **UI edge cases**:
  - In `TripChartView.onDraw`, always render `emptyMessage` when `buckets.isEmpty()` (important for 0-trip Day view).
  - In 3-segment `LinearLayout` bars, hide `0f`-weight segments (`View.GONE`) and clip via `clipToOutline = true` on the rounded track to avoid zero-width rounded-corner artifacts.
  - Guard past-period navigation and bar clicks against future dates (`> todayEpochDay`).
  - Remember to use `cmd /c rmdir` on `CorollaBuildLink`, never `Remove-Item -Recurse`.

---

## 6. Living Change Log

*Future AI agents: append a new row after every completed task and update test counts / APK details above.*

| Date | Summary | Tests |
| --- | --- | --- |
| 2026-12-05 | v1.3.0 (`versionCode 6`) & v1.4.0 (`versionCode 7`): OEM Toyota theme, separate Tires & Battery cards, LPG "km πριν", rotary odometer wheels, BT picker, inline delete, service notification odometer, MyToyota minimal redesign, pure Toyota icon, tire replacement tracking. | 21/21 |
| 2026-12-06 | Editable `VehicleProfile` + dynamic `AppAppearance` (System/Light/Dark, 6 accent presets, custom HEX, 3 surface styles, live preview, backup JSON support). | 23/23 |
| 2026-12-06 | Dedicated configurable tire replacement notifications (`tires_replacement` vs `tires_rotation`), always-active 6h alarm, speed-zone & moving-time telemetry in `TrackingService`, expanded daily/weekly/monthly/speed/route trip stats. | 25/25 |
| 2026-12-06 | Removed duplicate Appearance card from Tab 4 (`Φάκελος`); redesigned Tab 3 (`Διαδρομές`) into 4 past-navigable views (`Ημέρα` individual trips, `Εβδομάδα`, `Μήνας`, `Έτος`) with `‹`/`›`, `pickPastDate`, `Σήμερα`, bar drill-down, and `showTripDetailDialog`. | 26/26 |
| 2026-12-25 | Silent immediate Bluetooth GPS auto-start: removed `notifyDrivePrompt` from auto-start flow, added `A2DP`/`HEADSET` connect triggers (no disconnect on A2DP), `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `startIfCarAlreadyConnected`, `lastAutoStartIssue` diagnostics, and one-time OS setup buttons. | 27/27 |
| 2026-12-25 | Created `AGENTS.md` AI handoff & mandatory maintenance guide. | 27/27 |
