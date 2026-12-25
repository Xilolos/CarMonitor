package gr.corolla.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.OverScroller
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class RulerSliderView(context: Context) : View(context) {

    var minValue: Int = 0
    var maxValue: Int = 100
    var step: Int = 1
    var majorEvery: Int = 10
    var valueFormatter: (Int) -> String = { it.toString() }
    var onValueChanged: ((Int) -> Unit)? = null

    private var palette: ThemePalette = UiTheme.palette(context)
    private var currentValue: Int = 0
    private var scrollOffsetPx: Float = 0f
    private var tickSpacingPx: Float = dpPx(14f)

    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var velocityTracker: VelocityTracker? = null
    private var lastTouchX = 0f
    private var isDragging = false

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val triPath = Path()
    private val bgRect = RectF()

    fun configure(
        palette: ThemePalette,
        min: Int,
        max: Int,
        step: Int,
        majorEvery: Int,
        initial: Int,
        tickSpacingDp: Float = 13f,
        formatter: (Int) -> String = { it.toString() },
        onChange: (Int) -> Unit
    ) {
        this.palette = palette
        this.minValue = min
        this.maxValue = max.coerceAtLeast(min + step.coerceAtLeast(1))
        this.step = step.coerceAtLeast(1)
        this.majorEvery = majorEvery.coerceAtLeast(1)
        this.tickSpacingPx = dpPx(tickSpacingDp)
        this.valueFormatter = formatter
        this.onValueChanged = onChange
        setValue(initial, notify = false)
    }

    fun getValue(): Int = currentValue

    fun setValue(value: Int, notify: Boolean = false) {
        val snapped = snapValue(value)
        val changed = snapped != currentValue
        currentValue = snapped
        scrollOffsetPx = valueToOffset(snapped)
        if (changed && notify) {
            onValueChanged?.invoke(snapped)
        }
        invalidate()
    }

    private fun snapValue(v: Int): Int {
        val clamped = v.coerceIn(minValue, maxValue)
        val steps = ((clamped - minValue).toFloat() / step.toFloat()).roundToInt()
        return (minValue + steps * step).coerceIn(minValue, maxValue)
    }

    private fun valueToOffset(v: Int): Float =
        ((v - minValue).toFloat() / step.toFloat()) * tickSpacingPx

    private fun maxOffset(): Float =
        ((maxValue - minValue).toFloat() / step.toFloat()) * tickSpacingPx

    private fun updateFromOffset(newOffset: Float, triggerHaptic: Boolean) {
        scrollOffsetPx = newOffset.coerceIn(0f, maxOffset())
        val stepIndex = (scrollOffsetPx / tickSpacingPx).roundToInt()
        val snapped = (minValue + stepIndex * step).coerceIn(minValue, maxValue)
        if (snapped != currentValue) {
            currentValue = snapped
            if (triggerHaptic) AppMotion.tickHaptic(this)
            onValueChanged?.invoke(snapped)
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val desiredH = dpPx(64f).toInt()
        setMeasuredDimension(w, desiredH)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Recessed ruler track
        bgRect.set(0f, 0f, w, h)
        needlePaint.color = palette.secondaryBtnBg
        canvas.drawRoundRect(bgRect, dpPx(12f), dpPx(12f), needlePaint)
        tickPaint.style = Paint.Style.STROKE
        tickPaint.strokeWidth = dpPx(1f)
        tickPaint.color = palette.cardBorder
        bgRect.inset(dpPx(0.5f), dpPx(0.5f))
        canvas.drawRoundRect(bgRect, dpPx(12f), dpPx(12f), tickPaint)

        val centerX = w * 0.5f
        val totalSteps = ((maxValue - minValue) / step).coerceAtLeast(1)
        val visibleStepsHalf = (w * 0.55f / tickSpacingPx).toInt() + 2
        val centerStepFloat = scrollOffsetPx / tickSpacingPx
        val startIdx = (floor(centerStepFloat).toInt() - visibleStepsHalf).coerceAtLeast(0)
        val endIdx = (floor(centerStepFloat).toInt() + visibleStepsHalf).coerceAtMost(totalSteps)

        val baseY = h - dpPx(10f)
        labelPaint.textSize = spPx(10.5f)
        tickPaint.style = Paint.Style.STROKE

        for (idx in startIdx..endIdx) {
            val x = centerX + (idx * tickSpacingPx - scrollOffsetPx)
            val isMajor = (idx % majorEvery == 0)
            val isMid = !isMajor && majorEvery >= 4 && majorEvery % 2 == 0 && (idx % (majorEvery / 2) == 0)
            val distNorm = (abs(x - centerX) / (w * 0.5f)).coerceIn(0f, 1f)
            val alpha = ((1f - distNorm * 0.78f) * 255f).toInt().coerceIn(40, 255)

            val tickH = when {
                isMajor -> dpPx(24f)
                isMid -> dpPx(16f)
                else -> dpPx(10f)
            }
            tickPaint.strokeWidth = dpPx(if (isMajor) 1.8f else 1.1f)
            val baseColor = if (isMajor) palette.textPrimary else palette.textSecondary
            tickPaint.color = (alpha shl 24) or (baseColor and 0x00FFFFFF)
            canvas.drawLine(x, baseY - tickH, x, baseY, tickPaint)

            if (isMajor) {
                val valAtTick = minValue + idx * step
                val labelAlpha = ((1f - distNorm * 0.85f) * 255f).toInt().coerceIn(25, 255)
                labelPaint.color = (labelAlpha shl 24) or (palette.textSecondary and 0x00FFFFFF)
                canvas.drawText(valueFormatter(valAtTick), x, dpPx(20f), labelPaint)
            }
        }

        // Fixed center accent needle & pointer triangle
        needlePaint.color = palette.accent
        val nw = dpPx(2.5f)
        canvas.drawRoundRect(centerX - nw * 0.5f, dpPx(8f), centerX + nw * 0.5f, h - dpPx(6f), nw, nw, needlePaint)
        triPath.reset()
        triPath.moveTo(centerX - dpPx(6f), dpPx(4f))
        triPath.lineTo(centerX + dpPx(6f), dpPx(4f))
        triPath.lineTo(centerX, dpPx(11f))
        triPath.close()
        canvas.drawPath(triPath, needlePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) scroller.abortAnimation()
                parent?.requestDisallowInterceptTouchEvent(true)
                lastTouchX = event.x
                isDragging = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dx = event.x - lastTouchX
                if (!isDragging && abs(dx) > touchSlop * 0.5f) {
                    isDragging = true
                }
                if (isDragging) {
                    lastTouchX = event.x
                    updateFromOffset(scrollOffsetPx - dx, triggerHaptic = true)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null

                if (abs(vx) > 250f) {
                    scroller.fling(
                        scrollOffsetPx.roundToInt(), 0,
                        (-vx).roundToInt(), 0,
                        0, maxOffset().roundToInt(),
                        0, 0
                    )
                    postInvalidateOnAnimation()
                } else {
                    snapToNearestAnimated()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun snapToNearestAnimated() {
        val target = valueToOffset(currentValue).roundToInt()
        val dx = target - scrollOffsetPx.roundToInt()
        if (abs(dx) > 1) {
            scroller.startScroll(scrollOffsetPx.roundToInt(), 0, dx, 0, 140)
            postInvalidateOnAnimation()
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            updateFromOffset(scroller.currX.toFloat(), triggerHaptic = true)
            if (scroller.isFinished) {
                snapToNearestAnimated()
            } else {
                postInvalidateOnAnimation()
            }
        }
    }

    private fun dpPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    private fun spPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
}

class HueColorSliderView(context: Context) : View(context) {

    var onColorChanged: ((Int) -> Unit)? = null
    private var currentHue = 0f
    private var borderColor = 0xFF333A48.toInt()
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val barRect = RectF()
    private var lastReportedHue = -1

    fun setBorderColor(color: Int) {
        borderColor = color
        invalidate()
    }

    fun setColor(colorInt: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(colorInt, hsv)
        currentHue = hsv[0].coerceIn(0f, 360f)
        lastReportedHue = currentHue.roundToInt()
        invalidate()
    }

    fun getColor(): Int = Color.HSVToColor(floatArrayOf(currentHue, 0.88f, 0.90f))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, dpPx(44f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padH = dpPx(14f)
        val barH = dpPx(18f)
        val barTop = (h - barH) * 0.5f
        barRect.set(padH, barTop, w - padH, barTop + barH)

        val colors = intArrayOf(
            0xFFFF2D2D.toInt(),
            0xFFFFB000.toInt(),
            0xFFDFE600.toInt(),
            0xFF10B981.toInt(),
            0xFF06B6D4.toInt(),
            0xFF2563EB.toInt(),
            0xFF9333EA.toInt(),
            0xFFFF2D85.toInt(),
            0xFFFF2D2D.toInt()
        )
        barPaint.shader = LinearGradient(barRect.left, 0f, barRect.right, 0f, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(barRect, barH * 0.5f, barH * 0.5f, barPaint)
        strokePaint.color = borderColor
        strokePaint.strokeWidth = dpPx(1f)
        canvas.drawRoundRect(barRect, barH * 0.5f, barH * 0.5f, strokePaint)

        val frac = (currentHue / 360f).coerceIn(0f, 1f)
        val cx = barRect.left + frac * barRect.width()
        val cy = h * 0.5f
        val r = dpPx(13f)

        thumbPaint.color = getColor()
        canvas.drawCircle(cx, cy, r, thumbPaint)
        strokePaint.color = Color.WHITE
        strokePaint.strokeWidth = dpPx(2.8f)
        canvas.drawCircle(cx, cy, r, strokePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val padH = dpPx(14f)
                val trackW = (width - padH * 2f).coerceAtLeast(1f)
                val frac = ((event.x - padH) / trackW).coerceIn(0f, 1f)
                currentHue = frac * 360f
                val rounded = currentHue.roundToInt()
                if (abs(rounded - lastReportedHue) >= 6) {
                    lastReportedHue = rounded
                    AppMotion.tickHaptic(this)
                }
                invalidate()
                onColorChanged?.invoke(getColor())
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dpPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
}

object TactileControls {

    class RulerFieldController(
        val view: LinearLayout,
        private val slider: RulerSliderView,
        private val exactInput: EditText,
        private val isManualMode: () -> Boolean,
        private val allowDecimalExact: Boolean
    ) {
        fun getValue(): Int {
            if (isManualMode()) {
                val raw = exactInput.text?.toString()?.trim()?.replace(" ", "")?.replace(".", "")?.replace(',', '.')
                val parsed = raw?.toDoubleOrNull()
                if (parsed != null && parsed.isFinite()) {
                    return parsed.roundToInt().coerceIn(slider.minValue, slider.maxValue)
                }
            }
            return slider.getValue()
        }

        fun setValue(v: Int, notify: Boolean = false) {
            slider.setValue(v, notify = notify)
            exactInput.setText(v.toString())
        }

        fun getOptionalExactDouble(): Double? {
            if (isManualMode()) {
                val raw = exactInput.text?.toString()?.trim()?.replace(" ", "")?.replace(',', '.')
                if (raw.isNullOrEmpty()) return null
                val parsed = raw.toDoubleOrNull()
                if (parsed != null && parsed.isFinite() && parsed >= 0.0) return parsed
            }
            val v = slider.getValue()
            return if (v <= 0 && !allowDecimalExact) null else v.toDouble()
        }
    }

    fun createRulerField(
        context: Context,
        p: ThemePalette,
        label: String,
        min: Int,
        max: Int,
        step: Int,
        majorEvery: Int,
        initial: Int,
        formatReadout: (Int) -> String,
        formatTick: (Int) -> String = { it.toString() },
        presets: List<Int> = emptyList(),
        presetFormatter: (Int) -> String = { formatReadout(it) },
        allowKeyboardFallback: Boolean = true,
        allowDecimalExact: Boolean = false,
        onValueChanged: ((Int) -> Unit)? = null
    ): RulerFieldController {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(context, 12)
            }
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(context, 4)
            }
        }
        headerRow.addView(TextView(context).apply {
            text = label
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        var manualMode = false
        val readout = TextView(context).apply {
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, UiTheme.dp(context, 2), 0, UiTheme.dp(context, 6))
        }

        val ruler = RulerSliderView(context)
        val exactBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val exactInput = EditText(context).apply {
            inputType = if (allowDecimalExact) {
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            } else {
                InputType.TYPE_CLASS_NUMBER
            }
            setTextColor(p.textPrimary)
            setHintTextColor(p.textSecondary)
            background = UiTheme.roundedRect(context, p.secondaryBtnBg, 10, p.cardBorder, 1)
            val pad = UiTheme.dp(context, 12)
            setPadding(pad, pad, pad, pad)
            setText(initial.coerceIn(min, max).toString())
        }
        exactBox.addView(exactInput)

        ruler.configure(
            palette = p,
            min = min,
            max = max,
            step = step,
            majorEvery = majorEvery,
            initial = initial,
            formatter = formatTick
        ) { v ->
            readout.text = formatReadout(v)
            if (!manualMode) {
                exactInput.setText(v.toString())
            }
            onValueChanged?.invoke(v)
        }
        readout.text = formatReadout(ruler.getValue())

        if (allowKeyboardFallback) {
            val kbBtn = TextView(context).apply {
                text = "⌨"
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
                contentDescription = "Πληκτρολόγηση"
                isClickable = true
                isFocusable = true
                background = UiTheme.rippleBg(context, p.secondaryBtnBg, 10, p.cardBorder)
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 38), UiTheme.dp(context, 32))
                setOnClickListener {
                    manualMode = !manualMode
                    if (manualMode) {
                        exactInput.setText(ruler.getValue().toString())
                        exactInput.setSelection(exactInput.text.length)
                        ruler.visibility = View.GONE
                        exactBox.visibility = View.VISIBLE
                        setTextColor(p.accent)
                    } else {
                        val parsed = exactInput.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull()
                        if (parsed != null && parsed.isFinite()) {
                            ruler.setValue(parsed.roundToInt(), notify = true)
                            readout.text = formatReadout(ruler.getValue())
                        }
                        exactBox.visibility = View.GONE
                        ruler.visibility = View.VISIBLE
                        setTextColor(p.textSecondary)
                    }
                }
            }
            headerRow.addView(kbBtn)
        }

        root.addView(headerRow)
        root.addView(readout)
        root.addView(ruler)
        root.addView(exactBox)

        if (presets.isNotEmpty()) {
            val chipStrip = createChipStrip(
                context = context,
                p = p,
                labels = presets.map(presetFormatter),
                onChipClick = { idx ->
                    val chosen = presets[idx]
                    manualMode = false
                    exactBox.visibility = View.GONE
                    ruler.visibility = View.VISIBLE
                    ruler.setValue(chosen, notify = true)
                    readout.text = formatReadout(ruler.getValue())
                }
            )
            chipStrip.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(context, 8)
            }
            root.addView(chipStrip)
        }

        return RulerFieldController(
            view = root,
            slider = ruler,
            exactInput = exactInput,
            isManualMode = { manualMode },
            allowDecimalExact = allowDecimalExact
        )
    }

    class StepperController<T>(
        val view: LinearLayout,
        val getValue: () -> T,
        val setValue: (T) -> Unit
    )

    fun createIntStepper(
        context: Context,
        p: ThemePalette,
        label: String,
        min: Int,
        max: Int,
        step: Int,
        initial: Int,
        formatValue: (Int) -> String,
        presets: List<Int> = emptyList(),
        presetFormatter: (Int) -> String = { formatValue(it) },
        onChanged: ((Int) -> Unit)? = null
    ): StepperController<Int> {
        var current = initial.coerceIn(min, max)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(context, 12)
            }
        }
        if (label.isNotBlank()) {
            root.addView(TextView(context).apply {
                text = label
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, UiTheme.dp(context, 6))
            })
        }

        val valueTv = TextView(context).apply {
            text = formatValue(current)
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        fun applyVal(next: Int, haptic: Boolean) {
            val clamped = next.coerceIn(min, max)
            if (clamped != current) {
                current = clamped
                valueTv.text = formatValue(current)
                if (haptic) AppMotion.tickHaptic(valueTv)
                onChanged?.invoke(current)
            }
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.roundedRect(context, p.secondaryBtnBg, 14, p.cardBorder, 1)
            val pad = UiTheme.dp(context, 6)
            setPadding(pad, pad, pad, pad)
        }
        row.addView(makeRepeatStepperBtn(context, p, "−") { applyVal(current - step, true) })
        row.addView(valueTv)
        row.addView(makeRepeatStepperBtn(context, p, "+") { applyVal(current + step, true) })
        root.addView(row)

        if (presets.isNotEmpty()) {
            val chips = createChipStrip(context, p, presets.map(presetFormatter)) { idx ->
                applyVal(presets[idx], true)
            }
            chips.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(context, 8)
            }
            root.addView(chips)
        }

        return StepperController(
            view = root,
            getValue = { current },
            setValue = { v ->
                current = v.coerceIn(min, max)
                valueTv.text = formatValue(current)
            }
        )
    }

    fun createDoubleStepper(
        context: Context,
        p: ThemePalette,
        label: String,
        minTenths: Int,
        maxTenths: Int,
        stepTenths: Int,
        initial: Double,
        formatValue: (Double) -> String,
        presets: List<Double> = emptyList(),
        presetFormatter: (Double) -> String = { formatValue(it) },
        onChanged: ((Double) -> Unit)? = null
    ): StepperController<Double> {
        var currentTenths = (initial * 10.0).roundToInt().coerceIn(minTenths, maxTenths)
        val inner = createIntStepper(
            context = context,
            p = p,
            label = label,
            min = minTenths,
            max = maxTenths,
            step = stepTenths,
            initial = currentTenths,
            formatValue = { t -> formatValue(t / 10.0) },
            presets = presets.map { (it * 10.0).roundToInt() },
            presetFormatter = { t -> presetFormatter(t / 10.0) },
            onChanged = { t ->
                currentTenths = t
                onChanged?.invoke(t / 10.0)
            }
        )
        return StepperController(
            view = inner.view,
            getValue = { inner.getValue() / 10.0 },
            setValue = { d ->
                currentTenths = (d * 10.0).roundToInt().coerceIn(minTenths, maxTenths)
                inner.setValue(currentTenths)
            }
        )
    }

    private fun makeRepeatStepperBtn(
        context: Context,
        p: ThemePalette,
        symbol: String,
        onStep: () -> Unit
    ): TextView {
        val handler = Handler(Looper.getMainLooper())
        var delayMs = 340L
        val repeatTask = object : Runnable {
            override fun run() {
                onStep()
                delayMs = (delayMs * 0.78f).toLong().coerceAtLeast(70L)
                handler.postDelayed(this, delayMs)
            }
        }
        val size = UiTheme.dp(context, 44)
        return TextView(context).apply {
            text = symbol
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(context, p.cardBg, 10, p.cardBorder)
            layoutParams = LinearLayout.LayoutParams(size, size)
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.isPressed = true
                        onStep()
                        delayMs = 340L
                        handler.postDelayed(repeatTask, 380L)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.isPressed = false
                        handler.removeCallbacks(repeatTask)
                        true
                    }
                    else -> false
                }
            }
        }
    }

    class WheelPickerController(
        val view: LinearLayout,
        private val picker: NumberPicker,
        private val valueForIndex: (Int) -> Int
    ) {
        fun getValue(): Int = valueForIndex(picker.value)
        fun setIndex(idx: Int) {
            picker.value = idx.coerceIn(picker.minValue, picker.maxValue)
        }
    }

    fun createAlarmWheelPicker(
        context: Context,
        p: ThemePalette,
        label: String,
        displayValues: Array<String>,
        initialIndex: Int,
        wheelHeightDp: Int = 128,
        onIndexChanged: ((Int) -> Unit)? = null
    ): WheelPickerController {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(context, 10)
            }
        }
        if (label.isNotBlank()) {
            root.addView(TextView(context).apply {
                text = label
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, UiTheme.dp(context, 6))
            })
        }

        val housing = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = UiTheme.roundedRect(context, p.secondaryBtnBg, 14, p.cardBorder, 1)
            setPadding(UiTheme.dp(context, 10), UiTheme.dp(context, 4), UiTheme.dp(context, 10), UiTheme.dp(context, 4))
        }
        val textSizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 19f, context.resources.displayMetrics
        )
        val picker = object : NumberPicker(context) {
            override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
                parent?.requestDisallowInterceptTouchEvent(true)
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            minValue = 0
            maxValue = (displayValues.size - 1).coerceAtLeast(0)
            displayedValues = displayValues
            value = initialIndex.coerceIn(0, maxValue)
            wrapSelectorWheel = false
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            try {
                textColor = p.textPrimary
                textSize = textSizePx
                selectionDividerHeight = UiTheme.dp(context, 1)
            } catch (_: Throwable) {
            }
            for (c in 0 until childCount) {
                val child = getChildAt(c)
                if (child is EditText) {
                    child.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    child.setTextColor(p.textPrimary)
                    child.isFocusable = false
                    child.isCursorVisible = false
                }
            }
            setOnValueChangedListener { v, _, newVal ->
                AppMotion.tickHaptic(v)
                onIndexChanged?.invoke(newVal)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(context, wheelHeightDp)
            )
        }
        housing.addView(picker)
        root.addView(housing)
        return WheelPickerController(root, picker) { idx -> idx }
    }

    class DualKmWheelController(
        val view: LinearLayout,
        private val thousandsPicker: NumberPicker,
        private val hundredsPicker: NumberPicker
    ) {
        fun getKm(): Int = thousandsPicker.value * 1000 + hundredsPicker.value * 100
        fun setKm(km: Int) {
            val safe = km.coerceAtLeast(0)
            thousandsPicker.value = (safe / 1000).coerceIn(thousandsPicker.minValue, thousandsPicker.maxValue)
            hundredsPicker.value = ((safe % 1000) / 100).coerceIn(0, 9)
        }
    }

    fun createDualKmWheel(
        context: Context,
        p: ThemePalette,
        label: String,
        maxThousands: Int,
        initialKm: Int,
        onChanged: ((Int) -> Unit)? = null
    ): DualKmWheelController {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiTheme.dp(context, 10)
            }
        }
        if (label.isNotBlank()) {
            root.addView(TextView(context).apply {
                text = label
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, UiTheme.dp(context, 6))
            })
        }

        val housing = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.roundedRect(context, p.secondaryBtnBg, 14, p.cardBorder, 1)
            setPadding(UiTheme.dp(context, 12), UiTheme.dp(context, 4), UiTheme.dp(context, 12), UiTheme.dp(context, 4))
        }
        val textSizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 20f, context.resources.displayMetrics
        )
        fun makePicker(min: Int, max: Int, values: Array<String>, start: Int): NumberPicker {
            return object : NumberPicker(context) {
                override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return super.dispatchTouchEvent(ev)
                }
            }.apply {
                minValue = min
                maxValue = max
                displayedValues = values
                value = start.coerceIn(min, max)
                wrapSelectorWheel = true
                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
                try {
                    textColor = p.textPrimary
                    textSize = textSizePx
                    selectionDividerHeight = UiTheme.dp(context, 1)
                } catch (_: Throwable) {
                }
                layoutParams = LinearLayout.LayoutParams(0, UiTheme.dp(context, 120), 1f)
            }
        }

        val kValues = Array(maxThousands + 1) { it.toString() }
        val hValues = Array(10) { (it * 100).toString().padStart(3, '0') }
        val kPicker = makePicker(0, maxThousands, kValues, (initialKm / 1000).coerceIn(0, maxThousands))
        val hPicker = makePicker(0, 9, hValues, ((initialKm % 1000) / 100).coerceIn(0, 9))

        val notify: () -> Unit = {
            onChanged?.invoke(kPicker.value * 1000 + hPicker.value * 100)
        }
        kPicker.setOnValueChangedListener { v, _, _ -> AppMotion.tickHaptic(v); notify() }
        hPicker.setOnValueChangedListener { v, _, _ -> AppMotion.tickHaptic(v); notify() }

        housing.addView(kPicker)
        housing.addView(TextView(context).apply {
            text = "."
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(UiTheme.dp(context, 4), 0, UiTheme.dp(context, 4), 0)
        })
        housing.addView(hPicker)
        housing.addView(TextView(context).apply {
            text = "km"
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(UiTheme.dp(context, 8), 0, 0, 0)
        })
        root.addView(housing)
        return DualKmWheelController(root, kPicker, hPicker)
    }

    class OdometerDrumController(
        val view: LinearLayout,
        private val pickers: List<NumberPicker>,
        private val manualInput: EditText,
        private val isManualMode: () -> Boolean,
        private val syncPreview: () -> Unit
    ) {
        fun getKm(): Double {
            if (isManualMode()) {
                val cleaned = manualInput.text?.toString()?.trim()?.replace(" ", "")?.replace(".", "")?.replace(',', '.')
                val parsed = cleaned?.toDoubleOrNull()
                if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                    return parsed.roundToLong().toDouble()
                }
            }
            return MaintenanceEvaluator.combineOdometerDigits(IntArray(6) { pickers[it].value }).toDouble()
        }

        fun setKm(km: Double) {
            val d = MaintenanceEvaluator.splitOdometerDigits(km)
            for (i in 0 until 6) {
                pickers[i].value = d[i]
            }
            manualInput.setText(km.roundToLong().toString())
            syncPreview()
        }
    }

    fun createOdometerDrumPicker(
        context: Context,
        p: ThemePalette,
        initialKm: Double,
        titleLabel: String = "ODO • ΜΗΧΑΝΙΚΟ ΟΔΟΜΕΤΡΟ",
        wheelHeightDp: Int = 128,
        onChanged: ((Double) -> Unit)? = null
    ): OdometerDrumController {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val digits = MaintenanceEvaluator.splitOdometerDigits(initialKm)

        val wheelHousing = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiTheme.roundedRect(context, p.odoPanelBg, 14, p.odoPanelBorder, 2)
            val pad = UiTheme.dp(context, 12)
            setPadding(pad, pad, pad, pad)
        }

        val microHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        microHeader.addView(View(context).apply {
            background = UiTheme.roundedRect(context, p.accent, 2)
            layoutParams = LinearLayout.LayoutParams(
                UiTheme.dp(context, 18), UiTheme.dp(context, 3)
            ).apply { marginEnd = UiTheme.dp(context, 8) }
        })
        microHeader.addView(TextView(context).apply {
            text = titleLabel
            setTextColor(p.odoPanelSubtext)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        var manualMode = false
        val manualBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val manualInput = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "π.χ. 148000"
            setTextColor(p.textPrimary)
            setHintTextColor(p.textSecondary)
            background = UiTheme.roundedRect(context, p.secondaryBtnBg, 10, p.cardBorder, 1)
            val pad = UiTheme.dp(context, 12)
            setPadding(pad, pad, pad, pad)
            if (initialKm >= 0.5) setText(initialKm.roundToLong().toString())
        }
        manualBox.addView(manualInput)

        val livePreview = TextView(context).apply {
            setTextColor(p.odoPanelText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, UiTheme.dp(context, 4), 0, UiTheme.dp(context, 8))
        }

        val wheelsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val pickers = ArrayList<NumberPicker>(6)
        fun updatePreview() {
            val combined = MaintenanceEvaluator.combineOdometerDigits(IntArray(6) { pickers[it].value })
            livePreview.text = MaintenanceEvaluator.formatKmWhole(combined)
            onChanged?.invoke(combined.toDouble())
        }

        val textSizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 20f, context.resources.displayMetrics
        )
        val divH = UiTheme.dp(context, 1)
        val wheelH = UiTheme.dp(context, wheelHeightDp)

        for (i in 0 until 6) {
            if (i == 3) {
                wheelsRow.addView(TextView(context).apply {
                    text = "."
                    setTextColor(p.odoPanelSubtext)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(UiTheme.dp(context, 1), 0, UiTheme.dp(context, 1), 0)
                })
            }
            val drum = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = UiTheme.roundedRect(context, 0xFF141923.toInt(), 8, 0xFF2B3444.toInt(), 1)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    val m = UiTheme.dp(context, 2)
                    marginStart = m
                    marginEnd = m
                }
            }
            val picker = object : NumberPicker(context) {
                override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return super.dispatchTouchEvent(ev)
                }
            }.apply {
                minValue = 0
                maxValue = 9
                value = digits[i]
                wrapSelectorWheel = true
                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
                try {
                    textColor = 0xFFF7FAFC.toInt()
                    textSize = textSizePx
                    selectionDividerHeight = divH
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
                setOnValueChangedListener { v, _, _ ->
                    AppMotion.tickHaptic(v)
                    updatePreview()
                }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, wheelH)
            }
            pickers.add(picker)
            drum.addView(picker)
            wheelsRow.addView(drum)
        }
        updatePreview()

        val kbToggle = TextView(context).apply {
            text = "⌨"
            setTextColor(p.odoPanelSubtext)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            contentDescription = "Πληκτρολόγηση"
            isClickable = true
            isFocusable = true
            background = UiTheme.rippleBg(context, 0xFF1E2430.toInt(), 8)
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 36), UiTheme.dp(context, 30))
            setOnClickListener {
                manualMode = !manualMode
                if (manualMode) {
                    val km = MaintenanceEvaluator.combineOdometerDigits(IntArray(6) { pickers[it].value })
                    manualInput.setText(km.toString())
                    manualInput.setSelection(manualInput.text.length)
                    wheelsRow.visibility = View.GONE
                    livePreview.visibility = View.GONE
                    manualBox.visibility = View.VISIBLE
                    setTextColor(p.accent)
                } else {
                    val cleaned = manualInput.text?.toString()?.trim()?.replace(" ", "")?.replace(".", "")?.replace(',', '.')
                    cleaned?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let { km ->
                        val d = MaintenanceEvaluator.splitOdometerDigits(km)
                        for (idx in 0 until 6) pickers[idx].value = d[idx]
                        updatePreview()
                    }
                    manualBox.visibility = View.GONE
                    livePreview.visibility = View.VISIBLE
                    wheelsRow.visibility = View.VISIBLE
                    setTextColor(p.odoPanelSubtext)
                }
            }
        }
        microHeader.addView(kbToggle)

        wheelHousing.addView(microHeader)
        wheelHousing.addView(livePreview)
        wheelHousing.addView(wheelsRow)
        root.addView(wheelHousing)
        root.addView(manualBox.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(context, 8)
            }
        })

        return OdometerDrumController(
            view = root,
            pickers = pickers,
            manualInput = manualInput,
            isManualMode = { manualMode },
            syncPreview = ::updatePreview
        )
    }

    fun createChipStrip(
        context: Context,
        p: ThemePalette,
        labels: List<String>,
        activeIndex: Int = -1,
        onChipClick: (Int) -> Unit
    ): HorizontalScrollView {
        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        labels.forEachIndexed { idx, label ->
            val selected = idx == activeIndex
            row.addView(TextView(context).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) p.accentText else p.secondaryBtnText)
                background = UiTheme.rippleBg(
                    context,
                    if (selected) p.accent else p.secondaryBtnBg,
                    18,
                    if (selected) null else p.cardBorder
                )
                isClickable = true
                isFocusable = true
                minHeight = UiTheme.dp(context, 34)
                gravity = Gravity.CENTER
                setPadding(UiTheme.dp(context, 12), UiTheme.dp(context, 6), UiTheme.dp(context, 12), UiTheme.dp(context, 6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx < labels.lastIndex) marginEnd = UiTheme.dp(context, 6)
                }
                setOnClickListener {
                    AppMotion.tickHaptic(this)
                    onChipClick(idx)
                }
            })
        }
        hScroll.addView(row)
        return hScroll
    }

    fun createStyledInput(
        context: Context,
        p: ThemePalette,
        hintText: String,
        initialText: String = "",
        singleLine: Boolean = true,
        inputType: Int = InputType.TYPE_CLASS_TEXT
    ): EditText {
        return EditText(context).apply {
            this.hint = hintText
            this.inputType = inputType
            setSingleLine(singleLine)
            setTextColor(p.textPrimary)
            setHintTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            background = UiTheme.roundedRect(context, p.secondaryBtnBg, 12, p.cardBorder, 1)
            val pad = UiTheme.dp(context, 12)
            setPadding(pad, pad, pad, pad)
            if (initialText.isNotEmpty()) {
                setText(initialText)
            }
        }
    }

    fun formatCompactKm(km: Int): String = when {
        km >= 1000 && km % 1000 == 0 -> "${km / 1000}k"
        km >= 1000 -> String.format(Locale.US, "%.1fk", km / 1000.0)
        else -> km.toString()
    }
}
