package io.loupe.internal

import android.app.Activity
import android.app.Application
import android.content.res.Resources
import android.graphics.Rect
import android.os.Bundle
import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.SearchEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.EditText
import android.widget.TextView
import io.loupe.ui.LoupeActivity
import java.lang.ref.WeakReference
import kotlin.math.abs

/**
 * Follows the app's activities to: record screen changes and taps in the timeline, attach the bubble and
 * grid overlay, run the shake detector, and know which screen to screenshot.
 */
internal class ActivityTracker(private val core: LoupeCore) : Application.ActivityLifecycleCallbacks {

    private var host: WeakReference<Activity>? = null
    private var resumed = 0
    private var loupeWasOnTop = false
    private val shake by lazy { ShakeDetector(core.app) { if (!loupeWasOnTop) currentHost?.let { core.open(it) } } }
    private val fragments = FragmentTracker.create(core)

    /** The last resumed activity of the app itself (never a Loupe screen). */
    val currentHost: Activity? get() = host?.get()?.takeUnless { it.isDestroyed }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (!isLoupe(activity)) fragments?.register(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        resumed++
        if (core.config.shakeToOpen && resumed == 1) shake.start()
        if (isLoupe(activity)) {
            loupeWasOnTop = true
            return
        }
        // Coming back from Loupe to the same screen is not a step of the user's.
        if (!loupeWasOnTop || host?.get() !== activity) core.timeline.add(TimelineEvent.Type.SCREEN, screenName(activity))
        loupeWasOnTop = false
        host = WeakReference(activity)
        Overlays.attach(core, activity)
        if (core.config.recordTaps) {
            val window = activity.window
            val cb = window.callback
            if (cb != null && cb !is TapRecorder) window.callback = TapRecorder(cb, activity, core)
        }
    }

    override fun onActivityPaused(activity: Activity) {
        resumed = (resumed - 1).coerceAtLeast(0)
        if (resumed == 0) shake.stop()
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) {
        if (host?.get() === activity) host = null
    }

    private fun isLoupe(activity: Activity) = activity is LoupeActivity

    private fun screenName(activity: Activity): String {
        val title = activity.title?.toString()?.takeIf { it.isNotBlank() && it != activity.applicationInfo.loadLabel(activity.packageManager) }
        return activity.javaClass.simpleName + (title?.let { " \"$it\"" } ?: "")
    }
}

/** Wraps the window callback to describe every tap (view id, text, class) without changing behaviour. */
internal class TapRecorder(
    private val delegate: Window.Callback,
    activity: Activity,
    private val core: LoupeCore,
) : Window.Callback {
    private val activityRef = WeakReference(activity)
    private val slop = ViewConfiguration.get(activity).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; moved = false }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP ->
                if (abs(event.rawX - downX) > slop || abs(event.rawY - downY) > slop) moved = true
            MotionEvent.ACTION_POINTER_DOWN -> moved = true // pinch
        }
        // A scroll also ends with ACTION_UP, but it is not a tap.
        if (event.actionMasked == MotionEvent.ACTION_UP && !moved) {
            runCatching { describe(event)?.let { core.timeline.add(TimelineEvent.Type.TAP, it) } }
        }
        return delegate.dispatchTouchEvent(event)
    }

    private fun describe(event: MotionEvent): String? {
        val activity = activityRef.get() ?: return null
        val root = activity.window.decorView as? ViewGroup ?: return null
        val x = event.rawX.toInt()
        val y = event.rawY.toInt()
        val target = findTarget(root, x, y) ?: return "at (${x}, ${y}) on ${activity.javaClass.simpleName}"
        if (target.tag == Overlays.BUBBLE_TAG) return null
        return describeView(target) + " on " + activity.javaClass.simpleName
    }

    private fun findTarget(view: View, x: Int, y: Int): View? {
        if (view.visibility != View.VISIBLE || !hit(view, x, y)) return null
        // The bubble handles touches itself (not "clickable"), so stop here instead of reporting the view below it.
        if (view.tag == Overlays.BUBBLE_TAG) return view
        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                findTarget(view.getChildAt(i), x, y)?.let { return it }
            }
        }
        return if (view.isClickable || view.isLongClickable || view is TextView) view else null
    }

    private fun hit(v: View, x: Int, y: Int): Boolean {
        val r = Rect()
        if (!v.getGlobalVisibleRect(r)) return false
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return x >= loc[0] && x < loc[0] + v.width && y >= loc[1] && y < loc[1] + v.height
    }

    private fun describeView(v: View): String {
        // Never what the user typed: it may be a password, and the timeline ends up in bug reports.
        val label = (if (v is EditText) v.hint else (v as? TextView)?.text)?.toString()?.takeIf { it.isNotBlank() }
            ?: v.contentDescription?.toString()?.takeIf { it.isNotBlank() }
            ?: (v as? ViewGroup)?.let { firstText(it) }
        val id = if (v.id != View.NO_ID) {
            try { "#" + v.resources.getResourceEntryName(v.id) } catch (_: Resources.NotFoundException) { null }
        } else null
        val kind = v.javaClass.simpleName
        return buildString {
            if (label != null) append('"').append(label.take(60)).append("\" ")
            append(kind)
            if (id != null) append(' ').append(id)
        }
    }

    private fun firstText(g: ViewGroup): String? {
        for (i in 0 until g.childCount) {
            val c = g.getChildAt(i)
            if (c is TextView && c !is EditText && c.text.isNotBlank()) return c.text.toString()
            if (c is ViewGroup) firstText(c)?.let { return it }
        }
        return null
    }

    // ---- plain delegation
    override fun dispatchKeyEvent(event: KeyEvent) = delegate.dispatchKeyEvent(event)
    override fun dispatchKeyShortcutEvent(event: KeyEvent) = delegate.dispatchKeyShortcutEvent(event)
    override fun dispatchTrackballEvent(event: MotionEvent) = delegate.dispatchTrackballEvent(event)
    override fun dispatchGenericMotionEvent(event: MotionEvent) = delegate.dispatchGenericMotionEvent(event)
    override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent) = delegate.dispatchPopulateAccessibilityEvent(event)
    override fun onCreatePanelView(featureId: Int): View? = delegate.onCreatePanelView(featureId)
    override fun onCreatePanelMenu(featureId: Int, menu: Menu) = delegate.onCreatePanelMenu(featureId, menu)
    override fun onPreparePanel(featureId: Int, view: View?, menu: Menu) = delegate.onPreparePanel(featureId, view, menu)
    override fun onMenuOpened(featureId: Int, menu: Menu) = delegate.onMenuOpened(featureId, menu)
    override fun onMenuItemSelected(featureId: Int, item: MenuItem) = delegate.onMenuItemSelected(featureId, item)
    override fun onWindowAttributesChanged(attrs: WindowManager.LayoutParams) = delegate.onWindowAttributesChanged(attrs)
    override fun onContentChanged() = delegate.onContentChanged()
    override fun onWindowFocusChanged(hasFocus: Boolean) = delegate.onWindowFocusChanged(hasFocus)
    override fun onAttachedToWindow() = delegate.onAttachedToWindow()
    override fun onDetachedFromWindow() = delegate.onDetachedFromWindow()
    override fun onPanelClosed(featureId: Int, menu: Menu) = delegate.onPanelClosed(featureId, menu)
    override fun onSearchRequested() = delegate.onSearchRequested()
    override fun onSearchRequested(searchEvent: SearchEvent) = delegate.onSearchRequested(searchEvent)
    override fun onWindowStartingActionMode(callback: ActionMode.Callback) = delegate.onWindowStartingActionMode(callback)
    override fun onWindowStartingActionMode(callback: ActionMode.Callback, type: Int) = delegate.onWindowStartingActionMode(callback, type)
    override fun onActionModeStarted(mode: ActionMode) = delegate.onActionModeStarted(mode)
    override fun onActionModeFinished(mode: ActionMode) = delegate.onActionModeFinished(mode)
    override fun onPointerCaptureChanged(hasCapture: Boolean) = delegate.onPointerCaptureChanged(hasCapture)
    override fun onProvideKeyboardShortcuts(data: MutableList<android.view.KeyboardShortcutGroup>?, menu: Menu?, deviceId: Int) =
        delegate.onProvideKeyboardShortcuts(data, menu, deviceId)
}

/**
 * Records AndroidX fragment screens in the timeline when androidx.fragment is on the classpath.
 * Loupe does not depend on fragments; the class is only touched when it exists.
 */
internal class FragmentTracker private constructor(private val core: LoupeCore) {
    fun register(activity: Activity) {
        val fa = activity as? androidx.fragment.app.FragmentActivity ?: return
        fa.supportFragmentManager.registerFragmentLifecycleCallbacks(object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentResumed(fm: androidx.fragment.app.FragmentManager, f: androidx.fragment.app.Fragment) {
                if (f.javaClass.name.startsWith("androidx.") || f.javaClass.name.startsWith("com.google.android.material")) return
                core.timeline.add(TimelineEvent.Type.SCREEN, "${f.javaClass.simpleName} (in ${activity.javaClass.simpleName})")
            }
        }, true)
    }

    companion object {
        fun create(core: LoupeCore): FragmentTracker? =
            if (runCatching { Class.forName("androidx.fragment.app.FragmentActivity") }.isSuccess) FragmentTracker(core) else null
    }
}
