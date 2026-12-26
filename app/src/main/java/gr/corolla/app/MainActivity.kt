package gr.corolla.app

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

class MainActivity : Activity(), TrackingState.Listener {

    private data class NavTabView(
        val container: LinearLayout,
        val icon: ImageView,
        val label: TextView
    )

    private lateinit var prefs: PrefsRepository
    private lateinit var palette: ThemePalette

    // Shell views
    private lateinit var mainHeader: LinearLayout
    private lateinit var settingsHeader: LinearLayout
    private lateinit var mainScroll: ScrollView
    private lateinit var settingsScroll: ScrollView
    private lateinit var navCarView: NavCarView
    private lateinit var bottomBar: FrameLayout
    private lateinit var onboardingController: OnboardingController
    private var isOnboardingOpen = false
    private var onboardingStep = 0
    private lateinit var navIndicatorPill: View
    private lateinit var snackbarHost: FrameLayout

    private lateinit var tabHome: LinearLayout
    private lateinit var tabMaintenance: LinearLayout
    private lateinit var tabTrips: LinearLayout
    private lateinit var tabArchive: LinearLayout
    private val tabViews = ArrayList<NavTabView>(4)
    private var currentTab = 0
    private var isSettingsOpen = false
    private var lastBottomInset = 0

    // Main header
    private lateinit var headerTitleView: TextView
    private lateinit var headerSubtitleView: TextView
    private lateinit var headerLiveBadge: TextView

    // Tab 1: Home (Αρχική)
    private lateinit var odometerView: OdometerView
    private lateinit var odometerStyleLink: TextView
    private lateinit var odometerHintView: TextView
    private lateinit var driveDot: View
    private lateinit var driveStatusText: TextView
    private lateinit var driveActionBtn: Button
    private lateinit var homePermNoticeRow: LinearLayout
    private lateinit var homeOverviewGroup: LinearLayout
    private lateinit var homeAttentionHeader: View
    private lateinit var homeAttentionGroup: LinearLayout

    // Tab 2: Maintenance (Συντήρηση)
    private lateinit var checksGroup: LinearLayout
    private lateinit var maintSummaryText: TextView
    private lateinit var maintItemsGroup: LinearLayout

    // Tab 3: Trips (Διαδρομές)
    private var tripsSubTab = 0
    private var tripChartMode = 0
    private var selectedTripEpochDay: Long = LocalDate.now().toEpochDay()
    private var tripHistoryScope = 0
    private var lastDayOrderedTrips: List<TripRecord> = emptyList()
    private var lastWeekMondayEpochDay: Long = 0L
    private var lastMonthSpanStarts: List<Long> = emptyList()
    private var lastYearValue: Int = 0
    private lateinit var updateTripPeriodSeg: (Int) -> Unit
    private lateinit var tripPrevBtn: TextView
    private lateinit var tripNextBtn: TextView
    private lateinit var tripPeriodNavLabel: TextView
    private lateinit var tripResetTodayLink: TextView
    private lateinit var tripChartView: TripChartView
    private lateinit var kpiKmValue: TextView
    private lateinit var kpiCountValue: TextView
    private lateinit var kpiAvgSpeedValue: TextView
    private lateinit var tripsHistorySection: LinearLayout
    private lateinit var tripsAnalyticsSection: LinearLayout
    private lateinit var tripScopeToggle: TextView
    private lateinit var clearTripsLink: TextView
    private lateinit var tripHistorySummaryView: TextView
    private lateinit var tripsListGroup: LinearLayout
    private lateinit var routeMixText: TextView
    private lateinit var routeBarTrack: LinearLayout
    private lateinit var routeCityFill: View
    private lateinit var routeSuburbanFill: View
    private lateinit var routeHighwayFill: View
    private lateinit var speedMixText: TextView
    private lateinit var speedBarTrack: LinearLayout
    private lateinit var speedLowFill: View
    private lateinit var speedMidFill: View
    private lateinit var speedHighFill: View
    private lateinit var periodMetricsGroup: LinearLayout
    private lateinit var overallMetricsGroup: LinearLayout
    private lateinit var cityTipBanner: TextView

    // Tab 4: Archive (Αρχείο)
    private lateinit var documentsGroup: LinearLayout
    private lateinit var serviceCostSummaryView: TextView
    private lateinit var serviceLogGroup: LinearLayout

    // Dedicated Settings screen
    private lateinit var settingsVehicleGroup: LinearLayout
    private lateinit var settingsTrackingGroup: LinearLayout
    private lateinit var settingsPermDetailBox: LinearLayout
    private lateinit var settingsAppearanceGroup: LinearLayout
    private lateinit var settingsDataGroup: LinearLayout
    private var permissionsExpanded = false

    private var suppressSwitchCallback = false
    private var lastPermissionNotice: String? = null
    private var maintenanceTabDirty = false
    private var autoUpdateCheckStarted = false
    private var updateCheckInFlight = false
    private var updateStatusNote: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PrefsRepository(this)
        prefs.ensureDefaultsSeeded()
        val intentVehicleId = intent?.getStringExtra(EXTRA_VEHICLE_ID)
        if (!intentVehicleId.isNullOrBlank() && intentVehicleId != prefs.getActiveVehicleId()) {
            prefs.setActiveVehicleId(intentVehicleId)
            intent?.removeExtra(EXTRA_VEHICLE_ID)
        }
        val appearance = prefs.getAppAppearance()
        val themeRes = when (appearance.themeMode) {
            ThemeModePref.LIGHT -> R.style.AppTheme_Light
            ThemeModePref.DARK -> R.style.AppTheme_Dark
            ThemeModePref.SYSTEM -> R.style.AppTheme
        }
        setTheme(themeRes)
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannels(this)
        palette = UiTheme.palette(this, appearance)

        savedInstanceState?.let {
            val today = LocalDate.now().toEpochDay()
            currentTab = it.getInt(STATE_CURRENT_TAB, 0).coerceIn(0, 3)
            isSettingsOpen = it.getBoolean(STATE_SETTINGS_OPEN, false)
            tripsSubTab = it.getInt(STATE_TRIPS_SUB_TAB, 0).coerceIn(0, 1)
            tripChartMode = it.getInt(STATE_TRIP_CHART_MODE, 0).coerceIn(0, 3)
            selectedTripEpochDay = it.getLong(STATE_TRIP_ANCHOR_DAY, today).coerceAtMost(today)
            tripHistoryScope = it.getInt(STATE_TRIP_HISTORY_SCOPE, 0).coerceIn(0, 1)
            permissionsExpanded = it.getBoolean(STATE_PERMS_EXPANDED, false)
            isOnboardingOpen = it.getBoolean(STATE_ONBOARDING_OPEN, false)
            onboardingStep = it.getInt(STATE_ONBOARDING_STEP, 0).coerceIn(0, OnboardingStep.values().lastIndex)
        }

        setContentView(buildRootLayout())
        configureSystemBars()
        selectTab(currentTab, animate = false)
        applySettingsVisibility(animate = false)
        refreshAllUi()
        handleAutoStartIntent(intent)

        if (isOnboardingOpen) {
            onboardingController.show(onboardingStep, isFirstRun = !prefs.isOnboardingCompleted())
        } else if (savedInstanceState == null && !prefs.isOnboardingCompleted()) {
            isOnboardingOpen = true
            onboardingStep = 0
            onboardingController.show(0, isFirstRun = true)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_CURRENT_TAB, currentTab)
        outState.putBoolean(STATE_SETTINGS_OPEN, isSettingsOpen)
        outState.putInt(STATE_TRIPS_SUB_TAB, tripsSubTab)
        outState.putInt(STATE_TRIP_CHART_MODE, tripChartMode)
        outState.putLong(STATE_TRIP_ANCHOR_DAY, selectedTripEpochDay)
        outState.putInt(STATE_TRIP_HISTORY_SCOPE, tripHistoryScope)
        outState.putBoolean(STATE_PERMS_EXPANDED, permissionsExpanded)
        val obOpen = ::onboardingController.isInitialized && onboardingController.isShowing()
        outState.putBoolean(STATE_ONBOARDING_OPEN, obOpen)
        outState.putInt(STATE_ONBOARDING_STEP, if (obOpen) onboardingController.currentStepIndex() else 0)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::onboardingController.isInitialized && onboardingController.handleBackPressed()) {
            return
        }
        if (isSettingsOpen) {
            closeSettings()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoStartIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        TrackingState.addListener(this)
        if (PermissionHelper.isReadyForSilentAutoStart(this)) {
            prefs.setLastAutoStartIssue(null)
        }
        val appCtx = applicationContext
        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(appCtx) }
        CompanionHelper.syncObservation(this)
        MaintenanceAlarmScheduler.syncSchedule(this)
        CarConnectionHandler.startIfCarAlreadyConnected(this)
        refreshAllUi()
        if (::onboardingController.isInitialized && onboardingController.isShowing()) {
            onboardingController.refreshLiveStatus()
        }

        if (!autoUpdateCheckStarted && !(::onboardingController.isInitialized && onboardingController.isShowing())) {
            autoUpdateCheckStarted = true
            AppUpdater.checkForUpdateAsync(this, force = false) { result ->
                if (isFinishing || isDestroyed) return@checkForUpdateAsync
                if (::onboardingController.isInitialized && onboardingController.isShowing()) return@checkForUpdateAsync
                if (result is UpdateCheckResult.UpdateAvailable) {
                    AppDialogs.showUpdateAvailableDialog(
                        activity = this,
                        p = palette,
                        prefs = prefs,
                        release = result.release,
                        allowSkip = true
                    )
                }
            }
        }
    }

    override fun onPause() {
        TrackingState.removeListener(this)
        super.onPause()
    }

    override fun onStateChanged(snapshot: TrackingSnapshot) {
        renderTrackingSnapshot(snapshot)
    }

    override fun onOdometerUpdated(odometerKm: Double) {
        renderOdometer()
        renderHomeOverviewAndAttention()
        if (currentTab == 1) {
            maintenanceTabDirty = false
            renderMaintenanceTab()
        } else {
            maintenanceTabDirty = true
        }
    }

    override fun onDataChanged() {
        refreshAllUi()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_BG_LOCATION) {
            val bgGranted = PermissionHelper.hasBackgroundLocation(this)
            lastPermissionNotice = if (bgGranted) {
                null
            } else {
                "Επιλέξτε «Ρυθμίσεις Android» → Άδειες → Τοποθεσία → «Να επιτρέπεται πάντα»."
            }
            refreshAllUi()
            if (::onboardingController.isInitialized && onboardingController.isShowing()) {
                onboardingController.refreshLiveStatus()
            }
            return
        }
        if (requestCode != REQ_PERMISSIONS) return

        val deniedLabels = ArrayList<String>()
        for (i in permissions.indices) {
            val granted = i < grantResults.size && grantResults[i] == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                when (permissions[i]) {
                    Manifest.permission.ACCESS_FINE_LOCATION -> deniedLabels.add("Τοποθεσία GPS")
                    Manifest.permission.BLUETOOTH_CONNECT -> deniedLabels.add("Bluetooth")
                    Manifest.permission.POST_NOTIFICATIONS -> deniedLabels.add("Ειδοποιήσεις")
                }
            }
        }
        lastPermissionNotice = if (deniedLabels.isEmpty()) {
            null
        } else {
            "Δεν δόθηκαν άδειες: ${deniedLabels.joinToString(", ")}."
        }
        if (prefs.isTrackingEnabled() && !PermissionHelper.hasFineLocation(this)) {
            prefs.setTrackingEnabled(false)
            CompanionHelper.syncObservation(this)
            MaintenanceAlarmScheduler.syncSchedule(this)
        }
        refreshAllUi()
        if (::onboardingController.isInitialized && onboardingController.isShowing()) {
            onboardingController.refreshLiveStatus()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            REQ_COMPANION -> handleCompanionActivityResult(data)
            REQ_EXPORT_BACKUP -> data.data?.let { writeBackupToUri(it) }
            REQ_IMPORT_BACKUP -> data.data?.let { readAndConfirmBackupFromUri(it) }
        }
    }

    private fun handleCompanionActivityResult(data: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val info = data.getParcelableExtra(
                CompanionDeviceManager.EXTRA_ASSOCIATION,
                AssociationInfo::class.java
            )
            if (info != null) {
                onCompanionAssociated(info.deviceMacAddress?.toString(), info.displayName?.toString())
                return
            }
        }
        @Suppress("DEPRECATION")
        val rawExtra: Parcelable? = data.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE)
        val device: BluetoothDevice? = when (rawExtra) {
            is BluetoothDevice -> rawExtra
            is ScanResult -> rawExtra.device
            else -> null
        }
        if (device != null) {
            val safeName = try { device.name } catch (_: SecurityException) { null }
            val safeAddress = try { device.address } catch (_: SecurityException) { null }
            onCompanionAssociated(safeAddress, safeName)
        }
    }

    private fun handleAutoStartIntent(intent: Intent?) {
        val targetVehicleId = intent?.getStringExtra(EXTRA_VEHICLE_ID)
        if (!targetVehicleId.isNullOrBlank()) {
            intent.removeExtra(EXTRA_VEHICLE_ID)
            if (targetVehicleId != prefs.getActiveVehicleId() && prefs.setActiveVehicleId(targetVehicleId)) {
                CompanionHelper.syncObservation(this)
                MaintenanceAlarmScheduler.syncSchedule(this)
                recreate()
                @Suppress("DEPRECATION")
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                return
            }
        }
        if (intent?.getBooleanExtra(EXTRA_AUTO_START_DRIVE, false) != true) return
        intent.removeExtra(EXTRA_AUTO_START_DRIVE)
        if (isSettingsOpen) closeSettings()
        selectTab(0)
        if (!PermissionHelper.hasFineLocation(this)) {
            lastPermissionNotice = "Χρειάζεται άδεια ακριβούς τοποθεσίας για καταγραφή GPS."
            openSettings(expandPermissions = true)
            requestMissingRuntimePermissions()
            return
        }
        if (!TrackingState.current.gpsActive) {
            val started = TrackingService.startSafely(
                this,
                TrackingService.ACTION_BT_DRIVE_START,
                vehicleId = prefs.getActiveVehicleId()
            )
            Toast.makeText(
                this,
                if (started) "Ξεκίνησε η καταγραφή GPS." else "Αδυναμία έναρξης GPS.",
                Toast.LENGTH_SHORT
            ).show()
        }
        refreshAllUi()
    }

    private fun configureSystemBars() {
        try {
            window.statusBarColor = palette.headerBg
            window.navigationBarColor = palette.navBarBg
        } catch (_: Throwable) {
        }
        val decor = window.decorView
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            decor.post {
                try {
                    val controller = decor.windowInsetsController ?: window.insetsController
                    val lightFlags = if (palette.isDark) 0 else {
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    }
                    controller?.setSystemBarsAppearance(
                        lightFlags,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    )
                } catch (_: Throwable) {
                }
            }
        } else if (!palette.isDark) {
            try {
                @Suppress("DEPRECATION")
                decor.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            } catch (_: Throwable) {
            }
        }
    }

    // -------------------------------------------------------------------------
    // Root Shell & Navigation
    // -------------------------------------------------------------------------

    private fun buildRootLayout(): View {
        val rootFrame = FrameLayout(this).apply {
            setBackgroundColor(palette.bg)
        }
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        mainHeader = buildMainHeader()
        settingsHeader = buildSettingsHeader()
        val headerHairline = View(this).apply {
            setBackgroundColor(palette.cardBorder)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 1)
            )
        }

        mainScroll = ScrollView(this).apply {
            setBackgroundColor(palette.bg)
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val contentHost = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tabHome = buildHomeTab()
        tabMaintenance = buildMaintenanceTab()
        tabTrips = buildTripsTab()
        tabArchive = buildArchiveTab()
        contentHost.addView(tabHome)
        contentHost.addView(tabMaintenance)
        contentHost.addView(tabTrips)
        contentHost.addView(tabArchive)
        mainScroll.addView(
            contentHost,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        settingsScroll = ScrollView(this).apply {
            setBackgroundColor(palette.bg)
            isFillViewport = true
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val settingsHost = buildSettingsScreen()
        settingsScroll.addView(
            settingsHost,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        navCarView = NavCarView(this).apply {
            setPalette(palette)
            setTabCount(4)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        bottomBar = buildBottomBar()

        val sidePad = UiTheme.dp(this, 16)
        val topPad = UiTheme.dp(this, 12)
        val barSidePad = UiTheme.dp(this, 6)
        mainHeader.setPadding(sidePad, UiTheme.dp(this, 8), UiTheme.dp(this, 6), UiTheme.dp(this, 8))
        settingsHeader.setPadding(UiTheme.dp(this, 6), UiTheme.dp(this, 8), sidePad, UiTheme.dp(this, 8))
        contentHost.setPadding(sidePad, topPad, sidePad, UiTheme.dp(this, 24))
        settingsHost.setPadding(sidePad, topPad, sidePad, UiTheme.dp(this, 28))
        bottomBar.setPadding(barSidePad, UiTheme.dp(this, 4), barSidePad, UiTheme.dp(this, 6))
        navCarView.setHorizontalPadding(barSidePad)

        snackbarHost = FrameLayout(this).apply {
            tag = AppSnackbar.HOST_TAG
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                marginStart = sidePad
                marginEnd = sidePad
                bottomMargin = UiTheme.dp(this@MainActivity, 102)
            }
        }

        rootFrame.setOnApplyWindowInsetsListener { _, insets ->
            val topInset: Int
            val bottomInset: Int
            val leftInset: Int
            val rightInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(WindowInsets.Type.systemBars())
                topInset = sys.top; bottomInset = sys.bottom; leftInset = sys.left; rightInset = sys.right
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
                @Suppress("DEPRECATION")
                leftInset = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                rightInset = insets.systemWindowInsetRight
            }
            lastBottomInset = bottomInset
            mainHeader.setPadding(sidePad + leftInset, UiTheme.dp(this, 8) + topInset, UiTheme.dp(this, 6) + rightInset, UiTheme.dp(this, 8))
            settingsHeader.setPadding(UiTheme.dp(this, 6) + leftInset, UiTheme.dp(this, 8) + topInset, sidePad + rightInset, UiTheme.dp(this, 8))
            contentHost.setPadding(sidePad + leftInset, topPad, sidePad + rightInset, UiTheme.dp(this, 24))
            settingsHost.setPadding(sidePad + leftInset, topPad, sidePad + rightInset, UiTheme.dp(this, 28) + bottomInset)
            bottomBar.setPadding(barSidePad + leftInset, UiTheme.dp(this, 4), barSidePad + rightInset, UiTheme.dp(this, 6) + bottomInset)
            navCarView.setHorizontalPadding(barSidePad + leftInset, barSidePad + rightInset)
            if (::onboardingController.isInitialized) {
                onboardingController.applyInsets(topInset, bottomInset, leftInset, rightInset)
            }
            (snackbarHost.layoutParams as FrameLayout.LayoutParams).apply {
                marginStart = sidePad + leftInset
                marginEnd = sidePad + rightInset
                bottomMargin = UiTheme.dp(this@MainActivity, if (isSettingsOpen) 16 else 102) + bottomInset
            }
            snackbarHost.requestLayout()
            insets
        }

        onboardingController = OnboardingController(
            activity = this,
            p = palette,
            prefs = prefs,
            callbacks = object : OnboardingController.HostCallbacks {
                override fun requestRuntimePermissions(permissions: Array<String>) {
                    val filtered = permissions.filterNot { it == Manifest.permission.ACCESS_BACKGROUND_LOCATION }
                    if (filtered.isEmpty()) return
                    val arr = filtered.toTypedArray()
                    onboardingController.recordPermissionRequested(arr)
                    requestPermissions(arr, REQ_PERMISSIONS)
                }

                override fun requestBackgroundLocation() {
                    if (!PermissionHelper.hasFineLocation(this@MainActivity)) {
                        requestRuntimePermissions(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                        return
                    }
                    if (PermissionHelper.hasBackgroundLocation(this@MainActivity)) {
                        onboardingController.refreshLiveStatus()
                        return
                    }
                    val bgArr = arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    onboardingController.recordPermissionRequested(bgArr)
                    try {
                        requestPermissions(bgArr, REQ_BG_LOCATION)
                    } catch (_: Throwable) {
                        openAppSettings()
                    }
                }

                override fun requestIgnoreBatteryOptimization() = requestIgnoreBatteryOptimizations()
                override fun openAppSettings() = this@MainActivity.openAppSettings()
                override fun pickBluetoothDevice(anchor: View) = onPickBluetoothClicked(anchor)
                override fun associateCompanionDevice() = onAssociateCompanionClicked()
                override fun onFinished(completed: Boolean) {
                    isOnboardingOpen = false
                    onboardingStep = 0
                    refreshAllUi()
                    if (completed) {
                        AppSnackbar.show(this@MainActivity, palette, "Όλα έτοιμα! Καλές διαδρομές!")
                    }
                }
            }
        )

        outer.addView(mainHeader)
        outer.addView(settingsHeader)
        outer.addView(headerHairline)
        outer.addView(mainScroll)
        outer.addView(settingsScroll)
        outer.addView(navCarView)
        outer.addView(bottomBar)
        rootFrame.addView(outer)
        rootFrame.addView(onboardingController.rootView)
        rootFrame.addView(snackbarHost)
        return rootFrame
    }

    private fun buildMainHeader(): LinearLayout {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.headerBg)
            minimumHeight = UiTheme.dp(this@MainActivity, 58)
        }

        val vehicleTrigger = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 10)
            setPadding(UiTheme.dp(this@MainActivity, 2), UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { v ->
                openGarageSwitcher(v)
            }
        }
        vehicleTrigger.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_notification)
            setColorFilter(palette.accent)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this@MainActivity, 24), UiTheme.dp(this@MainActivity, 24)).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 10)
            }
        })
        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerTitleView = TextView(this).apply {
            setTextColor(palette.headerText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerSubtitleView = TextView(this).apply {
            setTextColor(palette.headerSubtext)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleStack.addView(headerTitleView)
        titleStack.addView(headerSubtitleView)
        vehicleTrigger.addView(titleStack)

        headerLiveBadge = UiTheme.createBadge(this, "GPS", palette.okColor, palette.okSoftBg).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 4)
            }
        }

        val gearSize = UiTheme.dp(this, 48)
        val settingsBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = "Ρυθμίσεις"
            background = UiTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 24)
            layoutParams = LinearLayout.LayoutParams(gearSize, gearSize)
            setOnClickListener { openSettings() }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_settings)
                setColorFilter(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this@MainActivity, 22), UiTheme.dp(this@MainActivity, 22))
            })
        }

        header.addView(vehicleTrigger)
        header.addView(headerLiveBadge)
        header.addView(settingsBtn)
        return header
    }

    private fun buildSettingsHeader(): LinearLayout {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.headerBg)
            minimumHeight = UiTheme.dp(this@MainActivity, 58)
            visibility = View.GONE
        }
        val backSize = UiTheme.dp(this, 48)
        header.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = "Πίσω"
            background = UiTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 24)
            layoutParams = LinearLayout.LayoutParams(backSize, backSize)
            setOnClickListener { closeSettings() }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_back)
                setColorFilter(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this@MainActivity, 22), UiTheme.dp(this@MainActivity, 22))
            })
        })
        header.addView(TextView(this).apply {
            text = "Ρυθμίσεις"
            setTextColor(palette.headerText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(UiTheme.dp(this@MainActivity, 6), 0, 0, 0)
        })
        return header
    }

    private fun buildBottomBar(): FrameLayout {
        val bar = FrameLayout(this).apply {
            setBackgroundColor(palette.navBarBg)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        navIndicatorPill = View(this).apply {
            background = UiTheme.roundedRect(this@MainActivity, palette.accent, 2)
            layoutParams = FrameLayout.LayoutParams(
                UiTheme.dp(this@MainActivity, 28),
                UiTheme.dp(this@MainActivity, 3),
                Gravity.TOP or Gravity.START
            )
        }
        val defs = listOf(
            "Αρχική" to R.drawable.ic_tab_car,
            "Συντήρηση" to R.drawable.ic_tab_service,
            "Διαδρομές" to R.drawable.ic_tab_trips,
            "Αρχείο" to R.drawable.ic_tab_folder
        )
        tabViews.clear()
        defs.forEachIndexed { idx, (label, iconRes) ->
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                minimumHeight = UiTheme.dp(this@MainActivity, 52)
                setPadding(UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 10), UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { v ->
                    if (currentTab != idx) {
                        AppMotion.tickHaptic(v)
                        selectTab(idx, animate = true)
                    }
                }
            }
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this@MainActivity, 20), UiTheme.dp(this@MainActivity, 20)).apply {
                    bottomMargin = UiTheme.dp(this@MainActivity, 2)
                }
            }
            val tv = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            }
            container.addView(icon)
            container.addView(tv)
            tabViews.add(NavTabView(container, icon, tv))
            row.addView(container)
        }
        bar.addView(row)
        bar.addView(navIndicatorPill)
        bar.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if ((right - left) != (oldRight - oldLeft)) {
                moveNavIndicator(currentTab, animate = false)
            }
        }
        return bar
    }

    private fun moveNavIndicator(index: Int, animate: Boolean) {
        if (!::bottomBar.isInitialized || !::navIndicatorPill.isInitialized) return
        val innerW = bottomBar.width - bottomBar.paddingLeft - bottomBar.paddingRight
        if (innerW <= 0) {
            bottomBar.post { moveNavIndicator(index, false) }
            return
        }
        val tabW = innerW.toFloat() / 4f
        val pillW = navIndicatorPill.layoutParams.width.toFloat()
        val targetX = index * tabW + (tabW - pillW) * 0.5f
        navIndicatorPill.animate().cancel()
        if (animate && AppMotion.animationsEnabled(this) && bottomBar.isLaidOut) {
            navIndicatorPill.animate()
                .translationX(targetX)
                .setDuration(220L)
                .setInterpolator(AppMotion.FAST_OUT_SLOW_IN)
                .start()
        } else {
            navIndicatorPill.translationX = targetX
        }
    }

    private fun openSettings(expandPermissions: Boolean = false) {
        if (expandPermissions) permissionsExpanded = true
        isSettingsOpen = true
        applySettingsVisibility(animate = true)
        renderSettingsScreen()
        settingsScroll.scrollTo(0, 0)
    }

    private fun closeSettings() {
        isSettingsOpen = false
        applySettingsVisibility(animate = true)
        refreshAllUi()
    }

    private fun applySettingsVisibility(animate: Boolean = false) {
        mainHeader.visibility = if (isSettingsOpen) View.GONE else View.VISIBLE
        settingsHeader.visibility = if (isSettingsOpen) View.VISIBLE else View.GONE
        mainScroll.visibility = if (isSettingsOpen) View.GONE else View.VISIBLE
        settingsScroll.visibility = if (isSettingsOpen) View.VISIBLE else View.GONE
        navCarView.visibility = if (isSettingsOpen) View.GONE else View.VISIBLE
        bottomBar.visibility = if (isSettingsOpen) View.GONE else View.VISIBLE
        if (::snackbarHost.isInitialized) {
            val lp = snackbarHost.layoutParams as FrameLayout.LayoutParams
            lp.bottomMargin = UiTheme.dp(this, if (isSettingsOpen) 16 else 102) + lastBottomInset
            snackbarHost.layoutParams = lp
        }
        if (animate) {
            if (isSettingsOpen) {
                AppMotion.animateScreenTransition(settingsScroll, settingsHeader, forward = true)
            } else {
                AppMotion.animateScreenTransition(mainScroll, mainHeader, forward = false)
            }
        }
    }

    private fun selectTab(index: Int, animate: Boolean = true) {
        val prevTab = currentTab
        val dir = if (index >= prevTab) 1 else -1
        currentTab = index
        if (index == 1 && maintenanceTabDirty) {
            maintenanceTabDirty = false
            renderMaintenanceTab()
        }
        val activeView = when (index) {
            0 -> tabHome
            1 -> tabMaintenance
            2 -> tabTrips
            else -> tabArchive
        }
        tabHome.visibility = if (index == 0) View.VISIBLE else View.GONE
        tabMaintenance.visibility = if (index == 1) View.VISIBLE else View.GONE
        tabTrips.visibility = if (index == 2) View.VISIBLE else View.GONE
        tabArchive.visibility = if (index == 3) View.VISIBLE else View.GONE

        tabViews.forEachIndexed { idx, t ->
            val selected = idx == index
            if (selected) {
                t.icon.setColorFilter(palette.accent)
                t.label.setTextColor(palette.navSelectedText)
                t.label.typeface = Typeface.DEFAULT_BOLD
                if (animate && prevTab != index) AppMotion.animateIconPop(t.icon)
            } else {
                t.icon.setColorFilter(palette.textSecondary)
                t.label.setTextColor(palette.textSecondary)
                t.label.typeface = Typeface.DEFAULT
            }
        }
        moveNavIndicator(index, animate = animate && prevTab != index)
        if (::navCarView.isInitialized) {
            navCarView.driveToTab(index, animate = animate && prevTab != index)
        }
        if (animate && prevTab != index) {
            AppMotion.animateTabEntrance(activeView, dir)
        }
        mainScroll.scrollTo(0, 0)
    }

    // -------------------------------------------------------------------------
    // Tab 1: Αρχική (Clean Cockpit)
    // -------------------------------------------------------------------------

    private fun buildHomeTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Odometer header links (no outer card wrapper — OdometerView is the hero surface)
        val odoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(this@MainActivity, 2), 0, UiTheme.dp(this@MainActivity, 2), UiTheme.dp(this@MainActivity, 6))
        }
        odoRow.addView(TextView(this).apply {
            text = "Οδόμετρο"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        odometerStyleLink = makeTextActionAnchored("Στυλ") { v ->
            AppDialogs.showOdometerStylePickerDialog(this, palette, prefs, anchor = v) {
                AppMotion.animateOdometerStyleChange(odometerView) {
                    renderOdometer()
                }
                renderSettingsScreen()
            }
        }
        odoRow.addView(odometerStyleLink)
        odoRow.addView(makeTextActionAnchored("Αλλαγή km", accent = true) {
            AppDialogs.showEditOdometerDialog(this, palette, prefs, anchor = odometerView) { refreshAllUi() }
        })
        tab.addView(odoRow)

        odometerView = OdometerView(this).apply {
            setVisuals(prefs.getAppAppearance().odometerStyle, palette)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 126)
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 10)
            }
            setOnClickListener { v ->
                AppDialogs.showEditOdometerDialog(this@MainActivity, palette, prefs, anchor = v) { refreshAllUi() }
            }
        }
        tab.addView(odometerView)

        odometerHintView = TextView(this).apply {
            text = "Πατήστε το οδόμετρο για να εισάγετε τα πραγματικά χιλιόμετρα."
            setTextColor(palette.soonColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(UiTheme.dp(this@MainActivity, 4), 0, 0, UiTheme.dp(this@MainActivity, 10))
        }
        tab.addView(odometerHintView)

        // Compact Drive Control Bar
        val driveSurface = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 14)
        val driveBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(this@MainActivity, 16), UiTheme.dp(this@MainActivity, 12), UiTheme.dp(this@MainActivity, 12), UiTheme.dp(this@MainActivity, 12))
            minimumHeight = UiTheme.dp(this@MainActivity, 60)
        }
        driveDot = UiTheme.statusDot(this, palette.unknownColor, 9)
        driveStatusText = TextView(this).apply {
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 10)
            }
        }
        driveActionBtn = UiTheme.createButton(this, palette, "Έναρξη", primary = true).apply {
            minHeight = UiTheme.dp(this@MainActivity, 40)
            minimumHeight = UiTheme.dp(this@MainActivity, 40)
            setOnClickListener {
                if (TrackingState.current.serviceRunning) onManualStopClicked() else onManualStartClicked()
            }
        }
        driveBar.addView(driveDot)
        driveBar.addView(driveStatusText)
        driveBar.addView(driveActionBtn)
        driveSurface.addView(driveBar)

        homePermNoticeRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(UiTheme.insetDivider(this@MainActivity, palette))
            addView(
                UiTheme.createListRow(
                    context = this@MainActivity,
                    p = palette,
                    title = "Ρύθμιση αδειών παρασκηνίου",
                    subtitle = "Απαιτείται για αυτόματη έναρξη με Bluetooth",
                    statusDotColor = palette.soonColor,
                    onClick = { openSettings(expandPermissions = true) }
                )
            )
        }
        driveSurface.addView(homePermNoticeRow)
        tab.addView(driveSurface)

        // Overview grouped list (Parking, LPG if applicable, Last trip)
        tab.addView(UiTheme.sectionHeaderRow(this, palette, "Επισκόπηση"))
        homeOverviewGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 16)
        tab.addView(homeOverviewGroup)

        // Conditional Attention section (items open IN-PLACE action sheets — NO silent tab jump!)
        homeAttentionHeader = UiTheme.sectionHeaderRow(this, palette, "Χρειάζεται προσοχή")
        homeAttentionGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 8)
        tab.addView(homeAttentionHeader)
        tab.addView(homeAttentionGroup)
        return tab
    }

    // -------------------------------------------------------------------------
    // Tab 2: Συντήρηση (Flat Health Hub)
    // -------------------------------------------------------------------------

    private fun buildMaintenanceTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        tab.addView(UiTheme.sectionHeaderRowAnchored(this, palette, "Γρήγοροι έλεγχοι", "+ Προσθήκη") { v ->
            AppDialogs.showCustomCheckEditorSheet(this, palette, prefs, null, anchor = v) { refreshAllUi() }
        })
        checksGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 16)
        tab.addView(checksGroup)

        tab.addView(UiTheme.sectionHeaderRowAnchored(this, palette, "Πρόγραμμα σέρβις", "+ Προσθήκη") { v ->
            AppDialogs.showItemEditorDialog(this, palette, prefs, null, anchor = v) { refreshAllUi() }
        })
        val metaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(this@MainActivity, 4), 0, UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 8))
        }
        maintSummaryText = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        metaRow.addView(maintSummaryText)
        metaRow.addView(makeTextAction("Πρότυπο") { confirmResetDefaults() })
        tab.addView(metaRow)

        maintItemsGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 8)
        tab.addView(maintItemsGroup)
        return tab
    }

    // -------------------------------------------------------------------------
    // Tab 3: Διαδρομές (Chart + Inline KPIs + Flat History / Analytics)
    // -------------------------------------------------------------------------

    private fun buildTripsTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val chartSurface = UiTheme.createCard(this, palette)
        val (periodSeg, setPeriodSeg) = UiTheme.createSegmentedControl(
            this, palette, TripViewPeriod.values().map { it.label }, tripChartMode
        ) { idx ->
            if (tripChartMode != idx) {
                tripChartMode = idx
                renderTripsTab()
            }
        }
        updateTripPeriodSeg = setPeriodSeg
        chartSurface.addView(periodSeg)

        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(this@MainActivity, 8) }
        }
        tripPrevBtn = makeNavArrow("‹") {
            val today = LocalDate.now().toEpochDay()
            val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, 3)]
            selectedTripEpochDay = MaintenanceEvaluator.shiftTripAnchorDate(selectedTripEpochDay, period, -1, today)
            renderTripsTab()
        }
        tripPeriodNavLabel = TextView(this).apply {
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = UiTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 8)
            minimumHeight = UiTheme.dp(this@MainActivity, 40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val today = LocalDate.now().toEpochDay()
                AppDialogs.pickPastDate(this@MainActivity, palette, selectedTripEpochDay, today) { picked ->
                    selectedTripEpochDay = picked
                    renderTripsTab()
                }
            }
        }
        tripNextBtn = makeNavArrow("›") {
            val today = LocalDate.now().toEpochDay()
            val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, 3)]
            if (MaintenanceEvaluator.canStepForward(selectedTripEpochDay, period, today)) {
                selectedTripEpochDay = MaintenanceEvaluator.shiftTripAnchorDate(selectedTripEpochDay, period, +1, today)
                renderTripsTab()
            }
        }
        tripResetTodayLink = makeTextAction("Σήμερα", accent = true) {
            selectedTripEpochDay = LocalDate.now().toEpochDay()
            renderTripsTab()
        }
        navRow.addView(tripPrevBtn)
        navRow.addView(tripPeriodNavLabel)
        navRow.addView(tripResetTodayLink)
        navRow.addView(tripNextBtn)
        chartSurface.addView(navRow)

        tripChartView = TripChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 190)
            )
            onBucketClick = { idx ->
                val today = LocalDate.now().toEpochDay()
                val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, 3)]
                when (period) {
                    TripViewPeriod.DAY -> lastDayOrderedTrips.getOrNull(idx)?.let {
                        AppDialogs.showTripDetailDialog(this@MainActivity, palette, it)
                    }
                    TripViewPeriod.WEEK -> {
                        val clickedDay = lastWeekMondayEpochDay + idx.toLong()
                        if (lastWeekMondayEpochDay > 0L && clickedDay <= today) {
                            selectedTripEpochDay = clickedDay
                            tripChartMode = TripViewPeriod.DAY.ordinal
                            renderTripsTab()
                        }
                    }
                    TripViewPeriod.MONTH -> lastMonthSpanStarts.getOrNull(idx)?.let { spanStart ->
                        if (spanStart <= today) {
                            selectedTripEpochDay = spanStart
                            tripChartMode = TripViewPeriod.WEEK.ordinal
                            renderTripsTab()
                        }
                    }
                    TripViewPeriod.YEAR -> if (lastYearValue > 0 && idx in 0..11) {
                        val monthStart = LocalDate.of(lastYearValue, idx + 1, 1).toEpochDay()
                        if (monthStart <= today) {
                            selectedTripEpochDay = monthStart
                            tripChartMode = TripViewPeriod.MONTH.ordinal
                            renderTripsTab()
                        }
                    }
                }
            }
        }
        chartSurface.addView(tripChartView)

        // Clean 3-column inline KPI strip (no nested boxes!)
        val kpiRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(this@MainActivity, 12), 0, 0)
        }
        val (k1, v1) = buildInlineKpi("Χιλιόμετρα")
        val (k2, v2) = buildInlineKpi("Διαδρομές")
        val (k3, v3) = buildInlineKpi("Μέση ταχ.")
        kpiKmValue = v1; kpiCountValue = v2; kpiAvgSpeedValue = v3
        kpiRow.addView(k1)
        kpiRow.addView(verticalHairline())
        kpiRow.addView(k2)
        kpiRow.addView(verticalHairline())
        kpiRow.addView(k3)
        chartSurface.addView(kpiRow)
        tab.addView(chartSurface)

        val (subSeg, _) = UiTheme.createSegmentedControl(
            this, palette, listOf("Διαδρομές", "Αναλυτικά"), tripsSubTab
        ) { idx ->
            tripsSubTab = idx
            tripsHistorySection.visibility = if (idx == 0) View.VISIBLE else View.GONE
            tripsAnalyticsSection.visibility = if (idx == 1) View.VISIBLE else View.GONE
        }
        tab.addView(subSeg)

        // Sub-view 0: Flat Trip History
        tripsHistorySection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (tripsSubTab == 0) View.VISIBLE else View.GONE
        }
        val histHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(this@MainActivity, 4), 0, UiTheme.dp(this@MainActivity, 2), UiTheme.dp(this@MainActivity, 4))
        }
        histHeader.addView(TextView(this).apply {
            text = "Ιστορικό"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tripScopeToggle = makeTextAction("Όλες", accent = true) {
            tripHistoryScope = if (tripHistoryScope == 0) 1 else 0
            renderTripsTab()
        }
        clearTripsLink = makeTextActionAnchored("Εκκαθάριση") { v ->
            AppDialogs.showConfirmSheet(
                this, palette, "Εκκαθάριση διαδρομών",
                "Να διαγραφεί το ιστορικό διαδρομών; Το οδόμετρο δεν αλλάζει.",
                "Διαγραφή", danger = true, anchor = v
            ) {
                prefs.clearTrips()
                renderTripsTab()
            }
        }
        histHeader.addView(tripScopeToggle)
        histHeader.addView(clearTripsLink)
        tripsHistorySection.addView(histHeader)

        tripHistorySummaryView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(UiTheme.dp(this@MainActivity, 4), 0, 0, UiTheme.dp(this@MainActivity, 8))
        }
        tripsHistorySection.addView(tripHistorySummaryView)
        tripsListGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 8)
        tripsHistorySection.addView(tripsListGroup)

        // Sub-view 1: Flat Period & Overall Analytics
        tripsAnalyticsSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (tripsSubTab == 1) View.VISIBLE else View.GONE
        }
        val barsCard = UiTheme.createCard(this, palette)
        barsCard.addView(TextView(this).apply {
            text = "Τύποι διαδρομών"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        })
        routeMixText = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, UiTheme.dp(this@MainActivity, 6))
        }
        routeBarTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedRect(this@MainActivity, palette.secondaryBtnBg, 5)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(this@MainActivity, 8)
            ).apply { bottomMargin = UiTheme.dp(this@MainActivity, 14) }
        }
        routeCityFill = View(this).apply { setBackgroundColor(palette.soonColor); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) }
        routeSuburbanFill = View(this).apply { setBackgroundColor(palette.accent); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) }
        routeHighwayFill = View(this).apply { setBackgroundColor(palette.okColor); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) }
        routeBarTrack.addView(routeCityFill); routeBarTrack.addView(routeSuburbanFill); routeBarTrack.addView(routeHighwayFill)

        barsCard.addView(routeMixText)
        barsCard.addView(routeBarTrack)

        barsCard.addView(TextView(this).apply {
            text = "Ζώνες ταχύτητας"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        })
        speedMixText = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, UiTheme.dp(this@MainActivity, 6))
        }
        speedBarTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedRect(this@MainActivity, palette.secondaryBtnBg, 5)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(this@MainActivity, 8)
            )
        }
        speedLowFill = View(this).apply { setBackgroundColor(palette.soonColor); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) }
        speedMidFill = View(this).apply { setBackgroundColor(palette.accent); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) }
        speedHighFill = View(this).apply { setBackgroundColor(palette.okColor); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) }
        speedBarTrack.addView(speedLowFill); speedBarTrack.addView(speedMidFill); speedBarTrack.addView(speedHighFill)

        barsCard.addView(speedMixText)
        barsCard.addView(speedBarTrack)
        tripsAnalyticsSection.addView(barsCard)

        tripsAnalyticsSection.addView(UiTheme.sectionHeaderRow(this, palette, "Επιλεγμένη περίοδος"))
        periodMetricsGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 16)
        tripsAnalyticsSection.addView(periodMetricsGroup)

        tripsAnalyticsSection.addView(UiTheme.sectionHeaderRow(this, palette, "Συνολικοί μέσοι όροι"))
        overallMetricsGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 12)
        tripsAnalyticsSection.addView(overallMetricsGroup)

        cityTipBanner = TextView(this).apply {
            setTextColor(palette.soonColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            background = UiTheme.roundedRect(this@MainActivity, palette.soonSoftBg, 12)
            val pad = UiTheme.dp(this@MainActivity, 12)
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE
        }
        tripsAnalyticsSection.addView(cityTipBanner)

        tab.addView(tripsHistorySection)
        tab.addView(tripsAnalyticsSection)
        return tab
    }

    // -------------------------------------------------------------------------
    // Tab 4: Αρχείο (Digital Glovebox: Docs + Service Book)
    // -------------------------------------------------------------------------

    private fun buildArchiveTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        tab.addView(UiTheme.sectionHeaderRowAnchored(this, palette, "Έγγραφα & λήξεις", "+ Προσθήκη") { v ->
            AppDialogs.showDocumentEditorDialog(this, palette, prefs, null, anchor = v) { refreshAllUi() }
        })
        documentsGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 18)
        tab.addView(documentsGroup)

        tab.addView(UiTheme.sectionHeaderRowAnchored(this, palette, "Βιβλίο σέρβις & έξοδα", "+ Καταχώρηση") { v ->
            AppDialogs.showServiceLogEditorDialog(this, palette, prefs, null, anchor = v) { refreshAllUi() }
        })
        serviceCostSummaryView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(UiTheme.dp(this@MainActivity, 4), 0, 0, UiTheme.dp(this@MainActivity, 8))
        }
        tab.addView(serviceCostSummaryView)
        serviceLogGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 8)
        tab.addView(serviceLogGroup)
        return tab
    }

    // -------------------------------------------------------------------------
    // Dedicated Full Screen: Ρυθμίσεις
    // -------------------------------------------------------------------------

    private fun buildSettingsScreen(): LinearLayout {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        root.addView(UiTheme.sectionHeaderRow(this, palette, "Όχημα"))
        settingsVehicleGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 16)
        root.addView(settingsVehicleGroup)

        root.addView(UiTheme.sectionHeaderRow(this, palette, "Αυτόματη καταγραφή"))
        settingsTrackingGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 16)
        settingsPermDetailBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(this@MainActivity, 14)
            setPadding(pad, UiTheme.dp(this@MainActivity, 4), pad, pad)
            visibility = View.GONE
        }
        root.addView(settingsTrackingGroup)

        root.addView(UiTheme.sectionHeaderRow(this, palette, "Εμφάνιση & οδόμετρο"))
        settingsAppearanceGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 16)
        root.addView(settingsAppearanceGroup)

        root.addView(UiTheme.sectionHeaderRow(this, palette, "Δεδομένα & εφαρμογή"))
        settingsDataGroup = UiTheme.createGroupedSurface(this, palette, bottomMarginDp = 12)
        root.addView(settingsDataGroup)
        return root
    }

    // -------------------------------------------------------------------------
    // Rendering
    // -------------------------------------------------------------------------

    private fun refreshAllUi() {
        maintenanceTabDirty = false
        if (::navCarView.isInitialized) {
            navCarView.setPalette(palette)
        }
        renderVehicleHeader()
        renderOdometer()
        renderTrackingSnapshot(TrackingState.current)
        renderHomeOverviewAndAttention()
        renderMaintenanceTab()
        renderTripsTab()
        renderArchiveTab()
        if (isSettingsOpen) renderSettingsScreen()
    }

    private fun renderVehicleHeader() {
        val profile = prefs.getVehicleProfile()
        headerTitleView.text = "${profile.resolvedDisplayName()} ▾"
        headerSubtitleView.text = profile.subtitleLine()
    }

    private fun renderOdometer() {
        val app = prefs.getAppAppearance()
        val snap = TrackingState.current
        val recordingThisCar = snap.gpsActive && (snap.recordingVehicleId == null || snap.recordingVehicleId == prefs.getActiveVehicleId())
        odometerStyleLink.text = "${app.odometerStyle.label} ▾"
        odometerView.setVisuals(app.odometerStyle, palette)
        odometerView.setOdometer(
            prefs.getOdometerKm(),
            if (recordingThisCar) snap.currentTripKm else 0.0,
            recordingThisCar,
            animate = true
        )
        odometerHintView.visibility = if (prefs.isOdometerInitialized()) View.GONE else View.VISIBLE
    }

    private fun renderTrackingSnapshot(snapshot: TrackingSnapshot) {
        val activeId = prefs.getActiveVehicleId()
        val recordingThisCar = snapshot.gpsActive && (snapshot.recordingVehicleId == null || snapshot.recordingVehicleId == activeId)
        val recordingOtherCar = snapshot.gpsActive && !recordingThisCar
        headerLiveBadge.visibility = if (recordingThisCar) View.VISIBLE else View.GONE

        val dotColor = when {
            recordingThisCar -> palette.okColor
            recordingOtherCar -> palette.soonColor
            else -> palette.unknownColor
        }
        driveDot.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(dotColor)
        }

        val btName = prefs.getCarBtName()
        val carName = prefs.getVehicleProfile().resolvedDisplayName()
        driveStatusText.text = when {
            recordingThisCar -> "Καταγραφή GPS • +${MaintenanceEvaluator.formatTripDistance(snapshot.currentTripKm)}"
            recordingOtherCar -> "Καταγραφή GPS στο ${snapshot.recordingVehicleName ?: "άλλο όχημα"}"
            !prefs.isTrackingEnabled() -> "Χειροκίνητη καταγραφή"
            prefs.getCarBtAddress() == null -> "Επιλέξτε Bluetooth στις Ρυθμίσεις"
            else -> "Έτοιμο • ${btName ?: carName}"
        }

        if (snapshot.serviceRunning) {
            driveActionBtn.text = "Διακοπή"
            driveActionBtn.setTextColor(palette.overdueColor)
            driveActionBtn.background = UiTheme.rippleBg(this, palette.overdueSoftBg, 10, palette.overdueColor)
        } else {
            driveActionBtn.text = "Έναρξη"
            driveActionBtn.setTextColor(palette.accentText)
            driveActionBtn.background = UiTheme.rippleBg(this, palette.accent, 10)
        }

        val needsPerms = prefs.isTrackingEnabled() && !PermissionHelper.isReadyForSilentAutoStart(this)
        homePermNoticeRow.visibility = if (needsPerms) View.VISIBLE else View.GONE

        odometerView.setOdometer(
            prefs.getOdometerKm(),
            if (recordingThisCar) snapshot.currentTripKm else 0.0,
            recordingThisCar,
            animate = true
        )
    }

    private fun renderHomeOverviewAndAttention() {
        val profile = prefs.getVehicleProfile()
        val odo = prefs.getOdometerKm()
        val today = LocalDate.now().toEpochDay()
        val lead = prefs.getGlobalLeadKm()

        // 1. Overview group
        homeOverviewGroup.removeAllViews()
        val overviewRows = ArrayList<View>()

        val spot = prefs.getParkingSpot()
        val parkingRow = if (spot != null) {
            UiTheme.createListRow(
                context = this,
                p = palette,
                title = "Στάθμευση",
                subtitle = "Αποθηκεύτηκε ${MaintenanceEvaluator.formatDateTime(spot.timestampMs)}",
                trailingText = "Χάρτες",
                trailingColor = palette.accent,
                showChevron = true,
                onClick = { openParkingInMaps() }
            ).also { row ->
                row.setOnLongClickListener { v ->
                    AppDialogs.showConfirmSheet(
                        this@MainActivity, palette, "Θέση στάθμευσης",
                        "Να διαγραφεί η αποθηκευμένη θέση;", "Διαγραφή", danger = true, anchor = v
                    ) {
                        prefs.setParkingSpot(null)
                        renderHomeOverviewAndAttention()
                    }
                    true
                }
            }
        } else {
            UiTheme.createListRow(
                context = this,
                p = palette,
                title = "Στάθμευση",
                subtitle = "Χωρίς αποθηκευμένη θέση",
                showChevron = false
            )
        }
        overviewRows.add(parkingRow)

        val lpgState = prefs.getLpgTankState()
        if (profile.fuelType.supportsLpg || lpgState.enabled) {
            val lpgEval = MaintenanceEvaluator.evaluateLpgTank(lpgState, odo)
            val (lpgColor, _) = UiTheme.statusColors(palette, lpgEval.status)
            val remTxt = lpgEval.remainingKm?.let { rem ->
                if (rem <= 0.0) "Γέμισμα!" else "${MaintenanceEvaluator.formatKmWhole(rem)}"
            } ?: "—"
            val subTxt = lpgEval.percentRemaining?.let { "$it% υπόλοιπο • αυτονομία ${MaintenanceEvaluator.formatKmWhole(lpgState.rangeKm)}" }
                ?: "Πατήστε μετά το γέμισμα"
            overviewRows.add(
                UiTheme.createListRowAnchored(
                    context = this,
                    p = palette,
                    title = "Υγραέριο (LPG)",
                    subtitle = subTxt,
                    trailingText = remTxt,
                    trailingColor = if (lpgEval.status == MaintenanceStatus.OK) palette.textPrimary else lpgColor,
                    statusDotColor = lpgColor,
                    onClick = { v -> AppDialogs.showQuickCheckSheet(this, palette, prefs, "lpg", anchor = v) { refreshAllUi() } }
                )
            )
        }

        val lastTrip = prefs.getTrips().firstOrNull()
        overviewRows.add(
            UiTheme.createListRowAnchored(
                context = this,
                p = palette,
                title = "Τελευταία διαδρομή",
                subtitle = if (lastTrip != null) {
                    "${MaintenanceEvaluator.formatDateTime(lastTrip.startTimeMs)} • ${MaintenanceEvaluator.formatDurationMinutes(lastTrip.durationMinutes())}"
                } else {
                    "Δεν έχουν καταγραφεί διαδρομές ακόμα"
                },
                trailingText = lastTrip?.let { MaintenanceEvaluator.formatTripKmOneDecimal(it.distanceKm) },
                trailingColor = palette.textPrimary,
                showChevron = lastTrip != null,
                onClick = if (lastTrip != null) ({ v -> AppDialogs.showTripDetailDialog(this, palette, lastTrip, anchor = v) }) else null
            )
        )
        populateGroupedRows(homeOverviewGroup, overviewRows)

        // 2. Attention group (urgent items opening IN-PLACE action sheets!)
        val attentionRows = ArrayList<View>()

        val oilState = prefs.getOilCheckState()
        if (profile.fuelType.usesEngineOil) {
            val ev = MaintenanceEvaluator.evaluateOilCheck(oilState, odo)
            if (ev.status == MaintenanceStatus.OVERDUE || ev.status == MaintenanceStatus.SOON) {
                val (c, _) = UiTheme.statusColors(palette, ev.status)
                attentionRows.add(
                    UiTheme.createListRowAnchored(
                        this, palette, "Έλεγχος λαδιού",
                        "Κάθε ${MaintenanceEvaluator.formatKmWhole(oilState.intervalKm)}",
                        ev.remainingKm?.let { formatShortKm(it) } ?: MaintenanceEvaluator.formatStatusLabel(ev.status),
                        c, c
                    ) { v -> AppDialogs.showQuickCheckSheet(this, palette, prefs, "oil", anchor = v) { refreshAllUi() } }
                )
            }
        }

        val tbEval = MaintenanceEvaluator.evaluateTireBattery(prefs.getTireBatteryState(), odo, today)
        if (tbEval.tireStatus == MaintenanceStatus.OVERDUE || tbEval.tireStatus == MaintenanceStatus.SOON) {
            val (c, _) = UiTheme.statusColors(palette, tbEval.tireStatus)
            val trail = when {
                tbEval.tireReplacementStatus == MaintenanceStatus.OVERDUE || tbEval.tireReplacementStatus == MaintenanceStatus.SOON -> "Νέο σετ"
                else -> "Εναλλαγή"
            }
            attentionRows.add(
                UiTheme.createListRowAnchored(this, palette, "Ελαστικά", "Έλεγχος κατάστασης", trail, c, c) { v ->
                    AppDialogs.showQuickCheckSheet(this, palette, prefs, "tires", anchor = v) { refreshAllUi() }
                }
            )
        }
        if (tbEval.batteryStatus == MaintenanceStatus.OVERDUE || tbEval.batteryStatus == MaintenanceStatus.SOON) {
            val (c, _) = UiTheme.statusColors(palette, tbEval.batteryStatus)
            attentionRows.add(
                UiTheme.createListRowAnchored(
                    this, palette, "Μπαταρία 12V",
                    tbEval.batteryAgeMonths?.let { "Ηλικία: ${MaintenanceEvaluator.formatMonthsAsYearsMonths(it)}" },
                    MaintenanceEvaluator.formatStatusLabel(tbEval.batteryStatus), c, c
                ) { v -> AppDialogs.showQuickCheckSheet(this, palette, prefs, "battery", anchor = v) { refreshAllUi() } }
            )
        }

        MaintenanceEvaluator.evaluateCustomChecksSorted(prefs.getCustomChecks(), odo, today)
            .filter { it.status == MaintenanceStatus.OVERDUE || it.status == MaintenanceStatus.SOON }
            .take(3)
            .forEach { eval ->
                val (c, _) = UiTheme.statusColors(palette, eval.status)
                attentionRows.add(
                    UiTheme.createListRowAnchored(
                        this, palette, eval.check.name,
                        MaintenanceEvaluator.formatCustomCheckInterval(eval.check),
                        formatCustomCheckTrailing(eval), c, c
                    ) { v -> AppDialogs.showCustomCheckActionsSheet(this, palette, prefs, eval, anchor = v) { refreshAllUi() } }
                )
            }

        MaintenanceEvaluator.evaluateAllSorted(prefs.getItems(), odo, today, lead)
            .filter { it.status == MaintenanceStatus.OVERDUE || it.status == MaintenanceStatus.SOON }
            .take(5)
            .forEach { eval ->
                val (c, _) = UiTheme.statusColors(palette, eval.status)
                attentionRows.add(
                    UiTheme.createListRowAnchored(
                        this, palette, eval.item.name,
                        MaintenanceEvaluator.formatInterval(eval.item),
                        formatItemTrailing(eval), c, c
                    ) { v -> AppDialogs.showMaintenanceItemActionsDialog(this, palette, prefs, eval, anchor = v) { refreshAllUi() } }
                )
            }

        MaintenanceEvaluator.evaluateDocumentsSorted(prefs.getDocuments(), today)
            .filter { it.status == MaintenanceStatus.OVERDUE || it.status == MaintenanceStatus.SOON }
            .take(3)
            .forEach { eval ->
                val (c, _) = UiTheme.statusColors(palette, eval.status)
                attentionRows.add(
                    UiTheme.createListRowAnchored(
                        this, palette, eval.document.name,
                        eval.document.expiryEpochDay?.let { "Λήξη: ${MaintenanceEvaluator.formatDate(it)}" },
                        formatDocTrailing(eval), c, c
                    ) { v -> AppDialogs.showDocumentActionsDialog(this, palette, prefs, eval, anchor = v) { refreshAllUi() } }
                )
            }

        val showAttention = attentionRows.isNotEmpty()
        homeAttentionHeader.visibility = if (showAttention) View.VISIBLE else View.GONE
        homeAttentionGroup.visibility = if (showAttention) View.VISIBLE else View.GONE
        if (showAttention) {
            populateGroupedRows(homeAttentionGroup, attentionRows.take(6))
        }
    }

    private fun renderMaintenanceTab() {
        val odo = prefs.getOdometerKm()
        val today = LocalDate.now().toEpochDay()
        val lead = prefs.getGlobalLeadKm()

        // 1. Quick checks grouped surface (zero nested cards!)
        checksGroup.removeAllViews()
        val checkRows = ArrayList<View>()

        if (prefs.getVehicleProfile().fuelType.usesEngineOil) {
            val oilState = prefs.getOilCheckState()
            val oilEval = MaintenanceEvaluator.evaluateOilCheck(oilState, odo)
            val (c, _) = UiTheme.statusColors(palette, oilEval.status)
            val sub = oilEval.litersPer1000Km?.let { "Κατανάλωση ${MaintenanceEvaluator.formatLiters(it)} / 1.000 km" }
                ?: "Κάθε ${MaintenanceEvaluator.formatKmWhole(oilState.intervalKm)}"
            checkRows.add(
                UiTheme.createListRowAnchored(
                    this, palette, "Λάδι κινητήρα", sub,
                    oilEval.remainingKm?.let { formatShortKm(it) } ?: "—",
                    if (oilEval.status == MaintenanceStatus.OK || oilEval.status == MaintenanceStatus.UNKNOWN) palette.textSecondary else c,
                    c
                ) { v -> AppDialogs.showQuickCheckSheet(this, palette, prefs, "oil", anchor = v) { refreshAllUi() } }
            )
        }

        val tbState = prefs.getTireBatteryState()
        val tbEval = MaintenanceEvaluator.evaluateTireBattery(tbState, odo, today)
        val (tc, _) = UiTheme.statusColors(palette, tbEval.tireStatus)
        val tireSub = buildList {
            tbEval.tireKmDriven?.let { add(MaintenanceEvaluator.formatKmWhole(it)) }
            tbEval.tireAgeMonths?.let { add(MaintenanceEvaluator.formatMonthsAsYearsMonths(it)) }
            if (tbState.tireNote.isNotBlank()) add(tbState.tireNote)
        }.joinToString(" • ").ifBlank { "Καταχωρήστε το σετ ελαστικών" }
        val tireTrail = tbEval.rotationRemainingKm?.let { formatShortKm(it) }
            ?: tbEval.replacementRemainingKm?.let { formatShortKm(it) }
            ?: "—"
        checkRows.add(
            UiTheme.createListRowAnchored(
                this, palette, "Ελαστικά", tireSub, tireTrail,
                if (tbEval.tireStatus == MaintenanceStatus.OK || tbEval.tireStatus == MaintenanceStatus.UNKNOWN) palette.textSecondary else tc,
                tc
            ) { v -> AppDialogs.showQuickCheckSheet(this, palette, prefs, "tires", anchor = v) { refreshAllUi() } }
        )

        val (bc, _) = UiTheme.statusColors(palette, tbEval.batteryStatus)
        val batSub = tbEval.batteryAgeMonths?.let { "Ηλικία ${MaintenanceEvaluator.formatMonthsAsYearsMonths(it)}" }
            ?: "Χωρίς ημερομηνία τοποθέτησης"
        checkRows.add(
            UiTheme.createListRowAnchored(
                this, palette, "Μπαταρία 12V", batSub,
                MaintenanceEvaluator.formatStatusLabel(tbEval.batteryStatus).takeIf { tbEval.batteryStatus != MaintenanceStatus.UNKNOWN } ?: "—",
                if (tbEval.batteryStatus == MaintenanceStatus.OK || tbEval.batteryStatus == MaintenanceStatus.UNKNOWN) palette.textSecondary else bc,
                bc
            ) { v -> AppDialogs.showQuickCheckSheet(this, palette, prefs, "battery", anchor = v) { refreshAllUi() } }
        )

        val lpgStateCheck = prefs.getLpgTankState()
        if (prefs.getVehicleProfile().fuelType.supportsLpg || lpgStateCheck.enabled) {
            val lpgEval = MaintenanceEvaluator.evaluateLpgTank(lpgStateCheck, odo)
            val (lc, _) = UiTheme.statusColors(palette, lpgEval.status)
            val lpgTrail = lpgEval.remainingKm?.let { if (it <= 0.0) "Γέμισμα!" else MaintenanceEvaluator.formatKmWhole(it) } ?: "—"
            val lpgSub = lpgEval.percentRemaining?.let { "$it% υπόλοιπο • αυτονομία ${MaintenanceEvaluator.formatKmWhole(lpgStateCheck.rangeKm)}" }
                ?: "Πατήστε μετά το γέμισμα"
            checkRows.add(
                UiTheme.createListRowAnchored(
                    this, palette, "Υγραέριο (LPG)", lpgSub, lpgTrail,
                    if (lpgEval.status == MaintenanceStatus.OK || lpgEval.status == MaintenanceStatus.UNKNOWN) palette.textSecondary else lc,
                    lc
                ) { v -> AppDialogs.showQuickCheckSheet(this, palette, prefs, "lpg", anchor = v) { refreshAllUi() } }
            )
        }

        MaintenanceEvaluator.evaluateCustomChecksSorted(prefs.getCustomChecks(), odo, today).forEach { eval ->
            val (cc, _) = UiTheme.statusColors(palette, eval.status)
            checkRows.add(
                UiTheme.createListRowAnchored(
                    this, palette, eval.check.name,
                    MaintenanceEvaluator.formatCustomCheckInterval(eval.check),
                    formatCustomCheckTrailing(eval),
                    if (eval.status == MaintenanceStatus.OK || eval.status == MaintenanceStatus.UNKNOWN) palette.textSecondary else cc,
                    cc
                ) { v -> AppDialogs.showCustomCheckActionsSheet(this, palette, prefs, eval, anchor = v) { refreshAllUi() } }
            )
        }
        populateGroupedRows(checksGroup, checkRows)

        // 2. Service Schedule flat grouped list (ZERO left bars, ZERO 3-button stacks!)
        val evaluated = MaintenanceEvaluator.evaluateAllSorted(prefs.getItems(), odo, today, lead)
        val nOver = evaluated.count { it.status == MaintenanceStatus.OVERDUE }
        val nSoon = evaluated.count { it.status == MaintenanceStatus.SOON }
        val nOk = evaluated.count { it.status == MaintenanceStatus.OK }
        maintSummaryText.text = "$nOver εκπρόθεσμα • $nSoon σύντομα • $nOk εντάξει"

        maintItemsGroup.removeAllViews()
        if (evaluated.isEmpty()) {
            maintItemsGroup.addView(
                UiTheme.createListRow(
                    this, palette, "Δεν υπάρχουν εργασίες",
                    "Πατήστε «+ Προσθήκη» για να φτιάξετε το πρόγραμμά σας.",
                    showChevron = false
                )
            )
            return
        }
        val itemRows = evaluated.map { eval ->
            val (c, _) = UiTheme.statusColors(palette, eval.status)
            UiTheme.createListRowAnchored(
                context = this,
                p = palette,
                title = eval.item.name,
                subtitle = MaintenanceEvaluator.formatInterval(eval.item),
                trailingText = formatItemTrailing(eval),
                trailingColor = if (eval.status == MaintenanceStatus.OK || eval.status == MaintenanceStatus.UNKNOWN) palette.textSecondary else c,
                statusDotColor = c,
                onClick = { v -> AppDialogs.showMaintenanceItemActionsDialog(this, palette, prefs, eval, anchor = v) { refreshAllUi() } }
            )
        }
        populateGroupedRows(maintItemsGroup, itemRows)
    }

    private fun renderTripsTab() {
        val trips = prefs.getTrips()
        val today = LocalDate.now().toEpochDay()
        selectedTripEpochDay = selectedTripEpochDay.coerceAtMost(today)
        val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, 3)]

        updateTripPeriodSeg(tripChartMode)
        tripScopeToggle.text = if (tripHistoryScope == 0) "Όλες" else "Περίοδος"
        clearTripsLink.visibility = if (trips.isEmpty()) View.GONE else View.VISIBLE

        val allStats = MaintenanceEvaluator.analyzeTrips(trips, today)
        val periodTrips = MaintenanceEvaluator.tripsInSelectedPeriod(trips, period, selectedTripEpochDay)
        val periodStats = MaintenanceEvaluator.analyzeTrips(periodTrips, selectedTripEpochDay)

        val canStep = MaintenanceEvaluator.canStepForward(selectedTripEpochDay, period, today)
        tripPeriodNavLabel.text = MaintenanceEvaluator.formatPeriodNavigatorLabel(period, selectedTripEpochDay, today)
        tripNextBtn.isEnabled = canStep
        tripNextBtn.alpha = if (canStep) 1f else 0.3f
        tripResetTodayLink.visibility = if (canStep) View.VISIBLE else View.GONE

        val buckets: List<TripChartBucket>
        val highlightIdx: Int
        val emptyMsg: String
        when (period) {
            TripViewPeriod.DAY -> {
                val (dayBuckets, ordered) = MaintenanceEvaluator.buildDayTripsBuckets(periodTrips)
                buckets = dayBuckets
                lastDayOrderedTrips = ordered
                highlightIdx = if (ordered.isNotEmpty()) ordered.indices.maxByOrNull { ordered[it].distanceKm } ?: -1 else -1
                emptyMsg = "Καμία διαδρομή αυτή την ημέρα"
            }
            TripViewPeriod.WEEK -> {
                val (weekBuckets, mondayDay) = MaintenanceEvaluator.buildWeekDailyBuckets(periodTrips, selectedTripEpochDay)
                buckets = weekBuckets
                lastWeekMondayEpochDay = mondayDay
                highlightIdx = if (today in mondayDay..(mondayDay + 6L)) (today - mondayDay).toInt() else buckets.indices.maxByOrNull { buckets[it].distanceKm } ?: -1
                emptyMsg = "Καμία διαδρομή αυτή την εβδομάδα"
            }
            TripViewPeriod.MONTH -> {
                val (monthBuckets, spanStarts) = MaintenanceEvaluator.buildMonthSpanBuckets(periodTrips, selectedTripEpochDay)
                buckets = monthBuckets
                lastMonthSpanStarts = spanStarts
                highlightIdx = buckets.indices.maxByOrNull { buckets[it].distanceKm } ?: -1
                emptyMsg = "Καμία διαδρομή αυτόν τον μήνα"
            }
            TripViewPeriod.YEAR -> {
                val (yearBuckets, yearVal) = MaintenanceEvaluator.buildYearMonthlyBuckets(periodTrips, selectedTripEpochDay)
                buckets = yearBuckets
                lastYearValue = yearVal
                highlightIdx = if (yearVal == LocalDate.ofEpochDay(today).year) LocalDate.ofEpochDay(today).monthValue - 1 else buckets.indices.maxByOrNull { buckets[it].distanceKm } ?: -1
                emptyMsg = "Καμία διαδρομή αυτό το έτος"
            }
        }
        tripChartView.setData(buckets, palette, highlightIndex = highlightIdx, emptyMessage = emptyMsg)

        // Inline animated KPI strip
        AppMotion.animateValueText(kpiKmValue, periodStats.totalKm.toFloat(), TAG_KPI_KM) {
            MaintenanceEvaluator.formatTripKmOneDecimal(it.toDouble())
        }
        AppMotion.animateValueText(kpiCountValue, periodStats.totalTrips.toFloat(), TAG_KPI_COUNT) {
            it.roundToLong().toString()
        }
        if (periodStats.totalTrips > 0) {
            AppMotion.animateValueText(kpiAvgSpeedValue, periodStats.avgSpeedKmh.toFloat(), TAG_KPI_SPEED) {
                "${it.roundToLong()} km/h"
            }
        } else {
            kpiAvgSpeedValue.setTag(TAG_KPI_SPEED, 0f)
            kpiAvgSpeedValue.text = "—"
        }

        // History list
        val displayedTrips = if (tripHistoryScope == 0) periodTrips else trips
        tripHistorySummaryView.text = if (tripHistoryScope == 0) {
            "Εμφανίζονται ${displayedTrips.size} διαδρομές επιλεγμένης περιόδου"
        } else {
            "Εμφανίζονται ${displayedTrips.size} διαδρομές συνολικά"
        }
        tripsListGroup.removeAllViews()
        if (displayedTrips.isEmpty()) {
            tripsListGroup.addView(
                UiTheme.createListRow(
                    this, palette, "Δεν υπάρχουν διαδρομές",
                    "Ξεκινήστε καταγραφή ή αλλάξτε περίοδο.", showChevron = false
                )
            )
        } else {
            val rows = displayedTrips.take(100).map { trip ->
                val routeLabel = trip.routeType().label
                val sub = "${MaintenanceEvaluator.formatDurationMinutes(trip.durationMinutes())} • $routeLabel • ${trip.avgSpeedKmh().roundToLong()} km/h"
                UiTheme.createListRowAnchored(
                    context = this,
                    p = palette,
                    title = MaintenanceEvaluator.formatDateTime(trip.startTimeMs),
                    subtitle = sub,
                    trailingText = MaintenanceEvaluator.formatTripKmOneDecimal(trip.distanceKm),
                    trailingColor = palette.textPrimary,
                    onClick = { v -> AppDialogs.showTripDetailDialog(this, palette, trip, anchor = v) }
                )
            }
            populateGroupedRows(tripsListGroup, rows)
        }

        // Analytics bars & grouped metrics
        val totalRouteKm = (periodStats.routeCityKm + periodStats.routeSuburbanKm + periodStats.routeHighwayKm).coerceAtLeast(0.0)
        if (totalRouteKm > 0.0) {
            val cPct = ((periodStats.routeCityKm * 100.0) / totalRouteKm).roundToLong()
            val sPct = ((periodStats.routeSuburbanKm * 100.0) / totalRouteKm).roundToLong()
            val hPct = (100L - cPct - sPct).coerceAtLeast(0L)
            routeMixText.text = "Πόλη $cPct% • Περιφ. $sPct% • Εθνική $hPct%"
            updateSegmentBar(routeBarTrack, listOf(routeCityFill to periodStats.routeCityKm.toFloat(), routeSuburbanFill to periodStats.routeSuburbanKm.toFloat(), routeHighwayFill to periodStats.routeHighwayKm.toFloat()))
        } else {
            routeMixText.text = "Χωρίς δεδομένα περιόδου"
            routeBarTrack.visibility = View.GONE
        }

        val totalSpeedKm = (periodStats.speedLowKm + periodStats.speedMidKm + periodStats.speedHighKm).coerceAtLeast(0.0)
        if (totalSpeedKm > 0.0) {
            speedMixText.text = "<50 km/h ${periodStats.speedLowPercent}% • 50–90 ${periodStats.speedMidPercent}% • ≥90 ${periodStats.speedHighPercent}%"
            updateSegmentBar(speedBarTrack, listOf(speedLowFill to periodStats.speedLowKm.toFloat(), speedMidFill to periodStats.speedMidKm.toFloat(), speedHighFill to periodStats.speedHighKm.toFloat()))
        } else {
            speedMixText.text = "Χωρίς δεδομένα ταχύτητας"
            speedBarTrack.visibility = View.GONE
        }

        populateGroupedRows(
            periodMetricsGroup,
            listOf(
                UiTheme.createListRow(this, palette, "Μέγιστη ταχύτητα", trailingText = if (periodStats.maxSpeedKmh > 0.0) "${periodStats.maxSpeedKmh.roundToLong()} km/h" else "—", showChevron = false),
                UiTheme.createListRow(this, palette, "Μέση / Μεγ. διαδρομή", trailingText = if (periodStats.totalTrips > 0) "${MaintenanceEvaluator.formatTripKmOneDecimal(periodStats.avgTripKm)} / ${MaintenanceEvaluator.formatTripKmOneDecimal(periodStats.longestTripKm)}" else "—", showChevron = false),
                UiTheme.createListRow(this, palette, "Μέση διάρκεια", trailingText = if (periodStats.totalTrips > 0) MaintenanceEvaluator.formatDurationMinutes(periodStats.avgDurationMinutes) else "—", showChevron = false),
                UiTheme.createListRow(this, palette, "Συνολικός χρόνος", trailingText = if (periodStats.totalTrips > 0) MaintenanceEvaluator.formatDurationMinutes(periodStats.totalDurationMinutes) else "—", showChevron = false)
            )
        )

        populateGroupedRows(
            overallMetricsGroup,
            listOf(
                UiTheme.createListRow(this, palette, "Σήμερα / Εβδομάδα", trailingText = "${MaintenanceEvaluator.formatKmWhole(allStats.todayKm)} / ${MaintenanceEvaluator.formatKmWhole(allStats.weekKm)}", showChevron = false),
                UiTheme.createListRow(this, palette, "Μήνας / Έτος", trailingText = "${MaintenanceEvaluator.formatKmWhole(allStats.monthKm)} / ${MaintenanceEvaluator.formatKmWhole(allStats.yearKm)}", showChevron = false),
                UiTheme.createListRow(this, palette, "Μ.Ο. ανά ημέρα οδήγησης", trailingText = if (allStats.activeDrivingDays > 0) MaintenanceEvaluator.formatTripKmOneDecimal(allStats.avgKmPerActiveDay) else "—", showChevron = false),
                UiTheme.createListRow(this, palette, "Εκτίμηση έτους", trailingText = if (allStats.totalTrips > 0) MaintenanceEvaluator.formatKmWhole(allStats.estimatedYearlyKm) else "—", showChevron = false)
            )
        )

        if (allStats.isMostlyCityDriving && prefs.getVehicleProfile().fuelType.usesEngineOil) {
            cityTipBanner.text = "Πολλές σύντομες διαδρομές πόλης (${allStats.shortCityPercent}%): εξετάστε συχνότερη αλλαγή λαδιού."
            cityTipBanner.visibility = View.VISIBLE
        } else {
            cityTipBanner.visibility = View.GONE
        }
    }

    private fun renderArchiveTab() {
        val today = LocalDate.now().toEpochDay()
        val docs = MaintenanceEvaluator.evaluateDocumentsSorted(prefs.getDocuments(), today)
        documentsGroup.removeAllViews()
        if (docs.isEmpty()) {
            documentsGroup.addView(
                UiTheme.createListRow(this, palette, "Δεν υπάρχουν έγγραφα", "Πατήστε «+ Προσθήκη».", showChevron = false)
            )
        } else {
            val docRows = docs.map { eval ->
                val (c, _) = UiTheme.statusColors(palette, eval.status)
                val sub = eval.document.expiryEpochDay?.let { "Λήξη: ${MaintenanceEvaluator.formatDate(it)}" }
                    ?: "Χωρίς ημερομηνία λήξης"
                UiTheme.createListRowAnchored(
                    this, palette, eval.document.name, sub,
                    formatDocTrailing(eval),
                    if (eval.status == MaintenanceStatus.OK || eval.status == MaintenanceStatus.UNKNOWN) palette.textSecondary else c,
                    c
                ) { v -> AppDialogs.showDocumentActionsDialog(this, palette, prefs, eval, anchor = v) { refreshAllUi() } }
            }
            populateGroupedRows(documentsGroup, docRows)
        }

        val entries = prefs.getServiceLog()
        val totalEur = entries.mapNotNull { it.costEur }.sum()
        serviceCostSummaryView.text = if (entries.isEmpty()) {
            "Καταγράψτε τα σέρβις και τα έξοδα του οχήματος."
        } else {
            "Σύνολο: ${MaintenanceEvaluator.formatEur(totalEur)} • ${entries.size} καταχωρήσεις"
        }

        serviceLogGroup.removeAllViews()
        if (entries.isEmpty()) {
            serviceLogGroup.addView(
                UiTheme.createListRow(this, palette, "Κενό βιβλίο σέρβις", "Πατήστε «+ Καταχώρηση».", showChevron = false)
            )
        } else {
            val logRows = entries.map { entry ->
                val meta = "${MaintenanceEvaluator.formatDate(entry.epochDay)} • ${MaintenanceEvaluator.formatKmWhole(entry.odometerKm)}" +
                    (if (entry.workshop.isNotBlank()) " • ${entry.workshop}" else "")
                UiTheme.createListRowAnchored(
                    this, palette, entry.title, meta,
                    entry.costEur?.let { MaintenanceEvaluator.formatEur(it) },
                    palette.textPrimary
                ) { v -> AppDialogs.showServiceLogActionsDialog(this, palette, prefs, entry, anchor = v) { refreshAllUi() } }
            }
            populateGroupedRows(serviceLogGroup, logRows)
        }
    }

    private fun renderSettingsScreen() {
        val profile = prefs.getVehicleProfile()
        val app = prefs.getAppAppearance()

        // 1. Vehicle
        val vehicleCount = prefs.getAllVehicleIds().size
        val garageSub = if (vehicleCount == 1) {
            "1 όχημα • Πατήστε για προσθήκη"
        } else {
            "$vehicleCount οχήματα • Ενεργό: ${profile.resolvedDisplayName()}"
        }
        populateGroupedRows(
            settingsVehicleGroup,
            listOf(
                UiTheme.createListRowAnchored(this, palette, "Οχήματα / Εναλλαγή", garageSub) { v ->
                    openGarageSwitcher(v)
                },
                UiTheme.createListRowAnchored(this, palette, "Στοιχεία οχήματος", "${profile.resolvedDisplayName()} • ${profile.effectiveFuelLabel()}") { v ->
                    AppDialogs.showEditVehicleProfileDialog(this, palette, prefs, anchor = v) { refreshAllUi() }
                },
                UiTheme.createListRowAnchored(this, palette, "Οδηγός νέου οχήματος", "Αλλαγή μάρκας, μοντέλου & προγράμματος") { v ->
                    AppDialogs.showVehicleSetupWizard(this, palette, prefs, isFirstRun = false, anchor = v) { refreshAllUi() }
                },
                UiTheme.createListRow(this, palette, "Οδηγός αρχικής ρύθμισης", "Επεξήγηση εφαρμογής, άδειες & βασικές ρυθμίσεις") {
                    closeSettings()
                    isOnboardingOpen = true
                    onboardingStep = 0
                    onboardingController.show(0, isFirstRun = false)
                },
                UiTheme.createListRowAnchored(this, palette, "Όριο ειδοποίησης σέρβις", trailingText = MaintenanceEvaluator.formatKmWhole(prefs.getGlobalLeadKm())) { v ->
                    AppDialogs.showGlobalLeadDialog(this, palette, prefs, anchor = v) { refreshAllUi() }
                },
                UiTheme.createListRowAnchored(this, palette, "Επαναφορά προτύπου σέρβις", "Προτεινόμενα διαστήματα για ${profile.fuelType.shortLabel}") { v ->
                    confirmResetDefaults(v)
                }
            )
        )

        // 2. Automatic Tracking (Bluetooth & GPS)
        val btAddr = prefs.getCarBtAddress()
        val btName = prefs.getCarBtName()
        val fine = PermissionHelper.hasFineLocation(this)
        val bgLoc = PermissionHelper.hasBackgroundLocation(this)
        val btOk = PermissionHelper.hasBluetoothConnect(this)
        val notifOk = PermissionHelper.hasNotificationPermission(this)
        val batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(this)
        val ready = PermissionHelper.isReadyForSilentAutoStart(this)

        val trackingRows = ArrayList<View>()
        trackingRows.add(
            UiTheme.createListRow(
                this, palette, "Συσκευή Bluetooth",
                btAddr?.let { "${btName ?: it} ($it)" } ?: "Δεν έχει επιλεγεί"
            ) { onPickBluetoothClicked() }
        )

        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiTheme.dp(this@MainActivity, 56)
            setPadding(UiTheme.dp(this@MainActivity, 16), UiTheme.dp(this@MainActivity, 10), UiTheme.dp(this@MainActivity, 16), UiTheme.dp(this@MainActivity, 10))
            addView(TextView(this@MainActivity).apply {
                text = "Αυτόματη έναρξη με Bluetooth"
                setTextColor(palette.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val sw = Switch(this@MainActivity).apply {
                UiTheme.styleSwitch(this, palette)
                suppressSwitchCallback = true
                isChecked = prefs.isTrackingEnabled()
                suppressSwitchCallback = false
                setOnCheckedChangeListener { _, isChecked ->
                    if (!suppressSwitchCallback) onAutoTrackingToggled(isChecked)
                }
            }
            addView(sw)
        }
        trackingRows.add(switchRow)

        if (CompanionHelper.isSupported(this) && btAddr != null) {
            val associated = CompanionHelper.isDeviceAssociated(this, btAddr)
            trackingRows.add(
                UiTheme.createListRow(
                    this, palette, "Αξιόπιστο ξύπνημα (Companion)",
                    if (associated) "Ενεργό για το $btName" else "Προτείνεται για Android 12+",
                    if (associated) "Ενεργό" else "Ρύθμιση",
                    if (associated) palette.okColor else palette.accent
                ) { onAssociateCompanionClicked() }
            )
        }

        trackingRows.add(
            UiTheme.createListRow(
                this, palette, "Άδειες συστήματος",
                if (ready) "Όλες οι άδειες είναι έτοιμες" else "Λείπουν ρυθμίσεις για αυτόματη έναρξη",
                if (ready) "OK" else "Έλεγχος",
                if (ready) palette.okColor else palette.soonColor,
                if (ready) palette.okColor else palette.soonColor
            ) {
                permissionsExpanded = !permissionsExpanded
                renderSettingsScreen()
            }
        )

        settingsPermDetailBox.removeAllViews()
        settingsPermDetailBox.visibility = if (permissionsExpanded) View.VISIBLE else View.GONE
        if (permissionsExpanded) {
            val lines = ArrayList<String>()
            lines.add("${if (fine) "✓" else "!"} Ακριβής τοποθεσία (GPS)")
            lines.add("${if (bgLoc) "✓" else "!"} Τοποθεσία «Να επιτρέπεται πάντα»")
            lines.add("${if (batteryOk) "✓" else "!"} Μπαταρία «Χωρίς περιορισμό»")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) lines.add("${if (btOk) "✓" else "!"} Σύνδεση Bluetooth")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) lines.add("${if (notifOk) "✓" else "!"} Ειδοποιήσεις")
            settingsPermDetailBox.addView(TextView(this).apply {
                text = lines.joinToString("\n")
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(UiTheme.dp(this@MainActivity, 3).toFloat(), 1f)
                setPadding(UiTheme.dp(this@MainActivity, 2), 0, 0, UiTheme.dp(this@MainActivity, 10))
            })
            val feedback = lastPermissionNotice ?: prefs.getLastAutoStartIssue()
            if (feedback != null) {
                settingsPermDetailBox.addView(TextView(this).apply {
                    text = feedback
                    setTextColor(palette.overdueColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(UiTheme.dp(this@MainActivity, 2), 0, 0, UiTheme.dp(this@MainActivity, 8))
                })
            }
            if (PermissionHelper.missingRuntimePermissions(this).isNotEmpty()) {
                settingsPermDetailBox.addView(UiTheme.createButton(this, palette, "Παροχή αδειών", primary = true).apply {
                    layoutParams = fullWidthBtnLp()
                    setOnClickListener { requestMissingRuntimePermissions() }
                })
            }
            if (fine && !bgLoc) {
                settingsPermDetailBox.addView(UiTheme.createButton(this, palette, "Τοποθεσία «Πάντα»", primary = true).apply {
                    layoutParams = fullWidthBtnLp()
                    setOnClickListener { requestBackgroundLocationWithExplanation() }
                })
            }
            if (!batteryOk) {
                settingsPermDetailBox.addView(UiTheme.createButton(this, palette, "Μπαταρία: Χωρίς περιορισμό", primary = true).apply {
                    layoutParams = fullWidthBtnLp()
                    setOnClickListener { requestIgnoreBatteryOptimizations() }
                })
            }
            settingsPermDetailBox.addView(UiTheme.createButton(this, palette, "Ρυθμίσεις Android").apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                setOnClickListener { openAppSettings() }
            })
            trackingRows.add(settingsPermDetailBox)
        }
        populateGroupedRows(settingsTrackingGroup, trackingRows)

        // 3. Appearance & Odometer
        populateGroupedRows(
            settingsAppearanceGroup,
            listOf(
                UiTheme.createListRowAnchored(this, palette, "Στυλ οδομέτρου", app.odometerStyle.description, app.odometerStyle.label) { v ->
                    AppDialogs.showOdometerStylePickerDialog(this, palette, prefs, anchor = v) {
                        AppMotion.animateOdometerStyleChange(odometerView) {
                            renderOdometer()
                        }
                        renderSettingsScreen()
                    }
                },
                UiTheme.createListRowAnchored(this, palette, "Θέμα, χρώμα & επιφάνεια", "${app.themeMode.label} • ${app.surfaceStyle.label}") { v ->
                    openAppearanceDialog(v)
                }
            )
        )

        // 4. Data & App
        val channel = AppUpdater.currentChannel()
        val updateSub = updateStatusNote
            ?: "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) • ${channel.label}"
        populateGroupedRows(
            settingsDataGroup,
            listOf(
                UiTheme.createListRow(this, palette, "Εξαγωγή αντιγράφου (JSON)", "Αποθήκευση όλων των δεδομένων") { startBackupExport() },
                UiTheme.createListRow(this, palette, "Επαναφορά από αντίγραφο", "Φόρτωση αποθηκευμένου αρχείου JSON") { startBackupImport() },
                UiTheme.createListRow(
                    this, palette,
                    if (updateCheckInFlight) "Έλεγχος στο GitHub…" else "Έλεγχος ενημερώσεων",
                    updateSub,
                    channel.label,
                    palette.accent
                ) { if (!updateCheckInFlight) runManualUpdateCheck() }
            )
        )
    }

    // -------------------------------------------------------------------------
    // Small UI Helpers
    // -------------------------------------------------------------------------

    private fun populateGroupedRows(container: LinearLayout, rows: List<View>) {
        container.removeAllViews()
        rows.forEachIndexed { idx, view ->
            if (idx > 0) container.addView(UiTheme.insetDivider(this, palette))
            container.addView(view)
        }
    }

    private fun makeTextAction(label: String, accent: Boolean = false, onClick: () -> Unit): TextView =
        makeTextActionAnchored(label, accent) { onClick() }

    private fun makeTextActionAnchored(label: String, accent: Boolean = false, onClick: (View) -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(if (accent) palette.accent else palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            isClickable = true
            isFocusable = true
            gravity = Gravity.CENTER
            minHeight = UiTheme.dp(this@MainActivity, 40)
            background = UiTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 8)
            setPadding(UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 4))
            setOnClickListener { v -> onClick(v) }
        }
    }

    private fun makeNavArrow(symbol: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 20)
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this@MainActivity, 40), UiTheme.dp(this@MainActivity, 40))
            setOnClickListener { onClick() }
        }
    }

    private fun buildInlineKpi(label: String): Pair<LinearLayout, TextView> {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val value = TextView(this).apply {
            text = "—"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        col.addView(value)
        col.addView(TextView(this).apply {
            text = label
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, UiTheme.dp(this@MainActivity, 2), 0, 0)
        })
        return col to value
    }

    private fun verticalHairline(): View {
        return View(this).apply {
            setBackgroundColor(palette.cardBorder)
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this@MainActivity, 1), UiTheme.dp(this@MainActivity, 28)).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        }
    }

    private fun fullWidthBtnLp(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = UiTheme.dp(this@MainActivity, 8)
        }

    private fun formatShortKm(rem: Double): String =
        if (rem <= 0.0) "-${MaintenanceEvaluator.formatKmWhole(abs(rem))}" else MaintenanceEvaluator.formatKmWhole(rem)

    private fun formatItemTrailing(eval: ItemEvaluation): String = when {
        eval.status == MaintenanceStatus.UNKNOWN -> "—"
        eval.remainingKm != null && eval.remainingKm <= 0.0 -> "-${MaintenanceEvaluator.formatKmWhole(abs(eval.remainingKm))}"
        eval.remainingDays != null && eval.remainingDays <= 0L -> "-${abs(eval.remainingDays)} ημ."
        eval.remainingKm != null -> MaintenanceEvaluator.formatKmWhole(eval.remainingKm)
        eval.remainingDays != null -> "${eval.remainingDays} ημ."
        else -> MaintenanceEvaluator.formatStatusLabel(eval.status)
    }

    private fun formatDocTrailing(eval: DocumentEvaluation): String {
        val days = eval.remainingDays ?: return "—"
        return when {
            days < 0L -> "-${abs(days)} ημ."
            days == 0L -> "Σήμερα"
            else -> "$days ημ."
        }
    }

    private fun formatCustomCheckTrailing(eval: CustomCheckEvaluation): String = when {
        eval.status == MaintenanceStatus.UNKNOWN -> "—"
        eval.remainingKm != null && eval.remainingKm <= 0.0 -> "-${MaintenanceEvaluator.formatKmWhole(abs(eval.remainingKm))}"
        eval.remainingDays != null && eval.remainingDays < 0L -> "-${abs(eval.remainingDays)} ημ."
        eval.remainingDays != null && eval.remainingDays == 0L -> "Σήμερα"
        eval.remainingDays != null -> "${eval.remainingDays} ημ."
        eval.remainingKm != null -> MaintenanceEvaluator.formatKmWhole(eval.remainingKm)
        else -> MaintenanceEvaluator.formatStatusLabel(eval.status)
    }

    private fun updateSegmentBar(track: View, segments: List<Pair<View, Float>>) {
        val total = segments.sumOf { it.second.toDouble() }.toFloat()
        if (total <= 0f) {
            track.visibility = View.GONE
            return
        }
        track.visibility = View.VISIBLE
        for ((view, weight) in segments) {
            val safe = weight.coerceAtLeast(0f)
            if (safe > 0f) {
                view.visibility = View.VISIBLE
                (view.layoutParams as LinearLayout.LayoutParams).weight = safe
            } else {
                view.visibility = View.GONE
                (view.layoutParams as LinearLayout.LayoutParams).weight = 0f
            }
        }
        track.requestLayout()
    }

    // -------------------------------------------------------------------------
    // Actions: Updates, Maps, Backup, Bluetooth, Companion, Permissions
    // -------------------------------------------------------------------------

    private fun openGarageSwitcher(anchor: View? = null) {
        AppDialogs.showGarageSwitcherSheet(
            activity = this,
            p = palette,
            prefs = prefs,
            anchor = anchor,
            onSwitchVehicle = { targetId ->
                if (targetId != prefs.getActiveVehicleId() && prefs.setActiveVehicleId(targetId)) {
                    CompanionHelper.syncObservation(this)
                    MaintenanceAlarmScheduler.syncSchedule(this)
                    recreate()
                    @Suppress("DEPRECATION")
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                }
            },
            onAddVehicle = {
                AppDialogs.showAddVehicleSheet(
                    activity = this,
                    p = palette,
                    prefs = prefs,
                    anchor = anchor,
                    onVehicleCreated = {
                        CompanionHelper.syncObservation(this)
                        MaintenanceAlarmScheduler.syncSchedule(this)
                        recreate()
                        @Suppress("DEPRECATION")
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                    }
                )
            },
            onOpenVehicleInfo = {
                AppDialogs.showVehicleInfoDialog(
                    activity = this,
                    p = palette,
                    prefs = prefs,
                    anchor = anchor,
                    onVehicleChanged = { refreshAllUi() },
                    onOpenAppearance = { openAppearanceDialog(anchor) },
                    onDeleteVehicle = {
                        if (prefs.deleteVehicle(prefs.getActiveVehicleId())) {
                            CompanionHelper.syncObservation(this)
                            MaintenanceAlarmScheduler.syncSchedule(this)
                            recreate()
                            @Suppress("DEPRECATION")
                            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                        }
                    }
                )
            }
        )
    }

    private fun openAppearanceDialog(anchor: View? = null) {
        AppDialogs.showAppearanceDialog(this, palette, prefs, anchor = anchor) { recreate() }
    }

    private fun runManualUpdateCheck() {
        updateCheckInFlight = true
        renderSettingsScreen()
        AppUpdater.checkForUpdateAsync(this, force = true) { result ->
            if (isFinishing || isDestroyed) return@checkForUpdateAsync
            updateCheckInFlight = false
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    updateStatusNote = "Διαθέσιμη έκδοση ${result.release.tagName}!"
                    AppDialogs.showUpdateAvailableDialog(this, palette, prefs, result.release, allowSkip = false)
                }
                is UpdateCheckResult.UpToDate -> {
                    updateStatusNote = "Ενημερωμένη • v${BuildConfig.VERSION_NAME}"
                    Toast.makeText(this, "Η εφαρμογή είναι ενημερωμένη!", Toast.LENGTH_SHORT).show()
                }
                is UpdateCheckResult.Error -> {
                    updateStatusNote = result.message
                    Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                }
            }
            if (isSettingsOpen) renderSettingsScreen()
        }
    }

    private fun openParkingInMaps() {
        val spot = prefs.getParkingSpot() ?: return
        val lat = String.format(Locale.US, "%.6f", spot.latitude)
        val lon = String.format(Locale.US, "%.6f", spot.longitude)
        val label = Uri.encode(prefs.getVehicleProfile().resolvedDisplayName())
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon($label)")))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$lat,$lon")))
            } catch (_: Exception) {
                Toast.makeText(this, "Δεν βρέθηκε εφαρμογή χαρτών.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startBackupExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "CarMonitor_Backup_${LocalDate.now()}.json")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_EXPORT_BACKUP)
        } catch (_: Exception) {
            Toast.makeText(this, "Δεν άνοιξε ο διαχειριστής αρχείων.", Toast.LENGTH_LONG).show()
        }
    }

    private fun startBackupImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_IMPORT_BACKUP)
        } catch (_: Exception) {
            Toast.makeText(this, "Δεν άνοιξε ο διαχειριστής αρχείων.", Toast.LENGTH_LONG).show()
        }
    }

    private fun writeBackupToUri(uri: Uri) {
        val appCtx = applicationContext
        AppExecutors.io.execute {
            val ok = try {
                val json = PrefsRepository(appCtx).exportBackupJson()
                appCtx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("Null stream")
                true
            } catch (_: Exception) {
                false
            }
            AppExecutors.runOnMain {
                if (isFinishing || isDestroyed) return@runOnMain
                Toast.makeText(
                    this,
                    if (ok) "Το αντίγραφο αποθηκεύτηκε!" else "Αποτυχία αποθήκευσης.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun readAndConfirmBackupFromUri(uri: Uri) {
        val appCtx = applicationContext
        AppExecutors.io.execute {
            val raw = try {
                appCtx.contentResolver.openInputStream(uri)?.use { input ->
                    val maxBytes = JsonCodec.MAX_BACKUP_BYTES
                    val bytes = ByteArray(maxBytes + 1)
                    var total = 0
                    while (total < bytes.size) {
                        val read = input.read(bytes, total, bytes.size - total)
                        if (read == -1) break
                        total += read
                    }
                    if (total > maxBytes) null else String(bytes, 0, total, Charsets.UTF_8)
                }
            } catch (_: Exception) {
                null
            }
            val preview = raw?.let { PrefsRepository(appCtx).previewBackupJson(it) }
            AppExecutors.runOnMain {
                if (isFinishing || isDestroyed) return@runOnMain
                if (raw == null || preview == null) {
                    Toast.makeText(this, "Μη έγκυρο αρχείο αντιγράφου CarMonitor.", Toast.LENGTH_LONG).show()
                    return@runOnMain
                }
                val vehiclesLine = if (preview.vehiclesCount > 1) "Οχήματα: ${preview.vehiclesCount}\n" else ""
                val msg = vehiclesLine +
                    "Οδόμετρο: ${MaintenanceEvaluator.formatKmWhole(preview.odometerKm)}\n" +
                    "Συντηρήσεις: ${preview.itemsCount} • Έλεγχοι: ${preview.customChecksCount}\n" +
                    "Έγγραφα: ${preview.documentsCount} • Σέρβις: ${preview.serviceLogCount}\n" +
                    "Διαδρομές: ${preview.tripsCount}\n\n" +
                    "Τα τωρινά δεδομένα θα αντικατασταθούν."
                AppDialogs.showConfirmSheet(
                    this, palette, "Επαναφορά αντιγράφου", msg, "Επαναφορά"
                ) {
                    if (prefs.importBackupJson(raw)) {
                        CompanionHelper.syncObservation(this)
                        MaintenanceAlarmScheduler.syncSchedule(this)
                        val ctx = applicationContext
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(ctx) }
                        Toast.makeText(this, "Η επαναφορά ολοκληρώθηκε!", Toast.LENGTH_LONG).show()
                        recreate()
                    } else {
                        AppSnackbar.show(this, palette, "Αποτυχία επαναφοράς.")
                    }
                }
            }
        }
    }

    private fun confirmResetDefaults(anchor: View? = null) {
        val profile = prefs.getVehicleProfile()
        val timingPart = if (profile.fuelType == FuelType.ELECTRIC) "" else " • ${profile.timingType.label}"
        AppDialogs.showConfirmSheet(
            this, palette, "Επαναφορά προτύπου",
            "Να επανέλθει το πρόγραμμα στα προτεινόμενα για ${profile.fuelType.label}$timingPart; Οι ημερομηνίες σας θα μηδενιστούν.",
            "Επαναφορά", danger = true, anchor = anchor
        ) {
            prefs.resetToOfficialDefaults()
            refreshAllUi()
        }
    }

    private fun openBluetoothSettings() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(this, "Ανοίξτε τις Ρυθμίσεις Bluetooth.", Toast.LENGTH_LONG).show()
        }
    }

    private fun onPickBluetoothClicked(anchor: View? = null) {
        if (!PermissionHelper.hasBluetoothConnect(this)) {
            lastPermissionNotice = "Χρειάζεται άδεια «Κοντινές συσκευές (Bluetooth)»."
            if (::onboardingController.isInitialized && onboardingController.isShowing()) {
                val btPerm = arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
                onboardingController.recordPermissionRequested(btPerm)
                requestPermissions(btPerm, REQ_PERMISSIONS)
                return
            }
            permissionsExpanded = true
            if (isSettingsOpen) renderSettingsScreen() else openSettings(expandPermissions = true)
            requestMissingRuntimePermissions()
            return
        }
        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter ?: run {
            Toast.makeText(this, "Η συσκευή δεν διαθέτει Bluetooth.", Toast.LENGTH_LONG).show()
            return
        }
        if (!adapter.isEnabled) {
            AppDialogs.showConfirmSheet(
                this, palette, "Bluetooth ανενεργό",
                "Ενεργοποιήστε το Bluetooth του κινητού σας.",
                "Ρυθμίσεις Bluetooth"
            ) { openBluetoothSettings() }
            return
        }
        val bonded: Collection<BluetoothDevice> = try {
            adapter.bondedDevices ?: emptySet()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Δεν υπάρχει άδεια Bluetooth.", Toast.LENGTH_LONG).show()
            return
        }
        val selectedAddress = prefs.getCarBtAddress()
        val connectedAddrs = BluetoothHelper.getConnectedAddressesSync(btManager, bonded).toMutableSet()
        val initialList = BluetoothHelper.buildDeviceList(bonded, connectedAddrs, selectedAddress)

        val (dialog, updateRows) = AppDialogs.showBluetoothPickerDialog(
            activity = this,
            p = palette,
            initialDevices = initialList,
            hasSelectedDevice = selectedAddress != null,
            anchor = anchor ?: settingsTrackingGroup,
            onSelectDevice = { address, name ->
                prefs.setCarBtDevice(address, name)
                if (PermissionHelper.hasFineLocation(this)) prefs.setTrackingEnabled(true)
                CompanionHelper.syncObservation(this)
                CarConnectionHandler.startIfCarAlreadyConnected(this)
                refreshAllUi()
                if (::onboardingController.isInitialized && onboardingController.isShowing()) {
                    onboardingController.refreshLiveStatus()
                }
            },
            onClearSelection = {
                prefs.setCarBtDevice(null, null)
                CompanionHelper.syncObservation(this)
                refreshAllUi()
                if (::onboardingController.isInitialized && onboardingController.isShowing()) {
                    onboardingController.refreshLiveStatus()
                }
            },
            onOpenBtSettings = { openBluetoothSettings() }
        )
        BluetoothHelper.queryActiveAudioProfilesAsync(this, adapter) { extra ->
            runOnUiThread {
                if (dialog.isShowing() && connectedAddrs.addAll(extra)) {
                    updateRows(BluetoothHelper.buildDeviceList(bonded, connectedAddrs, selectedAddress))
                }
            }
        }
    }

    private fun onAssociateCompanionClicked() {
        if (!CompanionHelper.isSupported(this)) {
            Toast.makeText(this, "Δεν υποστηρίζεται σε αυτή τη συσκευή.", Toast.LENGTH_LONG).show()
            return
        }
        if (!PermissionHelper.hasBluetoothConnect(this)) {
            requestMissingRuntimePermissions()
            return
        }
        val cdm = getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager ?: return
        val existingAddress = prefs.getCarBtAddress()?.uppercase(Locale.ROOT)
        val classic = BluetoothDeviceFilter.Builder()
        val le = BluetoothLeDeviceFilter.Builder()
        if (!existingAddress.isNullOrBlank() && BluetoothAdapter.checkBluetoothAddress(existingAddress)) {
            classic.setAddress(existingAddress)
            le.setScanFilter(ScanFilter.Builder().setDeviceAddress(existingAddress).build())
        }
        val req = AssociationRequest.Builder().addDeviceFilter(classic.build()).addDeviceFilter(le.build()).setSingleDevice(false).build()
        val cb = object : CompanionDeviceManager.Callback() {
            @Deprecated("Deprecated in API 33")
            override fun onDeviceFound(intentSender: IntentSender) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) launchCompanionConsent(intentSender)
            }
            override fun onAssociationPending(intentSender: IntentSender) = launchCompanionConsent(intentSender)
            override fun onAssociationCreated(info: AssociationInfo) {
                runOnUiThread { onCompanionAssociated(info.deviceMacAddress?.toString(), info.displayName?.toString()) }
            }
            override fun onFailure(error: CharSequence?) {
                runOnUiThread { Toast.makeText(this@MainActivity, "Δεν ολοκληρώθηκε η σύζευξη.", Toast.LENGTH_LONG).show() }
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) cdm.associate(req, mainExecutor, cb)
            else {
                @Suppress("DEPRECATION")
                cdm.associate(req, cb, Handler(Looper.getMainLooper()))
            }
        } catch (_: Throwable) {
            Toast.makeText(this, "Αδυναμία έναρξης σύζευξης.", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchCompanionConsent(intentSender: IntentSender) {
        try {
            @Suppress("DEPRECATION")
            startIntentSenderForResult(intentSender, REQ_COMPANION, null, 0, 0, 0)
        } catch (_: IntentSender.SendIntentException) {
            Toast.makeText(this, "Αποτυχία ανοίγματος παραθύρου.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun onCompanionAssociated(address: String?, displayName: String?) {
        val clean = address?.trim()?.uppercase(Locale.ROOT) ?: return
        if (clean.isBlank()) return
        val name = displayName?.takeIf { it.isNotBlank() } ?: prefs.getCarBtName() ?: clean
        prefs.setCarBtDevice(clean, name)
        prefs.setTrackingEnabled(true)
        CompanionHelper.startObserving(this, clean)
        MaintenanceAlarmScheduler.syncSchedule(this)
        CarConnectionHandler.startIfCarAlreadyConnected(this)
        refreshAllUi()
        if (::onboardingController.isInitialized && onboardingController.isShowing()) {
            onboardingController.refreshLiveStatus()
        }
        Toast.makeText(this, "Συνδέθηκε το $name!", Toast.LENGTH_LONG).show()
    }

    private fun onAutoTrackingToggled(enabled: Boolean) {
        if (enabled) {
            if (!PermissionHelper.hasFineLocation(this)) {
                prefs.setTrackingEnabled(false)
                lastPermissionNotice = "Χρειάζεται άδεια ακριβούς τοποθεσίας (GPS)."
                permissionsExpanded = true
                renderSettingsScreen()
                requestMissingRuntimePermissions()
                return
            }
            prefs.setTrackingEnabled(true)
            CompanionHelper.syncObservation(this)
            MaintenanceAlarmScheduler.syncSchedule(this)
            if (!PermissionHelper.isReadyForSilentAutoStart(this)) permissionsExpanded = true
            CarConnectionHandler.startIfCarAlreadyConnected(this)
        } else {
            prefs.setTrackingEnabled(false)
            CompanionHelper.syncObservation(this)
            MaintenanceAlarmScheduler.syncSchedule(this)
        }
        refreshAllUi()
    }

    private fun onManualStartClicked() {
        if (!PermissionHelper.hasFineLocation(this)) {
            lastPermissionNotice = "Χρειάζεται άδεια ακριβούς τοποθεσίας (GPS)."
            openSettings(expandPermissions = true)
            requestMissingRuntimePermissions()
            return
        }
        if (!TrackingService.startSafely(this, TrackingService.ACTION_MANUAL_START, vehicleId = prefs.getActiveVehicleId())) {
            Toast.makeText(this, "Αδυναμία έναρξης GPS. Ελέγξτε τις άδειες.", Toast.LENGTH_LONG).show()
        }
    }

    private fun onManualStopClicked() {
        if (!TrackingState.current.serviceRunning) return
        try {
            startService(Intent(this, TrackingService::class.java).setAction(TrackingService.ACTION_STOP_DRIVE))
        } catch (_: Exception) {
            TrackingService.stop(this)
        }
    }

    private fun requestIgnoreBatteryOptimizations() {
        if (PermissionHelper.isIgnoringBatteryOptimizations(this)) {
            prefs.setLastAutoStartIssue(null)
            renderSettingsScreen()
            return
        }
        try {
            startActivity(PermissionHelper.createRequestIgnoreBatteryOptimizationsIntent(this))
        } catch (_: Throwable) {
            try {
                startActivity(PermissionHelper.createBatteryOptimizationSettingsIntent())
            } catch (_: Throwable) {
                openAppSettings()
            }
        }
    }

    private fun requestBackgroundLocationWithExplanation() {
        if (!PermissionHelper.hasFineLocation(this)) {
            requestMissingRuntimePermissions()
            return
        }
        if (PermissionHelper.hasBackgroundLocation(this)) {
            renderSettingsScreen()
            return
        }
        AppDialogs.showConfirmSheet(
            this, palette, "Τοποθεσία «Να επιτρέπεται πάντα»",
            "Απαιτείται ώστε η καταγραφή GPS να ξεκινάει αυτόματα όταν συνδέεται το Bluetooth. Εκτός αυτοκινήτου δεν καταναλώνει μπαταρία.",
            "Συνέχεια"
        ) {
            try {
                requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), REQ_BG_LOCATION)
            } catch (_: Throwable) {
                openAppSettings()
            }
        }
    }

    private fun requestMissingRuntimePermissions() {
        val missing = PermissionHelper.missingRuntimePermissions(this)
        if (missing.isEmpty()) {
            lastPermissionNotice = null
            if (isSettingsOpen) renderSettingsScreen()
            return
        }
        requestPermissions(missing, REQ_PERMISSIONS)
    }

    private fun openAppSettings() {
        try {
            startActivity(PermissionHelper.createAppSettingsIntent(this))
        } catch (_: Exception) {
            Toast.makeText(this, "Ανοίξτε τις Ρυθμίσεις εφαρμογής χειροκίνητα.", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val EXTRA_AUTO_START_DRIVE = "gr.corolla.app.EXTRA_AUTO_START_DRIVE"
        const val EXTRA_VEHICLE_ID = "gr.corolla.app.EXTRA_VEHICLE_ID"
        private const val STATE_CURRENT_TAB = "state_current_tab"
        private const val STATE_SETTINGS_OPEN = "state_settings_open"
        private const val STATE_TRIPS_SUB_TAB = "state_trips_sub_tab"
        private const val STATE_TRIP_CHART_MODE = "state_trip_chart_mode"
        private const val STATE_TRIP_ANCHOR_DAY = "state_trip_anchor_day"
        private const val STATE_TRIP_HISTORY_SCOPE = "state_trip_history_scope"
        private const val STATE_PERMS_EXPANDED = "state_perms_expanded"
        private const val STATE_ONBOARDING_OPEN = "state_onboarding_open"
        private const val STATE_ONBOARDING_STEP = "state_onboarding_step"
        private const val REQ_PERMISSIONS = 101
        private const val REQ_COMPANION = 102
        private const val REQ_EXPORT_BACKUP = 103
        private const val REQ_IMPORT_BACKUP = 104
        private const val REQ_BG_LOCATION = 105
        private const val TAG_KPI_KM = 0x7F0A0101
        private const val TAG_KPI_COUNT = 0x7F0A0102
        private const val TAG_KPI_SPEED = 0x7F0A0103
    }
}
