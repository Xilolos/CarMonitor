package gr.corolla.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

class TripChartView(context: Context) : View(context) {

    private var buckets: List<TripChartBucket> = emptyList()
    private var palette: ThemePalette = UiTheme.palette(context)
    private var highlightIdx: Int = -1
    private var emptyMessage: String = "Δεν υπάρχουν διαδρομές σε αυτή την περίοδο"
    private var downX = 0f
    private var downY = 0f
    var onBucketClick: ((Int) -> Unit)? = null

    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF222A38.toInt()
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF171D28.toInt()
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()
    private val greekLocale = Locale("el", "GR")

    fun setData(
        buckets: List<TripChartBucket>,
        palette: ThemePalette,
        highlightIndex: Int = buckets.lastIndex,
        emptyMessage: String = "Δεν υπάρχουν διαδρομές σε αυτή την περίοδο"
    ) {
        this.buckets = buckets
        this.palette = palette
        this.highlightIdx = highlightIndex
        this.emptyMessage = emptyMessage
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredH = dpPx(195f).toInt()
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

        val corner = dpPx(12f)
        val strokeW = dpPx(1f)
        panelPaint.color = palette.odoPanelBg
        borderPaint.color = palette.odoPanelBorder
        borderPaint.strokeWidth = strokeW

        rect.set(strokeW * 0.5f, strokeW * 0.5f, w - strokeW * 0.5f, h - strokeW * 0.5f)
        canvas.drawRoundRect(rect, corner, corner, panelPaint)
        canvas.drawRoundRect(rect, corner, corner, borderPaint)

        if (buckets.isEmpty()) {
            emptyPaint.textSize = spPx(13f)
            emptyPaint.color = palette.odoPanelSubtext
            canvas.drawText(emptyMessage, w * 0.5f, h * 0.5f + spPx(4f), emptyPaint)
            return
        }

        val left = dpPx(14f)
        val right = w - dpPx(14f)
        val top = dpPx(28f)
        val bottom = h - dpPx(30f)
        val chartW = right - left
        val chartH = bottom - top
        if (chartW <= 0f || chartH <= 0f) return

        gridPaint.strokeWidth = dpPx(1f)
        canvas.drawLine(left, bottom, right, bottom, gridPaint)
        canvas.drawLine(left, top + chartH * 0.5f, right, top + chartH * 0.5f, gridPaint)
        canvas.drawLine(left, top, right, top, gridPaint)

        val maxKmRaw = buckets.maxOf { it.distanceKm }
        val dense = buckets.size >= 10
        val slotW = chartW / buckets.size.toFloat()
        val barW = if (dense) minOf(dpPx(22f), slotW * 0.62f) else minOf(dpPx(28f), slotW * 0.54f)
        val barRadius = dpPx(5f)
        val trackRadius = dpPx(6f)
        val minBarH = dpPx(4f)

        valuePaint.textSize = spPx(if (dense) 8.5f else 10.5f)
        valuePaint.color = palette.odoPanelText
        axisPaint.textSize = spPx(if (dense) 9f else 11f)

        if (maxKmRaw <= 0.001) {
            buckets.forEachIndexed { idx, bucket ->
                val cx = left + slotW * (idx + 0.5f)
                val barLeft = cx - barW * 0.5f
                val barRight = cx + barW * 0.5f
                rect.set(barLeft, bottom - minBarH, barRight, bottom)
                canvas.drawRoundRect(rect, dpPx(2f), dpPx(2f), trackPaint)

                val isHighlighted = idx == highlightIdx
                axisPaint.color = if (isHighlighted) palette.odoPanelText else palette.odoPanelSubtext
                axisPaint.typeface = if (isHighlighted) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                canvas.drawText(bucket.label, cx, bottom + dpPx(18f), axisPaint)
            }
            emptyPaint.textSize = spPx(12.5f)
            emptyPaint.color = palette.odoPanelSubtext
            canvas.drawText(
                emptyMessage,
                (left + right) * 0.5f,
                top + chartH * 0.5f,
                emptyPaint
            )
            return
        }

        val maxKm = maxOf(maxKmRaw, 1.0)
        buckets.forEachIndexed { idx, bucket ->
            val cx = left + slotW * (idx + 0.5f)
            val barLeft = cx - barW * 0.5f
            val barRight = cx + barW * 0.5f

            rect.set(barLeft, top, barRight, bottom)
            canvas.drawRoundRect(rect, trackRadius, trackRadius, trackPaint)

            if (bucket.distanceKm > 0.0) {
                val rawH = ((bucket.distanceKm / maxKm) * chartH).toFloat()
                val barH = maxOf(minBarH, rawH)
                val barTop = (bottom - barH).coerceAtLeast(top)
                barPaint.color = if (bucket.distanceKm >= maxKmRaw - 1e-6) {
                    UiTheme.brightenColor(palette.accent, 0.18f)
                } else {
                    palette.accent
                }

                rect.set(barLeft, barTop, barRight, bottom)
                canvas.drawRoundRect(rect, barRadius, barRadius, barPaint)
                if (barH > barRadius * 2f) {
                    canvas.drawRect(barLeft, bottom - barRadius, barRight, bottom, barPaint)
                }

                canvas.drawText(formatCompactKm(bucket.distanceKm), cx, barTop - dpPx(5f), valuePaint)
            }

            val isHighlighted = idx == highlightIdx
            axisPaint.color = if (isHighlighted) palette.odoPanelText else palette.odoPanelSubtext
            axisPaint.typeface = if (isHighlighted) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(bucket.label, cx, bottom + dpPx(18f), axisPaint)
        }
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onBucketClick == null || buckets.isEmpty()) {
            return super.onTouchEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                val slop = dpPx(14f)
                if (abs(event.x - downX) <= slop && abs(event.y - downY) <= slop) {
                    val left = dpPx(14f)
                    val right = width.toFloat() - dpPx(14f)
                    val chartW = right - left
                    if (chartW > 0f && event.x in left..right) {
                        val slotW = chartW / buckets.size.toFloat()
                        val idx = ((event.x - left) / slotW).toInt().coerceIn(0, buckets.lastIndex)
                        performClick()
                        onBucketClick?.invoke(idx)
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun formatCompactKm(km: Double): String {
        return if (km >= 10.0) {
            km.roundToLong().toString()
        } else {
            val fmt = NumberFormat.getNumberInstance(greekLocale).apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 1
            }
            fmt.format(km)
        }
    }

    private fun dpPx(dp: Float): Float {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
    }

    private fun spPx(sp: Float): Float {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
    }
}
