package io.loupe

import android.app.Activity
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import io.loupe.internal.LoupeCore
import io.loupe.internal.TapRecorder
import io.loupe.internal.TimelineEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TapRecorderTest {
    private lateinit var core: LoupeCore
    private lateinit var activity: Activity
    private lateinit var recorder: TapRecorder

    private fun show(view: View) {
        activity.setContentView(LinearLayout(activity).apply { addView(view, LinearLayout.LayoutParams(300, 200)) })
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, 480, 800)
        core.timeline.clear()
    }

    @Before fun setUp() {
        Loupe.install(RuntimeEnvironment.getApplication(), LoupeConfig(showNotification = false))
        core = LoupeCore.instance!!
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        recorder = TapRecorder(activity, activity, core)
    }

    private fun touch(view: View, dy: Float) {
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val x = loc[0] + 50f
        val y = loc[1] + 50f
        val t = SystemClock.uptimeMillis()
        recorder.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        recorder.dispatchTouchEvent(MotionEvent.obtain(t, t + 20, MotionEvent.ACTION_MOVE, x, y + dy, 0))
        recorder.dispatchTouchEvent(MotionEvent.obtain(t, t + 40, MotionEvent.ACTION_UP, x, y + dy, 0))
    }

    private fun taps() = core.timeline.items.value.filter { it.type == TimelineEvent.Type.TAP }.map { it.text }

    @Test fun tapIsRecordedButScrollIsNot() {
        val button = Button(activity).apply { text = "Pay" }
        show(button)
        touch(button, 0f)
        assertEquals(1, taps().size)
        assertTrue(taps().single().contains("\"Pay\""))
        touch(button, 90f)
        assertEquals("a scroll is not a tap", 1, taps().size)
    }

    @Test fun typedTextIsNeverRecorded() {
        val field = EditText(activity).apply {
            hint = "Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText("hunter2")
        }
        show(field)
        touch(field, 0f)
        assertFalse(taps().single(), taps().single().contains("hunter2"))
        assertTrue(taps().single(), taps().single().contains("\"Password\""))
    }
}
