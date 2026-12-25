package gr.corolla.app

import android.app.Activity
import android.app.AlertDialog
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
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

object AppDialogs {

    fun showEditOdometerDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val current = prefs.getOdometerKm()
        val initialKm = if (prefs.isOdometerInitialized() || current >= 0.5) current else 0.0
        val digits = MaintenanceEvaluator.splitOdometerDigits(initialKm)

        val container = dialogVerticalContainer(activity)

        val wheelHousing = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = UiTheme.roundedRect(activity, p.odoPanelBg, 14, p.odoPanelBorder, 2)
            val pad = UiTheme.dp(activity, 12)
            setPadding(pad, pad, pad, pad)
        }

        val microHeader = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        microHeader.addView(View(activity).apply {
            background = UiTheme.roundedRect(activity, p.accent, 2)
            layoutParams = LinearLayout.LayoutParams(
                UiTheme.dp(activity, 18),
                UiTheme.dp(activity, 3)
            ).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
        })
        microHeader.addView(TextView(activity).apply {
            text = "ODO • ΜΗΧΑΝΙΚΟ ΟΔΟΜΕΤΡΟ"
            setTextColor(p.odoPanelSubtext)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.14f
        })

        val livePreview = TextView(activity).apply {
            setTextColor(p.odoPanelText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, UiTheme.dp(activity, 6), 0, UiTheme.dp(activity, 8))
        }

        val wheelsRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val pickers = ArrayList<NumberPicker>(6)
        fun updateLivePreview() {
            val combined = MaintenanceEvaluator.combineOdometerDigits(IntArray(6) { pickers[it].value })
            livePreview.text = MaintenanceEvaluator.formatKmWhole(combined)
        }

        val textSizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            20f,
            activity.resources.displayMetrics
        )
        val dividerHeightPx = UiTheme.dp(activity, 1)
        val wheelHeightPx = UiTheme.dp(activity, 132)

        for (i in 0 until 6) {
            if (i == 3) {
                wheelsRow.addView(TextView(activity).apply {
                    text = "."
                    setTextColor(p.odoPanelSubtext)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(UiTheme.dp(activity, 1), 0, UiTheme.dp(activity, 1), 0)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.MATCH_PARENT
                    )
                })
            }

            val drum = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = UiTheme.roundedRect(activity, 0xFF141923.toInt(), 8, 0xFF2B3444.toInt(), 1)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    val m = UiTheme.dp(activity, 2)
                    marginStart = m
                    marginEnd = m
                }
            }

            val picker = NumberPicker(activity).apply {
                minValue = 0
                maxValue = 9
                value = digits[i]
                wrapSelectorWheel = true
                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
                try {
                    textColor = 0xFFF7FAFC.toInt()
                    textSize = textSizePx
                    selectionDividerHeight = dividerHeightPx
                } catch (_: Throwable) {
                }
                for (c in 0 until childCount) {
                    val child = getChildAt(c)
                    if (child is EditText) {
                        child.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        child.setTextColor(0xFFF7FAFC.toInt())
                        child.isFocusable = false
                        child.isCursorVisible = false
                    }
                }
                setOnValueChangedListener { _, _, _ -> updateLivePreview() }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    wheelHeightPx
                )
            }
            pickers.add(picker)
            drum.addView(picker)
            wheelsRow.addView(drum)
        }
        updateLivePreview()

        wheelHousing.addView(microHeader)
        wheelHousing.addView(livePreview)
        wheelHousing.addView(wheelsRow)

        val manualContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val manualInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 148000"
            if (initialKm >= 0.5) {
                setText(initialKm.roundToLong().toString())
            }
        }
        manualContainer.addView(fieldLabel(activity, p, "Πληκτρολογήστε τα χιλιόμετρα καντράν:"))
        manualContainer.addView(manualInput)

        var manualMode = false
        val toggleModeBtn = UiTheme.createButton(activity, p, "Απλή πληκτρολόγηση").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 10)
            }
            setOnClickListener {
                manualMode = !manualMode
                if (manualMode) {
                    val wheelKm = MaintenanceEvaluator.combineOdometerDigits(IntArray(6) { pickers[it].value })
                    manualInput.setText(wheelKm.toString())
                    manualInput.setSelection(manualInput.text.length)
                    wheelHousing.visibility = View.GONE
                    manualContainer.visibility = View.VISIBLE
                    text = "Περιστροφικοί τροχοί"
                } else {
                    parseWholeKm(manualInput.text?.toString())?.let { km ->
                        val d = MaintenanceEvaluator.splitOdometerDigits(km)
                        for (idx in 0 until 6) {
                            pickers[idx].value = d[idx]
                        }
                        updateLivePreview()
                    }
                    manualContainer.visibility = View.GONE
                    wheelHousing.visibility = View.VISIBLE
                    text = "Απλή πληκτρολόγηση"
                }
            }
        }

        container.addView(wheelHousing)
        container.addView(manualContainer)
        container.addView(toggleModeBtn)

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Χιλιόμετρα καντράν")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)
            .create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value: Double = if (manualMode) {
                parseWholeKm(manualInput.text?.toString()) ?: run {
                    Toast.makeText(activity, "Εισάγετε έγκυρο ακέραιο αριθμό χιλιομέτρων.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            } else {
                MaintenanceEvaluator.combineOdometerDigits(IntArray(6) { pickers[it].value }).toDouble()
            }
            prefs.setOdometerKm(value)
            MaintenanceChecker.checkAndNotify(activity)
            onChanged()
            dialog.dismiss()
        }
    }

    fun showGlobalLeadDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.getGlobalLeadKm().toString())
        }
        UiTheme.dialogBuilder(activity, p)
            .setTitle("Χιλιόμετρα προειδοποίησης")
            .setMessage("Πόσα χιλιόμετρα πριν τη λήξη να ειδοποιεί προεπιλεγμένα η εφαρμογή;")
            .setView(paddedContainer(activity, input))
            .setPositiveButton("Αποθήκευση") { _, _ ->
                val v = input.text?.toString()?.trim()?.toIntOrNull()
                if (v == null || v <= 0) {
                    Toast.makeText(activity, "Βάλτε θετικό αριθμό (π.χ. 1000).", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                prefs.setGlobalLeadKm(v)
                MaintenanceChecker.checkAndNotify(activity)
                onChanged()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    fun showMarkDoneDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        item: MaintenanceItem,
        onChanged: () -> Unit
    ) {
        val odo = prefs.getOdometerKm().roundToLong().toDouble()
        val today = LocalDate.now().toEpochDay()

        val container = dialogVerticalContainer(activity)
        val summary = TextView(activity).apply {
            text = "Καταχώρηση στα ${MaintenanceEvaluator.formatKmWhole(odo)} • ${MaintenanceEvaluator.formatDate(today)}"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 8))
        }
        val costInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Κόστος σε € (προαιρετικό, π.χ. 65)"
        }
        val workshopInput = EditText(activity).apply {
            hint = "Συνεργείο (προαιρετικό)"
        }
        val noteInput = EditText(activity).apply {
            hint = "Σημειώσεις (προαιρετικό, π.χ. 5W-30)"
        }

        container.addView(summary)
        container.addView(fieldLabel(activity, p, "Κόστος (€)"))
        container.addView(costInput)
        container.addView(fieldLabel(activity, p, "Συνεργείο"))
        container.addView(workshopInput)
        container.addView(fieldLabel(activity, p, "Σημειώσεις για το βιβλίο σέρβις"))
        container.addView(noteInput)

        val scroll = ScrollView(activity).apply { addView(container) }

        UiTheme.dialogBuilder(activity, p)
            .setTitle("Έγινε: ${item.name}")
            .setView(scroll)
            .setPositiveButton("Ναι, έγινε") { _, _ ->
                prefs.markItemDone(item.id, odo, today)
                val cost = parseOptionalDecimal(costInput.text?.toString())
                prefs.upsertServiceLog(
                    ServiceLogEntry(
                        id = UUID.randomUUID().toString(),
                        epochDay = today,
                        odometerKm = odo,
                        title = item.name,
                        costEur = cost,
                        workshop = workshopInput.text?.toString()?.trim().orEmpty(),
                        note = noteInput.text?.toString()?.trim().orEmpty()
                    )
                )
                MaintenanceChecker.checkAndNotify(activity, today)
                onChanged()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    fun showItemEditorDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        existing: MaintenanceItem?,
        onChanged: () -> Unit
    ) {
        val container = dialogVerticalContainer(activity)
        val nameInput = EditText(activity).apply {
            hint = "Όνομα εργασίας (π.χ. Λάδια κινητήρα)"
            setText(existing?.name ?: "")
        }
        val intervalKmInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Διάστημα km (προαιρετικό, π.χ. 15000)"
            setText(existing?.intervalKm?.toString() ?: "")
        }
        val intervalMonthsInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Διάστημα σε μήνες (προαιρετικό, π.χ. 12)"
            setText(existing?.intervalMonths?.toString() ?: "")
        }

        val lastKmRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val lastKmInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Τελευταία αλλαγή (km)"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setText(existing?.lastDoneKm?.roundToLong()?.toString() ?: "")
        }
        val fillCurrentKmBtn = UiTheme.createButton(activity, p, "Τρέχοντα").apply {
            setOnClickListener {
                lastKmInput.setText(prefs.getOdometerKm().roundToLong().toString())
            }
        }
        lastKmRow.addView(lastKmInput)
        lastKmRow.addView(fillCurrentKmBtn)

        var selectedEpochDay: Long? = existing?.lastDoneDateEpochDay
        val dateRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(activity, 6), 0, UiTheme.dp(activity, 6))
        }
        val dateBtn = UiTheme.createButton(
            activity,
            p,
            selectedEpochDay?.let { "Ημ/νία: ${MaintenanceEvaluator.formatDate(it)}" } ?: "Επιλογή ημερομηνίας"
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
        }
        val clearDateBtn = UiTheme.createButton(activity, p, "Καθαρισμός").apply {
            setOnClickListener {
                selectedEpochDay = null
                dateBtn.text = "Επιλογή ημερομηνίας"
            }
        }
        dateBtn.setOnClickListener {
            pickDate(activity, selectedEpochDay) { picked ->
                selectedEpochDay = picked
                dateBtn.text = "Ημ/νία: ${MaintenanceEvaluator.formatDate(picked)}"
            }
        }
        dateRow.addView(dateBtn)
        dateRow.addView(clearDateBtn)

        val leadOverrideInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Ειδοποίηση km πριν (προεπιλογή: ${prefs.getGlobalLeadKm()})"
            setText(existing?.leadKmOverride?.toString() ?: "")
        }

        container.addView(fieldLabel(activity, p, "Όνομα εργασίας"))
        container.addView(nameInput)
        container.addView(fieldLabel(activity, p, "Διάστημα σε χιλιόμετρα (km)"))
        container.addView(intervalKmInput)
        container.addView(fieldLabel(activity, p, "Διάστημα σε μήνες"))
        container.addView(intervalMonthsInput)
        container.addView(fieldLabel(activity, p, "Χιλιόμετρα τελευταίας συντήρησης"))
        container.addView(lastKmRow)
        container.addView(fieldLabel(activity, p, "Ημερομηνία τελευταίας συντήρησης"))
        container.addView(dateRow)
        container.addView(fieldLabel(activity, p, "Ειδική προειδοποίηση σε km (προαιρετικό)"))
        container.addView(leadOverrideInput)

        val scroll = ScrollView(activity).apply { addView(container) }
        val builder = UiTheme.dialogBuilder(activity, p)
            .setTitle(if (existing == null) "Νέα συντήρηση" else "Επεξεργασία συντήρησης")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)

        if (existing != null) {
            builder.setNeutralButton("Διαγραφή") { _, _ ->
                UiTheme.dialogBuilder(activity, p)
                    .setTitle("Διαγραφή")
                    .setMessage("Να διαγραφεί η εργασία «${existing.name}»;")
                    .setPositiveButton("Διαγραφή") { _, _ ->
                        prefs.deleteItem(existing.id)
                        onChanged()
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        }

        val dialog = builder.create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = nameInput.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                Toast.makeText(activity, "Συμπληρώστε το όνομα της εργασίας.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intervalKm = parseOptionalPositiveInt(intervalKmInput.text?.toString())
            if (intervalKm == INVALID_INT) {
                Toast.makeText(activity, "Το διάστημα km πρέπει να είναι θετικός αριθμός.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intervalMonths = parseOptionalPositiveInt(intervalMonthsInput.text?.toString())
            if (intervalMonths == INVALID_INT) {
                Toast.makeText(activity, "Οι μήνες πρέπει να είναι θετικός αριθμός.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (intervalKm == null && intervalMonths == null) {
                Toast.makeText(activity, "Βάλτε τουλάχιστον ένα διάστημα (km ή μήνες).", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val lastKmRaw = lastKmInput.text?.toString()?.trim().orEmpty()
            val lastKm = if (lastKmRaw.isEmpty()) null else {
                parseWholeKm(lastKmRaw) ?: run {
                    Toast.makeText(activity, "Μη έγκυρα χιλιόμετρα τελευταίας αλλαγής.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }
            val leadOverride = parseOptionalPositiveInt(leadOverrideInput.text?.toString())
            if (leadOverride == INVALID_INT) {
                Toast.makeText(activity, "Η προειδοποίηση km πρέπει να είναι θετικός αριθμός.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.upsertItem(
                MaintenanceItem(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    name = name,
                    intervalKm = intervalKm,
                    intervalMonths = intervalMonths,
                    lastDoneKm = lastKm,
                    lastDoneDateEpochDay = selectedEpochDay,
                    leadKmOverride = leadOverride,
                    notifiedSoonCycleKey = null,
                    notifiedOverdueCycleKey = null
                )
            )
            MaintenanceChecker.checkAndNotify(activity)
            onChanged()
            dialog.dismiss()
        }
    }

    fun showOilSettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val curr = prefs.getOilCheckState()
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(curr.intervalKm.toString())
        }
        UiTheme.dialogBuilder(activity, p)
            .setTitle("Διάστημα ελέγχου λαδιού")
            .setMessage("Κάθε πόσα km θέλετε υπενθύμιση για έλεγχο στάθμης λαδιού;")
            .setView(paddedContainer(activity, input))
            .setPositiveButton("Αποθήκευση") { _, _ ->
                val v = input.text?.toString()?.trim()?.toIntOrNull()
                if (v == null || v < 200) {
                    Toast.makeText(activity, "Βάλτε αριθμό τουλάχιστον 200 km (π.χ. 1500).", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                prefs.saveOilCheckState(curr.copy(intervalKm = v, notifiedCycleKey = null))
                MaintenanceChecker.checkAndNotify(activity)
                onChanged()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    fun showOilTopUpDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val container = dialogVerticalContainer(activity)
        val litersInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Λίτρα που προσθέσατε (π.χ. 0.5)"
        }
        val noteInput = EditText(activity).apply {
            hint = "Σημείωση (προαιρετικό, π.χ. 5W-30)"
        }
        container.addView(fieldLabel(activity, p, "Ποσότητα λαδιού (λίτρα)"))
        container.addView(litersInput)
        container.addView(fieldLabel(activity, p, "Σημείωση"))
        container.addView(noteInput)

        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Συμπλήρωμα λαδιού")
            .setView(container)
            .setPositiveButton("Καταχώρηση", null)
            .setNegativeButton("Ακύρωση", null)
            .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val liters = parseOptionalDecimal(litersInput.text?.toString())
            if (liters == null || liters <= 0.0 || liters > 6.0) {
                Toast.makeText(activity, "Βάλτε έγκυρα λίτρα (π.χ. 0,5).", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val odo = prefs.getOdometerKm().roundToLong().toDouble()
            val today = LocalDate.now().toEpochDay()
            prefs.recordOilCheck(
                currentKm = odo,
                todayEpochDay = today,
                litersAdded = liters,
                note = noteInput.text?.toString()?.trim().orEmpty()
            )
            MaintenanceChecker.checkAndNotify(activity, today)
            onChanged()
            dialog.dismiss()
        }
    }

    fun showTiresSettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val state = prefs.getTireBatteryState()
        val container = dialogVerticalContainer(activity)

        val notifyRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(activity, 8))
        }
        notifyRow.addView(TextView(activity).apply {
            text = "Ειδοποίηση για αλλαγή ελαστικών"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val notifySwitch = Switch(activity).apply {
            isChecked = state.tireReplacementNotifyEnabled
            UiTheme.styleSwitch(this, p)
        }
        notifyRow.addView(notifySwitch)

        val tireKmRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tireKmInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Χιλιόμετρα τοποθέτησης"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
            setText(state.tireInstallKm?.roundToLong()?.toString() ?: "")
        }
        val fillTireKmBtn = UiTheme.createButton(activity, p, "Τρέχοντα").apply {
            setOnClickListener { tireKmInput.setText(prefs.getOdometerKm().roundToLong().toString()) }
        }
        tireKmRow.addView(tireKmInput)
        tireKmRow.addView(fillTireKmBtn)

        var tireDate: Long? = state.tireInstallEpochDay
        val tireDateRow = datePickerRow(activity, p, tireDate) { picked -> tireDate = picked }

        val rotKmRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val rotKmInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Τελευταία εναλλαγή μπρος-πίσω (km)"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
            setText(state.tireLastRotationKm?.roundToLong()?.toString() ?: "")
        }
        val fillRotKmBtn = UiTheme.createButton(activity, p, "Τρέχοντα").apply {
            setOnClickListener { rotKmInput.setText(prefs.getOdometerKm().roundToLong().toString()) }
        }
        rotKmRow.addView(rotKmInput)
        rotKmRow.addView(fillRotKmBtn)

        val replaceIntervalInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 50000"
            setText(state.tireReplacementIntervalKm.toString())
        }
        val replaceWarnInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 5000"
            setText(state.tireReplacementWarnKm.toString())
        }
        val replaceYearsInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 5"
            setText(state.tireReplacementMaxYears.toString())
        }

        val tireNoteInput = EditText(activity).apply {
            hint = "Μάρκα / διάσταση ελαστικών (προαιρετικό)"
            setText(state.tireNote)
        }

        container.addView(notifyRow)
        container.addView(fieldLabel(activity, p, "Χιλιόμετρα τοποθέτησης"))
        container.addView(tireKmRow)
        container.addView(fieldLabel(activity, p, "Ημερομηνία τοποθέτησης"))
        container.addView(tireDateRow)
        container.addView(fieldLabel(activity, p, "Τελευταία εναλλαγή μπρος-πίσω (km)"))
        container.addView(rotKmRow)
        container.addView(fieldLabel(activity, p, "Όριο αλλαγής σετ (km)"))
        container.addView(replaceIntervalInput)
        container.addView(fieldLabel(activity, p, "Ειδοποίηση πριν από (km)"))
        container.addView(replaceWarnInput)
        container.addView(fieldLabel(activity, p, "Μέγιστη ηλικία ελαστικών (έτη)"))
        container.addView(replaceYearsInput)
        container.addView(fieldLabel(activity, p, "Μάρκα / διάσταση ελαστικών (προαιρετικό)"))
        container.addView(tireNoteInput)

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Ρυθμίσεις Ελαστικών")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)
            .create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val tireKmRaw = tireKmInput.text?.toString()?.trim().orEmpty()
            val tireKm = if (tireKmRaw.isEmpty()) null else {
                parseWholeKm(tireKmRaw) ?: run {
                    Toast.makeText(activity, "Μη έγκυρα km ελαστικών.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }
            val rotKmRaw = rotKmInput.text?.toString()?.trim().orEmpty()
            val rotKm = if (rotKmRaw.isEmpty()) null else {
                parseWholeKm(rotKmRaw) ?: run {
                    Toast.makeText(activity, "Μη έγκυρα km εναλλαγής.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }
            val intervalKm = parseWholeKm(replaceIntervalInput.text?.toString())?.roundToLong()?.toInt()
            if (intervalKm == null || intervalKm < 5_000 || intervalKm > 200_000) {
                Toast.makeText(activity, "Όριο αλλαγής ελαστικών: 5.000 – 200.000 km.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val warnKm = parseWholeKm(replaceWarnInput.text?.toString())?.roundToLong()?.toInt()
            if (warnKm == null || warnKm < 500 || warnKm >= intervalKm) {
                Toast.makeText(activity, "Ειδοποίηση: από 500 km έως μικρότερη από το όριο αλλαγής.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val maxYears = replaceYearsInput.text?.toString()?.trim()?.toIntOrNull()
            if (maxYears == null || maxYears < 2 || maxYears > 10) {
                Toast.makeText(activity, "Μέγιστη ηλικία ελαστικών: 2 – 10 έτη.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val latest = prefs.getTireBatteryState()
            prefs.saveTireBatteryState(
                latest.copy(
                    tireInstallKm = tireKm,
                    tireInstallEpochDay = tireDate,
                    tireLastRotationKm = rotKm,
                    tireNote = tireNoteInput.text?.toString()?.trim().orEmpty(),
                    tireNotifiedCycleKey = null,
                    tireReplacementIntervalKm = intervalKm,
                    tireReplacementWarnKm = warnKm,
                    tireReplacementMaxYears = maxYears,
                    tireReplacementNotifyEnabled = notifySwitch.isChecked,
                    tireReplaceNotifiedSoonKey = null,
                    tireReplaceNotifiedOverdueKey = null
                )
            )
            MaintenanceChecker.checkAndNotify(activity)
            onChanged()
            dialog.dismiss()
        }
    }

    fun showVehicleInfoDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onVehicleChanged: () -> Unit,
        onOpenAppearance: () -> Unit
    ) {
        val profile = prefs.getVehicleProfile()
        val container = dialogVerticalContainer(activity)
        val specs = buildList {
            add("Όνομα" to profile.resolvedDisplayName())
            if (profile.make.isNotBlank()) add("Μάρκα" to profile.make)
            if (profile.model.isNotBlank()) add("Μοντέλο" to profile.model)
            if (profile.modelSpec.isNotBlank() && profile.modelSpec != listOf(profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ")) {
                add("Έκδοση" to profile.modelSpec)
            }
            if (profile.year.isNotBlank()) add("Έτος" to profile.year)
            add("Καύσιμο" to profile.effectiveFuelLabel())
            if (profile.fuelType != FuelType.ELECTRIC) {
                add("Χρονισμός" to profile.timingType.label)
            }
            if (profile.engine.isNotBlank()) add("Κινητήρας" to profile.engine)
            if (profile.oilSpec.isNotBlank()) add("Λάδια" to profile.oilSpec)
            if (profile.licensePlate.isNotBlank()) add("Πινακίδα" to profile.licensePlate)
            if (profile.vin.isNotBlank()) add("Αριθμός πλαισίου (VIN)" to profile.vin)
            if (profile.notes.isNotBlank()) add("Σημειώσεις" to profile.notes)
            add("Οδόμετρο" to MaintenanceEvaluator.formatKmWhole(prefs.getOdometerKm()))
            add(
                "Έκδοση εφαρμογής" to
                    "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) • ${AppUpdater.currentChannel().label}"
            )
        }
        specs.forEachIndexed { idx, (label, value) ->
            if (idx > 0) {
                container.addView(UiTheme.horizontalDivider(activity, p))
            }
            container.addView(TextView(activity).apply {
                text = label
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            container.addView(TextView(activity).apply {
                text = value
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, UiTheme.dp(activity, 2), 0, UiTheme.dp(activity, 2))
            })
        }

        container.addView(UiTheme.horizontalDivider(activity, p))
        val editBtn = UiTheme.createButton(activity, p, "Επεξεργασία οχήματος", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 4)
            }
        }
        val appearanceBtn = UiTheme.createButton(activity, p, "Στυλ οδομέτρου & εμφάνιση").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 8)
            }
        }
        val wizardBtn = UiTheme.createButton(activity, p, "Οδηγός νέου οχήματος").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 8)
            }
        }
        container.addView(editBtn)
        container.addView(appearanceBtn)
        container.addView(wizardBtn)

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Στοιχεία οχήματος")
            .setView(scroll)
            .setPositiveButton("Κλείσιμο", null)
            .create()

        editBtn.setOnClickListener {
            dialog.dismiss()
            showEditVehicleProfileDialog(activity, p, prefs, onVehicleChanged)
        }
        appearanceBtn.setOnClickListener {
            dialog.dismiss()
            onOpenAppearance()
        }
        wizardBtn.setOnClickListener {
            dialog.dismiss()
            showVehicleSetupWizard(activity, p, prefs, isFirstRun = false, onCompleted = onVehicleChanged)
        }
        dialog.show()
    }

    fun showVehicleSetupWizard(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        isFirstRun: Boolean,
        onCompleted: () -> Unit
    ) {
        val current = prefs.getVehicleProfile()
        var selectedFuel = current.fuelType
        var selectedTiming = current.timingType

        val container = dialogVerticalContainer(activity)
        container.addView(TextView(activity).apply {
            text = if (isFirstRun) {
                "Συμπληρώστε τα στοιχεία του αυτοκινήτου σας για να προσαρμοστεί αυτόματα το πρόγραμμα σέρβις, τα έγγραφα και οι ειδοποιήσεις."
            } else {
                "Επιλέξτε τα στοιχεία του νέου οχήματος. Μπορείτε να εφαρμόσετε το αντίστοιχο πρότυπο συντήρησης."
            }
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 8))
        })

        val makeInput = EditText(activity).apply {
            hint = "π.χ. Toyota, VW, Peugeot, Hyundai"
            setText(current.make)
            setSingleLine(true)
        }
        val modelInput = EditText(activity).apply {
            hint = "π.χ. Golf, 208, i20, Yaris"
            setText(current.model)
            setSingleLine(true)
        }
        val yearInput = EditText(activity).apply {
            hint = "π.χ. 2018"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(current.year)
            setSingleLine(true)
        }
        val engineInput = EditText(activity).apply {
            hint = "π.χ. 1.0 TSI, 1.4 VVT-i, 1.5 dCi (προαιρετικό)"
            setText(current.engine)
            setSingleLine(true)
        }
        val odoInput = EditText(activity).apply {
            hint = "π.χ. 112500 (προαιρετικό)"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (prefs.isOdometerInitialized()) {
                setText(prefs.getOdometerKm().roundToLong().toString())
            }
            setSingleLine(true)
        }

        container.addView(fieldLabel(activity, p, "Δημοφιλείς μάρκες"))
        val popularMakes = listOf("Toyota", "VW", "Peugeot", "Hyundai", "BMW", "Opel", "Ford", "Fiat", "Kia", "Mercedes", "Nissan", "Tesla")
        val makeChipViews = mutableMapOf<String, TextView>()
        fun styleSelectableChip(tv: TextView, selected: Boolean) {
            tv.background = if (selected) {
                UiTheme.roundedRect(activity, p.accent, 10)
            } else {
                UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
            }
            tv.setTextColor(if (selected) p.accentText else p.secondaryBtnText)
            tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        fun refreshMakeChips() {
            val typed = makeInput.text?.toString()?.trim().orEmpty()
            makeChipViews.forEach { (m, tv) -> styleSelectableChip(tv, m.equals(typed, ignoreCase = true)) }
        }
        container.addView(buildChipGrid(activity, popularMakes, columns = 4) { makeName ->
            val tv = TextView(activity).apply {
                text = makeName
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                gravity = Gravity.CENTER
                maxLines = 1
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 8), UiTheme.dp(activity, 4), UiTheme.dp(activity, 8))
                setOnClickListener {
                    makeInput.setText(makeName)
                    makeInput.setSelection(makeName.length)
                    refreshMakeChips()
                }
            }
            makeChipViews[makeName] = tv
            tv
        })
        refreshMakeChips()

        container.addView(fieldLabel(activity, p, "Μάρκα"))
        container.addView(makeInput)
        container.addView(fieldLabel(activity, p, "Μοντέλο"))
        container.addView(modelInput)

        val yearEngRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val yearCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
        }
        yearCol.addView(fieldLabel(activity, p, "Έτος"))
        yearCol.addView(yearInput)
        val engCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f)
        }
        engCol.addView(fieldLabel(activity, p, "Κινητήρας"))
        engCol.addView(engineInput)
        yearEngRow.addView(yearCol)
        yearEngRow.addView(engCol)
        container.addView(yearEngRow)

        container.addView(fieldLabel(activity, p, "Τύπος καυσίμου"))
        val fuelButtons = mutableMapOf<FuelType, TextView>()
        val timingLabel = fieldLabel(activity, p, "Χρονισμός κινητήρα")
        val timingButtons = mutableMapOf<TimingType, TextView>()
        lateinit var timingGrid: LinearLayout

        fun refreshFuelAndTiming() {
            fuelButtons.forEach { (ft, tv) -> styleSelectableChip(tv, ft == selectedFuel) }
            val isEv = selectedFuel == FuelType.ELECTRIC
            timingLabel.visibility = if (isEv) View.GONE else View.VISIBLE
            timingGrid.visibility = if (isEv) View.GONE else View.VISIBLE
            if (isEv) {
                selectedTiming = TimingType.NONE
            } else if (selectedTiming == TimingType.NONE) {
                selectedTiming = TimingType.CHAIN
            }
            timingButtons.forEach { (tt, tv) -> styleSelectableChip(tv, tt == selectedTiming) }
        }

        container.addView(buildChipGrid(activity, FuelType.values().toList(), columns = 3) { ft ->
            val tv = TextView(activity).apply {
                text = ft.shortLabel
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                maxLines = 1
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 9), UiTheme.dp(activity, 6), UiTheme.dp(activity, 9))
                setOnClickListener {
                    selectedFuel = ft
                    refreshFuelAndTiming()
                }
            }
            fuelButtons[ft] = tv
            tv
        })

        timingGrid = buildChipGrid(activity, listOf(TimingType.CHAIN, TimingType.BELT), columns = 2) { tt ->
            val tv = TextView(activity).apply {
                text = tt.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                maxLines = 1
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 9), UiTheme.dp(activity, 6), UiTheme.dp(activity, 9))
                setOnClickListener {
                    selectedTiming = tt
                    refreshFuelAndTiming()
                }
            }
            timingButtons[tt] = tv
            tv
        }
        container.addView(timingLabel)
        container.addView(timingGrid)
        refreshFuelAndTiming()

        if (isFirstRun || !prefs.isOdometerInitialized()) {
            container.addView(fieldLabel(activity, p, "Τρέχοντα χιλιόμετρα (km)"))
            container.addView(odoInput)
        }

        val applyScheduleSwitch = Switch(activity).apply {
            text = "Προσαρμογή προγράμματος σέρβις & εγγράφων"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            isChecked = isFirstRun
            UiTheme.styleSwitch(this, p)
            setPadding(0, UiTheme.dp(activity, 12), 0, UiTheme.dp(activity, 4))
        }
        container.addView(applyScheduleSwitch)

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle(if (isFirstRun) "Ρύθμιση οχήματος" else "Οδηγός νέου οχήματος")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση & Ρύθμιση", null)
            .setNegativeButton(if (isFirstRun) "Παράλειψη" else "Ακύρωση") { _, _ ->
                if (isFirstRun) {
                    prefs.setVehicleConfigured(true)
                }
            }
            .create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val make = makeInput.text?.toString()?.trim().orEmpty()
            val model = modelInput.text?.toString()?.trim().orEmpty()
            if (make.isEmpty() && model.isEmpty()) {
                Toast.makeText(activity, "Συμπληρώστε τουλάχιστον μάρκα ή μοντέλο.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val display = listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ")
            val odoKm = if (isFirstRun || !prefs.isOdometerInitialized()) {
                parseWholeKm(odoInput.text?.toString())
            } else {
                null
            }
            val profile = current.copy(
                displayName = display,
                make = make,
                model = model,
                modelSpec = display,
                year = yearInput.text?.toString()?.trim().orEmpty(),
                engine = engineInput.text?.toString()?.trim().orEmpty(),
                fuelType = selectedFuel,
                timingType = selectedTiming,
                fuel = selectedFuel.label
            )
            prefs.applyVehicleSetup(
                profile = profile,
                applyRecommendedSchedule = applyScheduleSwitch.isChecked,
                initialOdometerKm = odoKm
            )
            onCompleted()
            dialog.dismiss()
            Toast.makeText(activity, "Η εφαρμογή ρυθμίστηκε για $display!", Toast.LENGTH_SHORT).show()
        }
    }

    fun showOdometerStylePickerDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onApplied: () -> Unit
    ) {
        val appearance = prefs.getAppAppearance()
        var selectedStyle = appearance.odometerStyle
        val container = dialogVerticalContainer(activity)

        val previewOdo = OdometerView(activity).apply {
            setVisuals(selectedStyle, p)
            setOdometer(
                totalKm = prefs.getOdometerKm(),
                tripKm = TrackingState.current.currentTripKm,
                gpsActive = TrackingState.current.gpsActive,
                animate = false
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(activity, 124)
            ).apply {
                bottomMargin = UiTheme.dp(activity, 12)
            }
        }
        container.addView(previewOdo)

        val optionCards = mutableMapOf<OdometerStyle, LinearLayout>()
        val optionTitles = mutableMapOf<OdometerStyle, TextView>()
        val optionSubs = mutableMapOf<OdometerStyle, TextView>()

        fun refreshOptions() {
            previewOdo.setVisuals(selectedStyle, p)
            OdometerStyle.values().forEach { style ->
                val isSel = style == selectedStyle
                optionCards[style]?.background = if (isSel) {
                    UiTheme.roundedRect(activity, p.accentSoftBg, 12, p.accent, 2)
                } else {
                    UiTheme.roundedRect(activity, p.bg, 12, p.cardBorder, 1)
                }
                optionTitles[style]?.setTextColor(if (isSel) p.accent else p.textPrimary)
                optionSubs[style]?.setTextColor(p.textSecondary)
            }
        }

        OdometerStyle.values().forEach { style ->
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                val pad = UiTheme.dp(activity, 12)
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = UiTheme.dp(activity, 8)
                }
                setOnClickListener {
                    selectedStyle = style
                    refreshOptions()
                }
            }
            val titleTv = TextView(activity).apply {
                text = style.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.DEFAULT_BOLD
            }
            val subTv = TextView(activity).apply {
                text = style.description
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, UiTheme.dp(activity, 2), 0, 0)
            }
            card.addView(titleTv)
            card.addView(subTv)
            optionCards[style] = card
            optionTitles[style] = titleTv
            optionSubs[style] = subTv
            container.addView(card)
        }
        refreshOptions()

        val scroll = ScrollView(activity).apply { addView(container) }
        UiTheme.dialogBuilder(activity, p)
            .setTitle("Στυλ οδομέτρου")
            .setView(scroll)
            .setPositiveButton("Εφαρμογή") { _, _ ->
                prefs.saveAppAppearance(appearance.copy(odometerStyle = selectedStyle))
                onApplied()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    fun showEditVehicleProfileDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val current = prefs.getVehicleProfile()
        var selectedFuel = current.fuelType
        var selectedTiming = current.timingType
        val container = dialogVerticalContainer(activity)

        val displayNameInput = EditText(activity).apply {
            hint = "π.χ. Golf GTI, Yaris Hybrid"
            setText(current.displayName)
        }
        val makeInput = EditText(activity).apply {
            hint = "π.χ. Toyota, VW, Peugeot"
            setText(current.make)
        }
        val modelInput = EditText(activity).apply {
            hint = "π.χ. Golf, 208, i20"
            setText(current.model)
        }
        val yearInput = EditText(activity).apply {
            hint = "π.χ. 2018"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(current.year)
        }
        val engineInput = EditText(activity).apply {
            hint = "π.χ. 1.0 TSI, 1.5 dCi, 1.4 VVT-i"
            setText(current.engine)
        }
        val oilSpecInput = EditText(activity).apply {
            hint = "π.χ. 5W-30 • 15.000 km / 12 μήνες"
            setText(current.oilSpec)
        }
        val plateInput = EditText(activity).apply {
            hint = "π.χ. ΑΒΓ-1234 (προαιρετικό)"
            setText(current.licensePlate)
        }
        val vinInput = EditText(activity).apply {
            hint = "17 χαρακτήρες (προαιρετικό)"
            setText(current.vin)
        }
        val notesInput = EditText(activity).apply {
            hint = "Σημειώσεις (προαιρετικό)"
            setText(current.notes)
        }

        container.addView(fieldLabel(activity, p, "Όνομα εμφάνισης (κεφαλίδα)"))
        container.addView(displayNameInput)
        container.addView(fieldLabel(activity, p, "Μάρκα"))
        container.addView(makeInput)
        container.addView(fieldLabel(activity, p, "Μοντέλο"))
        container.addView(modelInput)
        container.addView(fieldLabel(activity, p, "Έτος κυκλοφορίας"))
        container.addView(yearInput)

        fun styleChip(tv: TextView, selected: Boolean) {
            tv.background = if (selected) {
                UiTheme.roundedRect(activity, p.accent, 10)
            } else {
                UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
            }
            tv.setTextColor(if (selected) p.accentText else p.secondaryBtnText)
            tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

        val fuelButtons = mutableMapOf<FuelType, TextView>()
        val timingLabel = fieldLabel(activity, p, "Χρονισμός κινητήρα")
        val timingButtons = mutableMapOf<TimingType, TextView>()
        lateinit var timingGrid: LinearLayout
        fun refreshFT() {
            fuelButtons.forEach { (ft, tv) -> styleChip(tv, ft == selectedFuel) }
            val isEv = selectedFuel == FuelType.ELECTRIC
            timingLabel.visibility = if (isEv) View.GONE else View.VISIBLE
            timingGrid.visibility = if (isEv) View.GONE else View.VISIBLE
            if (isEv) selectedTiming = TimingType.NONE
            else if (selectedTiming == TimingType.NONE) selectedTiming = TimingType.CHAIN
            timingButtons.forEach { (tt, tv) -> styleChip(tv, tt == selectedTiming) }
        }

        container.addView(fieldLabel(activity, p, "Τύπος καυσίμου"))
        container.addView(buildChipGrid(activity, FuelType.values().toList(), columns = 3) { ft ->
            val tv = TextView(activity).apply {
                text = ft.shortLabel
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                maxLines = 1
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 8), UiTheme.dp(activity, 6), UiTheme.dp(activity, 8))
                setOnClickListener {
                    selectedFuel = ft
                    refreshFT()
                }
            }
            fuelButtons[ft] = tv
            tv
        })
        timingGrid = buildChipGrid(activity, listOf(TimingType.CHAIN, TimingType.BELT), columns = 2) { tt ->
            val tv = TextView(activity).apply {
                text = tt.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                maxLines = 1
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 8), UiTheme.dp(activity, 6), UiTheme.dp(activity, 8))
                setOnClickListener {
                    selectedTiming = tt
                    refreshFT()
                }
            }
            timingButtons[tt] = tv
            tv
        }
        container.addView(timingLabel)
        container.addView(timingGrid)
        refreshFT()

        container.addView(fieldLabel(activity, p, "Κινητήρας"))
        container.addView(engineInput)
        container.addView(fieldLabel(activity, p, "Προδιαγραφή λαδιών"))
        container.addView(oilSpecInput)
        container.addView(fieldLabel(activity, p, "Αριθμός κυκλοφορίας (προαιρετικό)"))
        container.addView(plateInput)
        container.addView(fieldLabel(activity, p, "VIN / Πλαίσιο (προαιρετικό)"))
        container.addView(vinInput)
        container.addView(fieldLabel(activity, p, "Σημειώσεις (προαιρετικό)"))
        container.addView(notesInput)

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Επεξεργασία οχήματος")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)
            .create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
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
                year = yearInput.text?.toString()?.trim().orEmpty(),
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
            onChanged()
            dialog.dismiss()
        }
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
                row.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
                })
            }
            grid.addView(row)
        }
        return grid
    }

    fun showAppearanceDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onApplied: () -> Unit
    ) {
        var draft = prefs.getAppAppearance()
        val systemIsDark = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val carName = prefs.getVehicleProfile().displayName

        val container = dialogVerticalContainer(activity)

        // Live preview card
        val previewOuter = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(activity, 12)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(activity, 8)
            }
        }
        val previewHeader = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(activity, 8)
            }
        }
        val previewTitle = TextView(activity).apply {
            text = carName
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val previewBadge = TextView(activity).apply {
            text = "Αναμονή"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(UiTheme.dp(activity, 8), UiTheme.dp(activity, 3), UiTheme.dp(activity, 8), UiTheme.dp(activity, 3))
        }
        previewHeader.addView(previewTitle)
        previewHeader.addView(previewBadge)

        val previewCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(activity, 10)
            setPadding(pad, pad, pad, pad)
        }
        val previewOdoRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val previewOdoBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 6), UiTheme.dp(activity, 10), UiTheme.dp(activity, 6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
        }
        val previewOdoText = TextView(activity).apply {
            text = MaintenanceEvaluator.formatKmWhole(prefs.getOdometerKm())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.MONOSPACE
        }
        previewOdoBox.addView(previewOdoText)

        val previewBtn = TextView(activity).apply {
            text = "Επιλογή"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 7), UiTheme.dp(activity, 12), UiTheme.dp(activity, 7))
        }
        previewOdoRow.addView(previewOdoBox)
        previewOdoRow.addView(previewBtn)
        previewCard.addView(previewOdoRow)

        val previewMeta = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, UiTheme.dp(activity, 6), 0, 0)
        }
        previewOuter.addView(previewHeader)
        previewOuter.addView(previewCard)
        previewOuter.addView(previewMeta)
        container.addView(previewOuter)

        // Theme mode buttons
        container.addView(fieldLabel(activity, p, "Θέμα εμφάνισης"))
        val modeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 4)
            }
        }
        val modeButtons = mutableMapOf<ThemeModePref, TextView>()
        val modes = ThemeModePref.values()
        modes.forEachIndexed { idx, mode ->
            val btn = TextView(activity).apply {
                text = mode.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 9), UiTheme.dp(activity, 6), UiTheme.dp(activity, 9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < modes.lastIndex) marginEnd = UiTheme.dp(activity, 6)
                }
            }
            modeButtons[mode] = btn
            modeRow.addView(btn)
        }
        container.addView(modeRow)

        // Surface style buttons
        container.addView(fieldLabel(activity, p, "Στυλ επιφανειών"))
        val surfaceRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 4)
            }
        }
        val surfaceButtons = mutableMapOf<SurfaceStylePref, TextView>()
        val surfaces = SurfaceStylePref.values()
        surfaces.forEachIndexed { idx, surface ->
            val btn = TextView(activity).apply {
                text = surface.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 9), UiTheme.dp(activity, 6), UiTheme.dp(activity, 9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < surfaces.lastIndex) marginEnd = UiTheme.dp(activity, 6)
                }
            }
            surfaceButtons[surface] = btn
            surfaceRow.addView(btn)
        }
        container.addView(surfaceRow)

        // Odometer style selector (2x2 grid)
        container.addView(fieldLabel(activity, p, "Στυλ οδομέτρου"))
        val odoStyleButtons = mutableMapOf<OdometerStyle, TextView>()
        container.addView(buildChipGrid(activity, OdometerStyle.values().toList(), columns = 2) { os ->
            val btn = TextView(activity).apply {
                text = os.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(UiTheme.dp(activity, 6), UiTheme.dp(activity, 9), UiTheme.dp(activity, 6), UiTheme.dp(activity, 9))
            }
            odoStyleButtons[os] = btn
            btn
        })

        // Accent color presets (2 columns x 3 rows)
        container.addView(fieldLabel(activity, p, "Χρώμα έμφασης"))
        val presetContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 4)
            }
        }
        val presetViews = mutableMapOf<AccentPreset, LinearLayout>()
        val presetLabels = mutableMapOf<AccentPreset, TextView>()
        val presets = AccentPreset.values()
        for (rowIdx in presets.indices step 2) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = UiTheme.dp(activity, 6)
                }
            }
            for (col in 0..1) {
                val itemIdx = rowIdx + col
                if (itemIdx < presets.size) {
                    val preset = presets[itemIdx]
                    val pill = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        isFocusable = true
                        setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 8), UiTheme.dp(activity, 10), UiTheme.dp(activity, 8))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (col == 0) marginEnd = UiTheme.dp(activity, 6)
                        }
                    }
                    val dot = View(activity).apply {
                        background = UiTheme.roundedRect(activity, preset.colorInt, 9)
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(activity, 18), UiTheme.dp(activity, 18)).apply {
                            marginEnd = UiTheme.dp(activity, 8)
                        }
                    }
                    val label = TextView(activity).apply {
                        text = preset.label
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    pill.addView(dot)
                    pill.addView(label)
                    presetViews[preset] = pill
                    presetLabels[preset] = label
                    row.addView(pill)
                } else {
                    row.addView(View(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    })
                }
            }
            presetContainer.addView(row)
        }
        container.addView(presetContainer)

        // Custom HEX color row
        container.addView(fieldLabel(activity, p, "Προσαρμοσμένο χρώμα HEX"))
        val hexRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 4)
            }
        }
        val hexSwatch = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(activity, 34), UiTheme.dp(activity, 34)).apply {
                marginEnd = UiTheme.dp(activity, 10)
            }
        }
        val hexInput = EditText(activity).apply {
            hint = "#EB0A1E"
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val hexClearBtn = UiTheme.createButton(activity, p, "Εκκαθάριση").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = UiTheme.dp(activity, 8)
            }
        }
        hexRow.addView(hexSwatch)
        hexRow.addView(hexInput)
        hexRow.addView(hexClearBtn)
        container.addView(hexRow)

        val hexStatusView = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, UiTheme.dp(activity, 3), 0, 0)
        }
        container.addView(hexStatusView)

        val hexGuard = booleanArrayOf(true)

        fun updateUiFromDraft() {
            val previewP = UiTheme.resolvePalette(systemIsDark, draft)

            previewOuter.background = UiTheme.roundedRect(activity, previewP.bg, 12, previewP.cardBorder, 1)
            previewTitle.setTextColor(previewP.headerText)
            previewBadge.setTextColor(previewP.textSecondary)
            previewBadge.background = UiTheme.roundedRect(activity, previewP.secondaryBtnBg, 14)
            previewCard.background = UiTheme.roundedRect(activity, previewP.cardBg, 10, previewP.cardBorder, 1)
            previewOdoBox.background = UiTheme.roundedRect(activity, previewP.odoPanelBg, 8, previewP.odoPanelBorder, 1)
            previewOdoText.setTextColor(previewP.odoPanelText)
            previewBtn.background = UiTheme.roundedRect(activity, previewP.accent, 8)
            previewBtn.setTextColor(previewP.accentText)
            previewMeta.text = "Προεπισκόπηση: ${draft.themeMode.label} • ${draft.surfaceStyle.label} • ${UiTheme.formatHexColor(previewP.accent)}"
            previewMeta.setTextColor(previewP.textSecondary)

            modeButtons.forEach { (mode, btn) ->
                val selected = mode == draft.themeMode
                btn.background = if (selected) {
                    UiTheme.roundedRect(activity, previewP.accent, 10)
                } else {
                    UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
                }
                btn.setTextColor(if (selected) previewP.accentText else p.secondaryBtnText)
            }

            surfaceButtons.forEach { (surface, btn) ->
                val selected = surface == draft.surfaceStyle
                btn.background = if (selected) {
                    UiTheme.roundedRect(activity, previewP.accent, 10)
                } else {
                    UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
                }
                btn.setTextColor(if (selected) previewP.accentText else p.secondaryBtnText)
            }

            odoStyleButtons.forEach { (os, btn) ->
                val selected = os == draft.odometerStyle
                btn.background = if (selected) {
                    UiTheme.roundedRect(activity, previewP.accent, 10)
                } else {
                    UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
                }
                btn.setTextColor(if (selected) previewP.accentText else p.secondaryBtnText)
            }

            presetViews.forEach { (preset, pill) ->
                val selected = draft.customAccentHex == null && draft.accentPreset == preset
                pill.background = if (selected) {
                    UiTheme.roundedRect(activity, p.accentSoftBg, 10, previewP.accent, 2)
                } else {
                    UiTheme.roundedRect(activity, p.secondaryBtnBg, 10, p.cardBorder, 1)
                }
                presetLabels[preset]?.setTextColor(p.textPrimary)
            }

            val parsedCustom = UiTheme.parseHexColor(hexInput.text?.toString())
            val rawHexText = hexInput.text?.toString()?.trim().orEmpty()
            hexSwatch.background = UiTheme.roundedRect(
                activity,
                parsedCustom ?: previewP.accent,
                17,
                p.cardBorder,
                2
            )
            when {
                rawHexText.isEmpty() -> {
                    hexStatusView.text = "Προαιρετικά γράψτε δικό σας #RRGGBB κωδικό."
                    hexStatusView.setTextColor(p.textSecondary)
                }
                parsedCustom == null -> {
                    hexStatusView.text = "Μη έγκυρο HEX • χρειάζονται 6 ψηφία (π.χ. #0072CE)."
                    hexStatusView.setTextColor(p.overdueColor)
                }
                else -> {
                    hexStatusView.text = "Ενεργό χρώμα: ${UiTheme.formatHexColor(parsedCustom)}"
                    hexStatusView.setTextColor(p.okColor)
                }
            }
        }

        modeButtons.forEach { (mode, btn) ->
            btn.setOnClickListener {
                draft = draft.copy(themeMode = mode)
                updateUiFromDraft()
            }
        }
        surfaceButtons.forEach { (surface, btn) ->
            btn.setOnClickListener {
                draft = draft.copy(surfaceStyle = surface)
                updateUiFromDraft()
            }
        }
        odoStyleButtons.forEach { (os, btn) ->
            btn.setOnClickListener {
                draft = draft.copy(odometerStyle = os)
                updateUiFromDraft()
            }
        }
        presetViews.forEach { (preset, pill) ->
            pill.setOnClickListener {
                draft = draft.copy(accentPreset = preset, customAccentHex = null)
                hexGuard[0] = true
                hexInput.setText("")
                hexGuard[0] = false
                updateUiFromDraft()
            }
        }
        hexClearBtn.setOnClickListener {
            draft = draft.copy(customAccentHex = null)
            hexGuard[0] = true
            hexInput.setText("")
            hexGuard[0] = false
            updateUiFromDraft()
        }

        hexInput.setText(draft.customAccentHex ?: "")
        hexGuard[0] = false

        hexInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (hexGuard[0]) return
                val raw = s?.toString()?.trim().orEmpty()
                if (raw.isEmpty()) {
                    draft = draft.copy(customAccentHex = null)
                } else {
                    val parsed = UiTheme.parseHexColor(raw)
                    if (parsed != null) {
                        draft = draft.copy(customAccentHex = UiTheme.formatHexColor(parsed))
                    }
                }
                updateUiFromDraft()
            }
        })

        updateUiFromDraft()

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Εμφάνιση & Θέμα")
            .setView(scroll)
            .setPositiveButton("Εφαρμογή", null)
            .setNeutralButton("Προεπιλογή", null)
            .setNegativeButton("Ακύρωση", null)
            .create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            draft = AppAppearance()
            hexGuard[0] = true
            hexInput.setText("")
            hexGuard[0] = false
            updateUiFromDraft()
        }

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val rawHex = hexInput.text?.toString()?.trim().orEmpty()
            val finalAppearance = if (rawHex.isNotEmpty()) {
                val parsed = UiTheme.parseHexColor(rawHex)
                if (parsed == null) {
                    Toast.makeText(activity, "Εισάγετε έγκυρο χρώμα HEX (π.χ. #EB0A1E).", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                draft.copy(customAccentHex = UiTheme.formatHexColor(parsed))
            } else {
                draft.copy(customAccentHex = null)
            }
            prefs.saveAppAppearance(finalAppearance)
            dialog.dismiss()
            onApplied()
        }
    }

    fun showNewTireSetDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val odo = prefs.getOdometerKm().roundToLong().toDouble()
        val today = LocalDate.now().toEpochDay()
        val container = dialogVerticalContainer(activity)

        val summary = TextView(activity).apply {
            text = "Καταχώρηση στα ${MaintenanceEvaluator.formatKmWhole(odo)} • ${MaintenanceEvaluator.formatDate(today)}"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 8))
        }
        val brandInput = EditText(activity).apply {
            hint = "π.χ. Michelin 175/65 R14"
        }
        val costInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Κόστος σε € (προαιρετικό)"
        }
        val workshopInput = EditText(activity).apply {
            hint = "Συνεργείο / Βουλκανιζατέρ (προαιρετικό)"
        }

        container.addView(summary)
        container.addView(fieldLabel(activity, p, "Μάρκα / διάσταση (προαιρετικό)"))
        container.addView(brandInput)
        container.addView(fieldLabel(activity, p, "Κόστος (€)"))
        container.addView(costInput)
        container.addView(fieldLabel(activity, p, "Συνεργείο / Βουλκανιζατέρ"))
        container.addView(workshopInput)

        val scroll = ScrollView(activity).apply { addView(container) }
        UiTheme.dialogBuilder(activity, p)
            .setTitle("Νέο σετ ελαστικών")
            .setView(scroll)
            .setPositiveButton("Καταχώρηση") { _, _ ->
                val curr = prefs.getTireBatteryState()
                val brand = brandInput.text?.toString()?.trim().orEmpty()
                val cost = parseOptionalDecimal(costInput.text?.toString())
                val workshop = workshopInput.text?.toString()?.trim().orEmpty()

                prefs.saveTireBatteryState(
                    curr.copy(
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
                        id = UUID.randomUUID().toString(),
                        epochDay = today,
                        odometerKm = odo,
                        title = "Αλλαγή ελαστικών (νέο σετ)",
                        costEur = cost,
                        workshop = workshop,
                        note = brand
                    )
                )
                MaintenanceChecker.checkAndNotify(activity, today)
                Toast.makeText(activity, "Καταχωρήθηκε νέο σετ ελαστικών.", Toast.LENGTH_SHORT).show()
                onChanged()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    fun showBatterySettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val state = prefs.getTireBatteryState()
        val container = dialogVerticalContainer(activity)

        var batteryDate: Long? = state.batteryInstallEpochDay
        val batDateRow = datePickerRow(activity, p, batteryDate) { picked -> batteryDate = picked }
        val batteryNoteInput = EditText(activity).apply {
            hint = "π.χ. Varta Blue 45Ah"
            setText(state.batteryNote)
        }

        container.addView(fieldLabel(activity, p, "Ημερομηνία αλλαγής μπαταρίας"))
        container.addView(batDateRow)
        container.addView(fieldLabel(activity, p, "Μάρκα / Ah μπαταρίας (προαιρετικό)"))
        container.addView(batteryNoteInput)

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Ρυθμίσεις Μπαταρίας 12V")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)
            .create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val latest = prefs.getTireBatteryState()
            prefs.saveTireBatteryState(
                latest.copy(
                    batteryInstallEpochDay = batteryDate,
                    batteryNote = batteryNoteInput.text?.toString()?.trim().orEmpty(),
                    batteryNotifiedCycleKey = null
                )
            )
            MaintenanceChecker.checkAndNotify(activity)
            onChanged()
            dialog.dismiss()
        }
    }

    fun showDocumentEditorDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        existing: CarDocument?,
        onChanged: () -> Unit
    ) {
        val container = dialogVerticalContainer(activity)
        val nameInput = EditText(activity).apply {
            hint = "Όνομα εγγράφου (π.χ. ΚΤΕΟ)"
            setText(existing?.name ?: "")
        }

        var expiryDate: Long? = existing?.expiryEpochDay
        val dateRow = datePickerRow(activity, p, expiryDate) { picked -> expiryDate = picked }

        val renewalMonthsInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Ανανέωση κάθε μήνες (π.χ. 12 ή 24)"
            setText(existing?.renewalMonths?.toString() ?: "")
        }
        val leadDaysInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Ειδοποίηση ημέρες πριν (π.χ. 30)"
            setText((existing?.leadDays ?: 30).toString())
        }
        val noteInput = EditText(activity).apply {
            hint = "Σημείωση (προαιρετικό)"
            setText(existing?.note ?: "")
        }

        container.addView(fieldLabel(activity, p, "Όνομα"))
        container.addView(nameInput)
        container.addView(fieldLabel(activity, p, "Ημερομηνία λήξης"))
        container.addView(dateRow)
        container.addView(fieldLabel(activity, p, "Διάρκεια ανανέωσης σε μήνες (προαιρετικό)"))
        container.addView(renewalMonthsInput)
        container.addView(fieldLabel(activity, p, "Ειδοποίηση ημέρες πριν τη λήξη"))
        container.addView(leadDaysInput)
        container.addView(fieldLabel(activity, p, "Σημείωση"))
        container.addView(noteInput)

        val scroll = ScrollView(activity).apply { addView(container) }
        val builder = UiTheme.dialogBuilder(activity, p)
            .setTitle(if (existing == null) "Νέο έγγραφο" else "Επεξεργασία εγγράφου")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)

        if (existing != null) {
            builder.setNeutralButton("Διαγραφή") { _, _ ->
                UiTheme.dialogBuilder(activity, p)
                    .setTitle("Διαγραφή")
                    .setMessage("Να διαγραφεί το «${existing.name}»;")
                    .setPositiveButton("Διαγραφή") { _, _ ->
                        prefs.deleteDocument(existing.id)
                        onChanged()
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        }

        val dialog = builder.create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = nameInput.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                Toast.makeText(activity, "Συμπληρώστε το όνομα.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val months = parseOptionalPositiveInt(renewalMonthsInput.text?.toString())
            if (months == INVALID_INT) {
                Toast.makeText(activity, "Οι μήνες πρέπει να είναι θετικός αριθμός.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val leadDays = leadDaysInput.text?.toString()?.trim()?.toIntOrNull()
            if (leadDays == null || leadDays <= 0) {
                Toast.makeText(activity, "Οι ημέρες ειδοποίησης πρέπει να είναι θετικός αριθμός.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.upsertDocument(
                CarDocument(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    name = name,
                    expiryEpochDay = expiryDate,
                    renewalMonths = months,
                    leadDays = leadDays,
                    note = noteInput.text?.toString()?.trim().orEmpty(),
                    notifiedSoonKey = null,
                    notifiedOverdueKey = null
                )
            )
            MaintenanceChecker.checkAndNotify(activity)
            onChanged()
            dialog.dismiss()
        }
    }

    fun showRenewDocumentDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        doc: CarDocument,
        onChanged: () -> Unit
    ) {
        val today = LocalDate.now()
        val baseDate = doc.expiryEpochDay?.let { LocalDate.ofEpochDay(it) }
            ?.takeIf { it.isAfter(today) } ?: today
        var newExpiry = baseDate.plusMonths((doc.renewalMonths ?: 12).toLong()).toEpochDay()

        val container = dialogVerticalContainer(activity)
        val msg = TextView(activity).apply {
            text = "Ορίστε τη νέα ημερομηνία λήξης για «${doc.name}»:"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 8))
        }
        val dateBtn = UiTheme.createButton(
            activity,
            p,
            "Νέα λήξη: ${MaintenanceEvaluator.formatDate(newExpiry)}"
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dateBtn.setOnClickListener {
            pickDate(activity, newExpiry) { picked ->
                newExpiry = picked
                dateBtn.text = "Νέα λήξη: ${MaintenanceEvaluator.formatDate(picked)}"
            }
        }
        val costInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Κόστος ανανέωσης σε € (προαιρετικό)"
        }

        container.addView(msg)
        container.addView(dateBtn)
        container.addView(fieldLabel(activity, p, "Κόστος (προαιρετικά στο βιβλίο εξόδων)"))
        container.addView(costInput)

        UiTheme.dialogBuilder(activity, p)
            .setTitle("Ανανέωση εγγράφου")
            .setView(container)
            .setPositiveButton("Αποθήκευση") { _, _ ->
                prefs.upsertDocument(
                    doc.copy(
                        expiryEpochDay = newExpiry,
                        notifiedSoonKey = null,
                        notifiedOverdueKey = null
                    )
                )
                val cost = parseOptionalDecimal(costInput.text?.toString())
                if (cost != null && cost > 0.0) {
                    prefs.upsertServiceLog(
                        ServiceLogEntry(
                            id = UUID.randomUUID().toString(),
                            epochDay = today.toEpochDay(),
                            odometerKm = prefs.getOdometerKm().roundToLong().toDouble(),
                            title = "Ανανέωση: ${doc.name}",
                            costEur = cost
                        )
                    )
                }
                MaintenanceChecker.checkAndNotify(activity)
                onChanged()
            }
            .setNegativeButton("Ακύρωση", null)
            .show()
    }

    fun showServiceLogEditorDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        existing: ServiceLogEntry?,
        onChanged: () -> Unit
    ) {
        val container = dialogVerticalContainer(activity)
        val titleInput = EditText(activity).apply {
            hint = "Εργασία / επισκευή (π.χ. Μπροστινά τακάκια)"
            setText(existing?.title ?: "")
        }

        var selectedDay: Long = existing?.epochDay ?: LocalDate.now().toEpochDay()
        val dateBtn = UiTheme.createButton(
            activity,
            p,
            "Ημερομηνία: ${MaintenanceEvaluator.formatDate(selectedDay)}"
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                pickDate(activity, selectedDay, p) { picked ->
                    selectedDay = picked
                    text = "Ημερομηνία: ${MaintenanceEvaluator.formatDate(picked)}"
                }
            }
        }

        val kmInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Χιλιόμετρα"
            setText((existing?.odometerKm ?: prefs.getOdometerKm()).roundToLong().toString())
        }
        val costInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "Κόστος σε € (προαιρετικό)"
            setText(existing?.costEur?.let { String.format(Locale.US, "%.2f", it) } ?: "")
        }
        val workshopInput = EditText(activity).apply {
            hint = "Συνεργείο (προαιρετικό)"
            setText(existing?.workshop ?: "")
        }
        val noteInput = EditText(activity).apply {
            hint = "Σημειώσεις / ανταλλακτικά (προαιρετικό)"
            setText(existing?.note ?: "")
        }

        container.addView(fieldLabel(activity, p, "Εργασία / Επισκευή"))
        container.addView(titleInput)
        container.addView(fieldLabel(activity, p, "Ημερομηνία"))
        container.addView(dateBtn)
        container.addView(fieldLabel(activity, p, "Χιλιόμετρα"))
        container.addView(kmInput)
        container.addView(fieldLabel(activity, p, "Κόστος (€)"))
        container.addView(costInput)
        container.addView(fieldLabel(activity, p, "Συνεργείο"))
        container.addView(workshopInput)
        container.addView(fieldLabel(activity, p, "Σημειώσεις"))
        container.addView(noteInput)

        val scroll = ScrollView(activity).apply { addView(container) }
        val builder = UiTheme.dialogBuilder(activity, p)
            .setTitle(if (existing == null) "Νέα καταχώρηση σέρβις" else "Επεξεργασία καταχώρησης")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)

        if (existing != null) {
            builder.setNeutralButton("Διαγραφή") { _, _ ->
                prefs.deleteServiceLog(existing.id)
                onChanged()
            }
        }

        val dialog = builder.create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val title = titleInput.text?.toString()?.trim().orEmpty()
            if (title.isEmpty()) {
                Toast.makeText(activity, "Συμπληρώστε την εργασία.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val km = parseWholeKm(kmInput.text?.toString()) ?: run {
                Toast.makeText(activity, "Εισάγετε έγκυρα χιλιόμετρα.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val cost = parseOptionalDecimal(costInput.text?.toString())
            prefs.upsertServiceLog(
                ServiceLogEntry(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    epochDay = selectedDay,
                    odometerKm = km,
                    title = title,
                    costEur = cost,
                    workshop = workshopInput.text?.toString()?.trim().orEmpty(),
                    note = noteInput.text?.toString()?.trim().orEmpty()
                )
            )
            onChanged()
            dialog.dismiss()
        }
    }

    fun showLpgTankSettingsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        onChanged: () -> Unit
    ) {
        val state = prefs.getLpgTankState()
        val container = dialogVerticalContainer(activity)

        val switchRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(activity, 8))
        }
        switchRow.addView(TextView(activity).apply {
            text = "Ενεργή ειδοποίηση γεμίσματος"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val enabledSwitch = Switch(activity).apply {
            isChecked = state.enabled
            UiTheme.styleSwitch(this, p)
        }
        switchRow.addView(enabledSwitch)

        val rangeInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 400"
            setText(state.rangeKm.toString())
        }
        val warnInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 60"
            setText(state.warnBeforeKm.toString())
        }

        val currentOdo = prefs.getOdometerKm().roundToLong().toDouble()
        val initialKmAgo = MaintenanceEvaluator.lpgKmAgoFromLastFill(currentOdo, state.lastFillKm)

        val kmAgoInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 0 (μόλις γέμισα) ή 150"
            setText(initialKmAgo?.toString() ?: "")
        }

        val quickRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(activity, 6)
            }
        }
        val presets = listOf(0, 100, 200, 300)
        presets.forEachIndexed { idx, preset ->
            val btn = UiTheme.createButton(activity, p, preset.toString()).apply {
                setPadding(
                    UiTheme.dp(activity, 4),
                    UiTheme.dp(activity, 8),
                    UiTheme.dp(activity, 4),
                    UiTheme.dp(activity, 8)
                )
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    if (idx < presets.lastIndex) {
                        marginEnd = UiTheme.dp(activity, 4)
                    }
                }
                setOnClickListener {
                    kmAgoInput.setText(preset.toString())
                    kmAgoInput.setSelection(kmAgoInput.text.length)
                }
            }
            quickRow.addView(btn)
        }

        val kmAgoHelpText = TextView(activity).apply {
            text = "0 = μόλις γέμισα φουλ • Αφήστε κενό για εκκαθάριση."
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, UiTheme.dp(activity, 6), 0, 0)
        }

        container.addView(switchRow)
        container.addView(fieldLabel(activity, p, "Πόσα km βγάζει ένα γέμισμα (αυτονομία)"))
        container.addView(rangeInput)
        container.addView(fieldLabel(activity, p, "Ειδοποίηση πόσα km πριν αδειάσει"))
        container.addView(warnInput)
        container.addView(fieldLabel(activity, p, "Πριν πόσα km γέμισα τελευταία φορά;"))
        container.addView(kmAgoInput)
        container.addView(quickRow)
        container.addView(kmAgoHelpText)

        val scroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Ρυθμίσεις υγραερίου (LPG)")
            .setView(scroll)
            .setPositiveButton("Αποθήκευση", null)
            .setNegativeButton("Ακύρωση", null)
            .create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val range = rangeInput.text?.toString()?.trim()?.toIntOrNull()
            if (range == null || range < 50) {
                Toast.makeText(activity, "Βάλτε έγκυρη αυτονομία (τουλάχιστον 50 km).", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val warn = warnInput.text?.toString()?.trim()?.toIntOrNull()
            if (warn == null || warn <= 0 || warn >= range) {
                Toast.makeText(
                    activity,
                    "Τα km προειδοποίησης πρέπει να είναι από 1 έως ${range - 1}.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val kmAgoRaw = kmAgoInput.text?.toString()?.trim().orEmpty()
            val newLastFillKm: Double?
            val newFillDay: Long?
            if (kmAgoRaw.isEmpty()) {
                newLastFillKm = null
                newFillDay = null
            } else {
                val kmAgo = parseWholeKm(kmAgoRaw) ?: run {
                    Toast.makeText(activity, "Μη έγκυρα km πριν το τελευταίο γέμισμα.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (initialKmAgo != null && kmAgo.roundToLong() == initialKmAgo && state.lastFillKm != null) {
                    newLastFillKm = state.lastFillKm
                    newFillDay = state.lastFillEpochDay
                } else {
                    newLastFillKm = MaintenanceEvaluator.lpgLastFillKmFromKmAgo(currentOdo, kmAgo)
                    newFillDay = if (kmAgo.roundToLong() == 0L) LocalDate.now().toEpochDay() else null
                }
            }

            prefs.saveLpgTankState(
                LpgTankState(
                    enabled = enabledSwitch.isChecked,
                    rangeKm = range,
                    warnBeforeKm = warn,
                    lastFillKm = newLastFillKm,
                    lastFillEpochDay = newFillDay,
                    notifiedSoonCycleKey = null,
                    notifiedEmptyCycleKey = null
                )
            )
            MaintenanceChecker.checkAndNotify(activity)
            onChanged()
            dialog.dismiss()
        }
    }

    fun showBluetoothPickerDialog(
        activity: Activity,
        p: ThemePalette,
        initialDevices: List<BtDeviceRowInfo>,
        hasSelectedDevice: Boolean,
        onSelectDevice: (address: String, name: String) -> Unit,
        onClearSelection: () -> Unit,
        onOpenBtSettings: () -> Unit
    ): Pair<AlertDialog, (List<BtDeviceRowInfo>) -> Unit> {
        val container = dialogVerticalContainer(activity)
        container.addView(TextView(activity).apply {
            text = "Επιλέξτε οποιαδήποτε συσκευή Bluetooth έχετε στο αυτοκίνητο (ηχοσύστημα, φορητό ηχείο ποτηροθήκης, FM transmitter, ακουστικά κ.λπ.)."
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 10))
        })

        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(activity, 10)
            }
        }
        container.addView(listContainer)

        val settingsBtn = UiTheme.createButton(
            activity,
            p,
            "Ρυθμίσεις Bluetooth κινητού",
            primary = initialDevices.isEmpty()
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(settingsBtn)

        var clearBtn: View? = null
        if (hasSelectedDevice) {
            clearBtn = UiTheme.createButton(activity, p, "Καμία συσκευή (εκκαθάριση)", softDanger = true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = UiTheme.dp(activity, 8)
                }
            }
            container.addView(clearBtn)
        }

        val rootScroll = ScrollView(activity).apply { addView(container) }
        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Επιλογή συσκευής Bluetooth")
            .setView(rootScroll)
            .setNegativeButton("Κλείσιμο", null)
            .create()

        settingsBtn.setOnClickListener {
            dialog.dismiss()
            onOpenBtSettings()
        }
        clearBtn?.setOnClickListener {
            dialog.dismiss()
            onClearSelection()
        }

        val renderRows: (List<BtDeviceRowInfo>) -> Unit = { devices ->
            listContainer.removeAllViews()
            if (devices.isEmpty()) {
                listContainer.addView(TextView(activity).apply {
                    text = "Δεν βρέθηκαν συζευγμένες συσκευές Bluetooth. Πατήστε «Ρυθμίσεις Bluetooth κινητού» για να συνδέσετε τη συσκευή σας."
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setPadding(0, UiTheme.dp(activity, 6), 0, UiTheme.dp(activity, 6))
                })
            } else {
                for (dev in devices) {
                    val rowBg = when {
                        dev.isSelected -> UiTheme.roundedRect(activity, p.accentSoftBg, 12, p.accent, 2)
                        dev.isConnected -> UiTheme.roundedRect(activity, p.bg, 12, p.okColor, 1)
                        else -> UiTheme.roundedRect(activity, p.bg, 12, p.cardBorder, 1)
                    }
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        isClickable = true
                        isFocusable = true
                        background = rowBg
                        val pad = UiTheme.dp(activity, 12)
                        setPadding(pad, pad, pad, pad)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = UiTheme.dp(activity, 8)
                        }
                        setOnClickListener {
                            dialog.dismiss()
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
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = UiTheme.dp(activity, 6)
                        }
                    })
                    if (dev.isConnected) {
                        topRow.addView(UiTheme.createBadge(activity, "Συνδεδεμένο", p.okColor, p.okSoftBg))
                    }
                    if (dev.isSelected) {
                        topRow.addView(UiTheme.createBadge(activity, "Επιλεγμένο", p.accent, p.accentSoftBg).apply {
                            if (dev.isConnected) {
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.WRAP_CONTENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply {
                                    marginStart = UiTheme.dp(activity, 4)
                                }
                            }
                        })
                    }

                    val subRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, UiTheme.dp(activity, 6), 0, 0)
                    }
                    subRow.addView(UiTheme.createBadge(activity, dev.typeLabel, p.secondaryBtnText, p.secondaryBtnBg).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            marginEnd = UiTheme.dp(activity, 8)
                        }
                    })
                    subRow.addView(TextView(activity).apply {
                        text = dev.address
                        setTextColor(p.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.MONOSPACE
                    })

                    row.addView(topRow)
                    row.addView(subRow)
                    listContainer.addView(row)
                }
            }
        }

        renderRows(initialDevices)
        dialog.show()
        return dialog to renderRows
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
            activity,
            themeRes,
            { _, year, monthZero, day ->
                val picked = LocalDate.of(year, monthZero + 1, day).toEpochDay().coerceAtMost(maxEpochDay)
                onPicked(picked)
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        )
        val maxMillis = LocalDate.ofEpochDay(maxEpochDay)
            .plusDays(1L)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli() - 1L
        picker.datePicker.maxDate = maxMillis
        picker.show()
    }

    fun showTripDetailDialog(
        activity: Activity,
        p: ThemePalette,
        trip: TripRecord
    ) {
        val container = dialogVerticalContainer(activity)
        val route = trip.routeType()
        val (loKm, midKm, hiKm) = trip.effectiveSpeedZones()
        val totalZoneKm = (loKm + midKm + hiKm).coerceAtLeast(0.0001)
        val loPct = ((loKm * 100.0) / totalZoneKm).roundToLong().coerceIn(0L, 100L)
        val hiPct = ((hiKm * 100.0) / totalZoneKm).roundToLong().coerceIn(0L, 100L - loPct)
        val midPct = (100L - loPct - hiPct).coerceIn(0L, 100L)

        val specs = buildList {
            add("Ημερομηνία & Ώρα" to "${MaintenanceEvaluator.formatDateTime(trip.startTimeMs)} – ${MaintenanceEvaluator.formatTime(trip.endTimeMs)}")
            add("Απόσταση" to MaintenanceEvaluator.formatTripDistance(trip.distanceKm))
            add("Διάρκεια" to MaintenanceEvaluator.formatDurationMinutes(trip.durationMinutes()))
            add("Τύπος διαδρομής" to route.label)
            add("Μέση ταχύτητα" to "${trip.avgSpeedKmh().roundToLong()} km/h")
            if (trip.movingSeconds >= 30L) {
                add(
                    "Μέση ταχύτητα εν κινήσει" to
                        "${trip.movingAvgSpeedKmh().roundToLong()} km/h (${MaintenanceEvaluator.formatDurationMinutes((trip.movingSeconds / 60L).coerceAtLeast(1L))})"
                )
            }
            if (trip.maxSpeedKmh >= 5.0) {
                add("Μέγιστη ταχύτητα" to "${trip.maxSpeedKmh.roundToLong()} km/h")
            }
            add(
                "Ζώνες ταχύτητας" to
                    "<50: ${loPct}% (${MaintenanceEvaluator.formatTripDistance(loKm)})\n" +
                    "50–90: ${midPct}% (${MaintenanceEvaluator.formatTripDistance(midKm)})\n" +
                    "≥90: ${hiPct}% (${MaintenanceEvaluator.formatTripDistance(hiKm)})"
            )
        }

        specs.forEachIndexed { idx, (label, value) ->
            if (idx > 0) {
                container.addView(UiTheme.horizontalDivider(activity, p))
            }
            container.addView(TextView(activity).apply {
                text = label
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            container.addView(TextView(activity).apply {
                text = value
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, UiTheme.dp(activity, 2), 0, UiTheme.dp(activity, 2))
            })
        }

        val scroll = ScrollView(activity).apply { addView(container) }
        UiTheme.dialogBuilder(activity, p)
            .setTitle("Ανάλυση Διαδρομής")
            .setView(scroll)
            .setPositiveButton("Κλείσιμο", null)
            .show()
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
            setPadding(0, UiTheme.dp(activity, 4), 0, UiTheme.dp(activity, 4))
        }
        val dateBtn = UiTheme.createButton(
            activity,
            p,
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
        p: ThemePalette = UiTheme.palette(activity),
        onPicked: (Long) -> Unit
    ) {
        val initial = initialEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
        val themeRes = if (p.isDark) {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        }
        DatePickerDialog(
            activity,
            themeRes,
            { _, year, monthZero, day ->
                onPicked(LocalDate.of(year, monthZero + 1, day).toEpochDay())
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        ).show()
    }

    private fun dialogVerticalContainer(activity: Activity): LinearLayout {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(activity, 20)
            setPadding(pad, UiTheme.dp(activity, 10), pad, UiTheme.dp(activity, 8))
        }
    }

    fun showUpdateAvailableDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        release: GitHubReleaseInfo,
        allowSkip: Boolean
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val container = dialogVerticalContainer(activity)
        val channel = AppUpdater.currentChannel()

        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(activity, 8)
            }
        }
        headerRow.addView(TextView(activity).apply {
            text = "v${BuildConfig.VERSION_NAME} → ${release.tagName}"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(
            UiTheme.createBadge(activity, channel.label, p.accent, p.accentSoftBg)
        )
        container.addView(headerRow)

        container.addView(TextView(activity).apply {
            text = "${release.apkName} • ${AppUpdater.formatFileSize(release.apkSizeBytes)}"
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 8))
        })

        val cleanNotes = release.notes
            .replace(Regex("""<!--[\s\S]*?-->"""), "")
            .trim()
            .ifBlank { "Νέα έκδοση διαθέσιμη στο GitHub." }
        container.addView(TextView(activity).apply {
            text = cleanNotes
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(activity, 2).toFloat(), 1f)
            background = UiTheme.roundedRect(activity, p.bg, 10, p.cardBorder, 1)
            val pad = UiTheme.dp(activity, 12)
            setPadding(pad, pad, pad, pad)
        })

        val scroll = ScrollView(activity).apply { addView(container) }
        val builder = UiTheme.dialogBuilder(activity, p)
            .setTitle("Διαθέσιμη ενημέρωση")
            .setView(scroll)
            .setPositiveButton("Λήψη & Εγκατάσταση", null)
            .setNeutralButton("Άνοιγμα στο GitHub") { _, _ ->
                if (release.htmlUrl.startsWith("https://")) {
                    try {
                        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                    } catch (_: Throwable) {
                        Toast.makeText(activity, "Δεν άνοιξε ο browser.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton(if (allowSkip) "Παράλειψη" else "Αργότερα") { _, _ ->
                if (allowSkip) {
                    prefs.setSkippedUpdateTag(release.tagName)
                }
            }

        val dialog = builder.create()
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val canInstall = try {
                activity.packageManager.canRequestPackageInstalls()
            } catch (_: Throwable) {
                true
            }
            if (!canInstall) {
                UiTheme.dialogBuilder(activity, p)
                    .setTitle("Άδεια εγκατάστασης ενημερώσεων")
                    .setMessage(
                        "Για αυτόματη εγκατάσταση από το GitHub, ενεργοποιήστε το «Να επιτρέπεται από αυτή την πηγή» " +
                            "για το ${activity.getString(R.string.app_name)} και πατήστε ξανά «Λήψη & Εγκατάσταση»."
                    )
                    .setPositiveButton("Ρυθμίσεις") { _, _ ->
                        try {
                            activity.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:${activity.packageName}")
                                )
                            )
                        } catch (_: Throwable) {
                            Toast.makeText(activity, "Ανοίξτε τις Ρυθμίσεις εφαρμογής.", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
                return@setOnClickListener
            }

            dialog.dismiss()
            startUpdateDownloadWithProgress(activity, p, release)
        }
    }

    private fun startUpdateDownloadWithProgress(
        activity: Activity,
        p: ThemePalette,
        release: GitHubReleaseInfo
    ) {
        val box = dialogVerticalContainer(activity)
        val statusText = TextView(activity).apply {
            text = "Λήψη ${release.tagName}… 0%"
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 10))
        }
        val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = false
        }
        box.addView(statusText)
        box.addView(bar)

        val progressDialog = UiTheme.dialogBuilder(activity, p)
            .setTitle("Λήψη ενημέρωσης")
            .setView(box)
            .setCancelable(false)
            .create()
        progressDialog.show()

        AppUpdater.downloadAndInstallApk(
            context = activity,
            release = release,
            onProgress = { pct ->
                if (!activity.isFinishing && !activity.isDestroyed && progressDialog.isShowing) {
                    bar.progress = pct
                    statusText.text = "Λήψη ${release.tagName}… $pct%"
                }
            },
            onComplete = { ok, errorMsg ->
                if (!activity.isFinishing && !activity.isDestroyed) {
                    try {
                        progressDialog.dismiss()
                    } catch (_: Throwable) {
                    }
                    if (!ok) {
                        Toast.makeText(
                            activity,
                            errorMsg ?: "Αποτυχία λήψης ενημέρωσης.",
                            Toast.LENGTH_LONG
                        ).show()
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
        onChanged: () -> Unit
    ) {
        val (statusColor, _) = UiTheme.statusColors(p, eval.status)
        val container = dialogVerticalContainer(activity)

        val statusRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(activity, 8)
            }
        }
        statusRow.addView(UiTheme.statusDot(activity, statusColor, 9))
        statusRow.addView(TextView(activity).apply {
            text = "${MaintenanceEvaluator.formatStatusLabel(eval.status)} • ${MaintenanceEvaluator.formatRemainingDetails(eval)}"
            setTextColor(if (eval.status == MaintenanceStatus.OK || eval.status == MaintenanceStatus.UNKNOWN) p.textPrimary else statusColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        container.addView(statusRow)

        container.addView(TextView(activity).apply {
            text = "${MaintenanceEvaluator.formatInterval(eval.item)}\n${MaintenanceEvaluator.formatLastDone(eval.item)}"
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 14))
        })

        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle(eval.item.name)
            .setView(ScrollView(activity).apply { addView(container) })
            .setNegativeButton("Κλείσιμο", null)
            .create()

        container.addView(UiTheme.createButton(activity, p, "Καταχώρηση ως «Έγινε»", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(activity, 8) }
            setOnClickListener {
                dialog.dismiss()
                showMarkDoneDialog(activity, p, prefs, eval.item, onChanged)
            }
        })
        container.addView(UiTheme.createButton(activity, p, "Επεξεργασία εργασίας").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(activity, 8) }
            setOnClickListener {
                dialog.dismiss()
                showItemEditorDialog(activity, p, prefs, eval.item, onChanged)
            }
        })
        container.addView(UiTheme.createButton(activity, p, "Διαγραφή", softDanger = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                dialog.dismiss()
                UiTheme.dialogBuilder(activity, p)
                    .setTitle("Διαγραφή εργασίας")
                    .setMessage("Να διαγραφεί η συντήρηση «${eval.item.name}»;")
                    .setPositiveButton("Διαγραφή") { _, _ ->
                        prefs.deleteItem(eval.item.id)
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        onChanged()
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        })
        dialog.show()
    }

    fun showDocumentActionsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        eval: DocumentEvaluation,
        onChanged: () -> Unit
    ) {
        val (statusColor, _) = UiTheme.statusColors(p, eval.status)
        val container = dialogVerticalContainer(activity)

        val statusRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(activity, 8) }
        }
        statusRow.addView(UiTheme.statusDot(activity, statusColor, 9))
        statusRow.addView(TextView(activity).apply {
            text = "${MaintenanceEvaluator.formatStatusLabel(eval.status)} • ${MaintenanceEvaluator.formatDocumentRemaining(eval)}"
            setTextColor(if (eval.status == MaintenanceStatus.OK || eval.status == MaintenanceStatus.UNKNOWN) p.textPrimary else statusColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        container.addView(statusRow)

        val metaLines = ArrayList<String>()
        eval.document.expiryEpochDay?.let { metaLines.add("Λήξη: ${MaintenanceEvaluator.formatDate(it)}") }
        eval.document.renewalMonths?.let { metaLines.add("Ανανέωση κάθε $it μήνες") }
        if (eval.document.note.isNotBlank()) metaLines.add(eval.document.note)
        if (metaLines.isNotEmpty()) {
            container.addView(TextView(activity).apply {
                text = metaLines.joinToString("\n")
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
                setPadding(0, 0, 0, UiTheme.dp(activity, 14))
            })
        }

        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle(eval.document.name)
            .setView(ScrollView(activity).apply { addView(container) })
            .setNegativeButton("Κλείσιμο", null)
            .create()

        container.addView(UiTheme.createButton(activity, p, "Ανανεώθηκε", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(activity, 8) }
            setOnClickListener {
                dialog.dismiss()
                showRenewDocumentDialog(activity, p, prefs, eval.document, onChanged)
            }
        })
        container.addView(UiTheme.createButton(activity, p, "Επεξεργασία εγγράφου").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(activity, 8) }
            setOnClickListener {
                dialog.dismiss()
                showDocumentEditorDialog(activity, p, prefs, eval.document, onChanged)
            }
        })
        container.addView(UiTheme.createButton(activity, p, "Διαγραφή", softDanger = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                dialog.dismiss()
                UiTheme.dialogBuilder(activity, p)
                    .setTitle("Διαγραφή εγγράφου")
                    .setMessage("Να διαγραφεί το έγγραφο «${eval.document.name}»;")
                    .setPositiveButton("Διαγραφή") { _, _ ->
                        prefs.deleteDocument(eval.document.id)
                        AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                        onChanged()
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        })
        dialog.show()
    }

    fun showServiceLogActionsDialog(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        entry: ServiceLogEntry,
        onChanged: () -> Unit
    ) {
        val container = dialogVerticalContainer(activity)
        val lines = ArrayList<String>()
        lines.add("Ημερομηνία: ${MaintenanceEvaluator.formatDate(entry.epochDay)}")
        lines.add("Οδόμετρο: ${MaintenanceEvaluator.formatKmWhole(entry.odometerKm)}")
        entry.costEur?.let { lines.add("Κόστος: ${MaintenanceEvaluator.formatEur(it)}") }
        if (entry.workshop.isNotBlank()) lines.add("Συνεργείο: ${entry.workshop}")
        if (entry.note.isNotBlank()) lines.add("Σημειώσεις: ${entry.note}")

        container.addView(TextView(activity).apply {
            text = lines.joinToString("\n")
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 14))
        })

        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle(entry.title)
            .setView(ScrollView(activity).apply { addView(container) })
            .setNegativeButton("Κλείσιμο", null)
            .create()

        container.addView(UiTheme.createButton(activity, p, "Επεξεργασία καταχώρησης", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(activity, 8) }
            setOnClickListener {
                dialog.dismiss()
                showServiceLogEditorDialog(activity, p, prefs, entry, onChanged)
            }
        })
        container.addView(UiTheme.createButton(activity, p, "Διαγραφή", softDanger = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                dialog.dismiss()
                UiTheme.dialogBuilder(activity, p)
                    .setTitle("Διαγραφή καταχώρησης")
                    .setMessage("Να διαγραφεί η καταχώρηση «${entry.title}»;")
                    .setPositiveButton("Διαγραφή") { _, _ ->
                        prefs.deleteServiceLog(entry.id)
                        onChanged()
                    }
                    .setNegativeButton("Ακύρωση", null)
                    .show()
            }
        })
        dialog.show()
    }

    fun showQuickCheckSheet(
        activity: Activity,
        p: ThemePalette,
        prefs: PrefsRepository,
        kind: String,
        onChanged: () -> Unit
    ) {
        val odo = prefs.getOdometerKm()
        val today = LocalDate.now().toEpochDay()
        val container = dialogVerticalContainer(activity)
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
                        if (rem <= 0.0) "Ώρα για έλεγχο (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(kotlin.math.abs(rem))})"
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
                    details.add("Χιλιόμετρα σετ: ${MaintenanceEvaluator.formatKmWhole(driven)} / ${MaintenanceEvaluator.formatKmWhole(st.tireReplacementIntervalKm)}$remTxt")
                }
                ev.rotationRemainingKm?.let {
                    details.add(
                        if (it <= 0.0) "Εναλλαγή μπρος-πίσω: εκπρόθεσμη (${MaintenanceEvaluator.formatKmWhole(kotlin.math.abs(it))})"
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
                    details.add("Συνιστώμενος έλεγχος στα 3,5–4 έτη")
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
                        if (rem <= 0.0) "Ώρα για γέμισμα (υπέρβαση ${MaintenanceEvaluator.formatKmWhole(kotlin.math.abs(rem))})"
                        else "Απομένουν περίπου ${MaintenanceEvaluator.formatKmWhole(rem)} ($pct%)"
                    )
                } ?: details.add("Πατήστε «Γέμισα φουλ» μετά τον ανεφοδιασμό.")
            }
        }

        val (statusColor, _) = UiTheme.statusColors(p, status)
        val statusRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(activity, 8) }
        }
        statusRow.addView(UiTheme.statusDot(activity, statusColor, 9))
        statusRow.addView(TextView(activity).apply {
            text = MaintenanceEvaluator.formatStatusLabel(status)
            setTextColor(if (status == MaintenanceStatus.OK || status == MaintenanceStatus.UNKNOWN) p.textPrimary else statusColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        })
        container.addView(statusRow)

        container.addView(TextView(activity).apply {
            text = details.joinToString("\n")
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(UiTheme.dp(activity, 3).toFloat(), 1f)
            setPadding(0, 0, 0, UiTheme.dp(activity, 14))
        })

        val dialog = UiTheme.dialogBuilder(activity, p)
            .setTitle(title)
            .setView(ScrollView(activity).apply { addView(container) })
            .setNegativeButton("Κλείσιμο", null)
            .create()

        fun addActionBtn(label: String, primary: Boolean = false, onClick: () -> Unit) {
            container.addView(UiTheme.createButton(activity, p, label, primary = primary).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(activity, 8) }
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            })
        }

        when (kind) {
            "oil" -> {
                addActionBtn("Έγινε έλεγχος (Εντάξει)", primary = true) {
                    prefs.recordOilCheck(odo.roundToLong().toDouble(), today, null)
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                    Toast.makeText(activity, "Καταχωρήθηκε έλεγχος λαδιού.", Toast.LENGTH_SHORT).show()
                    onChanged()
                }
                addActionBtn("+ Συμπλήρωμα λαδιού") { showOilTopUpDialog(activity, p, prefs, onChanged) }
                addActionBtn("Διάστημα ελέγχου") { showOilSettingsDialog(activity, p, prefs, onChanged) }
            }
            "tires" -> {
                addActionBtn("Νέο σετ ελαστικών", primary = true) { showNewTireSetDialog(activity, p, prefs, onChanged) }
                addActionBtn("Εναλλαγή μπρος-πίσω") {
                    val curr = prefs.getTireBatteryState()
                    prefs.saveTireBatteryState(curr.copy(tireLastRotationKm = odo.roundToLong().toDouble(), tireNotifiedCycleKey = null))
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                    Toast.makeText(activity, "Καταχωρήθηκε εναλλαγή ελαστικών.", Toast.LENGTH_SHORT).show()
                    onChanged()
                }
                addActionBtn("Ρυθμίσεις ελαστικών") { showTiresSettingsDialog(activity, p, prefs, onChanged) }
            }
            "battery" -> {
                addActionBtn("Άλλαξα μπαταρία σήμερα", primary = true) {
                    val curr = prefs.getTireBatteryState()
                    prefs.saveTireBatteryState(curr.copy(batteryInstallEpochDay = today, batteryNotifiedCycleKey = null))
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext, today) }
                    Toast.makeText(activity, "Καταχωρήθηκε νέα μπαταρία 12V.", Toast.LENGTH_SHORT).show()
                    onChanged()
                }
                addActionBtn("Ρυθμίσεις μπαταρίας") { showBatterySettingsDialog(activity, p, prefs, onChanged) }
            }
            else -> {
                addActionBtn("Γέμισα φουλ υγραέριο", primary = true) {
                    prefs.markLpgFilled(odo.roundToLong().toDouble(), today)
                    AppExecutors.io.execute { MaintenanceChecker.checkAndNotify(activity.applicationContext) }
                    Toast.makeText(activity, "Μηδενίστηκε ο μετρητής υγραερίου!", Toast.LENGTH_SHORT).show()
                    onChanged()
                }
                addActionBtn("Ρυθμίσεις LPG") { showLpgTankSettingsDialog(activity, p, prefs, onChanged) }
            }
        }
        dialog.show()
    }

    private fun fieldLabel(activity: Activity, p: ThemePalette, label: String): TextView {
        return TextView(activity).apply {
            text = label
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, UiTheme.dp(activity, 8), 0, UiTheme.dp(activity, 2))
        }
    }

    private fun paddedContainer(activity: Activity, child: View): View {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiTheme.dp(activity, 20)
            setPadding(p, UiTheme.dp(activity, 8), p, 0)
        }
        box.addView(child)
        return box
    }

    private fun parseWholeKm(raw: String?): Double? {
        val cleaned = raw?.trim()?.replace(" ", "")?.replace(".", "")?.replace(',', '.') ?: return null
        if (cleaned.isEmpty()) return null
        val parsed = cleaned.toDoubleOrNull() ?: return null
        if (parsed < 0.0 || parsed.isNaN() || parsed.isInfinite()) return null
        return parsed.roundToLong().toDouble()
    }

    private fun parseOptionalDecimal(raw: String?): Double? {
        val cleaned = raw?.trim()?.replace(" ", "")?.replace(',', '.') ?: return null
        if (cleaned.isEmpty()) return null
        val parsed = cleaned.toDoubleOrNull() ?: return null
        return if (parsed >= 0.0 && !parsed.isNaN() && !parsed.isInfinite()) parsed else null
    }

    private fun parseOptionalPositiveInt(raw: String?): Int? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val v = trimmed.toIntOrNull() ?: return INVALID_INT
        return if (v > 0) v else INVALID_INT
    }

    private const val INVALID_INT = -1
}
