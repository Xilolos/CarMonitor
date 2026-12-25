package gr.corolla.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class OdometerView(context: Context) : View(context) {

    private var style: OdometerStyle = OdometerStyle.MECHANICAL
    private var palette: ThemePalette = UiTheme.palette(context)
    private var targetKm: Double = 0.0
    private var displayKm: Double = 0.0
    private var tripKm: Double = 0.0
    private var gpsActive: Boolean = false
    private var animator: ValueAnimator? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val leftTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.LEFT }
    private val rightTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    private val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val segPath = Path()
    private val rect = RectF()
    private val innerRect = RectF()
    private val wheelRect = RectF()

    private var cachedDrumShaderHeight = -1f
    private var darkDrumShader: LinearGradient? = null
    private var ivoryDrumShader: LinearGradient? = null
    private var glassSheenShader: LinearGradient? = null
    private var cachedGlareHeight = -1f

    fun setVisuals(style: OdometerStyle, palette: ThemePalette) {
        this.style = style
        this.palette = palette
        cachedDrumShaderHeight = -1f
        cachedGlareHeight = -1f
        invalidate()
    }

    fun setOdometer(totalKm: Double, tripKm: Double, gpsActive: Boolean, animate: Boolean = true) {
        val safeTotal = totalKm.coerceIn(0.0, 999_999.9)
        val safeTrip = tripKm.coerceAtLeast(0.0)
        this.tripKm = safeTrip
        this.gpsActive = gpsActive

        val delta = kotlin.math.abs(safeTotal - displayKm)
        this.targetKm = safeTotal
        contentDescription = "Οδόμετρο ${MaintenanceEvaluator.formatKmWhole(safeTotal)}" +
            if (gpsActive) ", τρέχουσα διαδρομή ${MaintenanceEvaluator.formatTripKmOneDecimal(safeTrip)}" else ""

        if (animate && delta > 0.01 && delta <= 25.0 && isAttachedToWindow) {
            animator?.cancel()
            val start = displayKm
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 380L
                interpolator = DecelerateInterpolator()
                addUpdateListener { va ->
                    val frac = va.animatedValue as Float
                    displayKm = start + (safeTotal - start) * frac
                    invalidate()
                }
                start()
            }
        } else {
            animator?.cancel()
            displayKm = safeTotal
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredH = dpPx(124f).toInt()
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val hSize = MeasureSpec.getSize(heightMeasureSpec)
        val height = when (hMode) {
            MeasureSpec.EXACTLY -> hSize
            MeasureSpec.AT_MOST -> minOf(desiredH, hSize)
            else -> desiredH
        }
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        when (style) {
            OdometerStyle.MECHANICAL -> drawMechanical(canvas, w, h)
            OdometerStyle.DIGITAL_LCD -> drawDigitalLcd(canvas, w, h)
            OdometerStyle.OPTITRON -> drawOptitron(canvas, w, h)
            OdometerStyle.COCKPIT -> drawCockpit(canvas, w, h)
        }
    }

    private fun drawMechanical(canvas: Canvas, w: Float, h: Float) {
        val outerR = dpPx(14f)
        rect.set(0f, 0f, w, h)
        fillPaint.shader = null
        fillPaint.color = 0xFF0E1218.toInt()
        canvas.drawRoundRect(rect, outerR, outerR, fillPaint)

        // Metallic double bevel border
        strokePaint.color = 0xFF323A49.toInt()
        strokePaint.strokeWidth = dpPx(1.5f)
        rect.inset(dpPx(0.75f), dpPx(0.75f))
        canvas.drawRoundRect(rect, outerR, outerR, strokePaint)

        // Subtle brushed top highlight line
        strokePaint.color = 0x33FFFFFF
        strokePaint.strokeWidth = dpPx(1f)
        canvas.drawLine(dpPx(16f), dpPx(2.5f), w - dpPx(16f), dpPx(2.5f), strokePaint)

        // Top eyebrow labels
        leftTextPaint.color = 0xFF8C96A8.toInt()
        leftTextPaint.textSize = spPx(10f)
        leftTextPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        leftTextPaint.letterSpacing = 0.16f
        canvas.drawText("TOTAL", dpPx(16f), dpPx(21f), leftTextPaint)

        rightTextPaint.color = 0xFF7D8799.toInt()
        rightTextPaint.textSize = spPx(10f)
        rightTextPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        rightTextPaint.letterSpacing = 0.08f
        canvas.drawText("km", w - dpPx(16f), dpPx(21f), rightTextPaint)

        // Recessed bezel frame around drum wheels
        val padH = dpPx(14f)
        val winTop = dpPx(30f)
        val winBottom = h - dpPx(32f)
        val winW = w - padH * 2f
        innerRect.set(padH, winTop, w - padH, winBottom)

        fillPaint.color = 0xFF040608.toInt()
        canvas.drawRoundRect(innerRect, dpPx(7f), dpPx(7f), fillPaint)
        strokePaint.color = 0xFF282F3C.toInt()
        strokePaint.strokeWidth = dpPx(1.2f)
        canvas.drawRoundRect(innerRect, dpPx(7f), dpPx(7f), strokePaint)

        val drumPad = dpPx(4f)
        val drumTop = winTop + drumPad
        val drumBottom = winBottom - drumPad
        val drumH = drumBottom - drumTop
        val gap = dpPx(2.8f)
        val wheelCount = 7
        val totalGaps = gap * (wheelCount - 1)
        val wheelW = ((winW - drumPad * 2f) - totalGaps) / wheelCount.toFloat()

        ensureDrumShaders(drumTop, drumBottom, drumH)

        // Compute tenths-scaled odometer for smooth cascading roll
        val safeTenths = (displayKm * 10.0).coerceIn(0.0, 9_999_999.9)
        val intTenths = floor(safeTenths).toLong()
        val tenthsFrac = (safeTenths - intTenths.toDouble()).toFloat()

        // Determine per-wheel digit & fractional scroll offset (right to left)
        val digitValues = IntArray(wheelCount)
        val digitOffsets = FloatArray(wheelCount)
        var temp = intTenths
        var carryRolls = true
        for (idx in wheelCount - 1 downTo 0) {
            val d = (temp % 10L).toInt()
            digitValues[idx] = d
            if (idx == wheelCount - 1) {
                digitOffsets[idx] = tenthsFrac
            } else if (carryRolls) {
                val prevD = digitValues[idx + 1]
                val prevOff = digitOffsets[idx + 1]
                digitOffsets[idx] = if (prevD == 9) prevOff else 0f
            } else {
                digitOffsets[idx] = 0f
            }
            if (digitValues[idx] != 9 || digitOffsets[idx] <= 0.001f) {
                carryRolls = false
            }
            temp /= 10L
        }

        val numSize = minOf(drumH * 0.64f, wheelW * 0.88f)
        textPaint.textSize = numSize
        textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val fm = textPaint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) * 0.5f

        var curX = padH + drumPad
        for (i in 0 until wheelCount) {
            val isTenths = (i == wheelCount - 1)
            wheelRect.set(curX, drumTop, curX + wheelW, drumBottom)

            fillPaint.shader = if (isTenths) ivoryDrumShader else darkDrumShader
            canvas.drawRoundRect(wheelRect, dpPx(3.5f), dpPx(3.5f), fillPaint)
            fillPaint.shader = null

            // Subtle side bevel inside each drum slot
            strokePaint.color = if (isTenths) 0x554B5563 else 0x88000000.toInt()
            strokePaint.strokeWidth = dpPx(0.8f)
            canvas.drawRoundRect(wheelRect, dpPx(3.5f), dpPx(3.5f), strokePaint)

            // Draw rolling digit clipped to wheel bounds
            canvas.save()
            canvas.clipRect(wheelRect)
            val d = digitValues[i]
            val offset = digitOffsets[i]
            val cx = curX + wheelW * 0.5f
            val cy = drumTop + drumH * 0.5f
            val travel = drumH * 0.92f
            textPaint.color = if (isTenths) 0xFFDC2626.toInt() else 0xFFF3F4F6.toInt()
            canvas.drawText(d.toString(), cx, cy + baselineOffset - offset * travel, textPaint)
            if (offset > 0.005f) {
                val nextD = (d + 1) % 10
                canvas.drawText(nextD.toString(), cx, cy + baselineOffset + (1f - offset) * travel, textPaint)
            }
            canvas.restore()

            curX += wheelW + gap
        }

        // Specular curved glass sheen over upper half of drum window
        fillPaint.shader = glassSheenShader
        canvas.drawRoundRect(innerRect, dpPx(7f), dpPx(7f), fillPaint)
        fillPaint.shader = null

        drawBottomTelemetryStrip(canvas, w, h, 0xFF7D8799.toInt(), 0xFF4ADE80.toInt())
    }

    private fun ensureDrumShaders(drumTop: Float, drumBottom: Float, drumH: Float) {
        if (kotlin.math.abs(cachedDrumShaderHeight - drumH) < 0.5f && darkDrumShader != null) {
            return
        }
        cachedDrumShaderHeight = drumH
        darkDrumShader = LinearGradient(
            0f, drumTop, 0f, drumBottom,
            intArrayOf(0xFF050709.toInt(), 0xFF1F2530.toInt(), 0xFF2B3240.toInt(), 0xFF171C25.toInt(), 0xFF040507.toInt()),
            floatArrayOf(0f, 0.25f, 0.5f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        ivoryDrumShader = LinearGradient(
            0f, drumTop, 0f, drumBottom,
            intArrayOf(0xFF7D8590.toInt(), 0xFFE5E7EB.toInt(), 0xFFF8FAFC.toInt(), 0xFFD1D5DB.toInt(), 0xFF6B7280.toInt()),
            floatArrayOf(0f, 0.22f, 0.48f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        glassSheenShader = LinearGradient(
            0f, drumTop, 0f, drumTop + drumH * 0.45f,
            intArrayOf(0x22FFFFFF, 0x06FFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private fun drawDigitalLcd(canvas: Canvas, w: Float, h: Float) {
        val outerR = dpPx(14f)
        rect.set(0f, 0f, w, h)
        fillPaint.shader = null
        fillPaint.color = 0xFF121417.toInt()
        canvas.drawRoundRect(rect, outerR, outerR, fillPaint)

        strokePaint.color = 0xFF2D333E.toInt()
        strokePaint.strokeWidth = dpPx(1.5f)
        rect.inset(dpPx(0.75f), dpPx(0.75f))
        canvas.drawRoundRect(rect, outerR, outerR, strokePaint)

        val padH = dpPx(14f)
        val winTop = dpPx(14f)
        val winBottom = h - dpPx(32f)
        innerRect.set(padH, winTop, w - padH, winBottom)

        // Classic warm amber backlit LCD tint (or subtle accent wash)
        val lcdBg = 0xFF1C170D.toInt()
        val litColor = 0xFFFFB020.toInt()
        val ghostColor = 0x1DFFB020

        fillPaint.color = lcdBg
        canvas.drawRoundRect(innerRect, dpPx(8f), dpPx(8f), fillPaint)
        strokePaint.color = 0xFF3E331D.toInt()
        strokePaint.strokeWidth = dpPx(1.2f)
        canvas.drawRoundRect(innerRect, dpPx(8f), dpPx(8f), strokePaint)

        leftTextPaint.color = 0x99FFB020.toInt()
        leftTextPaint.textSize = spPx(9.5f)
        leftTextPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        leftTextPaint.letterSpacing = 0.14f
        canvas.drawText("ODO", innerRect.left + dpPx(10f), innerRect.top + dpPx(15f), leftTextPaint)

        rightTextPaint.color = 0xBBFFB020.toInt()
        rightTextPaint.textSize = spPx(10f)
        rightTextPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        canvas.drawText("km", innerRect.right - dpPx(10f), innerRect.bottom - dpPx(9f), rightTextPaint)

        val safeTenths = (displayKm * 10.0).roundToLong().coerceIn(0L, 9_999_999L)
        val intPart = safeTenths / 10L
        val tenthsDigit = (safeTenths % 10L).toInt()
        val intStr = intPart.toString().padStart(6, '0')

        val availLeft = innerRect.left + dpPx(12f)
        val availRight = innerRect.right - dpPx(32f)
        val availW = availRight - availLeft
        val digitH = (innerRect.height() - dpPx(26f)).coerceAtLeast(dpPx(28f))
        val digitTop = innerRect.top + dpPx(18f)
        val spacing = availW / 7.45f
        val dW = (spacing * 0.78f).coerceAtMost(digitH * 0.62f)
        val thick = (dW * 0.18f).coerceAtLeast(dpPx(2.2f))

        // Lead zero blanking (keep last integer digit always visible)
        val firstNonZero = intStr.indexOfFirst { it != '0' }.let { if (it == -1) 5 else it }
        val startX = availRight - (spacing * 6.9f)
        for (i in 0 until 6) {
            val x = startX + i * spacing
            val active = if (i < firstNonZero) -1 else intStr[i].digitToInt()
            drawSevenSegmentDigit(canvas, x, digitTop, dW, digitH, thick, active, litColor, ghostColor)
        }

        // Decimal dot
        val dotX = startX + 6 * spacing - spacing * 0.14f
        fillPaint.color = litColor
        canvas.drawCircle(dotX, digitTop + digitH - thick * 0.6f, thick * 0.55f, fillPaint)

        // Smaller tenths digit
        val smallH = digitH * 0.76f
        val smallW = dW * 0.76f
        val smallTop = digitTop + (digitH - smallH)
        drawSevenSegmentDigit(
            canvas,
            startX + 6 * spacing + spacing * 0.10f,
            smallTop,
            smallW,
            smallH,
            thick * 0.85f,
            tenthsDigit,
            litColor,
            ghostColor
        )

        drawBottomTelemetryStrip(canvas, w, h, 0xFF9C8A67.toInt(), litColor)
    }

    private fun drawSevenSegmentDigit(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        t: Float,
        digit: Int,
        litColor: Int,
        ghostColor: Int
    ) {
        val mask = if (digit in 0..9) SEG_MASKS[digit] else 0
        val halfH = h * 0.5f
        val gap = t * 0.16f

        fun drawH(segBit: Int, left: Float, top: Float, right: Float) {
            segPaint.color = if ((mask and segBit) != 0) litColor else ghostColor
            val midY = top + t * 0.5f
            val tip = t * 0.45f
            segPath.reset()
            segPath.moveTo(left + tip, top)
            segPath.lineTo(right - tip, top)
            segPath.lineTo(right, midY)
            segPath.lineTo(right - tip, top + t)
            segPath.lineTo(left + tip, top + t)
            segPath.lineTo(left, midY)
            segPath.close()
            canvas.drawPath(segPath, segPaint)
        }

        fun drawV(segBit: Int, left: Float, top: Float, bottom: Float) {
            segPaint.color = if ((mask and segBit) != 0) litColor else ghostColor
            val midX = left + t * 0.5f
            val tip = t * 0.45f
            segPath.reset()
            segPath.moveTo(midX, top)
            segPath.lineTo(left + t, top + tip)
            segPath.lineTo(left + t, bottom - tip)
            segPath.lineTo(midX, bottom)
            segPath.lineTo(left, bottom - tip)
            segPath.lineTo(left, top + tip)
            segPath.close()
            canvas.drawPath(segPath, segPaint)
        }

        // a, b, c, d, e, f, g
        drawH(0x01, x + gap, y, x + w - gap)
        drawV(0x02, x + w - t, y + gap, y + halfH - gap)
        drawV(0x04, x + w - t, y + halfH + gap, y + h - gap)
        drawH(0x08, x + gap, y + h - t, x + w - gap)
        drawV(0x10, x, y + halfH + gap, y + h - gap)
        drawV(0x20, x, y + gap, y + halfH - gap)
        drawH(0x40, x + gap, y + halfH - t * 0.5f, x + w - gap)
    }

    private fun drawOptitron(canvas: Canvas, w: Float, h: Float) {
        val outerR = dpPx(14f)
        rect.set(0f, 0f, w, h)
        fillPaint.shader = null
        fillPaint.color = 0xFF06080C.toInt()
        canvas.drawRoundRect(rect, outerR, outerR, fillPaint)

        // Subtle glowing accent wash across instrument floor
        if (kotlin.math.abs(cachedGlareHeight - h) > 0.5f) {
            cachedGlareHeight = h
            fillPaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    UiTheme.blendColor(0xFF06080C.toInt(), palette.accent, 0.22f),
                    0xFF06080C.toInt(),
                    0xFF0A0E16.toInt()
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, outerR, outerR, fillPaint)
            fillPaint.shader = null
        }

        strokePaint.color = UiTheme.blendColor(0xFF232B3A.toInt(), palette.accent, 0.32f)
        strokePaint.strokeWidth = dpPx(1.3f)
        rect.inset(dpPx(0.75f), dpPx(0.75f))
        canvas.drawRoundRect(rect, outerR, outerR, strokePaint)

        // Fine precision dial tick marks along top edge
        strokePaint.strokeWidth = dpPx(1f)
        val tickCount = 24
        val startX = dpPx(18f)
        val endX = w - dpPx(18f)
        val step = (endX - startX) / tickCount
        for (i in 0..tickCount) {
            val tx = startX + i * step
            val major = (i % 6 == 0)
            strokePaint.color = if (major) palette.accent else 0xFF2B3445.toInt()
            canvas.drawLine(tx, dpPx(10f), tx, dpPx(if (major) 19f else 15f), strokePaint)
        }

        // Crisp glowing odometer numerals + muted tenths
        val safeTenths = (displayKm * 10.0).roundToLong().coerceIn(0L, 9_999_999L)
        val intPart = safeTenths / 10L
        val decPart = (safeTenths % 10L).toInt()
        val formattedInt = formatGroupedKm(intPart)

        leftTextPaint.color = 0xFF7F8A9E.toInt()
        leftTextPaint.textSize = spPx(10f)
        leftTextPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        leftTextPaint.letterSpacing = 0.14f
        canvas.drawText("ODO", dpPx(18f), dpPx(38f), leftTextPaint)

        textPaint.color = 0xFFFFFFFF.toInt()
        textPaint.textSize = spPx(40f)
        textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textPaint.letterSpacing = 0.03f
        val mainW = textPaint.measureText(formattedInt)

        leftTextPaint.color = 0xFFAAB4C6.toInt()
        leftTextPaint.textSize = spPx(22f)
        leftTextPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        leftTextPaint.letterSpacing = 0f
        val decStr = ".$decPart"
        val decW = leftTextPaint.measureText(decStr)

        val unitStr = " km"
        leftTextPaint.textSize = spPx(13f)
        val unitW = leftTextPaint.measureText(unitStr)

        val totalTextW = mainW + decW + unitW
        val baseLeft = (w - totalTextW) * 0.5f
        val baselineY = h * 0.62f

        val saveAlign = textPaint.textAlign
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(formattedInt, baseLeft, baselineY, textPaint)
        textPaint.textAlign = saveAlign

        leftTextPaint.textSize = spPx(22f)
        leftTextPaint.color = UiTheme.brightenColor(palette.accent, 0.25f)
        canvas.drawText(decStr, baseLeft + mainW + dpPx(2f), baselineY, leftTextPaint)

        leftTextPaint.textSize = spPx(13f)
        leftTextPaint.color = 0xFF8C96A8.toInt()
        canvas.drawText(unitStr, baseLeft + mainW + decW + dpPx(3f), baselineY, leftTextPaint)

        // Glowing hairline under numeral
        strokePaint.color = UiTheme.blendColor(0xFF1A2230.toInt(), palette.accent, 0.55f)
        strokePaint.strokeWidth = dpPx(1.2f)
        canvas.drawLine(dpPx(18f), h - dpPx(30f), w - dpPx(18f), h - dpPx(30f), strokePaint)

        drawBottomTelemetryStrip(canvas, w, h, 0xFF8C96A8.toInt(), UiTheme.brightenColor(palette.accent, 0.2f))
    }

    private fun drawCockpit(canvas: Canvas, w: Float, h: Float) {
        val outerR = dpPx(14f)
        rect.set(0f, 0f, w, h)
        fillPaint.shader = null
        fillPaint.color = palette.odoPanelBg
        canvas.drawRoundRect(rect, outerR, outerR, fillPaint)

        strokePaint.color = palette.odoPanelBorder
        strokePaint.strokeWidth = dpPx(1.2f)
        rect.inset(dpPx(0.6f), dpPx(0.6f))
        canvas.drawRoundRect(rect, outerR, outerR, strokePaint)

        // Clean top row: subtle accent bar + ODO label
        fillPaint.color = palette.accent
        wheelRect.set(dpPx(18f), dpPx(18f), dpPx(34f), dpPx(21f))
        canvas.drawRoundRect(wheelRect, dpPx(2f), dpPx(2f), fillPaint)

        leftTextPaint.color = palette.odoPanelSubtext
        leftTextPaint.textSize = spPx(10.5f)
        leftTextPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        leftTextPaint.letterSpacing = 0.16f
        canvas.drawText("ΟΔΟΜΕΤΡΟ", dpPx(42f), dpPx(23f), leftTextPaint)

        val safeKm = displayKm.roundToLong().coerceIn(0L, 999_999L)
        val numStr = formatGroupedKm(safeKm)

        leftTextPaint.color = palette.odoPanelText
        leftTextPaint.textSize = spPx(42f)
        leftTextPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        leftTextPaint.letterSpacing = -0.02f
        val numW = leftTextPaint.measureText(numStr)
        val baselineY = h * 0.64f
        canvas.drawText(numStr, dpPx(18f), baselineY, leftTextPaint)

        leftTextPaint.color = palette.odoPanelSubtext
        leftTextPaint.textSize = spPx(15f)
        leftTextPaint.typeface = Typeface.DEFAULT_BOLD
        leftTextPaint.letterSpacing = 0.04f
        canvas.drawText("km", dpPx(24f) + numW, baselineY, leftTextPaint)

        // Subtle progress bar hairline accent
        val lineY = h - dpPx(31f)
        fillPaint.color = 0xFF1E2532.toInt()
        wheelRect.set(dpPx(18f), lineY, w - dpPx(18f), lineY + dpPx(2f))
        canvas.drawRoundRect(wheelRect, dpPx(1f), dpPx(1f), fillPaint)
        fillPaint.color = palette.accent
        val activeW = if (gpsActive) (w - dpPx(36f)) else dpPx(44f)
        wheelRect.set(dpPx(18f), lineY, dpPx(18f) + activeW, lineY + dpPx(2f))
        canvas.drawRoundRect(wheelRect, dpPx(1f), dpPx(1f), fillPaint)

        drawBottomTelemetryStrip(canvas, w, h, palette.odoPanelSubtext, 0xFF4ADE80.toInt())
    }

    private fun drawBottomTelemetryStrip(
        canvas: Canvas,
        w: Float,
        h: Float,
        labelColor: Int,
        activeColor: Int
    ) {
        val baseY = h - dpPx(11f)
        leftTextPaint.textSize = spPx(10.5f)
        leftTextPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        leftTextPaint.letterSpacing = 0.06f

        if (gpsActive) {
            fillPaint.color = activeColor
            canvas.drawCircle(dpPx(19f), baseY - dpPx(3.5f), dpPx(3.2f), fillPaint)
            leftTextPaint.color = activeColor
            canvas.drawText("GPS LIVE", dpPx(27f), baseY, leftTextPaint)
        } else {
            leftTextPaint.color = labelColor
            canvas.drawText("STANDBY", dpPx(16f), baseY, leftTextPaint)
        }

        val tripStr = if (tripKm >= 0.05 || gpsActive) {
            "TRIP  +${MaintenanceEvaluator.formatTripKmOneDecimal(tripKm)}"
        } else {
            "TRIP  —"
        }
        rightTextPaint.color = if (gpsActive) activeColor else labelColor
        rightTextPaint.textSize = spPx(10.5f)
        rightTextPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        rightTextPaint.letterSpacing = 0.04f
        canvas.drawText(tripStr, w - dpPx(16f), baseY, rightTextPaint)
    }

    private fun formatGroupedKm(km: Long): String {
        val s = km.toString()
        val sb = StringBuilder(s.length + 2)
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) {
                sb.append(' ')
            }
            sb.append(s[i])
        }
        return sb.toString()
    }

    private fun dpPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    private fun spPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)

    companion object {
        private val SEG_MASKS = intArrayOf(
            0x3F, // 0
            0x06, // 1
            0x5B, // 2
            0x4F, // 3
            0x66, // 4
            0x6D, // 5
            0x7D, // 6
            0x07, // 7
            0x7F, // 8
            0x6F  // 9
        )
    }
}
