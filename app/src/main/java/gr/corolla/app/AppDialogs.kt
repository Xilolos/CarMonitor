package gr.corolla.app

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object AppDialogs {

    private val OIL_GRADE_CHIPS = listOf("5W-30", "5W-40", "0W-20", "0W-30", "10W-40", "5W-20")

    fun showConfirmSheet(
        activity: Activity,
        p: ThemePalette,
        title: String,
        message: String,
        confirmLabel: String,
        cancelLabel: String = "Ακύρωση",
        danger: Boolean = false,
        anchor: View? = null,
        onConfirm: () -> Unit
    ) {
        AppSheet.show(
            activity = activity,
            p = p,
            title = title,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(TextView(activity).apply {
                    text = message
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
                })
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, cancelLabel).apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, confirmLabel, primary = !danger, danger = danger).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onConfirm()
                    }
                })
            }
        )
    }

    fun showEditOdometerDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val current = prefs.getOdometerKm()
        val initialKm = if (prefs.isOdometerInitialized() || current >= 0.5) current else 0.0
        lateinit var drum: TactileControls.OdometerDrumController

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Χιλιόμετρα καντράν",
            subtitle = "Κυλήστε τους τροχούς ή πατήστε ⌨ για πληκτρολόγηση",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                drum = TactileControls.createOdometerDrumPicker(
                    context = activity,
                    p = p,
                    initialKm = initialKm
                )
                body.addView(drum.view)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val value = drum.getKm()
                        prefs.setOdometerKm(value)
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showGlobalLeadDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        lateinit var ruler: TactileControls.RulerFieldController
        AppSheet.show(
            activity = activity,
            p = p,
            title = "Προειδοποίηση σέρβις",
            subtitle = "Πόσα km πριν τη λήξη να ειδοποιεί προεπιλεγμένα",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                ruler = TactileControls.createRulerField(
                    context = activity,
                    p = p,
                    label = "Όριο προειδοποίησης",
                    min = 250,
                    max = 5000,
                    step = 250,
                    majorEvery = 4,
                    initial = prefs.getGlobalLeadKm().coerceIn(250, 5000),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { TactileControls.formatCompactKm(it) },
                    presets = listOf(500, 1000, 1500, 2000, 3000)
                )
                body.addView(ruler.view)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val v = ruler.getValue().coerceAtLeast(1)
                        prefs.setGlobalLeadKm(v)
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showMarkDoneDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        item: MaintenanceItem,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val odo = prefs.getOdometerKm().roundToLong().toDouble()
        val today = LocalDate.now().toEpochDay()
        val recentWorkshops = recentWorkshopsFromLog(prefs)

        lateinit var costRuler: TactileControls.RulerFieldController
        val workshopInput = TactileControls.createStyledInput(activity, p, "Συνεργείο (προαιρετικό)")
        val noteInput = TactileControls.createStyledInput(activity, p, "Σημείωση (προαιρετικό, π.χ. 5W-30)")

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Έγινε: ${item.name}",
            subtitle = "${MaintenanceEvaluator.formatKmWhole(odo)} • ${MaintenanceEvaluator.formatDate(today)}",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                costRuler = TactileControls.createRulerField(
                    context = activity,
                    p = p,
                    label = "Κόστος (€) — προαιρετικό",
                    min = 0,
                    max = 2000,
                    step = 5,
                    majorEvery = 10,
                    initial = 0,
                    formatReadout = { if (it == 0) "Χωρίς κόστος" else "$it €" },
                    formatTick = { "${it}€" },
                    presets = listOf(0, 40, 60, 80, 120, 200, 350),
                    presetFormatter = { if (it == 0) "0 €" else "$it €" },
                    allowDecimalExact = true
                )
                body.addView(costRuler.view)

                body.addView(fieldLabel(activity, p, "Συνεργείο (προαιρετικό)"))
                if (recentWorkshops.isNotEmpty()) {
                    body.addView(TactileControls.createChipStrip(activity, p, recentWorkshops) { idx ->
                        workshopInput.setText(recentWorkshops[idx])
                    }.apply {
                        layoutParams = bottomMarginLp(activity, 8)
                    })
                }
                body.addView(workshopInput)

                body.addView(fieldLabel(activity, p, "Σημείωση για το βιβλίο σέρβις"))
                if (item.id == "engine_oil" || item.name.lowercase(Locale.ROOT).contains("λάδ")) {
                    body.addView(TactileControls.createChipStrip(activity, p, OIL_GRADE_CHIPS) { idx ->
                        noteInput.setText(OIL_GRADE_CHIPS[idx])
                    }.apply {
                        layoutParams = bottomMarginLp(activity, 8)
                    })
                }
                body.addView(noteInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Ναι, έγινε", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val prevItem = item
                        prefs.markItemDone(item.id, odo, today)
                        val cost = costRuler.getOptionalExactDouble()?.takeIf { it > 0.0 }
                        val logId = UUID.randomUUID().toString()
                        prefs.upsertServiceLog(
                            ServiceLogEntry(
                                id = logId,
                                epochDay = today,
                                odometerKm = odo,
                                title = item.name,
                                costEur = cost,
                                workshop = workshopInput.text?.toString()?.trim().orEmpty(),
                                note = noteInput.text?.toString()?.trim().orEmpty()
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext, today) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                        AppSnackbar.show(activity, p, "Καταχωρήθηκε: ${item.name}", "Αναίρεση") {
                            prefs.upsertItem(prevItem)
                            prefs.deleteServiceLog(logId)
                            onChanged()
                        }
                    }
                })
            }
        )
    }

    fun showItemEditorDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        existing: MaintenanceItem?,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val nameInput = TactileControls.createStyledInput(
            activity, p, "Όνομα εργασίας (π.χ. Λάδια κινητήρα)", existing?.name.orEmpty()
        )
        var useKm = existing == null || existing.intervalKm != null
        var useMonths = existing == null || existing.intervalMonths != null
        var selectedEpochDay: Long? = existing?.lastDoneDateEpochDay
        var lastKmSet = existing?.lastDoneKm != null
        var useCustomLead = existing?.leadKmOverride != null

        lateinit var kmRuler: TactileControls.RulerFieldController
        lateinit var monthsStepper: TactileControls.StepperController<Int>
        lateinit var lastKmDrum: TactileControls.OdometerDrumController
        lateinit var leadRuler: TactileControls.RulerFieldController

        AppSheet.show(
            activity = activity,
            p = p,
            title = if (existing == null) "Νέα συντήρηση" else "Επεξεργασία συντήρησης",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(fieldLabel(activity, p, "Όνομα εργασίας"))
                body.addView(nameInput)

                // Interval km toggle + ruler
                val kmBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                kmRuler = TactileControls.createRulerField(
                    context = activity,
                    p = p,
                    label = "Κάθε πόσα km",
                    min = 1000,
                    max = 120000,
                    step = 1000,
                    majorEvery = 10,
                    initial = (existing?.intervalKm ?: 15000).coerceIn(1000, 120000),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { TactileControls.formatCompactKm(it) },
                    presets = listOf(10000, 15000, 20000, 30000, 60000, 90000)
                )
                kmBox.addView(kmRuler.view)
                kmBox.visibility = if (useKm) View.VISIBLE else View.GONE
                body.addView(makeSwitchRow(activity, p, "Διάστημα σε χιλιόμετρα (km)", useKm) { checked ->
                    useKm = checked
                    kmBox.visibility = if (checked) View.VISIBLE else View.GONE
                })
                body.addView(kmBox)

                // Interval months toggle + stepper
                val monthsBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                monthsStepper = TactileControls.createIntStepper(
                    context = activity,
                    p = p,
                    label = "Κάθε πόσους μήνες",
                    min = 1,
                    max = 120,
                    step = 1,
                    initial = (existing?.intervalMonths ?: 12).coerceIn(1, 120),
                    formatValue = { m -> if (m == 1) "1 μήνα" else "$m μήνες" },
                    presets = listOf(6, 12, 24, 36, 48, 120),
                    presetFormatter = { m -> if (m == 120) "10 έτη" else "$m μ." }
                )
                monthsBox.addView(monthsStepper.view)
                monthsBox.visibility = if (useMonths) View.VISIBLE else View.GONE
                body.addView(makeSwitchRow(activity, p, "Διάστημα σε μήνες", useMonths) { checked ->
                    useMonths = checked
                    monthsBox.visibility = if (checked) View.VISIBLE else View.GONE
                })
                body.addView(monthsBox)

                // Last done km expandable drum
                val lastKmBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = if (lastKmSet) View.VISIBLE else View.GONE
                }
                lastKmDrum = TactileControls.createOdometerDrumPicker(
                    context = activity,
                    p = p,
                    initialKm = existing?.lastDoneKm ?: prefs.getOdometerKm(),
                    titleLabel = "ΧΙΛΙΟΜΕΤΡΑ ΤΕΛΕΥΤΑΙΑΣ ΦΟΡΑΣ",
                    wheelHeightDp = 104
                )
                lastKmBox.addView(lastKmDrum.view)
                lastKmBox.addView(UiTheme.createButton(activity, p, "Βάλε τρέχοντα km (${MaintenanceEvaluator.formatKmWhole(prefs.getOdometerKm())})").apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = UiTheme.dp(activity, 8) }
                    setOnClickListener {
                        lastKmDrum.setKm(prefs.getOdometerKm())
                        AppMotion.tickHaptic(this)
                    }
                })
                body.addView(makeSwitchRow(activity, p, "Έχει γίνει ήδη (χιλιόμετρα)", lastKmSet) { checked ->
                    lastKmSet = checked
                    lastKmBox.visibility = if (checked) View.VISIBLE else View.GONE
                })
                body.addView(lastKmBox)

                // Last done date
                body.addView(fieldLabel(activity, p, "Ημερομηνία τελευταίας συντήρησης"))
                body.addView(datePickerRow(activity, p, selectedEpochDay) { picked -> selectedEpochDay = picked })

                // Custom lead km
                val leadBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = if (useCustomLead) View.VISIBLE else View.GONE
                }
                leadRuler = TactileControls.createRulerField(
                    context = activity,
                    p = p,
                    label = "Προειδοποίηση km πριν",
                    min = 250,
                    max = 5000,
                    step = 250,
                    majorEvery = 4,
                    initial = (existing?.leadKmOverride ?: prefs.getGlobalLeadKm()).coerceIn(250, 5000),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { TactileControls.formatCompactKm(it) },
                    presets = listOf(500, 1000, 1500, 2000)
                )
                leadBox.addView(leadRuler.view)
                body.addView(makeSwitchRow(activity, p, "Ειδικό όριο ειδοποίησης (km)", useCustomLead) { checked ->
                    useCustomLead = checked
                    leadBox.visibility = if (checked) View.VISIBLE else View.GONE
                })
                body.addView(leadBox)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val name = nameInput.text?.toString()?.trim().orEmpty()
                        if (name.isEmpty()) {
                            handle.showError("Συμπληρώστε το όνομα της εργασίας.")
                            return@setOnClickListener
                        }
                        if (!useKm && !useMonths) {
                            handle.showError("Ενεργοποιήστε τουλάχιστον km ή μήνες.")
                            return@setOnClickListener
                        }
                        prefs.upsertItem(
                            MaintenanceItem(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                name = name,
                                intervalKm = if (useKm) kmRuler.getValue() else null,
                                intervalMonths = if (useMonths) monthsStepper.getValue() else null,
                                lastDoneKm = if (lastKmSet) lastKmDrum.getKm() else null,
                                lastDoneDateEpochDay = selectedEpochDay,
                                leadKmOverride = if (useCustomLead) leadRuler.getValue() else null,
                                notifiedSoonCycleKey = null,
                                notifiedOverdueCycleKey = null
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showCustomCheckActionsSheet(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        eval: CustomCheckEvaluation,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val (statusColor, _) = UiTheme.statusColors(p, eval.status)
        val odo = prefs.getOdometerKm().roundToLong().toDouble()
        val today = LocalDate.now().toEpochDay()

        AppSheet.show(
            activity = activity,
            p = p,
            title = eval.check.name,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, handle ->
                body.addView(statusBannerRow(activity, p, statusColor, "${MaintenanceEvaluator.formatStatusLabel(eval.status)} • ${MaintenanceEvaluator.formatCustomCheckRemaining(eval)}"))
                val lines = ArrayList<String>()
                lines.add(MaintenanceEvaluator.formatCustomCheckInterval(eval.check))
                val lastParts = listOfNotNull(
                    eval.check.lastCheckKm?.let { MaintenanceEvaluator.formatKmWhole(it) },
                    eval.check.lastCheckEpochDay?.let { MaintenanceEvaluator.formatDate(it) }
                )
                if (lastParts.isNotEmpty()) lines.add("Τελευταίος έλεγχος: ${lastParts.joinToString(" • ")}")
                if (eval.check.note.isNotBlank()) lines.add(eval.check.note)
                body.addView(metaBlock(activity, p, lines.joinToString("\n")))

                body.addView(actionButton(activity, p, "Έλεγχος OK (τώρα)", primary = true) {
                    val prev = eval.check
                    prefs.markCustomCheckDone(prev.id, odo, today)
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext, today) }
                    AppMotion.confirmHaptic(it)
                    handle.dismiss()
                    onChanged()
                    AppSnackbar.show(activity, p, "Καταχωρήθηκε έλεγχος: ${prev.name}", "Αναίρεση") {
                        prefs.upsertCustomCheck(prev)
                        onChanged()
                    }
                })
                body.addView(actionButton(activity, p, "Επεξεργασία ελέγχου") {
                    handle.dismiss()
                    showCustomCheckEditorSheet(activity, p, prefs, eval.check, anchor, onChanged)
                })
                body.addView(actionButton(activity, p, "Διαγραφή", softDanger = true, bottomMarginDp = 0) {
                    val prev = eval.check
                    prefs.deleteCustomCheck(prev.id)
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext, today) }
                    handle.dismiss()
                    onChanged()
                    AppSnackbar.show(activity, p, "Διαγράφηκε: ${prev.name}", "Αναίρεση") {
                        prefs.upsertCustomCheck(prev)
                        onChanged()
                    }
                })
            }
        )
    }

    fun showCustomCheckEditorSheet(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        existing: CustomCheckItem?,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val nameInput = TactileControls.createStyledInput(
            activity, p, "π.χ. Πίεση ελαστικών", existing?.name.orEmpty()
        )
        val noteInput = TactileControls.createStyledInput(
            activity, p, "π.χ. 2.2 bar εμπρός / 2.1 bar πίσω", existing?.note.orEmpty()
        )
        var useKm = existing?.intervalKm != null
        var useDays = existing == null || existing.intervalDays != null

        lateinit var kmRuler: TactileControls.RulerFieldController
        lateinit var daysStepper: TactileControls.StepperController<Int>

        AppSheet.show(
            activity = activity,
            p = p,
            title = if (existing == null) "Νέος έλεγχος" else "Επεξεργασία ελέγχου",
            subtitle = "Προσθέστε όσους περιοδικούς ελέγχους θέλετε",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                if (existing == null) {
                    body.addView(fieldLabel(activity, p, "Έτοιμα πρότυπα (1 πάτημα)"))
                    val presetNames = CustomCheckPresets.ALL.map { it.name }
                    val kmBoxRef = arrayOfNulls<View>(1)
                    val daysBoxRef = arrayOfNulls<View>(1)
                    val kmSwRef = arrayOfNulls<Switch>(1)
                    val daysSwRef = arrayOfNulls<Switch>(1)

                    body.addView(TactileControls.createChipStrip(activity, p, presetNames) { idx ->
                        val preset = CustomCheckPresets.ALL[idx]
                        nameInput.setText(preset.name)
                        nameInput.setSelection(preset.name.length)
                        useKm = preset.intervalKm != null
                        kmSwRef[0]?.isChecked = useKm
                        kmBoxRef[0]?.visibility = if (useKm) View.VISIBLE else View.GONE
                        preset.intervalKm?.let { kmRuler.setValue(it) }

                        useDays = preset.intervalDays != null
                        daysSwRef[0]?.isChecked = useDays
                        daysBoxRef[0]?.visibility = if (useDays) View.VISIBLE else View.GONE
                        preset.intervalDays?.let { daysStepper.setValue(it) }
                    }.apply { layoutParams = bottomMarginLp(activity, 8) })

                    body.addView(fieldLabel(activity, p, "Όνομα ελέγχου"))
                    body.addView(nameInput)

                    val kmBox = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        visibility = if (useKm) View.VISIBLE else View.GONE
                    }
                    kmRuler = TactileControls.createRulerField(
                        context = activity, p = p, label = "Κάθε πόσα km",
                        min = 250, max = 20000, step = 250, majorEvery = 8,
                        initial = 2000,
                        formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                        formatTick = { TactileControls.formatCompactKm(it) },
                        presets = listOf(1000, 2000, 3000, 5000, 10000)
                    )
                    kmBox.addView(kmRuler.view)
                    kmBoxRef[0] = kmBox
                    val (kmRow, kmSw) = makeSwitchRowPair(activity, p, "Επανάληψη ανά χιλιόμετρα (km)", useKm) { checked ->
                        useKm = checked
                        kmBox.visibility = if (checked) View.VISIBLE else View.GONE
                    }
                    kmSwRef[0] = kmSw
                    body.addView(kmRow)
                    body.addView(kmBox)

                    val daysBox = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        visibility = if (useDays) View.VISIBLE else View.GONE
                    }
                    daysStepper = TactileControls.createIntStepper(
                        context = activity, p = p, label = "Κάθε πόσες ημέρες",
                        min = 1, max = 365, step = 1,
                        initial = 30,
                        formatValue = { d -> if (d == 1) "1 ημέρα" else "$d ημέρες" },
                        presets = listOf(7, 15, 30, 60, 90, 180),
                        presetFormatter = { d -> "$d ημ." }
                    )
                    daysBox.addView(daysStepper.view)
                    daysBoxRef[0] = daysBox
                    val (daysRow, daysSw) = makeSwitchRowPair(activity, p, "Επανάληψη ανά ημέρες", useDays) { checked ->
                        useDays = checked
                        daysBox.visibility = if (checked) View.VISIBLE else View.GONE
                    }
                    daysSwRef[0] = daysSw
                    body.addView(daysRow)
                    body.addView(daysBox)
                } else {
                    body.addView(fieldLabel(activity, p, "Όνομα ελέγχου"))
                    body.addView(nameInput)

                    val kmBox = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        visibility = if (useKm) View.VISIBLE else View.GONE
                    }
                    kmRuler = TactileControls.createRulerField(
                        context = activity, p = p, label = "Κάθε πόσα km",
                        min = 250, max = 20000, step = 250, majorEvery = 8,
                        initial = (existing.intervalKm ?: 2000).coerceIn(250, 20000),
                        formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                        formatTick = { TactileControls.formatCompactKm(it) },
                        presets = listOf(1000, 2000, 3000, 5000, 10000)
                    )
                    kmBox.addView(kmRuler.view)
                    body.addView(makeSwitchRow(activity, p, "Επανάληψη ανά χιλιόμετρα (km)", useKm) { checked ->
                        useKm = checked
                        kmBox.visibility = if (checked) View.VISIBLE else View.GONE
                    })
                    body.addView(kmBox)

                    val daysBox = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        visibility = if (useDays) View.VISIBLE else View.GONE
                    }
                    daysStepper = TactileControls.createIntStepper(
                        context = activity, p = p, label = "Κάθε πόσες ημέρες",
                        min = 1, max = 365, step = 1,
                        initial = (existing.intervalDays ?: 30).coerceIn(1, 365),
                        formatValue = { d -> if (d == 1) "1 ημέρα" else "$d ημέρες" },
                        presets = listOf(7, 15, 30, 60, 90, 180),
                        presetFormatter = { d -> "$d ημ." }
                    )
                    daysBox.addView(daysStepper.view)
                    body.addView(makeSwitchRow(activity, p, "Επανάληψη ανά ημέρες", useDays) { checked ->
                        useDays = checked
                        daysBox.visibility = if (checked) View.VISIBLE else View.GONE
                    })
                    body.addView(daysBox)
                }

                body.addView(fieldLabel(activity, p, "Σημείωση (προαιρετικό)"))
                body.addView(noteInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val name = nameInput.text?.toString()?.trim().orEmpty()
                        if (name.isEmpty()) {
                            handle.showError("Συμπληρώστε το όνομα του ελέγχου.")
                            return@setOnClickListener
                        }
                        if (!useKm && !useDays) {
                            handle.showError("Ενεργοποιήστε τουλάχιστον km ή ημέρες.")
                            return@setOnClickListener
                        }
                        prefs.upsertCustomCheck(
                            CustomCheckItem(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                name = name,
                                intervalKm = if (useKm) kmRuler.getValue() else null,
                                intervalDays = if (useDays) daysStepper.getValue() else null,
                                lastCheckKm = existing?.lastCheckKm,
                                lastCheckEpochDay = existing?.lastCheckEpochDay,
                                note = noteInput.text?.toString()?.trim().orEmpty(),
                                notifiedSoonCycleKey = null,
                                notifiedOverdueCycleKey = null
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showOilSettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val curr = prefs.getOilCheckState()
        lateinit var ruler: TactileControls.RulerFieldController
        AppSheet.show(
            activity = activity,
            p = p,
            title = "Διάστημα ελέγχου λαδιού",
            subtitle = "Υπενθύμιση για έλεγχο δείκτη λαδιού",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                ruler = TactileControls.createRulerField(
                    context = activity, p = p, label = "Κάθε πόσα km",
                    min = 250, max = 5000, step = 250, majorEvery = 4,
                    initial = curr.intervalKm.coerceIn(250, 5000),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { TactileControls.formatCompactKm(it) },
                    presets = listOf(1000, 1500, 2000, 3000)
                )
                body.addView(ruler.view)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        prefs.saveOilCheckState(curr.copy(intervalKm = ruler.getValue(), notifiedCycleKey = null))
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showOilTopUpDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        lateinit var litersStepper: TactileControls.StepperController<Double>
        val noteInput = TactileControls.createStyledInput(activity, p, "Σημείωση (προαιρετικό, π.χ. 5W-30)")

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Συμπλήρωμα λαδιού",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                litersStepper = TactileControls.createDoubleStepper(
                    context = activity, p = p, label = "Ποσότητα λαδιού",
                    minTenths = 1, maxTenths = 50, stepTenths = 1,
                    initial = 0.5,
                    formatValue = { MaintenanceEvaluator.formatLiters(it) },
                    presets = listOf(0.2, 0.5, 0.8, 1.0, 1.5),
                    presetFormatter = { MaintenanceEvaluator.formatLiters(it) }
                )
                body.addView(litersStepper.view)

                body.addView(fieldLabel(activity, p, "Τύπος λαδιού / σημείωση"))
                body.addView(TactileControls.createChipStrip(activity, p, OIL_GRADE_CHIPS) { idx ->
                    noteInput.setText(OIL_GRADE_CHIPS[idx])
                }.apply { layoutParams = bottomMarginLp(activity, 8) })
                body.addView(noteInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Καταχώρηση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val prevState = prefs.getOilCheckState()
                        val liters = litersStepper.getValue()
                        val odo = prefs.getOdometerKm().roundToLong().toDouble()
                        val today = LocalDate.now().toEpochDay()
                        prefs.recordOilCheck(
                            currentKm = odo,
                            todayEpochDay = today,
                            litersAdded = liters,
                            note = noteInput.text?.toString()?.trim().orEmpty()
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext, today) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                        AppSnackbar.show(activity, p, "Προστέθηκαν ${MaintenanceEvaluator.formatLiters(liters)} λάδι", "Αναίρεση") {
                            prefs.saveOilCheckState(prevState)
                            onChanged()
                        }
                    }
                })
            }
        )
    }

    fun showTiresSettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val state = prefs.getTireBatteryState()
        var notifyEnabled = state.tireReplacementNotifyEnabled
        var tireDate: Long? = state.tireInstallEpochDay
        var installKmSet = state.tireInstallKm != null
        var rotKmSet = state.tireLastRotationKm != null
        val noteInput = TactileControls.createStyledInput(activity, p, "Μάρκα / διάσταση (προαιρετικό)", state.tireNote)

        lateinit var installDrum: TactileControls.OdometerDrumController
        lateinit var rotDrum: TactileControls.OdometerDrumController
        lateinit var repIntervalRuler: TactileControls.RulerFieldController
        lateinit var repWarnRuler: TactileControls.RulerFieldController
        lateinit var maxYearsStepper: TactileControls.StepperController<Int>

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Ρυθμίσεις Ελαστικών",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(makeSwitchRow(activity, p, "Ειδοποίηση για αλλαγή ελαστικών", notifyEnabled) {
                    notifyEnabled = it
                })

                val installBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = if (installKmSet) View.VISIBLE else View.GONE
                }
                installDrum = TactileControls.createOdometerDrumPicker(
                    activity, p, state.tireInstallKm ?: prefs.getOdometerKm(),
                    "ΧΙΛΙΟΜΕΤΡΑ ΤΟΠΟΘΕΤΗΣΗΣ", wheelHeightDp = 100
                )
                installBox.addView(installDrum.view)
                installBox.addView(UiTheme.createButton(activity, p, "Βάλε τρέχοντα km").apply {
                    layoutParams = topMarginLp(activity, 8)
                    setOnClickListener { installDrum.setKm(prefs.getOdometerKm()) }
                })
                body.addView(makeSwitchRow(activity, p, "Καταχωρημένα km τοποθέτησης", installKmSet) {
                    installKmSet = it
                    installBox.visibility = if (it) View.VISIBLE else View.GONE
                })
                body.addView(installBox)

                body.addView(fieldLabel(activity, p, "Ημερομηνία τοποθέτησης"))
                body.addView(datePickerRow(activity, p, tireDate) { tireDate = it })

                val rotBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = if (rotKmSet) View.VISIBLE else View.GONE
                }
                rotDrum = TactileControls.createOdometerDrumPicker(
                    activity, p, state.tireLastRotationKm ?: prefs.getOdometerKm(),
                    "ΤΕΛΕΥΤΑΙΑ ΕΝΑΛΛΑΓΗ", wheelHeightDp = 100
                )
                rotBox.addView(rotDrum.view)
                rotBox.addView(UiTheme.createButton(activity, p, "Βάλε τρέχοντα km").apply {
                    layoutParams = topMarginLp(activity, 8)
                    setOnClickListener { rotDrum.setKm(prefs.getOdometerKm()) }
                })
                body.addView(makeSwitchRow(activity, p, "Τελευταία εναλλαγή μπρος-πίσω", rotKmSet) {
                    rotKmSet = it
                    rotBox.visibility = if (it) View.VISIBLE else View.GONE
                })
                body.addView(rotBox)

                repIntervalRuler = TactileControls.createRulerField(
                    activity, p, "Όριο αλλαγής σετ (km)",
                    min = 15000, max = 100000, step = 1000, majorEvery = 10,
                    initial = state.tireReplacementIntervalKm.coerceIn(15000, 100000),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { TactileControls.formatCompactKm(it) },
                    presets = listOf(30000, 40000, 50000, 60000, 70000)
                )
                body.addView(repIntervalRuler.view)

                repWarnRuler = TactileControls.createRulerField(
                    activity, p, "Ειδοποίηση πριν από (km)",
                    min = 500, max = 15000, step = 500, majorEvery = 5,
                    initial = state.tireReplacementWarnKm.coerceIn(500, 15000),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { TactileControls.formatCompactKm(it) },
                    presets = listOf(2000, 3000, 5000, 8000)
                )
                body.addView(repWarnRuler.view)

                maxYearsStepper = TactileControls.createIntStepper(
                    activity, p, "Μέγιστη ηλικία ελαστικών",
                    min = 2, max = 10, step = 1,
                    initial = state.tireReplacementMaxYears.coerceIn(2, 10),
                    formatValue = { y -> "$y έτη" },
                    presets = listOf(4, 5, 6, 7)
                )
                body.addView(maxYearsStepper.view)

                body.addView(fieldLabel(activity, p, "Μάρκα / διάσταση"))
                body.addView(noteInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val intervalKm = repIntervalRuler.getValue()
                        val warnKm = repWarnRuler.getValue().coerceAtMost(intervalKm - 500)
                        val latest = prefs.getTireBatteryState()
                        prefs.saveTireBatteryState(
                            latest.copy(
                                tireInstallKm = if (installKmSet) installDrum.getKm() else null,
                                tireInstallEpochDay = tireDate,
                                tireLastRotationKm = if (rotKmSet) rotDrum.getKm() else null,
                                tireNote = noteInput.text?.toString()?.trim().orEmpty(),
                                tireNotifiedCycleKey = null,
                                tireReplacementIntervalKm = intervalKm,
                                tireReplacementWarnKm = warnKm.coerceAtLeast(500),
                                tireReplacementMaxYears = maxYearsStepper.getValue(),
                                tireReplacementNotifyEnabled = notifyEnabled,
                                tireReplaceNotifiedSoonKey = null,
                                tireReplaceNotifiedOverdueKey = null
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showGarageSwitcherSheet(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onSwitchVehicle: (String) -> Unit,
        onAddVehicle: () -> Unit,
        onOpenVehicleInfo: () -> Unit
    ) {
        val summaries = prefs.getGarageSummaries(LocalDate.now().toEpochDay())
        val subtitle = if (summaries.size == 1) {
            "1 όχημα • Προσθέστε και δεύτερο ανεξάρτητο όχημα"
        } else {
            "${summaries.size} ανεξάρτητα οχήματα • Πατήστε για εναλλαγή"
        }

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Τα οχήματά μου",
            subtitle = subtitle,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, handle ->
                val listGroup = UiTheme.createGroupedSurface(activity, p, bottomMarginDp = 12)
                summaries.forEachIndexed { idx, s ->
                    if (idx > 0) listGroup.addView(UiTheme.insetDivider(activity, p, startMarginDp = 16))
                    val carAccent = UiTheme.resolvePalette(p.isDark, s.appearance).accent
                    val alerts = buildList {
                        if (s.overdueCount > 0) add("${s.overdueCount} εκπρόθ.")
                        if (s.soonCount > 0) add("${s.soonCount} σύντομα")
                    }.joinToString(" • ")
                    val baseSub = "${s.profile.subtitleLine()} • ${s.appearance.odometerStyle.label} • ${MaintenanceEvaluator.formatKmWhole(s.odometerKm)}"
                    val subLine = if (alerts.isNotEmpty()) "$baseSub\n$alerts" else baseSub

                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        isFocusable = true
                        minimumHeight = UiTheme.dp(activity, 60)
                        background = UiTheme.rippleBg(activity, if (s.isActive) p.accentSoftBg else android.graphics.Color.TRANSPARENT, 0)
                        setPadding(
                            UiTheme.dp(activity, 14),
                            UiTheme.dp(activity, 12),
                            UiTheme.dp(activity, 14),
                            UiTheme.dp(activity, 12)
                        )
                        setOnClickListener {
                            if (s.isActive) {
                                handle.dismiss()
                            } else {
                                AppMotion.confirmHaptic(this)
                                handle.dismiss()
                                onSwitchVehicle(s.id)
                            }
                        }
                    }
                    row.addView(UiTheme.statusDot(activity, carAccent, 11))
                    val textCol = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = UiTheme.dp(activity, 8)
                        }
                    }
                    textCol.addView(TextView(activity).apply {
                        text = s.profile.resolvedDisplayName()
                        setTextColor(p.textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    textCol.addView(TextView(activity).apply {
                        text = subLine
                        setTextColor(if (s.overdueCount > 0) p.overdueColor else p.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
                        setPadding(0, UiTheme.dp(activity, 2), 0, 0)
                    })
                    row.addView(textCol)
                    if (s.isActive) {
                        row.addView(UiTheme.createBadge(activity, "Ενεργό", carAccent, p.cardBg))
                    } else {
                        row.addView(TextView(activity).apply {
                            text = "›"
                            setTextColor(p.textSecondary)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                        })
                    }
                    listGroup.addView(row)
                }
                body.addView(listGroup)

                body.addView(actionButton(activity, p, "+ Προσθήκη νέου αυτοκινήτου", primary = true) {
                    handle.dismiss()
                    onAddVehicle()
                })
                body.addView(actionButton(activity, p, "Στοιχεία & επεξεργασία τρέχοντος", bottomMarginDp = 0) {
                    handle.dismiss()
                    onOpenVehicleInfo()
                })
            }
        )
    }

    fun showAddVehicleSheet(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onVehicleCreated: (String) -> Unit
    ) {
        val currentApp = prefs.getAppAppearance()
        val allStyles = OdometerStyle.values().toList()
        var selectedOdoStyle = allStyles[(allStyles.indexOf(currentApp.odometerStyle) + 1) % allStyles.size]
        val allAccents = AccentPreset.values().toList()
        var selectedAccent = allAccents[(allAccents.indexOf(currentApp.accentPreset) + 1) % allAccents.size]
        var selectedFuel = FuelType.PETROL
        var selectedTiming = TimingType.CHAIN

        val maxYear = LocalDate.now().year.coerceAtLeast(2026)
        val years = Array(maxYear - 1979) { (maxYear - it).toString() }
        val initYearIdx = years.indexOf("2020").takeIf { it >= 0 } ?: 0

        val makeInput = TactileControls.createStyledInput(activity, p, "π.χ. Toyota, VW, Peugeot")
        val modelInput = TactileControls.createStyledInput(activity, p, "π.χ. Yaris, Golf, 208")
        val engineInput = TactileControls.createStyledInput(activity, p, "π.χ. 1.0 TSI, 1.5 Hybrid")
        lateinit var yearWheel: TactileControls.WheelPickerController
        lateinit var odoDrum: TactileControls.OdometerDrumController

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Νέο αυτοκίνητο",
            subtitle = "Ανεξάρτητα σέρβις, καντράν, διαδρομές & χρώμα",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(fieldLabel(activity, p, "Δημοφιλείς μάρκες"))
                val popularMakes = listOf("Toyota", "VW", "Peugeot", "Hyundai", "BMW", "Opel", "Ford", "Fiat", "Kia", "Mercedes", "Nissan", "Tesla")
                val makeChips = LinkedHashMap<String, TextView>()
                body.addView(buildChipGrid(activity, popularMakes, columns = 4) { makeName ->
                    makeSelectableChip(activity, p, makeName, false) {
                        makeInput.setText(makeName)
                        makeInput.setSelection(makeName.length)
                        makeChips.forEach { (name, tv) -> styleChip(activity, p, tv, name == makeName) }
                    }.also { makeChips[makeName] = it }
                })

                body.addView(fieldLabel(activity, p, "Μάρκα"))
                body.addView(makeInput)
                body.addView(fieldLabel(activity, p, "Μοντέλο"))
                body.addView(modelInput)

                yearWheel = TactileControls.createAlarmWheelPicker(
                    context = activity, p = p, label = "Έτος κυκλοφορίας",
                    displayValues = years, initialIndex = initYearIdx, wheelHeightDp = 104
                )
                body.addView(yearWheel.view)

                val schedulePreview = TextView(activity).apply {
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
                    background = UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
                    val pad = UiTheme.dp(activity, 10)
                    setPadding(pad, pad, pad, pad)
                    layoutParams = topMarginLp(activity, 4).apply { bottomMargin = UiTheme.dp(activity, 6) }
                }
                val fuelChips = mutableMapOf<FuelType, TextView>()
                val timingLabel = fieldLabel(activity, p, "Χρονισμός κινητήρα")
                val timingChips = mutableMapOf<TimingType, TextView>()
                lateinit var timingGrid: LinearLayout

                fun refreshFuelTiming() {
                    fuelChips.forEach { (ft, tv) -> styleChip(activity, p, tv, ft == selectedFuel) }
                    val isEv = selectedFuel == FuelType.ELECTRIC
                    timingLabel.visibility = if (isEv) View.GONE else View.VISIBLE
                    timingGrid.visibility = if (isEv) View.GONE else View.VISIBLE
                    if (isEv) selectedTiming = TimingType.NONE
                    else if (selectedTiming == TimingType.NONE) selectedTiming = TimingType.CHAIN
                    timingChips.forEach { (tt, tv) -> styleChip(activity, p, tv, tt == selectedTiming) }
                    schedulePreview.text = "Πρόγραμμα που θα δημιουργηθεί:\n${OnboardingLogic.buildSchedulePreviewSummary(selectedFuel, selectedTiming)}"
                }

                body.addView(fieldLabel(activity, p, "Τύπος καυσίμου"))
                body.addView(buildChipGrid(activity, FuelType.values().toList(), columns = 3) { ft ->
                    makeSelectableChip(activity, p, ft.shortLabel, ft == selectedFuel) {
                        selectedFuel = ft
                        refreshFuelTiming()
                    }.also { fuelChips[ft] = it }
                })
                timingGrid = buildChipGrid(activity, listOf(TimingType.CHAIN, TimingType.BELT), columns = 2) { tt ->
                    makeSelectableChip(activity, p, tt.label, tt == selectedTiming) {
                        selectedTiming = tt
                        refreshFuelTiming()
                    }.also { timingChips[tt] = it }
                }
                body.addView(timingLabel)
                body.addView(timingGrid)
                body.addView(schedulePreview)
                refreshFuelTiming()

                body.addView(fieldLabel(activity, p, "Κινητήρας (προαιρετικό)"))
                body.addView(engineInput)

                odoDrum = TactileControls.createOdometerDrumPicker(
                    activity, p, 0.0, "ΑΡΧΙΚΑ ΧΙΛΙΟΜΕΤΡΑ", wheelHeightDp = 104
                )
                body.addView(odoDrum.view.apply { layoutParams = topMarginLp(activity, 10) })

                body.addView(fieldLabel(activity, p, "Στυλ καντράν / οδομέτρου"))
                val styleChips = mutableMapOf<OdometerStyle, TextView>()
                body.addView(buildChipGrid(activity, allStyles, columns = 2) { style ->
                    makeSelectableChip(activity, p, style.label, style == selectedOdoStyle) {
                        selectedOdoStyle = style
                        styleChips.forEach { (st, tv) -> styleChip(activity, p, tv, st == selectedOdoStyle) }
                    }.also { styleChips[style] = it }
                })

                body.addView(fieldLabel(activity, p, "Χρώμα έμφασης (για αυτό το όχημα)"))
                val accentRows = mutableMapOf<AccentPreset, LinearLayout>()
                fun refreshAccents() {
                    accentRows.forEach { (preset, rowView) ->
                        val isSel = preset == selectedAccent
                        rowView.background = if (isSel) {
                            UiTheme.roundedRect(activity, p.accentSoftBg, 10, preset.colorInt, 2)
                        } else {
                            UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
                        }
                    }
                }
                body.addView(buildChipGrid(activity, allAccents, columns = 2) { preset ->
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        isFocusable = true
                        setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 9), UiTheme.dp(activity, 8), UiTheme.dp(activity, 9))
                        addView(UiTheme.statusDot(activity, preset.colorInt, 10))
                        addView(TextView(activity).apply {
                            text = preset.label
                            setTextColor(p.textPrimary)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            typeface = Typeface.DEFAULT_BOLD
                            maxLines = 1
                        })
                        setOnClickListener {
                            AppMotion.tickHaptic(this)
                            selectedAccent = preset
                            refreshAccents()
                        }
                    }.also { accentRows[preset] = it }
                })
                refreshAccents()
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Προσθήκη", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val make = makeInput.text?.toString()?.trim().orEmpty()
                        val model = modelInput.text?.toString()?.trim().orEmpty()
                        if (make.isEmpty() && model.isEmpty()) {
                            handle.showError("Συμπληρώστε τουλάχιστον μάρκα ή μοντέλο.")
                            return@setOnClickListener
                        }
                        val display = listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ")
                        val profile = VehicleProfile(
                            displayName = display,
                            make = make,
                            model = model,
                            modelSpec = display,
                            year = years[yearWheel.getValue()],
                            engine = engineInput.text?.toString()?.trim().orEmpty(),
                            fuelType = selectedFuel,
                            timingType = selectedTiming,
                            fuel = selectedFuel.label
                        )
                        val newAppearance = AppAppearance(
                            themeMode = currentApp.themeMode,
                            accentPreset = selectedAccent,
                            customAccentHex = null,
                            surfaceStyle = currentApp.surfaceStyle,
                            odometerStyle = selectedOdoStyle
                        )
                        val newId = prefs.addNewVehicle(
                            profile = profile,
                            initialOdometerKm = odoDrum.getKm(),
                            appearance = newAppearance,
                            activateImmediately = true
                        )
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onVehicleCreated(newId)
                    }
                })
            }
        )
    }

    fun showVehicleInfoDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onVehicleChanged: () -> Unit,
        onOpenAppearance: () -> Unit,
        onDeleteVehicle: (() -> Unit)? = null
    ) {
        val profile = prefs.getVehicleProfile()
        val canDelete = prefs.getAllVehicleIds().size > 1 && onDeleteVehicle != null
        AppSheet.show(
            activity = activity,
            p = p,
            title = profile.resolvedDisplayName(),
            subtitle = profile.subtitleLine(),
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, handle ->
                val specs = buildList {
                    if (profile.make.isNotBlank()) add("Μάρκα" to profile.make)
                    if (profile.model.isNotBlank()) add("Μοντέλο" to profile.model)
                    if (profile.year.isNotBlank()) add("Έτος" to profile.year)
                    add("Καύσιμο" to profile.effectiveFuelLabel())
                    if (profile.fuelType != FuelType.ELECTRIC) add("Χρονισμός" to profile.timingType.label)
                    if (profile.engine.isNotBlank()) add("Κινητήρας" to profile.engine)
                    if (profile.oilSpec.isNotBlank()) add("Λάδια" to profile.oilSpec)
                    if (profile.licensePlate.isNotBlank()) add("Πινακίδα" to profile.licensePlate)
                    if (profile.vin.isNotBlank()) add("VIN" to profile.vin)
                    add("Οδόμετρο" to MaintenanceEvaluator.formatKmWhole(prefs.getOdometerKm()))
                    add("Έκδοση" to "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • ${AppUpdater.currentChannel().label}")
                }
                specs.forEachIndexed { idx, (label, value) ->
                    if (idx > 0) body.addView(UiTheme.insetDivider(activity, p, startMarginDp = 0))
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, UiTheme.dp(activity, 8), 0, UiTheme.dp(activity, 8))
                    }
                    row.addView(TextView(activity).apply {
                        text = label
                        setTextColor(p.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    row.addView(TextView(activity).apply {
                        text = value
                        setTextColor(p.textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    body.addView(row)
                }

                body.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(1, UiTheme.dp(activity, 12)) })
                body.addView(actionButton(activity, p, "Επεξεργασία οχήματος", primary = true) {
                    handle.dismiss()
                    showEditVehicleProfileDialog(activity, p, prefs, anchor, onVehicleChanged)
                })
                body.addView(actionButton(activity, p, "Στυλ οδομέτρου & εμφάνιση") {
                    handle.dismiss()
                    onOpenAppearance()
                })
                body.addView(actionButton(activity, p, "Οδηγός νέου οχήματος", bottomMarginDp = if (canDelete) 8 else 0) {
                    handle.dismiss()
                    showVehicleSetupWizard(activity, p, prefs, isFirstRun = false, anchor = anchor, onCompleted = onVehicleChanged)
                })
                if (canDelete) {
                    body.addView(actionButton(activity, p, "Διαγραφή οχήματος", softDanger = true, bottomMarginDp = 0) {
                        handle.dismiss()
                        showConfirmSheet(
                            activity = activity,
                            p = p,
                            title = "Διαγραφή οχήματος",
                            message = "Να διαγραφεί οριστικά το «${profile.resolvedDisplayName()}» με όλα τα σέρβις, έγγραφα και διαδρομές του; Τα υπόλοιπα οχήματα δεν επηρεάζονται.",
                            confirmLabel = "Διαγραφή",
                            danger = true,
                            anchor = anchor
                        ) {
                            onDeleteVehicle?.invoke()
                        }
                    })
                }
            }
        )
    }

    fun showVehicleSetupWizard(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        isFirstRun: Boolean,
        anchor: View? = null,
        onCompleted: () -> Unit
    ) {
        val current = prefs.getVehicleProfile()
        var selectedFuel = current.fuelType
        var selectedTiming = current.timingType
        val maxYear = LocalDate.now().year.coerceAtLeast(2026)
        val years = Array(maxYear - 1979) { (maxYear - it).toString() }
        val initYearIdx = years.indexOf(current.year.trim()).takeIf { it >= 0 } ?: (years.indexOf("2018").takeIf { it >= 0 } ?: 0)

        val makeInput = TactileControls.createStyledInput(activity, p, "π.χ. Toyota, VW, Peugeot", current.make)
        val modelInput = TactileControls.createStyledInput(activity, p, "π.χ. Golf, 208, i20", current.model)
        val engineInput = TactileControls.createStyledInput(activity, p, "π.χ. 1.0 TSI, 1.5 dCi", current.engine)
        var applySchedule = isFirstRun
        lateinit var yearWheel: TactileControls.WheelPickerController
        var odoDrum: TactileControls.OdometerDrumController? = null

        AppSheet.show(
            activity = activity,
            p = p,
            title = if (isFirstRun) "Ρύθμιση οχήματος" else "Οδηγός νέου οχήματος",
            subtitle = "Προσαρμόζει αυτόματα το πρόγραμμα σέρβις & τα έγγραφα",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            cancelable = true,
            onDismiss = null,
            contentBuilder = { body, _ ->
                body.addView(fieldLabel(activity, p, "Δημοφιλείς μάρκες"))
                val popularMakes = listOf("Toyota", "VW", "Peugeot", "Hyundai", "BMW", "Opel", "Ford", "Fiat", "Kia", "Mercedes", "Nissan", "Tesla")
                body.addView(buildChipGrid(activity, popularMakes, columns = 4) { makeName ->
                    makeSelectableChip(activity, p, makeName, makeName.equals(makeInput.text?.toString()?.trim(), ignoreCase = true)) {
                        makeInput.setText(makeName)
                        makeInput.setSelection(makeName.length)
                    }
                })

                body.addView(fieldLabel(activity, p, "Μάρκα"))
                body.addView(makeInput)
                body.addView(fieldLabel(activity, p, "Μοντέλο"))
                body.addView(modelInput)

                yearWheel = TactileControls.createAlarmWheelPicker(
                    context = activity, p = p, label = "Έτος κυκλοφορίας",
                    displayValues = years, initialIndex = initYearIdx, wheelHeightDp = 106
                )
                body.addView(yearWheel.view)

                body.addView(fieldLabel(activity, p, "Κινητήρας (προαιρετικό)"))
                body.addView(engineInput)

                body.addView(fieldLabel(activity, p, "Τύπος καυσίμου"))
                val fuelChips = mutableMapOf<FuelType, TextView>()
                val timingLabel = fieldLabel(activity, p, "Χρονισμός κινητήρα")
                val timingChips = mutableMapOf<TimingType, TextView>()
                lateinit var timingGrid: LinearLayout

                fun refreshFT() {
                    fuelChips.forEach { (ft, tv) -> styleChip(activity, p, tv, ft == selectedFuel) }
                    val isEv = selectedFuel == FuelType.ELECTRIC
                    timingLabel.visibility = if (isEv) View.GONE else View.VISIBLE
                    timingGrid.visibility = if (isEv) View.GONE else View.VISIBLE
                    if (isEv) selectedTiming = TimingType.NONE
                    else if (selectedTiming == TimingType.NONE) selectedTiming = TimingType.CHAIN
                    timingChips.forEach { (tt, tv) -> styleChip(activity, p, tv, tt == selectedTiming) }
                }

                body.addView(buildChipGrid(activity, FuelType.values().toList(), columns = 3) { ft ->
                    makeSelectableChip(activity, p, ft.shortLabel, ft == selectedFuel) {
                        selectedFuel = ft
                        refreshFT()
                    }.also { fuelChips[ft] = it }
                })
                timingGrid = buildChipGrid(activity, listOf(TimingType.CHAIN, TimingType.BELT), columns = 2) { tt ->
                    makeSelectableChip(activity, p, tt.label, tt == selectedTiming) {
                        selectedTiming = tt
                        refreshFT()
                    }.also { timingChips[tt] = it }
                }
                body.addView(timingLabel)
                body.addView(timingGrid)
                refreshFT()

                if (isFirstRun || !prefs.isOdometerInitialized()) {
                    odoDrum = TactileControls.createOdometerDrumPicker(
                        activity, p, prefs.getOdometerKm(), "ΤΡΕΧΟΝΤΑ ΧΙΛΙΟΜΕΤΡΑ", wheelHeightDp = 104
                    )
                    body.addView(odoDrum!!.view.apply { layoutParams = topMarginLp(activity, 8) })
                }

                body.addView(makeSwitchRow(activity, p, "Προσαρμογή προγράμματος & εγγράφων", applySchedule) {
                    applySchedule = it
                })
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, if (isFirstRun) "Παράλειψη" else "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener {
                        if (isFirstRun) prefs.setVehicleConfigured(true)
                        handle.dismiss()
                    }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val make = makeInput.text?.toString()?.trim().orEmpty()
                        val model = modelInput.text?.toString()?.trim().orEmpty()
                        if (make.isEmpty() && model.isEmpty()) {
                            handle.showError("Συμπληρώστε τουλάχιστον μάρκα ή μοντέλο.")
                            return@setOnClickListener
                        }
                        val display = listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ")
                        val yearStr = years[yearWheel.getValue()]
                        val profile = current.copy(
                            displayName = display,
                            make = make,
                            model = model,
                            modelSpec = display,
                            year = yearStr,
                            engine = engineInput.text?.toString()?.trim().orEmpty(),
                            fuelType = selectedFuel,
                            timingType = selectedTiming,
                            fuel = selectedFuel.label
                        )
                        prefs.applyVehicleSetup(
                            profile = profile,
                            applyRecommendedSchedule = applySchedule,
                            initialOdometerKm = odoDrum?.getKm()
                        )
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onCompleted()
                        AppSnackbar.show(activity, p, "Ρυθμίστηκε για $display!")
                    }
                })
            }
        )
    }

    fun showOdometerStylePickerDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onApplied: () -> Unit
    ) {
        val appearance = prefs.getAppAppearance()
        var selectedStyle = appearance.odometerStyle

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Στυλ οδομέτρου",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                val previewOdo = OdometerView(activity).apply {
                    setVisuals(selectedStyle, p)
                    setOdometer(prefs.getOdometerKm(), TrackingState.current.currentTripKm, TrackingState.current.gpsActive, animate = false)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        UiTheme.dp(activity, 120)
                    ).apply { bottomMargin = UiTheme.dp(activity, 12) }
                }
                body.addView(previewOdo)

                val cards = mutableMapOf<OdometerStyle, LinearLayout>()
                val titles = mutableMapOf<OdometerStyle, TextView>()
                fun refresh() {
                    OdometerStyle.values().forEach { st ->
                        val sel = st == selectedStyle
                        cards[st]?.background = if (sel) {
                            UiTheme.roundedRect(activity, p.accentSoftBg, 12, p.accent, 2)
                        } else {
                            UiTheme.roundedRect(activity, p.secondaryBtnBg, 12, p.cardBorder, 1)
                        }
                        titles[st]?.setTextColor(if (sel) p.accent else p.textPrimary)
                    }
                }
                OdometerStyle.values().forEach { style ->
                    val card = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        isClickable = true
                        isFocusable = true
                        val pad = UiTheme.dp(activity, 12)
                        setPadding(pad, pad, pad, pad)
                        layoutParams = bottomMarginLp(activity, 8)
                        setOnClickListener {
                            if (selectedStyle != style) {
                                selectedStyle = style
                                AppMotion.tickHaptic(this)
                                AppMotion.animateOdometerStyleChange(previewOdo) {
                                    previewOdo.setVisuals(selectedStyle, p)
                                }
                                refresh()
                            }
                        }
                    }
                    val t = TextView(activity).apply {
                        text = style.label
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    card.addView(t)
                    card.addView(TextView(activity).apply {
                        text = style.description
                        setTextColor(p.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(0, UiTheme.dp(activity, 2), 0, 0)
                    })
                    cards[style] = card
                    titles[style] = t
                    body.addView(card)
                }
                refresh()
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Εφαρμογή", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        prefs.saveAppAppearance(appearance.copy(odometerStyle = selectedStyle))
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onApplied()
                    }
                })
            }
        )
    }

    fun showEditVehicleProfileDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val current = prefs.getVehicleProfile()
        var selectedFuel = current.fuelType
        var selectedTiming = current.timingType
        val maxYear = LocalDate.now().year.coerceAtLeast(2026)
        val years = Array(maxYear - 1979) { (maxYear - it).toString() }
        val initYearIdx = years.indexOf(current.year.trim()).takeIf { it >= 0 } ?: 0

        val displayNameInput = TactileControls.createStyledInput(activity, p, "Όνομα εμφάνισης", current.displayName)
        val makeInput = TactileControls.createStyledInput(activity, p, "Μάρκα", current.make)
        val modelInput = TactileControls.createStyledInput(activity, p, "Μοντέλο", current.model)
        val engineInput = TactileControls.createStyledInput(activity, p, "π.χ. 1.0 TSI", current.engine)
        val oilSpecInput = TactileControls.createStyledInput(activity, p, "π.χ. 5W-30", current.oilSpec)
        val plateInput = TactileControls.createStyledInput(activity, p, "π.χ. ΑΒΓ-1234", current.licensePlate)
        val vinInput = TactileControls.createStyledInput(activity, p, "17 χαρακτήρες", current.vin)
        val notesInput = TactileControls.createStyledInput(activity, p, "Σημειώσεις", current.notes, singleLine = false)
        lateinit var yearWheel: TactileControls.WheelPickerController

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Επεξεργασία οχήματος",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(fieldLabel(activity, p, "Όνομα εμφάνισης (κεφαλίδα)"))
                body.addView(displayNameInput)
                body.addView(fieldLabel(activity, p, "Μάρκα"))
                body.addView(makeInput)
                body.addView(fieldLabel(activity, p, "Μοντέλο"))
                body.addView(modelInput)

                yearWheel = TactileControls.createAlarmWheelPicker(
                    activity, p, "Έτος κυκλοφορίας", years, initYearIdx, wheelHeightDp = 104
                )
                body.addView(yearWheel.view)

                val fuelChips = mutableMapOf<FuelType, TextView>()
                val timingLabel = fieldLabel(activity, p, "Χρονισμός κινητήρα")
                val timingChips = mutableMapOf<TimingType, TextView>()
                lateinit var timingGrid: LinearLayout
                fun refreshFT() {
                    fuelChips.forEach { (ft, tv) -> styleChip(activity, p, tv, ft == selectedFuel) }
                    val isEv = selectedFuel == FuelType.ELECTRIC
                    timingLabel.visibility = if (isEv) View.GONE else View.VISIBLE
                    timingGrid.visibility = if (isEv) View.GONE else View.VISIBLE
                    if (isEv) selectedTiming = TimingType.NONE
                    else if (selectedTiming == TimingType.NONE) selectedTiming = TimingType.CHAIN
                    timingChips.forEach { (tt, tv) -> styleChip(activity, p, tv, tt == selectedTiming) }
                }

                body.addView(fieldLabel(activity, p, "Τύπος καυσίμου"))
                body.addView(buildChipGrid(activity, FuelType.values().toList(), columns = 3) { ft ->
                    makeSelectableChip(activity, p, ft.shortLabel, ft == selectedFuel) {
                        selectedFuel = ft
                        refreshFT()
                    }.also { fuelChips[ft] = it }
                })
                timingGrid = buildChipGrid(activity, listOf(TimingType.CHAIN, TimingType.BELT), columns = 2) { tt ->
                    makeSelectableChip(activity, p, tt.label, tt == selectedTiming) {
                        selectedTiming = tt
                        refreshFT()
                    }.also { timingChips[tt] = it }
                }
                body.addView(timingLabel)
                body.addView(timingGrid)
                refreshFT()

                body.addView(fieldLabel(activity, p, "Κινητήρας"))
                body.addView(engineInput)
                body.addView(fieldLabel(activity, p, "Προδιαγραφή λαδιών"))
                body.addView(TactileControls.createChipStrip(activity, p, OIL_GRADE_CHIPS) { idx ->
                    oilSpecInput.setText(OIL_GRADE_CHIPS[idx])
                }.apply { layoutParams = bottomMarginLp(activity, 8) })
                body.addView(oilSpecInput)
                body.addView(fieldLabel(activity, p, "Πινακίδα (προαιρετικό)"))
                body.addView(plateInput)
                body.addView(fieldLabel(activity, p, "VIN / Πλαίσιο (προαιρετικό)"))
                body.addView(vinInput)
                body.addView(fieldLabel(activity, p, "Σημειώσεις"))
                body.addView(notesInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val make = makeInput.text?.toString()?.trim().orEmpty()
                        val model = modelInput.text?.toString()?.trim().orEmpty()
                        val name = displayNameInput.text?.toString()?.trim()
                            ?.ifBlank { listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ") }
                            ?.ifBlank { VehicleProfile.DEFAULT_DISPLAY_NAME }
                            ?: VehicleProfile.DEFAULT_DISPLAY_NAME
                        val spec = listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ")
                        val profile = VehicleProfile(
                            displayName = name,
                            make = make,
                            model = model,
                            modelSpec = spec,
                            year = years[yearWheel.getValue()],
                            engine = engineInput.text?.toString()?.trim().orEmpty(),
                            fuelType = selectedFuel,
                            timingType = selectedTiming,
                            fuel = selectedFuel.label,
                            oilSpec = oilSpecInput.text?.toString()?.trim().orEmpty(),
                            licensePlate = plateInput.text?.toString()?.trim().orEmpty(),
                            vin = vinInput.text?.toString()?.trim().orEmpty(),
                            notes = notesInput.text?.toString()?.trim().orEmpty()
                        )
                        prefs.applyVehicleSetup(profile, applyRecommendedSchedule = false)
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showAppearanceDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onApplied: () -> Unit
    ) {
        var draft = prefs.getAppAppearance()
        val systemIsDark = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val carName = prefs.getVehicleProfile().resolvedDisplayName()

        val hexInput = TactileControls.createStyledInput(activity, p, "#EB0A1E", draft.customAccentHex.orEmpty()).apply {
            typeface = Typeface.MONOSPACE
        }

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Εμφάνιση & Θέμα",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                // Live preview
                val previewOuter = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    val pad = UiTheme.dp(activity, 12)
                    setPadding(pad, pad, pad, pad)
                    layoutParams = bottomMarginLp(activity, 10)
                }
                val previewHeader = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = bottomMarginLp(activity, 8)
                }
                val previewTitle = TextView(activity).apply {
                    text = carName
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val previewBtn = TextView(activity).apply {
                    text = "OK"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 5), UiTheme.dp(activity, 12), UiTheme.dp(activity, 5))
                }
                previewHeader.addView(previewTitle)
                previewHeader.addView(previewBtn)
                val previewMeta = TextView(activity).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f) }
                previewOuter.addView(previewHeader)
                previewOuter.addView(previewMeta)
                body.addView(previewOuter)

                val modeChips = mutableMapOf<ThemeModePref, TextView>()
                val surfaceChips = mutableMapOf<SurfaceStylePref, TextView>()
                val odoChips = mutableMapOf<OdometerStyle, TextView>()
                val presetViews = mutableMapOf<AccentPreset, LinearLayout>()
                val presetLabels = mutableMapOf<AccentPreset, TextView>()
                val hueSlider = HueColorSliderView(activity).apply {
                    setBorderColor(p.cardBorder)
                    setColor(UiTheme.parseHexColor(draft.customAccentHex) ?: draft.accentPreset.colorInt)
                }
                val hexBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = if (draft.customAccentHex != null) View.VISIBLE else View.GONE
                    layoutParams = topMarginLp(activity, 8)
                }
                hexBox.addView(hexInput)

                val hexGuard = booleanArrayOf(false)
                fun refreshPreview() {
                    val pp = UiTheme.resolvePalette(systemIsDark, draft)
                    previewOuter.background = UiTheme.roundedRect(activity, pp.cardBg, 12, pp.cardBorder, 1)
                    previewTitle.setTextColor(pp.textPrimary)
                    previewBtn.background = UiTheme.roundedRect(activity, pp.accent, 8)
                    previewBtn.setTextColor(pp.accentText)
                    previewMeta.text = "${draft.themeMode.label} • ${draft.surfaceStyle.label} • ${draft.odometerStyle.label} • ${UiTheme.formatHexColor(pp.accent)}"
                    previewMeta.setTextColor(pp.textSecondary)

                    modeChips.forEach { (m, tv) -> styleChip(activity, pp, tv, m == draft.themeMode) }
                    surfaceChips.forEach { (s, tv) -> styleChip(activity, pp, tv, s == draft.surfaceStyle) }
                    odoChips.forEach { (o, tv) -> styleChip(activity, pp, tv, o == draft.odometerStyle) }
                    presetViews.forEach { (preset, pill) ->
                        val sel = draft.customAccentHex == null && draft.accentPreset == preset
                        pill.background = if (sel) {
                            UiTheme.roundedRect(activity, p.accentSoftBg, 10, pp.accent, 2)
                        } else {
                            UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
                        }
                        presetLabels[preset]?.setTextColor(p.textPrimary)
                    }
                }

                body.addView(fieldLabel(activity, p, "Θέμα"))
                body.addView(buildChipGrid(activity, ThemeModePref.values().toList(), columns = 3) { m ->
                    makeSelectableChip(activity, p, m.label, m == draft.themeMode) {
                        draft = draft.copy(themeMode = m)
                        refreshPreview()
                    }.also { modeChips[m] = it }
                })

                body.addView(fieldLabel(activity, p, "Επιφάνειες"))
                body.addView(buildChipGrid(activity, SurfaceStylePref.values().toList(), columns = 3) { s ->
                    makeSelectableChip(activity, p, s.label, s == draft.surfaceStyle) {
                        draft = draft.copy(surfaceStyle = s)
                        refreshPreview()
                    }.also { surfaceChips[s] = it }
                })

                body.addView(fieldLabel(activity, p, "Στυλ οδομέτρου"))
                body.addView(buildChipGrid(activity, OdometerStyle.values().toList(), columns = 2) { os ->
                    makeSelectableChip(activity, p, os.label, os == draft.odometerStyle) {
                        draft = draft.copy(odometerStyle = os)
                        refreshPreview()
                    }.also { odoChips[os] = it }
                })

                body.addView(fieldLabel(activity, p, "Χρώμα έμφασης"))
                body.addView(buildChipGrid(activity, AccentPreset.values().toList(), columns = 2) { preset ->
                    val pill = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        isFocusable = true
                        setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 8), UiTheme.dp(activity, 10), UiTheme.dp(activity, 8))
                        setOnClickListener {
                            draft = draft.copy(accentPreset = preset, customAccentHex = null)
                            hueSlider.setColor(preset.colorInt)
                            hexGuard[0] = true
                            hexInput.setText("")
                            hexGuard[0] = false
                            refreshPreview()
                        }
                    }
                    pill.addView(View(activity).apply {
                        background = UiTheme.roundedRect(activity, preset.colorInt, 9)
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(activity, 18), UiTheme.dp(activity, 18)).apply {
                            marginEnd = UiTheme.dp(activity, 8)
                        }
                    })
                    val label = TextView(activity).apply {
                        text = preset.label
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    pill.addView(label)
                    presetViews[preset] = pill
                    presetLabels[preset] = label
                    pill
                })

                val sliderHeader = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, UiTheme.dp(activity, 8), 0, UiTheme.dp(activity, 4))
                }
                sliderHeader.addView(TextView(activity).apply {
                    text = "Απόχρωση (σύρετε)"
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                sliderHeader.addView(TextView(activity).apply {
                    text = "⌨ HEX"
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    isClickable = true
                    isFocusable = true
                    background = UiTheme.rippleBg(activity, p.secondaryBtnBg, 8, p.cardBorder)
                    setPadding(UiTheme.dp(activity, 8), UiTheme.dp(activity, 4), UiTheme.dp(activity, 8), UiTheme.dp(activity, 4))
                    setOnClickListener {
                        hexBox.visibility = if (hexBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    }
                })
                body.addView(sliderHeader)

                hueSlider.onColorChanged = { colorInt ->
                    val hex = UiTheme.formatHexColor(colorInt)
                    draft = draft.copy(customAccentHex = hex)
                    hexGuard[0] = true
                    hexInput.setText(hex)
                    hexGuard[0] = false
                    refreshPreview()
                }
                body.addView(hueSlider)
                body.addView(hexBox)

                hexInput.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable?) {
                        if (hexGuard[0]) return
                        val raw = s?.toString()?.trim().orEmpty()
                        if (raw.isEmpty()) {
                            draft = draft.copy(customAccentHex = null)
                        } else {
                            UiTheme.parseHexColor(raw)?.let { c ->
                                draft = draft.copy(customAccentHex = UiTheme.formatHexColor(c))
                                hueSlider.setColor(c)
                            }
                        }
                        refreshPreview()
                    }
                })

                refreshPreview()
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Εφαρμογή", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        prefs.saveAppAppearance(draft)
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onApplied()
                    }
                })
            }
        )
    }

    fun showNewTireSetDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val odo = prefs.getOdometerKm().roundToLong().toDouble()
        val today = LocalDate.now().toEpochDay()
        val recentWorkshops = recentWorkshopsFromLog(prefs)
        val brandInput = TactileControls.createStyledInput(activity, p, "π.χ. Michelin 175/65 R14")
        val workshopInput = TactileControls.createStyledInput(activity, p, "Συνεργείο / Βουλκανιζατέρ")
        lateinit var costRuler: TactileControls.RulerFieldController

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Νέο σετ ελαστικών",
            subtitle = "${MaintenanceEvaluator.formatKmWhole(odo)} • ${MaintenanceEvaluator.formatDate(today)}",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                costRuler = TactileControls.createRulerField(
                    activity, p, "Κόστος (€) — προαιρετικό",
                    min = 0, max = 1500, step = 10, majorEvery = 10,
                    initial = 0,
                    formatReadout = { if (it == 0) "Χωρίς κόστος" else "$it €" },
                    formatTick = { "${it}€" },
                    presets = listOf(0, 220, 300, 400, 500, 700),
                    presetFormatter = { if (it == 0) "0 €" else "$it €" },
                    allowDecimalExact = true
                )
                body.addView(costRuler.view)
                body.addView(fieldLabel(activity, p, "Μάρκα / διάσταση (προαιρετικό)"))
                body.addView(brandInput)
                body.addView(fieldLabel(activity, p, "Συνεργείο / Βουλκανιζατέρ"))
                if (recentWorkshops.isNotEmpty()) {
                    body.addView(TactileControls.createChipStrip(activity, p, recentWorkshops) { idx ->
                        workshopInput.setText(recentWorkshops[idx])
                    }.apply { layoutParams = bottomMarginLp(activity, 8) })
                }
                body.addView(workshopInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Καταχώρηση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val prev = prefs.getTireBatteryState()
                        val brand = brandInput.text?.toString()?.trim().orEmpty()
                        val cost = costRuler.getOptionalExactDouble()?.takeIf { it > 0.0 }
                        val logId = UUID.randomUUID().toString()
                        prefs.saveTireBatteryState(
                            prev.copy(
                                tireInstallKm = odo,
                                tireInstallEpochDay = today,
                                tireLastRotationKm = odo,
                                tireNote = brand,
                                tireNotifiedCycleKey = null,
                                tireReplaceNotifiedSoonKey = null,
                                tireReplaceNotifiedOverdueKey = null
                            )
                        )
                        prefs.upsertServiceLog(
                            ServiceLogEntry(
                                id = logId, epochDay = today, odometerKm = odo,
                                title = "Αλλαγή ελαστικών (νέο σετ)", costEur = cost,
                                workshop = workshopInput.text?.toString()?.trim().orEmpty(), note = brand
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext, today) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                        AppSnackbar.show(activity, p, "Καταχωρήθηκε νέο σετ ελαστικών", "Αναίρεση") {
                            prefs.saveTireBatteryState(prev)
                            prefs.deleteServiceLog(logId)
                            onChanged()
                        }
                    }
                })
            }
        )
    }

    fun showBatterySettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val state = prefs.getTireBatteryState()
        var batteryDate: Long? = state.batteryInstallEpochDay
        val noteInput = TactileControls.createStyledInput(activity, p, "π.χ. Varta Blue 45Ah", state.batteryNote)

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Ρυθμίσεις Μπαταρίας 12V",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(fieldLabel(activity, p, "Ημερομηνία τοποθέτησης"))
                body.addView(datePickerRow(activity, p, batteryDate) { batteryDate = it })
                body.addView(fieldLabel(activity, p, "Μάρκα / Ah (προαιρετικό)"))
                body.addView(noteInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val latest = prefs.getTireBatteryState()
                        prefs.saveTireBatteryState(
                            latest.copy(
                                batteryInstallEpochDay = batteryDate,
                                batteryNote = noteInput.text?.toString()?.trim().orEmpty(),
                                batteryNotifiedCycleKey = null
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showDocumentEditorDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        existing: CarDocument?,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val nameInput = TactileControls.createStyledInput(activity, p, "Όνομα εγγράφου (π.χ. ΚΤΕΟ)", existing?.name.orEmpty())
        val noteInput = TactileControls.createStyledInput(activity, p, "Σημείωση (προαιρετικό)", existing?.note.orEmpty())
        var expiryDate: Long? = existing?.expiryEpochDay
        var useRenewal = existing?.renewalMonths != null

        lateinit var renewalStepper: TactileControls.StepperController<Int>
        lateinit var leadDaysStepper: TactileControls.StepperController<Int>

        AppSheet.show(
            activity = activity,
            p = p,
            title = if (existing == null) "Νέο έγγραφο" else "Επεξεργασία εγγράφου",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(fieldLabel(activity, p, "Όνομα"))
                body.addView(nameInput)
                body.addView(fieldLabel(activity, p, "Ημερομηνία λήξης"))
                body.addView(datePickerRow(activity, p, expiryDate) { expiryDate = it })

                val renBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = if (useRenewal) View.VISIBLE else View.GONE
                }
                renewalStepper = TactileControls.createIntStepper(
                    activity, p, "Διάρκεια ανανέωσης",
                    min = 1, max = 120, step = 1,
                    initial = (existing?.renewalMonths ?: 12).coerceIn(1, 120),
                    formatValue = { m -> if (m == 1) "1 μήνα" else "$m μήνες" },
                    presets = listOf(6, 12, 24, 60, 120),
                    presetFormatter = { m -> if (m == 120) "10 έτη" else "$m μ." }
                )
                renBox.addView(renewalStepper.view)
                body.addView(makeSwitchRow(activity, p, "Διάρκεια ανανέωσης (μήνες)", useRenewal) {
                    useRenewal = it
                    renBox.visibility = if (it) View.VISIBLE else View.GONE
                })
                body.addView(renBox)

                leadDaysStepper = TactileControls.createIntStepper(
                    activity, p, "Ειδοποίηση ημέρες πριν",
                    min = 1, max = 180, step = 1,
                    initial = (existing?.leadDays ?: 30).coerceIn(1, 180),
                    formatValue = { d -> if (d == 1) "1 ημέρα" else "$d ημέρες" },
                    presets = listOf(7, 15, 30, 60, 90),
                    presetFormatter = { d -> "$d ημ." }
                )
                body.addView(leadDaysStepper.view)

                body.addView(fieldLabel(activity, p, "Σημείωση"))
                body.addView(noteInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val name = nameInput.text?.toString()?.trim().orEmpty()
                        if (name.isEmpty()) {
                            handle.showError("Συμπληρώστε το όνομα εγγράφου.")
                            return@setOnClickListener
                        }
                        prefs.upsertDocument(
                            CarDocument(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                name = name,
                                expiryEpochDay = expiryDate,
                                renewalMonths = if (useRenewal) renewalStepper.getValue() else null,
                                leadDays = leadDaysStepper.getValue(),
                                note = noteInput.text?.toString()?.trim().orEmpty(),
                                notifiedSoonKey = null,
                                notifiedOverdueKey = null
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showRenewDocumentDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        doc: CarDocument,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val today = LocalDate.now()
        val baseDate = doc.expiryEpochDay?.let { LocalDate.ofEpochDay(it) }
            ?.takeIf { it.isAfter(today) } ?: today
        var newExpiry = baseDate.plusMonths((doc.renewalMonths ?: 12).toLong()).toEpochDay()
        lateinit var costRuler: TactileControls.RulerFieldController

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Ανανέωση εγγράφου",
            subtitle = doc.name,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                val dateBtn = UiTheme.createButton(
                    activity, p, "Νέα λήξη: ${MaintenanceEvaluator.formatDate(newExpiry)}"
                ).apply {
                    layoutParams = bottomMarginLp(activity, 12)
                }
                dateBtn.setOnClickListener {
                    pickDate(activity, newExpiry, p) { picked ->
                        newExpiry = picked
                        dateBtn.text = "Νέα λήξη: ${MaintenanceEvaluator.formatDate(picked)}"
                    }
                }
                body.addView(dateBtn)

                costRuler = TactileControls.createRulerField(
                    activity, p, "Κόστος ανανέωσης (€) — προαιρετικό",
                    min = 0, max = 1000, step = 5, majorEvery = 10,
                    initial = 0,
                    formatReadout = { if (it == 0) "Χωρίς κόστος" else "$it €" },
                    formatTick = { "${it}€" },
                    presets = listOf(0, 40, 60, 120, 200, 300),
                    presetFormatter = { if (it == 0) "0 €" else "$it €" },
                    allowDecimalExact = true
                )
                body.addView(costRuler.view)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val prev = doc
                        prefs.upsertDocument(doc.copy(expiryEpochDay = newExpiry, notifiedSoonKey = null, notifiedOverdueKey = null))
                        val cost = costRuler.getOptionalExactDouble()?.takeIf { it > 0.0 }
                        val logId = if (cost != null) UUID.randomUUID().toString() else null
                        if (cost != null && logId != null) {
                            prefs.upsertServiceLog(
                                ServiceLogEntry(
                                    id = logId, epochDay = today.toEpochDay(),
                                    odometerKm = prefs.getOdometerKm().roundToLong().toDouble(),
                                    title = "Ανανέωση: ${doc.name}", costEur = cost
                                )
                            )
                        }
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                        AppSnackbar.show(activity, p, "Ανανεώθηκε: ${doc.name}", "Αναίρεση") {
                            prefs.upsertDocument(prev)
                            if (logId != null) prefs.deleteServiceLog(logId)
                            onChanged()
                        }
                    }
                })
            }
        )
    }

    fun showServiceLogEditorDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        existing: ServiceLogEntry?,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val recentWorkshops = recentWorkshopsFromLog(prefs)
        val titleInput = TactileControls.createStyledInput(activity, p, "Εργασία / επισκευή", existing?.title.orEmpty())
        val workshopInput = TactileControls.createStyledInput(activity, p, "Συνεργείο (προαιρετικό)", existing?.workshop.orEmpty())
        val noteInput = TactileControls.createStyledInput(activity, p, "Σημειώσεις / ανταλλακτικά", existing?.note.orEmpty())
        var selectedDay: Long = existing?.epochDay ?: LocalDate.now().toEpochDay()
        lateinit var kmDrum: TactileControls.OdometerDrumController
        lateinit var costRuler: TactileControls.RulerFieldController

        AppSheet.show(
            activity = activity,
            p = p,
            title = if (existing == null) "Νέα καταχώρηση σέρβις" else "Επεξεργασία καταχώρησης",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(fieldLabel(activity, p, "Εργασία / Επισκευή"))
                body.addView(titleInput)

                body.addView(fieldLabel(activity, p, "Ημερομηνία"))
                val dateBtn = UiTheme.createButton(activity, p, "Ημερομηνία: ${MaintenanceEvaluator.formatDate(selectedDay)}").apply {
                    layoutParams = bottomMarginLp(activity, 10)
                    setOnClickListener {
                        pickDate(activity, selectedDay, p) { picked ->
                            selectedDay = picked
                            text = "Ημερομηνία: ${MaintenanceEvaluator.formatDate(picked)}"
                        }
                    }
                }
                body.addView(dateBtn)

                kmDrum = TactileControls.createOdometerDrumPicker(
                    activity, p, existing?.odometerKm ?: prefs.getOdometerKm(),
                    "ΧΙΛΙΟΜΕΤΡΑ ΚΑΤΑΧΩΡΗΣΗΣ", wheelHeightDp = 100
                )
                body.addView(kmDrum.view.apply { layoutParams = bottomMarginLp(activity, 10) })

                costRuler = TactileControls.createRulerField(
                    activity, p, "Κόστος (€)",
                    min = 0, max = 2500, step = 5, majorEvery = 10,
                    initial = (existing?.costEur?.roundToInt() ?: 0).coerceIn(0, 2500),
                    formatReadout = { if (it == 0) "Χωρίς κόστος" else "$it €" },
                    formatTick = { "${it}€" },
                    presets = listOf(0, 40, 80, 120, 200, 350, 500),
                    presetFormatter = { if (it == 0) "0 €" else "$it €" },
                    allowDecimalExact = true
                )
                body.addView(costRuler.view)

                body.addView(fieldLabel(activity, p, "Συνεργείο"))
                if (recentWorkshops.isNotEmpty()) {
                    body.addView(TactileControls.createChipStrip(activity, p, recentWorkshops) { idx ->
                        workshopInput.setText(recentWorkshops[idx])
                    }.apply { layoutParams = bottomMarginLp(activity, 8) })
                }
                body.addView(workshopInput)
                body.addView(fieldLabel(activity, p, "Σημειώσεις"))
                body.addView(noteInput)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val title = titleInput.text?.toString()?.trim().orEmpty()
                        if (title.isEmpty()) {
                            handle.showError("Συμπληρώστε την εργασία.")
                            return@setOnClickListener
                        }
                        val cost = costRuler.getOptionalExactDouble()?.takeIf { it > 0.0 }
                        prefs.upsertServiceLog(
                            ServiceLogEntry(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                epochDay = selectedDay,
                                odometerKm = kmDrum.getKm(),
                                title = title,
                                costEur = cost,
                                workshop = workshopInput.text?.toString()?.trim().orEmpty(),
                                note = noteInput.text?.toString()?.trim().orEmpty()
                            )
                        )
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showLpgTankSettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val state = prefs.getLpgTankState()
        val currentOdo = prefs.getOdometerKm().roundToLong().toDouble()
        val initialKmAgo = MaintenanceEvaluator.lpgKmAgoFromLastFill(currentOdo, state.lastFillKm)
        var enabled = state.enabled
        var trackFill = initialKmAgo != null

        lateinit var rangeRuler: TactileControls.RulerFieldController
        lateinit var warnRuler: TactileControls.RulerFieldController
        lateinit var kmAgoRuler: TactileControls.RulerFieldController

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Ρυθμίσεις υγραερίου (LPG)",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(makeSwitchRow(activity, p, "Ενεργή ειδοποίηση γεμίσματος", enabled) { enabled = it })

                rangeRuler = TactileControls.createRulerField(
                    activity, p, "Αυτονομία γεμίσματος (km)",
                    min = 150, max = 900, step = 10, majorEvery = 5,
                    initial = state.rangeKm.coerceIn(150, 900),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { it.toString() },
                    presets = listOf(300, 350, 400, 450, 500, 600)
                )
                body.addView(rangeRuler.view)

                warnRuler = TactileControls.createRulerField(
                    activity, p, "Ειδοποίηση πριν αδειάσει (km)",
                    min = 20, max = 200, step = 10, majorEvery = 4,
                    initial = state.warnBeforeKm.coerceIn(20, 200),
                    formatReadout = { MaintenanceEvaluator.formatKmWhole(it) },
                    formatTick = { it.toString() },
                    presets = listOf(40, 60, 80, 100)
                )
                body.addView(warnRuler.view)

                val kmAgoBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = if (trackFill) View.VISIBLE else View.GONE
                }
                kmAgoRuler = TactileControls.createRulerField(
                    activity, p, "Πριν πόσα km γέμισα τελευταία φορά;",
                    min = 0, max = 800, step = 10, majorEvery = 5,
                    initial = (initialKmAgo?.toInt() ?: 0).coerceIn(0, 800),
                    formatReadout = { if (it == 0) "Μόλις γέμισα (0 km)" else "Πριν $it km" },
                    formatTick = { it.toString() },
                    presets = listOf(0, 100, 200, 300),
                    presetFormatter = { if (it == 0) "Φουλ (0)" else "$it km" }
                )
                kmAgoBox.addView(kmAgoRuler.view)
                body.addView(makeSwitchRow(activity, p, "Ορισμός τελευταίου γεμίσματος", trackFill) {
                    trackFill = it
                    kmAgoBox.visibility = if (it) View.VISIBLE else View.GONE
                })
                body.addView(kmAgoBox)
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, "Ακύρωση").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener { handle.dismiss() }
                })
                footer.addView(UiTheme.createButton(activity, p, "Αποθήκευση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val range = rangeRuler.getValue()
                        val warn = warnRuler.getValue().coerceIn(10, range - 10)
                        val newLastFillKm: Double?
                        val newFillDay: Long?
                        if (!trackFill) {
                            newLastFillKm = null
                            newFillDay = null
                        } else {
                            val ago = kmAgoRuler.getValue()
                            if (initialKmAgo != null && ago.toLong() == initialKmAgo && state.lastFillKm != null) {
                                newLastFillKm = state.lastFillKm
                                newFillDay = state.lastFillEpochDay
                            } else {
                                newLastFillKm = MaintenanceEvaluator.lpgLastFillKmFromKmAgo(currentOdo, ago.toDouble())
                                newFillDay = if (ago == 0) LocalDate.now().toEpochDay() else null
                            }
                        }
                        prefs.saveLpgTankState(
                            LpgTankState(
                                enabled = enabled,
                                rangeKm = range,
                                warnBeforeKm = warn,
                                lastFillKm = newLastFillKm,
                                lastFillEpochDay = newFillDay,
                                notifiedSoonCycleKey = null,
                                notifiedEmptyCycleKey = null
                            )
                        )
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        AppMotion.confirmHaptic(this)
                        handle.dismiss()
                        onChanged()
                    }
                })
            }
        )
    }

    fun showBluetoothPickerDialog(
        activity: Activity,
        p: ThemePalette,
        initialDevices: List<BtDeviceRowInfo>,
        hasSelectedDevice: Boolean,
        anchor: View? = null,
        onSelectDevice: (address: String, name: String) -> Unit,
        onClearSelection: () -> Unit,
        onOpenBtSettings: () -> Unit
    ): Pair<AppSheet.Handle, (List<BtDeviceRowInfo>) -> Unit> {
        lateinit var listContainer: LinearLayout
        lateinit var handleRef: AppSheet.Handle

        val renderRows: (List<BtDeviceRowInfo>) -> Unit = { devices ->
            listContainer.removeAllViews()
            if (devices.isEmpty()) {
                listContainer.addView(TextView(activity).apply {
                    text = "Δεν βρέθηκαν συζευγμένες συσκευές. Πατήστε «Ρυθμίσεις Bluetooth» παρακάτω."
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setPadding(0, UiTheme.dp(activity, 6), 0, UiTheme.dp(activity, 6))
                })
            } else {
                for (dev in devices) {
                    val rowBg = when {
                        dev.isSelected -> UiTheme.roundedRect(activity, p.accentSoftBg, 12, p.accent, 2)
                        dev.isConnected -> UiTheme.roundedRect(activity, p.secondaryBtnBg, 12, p.okColor, 1)
                        else -> UiTheme.roundedRect(activity, p.secondaryBtnBg, 12, p.cardBorder, 1)
                    }
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        isClickable = true
                        isFocusable = true
                        background = rowBg
                        val pad = UiTheme.dp(activity, 12)
                        setPadding(pad, pad, pad, pad)
                        layoutParams = bottomMarginLp(activity, 8)
                        setOnClickListener {
                            AppMotion.confirmHaptic(this)
                            handleRef.dismiss()
                            onSelectDevice(dev.address, dev.name)
                        }
                    }
                    val topRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    topRow.addView(TextView(activity).apply {
                        text = dev.name
                        setTextColor(p.textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                        typeface = Typeface.DEFAULT_BOLD
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = UiTheme.dp(activity, 6)
                        }
                    })
                    if (dev.isConnected) topRow.addView(UiTheme.createBadge(activity, "Συνδεδεμένο", p.okColor, p.okSoftBg))
                    if (dev.isSelected) topRow.addView(UiTheme.createBadge(activity, "Επιλεγμένο", p.accent, p.accentSoftBg))
                    row.addView(topRow)
                    row.addView(TextView(activity).apply {
                        text = "${dev.typeLabel} • ${dev.address}"
                        setTextColor(p.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(0, UiTheme.dp(activity, 4), 0, 0)
                    })
                    listContainer.addView(row)
                }
            }
        }

        handleRef = AppSheet.show(
            activity = activity,
            p = p,
            title = "Συσκευή Bluetooth",
            subtitle = "Επιλέξτε το ηχοσύστημα ή τον πομπό του αυτοκινήτου",
            mode = SheetMode.BOTTOM_SHEET,
            anchor = anchor,
            contentBuilder = { body, h ->
                listContainer = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = bottomMarginLp(activity, 8)
                }
                body.addView(listContainer)
                body.addView(actionButton(activity, p, "Ρυθμίσεις Bluetooth κινητού", primary = initialDevices.isEmpty()) {
                    h.dismiss()
                    onOpenBtSettings()
                })
                if (hasSelectedDevice) {
                    body.addView(actionButton(activity, p, "Καμία συσκευή (εκκαθάριση)", softDanger = true, bottomMarginDp = 0) {
                        h.dismiss()
                        onClearSelection()
                    })
                }
            }
        )
        renderRows(initialDevices)
        return handleRef to renderRows
    }

    fun pickPastDate(
        activity: Activity,
        p: ThemePalette,
        initialEpochDay: Long,
        maxEpochDay: Long,
        onPicked: (Long) -> Unit
    ) {
        val initial = LocalDate.ofEpochDay(initialEpochDay.coerceAtMost(maxEpochDay))
        val themeRes = if (p.isDark) {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        }
        val picker = DatePickerDialog(
            activity, themeRes,
            { _, year, monthZero, day ->
                onPicked(LocalDate.of(year, monthZero + 1, day).toEpochDay().coerceAtMost(maxEpochDay))
            },
            initial.year, initial.monthValue - 1, initial.dayOfMonth
        )
        val maxMillis = LocalDate.ofEpochDay(maxEpochDay)
            .plusDays(1L).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
        picker.datePicker.maxDate = maxMillis
        picker.show()
    }

    fun showTripDetailDialog(
        activity: Activity,
        p: ThemePalette,
        trip: TripRecord,
        anchor: View? = null
    ) {
        val route = trip.routeType()
        val (loKm, midKm, hiKm) = trip.effectiveSpeedZones()
        val totalZoneKm = (loKm + midKm + hiKm).coerceAtLeast(0.0001)
        val loPct = ((loKm * 100.0) / totalZoneKm).roundToLong().coerceIn(0L, 100L)
        val hiPct = ((hiKm * 100.0) / totalZoneKm).roundToLong().coerceIn(0L, 100L - loPct)
        val midPct = (100L - loPct - hiPct).coerceIn(0L, 100L)

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Ανάλυση διαδρομής",
            subtitle = "${MaintenanceEvaluator.formatDateTime(trip.startTimeMs)} – ${MaintenanceEvaluator.formatTime(trip.endTimeMs)}",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                val specs = buildList {
                    add("Απόσταση" to MaintenanceEvaluator.formatTripDistance(trip.distanceKm))
                    add("Διάρκεια" to MaintenanceEvaluator.formatDurationMinutes(trip.durationMinutes()))
                    add("Τύπος διαδρομής" to route.label)
                    add("Μέση ταχύτητα" to "${trip.avgSpeedKmh().roundToLong()} km/h")
                    if (trip.movingSeconds >= 30L) {
                        add("Εν κινήσει" to "${trip.movingAvgSpeedKmh().roundToLong()} km/h")
                    }
                    if (trip.maxSpeedKmh >= 5.0) {
                        add("Μέγιστη ταχύτητα" to "${trip.maxSpeedKmh.roundToLong()} km/h")
                    }
                    add("<50 km/h" to "$loPct% (${MaintenanceEvaluator.formatTripDistance(loKm)})")
                    add("50–90 km/h" to "$midPct% (${MaintenanceEvaluator.formatTripDistance(midKm)})")
                    add("≥90 km/h" to "$hiPct% (${MaintenanceEvaluator.formatTripDistance(hiKm)})")
                }
                specs.forEachIndexed { idx, (k, v) ->
                    if (idx > 0) body.addView(UiTheme.insetDivider(activity, p, 0))
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, UiTheme.dp(activity, 8), 0, UiTheme.dp(activity, 8))
                    }
                    row.addView(TextView(activity).apply {
                        text = k
                        setTextColor(p.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    row.addView(TextView(activity).apply {
                        text = v
                        setTextColor(p.textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    body.addView(row)
                }
            }
        )
    }

    fun showUpdateAvailableDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        release: GitHubReleaseInfo,
        allowSkip: Boolean,
        anchor: View? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val channel = AppUpdater.currentChannel()
        val cleanNotes = release.notes
            .replace(Regex("""<!--[\s\S]*?-->"""), "")
            .trim()
            .ifBlank { "Νέα έκδοση διαθέσιμη στο GitHub." }

        AppSheet.show(
            activity = activity,
            p = p,
            title = "Διαθέσιμη ενημέρωση",
            subtitle = "v${BuildConfig.VERSION_NAME} → ${release.tagName} • ${channel.label}",
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, _ ->
                body.addView(TextView(activity).apply {
                    text = "${release.apkName} • ${AppUpdater.formatFileSize(release.apkSizeBytes)}"
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, 0, 0, UiTheme.dp(activity, 8))
                })
                body.addView(TextView(activity).apply {
                    text = cleanNotes
                    setTextColor(p.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
                    background = UiTheme.roundedRect(activity, p.secondaryBtnBg, 12, p.cardBorder, 1)
                    val pad = UiTheme.dp(activity, 12)
                    setPadding(pad, pad, pad, pad)
                })
            },
            footerBuilder = { footer, handle ->
                footer.addView(UiTheme.createButton(activity, p, if (allowSkip) "Παράλειψη" else "Αργότερα").apply {
                    layoutParams = footerBtnLp(activity, marginEndDp = 8)
                    setOnClickListener {
                        if (allowSkip) prefs.setSkippedUpdateTag(release.tagName)
                        handle.dismiss()
                    }
                })
                footer.addView(UiTheme.createButton(activity, p, "Εγκατάσταση", primary = true).apply {
                    layoutParams = footerBtnLp(activity)
                    setOnClickListener {
                        val canInstall = try { activity.packageManager.canRequestPackageInstalls() } catch (_: Throwable) { true }
                        if (!canInstall) {
                            handle.dismiss()
                            showConfirmSheet(
                                activity, p, "Άδεια εγκατάστασης",
                                "Ενεργοποιήστε το «Να επιτρέπεται από αυτή την πηγή» για το ${activity.getString(R.string.app_name)}.",
                                "Ρυθμίσεις"
                            ) {
                                try {
                                    activity.startActivity(
                                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                                    )
                                } catch (_: Throwable) {
                                }
                            }
                            return@setOnClickListener
                        }
                        handle.dismiss()
                        startUpdateDownloadWithProgress(activity, p, release)
                    }
                })
            }
        )
    }

    private fun startUpdateDownloadWithProgress(
        activity: Activity,
        p: ThemePalette,
        release: GitHubReleaseInfo
    ) {
        lateinit var statusText: TextView
        lateinit var bar: ProgressBar
        val handle = AppSheet.show(
            activity = activity,
            p = p,
            title = "Λήψη ενημέρωσης",
            subtitle = release.tagName,
            mode = SheetMode.CONTAINER_EXPAND,
            cancelable = false,
            contentBuilder = { body, _ ->
                statusText = TextView(activity).apply {
                    text = "Λήψη… 0%"
                    setTextColor(p.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(0, 0, 0, UiTheme.dp(activity, 10))
                }
                bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = 0
                }
                body.addView(statusText)
                body.addView(bar)
            }
        )
        AppUpdater.downloadAndInstallApk(
            context = activity,
            release = release,
            onProgress = { pct ->
                if (!activity.isFinishing && !activity.isDestroyed && handle.isShowing()) {
                    bar.progress = pct
                    statusText.text = "Λήψη… $pct%"
                }
            },
            onComplete = { ok, errorMsg ->
                if (!activity.isFinishing && !activity.isDestroyed) {
                    handle.dismiss()
                    if (!ok) {
                        AppSnackbar.show(activity, p, errorMsg ?: "Αποτυχία λήψης ενημέρωσης.")
                    }
                }
            }
        )
    }

    fun showMaintenanceItemActionsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        eval: ItemEvaluation,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val (statusColor, _) = UiTheme.statusColors(p, eval.status)
        AppSheet.show(
            activity = activity,
            p = p,
            title = eval.item.name,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, handle ->
                body.addView(statusBannerRow(activity, p, statusColor, "${MaintenanceEvaluator.formatStatusLabel(eval.status)} • ${MaintenanceEvaluator.formatRemainingDetails(eval)}"))
                body.addView(metaBlock(activity, p, "${MaintenanceEvaluator.formatInterval(eval.item)}\n${MaintenanceEvaluator.formatLastDone(eval.item)}"))
                body.addView(actionButton(activity, p, "Καταχώρηση ως «Έγινε»", primary = true) {
                    handle.dismiss()
                    showMarkDoneDialog(activity, p, prefs, eval.item, anchor, onChanged)
                })
                body.addView(actionButton(activity, p, "Επεξεργασία εργασίας") {
                    handle.dismiss()
                    showItemEditorDialog(activity, p, prefs, eval.item, anchor, onChanged)
                })
                body.addView(actionButton(activity, p, "Διαγραφή", softDanger = true, bottomMarginDp = 0) {
                    val prev = eval.item
                    prefs.deleteItem(prev.id)
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                    handle.dismiss()
                    onChanged()
                    AppSnackbar.show(activity, p, "Διαγράφηκε: ${prev.name}", "Αναίρεση") {
                        prefs.upsertItem(prev)
                        onChanged()
                    }
                })
            }
        )
    }

    fun showDocumentActionsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        eval: DocumentEvaluation,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val (statusColor, _) = UiTheme.statusColors(p, eval.status)
        AppSheet.show(
            activity = activity,
            p = p,
            title = eval.document.name,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, handle ->
                body.addView(statusBannerRow(activity, p, statusColor, "${MaintenanceEvaluator.formatStatusLabel(eval.status)} • ${MaintenanceEvaluator.formatDocumentRemaining(eval)}"))
                val metaLines = ArrayList<String>()
                eval.document.expiryEpochDay?.let { metaLines.add("Λήξη: ${MaintenanceEvaluator.formatDate(it)}") }
                eval.document.renewalMonths?.let { metaLines.add("Ανανέωση κάθε $it μήνες") }
                if (eval.document.note.isNotBlank()) metaLines.add(eval.document.note)
                if (metaLines.isNotEmpty()) body.addView(metaBlock(activity, p, metaLines.joinToString("\n")))

                body.addView(actionButton(activity, p, "Ανανεώθηκε", primary = true) {
                    handle.dismiss()
                    showRenewDocumentDialog(activity, p, prefs, eval.document, anchor, onChanged)
                })
                body.addView(actionButton(activity, p, "Επεξεργασία εγγράφου") {
                    handle.dismiss()
                    showDocumentEditorDialog(activity, p, prefs, eval.document, anchor, onChanged)
                })
                body.addView(actionButton(activity, p, "Διαγραφή", softDanger = true, bottomMarginDp = 0) {
                    val prev = eval.document
                    prefs.deleteDocument(prev.id)
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                    handle.dismiss()
                    onChanged()
                    AppSnackbar.show(activity, p, "Διαγράφηκε: ${prev.name}", "Αναίρεση") {
                        prefs.upsertDocument(prev)
                        onChanged()
                    }
                })
            }
        )
    }

    fun showServiceLogActionsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        entry: ServiceLogEntry,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        AppSheet.show(
            activity = activity,
            p = p,
            title = entry.title,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, handle ->
                val lines = ArrayList<String>()
                lines.add("Ημερομηνία: ${MaintenanceEvaluator.formatDate(entry.epochDay)}")
                lines.add("Οδόμετρο: ${MaintenanceEvaluator.formatKmWhole(entry.odometerKm)}")
                entry.costEur?.let { lines.add("Κόστος: ${MaintenanceEvaluator.formatEur(it)}") }
                if (entry.workshop.isNotBlank()) lines.add("Συνεργείο: ${entry.workshop}")
                if (entry.note.isNotBlank()) lines.add("Σημειώσεις: ${entry.note}")
                body.addView(metaBlock(activity, p, lines.joinToString("\n")))

                body.addView(actionButton(activity, p, "Επεξεργασία καταχώρησης", primary = true) {
                    handle.dismiss()
                    showServiceLogEditorDialog(activity, p, prefs, entry, anchor, onChanged)
                })
                body.addView(actionButton(activity, p, "Διαγραφή", softDanger = true, bottomMarginDp = 0) {
                    val prev = entry
                    prefs.deleteServiceLog(prev.id)
                    handle.dismiss()
                    onChanged()
                    AppSnackbar.show(activity, p, "Διαγράφηκε: ${prev.title}", "Αναίρεση") {
                        prefs.upsertServiceLog(prev)
                        onChanged()
                    }
                })
            }
        )
    }

    fun showQuickCheckSheet(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        kind: String,
        anchor: View? = null,
        onChanged: () -> Unit
    ) {
        val odo = prefs.getOdometerKm()
        val today = LocalDate.now().toEpochDay()
        val title: String
        val status: MaintenanceStatus
        val details = ArrayList<String>()

        when (kind) {
            "oil" -> {
                title = "Λάδι κινητήρα"
                val st = prefs.getOilCheckState()
                val ev = MaintenanceEvaluator.evaluateOilCheck(st, odo)
                status = ev.status
                details.add("Έλεγχος κάθε ${MaintenanceEvaluator.formatKmWhole(st.intervalKm)}")
                ev.remainingKm?.let { rem ->
                    details.add(
                        if (rem <= 0.0) "Ώρα για έλεγχο (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(rem))})"
                        else "Επόμενος έλεγχος σε ${MaintenanceEvaluator.formatKmWhole(rem)}"
                    )
                } ?: details.add("Δεν έχει καταχωρηθεί προηγούμενος έλεγχος.")
                if (st.topUps.isNotEmpty()) {
                    val burn = ev.litersPer1000Km?.let { " • ${MaintenanceEvaluator.formatLiters(it)} / 1.000 km" } ?: ""
                    details.add("Συμπληρώματα: ${st.topUps.size} (${MaintenanceEvaluator.formatLiters(ev.totalLitersAdded)})$burn")
                }
            }
            "tires" -> {
                title = "Ελαστικά"
                val st = prefs.getTireBatteryState()
                val ev = MaintenanceEvaluator.evaluateTireBattery(st, odo, today)
                status = ev.tireStatus
                ev.tireAgeMonths?.let { details.add("Ηλικία: ${MaintenanceEvaluator.formatMonthsAsYearsMonths(it)} (όριο ${st.tireReplacementMaxYears} έτη)") }
                ev.tireKmDriven?.let { driven ->
                    val remTxt = ev.replacementRemainingKm?.let {
                        if (it <= 0.0) " • Ώρα για νέο σετ" else " • υπόλοιπο ${MaintenanceEvaluator.formatKmWhole(it)}"
                    } ?: ""
                    details.add("Σετ: ${MaintenanceEvaluator.formatKmWhole(driven)} / ${MaintenanceEvaluator.formatKmWhole(st.tireReplacementIntervalKm)}$remTxt")
                }
                ev.rotationRemainingKm?.let {
                    details.add(
                        if (it <= 0.0) "Εναλλαγή μπρος-πίσω: εκπρόθεσμη (${MaintenanceEvaluator.formatKmWhole(abs(it))})"
                        else "Εναλλαγή μπρος-πίσω: σε ${MaintenanceEvaluator.formatKmWhole(it)}"
                    )
                }
                if (st.tireNote.isNotBlank()) details.add("Τύπος: ${st.tireNote}")
                if (details.isEmpty()) details.add("Καταχωρήστε το σετ ελαστικών για υπενθυμίσεις.")
            }
            "battery" -> {
                title = "Μπαταρία 12V"
                val st = prefs.getTireBatteryState()
                val ev = MaintenanceEvaluator.evaluateTireBattery(st, odo, today)
                status = ev.batteryStatus
                if (ev.batteryAgeMonths != null && st.batteryInstallEpochDay != null) {
                    details.add("Ηλικία: ${MaintenanceEvaluator.formatMonthsAsYearsMonths(ev.batteryAgeMonths)} (${MaintenanceEvaluator.formatDate(st.batteryInstallEpochDay)})")
                } else {
                    details.add("Δεν έχει καταχωρηθεί ημερομηνία τοποθέτησης.")
                }
                if (st.batteryNote.isNotBlank()) details.add("Τύπος: ${st.batteryNote}")
            }
            else -> {
                title = "Υγραέριο (LPG)"
                val st = prefs.getLpgTankState()
                val ev = MaintenanceEvaluator.evaluateLpgTank(st, odo)
                status = ev.status
                details.add("Αυτονομία δεξαμενής: ${MaintenanceEvaluator.formatKmWhole(st.rangeKm)}")
                ev.remainingKm?.let { rem ->
                    val pct = ev.percentRemaining ?: 0
                    details.add(
                        if (rem <= 0.0) "Ώρα για γέμισμα (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(abs(rem))})"
                        else "Απομένουν περίπου ${MaintenanceEvaluator.formatKmWhole(rem)} ($pct%)"
                    )
                } ?: details.add("Πατήστε «Γέμισα φουλ» μετά τον ανεφοδιασμό.")
            }
        }

        val (statusColor, _) = UiTheme.statusColors(p, status)
        AppSheet.show(
            activity = activity,
            p = p,
            title = title,
            mode = SheetMode.CONTAINER_EXPAND,
            anchor = anchor,
            contentBuilder = { body, handle ->
                body.addView(statusBannerRow(activity, p, statusColor, MaintenanceEvaluator.formatStatusLabel(status)))
                body.addView(metaBlock(activity, p, details.joinToString("\n")))

                when (kind) {
                    "oil" -> {
                        body.addView(actionButton(activity, p, "Έγινε έλεγχος (Εντάξει)", primary = true) {
                            val prev = prefs.getOilCheckState()
                            prefs.recordOilCheck(odo.roundToLong().toDouble(), today, null)
                            AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                            AppMotion.confirmHaptic(it)
                            handle.dismiss()
                            onChanged()
                            AppSnackbar.show(activity, p, "Καταχωρήθηκε έλεγχος λαδιού", "Αναίρεση") {
                                prefs.saveOilCheckState(prev)
                                onChanged()
                            }
                        })
                        body.addView(actionButton(activity, p, "+ Συμπλήρωμα λαδιού") {
                            handle.dismiss()
                            showOilTopUpDialog(activity, p, prefs, anchor, onChanged)
                        })
                        body.addView(actionButton(activity, p, "Διάστημα ελέγχου", bottomMarginDp = 0) {
                            handle.dismiss()
                            showOilSettingsDialog(activity, p, prefs, anchor, onChanged)
                        })
                    }
                    "tires" -> {
                        body.addView(actionButton(activity, p, "Νέο σετ ελαστικών", primary = true) {
                            handle.dismiss()
                            showNewTireSetDialog(activity, p, prefs, anchor, onChanged)
                        })
                        body.addView(actionButton(activity, p, "Εναλλαγή μπρος-πίσω") {
                            val prev = prefs.getTireBatteryState()
                            prefs.saveTireBatteryState(prev.copy(tireLastRotationKm = odo.roundToLong().toDouble(), tireNotifiedCycleKey = null))
                            AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                            AppMotion.confirmHaptic(it)
                            handle.dismiss()
                            onChanged()
                            AppSnackbar.show(activity, p, "Καταχωρήθηκε εναλλαγή ελαστικών", "Αναίρεση") {
                                prefs.saveTireBatteryState(prev)
                                onChanged()
                            }
                        })
                        body.addView(actionButton(activity, p, "Ρυθμίσεις ελαστικών", bottomMarginDp = 0) {
                            handle.dismiss()
                            showTiresSettingsDialog(activity, p, prefs, anchor, onChanged)
                        })
                    }
                    "battery" -> {
                        body.addView(actionButton(activity, p, "Άλλαξα μπαταρία σήμερα", primary = true) {
                            val prev = prefs.getTireBatteryState()
                            prefs.saveTireBatteryState(prev.copy(batteryInstallEpochDay = today, batteryNotifiedCycleKey = null))
                            AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext, today) }
                            AppMotion.confirmHaptic(it)
                            handle.dismiss()
                            onChanged()
                            AppSnackbar.show(activity, p, "Καταχωρήθηκε νέα μπαταρία 12V", "Αναίρεση") {
                                prefs.saveTireBatteryState(prev)
                                onChanged()
                            }
                        })
                        body.addView(actionButton(activity, p, "Ρυθμίσεις μπαταρίας", bottomMarginDp = 0) {
                            handle.dismiss()
                            showBatterySettingsDialog(activity, p, prefs, anchor, onChanged)
                        })
                    }
                    else -> {
                        body.addView(actionButton(activity, p, "Γέμισα φουλ υγραέριο", primary = true) {
                            val prev = prefs.getLpgTankState()
                            prefs.markLpgFilled(odo.roundToLong().toDouble(), today)
                            AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                            AppMotion.confirmHaptic(it)
                            handle.dismiss()
                            onChanged()
                            AppSnackbar.show(activity, p, "Μηδενίστηκε ο μετρητής LPG", "Αναίρεση") {
                                prefs.saveLpgTankState(prev)
                                onChanged()
                            }
                        })
                        body.addView(actionButton(activity, p, "Ρυθμίσεις LPG", bottomMarginDp = 0) {
                            handle.dismiss()
                            showLpgTankSettingsDialog(activity, p, prefs, anchor, onChanged)
                        })
                    }
                }
            }
        )
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun recentWorkshopsFromLog(prefs: PrefsRepository): List<String> =
        prefs.getServiceLog()
            .map { it.workshop.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(8)

    private fun statusBannerRow(activity: Activity, p: ThemePalette, color: Int, text: String): LinearLayout {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = bottomMarginLp(activity, 8)
            addView(UiTheme.statusDot(activity, color, 9))
            addView(TextView(activity).apply {
                this.text = text
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
    }

    private fun metaBlock(activity: Activity, p: ThemePalette, text: String): TextView {
        return TextView(activity).apply {
            this.text = text
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 14))
        }
    }

    private fun actionButton(
        activity: Activity,
        p: ThemePalette,
        label: String,
        primary: Boolean = false,
        softDanger: Boolean = false,
        bottomMarginDp: Int = 8,
        onClick: (View) -> Unit
    ): View {
        return UiTheme.createButton(activity, p, label, primary = primary, softDanger = softDanger).apply {
            layoutParams = bottomMarginLp(activity, bottomMarginDp)
            setOnClickListener { v -> onClick(v) }
        }
    }

    private fun makeSwitchRow(
        activity: Activity,
        p: ThemePalette,
        label: String,
        initial: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout = makeSwitchRowPair(activity, p, label, initial, onToggle).first

    private fun makeSwitchRowPair(
        activity: Activity,
        p: ThemePalette,
        label: String,
        initial: Boolean,
        onToggle: (Boolean) -> Unit
    ): Pair<LinearLayout, Switch> {
        val sw = Switch(activity).apply {
            isChecked = initial
            UiTheme.styleSwitch(this, p)
            setOnCheckedChangeListener { v, checked ->
                AppMotion.tickHaptic(v)
                onToggle(checked)
            }
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiTheme.dp(activity, 48)
            setPadding(0, UiTheme.dp(activity, 6), 0, UiTheme.dp(activity, 6))
            addView(TextView(activity).apply {
                text = label
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(activity, 8)
                }
            })
            addView(sw)
        }
        return row to sw
    }

    private fun makeSelectableChip(
        activity: Activity,
        p: ThemePalette,
        label: String,
        selected: Boolean,
        onClick: () -> Unit
    ): TextView {
        return TextView(activity).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            maxLines = 1
            isClickable = true
            isFocusable = true
            setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 9), UiTheme.dp(activity, 6), UiTheme.dp(activity, 9))
            setOnClickListener {
                AppMotion.tickHaptic(this)
                onClick()
            }
        }.also { styleChip(activity, p, it, selected) }
    }

    private fun styleChip(activity: Activity, p: ThemePalette, tv: TextView, selected: Boolean) {
        tv.background = if (selected) {
            UiTheme.roundedRect(activity, p.accent, 10)
        } else {
            UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
        }
        tv.setTextColor(if (selected) p.accentText else p.secondaryBtnText)
        tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun <T> buildChipGrid(
        activity: Activity,
        items: List<T>,
        columns: Int,
        buildView: (T) -> View
    ): LinearLayout {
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
                layoutParams = bottomMarginLp(activity, 6)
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

    private fun datePickerRow(
        activity: Activity,
        p: ThemePalette,
        initialEpochDay: Long?,
        onPicked: (Long?) -> Unit
    ): View {
        var current = initialEpochDay
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = bottomMarginLp(activity, 8)
        }
        val dateBtn = UiTheme.createButton(
            activity, p,
            current?.let { "Ημ/νία: ${MaintenanceEvaluator.formatDate(it)}" } ?: "Επιλογή ημερομηνίας"
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
        }
        val clearBtn = UiTheme.createButton(activity, p, "Καθαρισμός").apply {
            setOnClickListener {
                current = null
                dateBtn.text = "Επιλογή ημερομηνίας"
                onPicked(null)
            }
        }
        dateBtn.setOnClickListener {
            pickDate(activity, current, p) { picked ->
                current = picked
                dateBtn.text = "Ημ/νία: ${MaintenanceEvaluator.formatDate(picked)}"
                onPicked(picked)
            }
        }
        row.addView(dateBtn)
        row.addView(clearBtn)
        return row
    }

    private fun pickDate(
        activity: Activity,
        initialEpochDay: Long?,
        p: ThemePalette,
        onPicked: (Long) -> Unit
    ) {
        val initial = initialEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
        val themeRes = if (p.isDark) {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        }
        DatePickerDialog(
            activity, themeRes,
            { _, year, monthZero, day -> onPicked(LocalDate.of(year, monthZero + 1, day).toEpochDay()) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth
        ).show()
    }

    private fun fieldLabel(activity: Activity, p: ThemePalette, label: String): TextView {
        return TextView(activity).apply {
            text = label
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, UiTheme.dp(activity, 10), 0, UiTheme.dp(activity, 4))
        }
    }

    private fun footerBtnLp(activity: Activity, marginEndDp: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (marginEndDp > 0) marginEnd = UiTheme.dp(activity, marginEndDp)
        }

    private fun bottomMarginLp(activity: Activity, dp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            if (dp > 0) bottomMargin = UiTheme.dp(activity, dp)
        }

    private fun topMarginLp(activity: Activity, dp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            if (dp > 0) topMargin = UiTheme.dp(activity, dp)
        }
}
