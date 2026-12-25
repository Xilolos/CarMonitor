package gr.corolla.app

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

enum class SheetMode {
    CONTAINER_EXPAND,
    BOTTOM_SHEET
}

object AppSheet {

    interface Handle {
        fun dismiss()
        fun isShowing(): Boolean
        fun showError(message: String)
        fun clearError()
    }

    fun show(
        activity: Activity,
        p: ThemePalette,
        title: String,
        subtitle: String? = null,
        mode: SheetMode = SheetMode.BOTTOM_SHEET,
        anchor: View? = null,
        cancelable: Boolean = true,
        onDismiss: (() -> Unit)? = null,
        contentBuilder: (LinearLayout, Handle) -> Unit,
        footerBuilder: ((LinearLayout, Handle) -> Unit)? = null
    ): Handle {
        val noopHandle = object : Handle {
            override fun dismiss() = Unit
            override fun isShowing(): Boolean = false
            override fun showError(message: String) = Unit
            override fun clearError() = Unit
        }
        if (activity.isFinishing || activity.isDestroyed) return noopHandle

        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.setCancelable(cancelable)
        dialog.setCanceledOnTouchOutside(false)

        val root = FrameLayout(activity).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val backdropColor = if (p.isDark) 0x99000000.toInt() else 0x66000000
        val backdrop = View(activity).apply {
            setBackgroundColor(backdropColor)
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(backdrop)

        val dm = activity.resources.displayMetrics
        val screenH = dm.heightPixels
        val cornerPx = UiTheme.dp(activity, if (mode == SheetMode.CONTAINER_EXPAND) 22 else 24).toFloat()

        val cardBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(p.cardBg)
            if (mode == SheetMode.CONTAINER_EXPAND) {
                cornerRadius = cornerPx
                setStroke(UiTheme.dp(activity, 1), p.cardBorder)
            } else {
                cornerRadii = floatArrayOf(cornerPx, cornerPx, cornerPx, cornerPx, 0f, 0f, 0f, 0f)
                setStroke(UiTheme.dp(activity, 1), p.cardBorder)
            }
        }

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            elevation = UiTheme.dp(activity, 14).toFloat()
            clipToOutline = true
            isClickable = true
            isFocusable = true
        }

        val maxCardH = (screenH * if (mode == SheetMode.CONTAINER_EXPAND) 0.86f else 0.90f).toInt()
        val cardLp = if (mode == SheetMode.CONTAINER_EXPAND) {
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                val marginH = UiTheme.dp(activity, 12)
                marginStart = marginH
                marginEnd = marginH
            }
        } else {
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        card.layoutParams = cardLp

        data class SheetTransform(
            val tx: Float,
            val ty: Float,
            val sx: Float,
            val sy: Float,
            val alpha: Float
        )

        var topInset = 0
        var bottomInset = 0
        var imeInset = 0
        var anchorCenterY = -1f
        var anchorCenterX = -1f
        var anchorW = 0
        var anchorH = 0
        var positionedExpandTop = -1

        if (anchor != null && anchor.isAttachedToWindow && anchor.width > 0 && anchor.height > 0) {
            val loc = IntArray(2)
            anchor.getLocationInWindow(loc)
            anchorCenterX = loc[0] + anchor.width * 0.5f
            anchorCenterY = loc[1] + anchor.height * 0.5f
            anchorW = anchor.width
            anchorH = anchor.height
        }

        var isDismissing = false
        var dismissNotified = false

        val errorBanner = TextView(activity).apply {
            setTextColor(p.overdueColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            background = UiTheme.roundedRect(activity, p.overdueSoftBg, 10)
            val pad = UiTheme.dp(activity, 10)
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                val h = UiTheme.dp(activity, 18)
                marginStart = h
                marginEnd = h
                bottomMargin = UiTheme.dp(activity, 6)
            }
        }

        fun computeExpandTop(): Int {
            val measuredH = card.height.takeIf { it > 0 } ?: card.measuredHeight
            val safeTop = topInset + UiTheme.dp(activity, 12)
            val safeBottom = screenH - maxOf(bottomInset, imeInset) - UiTheme.dp(activity, 12)
            val targetTop = if (anchorCenterY > 0f) {
                (anchorCenterY - measuredH * 0.5f).toInt()
            } else {
                ((safeTop + safeBottom) - measuredH) / 2
            }
            return targetTop.coerceIn(safeTop, (safeBottom - measuredH).coerceAtLeast(safeTop))
        }

        fun positionExpandCard(): Boolean {
            if (mode != SheetMode.CONTAINER_EXPAND) return false
            val measuredH = card.height.takeIf { it > 0 } ?: card.measuredHeight
            if (measuredH <= 0) return false
            val clampedTop = computeExpandTop()
            positionedExpandTop = clampedTop
            val lp = card.layoutParams as FrameLayout.LayoutParams
            return if (lp.topMargin != clampedTop) {
                lp.topMargin = clampedTop
                card.layoutParams = lp
                true
            } else {
                false
            }
        }

        fun computeClosedTransform(): SheetTransform {
            val cardW = card.width.takeIf { it > 0 } ?: card.measuredWidth
            val cardH = card.height.takeIf { it > 0 } ?: card.measuredHeight
            return if (mode == SheetMode.CONTAINER_EXPAND && anchorCenterY > 0f && cardW > 0 && cardH > 0) {
                val rootLoc = IntArray(2)
                root.getLocationInWindow(rootLoc)
                val anchorXInRoot = anchorCenterX - rootLoc[0]
                val anchorYInRoot = anchorCenterY - rootLoc[1]
                val topInRoot = if (positionedExpandTop >= 0) positionedExpandTop else card.top
                val cardCenterX = root.width * 0.5f
                val cardCenterY = topInRoot + cardH * 0.5f
                SheetTransform(
                    tx = anchorXInRoot - cardCenterX,
                    ty = anchorYInRoot - cardCenterY,
                    sx = (anchorW.toFloat() / cardW.toFloat()).coerceIn(0.42f, 1f),
                    sy = (anchorH.toFloat() / cardH.toFloat()).coerceIn(0.18f, 1f),
                    alpha = 0f
                )
            } else {
                val slideDist = (cardH.takeIf { it > 0 } ?: UiTheme.dp(activity, 320)).toFloat()
                SheetTransform(
                    tx = 0f,
                    ty = slideDist,
                    sx = 0.96f,
                    sy = 0.96f,
                    alpha = 0.6f
                )
            }
        }

        fun finishDismiss() {
            if (dialog.isShowing) {
                try {
                    dialog.dismiss()
                } catch (_: Throwable) {
                }
            }
            if (!dismissNotified) {
                dismissNotified = true
                onDismiss?.invoke()
            }
        }

        fun performDismiss() {
            if (isDismissing) return
            isDismissing = true
            card.animate().cancel()
            backdrop.animate().cancel()

            if (!AppMotion.animationsEnabled(activity) || !card.isAttachedToWindow) {
                finishDismiss()
                return
            }

            val closeState = computeClosedTransform()
            val closeDuration = 200L
            card.pivotX = (card.width.takeIf { it > 0 } ?: card.measuredWidth) * 0.5f
            card.pivotY = (card.height.takeIf { it > 0 } ?: card.measuredHeight) * 0.5f

            backdrop.animate()
                .alpha(0f)
                .setDuration(closeDuration)
                .setInterpolator(AppMotion.ACCELERATE_EXIT)
                .start()

            card.animate()
                .translationX(closeState.tx)
                .translationY(closeState.ty)
                .scaleX(closeState.sx)
                .scaleY(closeState.sy)
                .alpha(closeState.alpha)
                .setDuration(closeDuration)
                .setInterpolator(AppMotion.ACCELERATE_EXIT)
                .withEndAction { finishDismiss() }
                .start()
        }

        val handle = object : Handle {
            override fun dismiss() = performDismiss()
            override fun isShowing(): Boolean = dialog.isShowing && !isDismissing
            override fun showError(message: String) {
                errorBanner.text = message
                errorBanner.visibility = View.VISIBLE
                AppMotion.tickHaptic(errorBanner)
            }
            override fun clearError() {
                errorBanner.visibility = View.GONE
            }
        }

        if (cancelable) {
            backdrop.setOnClickListener { performDismiss() }
        }
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                if (cancelable) performDismiss()
                true
            } else {
                false
            }
        }

        // Handle pill for BOTTOM_SHEET
        val handleArea = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = if (mode == SheetMode.BOTTOM_SHEET) View.VISIBLE else View.GONE
            setPadding(0, UiTheme.dp(activity, 10), 0, UiTheme.dp(activity, 4))
            addView(View(activity).apply {
                background = UiTheme.roundedRect(activity, UiTheme.blendColor(p.textSecondary, p.cardBg, 0.35f), 2)
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(activity, 38), UiTheme.dp(activity, 4))
            })
        }
        card.addView(handleArea)

        // Header
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = UiTheme.dp(activity, 18)
            val padTop = UiTheme.dp(activity, if (mode == SheetMode.BOTTOM_SHEET) 6 else 16)
            setPadding(padH, padTop, UiTheme.dp(activity, 10), UiTheme.dp(activity, 10))
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiTheme.dp(activity, 8)
            }
        }
        titleCol.addView(TextView(activity).apply {
            text = title
            setTextColor(p.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        if (!subtitle.isNullOrBlank()) {
            titleCol.addView(TextView(activity).apply {
                text = subtitle
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, UiTheme.dp(activity, 2), 0, 0)
            })
        }
        header.addView(titleCol)

        if (cancelable) {
            val closeSize = UiTheme.dp(activity, 40)
            header.addView(TextView(activity).apply {
                text = "✕"
                setTextColor(p.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                contentDescription = "Κλείσιμο"
                isClickable = true
                isFocusable = true
                background = UiTheme.rippleBg(activity, p.secondaryBtnBg, 20)
                layoutParams = LinearLayout.LayoutParams(closeSize, closeSize)
                setOnClickListener { performDismiss() }
            })
        }
        card.addView(header)
        card.addView(errorBanner)

        // Scrollable content body
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padH = UiTheme.dp(activity, 18)
            setPadding(padH, UiTheme.dp(activity, 2), padH, UiTheme.dp(activity, 14))
        }
        val scroll = object : ScrollView(activity) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val reserved = UiTheme.dp(activity, if (footerBuilder != null) 170 else 96)
                val avail = (maxCardH - reserved).coerceAtLeast(UiTheme.dp(activity, 140))
                val hMode = MeasureSpec.getMode(heightMeasureSpec)
                val hSize = MeasureSpec.getSize(heightMeasureSpec)
                val limited = if (hMode == MeasureSpec.UNSPECIFIED) avail else minOf(avail, hSize)
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(limited, MeasureSpec.AT_MOST))
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(body)
        }
        contentBuilder(body, handle)
        card.addView(scroll)

        // Optional sticky footer
        if (footerBuilder != null) {
            card.addView(View(activity).apply {
                setBackgroundColor(p.cardBorder)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    UiTheme.dp(activity, 1)
                )
            })
            val footer = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val padH = UiTheme.dp(activity, 18)
                setPadding(padH, UiTheme.dp(activity, 12), padH, UiTheme.dp(activity, 14))
            }
            footerBuilder(footer, handle)
            card.addView(footer)
        }

        // Swipe-down to dismiss on BOTTOM_SHEET handle + header
        if (mode == SheetMode.BOTTOM_SHEET && cancelable) {
            var downY = 0f
            var dragging = false
            var tracker: VelocityTracker? = null
            val dragListener = View.OnTouchListener { _, ev ->
                if (isDismissing) return@OnTouchListener false
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downY = ev.rawY
                        dragging = false
                        tracker?.recycle()
                        tracker = VelocityTracker.obtain()
                        tracker?.addMovement(ev)
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        tracker?.addMovement(ev)
                        val dy = ev.rawY - downY
                        if (dy > UiTheme.dp(activity, 6)) {
                            dragging = true
                        }
                        if (dragging) {
                            val clamped = dy.coerceAtLeast(0f)
                            card.translationY = clamped
                            val fade = (1f - (clamped / (card.height.coerceAtLeast(1) * 0.9f))).coerceIn(0.15f, 1f)
                            backdrop.alpha = fade
                            true
                        } else {
                            false
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (dragging) {
                            tracker?.addMovement(ev)
                            tracker?.computeCurrentVelocity(1000)
                            val vy = tracker?.yVelocity ?: 0f
                            val threshold = UiTheme.dp(activity, 80).toFloat()
                            if (card.translationY > threshold || vy > 900f) {
                                performDismiss()
                            } else {
                                card.animate()
                                    .translationY(0f)
                                    .setDuration(180L)
                                    .setInterpolator(AppMotion.DECELERATE_EMPHASIZED)
                                    .start()
                                backdrop.animate()
                                    .alpha(1f)
                                    .setDuration(180L)
                                    .start()
                            }
                            tracker?.recycle()
                            tracker = null
                            true
                        } else {
                            tracker?.recycle()
                            tracker = null
                            false
                        }
                    }
                    else -> false
                }
            }
            handleArea.setOnTouchListener(dragListener)
            header.setOnTouchListener(dragListener)
        }

        root.addView(card)
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                topInset = sys.top
                bottomInset = sys.bottom
                imeInset = ime.bottom
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
                imeInset = 0
            }
            if (mode == SheetMode.BOTTOM_SHEET) {
                val botPad = maxOf(bottomInset, imeInset)
                card.setPadding(0, 0, 0, botPad)
            } else {
                positionExpandCard()
            }
            insets
        }

        dialog.setContentView(root)
        dialog.show()

        // Entrance animation once card has been laid out (exact mirror of performDismiss)
        var didStartEnter = false
        card.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (didStartEnter) {
                    card.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
                if (mode == SheetMode.CONTAINER_EXPAND && positionExpandCard()) {
                    // Wait one layout pass so card.top matches the clamped position cleanly
                    return false
                }
                didStartEnter = true
                card.viewTreeObserver.removeOnPreDrawListener(this)

                if (!AppMotion.animationsEnabled(activity)) {
                    backdrop.alpha = 1f
                    card.alpha = 1f
                    card.translationX = 0f
                    card.translationY = 0f
                    card.scaleX = 1f
                    card.scaleY = 1f
                    return true
                }

                val openState = computeClosedTransform()
                val openDuration = 240L
                card.pivotX = (card.width.takeIf { it > 0 } ?: card.measuredWidth) * 0.5f
                card.pivotY = (card.height.takeIf { it > 0 } ?: card.measuredHeight) * 0.5f

                backdrop.alpha = 0f
                backdrop.animate()
                    .alpha(1f)
                    .setDuration(openDuration)
                    .setInterpolator(AppMotion.DECELERATE_EMPHASIZED)
                    .start()

                card.translationX = openState.tx
                card.translationY = openState.ty
                card.scaleX = openState.sx
                card.scaleY = openState.sy
                card.alpha = openState.alpha
                card.animate()
                    .translationX(0f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(openDuration)
                    .setInterpolator(AppMotion.DECELERATE_EMPHASIZED)
                    .start()
                return true
            }
        })

        return handle
    }
}

object AppSnackbar {

    const val HOST_TAG = "carmonitor_snackbar_host"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null

    fun show(
        activity: Activity,
        p: ThemePalette,
        message: String,
        undoLabel: String? = null,
        onUndo: (() -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val host = content.findViewWithTag<FrameLayout>(HOST_TAG) ?: return

        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        host.removeAllViews()

        val barBg = if (p.isDark) 0xFF232834.toInt() else 0xFF1A1F29.toInt()
        val bar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.roundedRect(activity, barBg, 14, if (p.isDark) p.cardBorder else null, 1)
            elevation = UiTheme.dp(activity, 8).toFloat()
            val padH = UiTheme.dp(activity, 16)
            val padV = UiTheme.dp(activity, 12)
            setPadding(padH, padV, UiTheme.dp(activity, 10), padV)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
            addView(TextView(activity).apply {
                text = message
                setTextColor(0xFFF5F7FA.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(activity, 8)
                }
            })
            if (undoLabel != null && onUndo != null) {
                addView(TextView(activity).apply {
                    text = undoLabel
                    setTextColor(UiTheme.brightenColor(p.accent, if (p.isDark) 0.25f else 0.35f))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minHeight = UiTheme.dp(activity, 36)
                    background = UiTheme.rippleBg(activity, Color.TRANSPARENT, 8)
                    setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 6), UiTheme.dp(activity, 10), UiTheme.dp(activity, 6))
                    setOnClickListener {
                        AppMotion.confirmHaptic(this)
                        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
                        onUndo()
                        hideBar(host, parent as View)
                    }
                })
            }
        }

        host.addView(bar)
        if (AppMotion.animationsEnabled(activity)) {
            bar.translationY = UiTheme.dp(activity, 28).toFloat()
            bar.alpha = 0f
            bar.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200L)
                .setInterpolator(AppMotion.DECELERATE_EMPHASIZED)
                .start()
        }

        val runnable = Runnable { hideBar(host, bar) }
        dismissRunnable = runnable
        mainHandler.postDelayed(runnable, 4200L)
    }

    private fun hideBar(host: FrameLayout, bar: View) {
        if (!bar.isAttachedToWindow) return
        if (!AppMotion.animationsEnabled(host.context)) {
            host.removeView(bar)
            return
        }
        bar.animate()
            .translationY(UiTheme.dp(host.context, 24).toFloat())
            .alpha(0f)
            .setDuration(160L)
            .setInterpolator(AppMotion.ACCELERATE_EXIT)
            .withEndAction { host.removeView(bar) }
            .start()
    }
}
