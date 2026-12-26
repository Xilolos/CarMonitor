<div align="center">

<img src="docs/images/hero-banner.png" alt="CarMonitor Hero Banner" width="100%" />

# CarMonitor

**Ελαφρύς, 100% offline βοηθός οχήματος για Android — σχεδιασμένος για κάθε αυτοκίνητο, με αυτόματη καταγραφή χιλιομέτρων, συντήρηση, έγγραφα και υποστήριξη πολλών ανεξάρτητων οχημάτων.**

[![Release v1.1.0](https://img.shields.io/badge/release-v1.1.0-EB0A1E?style=flat-square&logo=github)](https://github.com/Xilolos/CarMonitor/releases/latest)
[![Pre-release v1.1.0-debug](https://img.shields.io/badge/debug-v1.1.0--debug-0072CE?style=flat-square&logo=github)](https://github.com/Xilolos/CarMonitor/releases/tag/v1.1.0-debug)
[![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029–34)-3DDC84?style=flat-square&logo=android&logoColor=white)](#εγκατάσταση--ενημερώσεις)
[![Kotlin 1.9.24](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](#αρχιτεκτονική--δομή-έργου)
[![Zero Dependencies](https://img.shields.io/badge/runtime%20deps-0%20(Pure%20Framework)-059669?style=flat-square)](#αρχιτεκτονική--δομή-έργου)
[![Tests 47/47](https://img.shields.io/badge/unit%20tests-47%2F47%20passing-4ADE80?style=flat-square)](#build--unit-tests-για-προγραμματιστές)

[Επισκόπηση](#-επισκόπηση) •
[Χαρακτηριστικά](#-βασικά-χαρακτηριστικά) •
[Τύποι Οχημάτων](#-προσαρμογή-ανά-τύπο-οχήματος) •
[Εγκατάσταση](#-εγκατάσταση--ενημερώσεις) •
[Backup JSON](#-backup--επαναφορά-json) •
[Αρχιτεκτονική](#-αρχιτεκτονική--δομή-έργου) •
[Build](#-build--unit-tests-για-προγραμματιστές) •
[Άδειες & Απόρρητο](#-άδειες-android--απόρρητο)

</div>

---

## 🚗 Επισκόπηση

Το **CarMonitor** είναι μια καθαρή, native εφαρμογή Android φτιαγμένη αποκλειστικά με standard Android Framework APIs — **χωρίς AndroidX, χωρίς Jetpack Compose, χωρίς Material Components και χωρίς εξωτερικές βιβλιοθήκες**. Το αποτέλεσμα είναι ένα εξαιρετικά γρήγορο, σταθερό και μικρό **signed Release APK (~500 KB)** που λειτουργεί **100% τοπικά στη συσκευή σας**, χωρίς λογαριασμούς, χωρίς cloud και χωρίς διαφημίσεις.

- **Για κάθε αυτοκίνητο**: Βενζίνη, Βενζίνη/LPG, Diesel, Υβριδικό (Hybrid) ή Ηλεκτρικό (EV), με καδένα ή ιμάντα χρονισμού.
- **0% μπαταρία σε αναμονή**: Το GPS δεν τρέχει ποτέ μόνιμα στο παρασκήνιο — ενεργοποιείται αυτόματα μόνο όταν συνδέεται το Bluetooth του οχήματος.
- **Πολλά ανεξάρτητα οχήματα**: Κάθε αυτοκίνητο έχει δικό του οδόμετρο, στυλ καντράν, χρώμα έμφασης, σέρβις, έγγραφα, διαδρομές, στάθμευση και συσκευή Bluetooth.
- **Σχεδίαση χωρίς οπτικό θόρυβο**: Επίπεδες ομαδοποιημένες επιφάνειες, λεπτά inset dividers, `8dp` status dots, in-place Action Sheets και χειριστήρια χωρίς πληκτρολόγιο (δείτε το [DESIGN.md](DESIGN.md)).

---

## ✨ Βασικά Χαρακτηριστικά

### 1. 4 Ρεαλιστικά Στυλ Καντράν (`OdometerView`)

<p align="center">
  <img src="docs/images/odometer-styles.png" alt="4 Στυλ Οδομέτρου CarMonitor" width="100%" />
</p>

Κάθε όχημα μπορεί να χρησιμοποιεί το δικό του στυλ οδομέτρου, σχεδιασμένο εξ ολοκλήρου σε custom Android `Canvas` με ομαλό animation κύλισης και πλήρη υποστήριξη TalkBack:

| Στυλ | Περιγραφή |
| --- | --- |
| **Μηχανικό** | Κυλινδρικά ρολά με ivory δέκατα, μεταλλικό bezel και διακριτική αντανάκλαση γυαλιού. |
| **Ψηφιακό LCD** | Ρετρό 7-segment οθόνη με faint ghost traces και ζωντανή ένδειξη `TRIP`. |
| **Optitron LED** | Σκοτεινό καντράν υψηλής αντίθεσης με φωτεινά ψηφία και βαθμονομημένες χαράξεις. |
| **Cockpit** | Σύγχρονος ψηφιακός πίνακας με καθαρή τυπογραφία και ένδειξη `LIVE`. |

---

### 2. Οι 4 Καρτέλες, `← Ρυθμίσεις` & Cartoony `NavCarView`

<p align="center">
  <img src="docs/images/screens-overview.png" alt="Οι 4 καρτέλες του CarMonitor" width="100%" />
</p>

- **`Αρχική`**: Το ηρωικό οδόμετρο, συμπαγής μπάρα κατάστασης GPS (`Έναρξη`/`Διακοπή`), `Επισκόπηση` (αυτόματη θέση **Στάθμευσης** με άνοιγμα σε Χάρτες, υπόλοιπο **Υγραερίου LPG**, τελευταία διαδρομή) και ενότητα `Χρειάζεται προσοχή` που εμφανίζεται μόνο όταν υπάρχουν εκκρεμότητες.
- **`Συντήρηση`**: `Γρήγοροι έλεγχοι` (Λάδι κινητήρα & κατανάλωση `L/1000 km`, Ελαστικά με ξεχωριστή εναλλαγή και αντικατάσταση σετ, Μπαταρία 12V, Υγραέριο LPG με κουμπί «Γέμισα φουλ», **10ετία δεξαμενής LPG** και **custom περιοδικοί έλεγχοι** που προσθέτει ο χρήστης με `+ Προσθήκη`), καθώς και το πλήρες `Πρόγραμμα σέρβις`.
- **`Διαδρομές`**: 4 ημερολογιακές όψεις (**Ημέρα**, **Εβδομάδα**, **Μήνας**, **Έτος**) με πλοήγηση στο παρελθόν (`‹`/`›`, επιλογή ημερομηνίας, `Σήμερα`), διαδραστικό γράφημα `TripChartView` (drill-down από Έτος → Μήνα → Εβδομάδα → Ημέρα → λεπτομέρειες διαδρομής), 3-col animated KPI strip, μίξη διαδρομών (`Πόλη` / `Περιφερειακή` / `Εθνική`) και ζώνες ταχύτητας (`<50` / `50–90` / `≥90 km/h`).
- **`Αρχείο`**: `Έγγραφα & λήξεις` (ΚΤΕΟ, ΚΕΚ, Ασφάλεια, Τέλη κυκλοφορίας) και `Βιβλίο σέρβις & έξοδα` με υπολογισμό συνολικού κόστους, συνεργεία και σημειώσεις.
- **`← Ρυθμίσεις`** *(ξεχωριστή οθόνη από το γρανάζι πάνω δεξιά)*: Διαχείριση οχημάτων, Bluetooth & Companion, άδειες συστήματος, στυλ οδομέτρου, θέμα/χρώμα/επιφάνεια (`Αυτόματο`/`Φωτεινό`/`Σκούρο`, `Minimal`/`Θερμό`/`OLED Μαύρο`, 6 presets + custom HEX), οδηγός αρχικής ρύθμισης, JSON backup και έλεγχος ενημερώσεων GitHub.
- **`NavCarView`**: Ένα μικρό cartoony αυτοκινητάκι στο επιλεγμένο **accent colour** κάθε οχήματος που ταξιδεύει πάνω από τη bottom navigation bar με physics (wheelie/nose-dip, squash & stretch, περιστροφή τροχών, καπνό εξάτμισης, προβολείς, φώτα φρένων, **λευκά φώτα όπισθεν μόνο όταν πηγαίνετε σε καρτέλα αριστερά** και tap-to-honk bounce). Σέβεται τη ρύθμιση Remove Animations του Android.

---

### 3. Πολλαπλά Ανεξάρτητα Αυτοκίνητα & Tactile Controls

<p align="center">
  <img src="docs/images/garage-and-controls.png" alt="Multi-Vehicle Garage και χειριστήρια χωρίς πληκτρολόγιο" width="100%" />
</p>

- **Multi-Vehicle Garage**:
  - Πατήστε πάνω αριστερά στο όνομα του οχήματος (`▾`) ή στις **Ρυθμίσεις → Όχημα → Οχήματα / Εναλλαγή** για να δείτε όλα τα οχήματά σας με τη χρωματιστή κουκκίδα τους, το στυλ καντράν, τα km και το πλήθος εκκρεμοτήτων.
  - Προσθήκη νέου αυτοκινήτου με δημοφιλείς μάρκες, ροδέλα έτους, ζωντανή προεπισκόπηση του προγράμματος σέρβις, αρχικά χιλιόμετρα, διαφορετικό στυλ καντράν και accent χρώμα.
  - Ασφαλής διαγραφή οχήματος (όταν υπάρχουν >1) με επιβεβαίωση, χωρίς να επηρεάζονται τα υπόλοιπα.
  - Αυτόματη αναγνώριση ποιο όχημα συνδέθηκε μέσω Bluetooth και ειδοποιήσεις με πρόθεμα `[Όχημα]` που ανοίγουν κατευθείαν στο σωστό αυτοκίνητο.
- **5-Step Guided Onboarding**: Πλήρης οδηγός πρώτης εκκίνησης (`Καλώς ήρθες` → `Το όχημά σου` → `Οδόμετρο` → `Άδειες` → `Έτοιμο`), επανεκκινήσιμος οποτεδήποτε από τις Ρυθμίσεις.
- **Χειριστήρια Χωρίς Πληκτρολόγιο (`TactileControls`)**:
  - Υβριδικά `AppSheet` modals (`CONTAINER_EXPAND` που ανοίγουν και κλείνουν συμμετρικά από το πεδίο που πατήσατε, και swipeable `BOTTOM_SHEET`).
  - `6-reel OdometerDrumPicker`, `RulerSliderView` (vernier ruler με fling & haptics), επιταχυνόμενα `−`/`+` steppers, `AlarmWheelPicker` για έτη, `HueColorSliderView` για custom χρώμα, smart chips (πρόσφατα συνεργεία, ιξώδες λαδιών) και προαιρετικό κουμπί `⌨` για ακριβή πληκτρολόγηση.
  - **`AppSnackbar` με `Αναίρεση` (Undo)** για γρήγορες καταχωρήσεις και διαγραφές.

---

### 4. Αυτόματη Καταγραφή GPS με Bluetooth (0% Μπαταρία σε Αναμονή)

<p align="center">
  <img src="docs/images/architecture-flow.png" alt="Αρχιτεκτονική αυτόματης καταγραφής GPS" width="100%" />
</p>

1. **Ξύπνημα μόνο στην οδήγηση**: Το `BluetoothWakeReceiver` και το Android 12+ `CompanionDeviceService` ενεργοποιούν τη διαδρομή αυτόματα σε σύνδεση `ACL_CONNECTED`, `A2DP` ή `HEADSET`. Η αποσύνδεση γίνεται **μόνο** σε `ACL_DISCONNECTED` ή απενεργοποίηση Bluetooth (ώστε μια κλήση hands-free να μην κόβει τη διαδρομή).
2. **Φιλτράρισμα θορύβου GPS (`DistanceFilter`)**: Απορρίπτει άκυρες μετρήσεις (`accuracy > 40m`, κίνηση `< 20m`, ταχύτητα `> 70 m/s`), υπολογίζει ζώνες ταχύτητας και εκτιμά `movingSeconds` ακόμα και σε τούνελ.
3. **Ανάκτηση διαδρομής μετά από διακοπή**: Αποθήκευση `ActiveTripCheckpoint` κάθε 30 δευτερόλεπτα ή 0,5 km — αν το σύστημα κλείσει την εφαρμογή, η διαδρομή ανακτάται με ασφάλεια στην επόμενη εκκίνηση.
4. **Αυτόματη στάθμευση**: Με τη λήξη της διαδρομής αποθηκεύονται οι τελευταίες συντεταγμένες για άνοιγμα με 1 πάτημα στους Χάρτες.
5. **Επαναλαμβανόμενοι έλεγχοι (6h)**: Το `MaintenanceAlarmScheduler` ελέγχει ημερομηνίες/έγγραφα/ηλικία ελαστικών & μπαταρίας ακόμα κι αν έχετε κλειστή την αυτόματη καταγραφή GPS.

> **Σημείωση για Android 11–14+:** Για πλήρως αθόρυβη αυτόματη έναρξη από το παρασκήνιο, οι Ρυθμίσεις (και το Onboarding) παρέχουν 2 κουμπιά μίας φοράς:
> - **Τοποθεσία: «Να επιτρέπεται πάντα»** (`ACCESS_BACKGROUND_LOCATION`)
> - **Μπαταρία: «Χωρίς περιορισμό»** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`)

---

## 🚙 Προσαρμογή ανά Τύπο Οχήματος

Το `DefaultMaintenanceItems.forVehicle(...)` και το `DefaultDocuments.forVehicle(...)` δημιουργούν αυτόματα το κατάλληλο πρόγραμμα:

| Τύπος καυσίμου | Ειδικές εργασίες συντήρησης | Κάρτες & έγγραφα |
| --- | --- | --- |
| **Βενζίνη** | Λάδια, φίλτρα, μπουζί, φρένα, υγρά φρένων, ψυκτικό, βαλβολίνες | Έλεγχος λαδιού • ΚΤΕΟ, ΚΕΚ, Ασφάλεια, Τέλη |
| **Βενζίνη / LPG** | Όλα τα παραπάνω + φίλτρα LPG (αέριας/υγρής), διάκενα βαλβίδων, **δεξαμενή 10ετίας** | Έλεγχος λαδιού • **Μετρητής γεμίσματος LPG** • ΚΤΕΟ, ΚΕΚ, Ασφάλεια, Τέλη |
| **Πετρέλαιο (Diesel)** | Λάδια, φίλτρο πετρελαίου, έλεγχος DPF / EGR, φρένα, ψυκτικό, βαλβολίνες | Έλεγχος λαδιού • ΚΤΕΟ, ΚΕΚ, Ασφάλεια, Τέλη |
| **Υβριδικό (Hybrid)** | Λάδια, **φίλτρο υβριδικής μπαταρίας**, μπουζί ιριδίου, ψυκτικό inverter | Έλεγχος λαδιού • ΚΤΕΟ, ΚΕΚ, Ασφάλεια, Τέλη |
| **Ηλεκτρικό (EV)** | Φίλτρο καμπίνας, φρένα, ανάρτηση/υαλοκαθαριστήρες, ψυκτικό μπαταρίας | *Χωρίς* κάρτα λαδιού • *Χωρίς* ΚΕΚ • ΚΤΕΟ, Ασφάλεια, Τέλη |

> Επιπλέον, για όλα τα οχήματα εκτός EV μπορείτε να επιλέξετε **Καδένα** ή **Ιμάντα χρονισμού** (με αυτόματη προσθήκη της εργασίας *Ιμάντας χρονισμού & αντλία νερού*).

---

## 📦 Εγκατάσταση & Ενημερώσεις

Η εφαρμογή διανέμεται σε δύο κανάλια που μπορούν να εγκατασταθούν **παράλληλα** στην ίδια συσκευή:

| Κανάλι | Package ID | Τρέχουσα έκδοση | APK |
| --- | --- | --- | --- |
| **Stable Release** | `gr.corolla.app` | [`v1.1.0`](https://github.com/Xilolos/CarMonitor/releases/latest) (`versionCode 16`) | Signed & R8 minified (`~512 KB`, `CarMonitor-v1.1.0-release.apk`) |
| **Debug Pre-release** | `gr.corolla.app.debug` | [`v1.1.0-debug`](https://github.com/Xilolos/CarMonitor/releases/tag/v1.1.0-debug) (`versionCode 16`) | Debug build για παράλληλες δοκιμές |

- **Εγκατάσταση**: Κατεβάστε το APK από το παραπάνω link, ανοίξτε το στο κινητό σας Android 10+ και επιτρέψτε την εγκατάσταση από αυτή την πηγή.
- **Ενσωματωμένος Auto-Updater (`AppUpdater`)**: Η εφαρμογή ελέγχει αυτόματα τις εκδόσεις του GitHub (ανά 6 ώρες) και χειροκίνητα από τις **Ρυθμίσεις → Δεδομένα & εφαρμογή → Έλεγχος ενημερώσεων**, κατεβάζει με ασφάλεια (HTTPS + έλεγχος υπογραφής ZIP/APK) και εγκαθιστά μέσω `PackageInstaller`.
  - Το κανάλι **Release** δέχεται μόνο stable εκδόσεις.
  - Το κανάλι **Debug** δέχεται τόσο debug pre-releases όσο και νεότερες stable εκδόσεις.

---

## 💾 Backup & Επαναφορά JSON

Από τις **Ρυθμίσεις → Δεδομένα & εφαρμογή**, μπορείτε να εξάγετε ή να επαναφέρετε όλα τα δεδομένα σας σε αρχείο JSON (`schemaVersion = 2`) μέσω του Android Storage Access Framework (SAF):

- Περιλαμβάνει **όλα τα οχήματα** (οδόμετρο, προφίλ, εμφάνιση & στυλ καντράν, συντηρήσεις, custom ελέγχους, έγγραφα, βιβλίο σέρβις, διαδρομές με τηλεμετρία ταχύτητας, λάδια, ελαστικά/μπαταρία, LPG, στάθμευση και επιλεγμένη συσκευή Bluetooth).
- **Πλήρης συμβατότητα προς τα πίσω**: Τα παλαιότερα `v1` backups (ενός οχήματος) εισάγονται κανονικά χωρίς απώλεια δεδομένων.
- Προστασία μεγέθους (`MAX_BACKUP_BYTES = 10 MB`) και fault-tolerant αποκωδικοποίηση ανά εγγραφή στο [`JsonCodec.kt`](app/src/main/java/gr/corolla/app/JsonCodec.kt).

---

## 🏗 Αρχιτεκτονική & Δομή Έργου

- **33 Kotlin αρχεία** σε [`app/src/main/java/gr/corolla/app/`](app/src/main/java/gr/corolla/app/) — **0 εξωτερικές runtime βιβλιοθήκες**.
- **5 pure JVM JUnit 4 test suites** σε [`app/src/test/java/gr/corolla/app/`](app/src/test/java/gr/corolla/app/) (**47/47 unit tests passed**).
- **Μηδέν XML layouts (`res/layout/`)**: Όλο το UI χτίζεται προγραμματικά σε Kotlin.
- **Thread safety & αντοχή σε ANR**: `synchronized(LOCK)` στο `PrefsRepository`, background IO via `AppExecutors`, απομονωμένα `SharedPreferences` ανά όχημα (`corolla_e110_prefs` για το default, `carmonitor_veh_<id>` για κάθε επιπλέον).

```text
CarMonitor/
├── app/src/main/java/gr/corolla/app/
│   ├── MainActivity.kt, AppDialogs.kt, UiTheme.kt
│   ├── OdometerView.kt, NavCarView.kt, TripChartView.kt
│   ├── AppMotion.kt, AppSheet.kt, TactileControls.kt
│   ├── OnboardingLogic.kt, OnboardingController.kt
│   ├── Model.kt, JsonCodec.kt, PrefsRepository.kt
│   ├── TrackingService.kt, TrackingState.kt, DistanceFilter.kt
│   ├── BluetoothHelper.kt, BluetoothWakeReceiver.kt, CompanionHelper.kt, CarCompanionService.kt, CarConnectionHandler.kt
│   ├── MaintenanceEvaluator.kt, MaintenanceChecker.kt, MaintenanceAlarmScheduler.kt, MaintenanceAlarmReceiver.kt
│   ├── NotificationHelper.kt, PermissionHelper.kt, BootReceiver.kt, AppExecutors.kt
│   └── AppUpdater.kt, UpdateInstallReceiver.kt, CorollaApp.kt
├── app/src/test/java/gr/corolla/app/
│   ├── AppUpdaterTest.kt (4 tests)
│   ├── DistanceFilterTest.kt (4 tests)
│   ├── JsonCodecTest.kt (11 tests)
│   ├── MaintenanceEvaluatorTest.kt (25 tests)
│   └── OnboardingLogicTest.kt (3 tests)
├── docs/images/       # Οπτικά showcases του README
├── DESIGN.md          # Design system & anti-AI-slop κανόνες
└── AGENTS.md          # Οδηγός συντήρησης & τεχνικό changelog
```

---

## 🛠 Build & Unit Tests (Για Προγραμματιστές)

### Προαπαιτούμενα
- **JDK 17** (απαιτείται από Gradle `8.7` / AGP `8.5.2`)
- **Android SDK 34** (`platforms;android-34`, `build-tools;34.0.0`)

### Εντολές Build & Test

```bash
export JAVA_HOME="/path/to/jdk-17"
export ANDROID_HOME="/path/to/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

# Εκτέλεση όλων των unit tests + παραγωγή Debug & Release APKs
./gradlew clean testDebugUnitTest assembleDebug assembleRelease --no-daemon --console=plain
```

### Προαιρετική Υπογραφή Release APK
Για signed release build, δημιουργήστε τοπικά (μην το κάνετε commit — είναι στο `.gitignore`) ένα αρχείο `keystore.properties` στη ρίζα του έργου:

```properties
storeFile=/path/to/carmonitor-release.jks
storePassword=...
keyAlias=carmonitor
keyPassword=...
```

Χωρίς `keystore.properties`, το release build υπογράφεται αυτόματα με το debug keystore για τοπικές δοκιμές. Το CI ([`.github/workflows/android-build.yml`](.github/workflows/android-build.yml)) εκτελεί αυτόματα όλα τα unit tests και ανεβάζει το Debug APK artifact σε κάθε push.

---

## 🔒 Άδειες Android & Απόρρητο

Το CarMonitor **δεν συλλέγει κανένα δεδομένο τηλεμετρίας**, δεν διαθέτει analytics SDK και έχει ορίσει `android:allowBackup="false"` στο manifest.

| Άδεια | Γιατί χρησιμοποιείται |
| --- | --- |
| `ACCESS_FINE_LOCATION` / `COARSE` | Υπολογισμός χιλιομέτρων διαδρομής, ταχύτητας και αποθήκευση θέσης στάθμευσης. |
| `ACCESS_BACKGROUND_LOCATION` | Αυτόματη έναρξη GPS όταν συνδέεται το Bluetooth ενώ η οθόνη είναι κλειστή. |
| `BLUETOOTH_CONNECT` *(ή `BLUETOOTH` σε API ≤ 30)* | Αναγνώριση της επιλεγμένης συσκευής Bluetooth του αυτοκινήτου. |
| `REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE` | Αξιόπιστο ξύπνημα σε Android 12+ όταν εμφανίζεται η συσκευή του οχήματος. |
| `POST_NOTIFICATIONS` | Ειδοποιήσεις συντήρησης, εγγράφων, LPG και ένδειξη ενεργής καταγραφής GPS. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Αποτρέπει το Android από το να διακόπτει την αυτόματη καταγραφή διαδρομής. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | Νόμιμη εκτέλεση καταγραφής GPS με μόνιμη ειδοποίηση όσο οδηγείτε. |
| `RECEIVE_BOOT_COMPLETED` | Επανασυγχρονισμός των υπενθυμίσεων συντήρησης μετά από επανεκκίνηση. |
| `INTERNET` & `REQUEST_INSTALL_PACKAGES` | Αποκλειστικά για τον έλεγχο και την εγκατάσταση ενημερώσεων από το GitHub Releases. |

---

<div align="center">

Δείτε επίσης: **[DESIGN.md](DESIGN.md)** • **[AGENTS.md](AGENTS.md)** • **[GitHub Releases](https://github.com/Xilolos/CarMonitor/releases)**

</div>
