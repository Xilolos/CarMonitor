package gr.corolla.app

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.TextView

object AppMotion {

    val FAST_OUT_SLOW_IN = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    val DECELERATE_EMPHASIZED = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
    val ACCELERATE_EXIT = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)

    fun animationsEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        } catch (_: Throwable) {
            true
        }
    }

    fun tickHaptic(view: View) {
        try {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } catch (_: Throwable) {
        }
    }

    fun confirmHaptic(view: View) {
        try {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            view.performHapticFeedback(code)
        } catch (_: Throwable) {
        }
    }

    fun animateTabEntrance(view: View, direction: Int) {
        view.animate().cancel()
        if (!animationsEnabled(view.context)) {
            view.translationX = 0f
            view.alpha = 1f
            return
        }
        val offsetPx = UiTheme.dp(view.context, 28).toFloat() * (if (direction >= 0) 1f else -1f)
        view.translationX = offsetPx
        view.alpha = 0f
        view.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(210L)
            .setInterpolator(DECELERATE_EMPHASIZED)
            .start()
    }

    fun animateScreenTransition(enteringView: View, enteringHeader: View, forward: Boolean) {
        enteringView.animate().cancel()
        enteringHeader.animate().cancel()
        if (!animationsEnabled(enteringView.context)) {
            enteringView.translationX = 0f
            enteringView.alpha = 1f
            enteringHeader.translationX = 0f
            enteringHeader.alpha = 1f
            return
        }
        val offsetPx = UiTheme.dp(enteringView.context, 36).toFloat() * (if (forward) 1f else -1f)
        enteringView.translationX = offsetPx
        enteringView.alpha = 0f
        enteringView.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(DECELERATE_EMPHASIZED)
            .start()

        enteringHeader.translationX = offsetPx * 0.4f
        enteringHeader.alpha = 0f
        enteringHeader.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(200L)
            .setInterpolator(DECELERATE_EMPHASIZED)
            .start()
    }

    fun animateValueText(
        tv: TextView,
        targetValue: Float,
        tagKey: Int,
        formatter: (Float) -> String
    ) {
        val prevAnimator = tv.getTag(TAG_ANIM_KEY) as? ValueAnimator
        prevAnimator?.cancel()
        val startValue = (tv.getTag(tagKey) as? Float) ?: targetValue
        tv.setTag(tagKey, targetValue)

        if (!animationsEnabled(tv.context) ||
            !tv.isAttachedToWindow ||
            kotlin.math.abs(targetValue - startValue) < 0.01f
        ) {
            tv.text = formatter(targetValue)
            return
        }

        val animator = ValueAnimator.ofFloat(startValue, targetValue).apply {
            duration = 260L
            interpolator = FAST_OUT_SLOW_IN
            addUpdateListener { va ->
                tv.text = formatter(va.animatedValue as Float)
            }
        }
        tv.setTag(TAG_ANIM_KEY, animator)
        animator.start()
    }

    fun animateOdometerStyleChange(odometerView: OdometerView, applyStyle: () -> Unit) {
        odometerView.animate().cancel()
        if (!animationsEnabled(odometerView.context) || !odometerView.isAttachedToWindow) {
            applyStyle()
            return
        }
        odometerView.animate()
            .scaleX(0.97f)
            .scaleY(0.97f)
            .alpha(0.55f)
            .setDuration(90L)
            .setInterpolator(ACCELERATE_EXIT)
            .withEndAction {
                applyStyle()
                odometerView.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(180L)
                    .setInterpolator(DECELERATE_EMPHASIZED)
                    .start()
            }
            .start()
    }

    fun animateIconPop(view: View) {
        if (!animationsEnabled(view.context)) return
        view.animate().cancel()
        view.scaleX = 0.86f
        view.scaleY = 0.86f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200L)
            .setInterpolator(DECELERATE_EMPHASIZED)
            .start()
    }

    private const val TAG_ANIM_KEY = 0x7F0A0099
}
