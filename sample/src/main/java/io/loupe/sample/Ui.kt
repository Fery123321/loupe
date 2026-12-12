package io.loupe.sample

import android.content.Context
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Tiny helpers so the sample needs no XML layouts. */
internal fun Context.column(build: LinearLayout.() -> Unit): ScrollView = ScrollView(this).apply {
    // targetSdk 35+ is edge-to-edge: keep content clear of the status and navigation bars.
    setOnApplyWindowInsetsListener { v, insets ->
        @Suppress("DEPRECATION")
        v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
        insets
    }
    clipToPadding = false
    addView(LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        // Take focus ourselves so the ScrollView does not jump to the first button.
        isFocusableInTouchMode = true
        descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        addView(TextView(context).apply {
            text = (context as? android.app.Activity)?.title ?: "Loupe Sample"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
        })
        val p = (16 * resources.displayMetrics.density).toInt()
        setPadding(p, p, p, p * 6)
        build()
    })
}

internal fun LinearLayout.header(text: String) = addView(TextView(context).apply {
    this.text = text
    textSize = 13f
    setTypeface(typeface, Typeface.BOLD)
    setTextColor(0xFF4F46E5.toInt())
    setPadding(0, (20 * resources.displayMetrics.density).toInt(), 0, 4)
})

internal fun LinearLayout.label(text: String = ""): TextView = TextView(context).apply {
    this.text = text
    textSize = 14f
    setPadding(0, 8, 0, 8)
}.also { addView(it) }

internal fun LinearLayout.button(text: String, onClick: () -> Unit): Button = Button(context).apply {
    this.text = text
    isAllCaps = false
    setOnClickListener { onClick() }
}.also { addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
