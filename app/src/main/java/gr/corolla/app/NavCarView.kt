package gr.corolla.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class NavCarView(context: Context) : View(context) {

    private class SmokePuff(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var radius: Float,
        var maxRadius: Float,
        var life: Float,
        var maxLife: Float,
        val isDark: Boolean
    )

    private var palette: ThemePalette = UiTheme.palette(context)
    private var tabCount: Int = 4
    private var targetTab: Int = 0
    private var tripDirection: Int = 0 // +1 = going right, -1 = reversing left, 0 = stopped
    private var leftPadPx: Float = 0f
    private var rightPadPx: Float = 0f

    // Physics state (px, px/sec, degrees, ratios)
    private var carX: Float = 0f
    private var targetX: Float = 0f
    private var vx: Float = 0f
    private var ax: Float = 0f
    private var wheelAngleRad: Float = 0f
    private var pitchDeg: Float = 0f
    private var pitchVel: Float = 0f
    private var squashX: Float = 1f
    private var squashY: Float = 1f
    private var bodyBounceY: Float = 0f
    private var bounceVelY: Float = 0f
    private var rumblePhase: Float = 0f
    private var reverseGlow: Float = 0f
    private var brakeGlow: Float = 0f
    private var headlightGlow: Float = 0f
    private var honkTimer: Float = 0f

    private var initializedPos: Boolean = false
    private var isAnimating: Boolean = false
    private var lastFrameNanos: Long = 0L
    private var smokeSpawnAccum: Float = 0f
    private val puffs = ArrayList<SmokePuff>(18)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val bodyPath = Path()
    private val windowPath = Path()
    private val beamPath = Path()
    private val rectF = RectF()

    private val frameRunnable = object : Runnable {
        override fun run() {
            stepPhysics()
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = true
        isFocusable = false
    }

    fun setPalette(p: ThemePalette) {
        palette = p
        invalidate()
    }

    fun setTabCount(count: Int) {
        tabCount = count.coerceAtLeast(1)
        if (initializedPos) {
            targetX = computeTabCenterX(targetTab)
            invalidate()
        }
    }

    fun setHorizontalPadding(leftPx: Int, rightPx: Int = leftPx) {
        leftPadPx = leftPx.toFloat().coerceAtLeast(0f)
        rightPadPx = rightPx.toFloat().coerceAtLeast(0f)
        if (initializedPos) {
            targetX = computeTabCenterX(targetTab)
            if (!isAnimating) carX = targetX
            invalidate()
        }
    }

    fun driveToTab(index: Int, animate: Boolean) {
        val clamped = index.coerceIn(0, tabCount - 1)
        val prevTab = targetTab
        val changed = clamped != prevTab
        targetTab = clamped

        if (width <= 0) {
            post { driveToTab(clamped, animate) }
            return
        }

        val newTargetX = computeTabCenterX(clamped)
        targetX = newTargetX

        if (!initializedPos || !animate || !AppMotion.animationsEnabled(context)) {
            initializedPos = true
            tripDirection = 0
            carX = newTargetX
            vx = 0f
            ax = 0f
            pitchDeg = 0f
            pitchVel = 0f
            squashX = 1f
            squashY = 1f
            bodyBounceY = 0f
            bounceVelY = 0f
            reverseGlow = 0f
            brakeGlow = 0f
            headlightGlow = 0f
            puffs.clear()
            stopLoop()
            invalidate()
            return
        }

        initializedPos = true
        val dx = targetX - carX
        if (changed && abs(dx) > dp(2f)) {
            // Cartoony launch impulse: wheelie back when accelerating forward, nose dip when reversing
            val forward = clamped > prevTab
            tripDirection = if (forward) 1 else -1
            if (forward) {
                reverseGlow = 0f
            } else {
                headlightGlow = 0f
            }
            pitchVel += if (forward) -165f else 145f
            squashX = 0.88f
            squashY = 1.13f
            bounceVelY = -dp(55f)
            spawnLaunchBurst(forward)
            startLoop()
        } else if (abs(dx) > dp(0.5f)) {
            startLoop()
        }
    }

    private fun honkBounce() {
        AppMotion.tickHaptic(this)
        if (!AppMotion.animationsEnabled(context)) return
        bounceVelY = -dp(135f)
        pitchVel += -120f
        squashX = 1.12f
        squashY = 0.86f
        honkTimer = 0.45f
        spawnPuff(carX - dp(21f), roadY() - dp(4.5f), -dp(35f), -dp(18f), dp(2.2f), dp(5.5f), 0.42f, isDark = false)
        startLoop()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val hitHalfW = dp(30f)
            if (abs(event.x - carX) <= hitHalfW) {
                honkBounce()
                return true
            }
        }
        return false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = dp(34f).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            targetX = computeTabCenterX(targetTab)
            if (!initializedPos || !isAnimating) {
                initializedPos = true
                carX = targetX
            }
        }
    }

    override fun onDetachedFromWindow() {
        stopLoop()
        super.onDetachedFromWindow()
    }

    private fun computeTabCenterX(index: Int): Float {
        val innerW = (width - leftPadPx - rightPadPx).coerceAtLeast(1f)
        val tabW = innerW / tabCount.toFloat()
        return leftPadPx + index * tabW + tabW * 0.5f
    }

    private fun roadY(): Float = height - dp(1f)

    private fun startLoop() {
        if (!isAnimating) {
            isAnimating = true
            lastFrameNanos = System.nanoTime()
            removeCallbacks(frameRunnable)
            postOnAnimation(frameRunnable)
        }
    }

    private fun stopLoop() {
        isAnimating = false
        removeCallbacks(frameRunnable)
    }

    private fun stepPhysics() {
        if (!isAnimating) return
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
        lastFrameNanos = now

        val prevVx = vx
        val disp = targetX - carX
        // Underdamped spring-damper for playful overshoot & settle
        val stiffness = 210f
        val damping = 17.2f
        ax = disp * stiffness - vx * damping
        vx += ax * dt
        val stepDx = vx * dt
        carX += stepDx

        // Spin wheels accurately based on traveled distance
        val wheelR = dp(4.3f).coerceAtLeast(1f)
        wheelAngleRad += stepDx / wheelR

        // Road rumble scales with speed
        val speed = abs(vx)
        val speedNorm = (speed / dp(560f)).coerceIn(0f, 1.35f)
        if (speed > dp(12f)) {
            rumblePhase += abs(stepDx) * 0.28f
        }

        // Body pitch reacts to horizontal acceleration (wheelie on gas, nose-dive on brake)
        val targetPitch = (-ax / dp(5200f) * 8.5f).coerceIn(-9.5f, 9.5f)
        val pitchSpring = (targetPitch - pitchDeg) * 190f - pitchVel * 14f
        pitchVel += pitchSpring * dt
        pitchDeg += pitchVel * dt

        // Vertical bouncy suspension / hop
        val bounceSpring = -bodyBounceY * 260f - bounceVelY * 13f
        bounceVelY += bounceSpring * dt
        bodyBounceY += bounceVelY * dt

        // Volume-preserving squash & stretch
        val targetSquashX = 1f + speedNorm * 0.12f
        val targetSquashY = 1f - speedNorm * 0.08f
        val lerpS = (14f * dt).coerceIn(0f, 1f)
        squashX += (targetSquashX - squashX) * lerpS
        squashY += (targetSquashY - squashY) * lerpS

        // Lights: WHITE reverse lights ONLY when navigating to a tab to the left!
        val isReversing = tripDirection < 0 && (abs(disp) > dp(6f) || vx < -dp(18f))
        val isBraking = (vx * ax < -dp(280f) * dp(10f)) && speed > dp(45f)
        val isDrivingForward = tripDirection > 0 && (abs(disp) > dp(6f) || vx > dp(24f))

        val revTarget = if (isReversing) 1f else 0f
        val brkTarget = if (isBraking) 1f else 0f
        val hlTarget = if (isDrivingForward) 1f else 0f
        val lightRate = (14f * dt).coerceIn(0f, 1f)
        reverseGlow += (revTarget - reverseGlow) * lightRate
        brakeGlow += (brkTarget - brakeGlow) * lightRate
        headlightGlow += (hlTarget - headlightGlow) * lightRate

        if (honkTimer > 0f) {
            honkTimer = (honkTimer - dt).coerceAtLeast(0f)
        }

        // Emit cartoon exhaust puffs while moving fast or braking hard
        smokeSpawnAccum += dt
        if (speed > dp(65f) && smokeSpawnAccum >= 0.055f) {
            smokeSpawnAccum = 0f
            val tailX = carX - dp(21f)
            val tailY = roadY() - dp(4.5f)
            val driftVx = if (vx > 0f) -dp(36f) else dp(22f)
            spawnPuff(
                x = tailX,
                y = tailY,
                vx = driftVx + ((Math.random().toFloat() - 0.5f) * dp(14f)),
                vy = -dp(16f + Math.random().toFloat() * 14f),
                r = dp(2.0f),
                maxR = dp(4.6f + Math.random().toFloat() * 2.4f),
                maxLife = 0.42f,
                isDark = false
            )
        }

        // Hard brake skid puff at front wheel
        if (isBraking && abs(prevVx - vx) > dp(22f) && smokeSpawnAccum >= 0.045f) {
            smokeSpawnAccum = 0f
            val wheelX = if (vx > 0f) carX + dp(12f) else carX - dp(12f)
            spawnPuff(wheelX, roadY() - dp(1.5f), -vx * 0.08f, -dp(18f), dp(1.8f), dp(4.8f), 0.35f, isDark = true)
        }

        // Step smoke puffs
        val iter = puffs.iterator()
        while (iter.hasNext()) {
            val puff = iter.next()
            puff.life += dt
            if (puff.life >= puff.maxLife) {
                iter.remove()
            } else {
                val frac = puff.life / puff.maxLife
                puff.x += puff.vx * dt
                puff.y += puff.vy * dt
                puff.vx *= 0.94f
                puff.radius = puff.radius + (puff.maxRadius - puff.radius) * (5f * dt).coerceIn(0f, 1f)
                if (frac > 0.7f) puff.vy -= dp(6f) * dt
            }
        }

        invalidate()

        val settled = abs(targetX - carX) < 0.45f &&
            abs(vx) < 2.2f &&
            abs(pitchDeg) < 0.15f &&
            abs(pitchVel) < 1f &&
            abs(bodyBounceY) < 0.25f &&
            abs(bounceVelY) < 2f &&
            abs(squashY - 1f) < 0.008f &&
            reverseGlow < 0.02f &&
            brakeGlow < 0.02f &&
            headlightGlow < 0.02f &&
            honkTimer <= 0f &&
            puffs.isEmpty()

        if (settled) {
            tripDirection = 0
            carX = targetX
            vx = 0f
            ax = 0f
            pitchDeg = 0f
            squashX = 1f
            squashY = 1f
            bodyBounceY = 0f
            reverseGlow = 0f
            brakeGlow = 0f
            headlightGlow = 0f
            stopLoop()
            invalidate()
        } else {
            postOnAnimation(frameRunnable)
        }
    }

    private fun spawnLaunchBurst(forward: Boolean) {
        val baseX = carX - dp(21f)
        val baseY = roadY() - dp(4.5f)
        val dir = if (forward) -1f else 1f
        for (i in 0 until 3) {
            spawnPuff(
                x = baseX + dir * i * dp(2.2f),
                y = baseY - i * dp(0.8f),
                vx = dir * dp(28f + i * 16f),
                vy = -dp(12f + i * 10f),
                r = dp(2.0f + i * 0.4f),
                maxR = dp(5.2f + i * 1.3f),
                maxLife = 0.46f + i * 0.06f,
                isDark = false
            )
        }
    }

    private fun spawnPuff(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        r: Float,
        maxR: Float,
        maxLife: Float,
        isDark: Boolean
    ) {
        if (puffs.size >= 16) puffs.removeAt(0)
        puffs.add(SmokePuff(x, y, vx, vy, r, maxR, 0f, maxLife, isDark))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val road = roadY()

        // 1. Subtle road hairline (blends cleanly with bottom bar border)
        strokePaint.color = palette.cardBorder
        strokePaint.strokeWidth = dp(1f)
        canvas.drawLine(0f, road, w, road, strokePaint)

        // 2. Smoke / dust puffs behind the car
        for (puff in puffs) {
            val frac = (puff.life / puff.maxLife).coerceIn(0f, 1f)
            val alpha = ((1f - frac) * 180f).toInt().coerceIn(0, 180)
            val base = if (puff.isDark) {
                if (palette.isDark) 0xFF94A3B8.toInt() else 0xFF64748B.toInt()
            } else {
                if (palette.isDark) 0xFFDCE3EE.toInt() else 0xFFB6C0CF.toInt()
            }
            fillPaint.shader = null
            fillPaint.color = (alpha shl 24) or (base and 0x00FFFFFF)
            canvas.drawCircle(puff.x, puff.y, puff.radius, fillPaint)
        }

        val cx = carX
        val wheelR = dp(4.3f)
        val wheelY = road - wheelR - dp(0.2f)
        val rearWheelX = cx - dp(12.5f)
        val frontWheelX = cx + dp(12.5f)

        // 3. Soft contact shadow on the road under the car
        val shadowAlpha = (if (palette.isDark) 0x77 else 0x33)
        fillPaint.shader = null
        fillPaint.color = (shadowAlpha shl 24) or 0x000000
        val shadowShrink = (1f - (abs(bodyBounceY) / dp(28f))).coerceIn(0.6f, 1f)
        rectF.set(cx - dp(21f) * shadowShrink, road - dp(2.2f), cx + dp(21f) * shadowShrink, road + dp(0.5f))
        canvas.drawOval(rectF, fillPaint)

        // 4. Headlight glow cone (right/front) when driving forward
        if (headlightGlow > 0.03f) {
            val hlX = cx + dp(20f)
            val hlY = road - dp(8.5f) + bodyBounceY
            val beamLen = dp(24f) * (0.65f + 0.35f * headlightGlow)
            beamPath.reset()
            beamPath.moveTo(hlX, hlY - dp(1.8f))
            beamPath.lineTo(hlX + beamLen, hlY - dp(7.5f))
            beamPath.lineTo(hlX + beamLen, hlY + dp(5.5f))
            beamPath.lineTo(hlX, hlY + dp(1.8f))
            beamPath.close()
            val a = (headlightGlow * if (palette.isDark) 135f else 90f).toInt().coerceIn(0, 145)
            fillPaint.shader = LinearGradient(
                hlX, hlY, hlX + beamLen, hlY,
                (a shl 24) or 0xFFE57F,
                0x00FFE57F,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(beamPath, fillPaint)
            fillPaint.shader = null
        }

        // 5. Reverse light glow cone (left/rear — bright crisp white!) when reversing!
        if (reverseGlow > 0.03f) {
            val rlX = cx - dp(20.5f)
            val rlY = road - dp(9.5f) + bodyBounceY
            val beamLen = dp(28f) * (0.65f + 0.35f * reverseGlow)
            beamPath.reset()
            beamPath.moveTo(rlX, rlY - dp(2.0f))
            beamPath.lineTo(rlX - beamLen, rlY - dp(8.5f))
            beamPath.lineTo(rlX - beamLen, rlY + dp(6.0f))
            beamPath.lineTo(rlX, rlY + dp(2.0f))
            beamPath.close()
            val a = (reverseGlow * if (palette.isDark) 215f else 185f).toInt().coerceIn(0, 220)
            fillPaint.shader = LinearGradient(
                rlX, rlY, rlX - beamLen, rlY,
                (a shl 24) or 0xFFFFFF,
                0x00FFFFFF,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(beamPath, fillPaint)
            fillPaint.shader = null
        }

        // 6. Car chassis transformed with squash/stretch, bounce, road rumble & pitch!
        val rumbleY = if (abs(vx) > dp(18f)) sin(rumblePhase) * dp(0.65f) else 0f
        canvas.save()
        canvas.translate(cx, road - dp(5f) + bodyBounceY + rumbleY)
        canvas.scale(squashX, squashY)
        canvas.rotate(pitchDeg)

        val bodyColor = palette.accent
        val bodyShade = UiTheme.blendColor(bodyColor, 0xFF000000.toInt(), 0.20f)
        val bodyHi = UiTheme.brightenColor(bodyColor, 0.22f)
        val outlineColor = if (palette.isDark) 0xFF0B0D12.toInt() else 0xFF1F2430.toInt()

        // Cute tiny roof antenna
        strokePaint.color = outlineColor
        strokePaint.strokeWidth = dp(1.1f)
        canvas.drawLine(-dp(11.5f), -dp(13.5f), -dp(15f), -dp(17.5f), strokePaint)
        fillPaint.color = bodyHi
        canvas.drawCircle(-dp(15f), -dp(17.5f), dp(1.1f), fillPaint)

        // Tailpipe on the left rear
        fillPaint.color = if (palette.isDark) 0xFF94A3B8.toInt() else 0xFF64748B.toInt()
        rectF.set(-dp(22.2f), -dp(0.8f), -dp(18.5f), dp(1.6f))
        canvas.drawRoundRect(rectF, dp(0.8f), dp(0.8f), fillPaint)

        // Cartoony compact hatchback silhouette (facing right)
        bodyPath.reset()
        bodyPath.moveTo(-dp(19.5f), dp(1.5f))
        bodyPath.quadTo(-dp(20.5f), -dp(4.5f), -dp(18.5f), -dp(8.0f)) // cute rounded rear bumper
        bodyPath.quadTo(-dp(16.0f), -dp(13.6f), -dp(10.0f), -dp(14.0f)) // rear hatch slope
        bodyPath.lineTo(-dp(0.5f), -dp(14.0f)) // flat roof
        bodyPath.quadTo(dp(5.5f), -dp(13.5f), dp(9.5f), -dp(7.6f)) // playful windshield curve
        bodyPath.quadTo(dp(16.5f), -dp(6.8f), dp(19.5f), -dp(3.0f)) // stubby hood
        bodyPath.quadTo(dp(21.2f), -dp(0.2f), dp(19.8f), dp(1.6f)) // front bumper
        bodyPath.lineTo(-dp(19.5f), dp(1.5f))
        bodyPath.close()

        fillPaint.shader = null
        fillPaint.color = bodyColor
        canvas.drawPath(bodyPath, fillPaint)

        // Subtle roof sheen line so the paint keeps the exact user accent color
        strokePaint.color = 0x55FFFFFF
        strokePaint.strokeWidth = dp(1.1f)
        canvas.drawLine(-dp(9.5f), -dp(12.6f), -dp(0.8f), -dp(12.6f), strokePaint)

        // Lower body shadow stripe
        fillPaint.color = bodyShade
        rectF.set(-dp(19.3f), -dp(0.6f), dp(19.6f), dp(1.6f))
        canvas.drawRoundRect(rectF, dp(1.0f), dp(1.0f), fillPaint)

        // Cartoon crisp outline
        strokePaint.color = outlineColor
        strokePaint.strokeWidth = dp(1.3f)
        canvas.drawPath(bodyPath, strokePaint)

        // Cute side windows (rear + front)
        windowPath.reset()
        windowPath.moveTo(-dp(13.6f), -dp(7.8f))
        windowPath.quadTo(-dp(12.2f), -dp(11.6f), -dp(8.4f), -dp(11.9f))
        windowPath.lineTo(-dp(3.2f), -dp(11.9f))
        windowPath.lineTo(-dp(3.2f), -dp(7.8f))
        windowPath.close()

        val glassColor = if (palette.isDark) 0xFF9ED7FF.toInt() else 0xFFD9F0FF.toInt()
        fillPaint.color = glassColor
        canvas.drawPath(windowPath, fillPaint)
        strokePaint.strokeWidth = dp(0.9f)
        strokePaint.color = outlineColor
        canvas.drawPath(windowPath, strokePaint)

        windowPath.reset()
        windowPath.moveTo(-dp(1.2f), -dp(11.9f))
        windowPath.lineTo(dp(1.2f), -dp(11.9f))
        windowPath.quadTo(dp(4.8f), -dp(11.6f), dp(7.6f), -dp(7.8f))
        windowPath.lineTo(-dp(1.2f), -dp(7.8f))
        windowPath.close()
        fillPaint.color = glassColor
        canvas.drawPath(windowPath, fillPaint)
        canvas.drawPath(windowPath, strokePaint)

        // Window specular highlight slash
        strokePaint.color = 0x99FFFFFF.toInt()
        strokePaint.strokeWidth = dp(1.0f)
        canvas.drawLine(dp(0.8f), -dp(10.8f), dp(2.8f), -dp(8.8f), strokePaint)

        // Tiny door handle
        fillPaint.color = bodyShade
        rectF.set(-dp(2.5f), -dp(5.4f), dp(0.4f), -dp(4.3f))
        canvas.drawRoundRect(rectF, dp(0.6f), dp(0.6f), fillPaint)

        // Front headlight lens (warm yellow)
        fillPaint.color = if (headlightGlow > 0.2f) 0xFFFFF3A1.toInt() else 0xFFFFE57F.toInt()
        rectF.set(dp(16.6f), -dp(5.0f), dp(20.1f), -dp(2.2f))
        canvas.drawRoundRect(rectF, dp(1.2f), dp(1.2f), fillPaint)
        strokePaint.color = outlineColor
        strokePaint.strokeWidth = dp(0.75f)
        canvas.drawRoundRect(rectF, dp(1.2f), dp(1.2f), strokePaint)

        // Rear red taillight (flares brighter when braking!)
        val redBase = if (brakeGlow > 0.1f) 0xFFFF1F2D.toInt() else 0xFFB91C1C.toInt()
        if (brakeGlow > 0.15f) {
            val glowA = (brakeGlow * 145f).toInt().coerceIn(0, 150)
            fillPaint.color = (glowA shl 24) or 0xFF2222
            canvas.drawCircle(-dp(19.2f), -dp(5.8f), dp(4.5f) * brakeGlow, fillPaint)
        }
        fillPaint.color = redBase
        rectF.set(-dp(20.2f), -dp(7.4f), -dp(17.2f), -dp(4.6f))
        canvas.drawRoundRect(rectF, dp(1.0f), dp(1.0f), fillPaint)

        // Dedicated WHITE reverse light lens (bright pure white when reversing!)
        fillPaint.color = if (reverseGlow > 0.15f) 0xFFFFFFFF.toInt() else 0xFFE2E8F0.toInt()
        rectF.set(-dp(20.1f), -dp(4.1f), -dp(17.6f), -dp(2.1f))
        canvas.drawRoundRect(rectF, dp(0.8f), dp(0.8f), fillPaint)
        strokePaint.color = outlineColor
        strokePaint.strokeWidth = dp(0.65f)
        canvas.drawRoundRect(rectF, dp(0.8f), dp(0.8f), strokePaint)

        // Cute honk arcs when user taps the car!
        if (honkTimer > 0f) {
            val hf = 1f - (honkTimer / 0.45f)
            val ha = ((1f - hf) * 220f).toInt().coerceIn(0, 220)
            strokePaint.color = (ha shl 24) or (palette.accent and 0x00FFFFFF)
            strokePaint.strokeWidth = dp(1.5f)
            val arcCx = dp(21.5f) + hf * dp(7f)
            val arcCy = -dp(9f) - hf * dp(4f)
            rectF.set(arcCx - dp(3f), arcCy - dp(3f), arcCx + dp(3f), arcCy + dp(3f))
            canvas.drawArc(rectF, -65f, 95f, false, strokePaint)
            rectF.set(arcCx - dp(5.5f), arcCy - dp(5.5f), arcCx + dp(5.5f), arcCy + dp(5.5f))
            canvas.drawArc(rectF, -65f, 95f, false, strokePaint)
        }

        canvas.restore()

        // 7. Grounded spinning wheels (stay on road while body bounces!)
        drawWheel(canvas, rearWheelX, wheelY, wheelR, outlineColor)
        drawWheel(canvas, frontWheelX, wheelY, wheelR, outlineColor)
    }

    private fun drawWheel(canvas: Canvas, wx: Float, wy: Float, r: Float, outlineColor: Int) {
        fillPaint.shader = null
        // Tire
        fillPaint.color = 0xFF1A1E26.toInt()
        canvas.drawCircle(wx, wy, r, fillPaint)
        strokePaint.color = outlineColor
        strokePaint.strokeWidth = dp(0.9f)
        canvas.drawCircle(wx, wy, r, strokePaint)

        // Rim
        val rimR = r * 0.56f
        fillPaint.color = 0xFFE5EAF2.toInt()
        canvas.drawCircle(wx, wy, rimR, fillPaint)

        // Spinning cute spokes
        strokePaint.color = 0xFF475569.toInt()
        strokePaint.strokeWidth = dp(0.95f)
        for (i in 0 until 3) {
            val a = wheelAngleRad + (i * (2.0 * PI / 3.0)).toFloat()
            val sx = wx + cos(a) * rimR * 0.92f
            val sy = wy + sin(a) * rimR * 0.92f
            canvas.drawLine(wx, wy, sx, sy, strokePaint)
        }

        // Hub dot
        fillPaint.color = palette.accent
        canvas.drawCircle(wx, wy, dp(1.05f), fillPaint)
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
