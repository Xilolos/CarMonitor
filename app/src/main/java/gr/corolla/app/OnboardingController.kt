package gr.corolla.app

import android.Manifest
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.time.LocalDate

class OnboardingController(
    private val activity: Activity,
    private val p: ThemePalette,
    private val prefs: PrefsRepository,
    private val callbacks: HostCallbacks
) {

    interface HostCallbacks {
        fun requestRuntimePermissions(permissions: Array<String>)
        fun requestBackgroundLocation()
        fun requestIgnoreBatteryOptimization()
        fun openAppSettings()
        fun pickBluetoothDevice(anchor: View)
        fun associateCompanionDevice()
        fun onFinished(completed: Boolean)
    }

    val rootView: LinearLayout

    private val topBar: LinearLayout
    private val progressViews = ArrayList<View>(OnboardingStep.values().size)
    private val stepCounterText: TextView
    private val skipBtn: TextView
    private val errorBanner: TextView
    private val scrollView: ScrollView
    private val stepHost: LinearLayout
    private val footer: LinearLayout
    private val backBtn: Button
    private val nextBtn: Button

    private var showing = false
    private var isFirstRun = true
    private var currentStep = OnboardingStep.WELCOME
    private val requestedPerms = mutableSetOf<String>()

    private var topInset = 0
    private var bottomInset = 0
    private var leftInset = 0
    private var rightInset = 0

    // Draft state for Step 1 (VEHICLE)
    private var draftMake = ""
    private var draftModel = ""
    private var draftYear = ""
    private var draftEngine = ""
    private var draftFuel = FuelType.PETROL
    private var draftTiming = TimingType.CHAIN
    private var draftApplySchedule = true
    private var makeInputRef: EditText? = null
    private var modelInputRef: EditText? = null
    private var engineInputRef: EditText? = null
    private var yearWheelRef: TactileControls.WheelPickerController? = null
    private var yearsArray: Array<String> = emptyArray()

    // Draft state for Step 2 (ODOMETER)
    private var draftOdoStyle = OdometerStyle.MECHANICAL
    private var draftOdoKm = 0.0
    private var odoDrumRef: TactileControls.OdometerDrumController? = null

    init {
        rootView = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Top bar: 5 progress pills + step counter + Skip
        topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }
        val pillsRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(activity, 8)
            }
        }
        val steps = OnboardingStep.values()
        steps.forEachIndexed { idx, _ ->
            val pill = View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, UiTheme.dp(activity, 4), 1f).apply {
                    if (idx < steps.lastIndex) marginEnd = UiTheme.dp(activity, 6)
                }
            }
            progressViews.add(pill)
            pillsRow.addView(pill)
        }
        topBar.addView(pillsRow)

        val metaRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        stepCounterText = TextView(activity).apply {
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        skipBtn = TextView(activity).apply {
            text = "Παράλειψη"
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minHeight = UiTheme.dp(activity, 40)
            background = UiTheme.rippleBg(activity, Color.TRANSPARENT, 8)
            setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 6), UiTheme.dp(activity, 6), UiTheme.dp(activity, 6))
            setOnClickListener {
                AppMotion.tickHaptic(this)
                if (isFirstRun) {
                    prefs.setOnboardingCompleted(true)
                }
                dismiss(animated = true)
                callbacks.onFinished(completed = false)
            }
        }
        metaRow.addView(stepCounterText)
        metaRow.addView(skipBtn)
        topBar.addView(metaRow)

        // Inline error banner
        errorBanner = TextView(activity).apply {
            setTextColor(p.overdueColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            background = UiTheme.roundedRect(activity, p.overdueSoftBg, 10)
            val pad = UiTheme.dp(activity, 12)
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                val h = UiTheme.dp(activity, 16)
                marginStart = h
                marginEnd = h
                bottomMargin = UiTheme.dp(activity, 6)
            }
        }

        // Scrollable step body
        stepHost = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView = ScrollView(activity).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            addView(
                stepHost,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }

        // Hairline + sticky bottom footer
        val footerHairline = View(activity).apply {
            setBackgroundColor(p.cardBorder)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(activity, 1)
            )
        }
        footer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(p.navBarBg)
        }
        backBtn = UiTheme.createButton(activity, p, "Πίσω").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 10)
            }
            setOnClickListener {
                AppMotion.tickHaptic(this)
                goToPreviousStep()
            }
        }
        nextBtn = UiTheme.createButton(activity, p, "Ξεκινάμε", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.8f)
            setOnClickListener { onPrimaryClicked() }
        }
        footer.addView(backBtn)
        footer.addView(nextBtn)

        rootView.addView(topBar)
        rootView.addView(errorBanner)
        rootView.addView(scrollView)
        rootView.addView(footerHairline)
        rootView.addView(footer)
        applyPaddingFromInsets()
    }

    fun show(initialStep: Int = 0, isFirstRun: Boolean) {
        this.isFirstRun = isFirstRun
        val profile = prefs.getVehicleProfile()
        draftMake = profile.make
        draftModel = profile.model
        draftYear = profile.year
        draftEngine = profile.engine
        draftFuel = profile.fuelType
        draftTiming = profile.timingType
        draftApplySchedule = isFirstRun
        draftOdoStyle = prefs.getAppAppearance().odometerStyle
        draftOdoKm = prefs.getOdometerKm()

        currentStep = OnboardingStep.fromIndex(initialStep)
        showing = true
        rootView.visibility = View.VISIBLE
        rootView.alpha = 1f
        rootView.translationY = 0f
        renderCurrentStep(animate = false, direction = 1)
    }

    fun dismiss(animated: Boolean) {
        if (!showing) return
        showing = false
        rootView.animate().cancel()
        if (!animated || !AppMotion.animationsEnabled(activity)) {
            rootView.visibility = View.GONE
            return
        }
        rootView.animate()
            .alpha(0f)
            .translationY(UiTheme.dp(activity, 24).toFloat())
            .setDuration(200L)
            .setInterpolator(AppMotion.ACCELERATE_EXIT)
            .withEndAction {
                rootView.visibility = View.GONE
                rootView.alpha = 1f
                rootView.translationY = 0f
            }
            .start()
    }

    fun isShowing(): Boolean = showing

    fun currentStepIndex(): Int = currentStep.index

    fun handleBackPressed(): Boolean {
        if (!showing) return false
        return if (currentStep.index > 0) {
            goToPreviousStep()
            true
        } else if (!isFirstRun) {
            dismiss(animated = true)
            callbacks.onFinished(completed = false)
            true
        } else {
            false
        }
    }

    fun recordPermissionRequested(perms: Array<out String>) {
        perms.forEach { requestedPerms.add(it) }
    }

    fun refreshLiveStatus() {
        if (!showing) return
        if (currentStep == OnboardingStep.PERMISSIONS || currentStep == OnboardingStep.BLUETOOTH) {
            renderCurrentStep(animate = false, direction = 0)
        }
    }

    fun applyInsets(top: Int, bottom: Int, left: Int, right: Int) {
        topInset = top
        bottomInset = bottom
        leftInset = left
        rightInset = right
        applyPaddingFromInsets()
    }

    private fun applyPaddingFromInsets() {
        val sidePad = UiTheme.dp(activity, 18)
        topBar.setPadding(
            sidePad + leftInset,
            UiTheme.dp(activity, 12) + topInset,
            sidePad + rightInset,
            UiTheme.dp(activity, 8)
        )
        stepHost.setPadding(
            sidePad + leftInset,
            UiTheme.dp(activity, 6),
            sidePad + rightInset,
            UiTheme.dp(activity, 24)
        )
        footer.setPadding(
            sidePad + leftInset,
            UiTheme.dp(activity, 12),
            sidePad + rightInset,
            UiTheme.dp(activity, 14) + bottomInset
        )
    }

    private fun goToPreviousStep() {
        if (currentStep.index <= 0) return
        captureDraftInputsIfVisible()
        clearError()
        currentStep = OnboardingStep.fromIndex(currentStep.index - 1)
        renderCurrentStep(animate = true, direction = -1)
    }

    private fun onPrimaryClicked() {
        clearError()
        when (currentStep) {
            OnboardingStep.WELCOME -> {
                AppMotion.tickHaptic(nextBtn)
                currentStep = OnboardingStep.VEHICLE
                renderCurrentStep(animate = true, direction = 1)
            }
            OnboardingStep.VEHICLE -> {
                captureDraftInputsIfVisible()
                if (draftMake.isBlank() && draftModel.isBlank()) {
                    showError("Συμπληρώστε τουλάχιστον μάρκα ή μοντέλο οχήματος.")
                    return
                }
                val display = listOf(draftMake, draftModel).filter { it.isNotBlank() }.joinToString(" ")
                val currentProfile = prefs.getVehicleProfile()
                val updated = currentProfile.copy(
                    displayName = display,
                    make = draftMake,
                    model = draftModel,
                    modelSpec = display,
                    year = draftYear,
                    engine = draftEngine,
                    fuelType = draftFuel,
                    timingType = if (draftFuel == FuelType.ELECTRIC) TimingType.NONE else draftTiming,
                    fuel = draftFuel.label
                )
                prefs.applyVehicleSetup(
                    profile = updated,
                    applyRecommendedSchedule = draftApplySchedule
                )
                AppMotion.confirmHaptic(nextBtn)
                currentStep = OnboardingStep.ODOMETER
                renderCurrentStep(animate = true, direction = 1)
            }
            OnboardingStep.ODOMETER -> {
                captureDraftInputsIfVisible()
                prefs.setOdometerKm(draftOdoKm)
                val app = prefs.getAppAppearance()
                prefs.saveAppAppearance(app.copy(odometerStyle = draftOdoStyle))
                AppMotion.confirmHaptic(nextBtn)
                currentStep = OnboardingStep.PERMISSIONS
                renderCurrentStep(animate = true, direction = 1)
            }
            OnboardingStep.PERMISSIONS -> {
                AppMotion.tickHaptic(nextBtn)
                currentStep = OnboardingStep.BLUETOOTH
                renderCurrentStep(animate = true, direction = 1)
            }
            OnboardingStep.BLUETOOTH -> {
                prefs.setVehicleConfigured(true)
                prefs.setOnboardingCompleted(true)
                AppMotion.confirmHaptic(nextBtn)
                dismiss(animated = true)
                callbacks.onFinished(completed = true)
            }
        }
    }

    private fun captureDraftInputsIfVisible() {
        if (currentStep == OnboardingStep.VEHICLE) {
            makeInputRef?.let { draftMake = it.text?.toString()?.trim().orEmpty() }
            modelInputRef?.let { draftModel = it.text?.toString()?.trim().orEmpty() }
            engineInputRef?.let { draftEngine = it.text?.toString()?.trim().orEmpty() }
            yearWheelRef?.let { w ->
                val idx = w.getValue()
                if (idx in yearsArray.indices) draftYear = yearsArray[idx]
            }
        } else if (currentStep == OnboardingStep.ODOMETER) {
            odoDrumRef?.let { draftOdoKm = it.getKm() }
        }
    }

    private fun renderCurrentStep(animate: Boolean, direction: Int) {
        progressViews.forEachIndexed { idx, view ->
            val activeOrDone = idx <= currentStep.index
            view.background = UiTheme.roundedRect(
                activity,
                if (activeOrDone) p.accent else p.cardBorder,
                2
            )
        }
        stepCounterText.text = "Βήμα ${currentStep.index + 1} / ${OnboardingStep.values().size} • ${currentStep.title}"
        skipBtn.visibility = if (currentStep == OnboardingStep.BLUETOOTH) View.INVISIBLE else View.VISIBLE

        backBtn.visibility = if (currentStep == OnboardingStep.WELCOME) View.GONE else View.VISIBLE
        nextBtn.text = when (currentStep) {
            OnboardingStep.WELCOME -> "Ξεκινάμε"
            OnboardingStep.BLUETOOTH -> "Ολοκλήρωση"
            else -> "Συνέχεια"
        }

        stepHost.removeAllViews()
        when (currentStep) {
            OnboardingStep.WELCOME -> buildWelcomeStep(stepHost)
            OnboardingStep.VEHICLE -> buildVehicleStep(stepHost)
            OnboardingStep.ODOMETER -> buildOdometerStep(stepHost)
            OnboardingStep.PERMISSIONS -> buildPermissionsStep(stepHost)
            OnboardingStep.BLUETOOTH -> buildBluetoothStep(stepHost)
        }

        scrollView.scrollTo(0, 0)
        if (animate) {
            AppMotion.animateTabEntrance(stepHost, direction)
        }
    }

    // -------------------------------------------------------------------------
    // Step 1: Welcome
    // -------------------------------------------------------------------------

    private fun buildWelcomeStep(body: LinearLayout) {
        val heroBadge = FrameLayout(activity).apply {
            background = UiTheme.roundedRect(activity, p.accentSoftBg, 28)
            val sz = UiTheme.dp(activity, 56)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = UiTheme.dp(activity, 6)
                bottomMargin = UiTheme.dp(activity, 14)
            }
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_notification)
                setColorFilter(p.accent)
                layoutParams = FrameLayout.LayoutParams(UiTheme.dp(activity, 28), UiTheme.dp(activity, 28), Gravity.CENTER)
            })
        }
        body.addView(heroBadge)

        body.addView(TextView(activity).apply {
            text = "Καλώς ήρθες στο CarMonitor"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, UiTheme.dp(activity, 6))
        })
        body.addView(TextView(activity).apply {
            text = "Ο ψηφιακός φάκελος και μετρητής χιλιομέτρων για κάθε αυτοκίνητο — χωρίς λογαριασμούς και διαφημίσεις."
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
            setPadding(UiTheme.dp(activity, 6), 0, UiTheme.dp(activity, 6), UiTheme.dp(activity, 16))
        })

        // Live preview odometer hero
        body.addView(OdometerView(activity).apply {
            setVisuals(OdometerStyle.MECHANICAL, p)
            setOdometer(128_450.0, 0.0, gpsActive = false, animate = false)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(activity, 118)
            ).apply {
                bottomMargin = UiTheme.dp(activity, 18)
            }
        })

        val surface = UiTheme.createGroupedSurface(activity, p, bottomMarginDp = 12)
        val features = listOf(
            "Αυτόματη καταγραφή χιλιομέτρων" to "Ξεκινάει μόνη της όταν συνδέεται το Bluetooth του αυτοκινήτου, καταναλώνει 0% μπαταρία εκτός οδήγησης και θυμάται πού πάρκαρες.",
            "Συντήρηση, έγγραφα & έλεγχοι" to "Υπενθυμίσεις για λάδια, σέρβις, ΚΤΕΟ, ασφάλεια, ελαστικά, LPG και όσους δικούς σου περιοδικούς ελέγχους θέλεις.",
            "Απόλυτη ιδιωτικότητα" to "Όλα τα δεδομένα μένουν τοπικά στο κινητό σου, με εύκολη εξαγωγή και επαναφορά αντιγράφου JSON."
        )
        features.forEachIndexed { idx, (title, desc) ->
            if (idx > 0) surface.addView(UiTheme.insetDivider(activity, p))
            surface.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                val padH = UiTheme.dp(activity, 16)
                val padV = UiTheme.dp(activity, 14)
                setPadding(padH, padV, padH, padV)
                addView(LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(UiTheme.statusDot(activity, p.accent, 8))
                    addView(TextView(activity).apply {
                        text = title
                        setTextColor(p.textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                })
                addView(TextView(activity).apply {
                    text = desc
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
                    setPadding(UiTheme.dp(activity, 20), UiTheme.dp(activity, 4), 0, 0)
                })
            })
        }
        body.addView(surface)
    }

    // -------------------------------------------------------------------------
    // Step 2: Vehicle Setup
    // -------------------------------------------------------------------------

    private fun buildVehicleStep(body: LinearLayout) {
        body.addView(stepTitle("Το αυτοκίνητό σου"))
        body.addView(stepSubtitle("Δημιούργησε το προφίλ σου ώστε το πρόγραμμα σέρβις και τα έγγραφα να ταιριάζουν ακριβώς στο όχημά σου."))

        val maxYear = LocalDate.now().year.coerceAtLeast(2026)
        yearsArray = Array(maxYear - 1979) { (maxYear - it).toString() }
        val initYearIdx = yearsArray.indexOf(draftYear.trim()).takeIf { it >= 0 }
            ?: (yearsArray.indexOf("2018").takeIf { it >= 0 } ?: 0)

        val makeInput = TactileControls.createStyledInput(activity, p, "π.χ. Toyota, VW, Peugeot", draftMake)
        val modelInput = TactileControls.createStyledInput(activity, p, "π.χ. Golf, 208, i20", draftModel)
        val engineInput = TactileControls.createStyledInput(activity, p, "π.χ. 1.0 TSI, 1.5 dCi (προαιρετικό)", draftEngine)
        makeInputRef = makeInput
        modelInputRef = modelInput
        engineInputRef = engineInput

        body.addView(fieldLabel("Δημοφιλείς μάρκες"))
        val popularMakes = listOf("Toyota", "VW", "Peugeot", "Hyundai", "BMW", "Opel", "Ford", "Fiat", "Kia", "Mercedes", "Nissan", "Tesla")
        val makeChips = mutableMapOf<String, TextView>()
        fun refreshMakeChips() {
            val typed = makeInput.text?.toString()?.trim().orEmpty()
            makeChips.forEach { (m, tv) -> styleChip(tv, m.equals(typed, ignoreCase = true)) }
        }
        body.addView(buildChipGrid(popularMakes, 4) { makeName ->
            makeChip(makeName, makeName.equals(draftMake, ignoreCase = true)) {
                makeInput.setText(makeName)
                makeInput.setSelection(makeName.length)
                refreshMakeChips()
            }.also { makeChips[makeName] = it }
        })

        body.addView(fieldLabel("Μάρκα"))
        body.addView(makeInput)
        body.addView(fieldLabel("Μοντέλο"))
        body.addView(modelInput)

        val yearWheel = TactileControls.createAlarmWheelPicker(
            context = activity,
            p = p,
            label = "Έτος κυκλοφορίας",
            displayValues = yearsArray,
            initialIndex = initYearIdx,
            wheelHeightDp = 104
        )
        yearWheelRef = yearWheel
        body.addView(yearWheel.view.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 8)
            }
        })

        body.addView(fieldLabel("Τύπος καυσίμου"))
        val fuelChips = mutableMapOf<FuelType, TextView>()
        val timingLabel = fieldLabel("Χρονισμός κινητήρα")
        val timingChips = mutableMapOf<TimingType, TextView>()
        lateinit var timingGrid: LinearLayout
        val previewBox = TextView(activity).apply {
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
            background = UiTheme.roundedRect(activity, p.cardBg, 14, p.cardBorder, 1)
            val pad = UiTheme.dp(activity, 14)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 10)
            }
        }

        fun refreshFuelAndTiming() {
            fuelChips.forEach { (ft, tv) -> styleChip(tv, ft == draftFuel) }
            val isEv = draftFuel == FuelType.ELECTRIC
            timingLabel.visibility = if (isEv) View.GONE else View.VISIBLE
            timingGrid.visibility = if (isEv) View.GONE else View.VISIBLE
            if (isEv) draftTiming = TimingType.NONE
            else if (draftTiming == TimingType.NONE) draftTiming = TimingType.CHAIN
            timingChips.forEach { (tt, tv) -> styleChip(tv, tt == draftTiming) }
            previewBox.text = "Τι θα ρυθμιστεί αυτόματα:\n" + OnboardingLogic.buildSchedulePreviewSummary(draftFuel, draftTiming)
        }

        body.addView(buildChipGrid(FuelType.values().toList(), 3) { ft ->
            makeChip(ft.shortLabel, ft == draftFuel) {
                draftFuel = ft
                refreshFuelAndTiming()
            }.also { fuelChips[ft] = it }
        })
        timingGrid = buildChipGrid(listOf(TimingType.CHAIN, TimingType.BELT), 2) { tt ->
            makeChip(tt.label, tt == draftTiming) {
                draftTiming = tt
                refreshFuelAndTiming()
            }.also { timingChips[tt] = it }
        }
        body.addView(timingLabel)
        body.addView(timingGrid)
        body.addView(fieldLabel("Κινητήρας (προαιρετικό)"))
        body.addView(engineInput)
        body.addView(previewBox)
        refreshFuelAndTiming()

        val swRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiTheme.dp(activity, 52)
            setPadding(UiTheme.dp(activity, 2), UiTheme.dp(activity, 10), UiTheme.dp(activity, 2), 0)
            addView(TextView(activity).apply {
                text = "Εφαρμογή προτεινόμενου προγράμματος & εγγράφων"
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(activity, 8)
                }
            })
            addView(Switch(activity).apply {
                isChecked = draftApplySchedule
                UiTheme.styleSwitch(this, p)
                setOnCheckedChangeListener { v, checked ->
                    AppMotion.tickHaptic(v)
                    draftApplySchedule = checked
                }
            })
        }
        body.addView(swRow)
    }

    // -------------------------------------------------------------------------
    // Step 3: Odometer & Style
    // -------------------------------------------------------------------------

    private fun buildOdometerStep(body: LinearLayout) {
        body.addView(stepTitle("Οδόμετρο & στυλ"))
        body.addView(stepSubtitle("Βάλε τα πραγματικά χιλιόμετρα του καντράν σου και διάλεξε το στυλ που σου αρέσει."))

        val liveOdo = OdometerView(activity).apply {
            setVisuals(draftOdoStyle, p)
            setOdometer(draftOdoKm, 0.0, gpsActive = false, animate = false)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(activity, 120)
            ).apply {
                bottomMargin = UiTheme.dp(activity, 14)
            }
        }
        body.addView(liveOdo)

        body.addView(fieldLabel("Στυλ οδομέτρου"))
        val styleChips = mutableMapOf<OdometerStyle, TextView>()
        body.addView(buildChipGrid(OdometerStyle.values().toList(), 2) { os ->
            makeChip(os.label, os == draftOdoStyle) {
                if (draftOdoStyle != os) {
                    draftOdoStyle = os
                    styleChips.forEach { (s, tv) -> styleChip(tv, s == draftOdoStyle) }
                    AppMotion.animateOdometerStyleChange(liveOdo) {
                        liveOdo.setVisuals(draftOdoStyle, p)
                    }
                }
            }.also { styleChips[os] = it }
        })

        body.addView(fieldLabel("Τρέχοντα χιλιόμετρα καντράν"))
        val drum = TactileControls.createOdometerDrumPicker(
            context = activity,
            p = p,
            initialKm = draftOdoKm,
            titleLabel = "ODO • ΑΡΧΙΚΑ ΧΙΛΙΟΜΕΤΡΑ",
            wheelHeightDp = 122,
            onChanged = { km ->
                draftOdoKm = km
                liveOdo.setOdometer(km, 0.0, gpsActive = false, animate = false)
            }
        )
        odoDrumRef = drum
        body.addView(drum.view)
    }

    // -------------------------------------------------------------------------
    // Step 4: Permissions (Sequential + Clear Rationale)
    // -------------------------------------------------------------------------

    private fun buildPermissionsStep(body: LinearLayout) {
        body.addView(stepTitle("Απαραίτητες άδειες"))
        body.addView(stepSubtitle("Δες ξεκάθαρα γιατί χρειάζεται η καθεμία. Κάθε άδεια μένει τοπικά στη συσκευή σου."))

        val fine = PermissionHelper.hasFineLocation(activity)
        val bgLoc = PermissionHelper.hasBackgroundLocation(activity)
        val needsBt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val btOk = PermissionHelper.hasBluetoothConnect(activity)
        val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val notifOk = PermissionHelper.hasNotificationPermission(activity)
        val batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(activity)
        val hasBtDevice = !prefs.getCarBtAddress().isNullOrBlank()

        val readiness = OnboardingLogic.evaluateReadiness(
            hasFineLocation = fine,
            hasBgLocation = bgLoc,
            hasBluetoothConnect = btOk,
            needsBluetoothPerm = needsBt,
            hasNotifications = notifOk,
            needsNotifPerm = needsNotif,
            ignoringBatteryOpt = batteryOk,
            hasCarBtDevice = hasBtDevice
        )

        val statusCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.roundedRect(activity, p.cardBg, 14, p.cardBorder, 1)
            val pad = UiTheme.dp(activity, 14)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(activity, 12)
            }
            addView(TextView(activity).apply {
                text = readiness.summaryText
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(activity, 10)
                }
            })
            val badgeOk = readiness.grantedCount == readiness.totalCount
            addView(
                UiTheme.createBadge(
                    activity,
                    "${readiness.grantedCount} / ${readiness.totalCount}",
                    if (badgeOk) p.okColor else p.soonColor,
                    if (badgeOk) p.okSoftBg else p.soonSoftBg
                )
            )
        }
        body.addView(statusCard)

        val missingBasic = PermissionHelper.missingRuntimePermissions(activity)
        if (missingBasic.isNotEmpty()) {
            body.addView(UiTheme.createButton(activity, p, "Παροχή βασικών αδειών", primary = true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = UiTheme.dp(activity, 12)
                }
                setOnClickListener {
                    AppMotion.tickHaptic(this)
                    callbacks.requestRuntimePermissions(missingBasic)
                }
            })
        }

        val group = UiTheme.createGroupedSurface(activity, p, bottomMarginDp = 12)
        val rows = ArrayList<View>()

        rows.add(buildPermRow(
            title = "Ακριβής τοποθεσία (GPS)",
            why = "Για να μετράει τα πραγματικά χιλιόμετρα της διαδρομής και να αποθηκεύει τη θέση στάθμευσης.",
            granted = fine,
            enabled = true,
            permKey = Manifest.permission.ACCESS_FINE_LOCATION,
            onAction = {
                val perm = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                if (isPermanentlyDenied(Manifest.permission.ACCESS_FINE_LOCATION)) {
                    callbacks.openAppSettings()
                } else {
                    callbacks.requestRuntimePermissions(perm)
                }
            }
        ))

        if (needsBt) {
            rows.add(buildPermRow(
                title = "Bluetooth (Κοντινές συσκευές)",
                why = "Για να καταλαβαίνει πότε μπαίνεις και βγαίνεις από το αυτοκίνητο και να μη σπαταλάει μπαταρία.",
                granted = btOk,
                enabled = true,
                permKey = Manifest.permission.BLUETOOTH_CONNECT,
                onAction = {
                    if (isPermanentlyDenied(Manifest.permission.BLUETOOTH_CONNECT)) {
                        callbacks.openAppSettings()
                    } else {
                        callbacks.requestRuntimePermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
                    }
                }
            ))
        }

        if (needsNotif) {
            rows.add(buildPermRow(
                title = "Ειδοποιήσεις",
                why = "Για υπενθυμίσεις σέρβις, ΚΤΕΟ, ασφάλειας, ελαστικών, υγραερίου και την ένδειξη ενεργής καταγραφής.",
                granted = notifOk,
                enabled = true,
                permKey = Manifest.permission.POST_NOTIFICATIONS,
                onAction = {
                    if (isPermanentlyDenied(Manifest.permission.POST_NOTIFICATIONS)) {
                        callbacks.openAppSettings()
                    } else {
                        callbacks.requestRuntimePermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    }
                }
            ))
        }

        rows.add(buildPermRow(
            title = "Τοποθεσία «Να επιτρέπεται πάντα»",
            why = if (fine) {
                "Απαραίτητο στο Android 11+ ώστε η καταγραφή να ξεκινά αυτόματα με το Bluetooth ακόμα κι αν η εφαρμογή είναι κλειστή."
            } else {
                "Δώσε πρώτα την «Ακριβή τοποθεσία (GPS)» παραπάνω για να ενεργοποιηθεί αυτό το βήμα."
            },
            granted = bgLoc,
            enabled = fine,
            permKey = Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            onAction = {
                if (isPermanentlyDenied(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
                    callbacks.openAppSettings()
                } else {
                    callbacks.requestBackgroundLocation()
                }
            }
        ))

        rows.add(buildPermRow(
            title = "Μπαταρία: Χωρίς περιορισμό",
            why = "Εμποδίζει το Android να διακόπτει την καταγραφή GPS στη μέση μιας διαδρομής.",
            granted = batteryOk,
            enabled = true,
            permKey = null,
            onAction = { callbacks.requestIgnoreBatteryOptimization() }
        ))

        rows.forEachIndexed { idx, v ->
            if (idx > 0) group.addView(UiTheme.insetDivider(activity, p))
            group.addView(v)
        }
        body.addView(group)

        body.addView(TextView(activity).apply {
            text = "Μπορείς να συνεχίσεις και χωρίς όλες τις άδειες — η χειροκίνητη καταγραφή και το πρόγραμμα σέρβις λειτουργούν πάντα."
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
            setPadding(UiTheme.dp(activity, 4), 0, UiTheme.dp(activity, 4), 0)
        })
    }

    private fun buildPermRow(
        title: String,
        why: String,
        granted: Boolean,
        enabled: Boolean,
        permKey: String?,
        onAction: () -> Unit
    ): LinearLayout {
        val permDenied = permKey != null && !granted && enabled && isPermanentlyDenied(permKey)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padH = UiTheme.dp(activity, 16)
            val padV = UiTheme.dp(activity, 13)
            setPadding(padH, padV, padH, padV)
            alpha = if (enabled || granted) 1f else 0.58f

            val top = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(UiTheme.statusDot(activity, if (granted) p.okColor else p.soonColor, 8))
            top.addView(TextView(activity).apply {
                text = title
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(activity, 8)
                }
            })

            val actionLabel = when {
                granted -> "✓ Έτοιμο"
                permDenied -> "Ρυθμίσεις"
                permKey == Manifest.permission.ACCESS_BACKGROUND_LOCATION || permKey == null -> "Ρύθμιση"
                else -> "Παροχή"
            }
            val actionView = TextView(activity).apply {
                text = actionLabel
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = UiTheme.dp(activity, 34)
                setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 5), UiTheme.dp(activity, 12), UiTheme.dp(activity, 5))
                if (granted) {
                    setTextColor(p.okColor)
                    background = UiTheme.roundedRect(activity, p.okSoftBg, 16)
                } else {
                    setTextColor(p.accentText)
                    background = UiTheme.rippleBg(activity, p.accent, 16)
                    if (enabled) {
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            AppMotion.tickHaptic(this)
                            onAction()
                        }
                    }
                }
            }
            top.addView(actionView)
            addView(top)

            addView(TextView(activity).apply {
                text = why
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
                setPadding(UiTheme.dp(activity, 20), UiTheme.dp(activity, 5), 0, 0)
            })
        }
    }

    private fun isPermanentlyDenied(permission: String): Boolean {
        return permission in requestedPerms && !activity.shouldShowRequestPermissionRationale(permission)
    }

    // -------------------------------------------------------------------------
    // Step 5: Bluetooth Auto-Tracking & Summary
    // -------------------------------------------------------------------------

    private fun buildBluetoothStep(body: LinearLayout) {
        body.addView(stepTitle("Αυτόματη καταγραφή"))
        body.addView(stepSubtitle("Επίλεξε τη συσκευή Bluetooth του αυτοκινήτου σου (ή άλλαξέ την όποτε θες από τις Ρυθμίσεις)."))

        val btAddr = prefs.getCarBtAddress()
        val btName = prefs.getCarBtName()
        val fine = PermissionHelper.hasFineLocation(activity)
        val btRows = ArrayList<View>()

        btRows.add(
            UiTheme.createListRowAnchored(
                activity, p,
                title = "Συσκευή Bluetooth αυτοκινήτου",
                subtitle = btAddr?.let { "${btName ?: it} ($it)" } ?: "Πάτησε για επιλογή (προαιρετικό)",
                trailingText = if (btAddr != null) "Αλλαγή" else "Επιλογή",
                trailingColor = p.accent,
                statusDotColor = if (btAddr != null) p.okColor else p.unknownColor
            ) { v ->
                callbacks.pickBluetoothDevice(v)
            }
        )

        btRows.add(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiTheme.dp(activity, 56)
            setPadding(UiTheme.dp(activity, 16), UiTheme.dp(activity, 10), UiTheme.dp(activity, 16), UiTheme.dp(activity, 10))
            addView(TextView(activity).apply {
                text = "Αυτόματη έναρξη με Bluetooth"
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(activity, 8)
                }
            })
            addView(Switch(activity).apply {
                UiTheme.styleSwitch(this, p)
                isChecked = prefs.isTrackingEnabled() && fine
                setOnCheckedChangeListener { v, checked ->
                    if (checked && !PermissionHelper.hasFineLocation(activity)) {
                        isChecked = false
                        showError("Χρειάζεται πρώτα η άδεια τοποθεσίας GPS (προηγούμενο βήμα).")
                        return@setOnCheckedChangeListener
                    }
                    AppMotion.tickHaptic(v)
                    prefs.setTrackingEnabled(checked)
                    CompanionHelper.syncObservation(activity)
                    MaintenanceAlarmScheduler.syncSchedule(activity)
                    if (checked) CarConnectionHandler.startIfCarAlreadyConnected(activity)
                    refreshLiveStatus()
                }
            })
        })

        if (CompanionHelper.isSupported(activity) && btAddr != null) {
            val associated = CompanionHelper.isDeviceAssociated(activity, btAddr)
            btRows.add(
                UiTheme.createListRow(
                    activity, p,
                    title = "Αξιόπιστο ξύπνημα (Companion)",
                    subtitle = if (associated) "Ενεργό για το $btName" else "Προτείνεται σε Android 12+ για σταθερή εκκίνηση",
                    trailingText = if (associated) "Ενεργό" else "Ρύθμιση",
                    trailingColor = if (associated) p.okColor else p.accent,
                    statusDotColor = if (associated) p.okColor else p.soonColor
                ) {
                    callbacks.associateCompanionDevice()
                }
            )
        }

        val btGroup = UiTheme.createGroupedSurface(activity, p, bottomMarginDp = 16)
        btRows.forEachIndexed { idx, v ->
            if (idx > 0) btGroup.addView(UiTheme.insetDivider(activity, p))
            btGroup.addView(v)
        }
        body.addView(btGroup)

        // Summary card
        body.addView(UiTheme.sectionHeaderRow(activity, p, "Σύνοψη ρύθμισης"))
        val profile = prefs.getVehicleProfile()
        val app = prefs.getAppAppearance()
        val ready = PermissionHelper.isReadyForSilentAutoStart(activity) && btAddr != null
        val summaryGroup = UiTheme.createGroupedSurface(activity, p, bottomMarginDp = 12)
        val summaryRows = listOf(
            UiTheme.createListRow(
                activity, p,
                title = "Όχημα",
                subtitle = "${profile.resolvedDisplayName()} • ${profile.subtitleLine()}",
                showChevron = false
            ),
            UiTheme.createListRow(
                activity, p,
                title = "Οδόμετρο",
                subtitle = "Στυλ: ${app.odometerStyle.label}",
                trailingText = MaintenanceEvaluator.formatKmWhole(prefs.getOdometerKm()),
                trailingColor = p.textPrimary,
                showChevron = false
            ),
            UiTheme.createListRow(
                activity, p,
                title = "Αυτόματη καταγραφή",
                subtitle = if (ready) "Όλα έτοιμα για silent auto-start" else "Μπορείς να το ολοκληρώσεις αργότερα από τις Ρυθμίσεις",
                trailingText = if (ready) "Έτοιμο" else "Χειροκίνητο",
                trailingColor = if (ready) p.okColor else p.soonColor,
                statusDotColor = if (ready) p.okColor else p.soonColor,
                showChevron = false
            )
        )
        summaryRows.forEachIndexed { idx, v ->
            if (idx > 0) summaryGroup.addView(UiTheme.insetDivider(activity, p))
            summaryGroup.addView(v)
        }
        body.addView(summaryGroup)
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun showError(msg: String) {
        errorBanner.text = msg
        errorBanner.visibility = View.VISIBLE
        AppMotion.tickHaptic(errorBanner)
    }

    private fun clearError() {
        errorBanner.visibility = View.GONE
    }

    private fun stepTitle(text: String): TextView {
        return TextView(activity).apply {
            this.text = text
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, UiTheme.dp(activity, 4), 0, UiTheme.dp(activity, 6))
        }
    }

    private fun stepSubtitle(text: String): TextView {
        return TextView(activity).apply {
            this.text = text
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 14))
        }
    }

    private fun fieldLabel(text: String): TextView {
        return TextView(activity).apply {
            this.text = text
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, UiTheme.dp(activity, 10), 0, UiTheme.dp(activity, 4))
        }
    }

    private fun makeChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(activity).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isClickable = true
            isFocusable = true
            setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 9), UiTheme.dp(activity, 6), UiTheme.dp(activity, 9))
            setOnClickListener {
                AppMotion.tickHaptic(this)
                onClick()
            }
        }.also { styleChip(it, selected) }
    }

    private fun styleChip(tv: TextView, selected: Boolean) {
        tv.background = if (selected) {
            UiTheme.roundedRect(activity, p.accent, 10)
        } else {
            UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
        }
        tv.setTextColor(if (selected) p.accentText else p.secondaryBtnText)
        tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun <T> buildChipGrid(items: List<T>, columns: Int, buildView: (T) -> View): LinearLayout {
        val grid = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 4)
                bottomMargin = UiTheme.dp(activity, 6)
            }
        }
        items.chunked(columns).forEach { chunk ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = UiTheme.dp(activity, 6)
                }
            }
            chunk.forEachIndexed { idx, item ->
                val v = buildView(item)
                v.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < columns - 1) marginEnd = UiTheme.dp(activity, 6)
                }
                row.addView(v)
            }
            repeat(columns - chunk.size) {
                row.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) })
            }
            grid.addView(row)
        }
        return grid
    }
}
