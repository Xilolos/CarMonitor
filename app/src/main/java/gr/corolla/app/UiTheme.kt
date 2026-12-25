package gr.corolla.app

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

data class ThemePalette(
    val isDark: Boolean,
    val bg: Int,
    val cardBg: Int,
    val cardBorder: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int,
    val accentText: Int,
    val accentSoftBg: Int,
    val headerBg: Int,
    val headerText: Int,
    val headerSubtext: Int,
    val odoPanelBg: Int,
    val odoPanelBorder: Int,
    val odoPanelText: Int,
    val odoPanelSubtext: Int,
    val navBarBg: Int,
    val navSelectedText: Int,
    val secondaryBtnBg: Int,
    val secondaryBtnText: Int,
    val dangerBg: Int,
    val okColor: Int,
    val okSoftBg: Int,
    val soonColor: Int,
    val soonSoftBg: Int,
    val overdueColor: Int,
    val overdueSoftBg: Int,
    val unknownColor: Int,
    val unknownSoftBg: Int
)

object UiTheme {

    fun palette(context: Context): ThemePalette {
        val appearance = try {
            PrefsRepository(context).getAppAppearance()
        } catch (_: Exception) {
            AppAppearance()
        }
        return palette(context, appearance)
    }

    fun palette(context: Context, appearance: AppAppearance): ThemePalette {
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val systemIsDark = nightMask == Configuration.UI_MODE_NIGHT_YES
        return resolvePalette(systemIsDark, appearance)
    }

    fun resolvePalette(systemIsDark: Boolean, appearance: AppAppearance): ThemePalette {
        val isDark = when (appearance.themeMode) {
            ThemeModePref.SYSTEM -> systemIsDark
            ThemeModePref.LIGHT -> false
            ThemeModePref.DARK -> true
        }
        val accent = parseHexColor(appearance.customAccentHex) ?: appearance.accentPreset.colorInt
        val accentText = contrastTextColor(accent)

        return if (isDark) {
            val bg: Int
            val cardBg: Int
            val cardBorder: Int
            val textPrimary: Int
            val textSecondary: Int
            val headerBg: Int
            val odoPanelBg: Int
            val odoPanelBorder: Int
            val navBarBg: Int
            val secondaryBtnBg: Int
            val secondaryBtnText: Int

            when (appearance.surfaceStyle) {
                SurfaceStylePref.CLEAN -> {
                    bg = 0xFF0B0D11.toInt()
                    cardBg = 0xFF14171F.toInt()
                    cardBorder = 0xFF222733.toInt()
                    textPrimary = 0xFFF5F7FA.toInt()
                    textSecondary = 0xFF8D96A5.toInt()
                    headerBg = 0xFF0B0D11.toInt()
                    odoPanelBg = 0xFF080A0E.toInt()
                    odoPanelBorder = 0xFF222836.toInt()
                    navBarBg = 0xFF11141B.toInt()
                    secondaryBtnBg = 0xFF1C212C.toInt()
                    secondaryBtnText = 0xFFE5E9F0.toInt()
                }
                SurfaceStylePref.WARM -> {
                    bg = 0xFF131110.toInt()
                    cardBg = 0xFF1E1B18.toInt()
                    cardBorder = 0xFF302B26.toInt()
                    textPrimary = 0xFFF5F2ED.toInt()
                    textSecondary = 0xFFA39B93.toInt()
                    headerBg = 0xFF131110.toInt()
                    odoPanelBg = 0xFF0E0C0B.toInt()
                    odoPanelBorder = 0xFF332D27.toInt()
                    navBarBg = 0xFF191614.toInt()
                    secondaryBtnBg = 0xFF27231F.toInt()
                    secondaryBtnText = 0xFFEDE8E1.toInt()
                }
                SurfaceStylePref.AMOLED -> {
                    bg = 0xFF000000.toInt()
                    cardBg = 0xFF0F1116.toInt()
                    cardBorder = 0xFF1F242E.toInt()
                    textPrimary = 0xFFFAFAFC.toInt()
                    textSecondary = 0xFF8C96A6.toInt()
                    headerBg = 0xFF000000.toInt()
                    odoPanelBg = 0xFF050608.toInt()
                    odoPanelBorder = 0xFF242A35.toInt()
                    navBarBg = 0xFF08090C.toInt()
                    secondaryBtnBg = 0xFF171B24.toInt()
                    secondaryBtnText = 0xFFECEFF4.toInt()
                }
            }

            ThemePalette(
                isDark = true,
                bg = bg,
                cardBg = cardBg,
                cardBorder = cardBorder,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accent = accent,
                accentText = accentText,
                accentSoftBg = blendColor(bg, accent, 0.18f),
                headerBg = headerBg,
                headerText = textPrimary,
                headerSubtext = textSecondary,
                odoPanelBg = odoPanelBg,
                odoPanelBorder = odoPanelBorder,
                odoPanelText = 0xFFF9FAFB.toInt(),
                odoPanelSubtext = 0xFF848E9F.toInt(),
                navBarBg = navBarBg,
                navSelectedText = textPrimary,
                secondaryBtnBg = secondaryBtnBg,
                secondaryBtnText = secondaryBtnText,
                dangerBg = 0xFFD32F2F.toInt(),
                okColor = 0xFF4ADE80.toInt(),
                okSoftBg = 0xFF122B1D.toInt(),
                soonColor = 0xFFFBBF24.toInt(),
                soonSoftBg = 0xFF332610.toInt(),
                overdueColor = 0xFFFF4D5E.toInt(),
                overdueSoftBg = 0xFF3A151B.toInt(),
                unknownColor = 0xFF94A3B8.toInt(),
                unknownSoftBg = 0xFF1C212B.toInt()
            )
        } else {
            val bg: Int
            val cardBg: Int
            val cardBorder: Int
            val textPrimary: Int
            val textSecondary: Int
            val headerBg: Int
            val odoPanelBg: Int
            val odoPanelBorder: Int
            val navBarBg: Int
            val secondaryBtnBg: Int
            val secondaryBtnText: Int

            when (appearance.surfaceStyle) {
                SurfaceStylePref.CLEAN -> {
                    bg = 0xFFF5F6F8.toInt()
                    cardBg = 0xFFFFFFFF.toInt()
                    cardBorder = 0xFFE6E9EF.toInt()
                    textPrimary = 0xFF14171D.toInt()
                    textSecondary = 0xFF6B7280.toInt()
                    headerBg = 0xFFF5F6F8.toInt()
                    odoPanelBg = 0xFF11141B.toInt()
                    odoPanelBorder = 0xFF232936.toInt()
                    navBarBg = 0xFFFFFFFF.toInt()
                    secondaryBtnBg = 0xFFF0F2F5.toInt()
                    secondaryBtnText = 0xFF1E232D.toInt()
                }
                SurfaceStylePref.WARM -> {
                    bg = 0xFFF6F2EA.toInt()
                    cardBg = 0xFFFFFDF9.toInt()
                    cardBorder = 0xFFE5DDD0.toInt()
                    textPrimary = 0xFF1F1B16.toInt()
                    textSecondary = 0xFF6F665B.toInt()
                    headerBg = 0xFFF6F2EA.toInt()
                    odoPanelBg = 0xFF1A1612.toInt()
                    odoPanelBorder = 0xFF332C24.toInt()
                    navBarBg = 0xFFFFFDF9.toInt()
                    secondaryBtnBg = 0xFFECE6DB.toInt()
                    secondaryBtnText = 0xFF2B251E.toInt()
                }
                SurfaceStylePref.AMOLED -> {
                    bg = 0xFFEEF1F5.toInt()
                    cardBg = 0xFFFFFFFF.toInt()
                    cardBorder = 0xFFD5DCE5.toInt()
                    textPrimary = 0xFF0B0E14.toInt()
                    textSecondary = 0xFF566070.toInt()
                    headerBg = 0xFFEEF1F5.toInt()
                    odoPanelBg = 0xFF090B0F.toInt()
                    odoPanelBorder = 0xFF1E2430.toInt()
                    navBarBg = 0xFFFFFFFF.toInt()
                    secondaryBtnBg = 0xFFE5EAF0.toInt()
                    secondaryBtnText = 0xFF121720.toInt()
                }
            }

            ThemePalette(
                isDark = false,
                bg = bg,
                cardBg = cardBg,
                cardBorder = cardBorder,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accent = accent,
                accentText = accentText,
                accentSoftBg = blendColor(bg, accent, 0.11f),
                headerBg = headerBg,
                headerText = textPrimary,
                headerSubtext = textSecondary,
                odoPanelBg = odoPanelBg,
                odoPanelBorder = odoPanelBorder,
                odoPanelText = 0xFFF9FAFB.toInt(),
                odoPanelSubtext = 0xFF8E98A8.toInt(),
                navBarBg = navBarBg,
                navSelectedText = textPrimary,
                secondaryBtnBg = secondaryBtnBg,
                secondaryBtnText = secondaryBtnText,
                dangerBg = 0xFFC62828.toInt(),
                okColor = 0xFF15803D.toInt(),
                okSoftBg = 0xFFE6F6EC.toInt(),
                soonColor = 0xFFD97706.toInt(),
                soonSoftBg = 0xFFFEF3C7.toInt(),
                overdueColor = 0xFFDC2626.toInt(),
                overdueSoftBg = 0xFFFEECEE.toInt(),
                unknownColor = 0xFF64748B.toInt(),
                unknownSoftBg = 0xFFE9EDF2.toInt()
            )
        }
    }

    fun parseHexColor(raw: String?): Int? {
        val trimmed = raw?.trim()?.removePrefix("#")?.trim() ?: return null
        if (trimmed.length != 6) return null
        if (!trimmed.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val rgb = trimmed.toLong(16).toInt()
        return (0xFF shl 24) or rgb
    }

    fun formatHexColor(color: Int): String =
        "#%06X".format(java.util.Locale.US, color and 0x00FFFFFF)

    fun contrastTextColor(bgColor: Int): Int {
        val r = (bgColor shr 16) and 0xFF
        val g = (bgColor shr 8) and 0xFF
        val b = bgColor and 0xFF
        val perceived = 0.299 * r + 0.587 * g + 0.114 * b
        return if (perceived >= 156.0) 0xFF14171D.toInt() else 0xFFFFFFFF.toInt()
    }

    fun blendColor(baseColor: Int, overlayColor: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (((baseColor shr 16) and 0xFF) * (1f - t) + ((overlayColor shr 16) and 0xFF) * t)
            .toInt().coerceIn(0, 255)
        val g = (((baseColor shr 8) and 0xFF) * (1f - t) + ((overlayColor shr 8) and 0xFF) * t)
            .toInt().coerceIn(0, 255)
        val b = ((baseColor and 0xFF) * (1f - t) + (overlayColor and 0xFF) * t)
            .toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun brightenColor(color: Int, amount: Float): Int =
        blendColor(color, 0xFFFFFFFF.toInt(), amount)

    fun styleSwitch(switchView: Switch, p: ThemePalette) {
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked)
        )
        val checkedTrack = blendColor(p.cardBg, p.accent, if (p.isDark) 0.48f else 0.38f)
        val uncheckedThumb = blendColor(p.textSecondary, p.cardBg, 0.2f)
        switchView.thumbTintList = ColorStateList(states, intArrayOf(p.accent, uncheckedThumb))
        switchView.trackTintList = ColorStateList(states, intArrayOf(checkedTrack, p.cardBorder))
    }

    fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    fun roundedRect(
        context: Context,
        fillColor: Int,
        radiusDp: Int = 14,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 1
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, radiusDp).toFloat()
            setColor(fillColor)
            if (strokeColor != null) {
                setStroke(dp(context, strokeWidthDp), strokeColor)
            }
        }
    }

    fun rippleBg(
        context: Context,
        fillColor: Int,
        radiusDp: Int = 10,
        strokeColor: Int? = null
    ): RippleDrawable {
        val content = roundedRect(context, fillColor, radiusDp, strokeColor)
        val rippleColor = ColorStateList.valueOf(0x33888888)
        return RippleDrawable(rippleColor, content, null)
    }

    fun createCard(context: Context, p: ThemePalette): LinearLayout {
        val pad = dp(context, 16)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect(context, p.cardBg, 16, p.cardBorder, 1)
            setPadding(pad, pad, pad, pad)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(context, 12)
            layoutParams = lp
        }
    }

    fun sectionEyebrow(context: Context, p: ThemePalette, title: String): TextView {
        return TextView(context).apply {
            text = title
            setTextColor(p.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(dp(context, 4), dp(context, 4), 0, dp(context, 6))
        }
    }

    fun createSegmentedControl(
        context: Context,
        p: ThemePalette,
        labels: List<String>,
        initialIndex: Int,
        onSelected: (Int) -> Unit
    ): Pair<FrameLayout, (Int) -> Unit> {
        val count = labels.size.coerceAtLeast(1)
        val pad = dp(context, 3)
        val track = FrameLayout(context).apply {
            background = roundedRect(context, p.secondaryBtnBg, 12, p.cardBorder, 1)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 12)
            }
        }

        val pill = View(context).apply {
            background = roundedRect(context, p.cardBg, 9, p.cardBorder, 1)
            layoutParams = FrameLayout.LayoutParams(0, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        var selectedIdx = initialIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
        val items = ArrayList<TextView>(count)

        fun movePill(activeIdx: Int, animate: Boolean) {
            val innerW = track.width - track.paddingLeft - track.paddingRight
            if (innerW <= 0) return
            val segW = innerW.toFloat() / count.toFloat()
            val lp = pill.layoutParams as FrameLayout.LayoutParams
            val targetW = segW.toInt().coerceAtLeast(1)
            if (lp.width != targetW) {
                lp.width = targetW
                pill.layoutParams = lp
            }
            val targetX = activeIdx * segW
            pill.animate().cancel()
            if (animate && AppMotion.animationsEnabled(context) && track.isLaidOut) {
                pill.animate()
                    .translationX(targetX)
                    .setDuration(200L)
                    .setInterpolator(AppMotion.FAST_OUT_SLOW_IN)
                    .start()
            } else {
                pill.translationX = targetX
            }
        }

        fun updateSelected(activeIdx: Int, animate: Boolean) {
            selectedIdx = activeIdx.coerceIn(0, (count - 1).coerceAtLeast(0))
            items.forEachIndexed { i, tv ->
                if (i == selectedIdx) {
                    tv.setTextColor(p.textPrimary)
                    tv.typeface = Typeface.DEFAULT_BOLD
                } else {
                    tv.setTextColor(p.textSecondary)
                    tv.typeface = Typeface.DEFAULT
                }
            }
            if (track.width > 0) {
                movePill(selectedIdx, animate)
            } else {
                track.post { movePill(selectedIdx, false) }
            }
        }

        labels.forEachIndexed { idx, label ->
            val tv = TextView(context).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                isClickable = true
                isFocusable = true
                minHeight = dp(context, 36)
                setPadding(dp(context, 6), dp(context, 8), dp(context, 6), dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    if (selectedIdx != idx) {
                        AppMotion.tickHaptic(this)
                        updateSelected(idx, animate = true)
                        onSelected(idx)
                    }
                }
            }
            items.add(tv)
            row.addView(tv)
        }

        track.addView(pill)
        track.addView(row)
        track.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if ((right - left) != (oldRight - oldLeft)) {
                movePill(selectedIdx, animate = false)
            }
        }
        updateSelected(selectedIdx, animate = false)
        return track to { idx: Int -> updateSelected(idx, animate = track.isLaidOut) }
    }

    fun createButton(
        context: Context,
        p: ThemePalette,
        label: String,
        primary: Boolean = false,
        danger: Boolean = false,
        softDanger: Boolean = false
    ): Button {
        val bgColor = when {
            danger -> p.dangerBg
            softDanger -> p.overdueSoftBg
            primary -> p.accent
            else -> p.secondaryBtnBg
        }
        val fgColor = when {
            danger -> 0xFFFFFFFF.toInt()
            softDanger -> p.overdueColor
            primary -> p.accentText
            else -> p.secondaryBtnText
        }
        val strokeColor = when {
            softDanger -> p.overdueColor
            !primary && !danger -> p.cardBorder
            else -> null
        }
        return Button(context).apply {
            text = label
            isAllCaps = false
            setTextColor(fgColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = if (primary || danger || softDanger) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            background = rippleBg(context, bgColor, 12, strokeColor)
            minHeight = dp(context, 44)
            minimumHeight = dp(context, 44)
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 8))
            stateListAnimator = null
        }
    }

    fun createBadge(context: Context, label: String, textColor: Int, bgColor: Int): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedRect(context, bgColor, 20)
            setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4))
        }
    }

    fun statusColors(p: ThemePalette, status: MaintenanceStatus): Pair<Int, Int> {
        return when (status) {
            MaintenanceStatus.OVERDUE -> p.overdueColor to p.overdueSoftBg
            MaintenanceStatus.SOON -> p.soonColor to p.soonSoftBg
            MaintenanceStatus.OK -> p.okColor to p.okSoftBg
            MaintenanceStatus.UNKNOWN -> p.unknownColor to p.unknownSoftBg
        }
    }

    fun dialogBuilder(context: Context, p: ThemePalette): AlertDialog.Builder {
        val style = if (p.isDark) {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        }
        return AlertDialog.Builder(context, style)
    }

    fun horizontalDivider(context: Context, p: ThemePalette): View {
        return View(context).apply {
            setBackgroundColor(p.cardBorder)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 1)
            ).apply {
                topMargin = dp(context, 10)
                bottomMargin = dp(context, 10)
            }
        }
    }

    fun insetDivider(context: Context, p: ThemePalette, startMarginDp: Int = 16): View {
        return View(context).apply {
            setBackgroundColor(p.cardBorder)
            alpha = if (p.isDark) 0.72f else 0.85f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 1)
            ).apply {
                marginStart = dp(context, startMarginDp)
            }
        }
    }

    fun createGroupedSurface(context: Context, p: ThemePalette, bottomMarginDp: Int = 14): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRect(context, p.cardBg, 16, p.cardBorder, 1)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, bottomMarginDp)
            }
        }
    }

    fun statusDot(context: Context, color: Int, sizeDp: Int = 8): View {
        val sz = dp(context, sizeDp)
        return View(context).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(color)
            }
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                marginEnd = dp(context, 12)
            }
        }
    }

    fun sectionHeaderRow(
        context: Context,
        p: ThemePalette,
        title: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ): LinearLayout = sectionHeaderRowAnchored(
        context = context,
        p = p,
        title = title,
        actionLabel = actionLabel,
        onAction = onAction?.let { cb -> { _: View -> cb() } }
    )

    fun sectionHeaderRowAnchored(
        context: Context,
        p: ThemePalette,
        title: String,
        actionLabel: String? = null,
        onAction: ((View) -> Unit)? = null
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 4), dp(context, 6), dp(context, 2), dp(context, 6))
            addView(TextView(context).apply {
                text = title
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (actionLabel != null && onAction != null) {
                addView(TextView(context).apply {
                    text = actionLabel
                    setTextColor(p.accent)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minHeight = dp(context, 40)
                    background = rippleBg(context, android.graphics.Color.TRANSPARENT, 8)
                    setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
                    setOnClickListener { v -> onAction(v) }
                })
            }
        }
    }

    fun createListRow(
        context: Context,
        p: ThemePalette,
        title: String,
        subtitle: String? = null,
        trailingText: String? = null,
        trailingColor: Int? = null,
        statusDotColor: Int? = null,
        showChevron: Boolean = true,
        onClick: (() -> Unit)? = null
    ): LinearLayout = createListRowAnchored(
        context = context,
        p = p,
        title = title,
        subtitle = subtitle,
        trailingText = trailingText,
        trailingColor = trailingColor,
        statusDotColor = statusDotColor,
        showChevron = showChevron,
        onClick = onClick?.let { cb -> { _: View -> cb() } }
    )

    fun createListRowAnchored(
        context: Context,
        p: ThemePalette,
        title: String,
        subtitle: String? = null,
        trailingText: String? = null,
        trailingColor: Int? = null,
        statusDotColor: Int? = null,
        showChevron: Boolean = true,
        onClick: ((View) -> Unit)? = null
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(context, 56)
            setPadding(dp(context, 16), dp(context, 12), dp(context, 14), dp(context, 12))
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                background = rippleBg(context, android.graphics.Color.TRANSPARENT, 0)
                setOnClickListener { v -> onClick(v) }
            }
            if (statusDotColor != null) {
                addView(statusDot(context, statusDotColor, 8))
            }
            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(context, 10)
                }
            }
            textCol.addView(TextView(context).apply {
                text = title
                setTextColor(p.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            if (!subtitle.isNullOrBlank()) {
                textCol.addView(TextView(context).apply {
                    text = subtitle
                    setTextColor(p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dp(context, 2), 0, 0)
                })
            }
            addView(textCol)
            if (!trailingText.isNullOrBlank()) {
                addView(TextView(context).apply {
                    text = trailingText
                    setTextColor(trailingColor ?: p.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (showChevron) marginEnd = dp(context, 6)
                    }
                })
            }
            if (showChevron) {
                addView(TextView(context).apply {
                    text = "›"
                    setTextColor(p.textSecondary)
                    alpha = 0.55f
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    gravity = Gravity.CENTER
                })
            }
        }
    }
}
