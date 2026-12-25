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

    private data class OemTabView(
        val container: LinearLayout,
        val indicator: View,
        val icon: ImageView,
        val label: TextView
    )

    private lateinit var prefs: PrefsRepository
    private lateinit var palette: ThemePalette

    private lateinit var mainScroll: ScrollView
    private lateinit var tabHome: LinearLayout
    private lateinit var tabMaintenance: LinearLayout
    private lateinit var tabTrips: LinearLayout
    private lateinit var tabBook: LinearLayout
    private val tabViews = ArrayList<OemTabView>(4)
    private var currentTab = 0

    // Tab 1: Home
    private lateinit var headerTitleView: TextView
    private lateinit var headerSubtitleView: TextView
    private lateinit var headerBadge: TextView
    private lateinit var alertsBanner: LinearLayout
    private lateinit var alertsBannerText: TextView
    private lateinit var odometerView: OdometerView
    private lateinit var odometerStyleBtn: TextView
    private lateinit var odometerHintView: TextView
    private lateinit var nextServiceValueView: TextView
    private lateinit var nextServiceSubView: TextView
    private lateinit var quickParkingValueView: TextView
    private lateinit var quickParkingSubView: TextView
    private lateinit var quickParkingClearView: TextView
    private lateinit var lpgCard: LinearLayout
    private lateinit var lpgStatusBadge: TextView
    private lateinit var lpgBarTrack: LinearLayout
    private lateinit var lpgBarFill: View
    private lateinit var lpgBarSpacer: View
    private lateinit var lpgDetailsView: TextView
    private lateinit var btDeviceText: TextView
    private lateinit var companionRow: LinearLayout
    private lateinit var companionStatusText: TextView
    private lateinit var autoTrackSwitch: Switch
    private lateinit var serviceStatusView: TextView
    private lateinit var permissionsCard: LinearLayout
    private lateinit var permissionsChecklistView: TextView
    private lateinit var permissionFeedbackView: TextView
    private lateinit var grantPermissionsBtn: Button
    private lateinit var grantBgLocationBtn: Button
    private lateinit var grantBatteryOptBtn: Button
    private lateinit var showPermissionsBtn: Button

    // Tab 2: Maintenance
    private var serviceSubTab = 0
    private lateinit var serviceScheduleSection: LinearLayout
    private lateinit var serviceChecksSection: LinearLayout
    private lateinit var serviceSummaryRow: TextView
    private lateinit var oilCard: LinearLayout
    private lateinit var oilStatusBadge: TextView
    private lateinit var oilDetailsView: TextView
    private lateinit var tiresStatusBadge: TextView
    private lateinit var tiresDetailsView: TextView
    private lateinit var batteryStatusBadge: TextView
    private lateinit var batteryDetailsView: TextView
    private lateinit var globalLeadView: TextView
    private lateinit var maintenanceListContainer: LinearLayout

    // Tab 3: Trips
    private var tripsSubTab = 0
    private lateinit var tripsHistorySection: LinearLayout
    private lateinit var tripsStatsSection: LinearLayout
    private var tripChartMode = 0
    private var selectedTripEpochDay: Long = LocalDate.now().toEpochDay()
    private var tripHistoryScope = 0
    private var lastDayOrderedTrips: List<TripRecord> = emptyList()
    private var lastWeekMondayEpochDay: Long = 0L
    private var lastMonthSpanStarts: List<Long> = emptyList()
    private var lastYearValue: Int = 0
    private val tripChartBtns = ArrayList<Button>(4)
    private lateinit var tripPrevBtn: Button
    private lateinit var tripNextBtn: Button
    private lateinit var tripPeriodNavLabel: TextView
    private lateinit var tripResetTodayBtn: Button
    private lateinit var tripChartSummaryView: TextView
    private lateinit var tripChartView: TripChartView
    private lateinit var periodStatsTitleView: TextView
    private lateinit var routeHeaderRow: LinearLayout
    private lateinit var routeCityLabel: TextView
    private lateinit var routeSuburbanLabel: TextView
    private lateinit var routeHighwayLabel: TextView
    private lateinit var routeBarTrack: LinearLayout
    private lateinit var routeCityFill: View
    private lateinit var routeSuburbanFill: View
    private lateinit var routeHighwayFill: View
    private lateinit var speedHeaderRow: LinearLayout
    private lateinit var speedLowLabel: TextView
    private lateinit var speedMidLabel: TextView
    private lateinit var speedHighLabel: TextView
    private lateinit var speedBarTrack: LinearLayout
    private lateinit var speedLowFill: View
    private lateinit var speedMidFill: View
    private lateinit var speedHighFill: View
    private lateinit var statPeriodKmValue: TextView
    private lateinit var statAvgSpeedValue: TextView
    private lateinit var statMaxSpeedValue: TextView
    private lateinit var statAvgLongestValue: TextView
    private lateinit var statAvgDurationValue: TextView
    private lateinit var statTotalDurationValue: TextView
    private lateinit var periodHintView: TextView
    private val tripFilterBtns = ArrayList<Button>(2)
    private lateinit var tripHistorySummaryView: TextView
    private lateinit var tripListContainer: LinearLayout
    private lateinit var clearTripsBtn: Button
    private lateinit var statTodayValue: TextView
    private lateinit var statWeekValue: TextView
    private lateinit var statMonthValue: TextView
    private lateinit var statYearValue: TextView
    private lateinit var statDailyRateValue: TextView
    private lateinit var statActiveDayAvgValue: TextView
    private lateinit var statWeeklyRateValue: TextView
    private lateinit var statMonthlyRateValue: TextView
    private lateinit var tripPeriodHighlightView: TextView
    private lateinit var cityTipBanner: TextView

    // Tab 4: Book & Docs & Settings
    private var bookSubTab = 0
    private lateinit var bookDocsSection: LinearLayout
    private lateinit var bookLogSection: LinearLayout
    private lateinit var bookSettingsSection: LinearLayout
    private lateinit var settingsVehicleSummary: TextView
    private lateinit var settingsAppearanceSummary: TextView
    private lateinit var documentsListContainer: LinearLayout
    private lateinit var serviceCostSummaryView: TextView
    private lateinit var serviceLogContainer: LinearLayout
    private lateinit var updateStatusText: TextView
    private lateinit var checkUpdatesBtn: Button

    private var suppressSwitchCallback = false
    private var lastPermissionNotice: String? = null
    private var maintenanceTabDirty = false
    private var autoUpdateCheckStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PrefsRepository(this)
        prefs.ensureDefaultsSeeded()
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
            serviceSubTab = it.getInt(STATE_SERVICE_SUB_TAB, 0).coerceIn(0, 1)
            tripsSubTab = it.getInt(STATE_TRIPS_SUB_TAB, 0).coerceIn(0, 1)
            bookSubTab = it.getInt(STATE_BOOK_SUB_TAB, 0).coerceIn(0, 2)
            tripChartMode = it.getInt(STATE_TRIP_CHART_MODE, 0).coerceIn(0, 3)
            selectedTripEpochDay = it.getLong(STATE_TRIP_ANCHOR_DAY, today).coerceAtMost(today)
            tripHistoryScope = it.getInt(STATE_TRIP_HISTORY_SCOPE, 0).coerceIn(0, 1)
        }

        setContentView(buildRootLayout())
        configureSystemBars()
        val restoredTab = savedInstanceState?.getInt(STATE_CURRENT_TAB, 0)?.coerceIn(0, 3) ?: 0
        selectTab(restoredTab)
        refreshAllUi()
        handleAutoStartIntent(intent)
        if (savedInstanceState == null && !prefs.isVehicleConfigured()) {
            mainScroll.post {
                if (!isFinishing && !isDestroyed) {
                    AppDialogs.showVehicleSetupWizard(
                        activity = this,
                        p = palette,
                        prefs = prefs,
                        isFirstRun = true,
                        onCompleted = { refreshAllUi() }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_CURRENT_TAB, currentTab)
        outState.putInt(STATE_SERVICE_SUB_TAB, serviceSubTab)
        outState.putInt(STATE_TRIPS_SUB_TAB, tripsSubTab)
        outState.putInt(STATE_BOOK_SUB_TAB, bookSubTab)
        outState.putInt(STATE_TRIP_CHART_MODE, tripChartMode)
        outState.putLong(STATE_TRIP_ANCHOR_DAY, selectedTripEpochDay)
        outState.putInt(STATE_TRIP_HISTORY_SCOPE, tripHistoryScope)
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
        if (!autoUpdateCheckStarted) {
            autoUpdateCheckStarted = true
            AppUpdater.checkForUpdateAsync(this, force = false) { result ->
                if (isFinishing || isDestroyed) return@checkForUpdateAsync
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
        renderLpgCard()
        if (currentTab == 1) {
            maintenanceTabDirty = false
            renderMaintenanceTab()
        } else {
            maintenanceTabDirty = true
        }
        renderAlertsBanner()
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
                "Για αυτόματη εκκίνηση GPS όταν συνδέεται το Bluetooth χωρίς άνοιγμα της εφαρμογής, " +
                    "επιλέξτε «Ρυθμίσεις εφαρμογής» → Άδειες → Τοποθεσία → «Να επιτρέπεται πάντα»."
            }
            refreshAllUi()
            return
        }
        if (requestCode != REQ_PERMISSIONS) return

        val deniedLabels = ArrayList<String>()
        for (i in permissions.indices) {
            val granted = i < grantResults.size && grantResults[i] == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                when (permissions[i]) {
                    Manifest.permission.ACCESS_FINE_LOCATION ->
                        deniedLabels.add("Ακριβής τοποθεσία (GPS)")
                    Manifest.permission.BLUETOOTH_CONNECT ->
                        deniedLabels.add("Σύνδεση Bluetooth")
                    Manifest.permission.POST_NOTIFICATIONS ->
                        deniedLabels.add("Ειδοποιήσεις")
                }
            }
        }

        lastPermissionNotice = if (deniedLabels.isEmpty()) {
            null
        } else {
            "Δεν δόθηκαν άδειες: ${deniedLabels.joinToString(", ")}. " +
                "Μπορείτε να τις ενεργοποιήσετε από το κουμπί «Ρυθμίσεις εφαρμογής»."
        }

        if (prefs.isTrackingEnabled() && !PermissionHelper.hasFineLocation(this)) {
            prefs.setTrackingEnabled(false)
            CompanionHelper.syncObservation(this)
            MaintenanceAlarmScheduler.syncSchedule(this)
        }
        refreshAllUi()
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
                onCompanionAssociated(
                    address = info.deviceMacAddress?.toString(),
                    displayName = info.displayName?.toString()
                )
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
            val safeName = try {
                device.name
            } catch (_: SecurityException) {
                null
            }
            val safeAddress = try {
                device.address
            } catch (_: SecurityException) {
                null
            }
            onCompanionAssociated(safeAddress, safeName)
        }
    }

    private fun handleAutoStartIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_AUTO_START_DRIVE, false) != true) return
        intent.removeExtra(EXTRA_AUTO_START_DRIVE)
        selectTab(0)

        if (!PermissionHelper.hasFineLocation(this)) {
            lastPermissionNotice = "Χρειάζεται άδεια ακριβούς τοποθεσίας (μόνο κατά τη χρήση) για να μετρήσει το GPS."
            prefs.setPermissionsCardHidden(false)
            renderPermissionsSection()
            requestMissingRuntimePermissions()
            return
        }

        if (!TrackingState.current.gpsActive) {
            val started = TrackingService.startSafely(this, TrackingService.ACTION_BT_DRIVE_START)
            if (started) {
                Toast.makeText(this, "Ξεκίνησε η καταγραφή GPS για τη διαδρομή.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Αδυναμία έναρξης GPS. Δοκιμάστε «Έναρξη τώρα».", Toast.LENGTH_LONG).show()
            }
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

    private fun buildOemHeader(): LinearLayout {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.headerBg)
        }

        val vehicleTrigger = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 10)
            setPadding(
                UiTheme.dp(this@MainActivity, 4),
                UiTheme.dp(this@MainActivity, 4),
                UiTheme.dp(this@MainActivity, 8),
                UiTheme.dp(this@MainActivity, 4)
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showVehicleInfoDialog(
                    activity = this@MainActivity,
                    p = palette,
                    prefs = prefs,
                    onVehicleChanged = { refreshAllUi() },
                    onOpenAppearance = { openAppearanceDialog() }
                )
            }
        }

        val emblemIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_notification)
            setColorFilter(palette.accent)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(
                UiTheme.dp(this@MainActivity, 26),
                UiTheme.dp(this@MainActivity, 26)
            ).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 10)
            }
        }
        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerTitleView = TextView(this).apply {
            text = prefs.getVehicleProfile().resolvedDisplayName()
            setTextColor(palette.headerText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val chevron = TextView(this).apply {
            text = " ▾"
            setTextColor(palette.headerSubtext)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        titleLine.addView(headerTitleView)
        titleLine.addView(chevron)
        headerSubtitleView = TextView(this).apply {
            text = prefs.getVehicleProfile().subtitleLine()
            setTextColor(palette.headerSubtext)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleStack.addView(titleLine)
        titleStack.addView(headerSubtitleView)

        vehicleTrigger.addView(emblemIcon)
        vehicleTrigger.addView(titleStack)

        headerBadge = UiTheme.createBadge(this, "Αναμονή", palette.unknownColor, palette.unknownSoftBg)
        header.addView(vehicleTrigger)
        header.addView(headerBadge)
        return header
    }

    private fun buildRootLayout(): View {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
        }

        val oemHeader = buildOemHeader()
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
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val contentHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        tabHome = buildHomeTab()
        tabMaintenance = buildMaintenanceTab()
        tabTrips = buildTripsTab()
        tabBook = buildBookTab()

        contentHost.addView(tabHome)
        contentHost.addView(tabMaintenance)
        contentHost.addView(tabTrips)
        contentHost.addView(tabBook)

        mainScroll.addView(
            contentHost,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val divider = View(this).apply {
            setBackgroundColor(palette.cardBorder)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 1)
            )
        }

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(palette.navBarBg)
        }

        val tabDefs = listOf(
            "Όχημα" to R.drawable.ic_tab_car,
            "Σέρβις" to R.drawable.ic_tab_service,
            "Διαδρομές" to R.drawable.ic_tab_trips,
            "Φάκελος" to R.drawable.ic_tab_folder
        )
        tabViews.clear()
        tabDefs.forEachIndexed { idx, (label, iconRes) ->
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                val vertPad = UiTheme.dp(this@MainActivity, 6)
                val horizPad = UiTheme.dp(this@MainActivity, 4)
                setPadding(horizPad, vertPad, horizPad, vertPad)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    val m = UiTheme.dp(this@MainActivity, 2)
                    marginStart = m
                    marginEnd = m
                }
                setOnClickListener { selectTab(idx) }
            }
            val indicator = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    UiTheme.dp(this@MainActivity, 24),
                    UiTheme.dp(this@MainActivity, 2)
                ).apply {
                    bottomMargin = UiTheme.dp(this@MainActivity, 4)
                }
            }
            val iconView = ImageView(this).apply {
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(
                    UiTheme.dp(this@MainActivity, 20),
                    UiTheme.dp(this@MainActivity, 20)
                ).apply {
                    bottomMargin = UiTheme.dp(this@MainActivity, 2)
                }
            }
            val textView = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            }
            container.addView(indicator)
            container.addView(iconView)
            container.addView(textView)
            tabViews.add(OemTabView(container, indicator, iconView, textView))
            bottomBar.addView(container)
        }

        val sidePad = UiTheme.dp(this, 16)
        val topPad = UiTheme.dp(this, 14)
        oemHeader.setPadding(sidePad, UiTheme.dp(this, 12), sidePad, UiTheme.dp(this, 12))
        contentHost.setPadding(sidePad, topPad, sidePad, UiTheme.dp(this, 20))
        bottomBar.setPadding(UiTheme.dp(this, 6), UiTheme.dp(this, 6), UiTheme.dp(this, 6), UiTheme.dp(this, 6))

        outer.setOnApplyWindowInsetsListener { _, insets ->
            val topInset: Int
            val bottomInset: Int
            val leftInset: Int
            val rightInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(WindowInsets.Type.systemBars())
                topInset = sys.top
                bottomInset = sys.bottom
                leftInset = sys.left
                rightInset = sys.right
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
            oemHeader.setPadding(
                sidePad + leftInset,
                UiTheme.dp(this, 12) + topInset,
                sidePad + rightInset,
                UiTheme.dp(this, 12)
            )
            contentHost.setPadding(
                sidePad + leftInset,
                topPad,
                sidePad + rightInset,
                UiTheme.dp(this, 20)
            )
            bottomBar.setPadding(
                UiTheme.dp(this, 6) + leftInset,
                UiTheme.dp(this, 6),
                UiTheme.dp(this, 6) + rightInset,
                UiTheme.dp(this, 6) + bottomInset
            )
            insets
        }

        outer.addView(oemHeader)
        outer.addView(headerHairline)
        outer.addView(mainScroll)
        outer.addView(divider)
        outer.addView(bottomBar)
        return outer
    }

    private fun selectTab(index: Int) {
        currentTab = index
        if (index == 1 && maintenanceTabDirty) {
            maintenanceTabDirty = false
            renderMaintenanceTab()
        }
        tabHome.visibility = if (index == 0) View.VISIBLE else View.GONE
        tabMaintenance.visibility = if (index == 1) View.VISIBLE else View.GONE
        tabTrips.visibility = if (index == 2) View.VISIBLE else View.GONE
        tabBook.visibility = if (index == 3) View.VISIBLE else View.GONE

        tabViews.forEachIndexed { idx, tab ->
            val selected = idx == index
            tab.container.setBackgroundColor(Color.TRANSPARENT)
            if (selected) {
                tab.indicator.background = UiTheme.roundedRect(this, palette.accent, 2)
                tab.icon.setColorFilter(palette.accent)
                tab.label.setTextColor(palette.navSelectedText)
                tab.label.typeface = Typeface.DEFAULT_BOLD
            } else {
                tab.indicator.setBackgroundColor(Color.TRANSPARENT)
                tab.icon.setColorFilter(palette.textSecondary)
                tab.label.setTextColor(palette.textSecondary)
                tab.label.typeface = Typeface.DEFAULT
            }
        }
        mainScroll.scrollTo(0, 0)
    }

    private fun buildHomeTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Alerts Summary Banner
        alertsBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.roundedRect(this@MainActivity, palette.soonSoftBg, 12, palette.soonColor, 1)
            val pad = UiTheme.dp(this@MainActivity, 12)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 12)
            }
            visibility = View.GONE
        }
        alertsBannerText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        alertsBanner.addView(alertsBannerText)
        tab.addView(alertsBanner)

        // Hero Realistic Odometer Card
        val odoCard = UiTheme.createCard(this, palette)
        val odoTopRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 10)
            }
        }
        odoTopRow.addView(TextView(this).apply {
            text = "ΟΔΟΜΕΤΡΟ ΟΧΗΜΑΤΟΣ"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        odometerStyleBtn = TextView(this).apply {
            text = "${prefs.getAppAppearance().odometerStyle.label} ▾"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(this@MainActivity, palette.secondaryBtnBg, 10, palette.cardBorder)
            setPadding(UiTheme.dp(this@MainActivity, 10), UiTheme.dp(this@MainActivity, 5), UiTheme.dp(this@MainActivity, 10), UiTheme.dp(this@MainActivity, 5))
            setOnClickListener {
                AppDialogs.showOdometerStylePickerDialog(this@MainActivity, palette, prefs) {
                    renderOdometer()
                    renderBookSettingsSummary()
                }
            }
        }
        odoTopRow.addView(odometerStyleBtn)

        odometerView = OdometerView(this).apply {
            setVisuals(prefs.getAppAppearance().odometerStyle, palette)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 124)
            )
            setOnClickListener {
                AppDialogs.showEditOdometerDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }

        odometerHintView = TextView(this).apply {
            text = "Πατήστε το οδόμετρο για να ορίσετε τα πραγματικά km του οχήματος."
            setTextColor(palette.soonColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, UiTheme.dp(this@MainActivity, 8), 0, 0)
        }
        val editOdoBtn = UiTheme.createButton(this, palette, "Ενημέρωση χιλιομέτρων", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 10)
            }
            setOnClickListener {
                AppDialogs.showEditOdometerDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }
        odoCard.addView(odoTopRow)
        odoCard.addView(odometerView)
        odoCard.addView(odometerHintView)
        odoCard.addView(editOdoBtn)
        tab.addView(odoCard)

        // Quick Glance 2-up Row (Next Service + Parking)
        val glanceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 12)
            }
        }

        val nextServiceTile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(this@MainActivity, palette.cardBg, 16, palette.cardBorder)
            val pad = UiTheme.dp(this@MainActivity, 14)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener { selectTab(1) }
        }
        nextServiceTile.addView(TextView(this).apply {
            text = "ΕΠΟΜΕΝΟ ΣΕΡΒΙΣ"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
        })
        nextServiceValueView = TextView(this).apply {
            text = "Όλα εντάξει"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiTheme.dp(this@MainActivity, 5), 0, 0)
        }
        nextServiceSubView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiTheme.dp(this@MainActivity, 3), 0, 0)
        }
        nextServiceTile.addView(nextServiceValueView)
        nextServiceTile.addView(nextServiceSubView)

        val parkingTile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(this@MainActivity, palette.cardBg, 16, palette.cardBorder)
            val pad = UiTheme.dp(this@MainActivity, 14)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener { openParkingInMaps() }
        }
        val parkHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        parkHeader.addView(TextView(this).apply {
            text = "ΣΤΑΘΜΕΥΣΗ"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        quickParkingClearView = TextView(this).apply {
            text = "✕"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(UiTheme.dp(this@MainActivity, 6), 0, 0, 0)
            visibility = View.GONE
            setOnClickListener {
                prefs.setParkingSpot(null)
                renderParkingCard()
            }
        }
        parkHeader.addView(quickParkingClearView)
        quickParkingValueView = TextView(this).apply {
            text = "Χωρίς θέση"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiTheme.dp(this@MainActivity, 5), 0, 0)
        }
        quickParkingSubView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiTheme.dp(this@MainActivity, 3), 0, 0)
        }
        parkingTile.addView(parkHeader)
        parkingTile.addView(quickParkingValueView)
        parkingTile.addView(quickParkingSubView)

        glanceRow.addView(nextServiceTile)
        glanceRow.addView(parkingTile)
        tab.addView(glanceRow)

        // Conditional LPG Tank Range Card (hidden for non-LPG vehicles)
        lpgCard = UiTheme.createCard(this, palette)
        val lpgTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        lpgTop.addView(TextView(this).apply {
            text = "Υγραέριο"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        lpgStatusBadge = UiTheme.createBadge(this, "Μη ορισμένο", palette.unknownColor, palette.unknownSoftBg)
        lpgTop.addView(lpgStatusBadge)

        lpgBarTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedRect(this@MainActivity, palette.secondaryBtnBg, 6)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 6)
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 10)
                bottomMargin = UiTheme.dp(this@MainActivity, 8)
            }
            visibility = View.GONE
        }
        lpgBarFill = View(this).apply {
            background = UiTheme.roundedRect(this@MainActivity, palette.okColor, 6)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 100f)
        }
        lpgBarSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0f)
        }
        lpgBarTrack.addView(lpgBarFill)
        lpgBarTrack.addView(lpgBarSpacer)

        lpgDetailsView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 2).toFloat(), 1f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }

        val lpgBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val lpgFilledBtn = UiTheme.createButton(this, palette, "Γέμισα φουλ", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener { confirmLpgRefilled() }
        }
        val lpgSettingsBtn = UiTheme.createButton(this, palette, "Ρυθμίσεις").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                AppDialogs.showLpgTankSettingsDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }
        lpgBtns.addView(lpgFilledBtn)
        lpgBtns.addView(lpgSettingsBtn)

        lpgCard.addView(lpgTop)
        lpgCard.addView(lpgBarTrack)
        lpgCard.addView(lpgDetailsView)
        lpgCard.addView(lpgBtns)
        tab.addView(lpgCard)

        // Tracking Card
        val trackCard = UiTheme.createCard(this, palette)
        trackCard.addView(TextView(this).apply {
            text = "Καταγραφή διαδρομής"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
        })
        serviceStatusView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, UiTheme.dp(this@MainActivity, 10))
        }
        trackCard.addView(serviceStatusView)

        val btRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.roundedRect(this@MainActivity, palette.bg, 10, palette.cardBorder, 1)
            setPadding(UiTheme.dp(this@MainActivity, 12), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 8))
        }
        btDeviceText = TextView(this).apply {
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
        }
        val pickBtBtn = UiTheme.createButton(this, palette, "Επιλογή").apply {
            minHeight = UiTheme.dp(this@MainActivity, 36)
            minimumHeight = UiTheme.dp(this@MainActivity, 36)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener { onPickBluetoothClicked() }
        }
        btRow.addView(btDeviceText)
        btRow.addView(pickBtBtn)
        trackCard.addView(btRow)

        companionRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, UiTheme.dp(this@MainActivity, 8), 0, 0)
        }
        companionStatusText = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 6))
        }
        val associateBtn = UiTheme.createButton(this, palette, "Σύζευξη αξιόπιστου ξυπνήματος").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onAssociateCompanionClicked() }
        }
        companionRow.addView(companionStatusText)
        companionRow.addView(associateBtn)
        trackCard.addView(companionRow)

        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(this@MainActivity, 12), 0, UiTheme.dp(this@MainActivity, 10))
        }
        switchRow.addView(TextView(this).apply {
            text = "Αυτόματη έναρξη με Bluetooth"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        autoTrackSwitch = Switch(this).apply {
            UiTheme.styleSwitch(this, palette)
            setOnCheckedChangeListener { _, isChecked ->
                if (!suppressSwitchCallback) onAutoTrackingToggled(isChecked)
            }
        }
        switchRow.addView(autoTrackSwitch)
        trackCard.addView(switchRow)

        val manualRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val startNowBtn = UiTheme.createButton(this, palette, "Έναρξη", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener { onManualStartClicked() }
        }
        val stopNowBtn = UiTheme.createButton(this, palette, "Διακοπή").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onManualStopClicked() }
        }
        manualRow.addView(startNowBtn)
        manualRow.addView(stopNowBtn)
        trackCard.addView(manualRow)
        tab.addView(trackCard)

        // Hideable Permissions Card
        permissionsCard = UiTheme.createCard(this, palette)
        val permTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 6))
        }
        permTop.addView(TextView(this).apply {
            text = "Άδειες"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        permTop.addView(UiTheme.createButton(this, palette, "Απόκρυψη").apply {
            setOnClickListener {
                prefs.setPermissionsCardHidden(true)
                renderPermissionsSection()
            }
        })
        permissionsChecklistView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 3).toFloat(), 1f)
        }
        permissionFeedbackView = TextView(this).apply {
            setTextColor(palette.overdueColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            visibility = View.GONE
            setPadding(0, UiTheme.dp(this@MainActivity, 8), 0, 0)
        }
        val permHint = TextView(this).apply {
            text = "Για 100% αυτόματη έναρξη GPS χωρίς ερώτηση μόλις συνδεθεί το Bluetooth, απαιτούνται μία φορά: Τοποθεσία «Να επιτρέπεται πάντα» και Μπαταρία «Χωρίς περιορισμό». Εκτός αυτοκινήτου η εφαρμογή μένει στο 0% μπαταρία."
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, UiTheme.dp(this@MainActivity, 8), 0, UiTheme.dp(this@MainActivity, 10))
        }
        grantBgLocationBtn = UiTheme.createButton(this, palette, "Τοποθεσία «Πάντα»", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener { requestBackgroundLocationWithExplanation() }
        }
        grantBatteryOptBtn = UiTheme.createButton(this, palette, "Μπαταρία: Χωρίς περιορισμό", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener { requestIgnoreBatteryOptimizations() }
        }
        val permBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        grantPermissionsBtn = UiTheme.createButton(this, palette, "Παροχή αδειών", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener { requestMissingRuntimePermissions() }
        }
        val settingsBtn = UiTheme.createButton(this, palette, "Ρυθμίσεις εφαρμογής").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { openAppSettings() }
        }
        permBtns.addView(grantPermissionsBtn)
        permBtns.addView(settingsBtn)
        permissionsCard.addView(permTop)
        permissionsCard.addView(permissionsChecklistView)
        permissionsCard.addView(permissionFeedbackView)
        permissionsCard.addView(permHint)
        permissionsCard.addView(grantBgLocationBtn)
        permissionsCard.addView(grantBatteryOptBtn)
        permissionsCard.addView(permBtns)
        tab.addView(permissionsCard)

        showPermissionsBtn = UiTheme.createButton(this, palette, "Εμφάνιση παραθύρου αδειών").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                prefs.setPermissionsCardHidden(false)
                renderPermissionsSection()
            }
        }
        tab.addView(showPermissionsBtn)
        return tab
    }

    private fun buildMaintenanceTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val (maintSeg, _) = UiTheme.createSegmentedControl(
            context = this,
            p = palette,
            labels = listOf("Πρόγραμμα", "Έλεγχοι"),
            initialIndex = serviceSubTab
        ) { idx ->
            serviceSubTab = idx
            serviceScheduleSection.visibility = if (idx == 0) View.VISIBLE else View.GONE
            serviceChecksSection.visibility = if (idx == 1) View.VISIBLE else View.GONE
        }
        tab.addView(maintSeg)

        serviceScheduleSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (serviceSubTab == 0) View.VISIBLE else View.GONE
        }
        serviceChecksSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (serviceSubTab == 1) View.VISIBLE else View.GONE
        }

        // Oil Level Check Card (hidden automatically for EVs)
        oilCard = UiTheme.createCard(this, palette)
        val oilTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        oilTop.addView(TextView(this).apply {
            text = "Έλεγχος λαδιού"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        oilStatusBadge = UiTheme.createBadge(this, "Άγνωστο", palette.unknownColor, palette.unknownSoftBg)
        oilTop.addView(oilStatusBadge)

        oilDetailsView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 2).toFloat(), 1f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }

        val oilBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val oilOkBtn = UiTheme.createButton(this, palette, "Εντάξει (έλεγχος)", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener {
                val odo = prefs.getOdometerKm().roundToLong().toDouble()
                val today = LocalDate.now().toEpochDay()
                prefs.recordOilCheck(odo, today, null)
                Toast.makeText(this@MainActivity, "Καταχωρήθηκε έλεγχος στάθμης λαδιού.", Toast.LENGTH_SHORT).show()
                refreshAllUi()
            }
        }
        val oilAddBtn = UiTheme.createButton(this, palette, "+ Συμπλήρωμα").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener {
                AppDialogs.showOilTopUpDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }
        val oilIntervalBtn = UiTheme.createButton(this, palette, "Διάστημα").apply {
            setOnClickListener {
                AppDialogs.showOilSettingsDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }
        oilBtnRow.addView(oilOkBtn)
        oilBtnRow.addView(oilAddBtn)
        oilBtnRow.addView(oilIntervalBtn)
        oilCard.addView(oilTop)
        oilCard.addView(oilDetailsView)
        oilCard.addView(oilBtnRow)
        serviceChecksSection.addView(oilCard)

        // Tires Card
        val tiresCard = UiTheme.createCard(this, palette)
        val tiresTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tiresTop.addView(TextView(this).apply {
            text = "Ελαστικά"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tiresStatusBadge = UiTheme.createBadge(this, "Άγνωστο", palette.unknownColor, palette.unknownSoftBg)
        tiresTop.addView(tiresStatusBadge)

        tiresDetailsView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 2).toFloat(), 1f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }
        val tiresBtnsRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tiresNewSetBtn = UiTheme.createButton(this, palette, "Νέο σετ", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showNewTireSetDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }
        val tiresRotateBtn = UiTheme.createButton(this, palette, "Εναλλαγή").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val curr = prefs.getTireBatteryState()
                val odo = prefs.getOdometerKm().roundToLong().toDouble()
                prefs.saveTireBatteryState(curr.copy(tireLastRotationKm = odo, tireNotifiedCycleKey = null))
                MaintenanceChecker.checkAndNotify(this@MainActivity)
                Toast.makeText(this@MainActivity, "Καταχωρήθηκε εναλλαγή ελαστικών μπρος-πίσω.", Toast.LENGTH_SHORT).show()
                refreshAllUi()
            }
        }
        tiresBtnsRow1.addView(tiresNewSetBtn)
        tiresBtnsRow1.addView(tiresRotateBtn)

        val tiresSettingsBtn = UiTheme.createButton(this, palette, "Ρυθμίσεις").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener {
                AppDialogs.showTiresSettingsDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }
        tiresCard.addView(tiresTop)
        tiresCard.addView(tiresDetailsView)
        tiresCard.addView(tiresBtnsRow1)
        tiresCard.addView(tiresSettingsBtn)
        serviceChecksSection.addView(tiresCard)

        // 12V Battery Card
        val batteryCard = UiTheme.createCard(this, palette)
        val batteryTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        batteryTop.addView(TextView(this).apply {
            text = "Μπαταρία 12V"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        batteryStatusBadge = UiTheme.createBadge(this, "Άγνωστο", palette.unknownColor, palette.unknownSoftBg)
        batteryTop.addView(batteryStatusBadge)

        batteryDetailsView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 2).toFloat(), 1f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }
        val batteryBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val batteryChangedBtn = UiTheme.createButton(this, palette, "Άλλαξα σήμερα", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                val today = LocalDate.now().toEpochDay()
                UiTheme.dialogBuilder(this@MainActivity, palette)
                    .setTitle("Αλλαγή μπαταρίας 12V")
                    .setMessage("Να καταχωρηθεί αλλαγή μπαταρίας 12V σήμερα (${MaintenanceEvaluator.formatDate(today)});")
                    .setPositiveButton("Ναι, άλλαξα") { _, _ ->
                        val curr = prefs.getTireBatteryState()
                        prefs.saveTireBatteryState(curr.copy(batteryInstallEpochDay = today, batteryNotifiedCycleKey = null))
                        MaintenanceChecker.checkAndNotify(this@MainActivity, today)
                        Toast.makeText(this@MainActivity, "Καταχωρήθηκε νέα μπαταρία 12V.", Toast.LENGTH_SHORT).show()
                        refreshAllUi()
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        }
        val batterySettingsBtn = UiTheme.createButton(this, palette, "Ρυθμίσεις").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                AppDialogs.showBatterySettingsDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        }
        batteryBtns.addView(batteryChangedBtn)
        batteryBtns.addView(batterySettingsBtn)
        batteryCard.addView(batteryTop)
        batteryCard.addView(batteryDetailsView)
        batteryCard.addView(batteryBtns)
        serviceChecksSection.addView(batteryCard)

        // Periodic Maintenance Items Card
        val maintCard = UiTheme.createCard(this, palette)
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(this).apply {
            text = "Πρόγραμμα σέρβις"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(UiTheme.createButton(this, palette, "+ Νέο", primary = true).apply {
            minHeight = UiTheme.dp(this@MainActivity, 36)
            minimumHeight = UiTheme.dp(this@MainActivity, 36)
            setOnClickListener {
                AppDialogs.showItemEditorDialog(this@MainActivity, palette, prefs, null) { refreshAllUi() }
            }
        })

        serviceSummaryRow = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 6))
        }

        val leadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, UiTheme.dp(this@MainActivity, 4))
        }
        globalLeadView = TextView(this).apply {
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        leadRow.addView(globalLeadView)
        leadRow.addView(UiTheme.createButton(this, palette, "Όριο").apply {
            minHeight = UiTheme.dp(this@MainActivity, 34)
            minimumHeight = UiTheme.dp(this@MainActivity, 34)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener {
                AppDialogs.showGlobalLeadDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        })
        leadRow.addView(UiTheme.createButton(this, palette, "Πρότυπο").apply {
            minHeight = UiTheme.dp(this@MainActivity, 34)
            minimumHeight = UiTheme.dp(this@MainActivity, 34)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setOnClickListener { confirmResetDefaults() }
        })

        maintenanceListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiTheme.dp(this@MainActivity, 8), 0, 0)
        }
        maintCard.addView(topRow)
        maintCard.addView(serviceSummaryRow)
        maintCard.addView(leadRow)
        maintCard.addView(maintenanceListContainer)
        serviceScheduleSection.addView(maintCard)

        tab.addView(serviceScheduleSection)
        tab.addView(serviceChecksSection)
        return tab
    }

    private fun buildTripsTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Card 1: Chart & Time Navigator Card
        val chartCard = UiTheme.createCard(this, palette)
        chartCard.addView(TextView(this).apply {
            text = "Χιλιόμετρα Διαδρομών"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
        })
        val chartModesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 8)
            }
        }
        tripChartBtns.clear()
        val periods = TripViewPeriod.values()
        periods.forEachIndexed { idx, period ->
            val btn = UiTheme.createButton(this, palette, period.label).apply {
                setPadding(UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 6))
                minHeight = UiTheme.dp(this@MainActivity, 36)
                minimumHeight = UiTheme.dp(this@MainActivity, 36)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    if (idx < periods.lastIndex) {
                        marginEnd = UiTheme.dp(this@MainActivity, 6)
                    }
                }
                setOnClickListener {
                    if (tripChartMode != idx) {
                        tripChartMode = idx
                        renderTripsTab()
                    }
                }
            }
            tripChartBtns.add(btn)
            chartModesRow.addView(btn)
        }

        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 8)
            }
        }
        tripPrevBtn = UiTheme.createButton(this, palette, "‹").apply {
            setPadding(UiTheme.dp(this@MainActivity, 12), UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 12), UiTheme.dp(this@MainActivity, 4))
            minHeight = UiTheme.dp(this@MainActivity, 36)
            minimumHeight = UiTheme.dp(this@MainActivity, 36)
            minWidth = UiTheme.dp(this@MainActivity, 40)
            minimumWidth = UiTheme.dp(this@MainActivity, 40)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setOnClickListener {
                val today = LocalDate.now().toEpochDay()
                val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, periods.lastIndex)]
                selectedTripEpochDay = MaintenanceEvaluator.shiftTripAnchorDate(selectedTripEpochDay, period, -1, today)
                renderTripsTab()
            }
        }
        tripPeriodNavLabel = TextView(this).apply {
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = UiTheme.rippleBg(this@MainActivity, palette.bg, 10, palette.cardBorder)
            setPadding(UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 7), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = UiTheme.dp(this@MainActivity, 6)
                marginEnd = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener {
                val today = LocalDate.now().toEpochDay()
                AppDialogs.pickPastDate(this@MainActivity, palette, selectedTripEpochDay, today) { picked ->
                    selectedTripEpochDay = picked
                    renderTripsTab()
                }
            }
        }
        tripNextBtn = UiTheme.createButton(this, palette, "›").apply {
            setPadding(UiTheme.dp(this@MainActivity, 12), UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 12), UiTheme.dp(this@MainActivity, 4))
            minHeight = UiTheme.dp(this@MainActivity, 36)
            minimumHeight = UiTheme.dp(this@MainActivity, 36)
            minWidth = UiTheme.dp(this@MainActivity, 40)
            minimumWidth = UiTheme.dp(this@MainActivity, 40)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setOnClickListener {
                val today = LocalDate.now().toEpochDay()
                val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, periods.lastIndex)]
                if (MaintenanceEvaluator.canStepForward(selectedTripEpochDay, period, today)) {
                    selectedTripEpochDay = MaintenanceEvaluator.shiftTripAnchorDate(selectedTripEpochDay, period, +1, today)
                    renderTripsTab()
                }
            }
        }
        tripResetTodayBtn = UiTheme.createButton(this, palette, "Σήμερα").apply {
            setPadding(UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 4), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 4))
            minHeight = UiTheme.dp(this@MainActivity, 36)
            minimumHeight = UiTheme.dp(this@MainActivity, 36)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = UiTheme.dp(this@MainActivity, 6)
            }
            setOnClickListener {
                selectedTripEpochDay = LocalDate.now().toEpochDay()
                renderTripsTab()
            }
        }
        navRow.addView(tripPrevBtn)
        navRow.addView(tripPeriodNavLabel)
        navRow.addView(tripNextBtn)
        navRow.addView(tripResetTodayBtn)

        tripChartSummaryView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, UiTheme.dp(this@MainActivity, 8), 0, UiTheme.dp(this@MainActivity, 10))
        }
        tripChartView = TripChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 195)
            )
            onBucketClick = { idx ->
                val today = LocalDate.now().toEpochDay()
                val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, periods.lastIndex)]
                when (period) {
                    TripViewPeriod.DAY -> {
                        lastDayOrderedTrips.getOrNull(idx)?.let { trip ->
                            AppDialogs.showTripDetailDialog(this@MainActivity, palette, trip)
                        }
                    }
                    TripViewPeriod.WEEK -> {
                        val clickedDay = lastWeekMondayEpochDay + idx.toLong()
                        if (lastWeekMondayEpochDay > 0L && clickedDay <= today) {
                            selectedTripEpochDay = clickedDay
                            tripChartMode = TripViewPeriod.DAY.ordinal
                            renderTripsTab()
                        }
                    }
                    TripViewPeriod.MONTH -> {
                        lastMonthSpanStarts.getOrNull(idx)?.let { spanStart ->
                            if (spanStart <= today) {
                                selectedTripEpochDay = spanStart
                                tripChartMode = TripViewPeriod.WEEK.ordinal
                                renderTripsTab()
                            }
                        }
                    }
                    TripViewPeriod.YEAR -> {
                        if (lastYearValue > 0 && idx in 0..11) {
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
        }
        chartCard.addView(chartModesRow)
        chartCard.addView(navRow)
        chartCard.addView(tripChartSummaryView)
        chartCard.addView(tripChartView)
        tab.addView(chartCard)

        val (tripsSeg, _) = UiTheme.createSegmentedControl(
            context = this,
            p = palette,
            labels = listOf("Ιστορικό", "Στατιστικά"),
            initialIndex = tripsSubTab
        ) { idx ->
            tripsSubTab = idx
            tripsHistorySection.visibility = if (idx == 0) View.VISIBLE else View.GONE
            tripsStatsSection.visibility = if (idx == 1) View.VISIBLE else View.GONE
        }
        tab.addView(tripsSeg)

        tripsHistorySection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (tripsSubTab == 0) View.VISIBLE else View.GONE
        }
        tripsStatsSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (tripsSubTab == 1) View.VISIBLE else View.GONE
        }

        // Card 2: Selected Period Analysis (Speeds & Routes)
        val statsCard = UiTheme.createCard(this, palette)
        periodStatsTitleView = TextView(this).apply {
            text = "Ανάλυση Περιόδου"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 8))
        }
        statsCard.addView(periodStatsTitleView)

        statsCard.addView(TextView(this).apply {
            text = "ΤΥΠΟΙ ΔΙΑΔΡΟΜΩΝ"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 4))
        })
        routeHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 4))
        }
        routeCityLabel = TextView(this).apply {
            setTextColor(palette.soonColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        routeSuburbanLabel = TextView(this).apply {
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        routeHighwayLabel = TextView(this).apply {
            setTextColor(palette.okColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        routeHeaderRow.addView(routeCityLabel)
        routeHeaderRow.addView(routeSuburbanLabel)
        routeHeaderRow.addView(routeHighwayLabel)

        routeBarTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedRect(this@MainActivity, palette.secondaryBtnBg, 6)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 10)
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 10)
            }
        }
        routeCityFill = View(this).apply {
            setBackgroundColor(palette.soonColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        routeSuburbanFill = View(this).apply {
            setBackgroundColor(palette.accent)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        routeHighwayFill = View(this).apply {
            setBackgroundColor(palette.okColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        routeBarTrack.addView(routeCityFill)
        routeBarTrack.addView(routeSuburbanFill)
        routeBarTrack.addView(routeHighwayFill)
        statsCard.addView(routeHeaderRow)
        statsCard.addView(routeBarTrack)

        statsCard.addView(TextView(this).apply {
            text = "ΖΩΝΕΣ ΤΑΧΥΤΗΤΑΣ"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 4))
        })
        speedHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 4))
        }
        speedLowLabel = TextView(this).apply {
            setTextColor(palette.soonColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        speedMidLabel = TextView(this).apply {
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        speedHighLabel = TextView(this).apply {
            setTextColor(palette.okColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        speedHeaderRow.addView(speedLowLabel)
        speedHeaderRow.addView(speedMidLabel)
        speedHeaderRow.addView(speedHighLabel)

        speedBarTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedRect(this@MainActivity, palette.secondaryBtnBg, 6)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(this@MainActivity, 10)
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 12)
            }
        }
        speedLowFill = View(this).apply {
            setBackgroundColor(palette.soonColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        speedMidFill = View(this).apply {
            setBackgroundColor(palette.accent)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        speedHighFill = View(this).apply {
            setBackgroundColor(palette.okColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        speedBarTrack.addView(speedLowFill)
        speedBarTrack.addView(speedMidFill)
        speedBarTrack.addView(speedHighFill)
        statsCard.addView(speedHeaderRow)
        statsCard.addView(speedBarTrack)

        val (tilePeriodKm, valPeriodKm) = buildStatTile("ΧΙΛΙΟΜΕΤΡΑ")
        statPeriodKmValue = valPeriodKm
        val (tileSpeed, valSpeed) = buildStatTile("ΜΕΣΗ ΤΑΧΥΤΗΤΑ")
        statAvgSpeedValue = valSpeed
        val (tileMaxSpeed, valMaxSpeed) = buildStatTile("ΜΕΓΙΣΤΗ ΤΑΧΥΤΗΤΑ")
        statMaxSpeedValue = valMaxSpeed
        val (tileAvgLongest, valAvgLongest) = buildStatTile("ΜΕΣΗ / ΜΕΓ. ΔΙΑΔΡΟΜΗ")
        statAvgLongestValue = valAvgLongest
        val (tileDur, valDur) = buildStatTile("ΜΕΣΗ ΔΙΑΡΚΕΙΑ")
        statAvgDurationValue = valDur
        val (tileTotalDur, valTotalDur) = buildStatTile("ΣΥΝΟΛΙΚΟΣ ΧΡΟΝΟΣ")
        statTotalDurationValue = valTotalDur

        statsCard.addView(makeStatRow(tilePeriodKm, tileSpeed))
        statsCard.addView(makeStatRow(tileMaxSpeed, tileAvgLongest))
        statsCard.addView(makeStatRow(tileDur, tileTotalDur))

        periodHintView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, UiTheme.dp(this@MainActivity, 2), 0, 0)
        }
        statsCard.addView(periodHintView)
        tripsStatsSection.addView(statsCard)

        // Card 3: Trips List (Period-scoped or All)
        val listCard = UiTheme.createCard(this, palette)
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 8))
        }
        topRow.addView(TextView(this).apply {
            text = "Ιστορικό Διαδρομών"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        clearTripsBtn = UiTheme.createButton(this, palette, "Εκκαθάριση", softDanger = true).apply {
            setOnClickListener {
                UiTheme.dialogBuilder(this@MainActivity, palette)
                    .setTitle("Εκκαθάριση διαδρομών")
                    .setMessage("Να διαγραφεί το ιστορικό διαδρομών; (Τα χιλιόμετρα του οδομέτρου δεν αλλάζουν.)")
                    .setPositiveButton("Ναι") { _, _ ->
                        prefs.clearTrips()
                        renderTripsTab()
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        }
        topRow.addView(clearTripsBtn)

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 6)
            }
        }
        tripFilterBtns.clear()
        val filterLabels = listOf("Επιλεγμένη περίοδος", "Όλες")
        filterLabels.forEachIndexed { idx, label ->
            val btn = UiTheme.createButton(this, palette, label).apply {
                setPadding(UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 6))
                minHeight = UiTheme.dp(this@MainActivity, 34)
                minimumHeight = UiTheme.dp(this@MainActivity, 34)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    if (idx < filterLabels.lastIndex) {
                        marginEnd = UiTheme.dp(this@MainActivity, 6)
                    }
                }
                setOnClickListener {
                    if (tripHistoryScope != idx) {
                        tripHistoryScope = idx
                        renderTripsTab()
                    }
                }
            }
            tripFilterBtns.add(btn)
            filterRow.addView(btn)
        }

        tripHistorySummaryView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 8))
        }

        tripListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listCard.addView(topRow)
        listCard.addView(filterRow)
        listCard.addView(tripHistorySummaryView)
        listCard.addView(tripListContainer)
        tripsHistorySection.addView(listCard)

        // Card 4: Overall Picture & Averages
        val periodCard = UiTheme.createCard(this, palette)
        periodCard.addView(TextView(this).apply {
            text = "Συνολική Εικόνα & Μέσοι Όροι"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 10))
        })

        val (tileToday, valToday) = buildStatTile("ΣΗΜΕΡΑ")
        statTodayValue = valToday
        val (tileWeek, valWeek) = buildStatTile("ΕΒΔΟΜΑΔΑ")
        statWeekValue = valWeek
        val (tileMonth, valMonth) = buildStatTile("ΜΗΝΑΣ")
        statMonthValue = valMonth
        val (tileYear, valYear) = buildStatTile("ΕΤΟΣ")
        statYearValue = valYear
        val (tileDailyRate, valDailyRate) = buildStatTile("Μ.Ο. / ΗΜΕΡΑ")
        statDailyRateValue = valDailyRate
        val (tileActiveAvg, valActiveAvg) = buildStatTile("Μ.Ο. / ΗΜ. ΟΔΗΓΗΣΗΣ")
        statActiveDayAvgValue = valActiveAvg
        val (tileWeeklyRate, valWeeklyRate) = buildStatTile("Μ.Ο. / ΕΒΔΟΜΑΔΑ")
        statWeeklyRateValue = valWeeklyRate
        val (tileMonthlyRate, valMonthlyRate) = buildStatTile("Μ.Ο. / ΜΗΝΑ • ΕΚΤ. ΕΤΟΥΣ")
        statMonthlyRateValue = valMonthlyRate

        periodCard.addView(makeStatRow(tileToday, tileWeek))
        periodCard.addView(makeStatRow(tileMonth, tileYear))
        periodCard.addView(makeStatRow(tileDailyRate, tileActiveAvg))
        periodCard.addView(makeStatRow(tileWeeklyRate, tileMonthlyRate))

        tripPeriodHighlightView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, UiTheme.dp(this@MainActivity, 2), 0, 0)
        }
        periodCard.addView(tripPeriodHighlightView)

        cityTipBanner = TextView(this).apply {
            setTextColor(palette.soonColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = UiTheme.roundedRect(this@MainActivity, palette.soonSoftBg, 10)
            val pad = UiTheme.dp(this@MainActivity, 10)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 8)
            }
            visibility = View.GONE
        }
        periodCard.addView(cityTipBanner)
        tripsStatsSection.addView(periodCard)
        tab.addView(tripsHistorySection)
        tab.addView(tripsStatsSection)
        return tab
    }

    private fun buildStatTile(label: String): Pair<LinearLayout, TextView> {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = UiTheme.roundedRect(this@MainActivity, palette.bg, 10, palette.cardBorder, 1)
            val pad = UiTheme.dp(this@MainActivity, 10)
            setPadding(pad, pad, pad, pad)
        }
        tile.addView(TextView(this).apply {
            text = label
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
        })
        val valueView = TextView(this).apply {
            text = "—"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, UiTheme.dp(this@MainActivity, 3), 0, 0)
        }
        tile.addView(valueView)
        return tile to valueView
    }

    private fun makeStatRow(left: LinearLayout, right: LinearLayout): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 8)
            }
        }
        left.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(this@MainActivity, 4)
        }
        right.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = UiTheme.dp(this@MainActivity, 4)
        }
        row.addView(left)
        row.addView(right)
        return row
    }

    private fun buildBookTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val (bookSeg, _) = UiTheme.createSegmentedControl(
            context = this,
            p = palette,
            labels = listOf("Έγγραφα", "Βιβλίο Σέρβις", "Ρυθμίσεις"),
            initialIndex = bookSubTab
        ) { idx ->
            bookSubTab = idx
            bookDocsSection.visibility = if (idx == 0) View.VISIBLE else View.GONE
            bookLogSection.visibility = if (idx == 1) View.VISIBLE else View.GONE
            bookSettingsSection.visibility = if (idx == 2) View.VISIBLE else View.GONE
        }
        tab.addView(bookSeg)

        bookDocsSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (bookSubTab == 0) View.VISIBLE else View.GONE
        }
        bookLogSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (bookSubTab == 1) View.VISIBLE else View.GONE
        }
        bookSettingsSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (bookSubTab == 2) View.VISIBLE else View.GONE
        }

        // Documents Card
        val docsCard = UiTheme.createCard(this, palette)
        val docsTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(this@MainActivity, 8))
        }
        docsTop.addView(TextView(this).apply {
            text = "Έγγραφα & Υποχρεώσεις"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        docsTop.addView(UiTheme.createButton(this, palette, "+ Προσθήκη", primary = true).apply {
            minHeight = UiTheme.dp(this@MainActivity, 36)
            minimumHeight = UiTheme.dp(this@MainActivity, 36)
            setOnClickListener {
                AppDialogs.showDocumentEditorDialog(this@MainActivity, palette, prefs, null) { refreshAllUi() }
            }
        })
        documentsListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        docsCard.addView(docsTop)
        docsCard.addView(documentsListContainer)
        bookDocsSection.addView(docsCard)

        // Service Book Card
        val logCard = UiTheme.createCard(this, palette)
        val logTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        logTop.addView(TextView(this).apply {
            text = "Βιβλίο Σέρβις & Έξοδα"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        logTop.addView(UiTheme.createButton(this, palette, "+ Καταχώρηση", primary = true).apply {
            minHeight = UiTheme.dp(this@MainActivity, 36)
            minimumHeight = UiTheme.dp(this@MainActivity, 36)
            setOnClickListener {
                AppDialogs.showServiceLogEditorDialog(this@MainActivity, palette, prefs, null) { refreshAllUi() }
            }
        })
        serviceCostSummaryView = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }
        serviceLogContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        logCard.addView(logTop)
        logCard.addView(serviceCostSummaryView)
        logCard.addView(serviceLogContainer)
        bookLogSection.addView(logCard)

        // Settings Category: 1. Vehicle & Profile
        val vehicleCard = UiTheme.createCard(this, palette)
        vehicleCard.addView(TextView(this).apply {
            text = "Όχημα & Προφίλ"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
        })
        settingsVehicleSummary = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 2).toFloat(), 1f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }
        val vehBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        vehBtns.addView(UiTheme.createButton(this, palette, "Επεξεργασία", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showEditVehicleProfileDialog(this@MainActivity, palette, prefs) { refreshAllUi() }
            }
        })
        vehBtns.addView(UiTheme.createButton(this, palette, "Οδηγός ρύθμισης").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                AppDialogs.showVehicleSetupWizard(this@MainActivity, palette, prefs, isFirstRun = false) { refreshAllUi() }
            }
        })
        vehicleCard.addView(settingsVehicleSummary)
        vehicleCard.addView(vehBtns)
        bookSettingsSection.addView(vehicleCard)

        // Settings Category: 2. Appearance & Odometer
        val lookCard = UiTheme.createCard(this, palette)
        lookCard.addView(TextView(this).apply {
            text = "Εμφάνιση & Οδόμετρο"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
        })
        settingsAppearanceSummary = TextView(this).apply {
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 2).toFloat(), 1f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }
        val lookBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        lookBtns.addView(UiTheme.createButton(this, palette, "Στυλ οδομέτρου", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showOdometerStylePickerDialog(this@MainActivity, palette, prefs) {
                    renderOdometer()
                    renderBookSettingsSummary()
                }
            }
        })
        lookBtns.addView(UiTheme.createButton(this, palette, "Θέμα & χρώμα").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { openAppearanceDialog() }
        })
        lookCard.addView(settingsAppearanceSummary)
        lookCard.addView(lookBtns)
        bookSettingsSection.addView(lookCard)

        // Settings Category: 3. Backup & Restore
        val backupCard = UiTheme.createCard(this, palette)
        backupCard.addView(TextView(this).apply {
            text = "Αντίγραφο Ασφαλείας"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
        })
        backupCard.addView(TextView(this).apply {
            text = "Εξαγωγή ή επαναφορά όλων των δεδομένων σε ένα αρχείο JSON."
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        })
        val backupBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val exportBtn = UiTheme.createButton(this, palette, "Εξαγωγή", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener { startBackupExport() }
        }
        val importBtn = UiTheme.createButton(this, palette, "Επαναφορά").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { startBackupImport() }
        }
        backupBtns.addView(exportBtn)
        backupBtns.addView(importBtn)
        backupCard.addView(backupBtns)
        bookSettingsSection.addView(backupCard)

        // Settings Category: 4. App & Updates
        val updatesCard = UiTheme.createCard(this, palette)
        val updatesTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        updatesTop.addView(TextView(this).apply {
            text = "Εφαρμογή & Ενημερώσεις"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val channel = AppUpdater.currentChannel()
        updatesTop.addView(
            UiTheme.createBadge(this, channel.label, palette.accent, palette.accentSoftBg)
        )
        updateStatusText = TextView(this).apply {
            text = "Έκδοση v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})\n" +
                "Πηγή ενημερώσεων: GitHub (${BuildConfig.GITHUB_REPO})"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(UiTheme.dp(this@MainActivity, 2).toFloat(), 1f)
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, UiTheme.dp(this@MainActivity, 10))
        }
        checkUpdatesBtn = UiTheme.createButton(this, palette, "Έλεγχος ενημερώσεων", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { runManualUpdateCheck() }
        }
        updatesCard.addView(updatesTop)
        updatesCard.addView(updateStatusText)
        updatesCard.addView(checkUpdatesBtn)
        bookSettingsSection.addView(updatesCard)

        tab.addView(bookDocsSection)
        tab.addView(bookLogSection)
        tab.addView(bookSettingsSection)
        return tab
    }

    private fun runManualUpdateCheck() {
        checkUpdatesBtn.isEnabled = false
        checkUpdatesBtn.text = "Έλεγχος στο GitHub…"
        AppUpdater.checkForUpdateAsync(this, force = true) { result ->
            if (isFinishing || isDestroyed) return@checkForUpdateAsync
            checkUpdatesBtn.isEnabled = true
            checkUpdatesBtn.text = "Έλεγχος ενημερώσεων"
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    updateStatusText.text =
                        "Έκδοση v${BuildConfig.VERSION_NAME} → Διαθέσιμη ${result.release.tagName}!"
                    AppDialogs.showUpdateAvailableDialog(
                        activity = this,
                        p = palette,
                        prefs = prefs,
                        release = result.release,
                        allowSkip = false
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    updateStatusText.text =
                        "Έχετε την πιο πρόσφατη έκδοση (${AppUpdater.currentChannel().label}): v${BuildConfig.VERSION_NAME}"
                    Toast.makeText(this, "Η εφαρμογή είναι ενημερωμένη!", Toast.LENGTH_SHORT).show()
                }
                is UpdateCheckResult.Error -> {
                    updateStatusText.text = result.message
                    Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun openAppearanceDialog() {
        AppDialogs.showAppearanceDialog(this, palette, prefs) {
            recreate()
        }
    }

    private fun refreshAllUi() {
        maintenanceTabDirty = false
        renderVehicleHeader()
        renderOdometer()
        renderLpgCard()
        renderAlertsBanner()
        renderParkingCard()
        renderTrackingSection()
        renderTrackingSnapshot(TrackingState.current)
        renderPermissionsSection()
        renderMaintenanceTab()
        renderTripsTab()
        renderBookTab()
        renderBookSettingsSummary()
    }

    private fun renderVehicleHeader() {
        val profile = prefs.getVehicleProfile()
        headerTitleView.text = profile.resolvedDisplayName()
        headerSubtitleView.text = profile.subtitleLine()
    }

    private fun renderBookSettingsSummary() {
        val profile = prefs.getVehicleProfile()
        val timingPart = if (profile.fuelType == FuelType.ELECTRIC) "" else " • ${profile.timingType.label}"
        settingsVehicleSummary.text = "${profile.resolvedDisplayName()}\n${profile.effectiveFuelLabel()}$timingPart" +
            (if (profile.year.isNotBlank()) " • ${profile.year}" else "") +
            (if (profile.licensePlate.isNotBlank()) " • ${profile.licensePlate}" else "")

        val app = prefs.getAppAppearance()
        settingsAppearanceSummary.text =
            "Οδόμετρο: ${app.odometerStyle.label}\nΘέμα: ${app.themeMode.label} • ${app.surfaceStyle.label}"
    }

    private fun renderOdometer() {
        val app = prefs.getAppAppearance()
        val snap = TrackingState.current
        odometerStyleBtn.text = "${app.odometerStyle.label} ▾"
        odometerView.setVisuals(app.odometerStyle, palette)
        odometerView.setOdometer(
            totalKm = prefs.getOdometerKm(),
            tripKm = snap.currentTripKm,
            gpsActive = snap.gpsActive,
            animate = true
        )
        odometerHintView.visibility = if (prefs.isOdometerInitialized()) View.GONE else View.VISIBLE
    }

    private fun renderLpgCard() {
        val profile = prefs.getVehicleProfile()
        val state = prefs.getLpgTankState()
        val shouldShow = profile.fuelType.supportsLpg || state.enabled
        lpgCard.visibility = if (shouldShow) View.VISIBLE else View.GONE
        if (!shouldShow) return
        val odo = prefs.getOdometerKm()
        val eval = MaintenanceEvaluator.evaluateLpgTank(state, odo)

        val badgeLabel = when (eval.status) {
            MaintenanceStatus.OK -> "Εντάξει"
            MaintenanceStatus.SOON -> "Για γέμισμα"
            MaintenanceStatus.OVERDUE -> "Άδειο!"
            MaintenanceStatus.UNKNOWN -> if (state.enabled) "Μη ορισμένο" else "Ανενεργό"
        }
        val (fg, bg) = UiTheme.statusColors(palette, eval.status)
        lpgStatusBadge.text = badgeLabel
        lpgStatusBadge.setTextColor(fg)
        lpgStatusBadge.background = UiTheme.roundedRect(this, bg, 20)

        val pct = eval.percentRemaining
        if (pct == null) {
            lpgBarTrack.visibility = View.GONE
            lpgDetailsView.text = if (!state.enabled) {
                "Η ειδοποίηση γεμίσματος υγραερίου είναι απενεργοποιημένη."
            } else {
                "Πατήστε «Γέμισα φουλ» μόλις γεμίσετε υγραέριο (ή «Ρυθμίσεις» για να δηλώσετε πριν πόσα km γεμίσατε). Αυτονομία: ${MaintenanceEvaluator.formatKmWhole(state.rangeKm)}."
            }
            return
        }

        lpgBarTrack.visibility = View.VISIBLE
        lpgBarFill.background = UiTheme.roundedRect(this, fg, 6)
        (lpgBarFill.layoutParams as LinearLayout.LayoutParams).weight = pct.toFloat()
        (lpgBarSpacer.layoutParams as LinearLayout.LayoutParams).weight = (100 - pct).toFloat()
        lpgBarTrack.requestLayout()

        val driven = eval.drivenKm ?: 0.0
        val remaining = eval.remainingKm ?: 0.0
        val line1 = if (remaining <= 0.0) {
            "Ώρα για γέμισμα! (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(remaining))})"
        } else {
            "Απομένουν περίπου ${MaintenanceEvaluator.formatKmWhole(remaining)} ($pct%)"
        }
        val warnKm = (state.rangeKm - state.warnBeforeKm).coerceAtLeast(1)
        val line2 = "Διανύθηκαν ${MaintenanceEvaluator.formatKmWhole(driven)} από ${MaintenanceEvaluator.formatKmWhole(state.rangeKm)} • Ειδοποίηση στα ${MaintenanceEvaluator.formatKmWhole(warnKm)}"
        val line3 = state.lastFillKm?.let { fillKm ->
            val datePart = state.lastFillEpochDay?.let { " • ${MaintenanceEvaluator.formatDate(it)}" } ?: ""
            if (fillKm >= 0.0) {
                "\nΤελευταίο γέμισμα: ${MaintenanceEvaluator.formatKmWhole(fillKm)}$datePart"
            } else {
                "\nΤελευταίο γέμισμα: πριν ${MaintenanceEvaluator.formatKmWhole(driven)}$datePart"
            }
        } ?: ""

        lpgDetailsView.text = "$line1\n$line2$line3"
    }

    private fun confirmLpgRefilled() {
        val state = prefs.getLpgTankState()
        val odo = prefs.getOdometerKm().roundToLong().toDouble()
        val warnKm = (state.rangeKm - state.warnBeforeKm).coerceAtLeast(1)
        UiTheme.dialogBuilder(this, palette)
            .setTitle("Γέμισμα υγραερίου (LPG)")
            .setMessage(
                "Να μηδενιστεί ο μετρητής υγραερίου στα ${MaintenanceEvaluator.formatKmWhole(odo)};\n" +
                    "Θα σας ειδοποιήσει ξανά μόλις κάνετε ${MaintenanceEvaluator.formatKmWhole(warnKm)}."
            )
            .setPositiveButton("Ναι, γέμισα φουλ") { _, _ ->
                prefs.markLpgFilled(odo, LocalDate.now().toEpochDay())
                MaintenanceChecker.checkAndNotify(this)
                Toast.makeText(this, "Μηδενίστηκε ο μετρητής υγραερίου!", Toast.LENGTH_SHORT).show()
                refreshAllUi()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    private fun renderAlertsBanner() {
        val odo = prefs.getOdometerKm()
        val today = LocalDate.now().toEpochDay()
        val globalLead = prefs.getGlobalLeadKm()

        val maintAlerts = prefs.getItems()
            .map { MaintenanceEvaluator.evaluate(it, odo, today, globalLead) }
            .filter { it.status == MaintenanceStatus.OVERDUE || it.status == MaintenanceStatus.SOON }
        val docAlerts = prefs.getDocuments()
            .map { MaintenanceEvaluator.evaluateDocument(it, today) }
            .filter { it.status == MaintenanceStatus.OVERDUE || it.status == MaintenanceStatus.SOON }
        val oilEval = MaintenanceEvaluator.evaluateOilCheck(prefs.getOilCheckState(), odo)
        val tbEval = MaintenanceEvaluator.evaluateTireBattery(prefs.getTireBatteryState(), odo, today)

        val overdueCount = maintAlerts.count { it.status == MaintenanceStatus.OVERDUE } +
            docAlerts.count { it.status == MaintenanceStatus.OVERDUE } +
            (if (oilEval.status == MaintenanceStatus.OVERDUE) 1 else 0) +
            (if (tbEval.tireStatus == MaintenanceStatus.OVERDUE) 1 else 0) +
            (if (tbEval.batteryStatus == MaintenanceStatus.OVERDUE) 1 else 0)
        val soonCount = maintAlerts.count { it.status == MaintenanceStatus.SOON } +
            docAlerts.count { it.status == MaintenanceStatus.SOON } +
            (if (oilEval.status == MaintenanceStatus.SOON) 1 else 0) +
            (if (tbEval.tireStatus == MaintenanceStatus.SOON) 1 else 0) +
            (if (tbEval.batteryStatus == MaintenanceStatus.SOON) 1 else 0)

        // Always update Quick Glance "Next Service" tile
        val sortedMaint = MaintenanceEvaluator.evaluateAllSorted(
            prefs.getItems(), odo, today, globalLead
        )
        val topItem = sortedMaint.firstOrNull { it.status != MaintenanceStatus.UNKNOWN }
            ?: sortedMaint.firstOrNull()
        if (topItem == null) {
            nextServiceValueView.text = "Όλα εντάξει"
            nextServiceValueView.setTextColor(palette.okColor)
            nextServiceSubView.text = "Χωρίς καταχωρήσεις"
        } else {
            val (sColor, _) = UiTheme.statusColors(palette, topItem.status)
            nextServiceValueView.text = topItem.item.name
            nextServiceValueView.setTextColor(
                if (topItem.status == MaintenanceStatus.OK) palette.textPrimary else sColor
            )
            nextServiceSubView.text = when {
                topItem.status == MaintenanceStatus.UNKNOWN -> "Ορίστε ημερομηνία / km"
                topItem.remainingKm != null && topItem.remainingKm <= 0.0 ->
                    "Υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(topItem.remainingKm))}"
                topItem.remainingKm != null ->
                    "σε ${MaintenanceEvaluator.formatKmWhole(topItem.remainingKm)}"
                topItem.remainingDays != null && topItem.remainingDays <= 0L ->
                    "Υπέρβαση ${abs(topItem.remainingDays)} ημ."
                topItem.remainingDays != null ->
                    "σε ${topItem.remainingDays} ημ."
                else -> MaintenanceEvaluator.formatStatusLabel(topItem.status)
            }
        }

        if (overdueCount == 0 && soonCount == 0) {
            alertsBanner.visibility = View.GONE
            return
        }

        val hasOverdue = overdueCount > 0
        val fg = if (hasOverdue) palette.overdueColor else palette.soonColor
        val bg = if (hasOverdue) palette.overdueSoftBg else palette.soonSoftBg
        alertsBanner.background = UiTheme.roundedRect(this, bg, 12, fg, 1)
        alertsBannerText.setTextColor(fg)
        val parts = ArrayList<String>()
        if (overdueCount > 0) parts.add("$overdueCount εκπρόθεσμα")
        if (soonCount > 0) parts.add("$soonCount πλησιάζουν")
        val tireReplacePart = if (
            tbEval.tireReplacementStatus == MaintenanceStatus.OVERDUE ||
            tbEval.tireReplacementStatus == MaintenanceStatus.SOON
        ) {
            " • Αλλαγή ελαστικών"
        } else {
            ""
        }
        val carName = prefs.getVehicleProfile().resolvedDisplayName()
        alertsBannerText.text = "$carName: ${parts.joinToString(" • ")}$tireReplacePart"
        alertsBanner.setOnClickListener {
            val serviceIssue = maintAlerts.isNotEmpty() ||
                oilEval.status == MaintenanceStatus.OVERDUE ||
                oilEval.status == MaintenanceStatus.SOON ||
                tbEval.tireStatus == MaintenanceStatus.OVERDUE ||
                tbEval.tireStatus == MaintenanceStatus.SOON ||
                tbEval.batteryStatus == MaintenanceStatus.OVERDUE ||
                tbEval.batteryStatus == MaintenanceStatus.SOON
            val docIssue = docAlerts.isNotEmpty() && !serviceIssue
            selectTab(if (docIssue) 3 else 1)
        }
        alertsBanner.visibility = View.VISIBLE
    }

    private fun renderParkingCard() {
        val spot = prefs.getParkingSpot()
        if (spot == null) {
            quickParkingValueView.text = "Χωρίς θέση"
            quickParkingValueView.setTextColor(palette.textPrimary)
            quickParkingSubView.text = "Αυτόματη αποθήκευση"
            quickParkingClearView.visibility = View.GONE
            return
        }
        quickParkingValueView.text = MaintenanceEvaluator.formatTime(spot.timestampMs)
        quickParkingValueView.setTextColor(palette.accent)
        quickParkingSubView.text = "Άνοιγμα στους Χάρτες"
        quickParkingClearView.visibility = View.VISIBLE
    }

    private fun openParkingInMaps() {
        val spot = prefs.getParkingSpot()
        if (spot == null) {
            Toast.makeText(this, "Δεν υπάρχει αποθηκευμένη θέση στάθμευσης ακόμα.", Toast.LENGTH_SHORT).show()
            return
        }
        val lat = String.format(Locale.US, "%.6f", spot.latitude)
        val lon = String.format(Locale.US, "%.6f", spot.longitude)
        val label = Uri.encode(prefs.getVehicleProfile().resolvedDisplayName())
        val geoUri = Uri.parse("geo:$lat,$lon?q=$lat,$lon($label)")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, geoUri))
        } catch (_: Exception) {
            try {
                val webUri = Uri.parse("https://maps.google.com/?q=$lat,$lon")
                startActivity(Intent(Intent.ACTION_VIEW, webUri))
            } catch (_: Exception) {
                Toast.makeText(this, "Δεν βρέθηκε εφαρμογή χαρτών στο κινητό.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderTrackingSection() {
        val name = prefs.getCarBtName()
        val addr = prefs.getCarBtAddress()
        btDeviceText.text = if (addr != null) {
            "Επιλεγμένη συσκευή: ${name ?: addr} ($addr)"
        } else {
            "Δεν έχει επιλεγεί συσκευή Bluetooth"
        }

        if (CompanionHelper.isSupported(this)) {
            val associated = CompanionHelper.isDeviceAssociated(this, addr)
            companionRow.visibility = if (addr != null && !associated) View.VISIBLE else View.GONE
            companionStatusText.text = when {
                addr == null -> "Επιλέξτε πρώτα συσκευή Bluetooth."
                associated -> "Αξιόπιστο ξύπνημα: Ενεργό ✓"
                else -> "Προαιρετικά: ρυθμίστε αξιόπιστο ξύπνημα στο παρασκήνιο."
            }
            companionStatusText.setTextColor(if (associated) palette.okColor else palette.textSecondary)
        } else {
            companionRow.visibility = View.GONE
        }

        suppressSwitchCallback = true
        autoTrackSwitch.isChecked = prefs.isTrackingEnabled()
        suppressSwitchCallback = false
    }

    private fun renderTrackingSnapshot(snapshot: TrackingSnapshot) {
        val isRecording = snapshot.gpsActive
        val badgeText = if (isRecording) "Καταγραφή" else "Αναμονή"
        val badgeFg = if (isRecording) palette.okColor else palette.unknownColor
        val badgeBg = if (isRecording) palette.okSoftBg else palette.unknownSoftBg
        headerBadge.text = badgeText
        headerBadge.setTextColor(badgeFg)
        headerBadge.background = UiTheme.roundedRect(this, badgeBg, 20)

        val statusText = if (snapshot.serviceRunning) {
            snapshot.statusMessage
        } else {
            val btName = prefs.getCarBtName()
            val carName = prefs.getVehicleProfile().resolvedDisplayName()
            when {
                !prefs.isTrackingEnabled() -> "Ανενεργό (0% μπαταρία)"
                prefs.getCarBtAddress() == null -> "Επιλέξτε συσκευή Bluetooth"
                else -> "Αναμονή • Ξυπνάει με ${btName ?: carName}"
            }
        }
        serviceStatusView.text = statusText

        odometerView.setOdometer(
            totalKm = prefs.getOdometerKm(),
            tripKm = snapshot.currentTripKm,
            gpsActive = snapshot.gpsActive,
            animate = true
        )
    }

    private fun renderPermissionsSection() {
        val ready = PermissionHelper.isReadyForSilentAutoStart(this)
        val hidden = prefs.isPermissionsCardHidden() || (ready && lastPermissionNotice == null && prefs.getLastAutoStartIssue() == null)
        permissionsCard.visibility = if (hidden) View.GONE else View.VISIBLE
        showPermissionsBtn.visibility = if (hidden && !ready) View.VISIBLE else View.GONE

        val fine = PermissionHelper.hasFineLocation(this)
        val bgLoc = PermissionHelper.hasBackgroundLocation(this)
        val bt = PermissionHelper.hasBluetoothConnect(this)
        val notif = PermissionHelper.hasNotificationPermission(this)
        val batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(this)

        if (PermissionHelper.isReadyForSilentAutoStart(this)) {
            prefs.setLastAutoStartIssue(null)
        }

        val lines = ArrayList<String>()
        lines.add("${mark(fine)} Ακριβής τοποθεσία (GPS)")
        lines.add("${mark(bgLoc)} Τοποθεσία «Να επιτρέπεται πάντα» (για αυτόματη εκκίνηση με Bluetooth)")
        lines.add("${mark(batteryOk)} Μπαταρία «Χωρίς περιορισμό» (αυτόματη εκκίνηση χωρίς πάτημα)")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lines.add("${mark(bt)} Σύνδεση Bluetooth")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            lines.add("${mark(notif)} Ειδοποιήσεις")
        }
        permissionsChecklistView.text = lines.joinToString("\n")

        val missing = PermissionHelper.missingRuntimePermissions(this)
        grantPermissionsBtn.visibility = if (missing.isEmpty()) View.GONE else View.VISIBLE
        grantBgLocationBtn.visibility = if (fine && !bgLoc) View.VISIBLE else View.GONE
        grantBatteryOptBtn.visibility = if (batteryOk) View.GONE else View.VISIBLE

        val feedback = lastPermissionNotice ?: prefs.getLastAutoStartIssue()
        if (feedback != null) {
            permissionFeedbackView.text = feedback
            permissionFeedbackView.visibility = View.VISIBLE
        } else {
            permissionFeedbackView.visibility = View.GONE
        }
    }

    private fun mark(ok: Boolean): String = if (ok) "✓" else "!"

    private fun renderMaintenanceTab() {
        val odo = prefs.getOdometerKm()
        val today = LocalDate.now().toEpochDay()

        // Oil Check Card (hidden for EVs)
        val usesOil = prefs.getVehicleProfile().fuelType.usesEngineOil
        oilCard.visibility = if (usesOil) View.VISIBLE else View.GONE
        val oilState = prefs.getOilCheckState()
        val oilEval = MaintenanceEvaluator.evaluateOilCheck(oilState, odo)
        val (oilFg, oilBg) = UiTheme.statusColors(palette, oilEval.status)
        oilStatusBadge.text = MaintenanceEvaluator.formatStatusLabel(oilEval.status)
        oilStatusBadge.setTextColor(oilFg)
        oilStatusBadge.background = UiTheme.roundedRect(this, oilBg, 20)

        val oilLines = ArrayList<String>()
        oilLines.add("Υπενθύμιση κάθε ${MaintenanceEvaluator.formatKmWhole(oilState.intervalKm)}")
        if (oilState.lastCheckKm != null) {
            val rem = oilEval.remainingKm ?: 0.0
            val remStr = if (rem <= 0.0) {
                "Ώρα για έλεγχο δείκτη (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(rem))})"
            } else {
                "Επόμενος έλεγχος σε ${MaintenanceEvaluator.formatKmWhole(rem)}"
            }
            oilLines.add(remStr)
        } else {
            oilLines.add("Πατήστε «Εντάξει (έλεγχος)» αφού δείτε τη στάθμη.")
        }
        if (oilState.topUps.isNotEmpty()) {
            val burnPart = oilEval.litersPer1000Km?.let {
                " • Κατανάλωση: ${MaintenanceEvaluator.formatLiters(it)} / 1.000 km"
            } ?: ""
            oilLines.add("Συμπληρώματα: ${oilState.topUps.size} (${MaintenanceEvaluator.formatLiters(oilEval.totalLitersAdded)})$burnPart")
        }
        oilDetailsView.text = oilLines.joinToString("\n")

        // Tires Card & 12V Battery Card
        val tbState = prefs.getTireBatteryState()
        val tbEval = MaintenanceEvaluator.evaluateTireBattery(tbState, odo, today)

        val (tiresFg, tiresBg) = UiTheme.statusColors(palette, tbEval.tireStatus)
        tiresStatusBadge.text = MaintenanceEvaluator.formatStatusLabel(tbEval.tireStatus)
        tiresStatusBadge.setTextColor(tiresFg)
        tiresStatusBadge.background = UiTheme.roundedRect(this, tiresBg, 20)

        val tireLines = ArrayList<String>()
        tbEval.tireAgeMonths?.let { age ->
            val dateStr = tbState.tireInstallEpochDay?.let { " (${MaintenanceEvaluator.formatDate(it)})" } ?: ""
            val ageRem = tbEval.replacementRemainingMonths
            val remYearsPart = if (ageRem != null && ageRem <= 0L) {
                " • ξεπέρασε το όριο ${tbState.tireReplacementMaxYears} ετών"
            } else {
                " • όριο ${tbState.tireReplacementMaxYears} έτη"
            }
            tireLines.add("Ηλικία ελαστικών: ${MaintenanceEvaluator.formatMonthsAsYearsMonths(age)}$dateStr$remYearsPart")
        }
        tbEval.tireKmDriven?.let { driven ->
            val repPart = tbEval.replacementRemainingKm?.let { rem ->
                if (rem <= 0.0) {
                    " • Ώρα για νέο σετ (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(rem))})"
                } else {
                    " • Αλλαγή σετ σε ${MaintenanceEvaluator.formatKmWhole(rem)}"
                }
            } ?: ""
            tireLines.add("Διανυθέντα: ${MaintenanceEvaluator.formatKmWhole(driven)} / ${MaintenanceEvaluator.formatKmWhole(tbState.tireReplacementIntervalKm)}$repPart")
        }
        tbEval.rotationRemainingKm?.let {
            if (it <= 0.0) {
                tireLines.add("Εναλλαγή μπρος-πίσω: Ώρα για εναλλαγή (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(it))})")
            } else {
                tireLines.add("Εναλλαγή μπρος-πίσω: σε ${MaintenanceEvaluator.formatKmWhole(it)}")
            }
        }
        if (tbState.tireNote.isNotEmpty()) {
            tireLines.add("Τύπος: ${tbState.tireNote}")
        }
        if (tireLines.isEmpty()) {
            tireLines.add("Πατήστε «Νέο σετ» ή «Ρυθμίσεις» για καταχώρηση ελαστικών.")
        }
        val notifyLine = if (tbState.tireReplacementNotifyEnabled) {
            "Ειδοποίηση αλλαγής: ενεργή (στα ${MaintenanceEvaluator.formatKmWhole(tbState.tireReplacementIntervalKm)} / ${tbState.tireReplacementMaxYears} έτη, ${MaintenanceEvaluator.formatKmWhole(tbState.tireReplacementWarnKm)} πριν)"
        } else {
            "Ειδοποίηση αλλαγής: ανενεργή"
        }
        tireLines.add(notifyLine)
        tiresDetailsView.text = tireLines.joinToString("\n")

        val (batFg, batBg) = UiTheme.statusColors(palette, tbEval.batteryStatus)
        batteryStatusBadge.text = MaintenanceEvaluator.formatStatusLabel(tbEval.batteryStatus)
        batteryStatusBadge.setTextColor(batFg)
        batteryStatusBadge.background = UiTheme.roundedRect(this, batBg, 20)

        val batteryLines = ArrayList<String>()
        if (tbEval.batteryAgeMonths != null && tbState.batteryInstallEpochDay != null) {
            batteryLines.add(
                "Ηλικία: ${MaintenanceEvaluator.formatMonthsAsYearsMonths(tbEval.batteryAgeMonths)} " +
                    "(${MaintenanceEvaluator.formatDate(tbState.batteryInstallEpochDay)})"
            )
            batteryLines.add("Συνιστώμενος έλεγχος στα 3,5–4 έτη")
        } else {
            batteryLines.add("Δεν έχει καταχωρηθεί ημερομηνία αλλαγής. Πατήστε «Άλλαξα σήμερα» ή «Ρυθμίσεις».")
        }
        if (tbState.batteryNote.isNotEmpty()) {
            batteryLines.add("Τύπος: ${tbState.batteryNote}")
        }
        batteryDetailsView.text = batteryLines.joinToString("\n")

        // Maintenance Items List
        val lead = prefs.getGlobalLeadKm()
        globalLeadView.text = "Προειδοποίηση πριν από: ${MaintenanceEvaluator.formatKmWhole(lead)}"

        maintenanceListContainer.removeAllViews()
        val evaluated = MaintenanceEvaluator.evaluateAllSorted(
            items = prefs.getItems(),
            currentOdometerKm = odo,
            todayEpochDay = today,
            globalLeadKm = lead
        )
        val nOver = evaluated.count { it.status == MaintenanceStatus.OVERDUE }
        val nSoon = evaluated.count { it.status == MaintenanceStatus.SOON }
        val nOk = evaluated.count { it.status == MaintenanceStatus.OK }
        serviceSummaryRow.text = "$nOver εκπρόθεσμα • $nSoon πλησιάζουν • $nOk εντάξει"
        if (evaluated.isEmpty()) {
            maintenanceListContainer.addView(TextView(this).apply {
                text = "Δεν υπάρχουν εργασίες συντήρησης. Πατήστε «+ Προσθήκη»."
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            })
            return
        }
        for (eval in evaluated) {
            maintenanceListContainer.addView(buildMaintenanceItemRow(eval))
        }
    }

    private fun buildMaintenanceItemRow(eval: ItemEvaluation): View {
        val (statusColor, statusSoftBg) = UiTheme.statusColors(palette, eval.status)

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedRect(this@MainActivity, palette.bg, 12, palette.cardBorder, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 10)
            }
        }
        val accentBar = View(this).apply {
            background = UiTheme.roundedRect(this@MainActivity, statusColor, 4)
            layoutParams = LinearLayout.LayoutParams(
                UiTheme.dp(this@MainActivity, 6),
                LinearLayout.LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 8))
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            val p = UiTheme.dp(this@MainActivity, 12)
            setPadding(UiTheme.dp(this@MainActivity, 4), p, p, p)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(this).apply {
            text = eval.item.name
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
        })
        topRow.addView(UiTheme.createBadge(this, MaintenanceEvaluator.formatStatusLabel(eval.status), statusColor, statusSoftBg))

        val intervalView = TextView(this).apply {
            text = MaintenanceEvaluator.formatInterval(eval.item)
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, 0)
        }
        val lastDoneView = TextView(this).apply {
            text = MaintenanceEvaluator.formatLastDone(eval.item)
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, UiTheme.dp(this@MainActivity, 2), 0, 0)
        }
        val remainingView = TextView(this).apply {
            text = MaintenanceEvaluator.formatRemainingDetails(eval)
            setTextColor(if (eval.status == MaintenanceStatus.OK || eval.status == MaintenanceStatus.UNKNOWN) palette.textPrimary else statusColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, UiTheme.dp(this@MainActivity, 8))
        }

        val doneBtn = UiTheme.createButton(this, palette, "Έγινε", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                AppDialogs.showMarkDoneDialog(this@MainActivity, palette, prefs, eval.item) { refreshAllUi() }
            }
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 6)
            }
        }
        btnRow.addView(UiTheme.createButton(this, palette, "Επεξεργασία").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showItemEditorDialog(this@MainActivity, palette, prefs, eval.item) { refreshAllUi() }
            }
        })
        btnRow.addView(UiTheme.createButton(this, palette, "Διαγραφή", softDanger = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                confirmDelete("Διαγραφή εργασίας", "Να διαγραφεί η συντήρηση «${eval.item.name}»;") {
                    prefs.deleteItem(eval.item.id)
                    MaintenanceChecker.checkAndNotify(this@MainActivity)
                    refreshAllUi()
                }
            }
        })

        content.addView(topRow)
        content.addView(intervalView)
        content.addView(lastDoneView)
        content.addView(remainingView)
        content.addView(doneBtn)
        content.addView(btnRow)
        outer.addView(accentBar)
        outer.addView(content)
        return outer
    }

    private fun styleChoiceButtons(buttons: List<Button>, activeIndex: Int) {
        buttons.forEachIndexed { idx, btn ->
            val active = idx == activeIndex
            btn.setTextColor(if (active) palette.accentText else palette.secondaryBtnText)
            btn.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            btn.background = UiTheme.rippleBg(
                this,
                if (active) palette.accent else palette.secondaryBtnBg,
                10,
                if (active) null else palette.cardBorder
            )
        }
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

    private fun renderTripsTab() {
        val trips = prefs.getTrips()
        val today = LocalDate.now().toEpochDay()
        selectedTripEpochDay = selectedTripEpochDay.coerceAtMost(today)
        val period = TripViewPeriod.values()[tripChartMode.coerceIn(0, TripViewPeriod.values().lastIndex)]
        val anchorDate = LocalDate.ofEpochDay(selectedTripEpochDay)

        val allStats = MaintenanceEvaluator.analyzeTrips(trips, today)
        val periodTrips = MaintenanceEvaluator.tripsInSelectedPeriod(trips, period, selectedTripEpochDay)
        val periodStats = MaintenanceEvaluator.analyzeTrips(periodTrips, selectedTripEpochDay)

        clearTripsBtn.visibility = if (trips.isEmpty()) View.GONE else View.VISIBLE

        styleChoiceButtons(tripChartBtns, tripChartMode)
        styleChoiceButtons(tripFilterBtns, tripHistoryScope)

        val canStep = MaintenanceEvaluator.canStepForward(selectedTripEpochDay, period, today)
        tripPeriodNavLabel.text = MaintenanceEvaluator.formatPeriodNavigatorLabel(period, selectedTripEpochDay, today)
        tripNextBtn.isEnabled = canStep
        tripNextBtn.alpha = if (canStep) 1f else 0.35f
        tripResetTodayBtn.visibility = if (canStep) View.VISIBLE else View.GONE

        val buckets: List<TripChartBucket>
        val highlightIdx: Int
        val emptyMsg: String
        when (period) {
            TripViewPeriod.DAY -> {
                val (dayBuckets, ordered) = MaintenanceEvaluator.buildDayTripsBuckets(periodTrips)
                buckets = dayBuckets
                lastDayOrderedTrips = ordered
                highlightIdx = if (ordered.isNotEmpty()) {
                    ordered.indices.maxByOrNull { ordered[it].distanceKm } ?: -1
                } else {
                    -1
                }
                emptyMsg = "Καμία διαδρομή αυτή την ημέρα"
            }
            TripViewPeriod.WEEK -> {
                val (weekBuckets, mondayEpochDay) = MaintenanceEvaluator.buildWeekDailyBuckets(trips, selectedTripEpochDay)
                buckets = weekBuckets
                lastWeekMondayEpochDay = mondayEpochDay
                highlightIdx = if (!canStep) {
                    (LocalDate.ofEpochDay(today).dayOfWeek.value - 1).coerceIn(0, 6)
                } else {
                    -1
                }
                emptyMsg = "Καμία διαδρομή αυτή την εβδομάδα"
            }
            TripViewPeriod.MONTH -> {
                val (monthBuckets, spanStarts) = MaintenanceEvaluator.buildMonthSpanBuckets(trips, selectedTripEpochDay)
                buckets = monthBuckets
                lastMonthSpanStarts = spanStarts
                highlightIdx = if (!canStep) {
                    ((LocalDate.ofEpochDay(today).dayOfMonth - 1) / 7).coerceIn(0, (buckets.size - 1).coerceAtLeast(0))
                } else {
                    -1
                }
                emptyMsg = "Καμία διαδρομή αυτόν τον μήνα"
            }
            TripViewPeriod.YEAR -> {
                val (yearBuckets, yearVal) = MaintenanceEvaluator.buildYearMonthlyBuckets(trips, selectedTripEpochDay)
                buckets = yearBuckets
                lastYearValue = yearVal
                highlightIdx = if (!canStep) {
                    (LocalDate.ofEpochDay(today).monthValue - 1).coerceIn(0, 11)
                } else {
                    -1
                }
                emptyMsg = "Καμία διαδρομή αυτό το έτος"
            }
        }

        tripChartSummaryView.text = when (period) {
            TripViewPeriod.DAY -> if (periodTrips.isEmpty()) {
                "Ημέρα: 0 km (0 διαδρομές)"
            } else {
                val maxPart = if (periodStats.maxSpeedKmh >= 5.0) {
                    " • Μέγ. ${periodStats.maxSpeedKmh.roundToLong()} km/h"
                } else {
                    ""
                }
                "Ημέρα (${periodStats.totalTrips} διαδρ.): ${MaintenanceEvaluator.formatTripDistance(periodStats.totalKm)} • Μέση ${periodStats.avgSpeedKmh.roundToLong()} km/h$maxPart"
            }
            TripViewPeriod.WEEK -> {
                val daysDiv = if (!canStep) LocalDate.ofEpochDay(today).dayOfWeek.value.toDouble() else 7.0
                "Εβδομάδα (${periodStats.totalTrips} διαδρ.): ${MaintenanceEvaluator.formatTripDistance(periodStats.totalKm)} • μ.ό. ${MaintenanceEvaluator.formatTripKmOneDecimal(periodStats.totalKm / daysDiv)}/ημ."
            }
            TripViewPeriod.MONTH -> {
                val daysDiv = if (!canStep) {
                    LocalDate.ofEpochDay(today).dayOfMonth.toDouble()
                } else {
                    anchorDate.lengthOfMonth().toDouble()
                }
                "Μήνας (${periodStats.totalTrips} διαδρ.): ${MaintenanceEvaluator.formatTripDistance(periodStats.totalKm)} • μ.ό. ${MaintenanceEvaluator.formatTripKmOneDecimal(periodStats.totalKm / daysDiv)}/ημ."
            }
            TripViewPeriod.YEAR -> {
                val monthsDiv = if (!canStep) LocalDate.ofEpochDay(today).monthValue.toDouble() else 12.0
                "Έτος $lastYearValue (${periodStats.totalTrips} διαδρ.): ${MaintenanceEvaluator.formatKmWhole(periodStats.totalKm)} • μ.ό. ${MaintenanceEvaluator.formatKmWhole(periodStats.totalKm / monthsDiv)}/μήνα"
            }
        }
        tripChartView.setData(buckets, palette, highlightIdx, emptyMsg)

        // Card 2: Selected Period Analysis
        periodStatsTitleView.text = when (period) {
            TripViewPeriod.DAY -> "Ανάλυση Ημέρας • ${MaintenanceEvaluator.formatDate(selectedTripEpochDay)}"
            TripViewPeriod.WEEK -> "Ανάλυση Εβδομάδας"
            TripViewPeriod.MONTH -> "Ανάλυση • ${MaintenanceEvaluator.greekFullMonthName(anchorDate.monthValue)} ${anchorDate.year}"
            TripViewPeriod.YEAR -> "Ανάλυση Έτους ${anchorDate.year}"
        }

        if (periodTrips.isEmpty()) {
            routeHeaderRow.visibility = View.GONE
            routeBarTrack.visibility = View.GONE
            speedHeaderRow.visibility = View.GONE
            speedBarTrack.visibility = View.GONE
            statPeriodKmValue.text = "0 km (0)"
            statAvgSpeedValue.text = "—"
            statMaxSpeedValue.text = "—"
            statAvgLongestValue.text = "—"
            statAvgDurationValue.text = "—"
            statTotalDurationValue.text = "—"
            periodHintView.text = "Χρησιμοποιήστε ‹ / › ή πατήστε την ημερομηνία για αναδρομή στο παρελθόν."
        } else {
            routeHeaderRow.visibility = View.VISIBLE
            routeCityLabel.text = "Πόλη: ${periodStats.routeCityCount} (${MaintenanceEvaluator.formatTripDistance(periodStats.routeCityKm)})"
            routeSuburbanLabel.text = "Περιφ.: ${periodStats.routeSuburbanCount} (${MaintenanceEvaluator.formatTripDistance(periodStats.routeSuburbanKm)})"
            routeHighwayLabel.text = "Εθνική: ${periodStats.routeHighwayCount} (${MaintenanceEvaluator.formatTripDistance(periodStats.routeHighwayKm)})"
            updateSegmentBar(
                routeBarTrack,
                listOf(
                    routeCityFill to periodStats.routeCityKm.toFloat(),
                    routeSuburbanFill to periodStats.routeSuburbanKm.toFloat(),
                    routeHighwayFill to periodStats.routeHighwayKm.toFloat()
                )
            )

            speedHeaderRow.visibility = View.VISIBLE
            speedLowLabel.text = "<50: ${periodStats.speedLowPercent}% (${MaintenanceEvaluator.formatTripDistance(periodStats.speedLowKm)})"
            speedMidLabel.text = "50–90: ${periodStats.speedMidPercent}% (${MaintenanceEvaluator.formatTripDistance(periodStats.speedMidKm)})"
            speedHighLabel.text = "≥90: ${periodStats.speedHighPercent}% (${MaintenanceEvaluator.formatTripDistance(periodStats.speedHighKm)})"
            updateSegmentBar(
                speedBarTrack,
                listOf(
                    speedLowFill to periodStats.speedLowKm.toFloat(),
                    speedMidFill to periodStats.speedMidKm.toFloat(),
                    speedHighFill to periodStats.speedHighKm.toFloat()
                )
            )

            statPeriodKmValue.text = "${MaintenanceEvaluator.formatTripDistance(periodStats.totalKm)} (${periodStats.totalTrips})"
            val speedMain = periodStats.avgSpeedKmh.roundToLong()
            val movingMain = periodStats.avgMovingSpeedKmh.roundToLong()
            statAvgSpeedValue.text = if (periodStats.avgMovingSpeedKmh >= 1.0 && abs(periodStats.avgMovingSpeedKmh - periodStats.avgSpeedKmh) >= 2.0) {
                "$speedMain (κίν. $movingMain) km/h"
            } else {
                "$speedMain km/h"
            }
            statMaxSpeedValue.text = if (periodStats.maxSpeedKmh >= 5.0) {
                "${periodStats.maxSpeedKmh.roundToLong()} km/h"
            } else {
                "Μ.ό. ${periodStats.fastestTripAvgSpeedKmh.roundToLong()} km/h"
            }
            statAvgLongestValue.text =
                "${MaintenanceEvaluator.formatTripDistance(periodStats.avgTripKm)} / ${MaintenanceEvaluator.formatTripDistance(periodStats.longestTripKm)}"
            statAvgDurationValue.text = MaintenanceEvaluator.formatDurationMinutes(periodStats.avgDurationMinutes)
            statTotalDurationValue.text = MaintenanceEvaluator.formatDurationMinutes(periodStats.totalDurationMinutes)

            periodHintView.text = if (period == TripViewPeriod.DAY) {
                "Πάτα σε μπάρα ή διαδρομή για αναλυτικά στοιχεία ταχύτητας."
            } else {
                "Πάτα σε μπάρα του γραφήματος για εστίαση σε μικρότερη περίοδο."
            }
        }

        // Card 3: History List (Scoped to selected period or All)
        val displayedTrips = if (tripHistoryScope == 0) {
            if (period == TripViewPeriod.DAY) {
                periodTrips.sortedBy { it.startTimeMs }
            } else {
                periodTrips
            }
        } else {
            trips
        }
        val displayedKm = displayedTrips.sumOf { it.distanceKm }
        tripHistorySummaryView.text = if (displayedTrips.isEmpty()) {
            if (tripHistoryScope == 0) "Καμία διαδρομή στην επιλεγμένη περίοδο." else "Καμία καταγεγραμμένη διαδρομή."
        } else {
            "${displayedTrips.size} διαδρομές • ${MaintenanceEvaluator.formatTripDistance(displayedKm)}"
        }

        tripListContainer.removeAllViews()
        if (displayedTrips.isEmpty()) {
            tripListContainer.addView(TextView(this).apply {
                text = if (trips.isEmpty()) {
                    "Καμία διαδρομή ακόμη. Μετά από κάθε οδήγηση ≥ 100 m καταγράφεται εδώ."
                } else {
                    "Δεν υπάρχουν διαδρομές για αυτή την περίοδο."
                }
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            })
        } else {
            for (trip in displayedTrips) {
                tripListContainer.addView(buildTripRow(trip))
            }
        }

        // Card 4: Overall Benchmarks & Averages
        if (trips.isEmpty()) {
            statTodayValue.text = "0 km (0)"
            statWeekValue.text = "0 km (0)"
            statMonthValue.text = "0 km (0)"
            statYearValue.text = "0 km (0)"
            statDailyRateValue.text = "—"
            statActiveDayAvgValue.text = "—"
            statWeeklyRateValue.text = "—"
            statMonthlyRateValue.text = "—"
            tripPeriodHighlightView.text = "Δεν υπάρχουν ακόμη καταγεγραμμένες διαδρομές."
            cityTipBanner.visibility = View.GONE
        } else {
            statTodayValue.text = "${MaintenanceEvaluator.formatTripDistance(allStats.todayKm)} (${allStats.todayTrips})"
            statWeekValue.text = "${MaintenanceEvaluator.formatTripDistance(allStats.weekKm)} (${allStats.weekTrips})"
            statMonthValue.text = "${MaintenanceEvaluator.formatKmWhole(allStats.monthKm)} (${allStats.monthTrips})"
            statYearValue.text = "${MaintenanceEvaluator.formatKmWhole(allStats.yearKm)} (${allStats.yearTrips})"
            statDailyRateValue.text = "${MaintenanceEvaluator.formatTripKmOneDecimal(allStats.avgKmPerDay)}/ημ."
            statActiveDayAvgValue.text = "${MaintenanceEvaluator.formatTripKmOneDecimal(allStats.avgKmPerActiveDay)} (${allStats.activeDrivingDays} ημ.)"
            statWeeklyRateValue.text = "${MaintenanceEvaluator.formatKmWhole(allStats.avgKmPerWeek)}/εβδ."
            statMonthlyRateValue.text = "${MaintenanceEvaluator.formatKmWhole(allStats.avgKmPerMonth)} • ${MaintenanceEvaluator.formatKmWhole(allStats.estimatedYearlyKm)}"

            val peakDayPart = allStats.busiestDayEpochDay?.let {
                " • Ρεκόρ ημέρας: ${MaintenanceEvaluator.formatDate(it)} (${MaintenanceEvaluator.formatTripDistance(allStats.busiestDayKm)})"
            }.orEmpty()
            tripPeriodHighlightView.text =
                "Σύνολο: ${MaintenanceEvaluator.formatKmWhole(allStats.totalKm)} (${allStats.totalTrips} διαδρ.)$peakDayPart"

            if (allStats.isMostlyCityDriving) {
                cityTipBanner.text =
                    "Πολλές διαδρομές πόλης — προτείνεται συχνότερη αλλαγή λαδιών (7.500 km / 6 μήνες)."
                cityTipBanner.visibility = View.VISIBLE
            } else {
                cityTipBanner.visibility = View.GONE
            }
        }
    }

    private fun buildTripRow(trip: TripRecord): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(this@MainActivity, palette.bg, 12, palette.cardBorder)
            val p = UiTheme.dp(this@MainActivity, 12)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showTripDetailDialog(this@MainActivity, palette, trip)
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(this).apply {
            text = "${MaintenanceEvaluator.formatTripDistance(trip.distanceKm)} • ${MaintenanceEvaluator.formatDurationMinutes(trip.durationMinutes())}"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val route = trip.routeType()
        val (badgeFg, badgeBg) = when (route) {
            TripRouteType.CITY -> palette.soonColor to palette.soonSoftBg
            TripRouteType.SUBURBAN -> palette.accent to palette.accentSoftBg
            TripRouteType.HIGHWAY -> palette.okColor to palette.okSoftBg
        }
        topRow.addView(UiTheme.createBadge(this, route.label, badgeFg, badgeBg))

        val subRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(this@MainActivity, 6), 0, 0)
        }
        val maxPart = if (trip.maxSpeedKmh >= 5.0) " • Μέγ. ${trip.maxSpeedKmh.roundToLong()} km/h" else ""
        subRow.addView(TextView(this).apply {
            text = "${MaintenanceEvaluator.formatDateTime(trip.startTimeMs)} – ${MaintenanceEvaluator.formatTime(trip.endTimeMs)} • Μέση ${trip.avgSpeedKmh().roundToLong()} km/h$maxPart"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        subRow.addView(UiTheme.createButton(this, palette, "Διαγραφή").apply {
            setOnClickListener {
                prefs.deleteTrip(trip.id)
                renderTripsTab()
            }
        })

        box.addView(topRow)
        box.addView(subRow)
        if (trip.hasSpeedTelemetry()) {
            val (loKm, midKm, hiKm) = trip.effectiveSpeedZones()
            val zoneSum = (loKm + midKm + hiKm).coerceAtLeast(0.0001)
            val loPct = ((loKm * 100.0) / zoneSum).roundToLong().coerceIn(0L, 100L)
            val hiPct = ((hiKm * 100.0) / zoneSum).roundToLong().coerceIn(0L, 100L - loPct)
            val midPct = (100L - loPct - hiPct).coerceIn(0L, 100L)
            box.addView(TextView(this).apply {
                text = "Ζώνες: <50 ${loPct}% • 50–90 ${midPct}% • ≥90 ${hiPct}%"
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(0, UiTheme.dp(this@MainActivity, 3), 0, 0)
            })
        }
        return box
    }

    private fun renderBookTab() {
        val today = LocalDate.now().toEpochDay()
        val docs = MaintenanceEvaluator.evaluateDocumentsSorted(prefs.getDocuments(), today)
        documentsListContainer.removeAllViews()
        if (docs.isEmpty()) {
            documentsListContainer.addView(TextView(this).apply {
                text = "Δεν υπάρχουν έγγραφα. Πατήστε «+ Προσθήκη»."
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            })
        } else {
            for (eval in docs) {
                documentsListContainer.addView(buildDocumentRow(eval))
            }
        }

        val entries = prefs.getServiceLog()
        val currentYear = LocalDate.now().year
        val yearCost = entries
            .filter { LocalDate.ofEpochDay(it.epochDay).year == currentYear }
            .sumOf { it.costEur ?: 0.0 }
        val totalCost = entries.sumOf { it.costEur ?: 0.0 }
        serviceCostSummaryView.text =
            "Κόστος $currentYear: ${MaintenanceEvaluator.formatEur(yearCost)} • Σύνολο: ${MaintenanceEvaluator.formatEur(totalCost)} (${entries.size} εγγραφές)"

        serviceLogContainer.removeAllViews()
        if (entries.isEmpty()) {
            serviceLogContainer.addView(TextView(this).apply {
                text = "Καμία καταχώρηση ακόμη. Κάθε φορά που πατάτε «Έγινε» σε ένα σέρβις ή προσθέτετε καταχώρηση, αποθηκεύεται εδώ."
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            })
        } else {
            for (entry in entries) {
                serviceLogContainer.addView(buildServiceLogRow(entry))
            }
        }
    }

    private fun buildDocumentRow(eval: DocumentEvaluation): View {
        val (statusColor, statusSoftBg) = UiTheme.statusColors(palette, eval.status)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.roundedRect(this@MainActivity, palette.bg, 12, palette.cardBorder, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 10)
            }
        }
        val accentBar = View(this).apply {
            background = UiTheme.roundedRect(this@MainActivity, statusColor, 4)
            layoutParams = LinearLayout.LayoutParams(
                UiTheme.dp(this@MainActivity, 6),
                LinearLayout.LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 8))
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            val p = UiTheme.dp(this@MainActivity, 12)
            setPadding(UiTheme.dp(this@MainActivity, 4), p, p, p)
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(this).apply {
            text = eval.document.name
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
        })
        topRow.addView(UiTheme.createBadge(this, MaintenanceEvaluator.formatStatusLabel(eval.status), statusColor, statusSoftBg))

        val expiryText = eval.document.expiryEpochDay?.let {
            "Λήξη: ${MaintenanceEvaluator.formatDate(it)}"
        } ?: "Χωρίς ημερομηνία λήξης"

        content.addView(topRow)
        content.addView(TextView(this).apply {
            text = expiryText
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, 0)
        })
        content.addView(TextView(this).apply {
            text = MaintenanceEvaluator.formatDocumentRemaining(eval)
            setTextColor(if (eval.status == MaintenanceStatus.OK || eval.status == MaintenanceStatus.UNKNOWN) palette.textPrimary else statusColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, UiTheme.dp(this@MainActivity, 2), 0, UiTheme.dp(this@MainActivity, 8))
        })

        val renewBtn = UiTheme.createButton(this, palette, "Ανανεώθηκε", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                AppDialogs.showRenewDocumentDialog(this@MainActivity, palette, prefs, eval.document) { refreshAllUi() }
            }
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 6)
            }
        }
        btnRow.addView(UiTheme.createButton(this, palette, "Επεξεργασία").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showDocumentEditorDialog(this@MainActivity, palette, prefs, eval.document) { refreshAllUi() }
            }
        })
        btnRow.addView(UiTheme.createButton(this, palette, "Διαγραφή", softDanger = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                confirmDelete("Διαγραφή εγγράφου", "Να διαγραφεί το έγγραφο «${eval.document.name}»;") {
                    prefs.deleteDocument(eval.document.id)
                    MaintenanceChecker.checkAndNotify(this@MainActivity)
                    refreshAllUi()
                }
            }
        })
        content.addView(renewBtn)
        content.addView(btnRow)
        outer.addView(accentBar)
        outer.addView(content)
        return outer
    }

    private fun buildServiceLogRow(entry: ServiceLogEntry): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = UiTheme.roundedRect(this@MainActivity, palette.bg, 12, palette.cardBorder, 1)
            val p = UiTheme.dp(this@MainActivity, 12)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 8)
            }
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(this).apply {
            text = entry.title
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
        })
        entry.costEur?.let {
            topRow.addView(UiTheme.createBadge(this, MaintenanceEvaluator.formatEur(it), palette.secondaryBtnText, palette.secondaryBtnBg))
        }
        box.addView(topRow)

        val meta = "${MaintenanceEvaluator.formatDate(entry.epochDay)} • ${MaintenanceEvaluator.formatKmWhole(entry.odometerKm)}" +
            (if (entry.workshop.isNotEmpty()) " • ${entry.workshop}" else "")
        box.addView(TextView(this).apply {
            text = meta
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, UiTheme.dp(this@MainActivity, 4), 0, 0)
        })
        if (entry.note.isNotEmpty()) {
            box.addView(TextView(this).apply {
                text = entry.note
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, UiTheme.dp(this@MainActivity, 2), 0, 0)
            })
        }
        val logBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(this@MainActivity, 8)
            }
        }
        logBtns.addView(UiTheme.createButton(this, palette, "Επεξεργασία").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 8)
            }
            setOnClickListener {
                AppDialogs.showServiceLogEditorDialog(this@MainActivity, palette, prefs, entry) { refreshAllUi() }
            }
        })
        logBtns.addView(UiTheme.createButton(this, palette, "Διαγραφή", softDanger = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                confirmDelete(
                    "Διαγραφή καταχώρησης",
                    "Να διαγραφεί η καταχώρηση «${entry.title}» από το βιβλίο σέρβις;"
                ) {
                    prefs.deleteServiceLog(entry.id)
                    refreshAllUi()
                }
            }
        })
        box.addView(logBtns)
        return box
    }

    private fun confirmDelete(title: String, message: String, onConfirmed: () -> Unit) {
        UiTheme.dialogBuilder(this, palette)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Διαγραφή") { _, _ -> onConfirmed() }
            .setNegativeButton("Ακύρωση", null)
            .show()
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
                if (ok) {
                    Toast.makeText(this, "Το αντίγραφο ασφαλείας αποθηκεύτηκε!", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "Αποτυχία αποθήκευσης αντιγράφου.", Toast.LENGTH_LONG).show()
                }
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
                    Toast.makeText(this, "Το αρχείο δεν είναι έγκυρο αντίγραφο CarMonitor.", Toast.LENGTH_LONG).show()
                    return@runOnMain
                }

                val message = "Θα επαναφερθούν:\n" +
                    "• Οδόμετρο: ${MaintenanceEvaluator.formatKmWhole(preview.odometerKm)}\n" +
                    "• Συντηρήσεις: ${preview.itemsCount}\n" +
                    "• Έγγραφα: ${preview.documentsCount}\n" +
                    "• Βιβλίο σέρβις: ${preview.serviceLogCount} εγγραφές\n" +
                    "• Διαδρομές: ${preview.tripsCount}\n\n" +
                    "Τα τωρινά δεδομένα θα αντικατασταθούν."

                UiTheme.dialogBuilder(this, palette)
                    .setTitle("Επαναφορά αντιγράφου")
                    .setMessage(message)
                    .setPositiveButton("Επαναφορά") { _, _ ->
                        if (prefs.importBackupJson(raw)) {
                            CompanionHelper.syncObservation(this)
                            MaintenanceAlarmScheduler.syncSchedule(this)
                            val ctx = applicationContext
                            AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(ctx) }
                            Toast.makeText(this, "Η επαναφορά ολοκληρώθηκε!", Toast.LENGTH_LONG).show()
                            recreate()
                        } else {
                            Toast.makeText(this, "Αποτυχία επαναφοράς.", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        }
    }

    private fun confirmResetDefaults() {
        val profile = prefs.getVehicleProfile()
        val timingPart = if (profile.fuelType == FuelType.ELECTRIC) "" else " • ${profile.timingType.label}"
        UiTheme.dialogBuilder(this, palette)
            .setTitle("Επαναφορά προτύπου συντήρησης")
            .setMessage(
                "Να επανέλθει η λίστα στα προτεινόμενα διαστήματα για ${profile.fuelType.label}$timingPart; " +
                    "Οι καταχωρημένες ημερομηνίες σας θα μηδενιστούν."
            )
            .setPositiveButton("Επαναφορά") { _, _ ->
                prefs.resetToOfficialDefaults()
                refreshAllUi()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    private fun openBluetoothSettings() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(this, "Ανοίξτε τις Ρυθμίσεις Bluetooth του κινητού.", Toast.LENGTH_LONG).show()
        }
    }

    private fun onPickBluetoothClicked() {
        if (!PermissionHelper.hasBluetoothConnect(this)) {
            lastPermissionNotice = "Χρειάζεται άδεια «Κοντινές συσκευές (Bluetooth)» για να διαβάσουμε τα συζευγμένα Bluetooth."
            prefs.setPermissionsCardHidden(false)
            renderPermissionsSection()
            requestMissingRuntimePermissions()
            return
        }

        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null) {
            Toast.makeText(this, "Η συσκευή δεν διαθέτει Bluetooth.", Toast.LENGTH_LONG).show()
            return
        }
        if (!adapter.isEnabled) {
            UiTheme.dialogBuilder(this, palette)
                .setTitle("Bluetooth απενεργοποιημένο")
                .setMessage("Ενεργοποιήστε το Bluetooth του κινητού σας και προσπαθήστε ξανά.")
                .setPositiveButton("Ρυθμίσεις Bluetooth κινητού") { _, _ -> openBluetoothSettings() }
                .setNegativeButton("ΟΚ", null)
                .show()
            return
        }

        val bonded: Collection<BluetoothDevice> = try {
            adapter.bondedDevices ?: emptySet()
        } catch (_: SecurityException) {
            lastPermissionNotice = "Δεν υπάρχει άδεια πρόσβασης στο Bluetooth."
            prefs.setPermissionsCardHidden(false)
            renderPermissionsSection()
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
            onSelectDevice = { address, name ->
                prefs.setCarBtDevice(address, name)
                if (PermissionHelper.hasFineLocation(this)) {
                    prefs.setTrackingEnabled(true)
                }
                CompanionHelper.syncObservation(this)
                CarConnectionHandler.startIfCarAlreadyConnected(this)
                refreshAllUi()
            },
            onClearSelection = {
                prefs.setCarBtDevice(null, null)
                CompanionHelper.syncObservation(this)
                refreshAllUi()
            },
            onOpenBtSettings = { openBluetoothSettings() }
        )

        BluetoothHelper.queryActiveAudioProfilesAsync(this, adapter) { extraConnected ->
            runOnUiThread {
                if (dialog.isShowing && connectedAddrs.addAll(extraConnected)) {
                    updateRows(BluetoothHelper.buildDeviceList(bonded, connectedAddrs, selectedAddress))
                }
            }
        }
    }

    private fun onAssociateCompanionClicked() {
        if (!CompanionHelper.isSupported(this)) {
            Toast.makeText(this, "Η αυτόματη αναγνώριση συσκευής δεν υποστηρίζεται σε αυτή τη συσκευή.", Toast.LENGTH_LONG).show()
            return
        }
        if (!PermissionHelper.hasBluetoothConnect(this)) {
            lastPermissionNotice = "Χρειάζεται άδεια «Κοντινές συσκευές (Bluetooth)» για τη σύνδεση συσκευής."
            prefs.setPermissionsCardHidden(false)
            renderPermissionsSection()
            requestMissingRuntimePermissions()
            return
        }

        val cdm = getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager ?: return
        val existingAddress = prefs.getCarBtAddress()?.uppercase(Locale.ROOT)

        val classicFilterBuilder = BluetoothDeviceFilter.Builder()
        val leFilterBuilder = BluetoothLeDeviceFilter.Builder()
        if (!existingAddress.isNullOrBlank() && BluetoothAdapter.checkBluetoothAddress(existingAddress)) {
            classicFilterBuilder.setAddress(existingAddress)
            leFilterBuilder.setScanFilter(ScanFilter.Builder().setDeviceAddress(existingAddress).build())
        }

        val request = AssociationRequest.Builder()
            .addDeviceFilter(classicFilterBuilder.build())
            .addDeviceFilter(leFilterBuilder.build())
            .setSingleDevice(false)
            .build()

        val callback = object : CompanionDeviceManager.Callback() {
            @Deprecated("Deprecated in API 33")
            override fun onDeviceFound(intentSender: IntentSender) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    launchCompanionConsent(intentSender)
                }
            }

            override fun onAssociationPending(intentSender: IntentSender) {
                launchCompanionConsent(intentSender)
            }

            override fun onAssociationCreated(associationInfo: AssociationInfo) {
                runOnUiThread {
                    onCompanionAssociated(
                        address = associationInfo.deviceMacAddress?.toString(),
                        displayName = associationInfo.displayName?.toString()
                    )
                }
            }

            override fun onFailure(error: CharSequence?) {
                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        "Δεν ολοκληρώθηκε η σύνδεση. Βεβαιωθείτε ότι η συσκευή Bluetooth είναι ανοιχτή και κοντά.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.associate(request, mainExecutor, callback)
            } else {
                @Suppress("DEPRECATION")
                cdm.associate(request, callback, Handler(Looper.getMainLooper()))
            }
        } catch (_: Throwable) {
            Toast.makeText(this, "Αδυναμία έναρξης αυτόματης αναγνώρισης συσκευής.", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchCompanionConsent(intentSender: IntentSender) {
        try {
            @Suppress("DEPRECATION")
            startIntentSenderForResult(intentSender, REQ_COMPANION, null, 0, 0, 0)
        } catch (_: IntentSender.SendIntentException) {
            Toast.makeText(this, "Αποτυχία ανοίγματος παραθύρου επιλογής συσκευής.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun onCompanionAssociated(address: String?, displayName: String?) {
        val cleanAddr = address?.trim()?.uppercase(Locale.ROOT)
        if (cleanAddr.isNullOrBlank()) return

        val finalName = displayName?.takeIf { it.isNotBlank() } ?: prefs.getCarBtName() ?: cleanAddr
        prefs.setCarBtDevice(cleanAddr, finalName)
        prefs.setTrackingEnabled(true)
        CompanionHelper.startObserving(this, cleanAddr)
        MaintenanceAlarmScheduler.syncSchedule(this)
        CarConnectionHandler.startIfCarAlreadyConnected(this)
        refreshAllUi()
        Toast.makeText(
            this,
            "Συνδέθηκε το $finalName! Η εφαρμογή θα ξυπνάει αυτόματα μόλις μπαίνετε στο αυτοκίνητο.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun onAutoTrackingToggled(enabled: Boolean) {
        if (enabled) {
            if (!PermissionHelper.hasFineLocation(this)) {
                prefs.setTrackingEnabled(false)
                renderTrackingSection()
                lastPermissionNotice = "Χρειάζεται άδεια ακριβούς τοποθεσίας (GPS) για αυτόματη καταγραφή."
                prefs.setPermissionsCardHidden(false)
                renderPermissionsSection()
                requestMissingRuntimePermissions()
                return
            }
            prefs.setTrackingEnabled(true)
            CompanionHelper.syncObservation(this)
            MaintenanceAlarmScheduler.syncSchedule(this)
            if (!PermissionHelper.isReadyForSilentAutoStart(this)) {
                prefs.setPermissionsCardHidden(false)
            }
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
            lastPermissionNotice = "Χρειάζεται άδεια ακριβούς τοποθεσίας για να μετρήσει η διαδρομή με GPS."
            prefs.setPermissionsCardHidden(false)
            renderPermissionsSection()
            requestMissingRuntimePermissions()
            return
        }
        val started = TrackingService.startSafely(this, TrackingService.ACTION_MANUAL_START)
        if (!started) {
            Toast.makeText(
                this,
                "Αδυναμία έναρξης καταγραφής GPS. Ελέγξτε τις άδειες τοποθεσίας.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun onManualStopClicked() {
        if (!TrackingState.current.serviceRunning) {
            Toast.makeText(this, "Η καταγραφή είναι ήδη σταματημένη.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startService(
                Intent(this, TrackingService::class.java).setAction(TrackingService.ACTION_STOP_DRIVE)
            )
        } catch (_: Exception) {
            TrackingService.stop(this)
        }
    }

    private fun requestIgnoreBatteryOptimizations() {
        if (PermissionHelper.isIgnoringBatteryOptimizations(this)) {
            prefs.setLastAutoStartIssue(null)
            renderPermissionsSection()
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
            renderPermissionsSection()
            return
        }
        UiTheme.dialogBuilder(this, palette)
            .setTitle("Τοποθεσία «Να επιτρέπεται πάντα»")
            .setMessage(
                "Για να ξεκινάει αυτόματα η καταγραφή GPS μόλις συνδεθεί το Bluetooth (χωρίς να ανοίγετε την εφαρμογή), " +
                    "το Android ζητά την επιλογή «Να επιτρέπεται πάντα».\n\n" +
                    "Εκτός αυτοκινήτου δεν καταναλώνει καθόλου μπαταρία (0%)."
            )
            .setPositiveButton("Συνέχεια") { _, _ ->
                try {
                    requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), REQ_BG_LOCATION)
                } catch (_: Throwable) {
                    openAppSettings()
                }
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    private fun requestMissingRuntimePermissions() {
        val missing = PermissionHelper.missingRuntimePermissions(this)
        if (missing.isEmpty()) {
            lastPermissionNotice = null
            renderPermissionsSection()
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
        private const val STATE_CURRENT_TAB = "state_current_tab"
        private const val STATE_SERVICE_SUB_TAB = "state_service_sub_tab"
        private const val STATE_TRIPS_SUB_TAB = "state_trips_sub_tab"
        private const val STATE_BOOK_SUB_TAB = "state_book_sub_tab"
        private const val STATE_TRIP_CHART_MODE = "state_trip_chart_mode"
        private const val STATE_TRIP_ANCHOR_DAY = "state_trip_anchor_day"
        private const val STATE_TRIP_HISTORY_SCOPE = "state_trip_history_scope"
        private const val REQ_PERMISSIONS = 101
        private const val REQ_COMPANION = 102
        private const val REQ_EXPORT_BACKUP = 103
        private const val REQ_IMPORT_BACKUP = 104
        private const val REQ_BG_LOCATION = 105
    }
}
