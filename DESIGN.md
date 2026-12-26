# CarMonitor — Design System & Anti-Slop Guardrails (`DESIGN.md`)

Mode: **Operate** (automotive utility / daily vehicle companion). Restraint, clarity, speed of comprehension, and zero surprise.

---

## 1. Visual Principles (Zero AI Slop)

### Banned Patterns (Never Introduce These)
- **NO colored left-edge accent bars (`accentBar`)** on cards or rows. That is the #1 "AI-generated dashboard" tell.
- **NO card soup / nested cards inside cards** (`roundedRect` inside `roundedRect` inside `roundedRect`). Flatten every list into a single grouped surface separated by `1dp` inset hairline dividers.
- **NO 3-button stacks per list row** (`Έγινε` + `Επεξεργασία` + `Διαγραφή` repeated 12 times in a row). Show scannable rows; reveal actions inside a clean in-place Action Sheet on tap.
- **NO badge spam / all-caps eyebrow clutter** above every section or card. Use normal sentence-case section headers (`15sp` bold) and reserve pills strictly for active state (e.g. live GPS recording).
- **NO decorative accent overload.** Use `palette.accent` ONLY for the single primary action per view, active tab/segment indicator, or live active states.
- **NO silent tab teleporting.** Tapping a row or alert must either open its detail/action sheet in place or navigate to a clearly labelled screen (like `← Ρυθμίσεις`).
- **NO unrequested setup walls on the Home screen.** One-time Bluetooth/permission setup lives in `Ρυθμίσεις`; Home shows only a quiet 1-line link when action is actually needed.

---

## 2. Surface & Elevation Hierarchy

1. **Canvas background** (`palette.bg`): calm neutral matte surface.
2. **Grouped list surface** (`UiTheme.createGroupedSurface`): single level, `16dp` corner radius, `palette.cardBg`, hairline `1dp` `palette.cardBorder`, **zero inner padding** so row ripples bleed edge to edge.
3. **Row dividers** (`UiTheme.insetDivider`): `1dp` hairline (`palette.cardBorder`, ~70% opacity) inset `16dp` from the start edge.
4. **Hero instrument exception**: `OdometerView` sits directly on the canvas (no outer bordered card wrapping it) because its own metallic/glass housing IS the surface.

---

## 3. Semantic Status Vocabulary

- Quiet **`8dp` circular status dot** (never a thick vertical bar or loud multi-word pill on every row):
  - Overdue: `palette.overdueColor`
  - Soon: `palette.soonColor`
  - OK: `palette.okColor`
  - Unknown / Unset: `palette.unknownColor`
- Right-aligned concise metric (`-320 km`, `1.200 km`, `18 ημ.`, `120,00 €`, `—`) in `13sp` bold.
- Subtle right chevron (`›`) signalling the row opens an in-place detail/action sheet.

---

## 4. Touch Targets, Spacing & Typography

- Minimum interactive touch target: **`48×48dp`** for icon buttons (`ic_settings`, `ic_back`) and **`56dp`** min height for grouped list rows.
- Outer horizontal screen gutter: **`16dp`**.
- Section gap: **`18–20dp`** top margin before each section header.
- Typography (system sans, `sp` units only, sentence case):
  - App bar title: `18sp` bold
  - Section header: `15sp` bold (`palette.textPrimary`)
  - Row title: `15sp` bold (`palette.textPrimary`)
  - Row subtitle: `12.5sp` regular (`palette.textSecondary`, max 2 lines)
  - Trailing metric: `13sp` bold (single line)
  - Inline action link: `13.5sp` bold (`palette.accent`)

---

## 5. Information Architecture (IA)

Top App Bar:
- Left: Vehicle icon + Name/Subtitle `▾` (tap -> `Τα οχήματά μου` garage switcher sheet anchored to the trigger: instant switch, `+ Προσθήκη νέου αυτοκινήτου`, or `Στοιχεία & επεξεργασία τρέχοντος`)
- Right: Live `Καταγραφή` badge *(only when GPS is recording for the active vehicle)* + **`48×48dp` Settings Gear (`ic_settings`)**

Dedicated Full Screen — **`Ρυθμίσεις`** (`← Ρυθμίσεις`, honors system Back):
1. `Όχημα` (Οχήματα / Εναλλαγή, Στοιχεία, Οδηγός νέου οχήματος, Οδηγός αρχικής ρύθμισης, Όριο ειδοποίησης, Πρότυπο σέρβις)
2. `Αυτόματη καταγραφή` (Συσκευή Bluetooth, Αυτόματη έναρξη switch, Companion, Άδειες συστήματος)
3. `Εμφάνιση & οδόμετρο` (Στυλ οδομέτρου, Θέμα/χρώμα/επιφάνεια)
4. `Δεδομένα & εφαρμογή` (Εξαγωγή/Επαναφορά JSON, Έλεγχος ενημερώσεων GitHub)

Bottom Navigation (4 clear destinations, zero buried 3-way sub-tabs):
1. **`Αρχική`** — Hero `OdometerView` + compact Drive Bar + `Επισκόπηση` (Στάθμευση, LPG if applicable, Τελευταία διαδρομή) + conditional `Χρειάζεται προσοχή` (opens in-place action sheets).
2. **`Συντήρηση`** — `Γρήγοροι έλεγχοι` (+ `Προσθήκη` for custom periodic checks; built-ins: Λάδι if non-EV, Ελαστικά, Μπαταρία 12V, Υγραέριο LPG if applicable) + `Πρόγραμμα σέρβις` (includes 10-year LPG tank expiry for LPG vehicles; flat grouped rows -> hybrid sheets).
3. **`Διαδρομές`** — Period chart + 3-col animated inline KPI strip + `Διαδρομές | Αναλυτικά` toggle (flat trip history rows vs route/speed analytics).
4. **`Αρχείο`** — `Έγγραφα & λήξεις` + `Βιβλίο σέρβις & έξοδα` (flat grouped rows -> hybrid sheets).

---

## 6. Motion, Hybrid Sheets & Tactile Controls (v2.2.0)

- **Directional Tab & Screen Motion (`AppMotion.kt`)**:
  - Bottom tabs slide & crossfade directionally (`210ms`, `DECELERATE_EMPHASIZED`) with a single gliding top accent indicator (`220ms`, `FAST_OUT_SLOW_IN`) and subtle icon pop.
  - Segmented controls slide a single active pill behind labels (`200ms`).
  - `← Ρυθμίσεις` uses directional slide + fade (`220ms`).
  - All motion respects Android's `ANIMATOR_DURATION_SCALE` (Remove Animations).
- **Hybrid Integrated Sheets (`AppSheet.kt`)**:
  - **`CONTAINER_EXPAND`** for quick edits, row actions, details, and confirmations: expands visually from the exact tapped `anchor: View` coordinates (`240ms`) and collapses back (`175ms`).
  - **`BOTTOM_SHEET`** for richer multi-field editors: bottom-anchored `24dp` top corners, drag handle, swipe-down dismiss, and sticky `Ακύρωση` / `Αποθήκευση` footer.
  - **`AppSnackbar`** replaces transient `Toast` confirmations with Undo (`Αναίρεση`) support for 1-tap logs and deletions.
- **Keyboard-Free Tactile Inputs (`TactileControls.kt`)**:
  - Prefer `RulerSliderView` (horizontal vernier ruler with fling & haptics), press-and-hold accelerating `Stepper`, `AlarmWheelPicker` (year/discrete), reusable 6-reel `OdometerDrumPicker`, `HueColorSliderView`, and smart history/preset chips over raw numeric `EditText`s. Keep a subtle `⌨` fallback toggle for exact rare values.
- **Playful Companion (`NavCarView.kt`, v2.3.0)**:
  - Compact theme-colored (`palette.accent`) cartoony car riding the `1dp` hairline road right above the 4-tab bottom bar (hidden in `← Ρυθμίσεις`). Driven by an underdamped spring-damper physics loop (stops cleanly when settled), with launch wheelie/nose-dip, squash & stretch, spinning spokes, smoke puffs, headlights, brake lights, bright white reverse lights when going backward, and tap-to-honk bounce. Honors `ANIMATOR_DURATION_SCALE`.
- **Guided Onboarding (`OnboardingController.kt`, v2.4.0)**:
  - Full-screen 5-step first-run flow (`Καλώς ήρθες` → `Το όχημά σου` → `Οδόμετρο` → `Άδειες` → `Έτοιμο`) using 5 horizontal progress pills, `Παράλειψη` escape hatch, flat grouped rationale cards, keyboard-free tactile controls, and sticky `Πίσω`/`Συνέχεια` footer. Re-launchable anytime from `Ρυθμίσεις → Όχημα → Οδηγός αρχικής ρύθμισης`.
- **Multi-Vehicle Garage (`showGarageSwitcherSheet` / `showAddVehicleSheet`, v1.1.0)**:
  - Each vehicle owns its own `VehicleProfile`, odometer, `OdometerStyle`, `AppAppearance` accent, maintenance schedule, custom checks, documents, service log, trips, parking spot, LPG/oil/tires/battery state, Bluetooth device, and auto-tracking flag.
  - Garage switcher opens in-place from the top-left header (`CONTAINER_EXPAND`) with each vehicle's own accent dot, odometer style, km, and overdue/soon status summary. New-vehicle sheet defaults to a different odometer style and accent preset than the active vehicle so switching feels unmistakably distinct.
