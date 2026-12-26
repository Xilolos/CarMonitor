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
| Project root | `/Users/giannis/Documents/Code/CorollaApp` (repo: `https://github.com/Xilolos/CarMonitor`) |
| `applicationId` / `namespace` | Release: `gr.corolla.app` • Debug: `gr.corolla.app.debug` (namespace: `gr.corolla.app`) |
| App name | Release: `CarMonitor` (`app/src/main/res/values/strings.xml`) • Debug: `CarMonitor Debug` (`app/src/debug/res/values/strings.xml`) |
| Current version | `versionCode = 16`, `versionName = "1.1.0"` (Debug suffix `-debug`) (`app/build.gradle.kts`) |
| SDK versions | `minSdk = 29`, `targetSdk = 34`, `compileSdk = 34` |
| Toolchain | AGP `8.5.2`, Kotlin `1.9.24`, Gradle `8.7`, JDK `17` |
| Gradle flags | `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8`, `android.overridePathCheck=true`, `android.nonTransitiveRClass=true` |
| Runtime dependencies | **NONE** — strictly pure Android framework APIs only |
| Test dependencies | `junit:junit:4.13.2`, `org.json:json:20240303` (test-only) |

### Strict Architectural Rules
- **NO AndroidX, NO Jetpack Compose, NO Material Components, NO `res/layout/` XML layouts.**
- Build **100% of the UI programmatically** in Kotlin using standard Android framework views (`LinearLayout`, `ScrollView`, `TextView`, `Button`, `EditText`, `Switch`, `NumberPicker`, `AlertDialog`, `DatePickerDialog`, and custom `Canvas` `TripChartView`).
- Keep `app/src/main/res/` limited to adaptive launcher icons, notification vector icon, `strings.xml`, `values/styles.xml`, and `values-night/styles.xml`.

---

## 2. Build, Unit Tests & Local Toolchain

### Local Toolchain Paths (macOS)
- `JAVA_HOME`: `/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home` (required — Gradle 8.7 / AGP 8.5.2 needs JDK 17)
- `ANDROID_HOME` / `ANDROID_SDK_ROOT`: `/Users/giannis/Library/Android/sdk` (`platforms/android-34`, `build-tools/34.0.0` installed)
- Local config (gitignored): `local.properties` (`sdk.dir=/Users/giannis/Library/Android/sdk`)
- Release signing (gitignored): `keystore.properties` pointing to `~/.android/carmonitor-release.jks` (alias `carmonitor`)
- Build command:
```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="/Users/giannis/Library/Android/sdk"
export ANDROID_SDK_ROOT="/Users/giannis/Library/Android/sdk"
./gradlew testDebugUnitTest assembleDebug assembleRelease --no-daemon --console=plain
```

### Legacy Windows Note
If building on Windows under a non-ASCII path (e.g. `D:\Έγγραφα\...`), run Gradle through a temporary ASCII NTFS junction (`cmd /c mklink /J ...`) and remove it with `cmd /c rmdir` (never `Remove-Item -Recurse`).

### Latest Verified Build & Test Status (2026-12-26)
- Command: `clean testDebugUnitTest assembleDebug assembleRelease --no-daemon --console=plain` -> **BUILD SUCCESSFUL** (0 Kotlin warnings).
- Unit tests: **47/47 passed** (`0` failures, `0` errors, `0` skipped):
  - `app/build/test-results/testDebugUnitTest/TEST-gr.corolla.app.AppUpdaterTest.xml`: **4/4**
  - `app/build/test-results/testDebugUnitTest/TEST-gr.corolla.app.DistanceFilterTest.xml`: **4/4**
  - `app/build/test-results/testDebugUnitTest/TEST-gr.corolla.app.JsonCodecTest.xml`: **11/11**
  - `app/build/test-results/testDebugUnitTest/TEST-gr.corolla.app.MaintenanceEvaluatorTest.xml`: **25/25**
  - `app/build/test-results/testDebugUnitTest/TEST-gr.corolla.app.OnboardingLogicTest.xml`: **3/3**
- Output APKs (both verified with `apksigner verify`):
  - Release (R8 minified + resource shrunk + signed `CN=CarMonitor, OU=Mobile, O=Xilolos, C=GR`, cert SHA-256 `9ea41e50a19eb53a0f46bf98bb78fa1a1f27e24ab631f5f20276010770d0e9ca`): `app/build/outputs/apk/release/app-release.apk` / `CarMonitor-v1.1.0-release.apk` (`511,597` bytes, SHA-256 `770201eb3c675f92d7437f3b4783672dac8004e835bafe18e9ecba9348210926`, `gr.corolla.app`, `versionCode = 16`, `versionName = "1.1.0"`).
  - Debug: `app/build/outputs/apk/debug/app-debug.apk` / `CarMonitor-v1.1.0-debug.apk` (`3,493,860` bytes, `gr.corolla.app.debug`, `versionCode = 16`, `versionName = "1.1.0-debug"`).

---

## 3. Complete File Map

### Kotlin Sources (`app/src/main/java/gr/corolla/app/` — 33 files)
| File | Responsibility |
| --- | --- |
| `OnboardingLogic.kt` | Pure JVM-testable onboarding model & helpers: `OnboardingStep` (`WELCOME`, `VEHICLE`, `ODOMETER`, `PERMISSIONS`, `BLUETOOTH`), `OnboardingReadiness`, `buildSchedulePreviewSummary`, and `evaluateReadiness` across API 29–34. |
| `OnboardingController.kt` | Full-screen 5-step guided onboarding overlay (`WELCOME` value intro + preview `OdometerView`, `VEHICLE` make/model/year wheel/fuel/timing + live schedule summary, `ODOMETER` live style switcher + 6-reel drum, `PERMISSIONS` sequential Android 11–14+ requests with clear Greek rationale & permanent-denial App Settings fallback, `BLUETOOTH` device picker + auto-tracking switch + Companion + setup summary), smooth directional transitions, insets support, and re-launchable from Settings. |
| `NavCarView.kt` | Pure-Canvas cartoony compact car riding above the bottom navigation bar (`34dp` strip with hairline road). Driven by a frame-stepped underdamped spring-damper physics loop (`postOnAnimation`, zero idle CPU): launch wheelie/nose-dip, velocity squash & stretch, acceleration-driven pitch, suspension bounce, road rumble, spinning wheel spokes, exhaust/brake smoke puffs, warm headlight beam, flaring red brake lights, bright **white reverse lights** gated strictly on `tripDirection < 0` (only when navigating to a tab to the left — never on forward overshoot pullback!), tap-to-honk bounce Easter egg, painted in exact solid `palette.accent` with subtle roof sheen, synced in `refreshAllUi()`, and honors Remove Animations. |
| `AppMotion.kt` | Motion engine (`FAST_OUT_SLOW_IN`, `DECELERATE_EMPHASIZED`, `ACCELERATE_EXIT`), `animationsEnabled` check respecting Android Remove Animations, `CLOCK_TICK`/`CONFIRM` haptics, directional tab/screen slides, KPI value count-up, odometer style morph, and nav icon pop. |
| `AppSheet.kt` | Hybrid in-app overlay system (`SheetMode.CONTAINER_EXPAND` originating from tapped `anchor: View` coordinates + `SheetMode.BOTTOM_SHEET` with drag handle & swipe-down dismiss) with **exact symmetric open/close transform math** (`computeClosedTransform`, `rootLoc` alignment, `positionExpandCard` pre-draw layout wait), sticky footer, inline error banner, and `AppSnackbar` with `Αναίρεση` (Undo). |
| `TactileControls.kt` | Keyboard-free pure-Android custom controls: `RulerSliderView` (scrollable vernier ruler with fling & haptics), `createRulerField` (with optional `⌨` fallback & presets), `createIntStepper`/`createDoubleStepper` (press-and-hold acceleration), `createAlarmWheelPicker` (year/discrete wheel), `createDualKmWheel`, reusable 6-reel `createOdometerDrumPicker`, `HueColorSliderView` (rainbow HSV bar), `createChipStrip`, and `createStyledInput`. |
| `CorollaApp.kt` | `Application` entry point: ensures notification channels, seeds defaults, syncs maintenance alarm schedule, and recovers any interrupted trip checkpoint on `AppExecutors.io`. |
| `AppExecutors.kt` | Single background IO executor (`CarMonitor-IO`) and main-thread dispatcher (`runOnMain`). |
| `AppUpdater.kt` | Pure-framework GitHub Releases auto-updater (`UpdateChannel.DEBUG` / `RELEASE`, `parseVersionCodeFromBody`, `parseSemVer`, `isRemoteNewer`, `selectLatestReleaseForChannel`), throttled HTTPS check (6h), redirect-safe HTTPS APK download with ZIP/APK magic validation, and `PackageInstaller` session commit. |
| `UpdateInstallReceiver.kt` | Unexported `BroadcastReceiver` handling `PackageInstaller.EXTRA_STATUS` (`STATUS_PENDING_USER_ACTION` sanitized intent launch, success/conflict/storage/aborted Greek feedback). |
| `OdometerView.kt` | Custom `Canvas` realistic automotive odometer with 4 selectable instrument styles (`MECHANICAL` rolling drums + ivory tenths reel + roll animation, `DIGITAL_LCD` chamfered 7-segment with ghost traces, `OPTITRON` glowing dial with ticks, `COCKPIT` clean digital), glass sheen, live `GPS LIVE`/`TRIP` strip, and TalkBack accessibility. |
| `MainActivity.kt` | Clean v1.1.0 single-activity UI adhering to `DESIGN.md`: top-left Garage Switcher trigger (`<Vehicle> ▾`), `EXTRA_VEHICLE_ID` deep-link handling, `Οχήματα / Εναλλαγή` in Settings, recording-other-car banner awareness, root `FrameLayout` hosting `AppSnackbar`, `NavCarView` riding above the 4-tab bottom bar (with single sliding accent indicator pill & directional slide transitions; hidden in `← Ρυθμίσεις`), `lastBottomInset` tracking for snackbar clearance, anchor-view origin passing into all sheets, animated KPI counters, animated odometer style switch, LPG refuel & user-extensible Custom Periodic Checks in `Συντήρηση` (`+ Προσθήκη`) and `Χρειάζεται προσοχή`. |
| `AppDialogs.kt` | All modal flows migrated to hybrid `AppSheet` (`CONTAINER_EXPAND` + `BOTTOM_SHEET`) with tactile keyboard-free controls (`RulerSliderView`, `Stepper`, `AlarmWheelPicker`, 6-reel `OdometerDrumPicker`, `HueColorSliderView`, recent-workshop & oil-grade chips) and Undo Snackbar support, including `showGarageSwitcherSheet`, `showAddVehicleSheet`, `showVehicleInfoDialog` (with safe multi-car delete), `showCustomCheckActionsSheet`, `showCustomCheckEditorSheet`, `showConfirmSheet`, `showVehicleSetupWizard`, `showOdometerStylePickerDialog`, `showAppearanceDialog`, `showUpdateAvailableDialog`, BT picker, and `showTripDetailDialog`. |
| `Model.kt` | Pure data models & enums including `DEFAULT_VEHICLE_ID`, `GarageVehicleSummary`, `FuelType`, `TimingType`, `OdometerStyle`, universal `VehicleProfile` (`make`, `model`, `fuelType`, `timingType`, `resolvedDisplayName()`, `subtitleLine()`), `DefaultMaintenanceItems.forVehicle(...)`, `DefaultDocuments.forVehicle(...)`, `ActiveTripCheckpoint` (with `vehicleId`), `TrackingSnapshot` (with `recordingVehicleId`/`recordingVehicleName`), `BackupPreview` (with `vehiclesCount`), `AppAppearance` (with `odometerStyle`), etc. |
| `PrefsRepository.kt` | Thread-safe (`synchronized(LOCK)` throughout) multi-vehicle `SharedPreferences` repository: keeps `"default"` in `corolla_e110_prefs` and isolates extra vehicles in `carmonitor_veh_<id>`, storing garage registry/active ID/onboarding/checkpoints/update prefs globally. Includes `getAllVehicleIds()`, `getActiveVehicleId()`, `setActiveVehicleId()`, `forVehicle()`, `findVehicleIdByBluetoothAddress()`, `getGarageSummaries()`, `addNewVehicle()`, `deleteVehicle()`, multi-vehicle + legacy-v1 backup export/preview/import, and interrupted trip recovery. |
| `JsonCodec.kt` | Backwards-compatible, per-item fault-tolerant `org.json` encoder/decoder (`schemaVersion = 2` multi-vehicle `BackupPayload` with top-level active-vehicle fallback, `VehicleBackupEntry`, `encodeStringList`/`decodeStringList`, `ActiveTripCheckpoint.vehicleId` default `"default"`), finite/range numeric validation, legacy `fuelType` inference from `fuel` text, `odometerStyle` support, and `MAX_BACKUP_BYTES = 10_000_000`. |
| `UiTheme.kt` | Pure Kotlin bit-math color helpers, `ThemePalette`, `resolvePalette`, flat list primitives (`createGroupedSurface`, `createListRow`, `insetDivider`, `sectionHeaderRow`, `statusDot`), `createSegmentedControl`, cards (`16dp` radius), buttons (`44dp` touch target), badges, ripples, switches, dividers, and theme-aware `AlertDialog.Builder`. |
| `TripChartView.kt` | Custom `Canvas` bar chart with empty-period message, dense-bar sizing, dynamic peak highlight, and bar hit-testing (`onBucketClick`). |
| `MaintenanceEvaluator.kt` | Pure JVM-testable business logic: evaluations, speed zones, trip analytics, navigable period helpers, odometer digit split/combine, and Greek formatting. |
| `MaintenanceChecker.kt` | Pure decision functions and `checkAndNotify` iterating independently over all garage vehicles, passing `vehicleId` and multi-car `[Name]` prefix for deduped alerts (maintenance, documents, oil check, tire replacement vs rotation, 12V battery, custom checks, and LPG refuel). |
| `MaintenanceAlarmScheduler.kt` | Always-active 6-hour batched `setInexactRepeating` alarm. |
| `MaintenanceAlarmReceiver.kt` | Broadcast receiver invoking `MaintenanceChecker.checkAndNotify(context)`. |
| `NotificationHelper.kt` | Notification channels (`corolla_tracking`, `corolla_maintenance`), vehicle-scoped non-overlapping ID buckets (`maintenanceNotifId` `100k–199k`, `carAlertNotifId` `200k–299k`), `[Vehicle]` title prefix for multi-car alerts, `MainActivity.EXTRA_VEHICLE_ID` deep links, and ongoing service notification. |
| `TrackingService.kt` | Foreground location service (`foregroundServiceType="location"`): `EXTRA_VEHICLE_ID`-aware `recordingVehicleId` routed through `activeRecPrefs()`, dynamic BT receiver with `RECEIVER_NOT_EXPORTED` on API 33+, `DistanceFilter`, tunnel `movingSeconds` estimation, throttled async `MaintenanceChecker` (60s / 1 km), periodic `ActiveTripCheckpoint` saves (30s / 0.5 km) tagged with `vehicleId`, parking spot & trip saving on stop. |
| `TrackingState.kt` | In-memory live snapshot state & UI listener hub (`current`, `onStateChanged`, `onOdometerUpdated`, `onDataChanged`). |
| `DistanceFilter.kt` | GPS noise rejection (`maxAccuracyM = 40f`, `minMovementM = 20f`, `maxSpeedMps = 70.0`), haversine helper, delta km calculation. |
| `BluetoothHelper.kt` | Unfiltered bonded-device discovery, classification/sorting, sync GATT + hidden `isConnected()`, async `A2DP`/`HEADSET` profile queries, and pure `parseConnectionEvent`. |
| `BluetoothWakeReceiver.kt` | Exported manifest receiver for `ACL_CONNECTED`, `ACL_DISCONNECTED`, `A2DP`, and `HEADSET` `CONNECTION_STATE_CHANGED`. |
| `CarCompanionService.kt` | Android 12+ `CompanionDeviceService` delegating to `CarConnectionHandler`. |
| `CompanionHelper.kt` | `CompanionDeviceManager` presence observation helpers. |
| `CarConnectionHandler.kt` | Pure `buildAutoStartBlockReason` diagnostics, `onCarConnected` (claims FGS start window first, async `MaintenanceChecker`), `onCarDisconnected`, and `startIfCarAlreadyConnected`. |
| `BootReceiver.kt` | Handles `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`. |
| `PermissionHelper.kt` | Runtime permission, battery optimization, and Settings intent helpers. |

### Resources & Config
- `README.md`: illustrated Greek documentation covering features, odometer styles, 4-tab UI, Multi-Vehicle Garage, Tactile Controls, Bluetooth auto-tracking architecture, vehicle schedules, Release/Debug installation, JSON v2 backups, build instructions, and permissions/privacy.
- `docs/images/`: 5 Retina (2x) PNG showcases embedded in `README.md` (`hero-banner.png`, `odometer-styles.png`, `screens-overview.png`, `garage-and-controls.png`, `architecture-flow.png`).
- `DESIGN.md`: permanent UI/UX design system & anti-AI-slop guardrails (Operate mode, banned patterns, flat grouped surfaces, IA map).
- `app/src/main/res/drawable/`: universal speedometer/odometer launcher icons (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`), monochrome gauge `ic_notification.xml`, app-bar icons (`ic_settings.xml`, `ic_back.xml`), and 4 bottom-nav icons (`ic_tab_car.xml`, `ic_tab_service.xml`, `ic_tab_trips.xml`, `ic_tab_folder.xml`).
- `app/src/main/res/values/strings.xml`: release label `CarMonitor`.
- `app/src/debug/res/values/strings.xml`: debug label `CarMonitor Debug`.
- `app/proguard-rules.pro`: R8 rules for Release build (`isMinifyEnabled = true`, `isShrinkResources = true`).
- `.github/workflows/android-build.yml`: GitHub Actions CI (unit tests + Debug APK artifact + tag-triggered GitHub Releases).
- `skills/`: 7 official Android CLI skills (`anr-audit-and-fix`, `android-intent-security`, `android-permissions-security`, `android-profiler`, `play-policy-insights`, `r8-analyzer`, `testing-setup`) + 2 open-source UI/UX design skills (`impeccable` with Android/operate/craft-floor/distill/layout/clarify references, `frontend-design`).

### Manifest (`app/src/main/AndroidManifest.xml`)
- Permissions: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`, `BLUETOOTH` (maxSdk 30), `BLUETOOTH_ADMIN` (maxSdk 30), `BLUETOOTH_CONNECT`, `REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `INTERNET`, `REQUEST_INSTALL_PACKAGES`.
- `android:allowBackup="false"`.
- Components: `MainActivity`, `TrackingService` (`location`), `CarCompanionService`, `BluetoothWakeReceiver`, `BootReceiver`, `MaintenanceAlarmReceiver`, `UpdateInstallReceiver`.

### Unit Tests (`app/src/test/java/gr/corolla/app/` — 5 files, 47 tests total)
- `AppUpdaterTest.kt` (4 tests)
- `DistanceFilterTest.kt` (4 tests)
- `JsonCodecTest.kt` (11 tests)
- `MaintenanceEvaluatorTest.kt` (25 tests)
- `OnboardingLogicTest.kt` (3 tests)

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
   - Full SAF JSON backup/restore via `JsonCodec` + `PrefsRepository` (async on `AppExecutors.io`, 10 MB size guard) including odometer, BT device, items, documents, service log, trips (with speed telemetry), parking spot, oil check, tire/battery (with replacement alert settings), LPG tank, `VehicleProfile`, and `AppAppearance`. Restoring calls `recreate()` so theme/profile apply immediately.
6. **GitHub Auto-Updater (Coexisting Debug & Release Channels)**:
   - Debug (`gr.corolla.app.debug`, `CarMonitor Debug`, `-debug`) and Release (`gr.corolla.app`, `Toyota Corolla`, R8 minified + signed) can be installed side by side.
   - `AppUpdater` checks `https://api.github.com/repos/Xilolos/CarMonitor/releases?per_page=15` (auto-check throttled to 6h on `onResume` + manual check in Tab 4 **«Εφαρμογή & Ενημερώσεις»**).
   - Release channel accepts stable releases only (non-debug APK); Debug channel accepts prerelease/stable releases with debug APK.
   - Streams HTTPS-only APK directly into `PackageInstaller.Session` with ZIP magic (`PK..`) check, progress dialog, and `UpdateInstallReceiver` handling user confirmation and status feedback.
   - Versioning convention: include `<!-- versionCode: N -->` in GitHub release notes so `AppUpdater.isRemoteNewer` compares `versionCode` first with SemVer fallback.

7. **Universal Multi-Car Support & v2.0.0 Dashboard Redesign**:
   - Universal speedometer/odometer app icon + `CarMonitor` branding (keeps `gr.corolla.app` ID and `corolla_e110_prefs` for seamless upgrades).
   - First-run **Vehicle Setup Wizard** (`make`, `model`, `year`, `engine`, `FuelType`: Petrol / Diesel / Petrol+LPG / Hybrid / EV, `TimingType`: Chain / Belt / None) with automatic tailored maintenance schedules, document templates, and conditional LPG/Oil cards.
   - Realistic custom Canvas **`OdometerView`** with 4 selectable instrument styles (`Μηχανικό`, `Ψηφιακό LCD`, `Optitron LED`, `Cockpit`), rolling drum animation, glass sheen, and live preview picker.
   - Clean, organized UI across all 4 tabs with vector bottom-nav icons, 2-up Quick Glance row (`ΕΠΟΜΕΝΟ ΣΕΡΒΙΣ` / `ΣΤΑΘΜΕΥΣΗ`), and pill segmented controls (`Πρόγραμμα | Έλεγχοι`, `Ιστορικό | Στατιστικά`, `Έγγραφα | Βιβλίο Σέρβις | Ρυθμίσεις`).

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
| 2026-12-25 | v1.5.0 (`versionCode 8`): macOS JDK 17 + SDK 34 build restored, signed R8 Release + coexisting Debug variant (`gr.corolla.app.debug`), pure-framework GitHub Auto-Updater (`AppUpdater` + `UpdateInstallReceiver`), security/ANR hardening (`allowBackup="false"`, `RECEIVER_NOT_EXPORTED`, `AppExecutors`, per-item fault-tolerant `JsonCodec`, `synchronized(LOCK)`, non-overlapping notif IDs, tunnel `movingSeconds`, `ActiveTripCheckpoint` recovery, lazy Tab 2 refresh), GitHub Actions CI, and `JsonCodecTest` + `AppUpdaterTest`. | 36/36 |
| 2026-12-25 | v2.0.0 (`versionCode 9`): Universal multi-car transformation (`CarMonitor`), universal speedometer/odometer app icon + tab icons, `FuelType`/`TimingType` tailored schedules & conditional LPG/Oil cards, first-run Vehicle Setup Wizard, realistic 4-style custom Canvas `OdometerView` with live preview picker, clean segmented UI redesign across all 4 tabs, legacy LPG backup inference, and expanded unit tests. | 38/38 |
| 2026-12-25 | v2.1.0 (`versionCode 10`): Anti-AI-slop UX & Information Architecture overhaul following `DESIGN.md` + installed `impeccable` / `frontend-design` skills: removed all left colored accent bars, nested cards, 3-button row stacks, and silent tab jumps; introduced dedicated 1-tap `← Ρυθμίσεις` screen (top-right gear icon + system Back), flat `createGroupedSurface` + `insetDivider` rows with `8dp` status dots, in-place Action Sheets, and compact Home cockpit around `OdometerView`. | 38/38 |
| 2026-12-25 | v2.2.0 (`versionCode 11`): Full Motion System (`AppMotion.kt` directional tab/screen slides, sliding bottom-nav indicator & segmented control pills, KPI counting, odometer style morph, haptics), Hybrid Integrated Sheets (`AppSheet.kt` origin `CONTAINER_EXPAND` + swipeable `BOTTOM_SHEET`, `AppSnackbar` with Undo), keyboard-free Tactile Controls (`TactileControls.kt` `RulerSliderView`, accelerating `Stepper`, `AlarmWheelPicker`, 6-reel `OdometerDrumPicker`, `HueColorSliderView`, recent-workshop/oil chips), migrated LPG 10-year tank from Documents to Maintenance (`CURRENT_DEFAULTS_VERSION = 4`), and added user-extensible Custom Periodic Checks (`CustomCheckItem` + presets + notifications + backup JSON). | 41/41 |
| 2026-12-25 | v2.3.0 (`versionCode 12`): Fixed symmetric open/close transform math in `AppSheet.kt` (`rootLoc` offset, pre-draw layout wait for `CONTAINER_EXPAND`, identical closed `TransformState` for both `CONTAINER_EXPAND` and `BOTTOM_SHEET`), and added pure-Canvas cartoony `NavCarView.kt` above the bottom navigation bar with spring-damper physics, launch wheelie/nose-dip, squash & stretch, spinning wheels, exhaust/brake smoke puffs, headlights, flaring brake lights, bright white reverse lights when going left, and tap-to-honk bounce. | 41/41 |
| 2026-12-25 | v2.3.1 (`versionCode 13`): `NavCarView.kt` reverse lights now gate strictly on `tripDirection < 0` (never flash on forward overshoot pullback) and chassis uses pure solid user-selected `palette.accent` (with subtle roof sheen instead of heavy white gradient wash), synced in `MainActivity.refreshAllUi()`. | 41/41 |
| 2026-12-26 | v2.4.0 (`versionCode 14`): Full-screen 5-step guided Onboarding (`OnboardingLogic.kt`, `OnboardingController.kt`, `PrefsRepository.isOnboardingCompleted()`): introduces app value, configures vehicle with live tailored schedule preview, odometer & style with live preview drum, sequential Android 11–14+ permissions with clear Greek rationale & permanent-denial fallback, optional Bluetooth/Companion setup & summary, saved state restoration, deferred auto-update prompt while onboarding is open, re-launchable from Settings (`Οδηγός αρχικής ρύθμισης`), plus `OnboardingLogicTest.kt`. | 44/44 |
| 2026-12-26 | **v1.0.0 Stable Release (`versionCode 15`)**: First official public stable Release (`gr.corolla.app`, R8-minified & signed with `CN=CarMonitor, OU=Mobile, O=Xilolos, C=GR`), published as Latest GitHub Release `v1.0.0` (`CarMonitor-v1.0.0-release.apk`), and hardened `.github/workflows/android-build.yml` so CI never overwrites signed releases when keystore secrets are absent. | 44/44 |
| 2026-12-26 | **v1.1.0 Multi-Vehicle Garage (`versionCode 16`)**: Full independent multi-vehicle support! Tap top-left `<Vehicle> ▾` header (or `Ρυθμίσεις → Όχημα → Οχήματα / Εναλλαγή`) to open `showGarageSwitcherSheet` with colored accent dots, odometer style, km, and overdue/soon counts; add cars via `showAddVehicleSheet` with independent fuel/timing schedule preview, odometer style, and accent color; safe deletion of secondary/active cars when `> 1` exist; isolated `SharedPreferences` (`default` stays in `corolla_e110_prefs`, extra cars in `carmonitor_veh_<id>`); multi-vehicle BT auto-detection, `CompanionHelper` multi-address observation, `TrackingService` per-vehicle routing & recording-other-car status, vehicle-scoped notifications with `[Name]` prefix & `EXTRA_VEHICLE_ID` deep links, `schemaVersion = 2` multi-vehicle JSON backup (legacy v1 compatible), and 3 new unit tests. | 47/47 |
| 2026-12-26 | Added illustrated Greek `README.md` with 5 visually verified 2x Retina PNG showcases in `docs/images/` (`hero-banner.png`, `odometer-styles.png`, `screens-overview.png`, `garage-and-controls.png`, `architecture-flow.png`), and synced `AGENTS.md` unit-test table (`47/47`). | 47/47 |
| 2026-12-26 | **v1.1.0 Stable Release (`versionCode 16`)**: Promoted Multi-Vehicle Garage + illustrated Greek `README.md` to official signed Latest GitHub Release `v1.1.0` (`CarMonitor-v1.1.0-release.apk`, `511,597` bytes, SHA-256 `770201eb3c675f92d7437f3b4783672dac8004e835bafe18e9ecba9348210926`, cert `CN=CarMonitor, OU=Mobile, O=Xilolos, C=GR`); synced `README.md` badges and installation table. | 47/47 |
