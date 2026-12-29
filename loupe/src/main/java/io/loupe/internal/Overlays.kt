package io.loupe.internal

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/** Adds the bubble and the grid overlay to an activity's decor view (no SYSTEM_ALERT_WINDOW permission needed). */
internal object Overlays {
    const val BUBBLE_TAG = "loupe_bubble"
    private const val GRID_TAG = "loupe_grid"

    fun attach(core: LoupeCore, activity: Activity) {
        val decor = activity.window?.decorView as? ViewGroup ?: return
        if (decor.findViewWithTag<View>(GRID_TAG) == null) {
            decor.addView(GridView(activity, core).apply { tag = GRID_TAG }, FrameLayout.LayoutParams(-1, -1))
        }
        val bubble = decor.findViewWithTag<View>(BUBBLE_TAG)
        if (bubble is BubbleView) {
            bubble.restorePosition() // it may have been moved on another screen
        } else {
            val size = (56 * activity.resources.displayMetrics.density).toInt()
            decor.addView(BubbleView(activity, core).apply { tag = BUBBLE_TAG }, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.START))
        }
    }

    fun bubbleOf(activity: Activity): View? = (activity.window?.decorView as? ViewGroup)?.findViewWithTag(BUBBLE_TAG)
}

/**
 * Floating button. Tap: open Loupe (or stop recording). Long-press: screenshot → annotate → bug report.
 * Drag anywhere; it snaps to the closest side and remembers its position.
 *
 * Colours tell QA the state at a glance: indigo = normal, orange = network simulator active,
 * red = recording. The badge counts failed requests and crashes from the last session.
 */
@SuppressLint("ViewConstructor")
internal class BubbleView(context: Context, private val core: LoupeCore) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * density; color = Color.WHITE }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f * density; color = Color.WHITE; strokeCap = Paint.Cap.ROUND }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E5484D") }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 10 * density; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val stopSquare = Paint(glyph).apply { style = Paint.Style.FILL }
    private val square = RectF()

    /** Everything the bubble shows. Only a change to this redraws it, not every network update. */
    private data class Look(val badge: Int, val simulating: Boolean, val recording: Boolean, val hidden: Boolean)

    private var look = Look(0, simulating = false, recording = false, hidden = false)
    private var job: Job? = null

    private var downX = 0f
    private var downY = 0f
    private var startTx = 0f
    private var startTy = 0f
    private var dragging = false
    private var longPressed = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPress = Runnable {
        longPressed = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        (context as? Activity)?.let { core.screenshotFlow(null) }
    }

    /** The bubble is placed with translations, so it does not follow a window that changes size (rotation, split screen). */
    private val onParentResized = OnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
        if (r - l != oldR - oldL || b - t != oldB - oldT) restorePosition()
    }

    init {
        elevation = 8 * density
        contentDescription = "Loupe"
        isClickable = true // lets TalkBack and UI tests press it, see performClick
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        job = core.scope.launch {
            combine(
                core.networkStore.items, core.simulator.state, core.recording, core.bubbleHidden, core.crashes.unseenFlow,
            ) { tx, sim, rec, hidden, crash -> Look(tx.count { it.isError } + (if (crash) 1 else 0), sim.isActive, rec, hidden) }
                .distinctUntilChanged()
                .collect {
                    look = it
                    visibility = if (it.hidden) GONE else VISIBLE
                    invalidate()
                }
        }
        (parent as? View)?.addOnLayoutChangeListener(onParentResized)
        post { restorePosition() }
    }

    override fun onDetachedFromWindow() {
        job?.cancel()
        removeCallbacks(longPress)
        (parent as? View)?.removeOnLayoutChangeListener(onParentResized)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val pad = 4 * density
        val r = (width - 2 * pad) / 2f
        val cx = width / 2f
        val cy = height / 2f
        fill.color = when {
            look.recording -> RED
            look.simulating -> ORANGE
            else -> INDIGO
        }
        canvas.drawCircle(cx, cy, r, fill)
        canvas.drawCircle(cx, cy, r, ring)
        if (look.recording) {
            val s = r * 0.5f / 1.4f
            square.set(cx - s, cy - s, cx + s, cy + s)
            canvas.drawRoundRect(square, 3 * density, 3 * density, stopSquare)
        } else {
            val lr = r * 0.38f
            val lx = cx - r * 0.1f
            val ly = cy - r * 0.1f
            canvas.drawCircle(lx, ly, lr, glyph)
            canvas.drawLine(lx + lr * 0.72f, ly + lr * 0.72f, cx + r * 0.45f, cy + r * 0.45f, glyph)
        }
        val badge = look.badge
        if (badge > 0) {
            val br = 9 * density
            val bx = width - br
            val by = br
            canvas.drawCircle(bx, by, br, badgePaint)
            canvas.drawText(if (badge > 99) "99+" else badge.toString(), bx, by + badgeText.textSize / 3, badgeText)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX; downY = event.rawY; startTx = translationX; startTy = translationY
                dragging = false; longPressed = false
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                    dragging = true
                    removeCallbacks(longPress)
                }
                if (dragging) {
                    translationX = (startTx + dx).coerceIn(0f, maxX())
                    translationY = (startTy + dy).coerceIn(0f, maxY())
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                if (dragging) snap() else if (!longPressed) performClick()
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                if (dragging) snap()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        if (look.recording) ScreenRecordService.stop(context) else core.open(context)
        return true
    }

    private fun parentW() = (parent as? View)?.width ?: resources.displayMetrics.widthPixels
    private fun parentH() = (parent as? View)?.height ?: resources.displayMetrics.heightPixels
    private fun maxX() = (parentW() - width).toFloat().coerceAtLeast(0f)
    private fun maxY() = (parentH() - height).toFloat().coerceAtLeast(0f)

    private fun snap() {
        val right = translationX + width / 2f > parentW() / 2f
        animate().translationX(if (right) maxX() else 0f).setDuration(150).start()
        core.prefs.edit().putBoolean("bubble.right", right).putFloat("bubble.y", translationY / maxY().coerceAtLeast(1f)).apply()
    }

    fun restorePosition() {
        val right = core.prefs.getBoolean("bubble.right", true)
        val y = core.prefs.getFloat("bubble.y", 0.62f)
        translationX = if (right) maxX() else 0f
        translationY = (y * maxY()).coerceIn(0f, maxY())
    }

    private companion object {
        val INDIGO = Color.parseColor("#4F46E5")
        val ORANGE = Color.parseColor("#F76B15")
        val RED = Color.parseColor("#E5484D")
    }
}

/** 8 dp grid + keylines, to check alignment and spacing. Toggled from Tools. */
@SuppressLint("ViewConstructor")
internal class GridView(context: Context, private val core: LoupeCore) : View(context) {
    private val density = resources.displayMetrics.density
    private val minor = Paint().apply { color = Color.argb(40, 229, 72, 77); strokeWidth = 1f }
    private val major = Paint().apply { color = Color.argb(110, 229, 72, 77); strokeWidth = 1f }
    private val key = Paint().apply { color = Color.argb(160, 79, 70, 229); strokeWidth = 2f }
    private var job: Job? = null

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        job = core.scope.launch { core.gridOverlay.collect { visibility = if (it) VISIBLE else GONE } }
    }

    override fun onDetachedFromWindow() {
        job?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val step = 8 * density
        var i = 0
        var x = 0f
        while (x < width) { canvas.drawLine(x, 0f, x, height.toFloat(), if (i % 2 == 0) major else minor); x += step; i++ }
        i = 0
        var y = 0f
        while (y < height) { canvas.drawLine(0f, y, width.toFloat(), y, if (i % 2 == 0) major else minor); y += step; i++ }
        canvas.drawLine(16 * density, 0f, 16 * density, height.toFloat(), key)
        canvas.drawLine(width - 16 * density, 0f, width - 16 * density, height.toFloat(), key)
    }
}

/** Opens Loupe when the phone is shaken (two strong jolts within 600 ms). */
internal class ShakeDetector(context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var lastJolt = 0L
    private var lastShake = 0L

    fun start() {
        val acc = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() = sensors?.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
        val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        if (g < 2.6f) return
        val now = System.currentTimeMillis()
        if (now - lastJolt in 80..600 && now - lastShake > 1500) {
            lastShake = now
            onShake()
        }
        lastJolt = now
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
