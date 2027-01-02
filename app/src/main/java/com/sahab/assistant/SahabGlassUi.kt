package com.sahab.assistant

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * SAHAB Obsidian Glass design language.
 *
 * A native, dependency-free visual system shared by the five primary product
 * surfaces. It deliberately keeps interaction and business logic in their
 * owning Activities while centralising the visual contract: graphite layers,
 * smoked-glass surfaces, restrained chrome edges, Arabic-first typography,
 * accessible touch targets and a single spacing scale.
 */
internal object SahabGlassUi {
    const val CANVAS = 0xFF080A0D.toInt()
    const val CANVAS_RAISED = 0xFF101419.toInt()
    const val SURFACE = 0xD91B2026.toInt()
    const val SURFACE_HIGH = 0xED242A31.toInt()
    const val TEXT = 0xFFF2F4F6.toInt()
    const val TEXT_SECONDARY = 0xFFB4BDC6.toInt()
    const val TEXT_MUTED = 0xFF7F8994.toInt()
    const val CHROME = 0xFFCFD5DB.toInt()
    const val ACCENT = 0xFF9ED9E5.toInt()
    const val ACCENT_DEEP = 0xFF4F8997.toInt()
    const val SUCCESS = 0xFF8DC9AD.toInt()
    const val WARNING = 0xFFE0BD82.toInt()
    const val DANGER = 0xFFE18E91.toInt()
    const val HAIRLINE = 0x44D9E0E6
    const val HAIRLINE_BRIGHT = 0x77E9F0F5

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun screen(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(context, 20f), dp(context, 24f), dp(context, 20f), dp(context, 34f))
        background = verticalGradient(
            intArrayOf(CANVAS, 0xFF11161B.toInt(), 0xFF090C10.toInt()),
            dp(context, 30f).toFloat(),
            HAIRLINE
        )
        clipToPadding = false
    }

    fun scrollRoot(activity: Activity, content: View): FrameLayout {
        val frame = FrameLayout(activity).apply {
            setBackgroundColor(CANVAS)
        }
        frame.addView(ObsidianBackdrop(activity), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setVerticalScrollBarEnabled(false)
            addView(content, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
            background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
        }
        frame.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        return frame
    }

    fun applySystemBars(activity: Activity) {
        activity.window.statusBarColor = 0xFF080A0D.toInt()
        activity.window.navigationBarColor = 0xFF080A0D.toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            activity.window.decorView.systemUiVisibility =
                activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity.window.decorView.systemUiVisibility =
                activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.window.isNavigationBarContrastEnforced = false
            activity.window.isStatusBarContrastEnforced = false
        }
    }

    fun hero(
        context: Context,
        eyebrow: String,
        title: String,
        subtitle: String
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.RIGHT
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(context, 4f), dp(context, 5f), dp(context, 4f), dp(context, 18f))
        addView(label(context, eyebrow.uppercase(), 10f, true, ACCENT).apply {
            letterSpacing = 0.18f
            gravity = Gravity.RIGHT
        }, match(context))
        addView(label(context, title, 29f, true, TEXT).apply {
            setPadding(0, dp(context, 7f), 0, dp(context, 4f))
            letterSpacing = -0.025f
        }, match(context))
        addView(label(context, subtitle, 13f, false, TEXT_SECONDARY).apply {
            setLineSpacing(dp(context, 3f).toFloat(), 1.08f)
        }, match(context))
    }

    fun sectionTitle(context: Context, value: String, trailing: String? = null): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(context, 2f), dp(context, 15f), dp(context, 2f), dp(context, 9f))
            addView(label(context, value, 15f, true, TEXT), LinearLayout.LayoutParams(0, dp(context, 28f), 1f))
            if (!trailing.isNullOrBlank()) {
                addView(chip(context, trailing, ACCENT), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 26f)
                ))
            }
        }

    fun label(
        context: Context,
        value: String,
        size: Float = 14f,
        bold: Boolean = false,
        color: Int = TEXT
    ): TextView = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        textDirection = View.TEXT_DIRECTION_RTL
        gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
        includeFontPadding = true
        setLineSpacing(dp(context, 3f).toFloat(), 1.04f)
        setTextIsSelectable(true)
    }

    fun body(context: Context, value: String): TextView =
        label(context, value, 13f, false, TEXT_SECONDARY).apply {
            gravity = Gravity.RIGHT
            setPadding(0, dp(context, 3f), 0, dp(context, 5f))
        }

    fun surface(
        context: Context,
        radius: Float = 24f,
        elevated: Boolean = false
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(context, 16f), dp(context, 15f), dp(context, 16f), dp(context, 15f))
        background = glassDrawable(context, radius, elevated)
        elevation = dp(context, if (elevated) 9f else 4f).toFloat()
        clipToPadding = false
    }

    fun glassDrawable(context: Context, radius: Float = 22f, elevated: Boolean = false): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (elevated) intArrayOf(0xF02D343C.toInt(), 0xE51A2027.toInt(), 0xF00E1217.toInt())
            else intArrayOf(0xD9272D35.toInt(), 0xD51A2027.toInt(), 0xE60F1419.toInt())
        ).apply {
            cornerRadius = dp(context, radius).toFloat()
            setStroke(dp(context, 1f), if (elevated) HAIRLINE_BRIGHT else HAIRLINE)
        }

    fun verticalGradient(
        colors: IntArray,
        radius: Float,
        stroke: Int = HAIRLINE
    ): GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
        cornerRadius = radius
        setStroke(1, stroke)
    }

    fun divider(context: Context, strong: Boolean = false): View = View(context).apply {
        setBackgroundColor(if (strong) HAIRLINE_BRIGHT else HAIRLINE)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 1f)
        ).apply {
            topMargin = dp(context, 10f)
            bottomMargin = dp(context, 10f)
        }
    }

    fun space(context: Context, height: Float = 10f): View =
        View(context).apply { layoutParams = LinearLayout.LayoutParams(1, dp(context, height)) }

    fun chip(context: Context, value: String, tint: Int = ACCENT): TextView =
        TextView(context).apply {
            text = value
            textSize = 10f
            setTextColor(tint)
            gravity = Gravity.CENTER
            setPadding(dp(context, 10f), dp(context, 4f), dp(context, 10f), dp(context, 4f))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 30f).toFloat()
                setColor(0x332D454F)
                setStroke(dp(context, 1f), 0x557DAFBA)
            }
        }

    fun action(
        context: Context,
        value: String,
        primary: Boolean = false,
        onClick: () -> Unit
    ): Button = Button(context).apply {
        text = value
        textSize = 13f
        isAllCaps = false
        isSingleLine = false
        gravity = Gravity.CENTER
        minHeight = dp(context, 50f)
        setPadding(dp(context, 14f), dp(context, 9f), dp(context, 14f), dp(context, 9f))
        setTextColor(if (primary) 0xFF071014.toInt() else TEXT)
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            if (primary) intArrayOf(0xFFB9E6EC.toInt(), 0xFF82B7C2.toInt(), 0xFF9BAEB9.toInt())
            else intArrayOf(0xC52D343C.toInt(), 0xD01A2027.toInt())
        ).apply {
            cornerRadius = dp(context, 16f).toFloat()
            setStroke(dp(context, 1f), if (primary) 0xAAE7FAFF.toInt() else HAIRLINE)
        }
        elevation = dp(context, if (primary) 5f else 2f).toFloat()
        setOnClickListener { onClick() }
    }

    fun field(context: Context, hintText: String, secret: Boolean = false): EditText =
        EditText(context).apply {
            hint = hintText
            textSize = 14f
            setTextColor(TEXT)
            setHintTextColor(TEXT_MUTED)
            setPadding(dp(context, 14f), dp(context, 12f), dp(context, 14f), dp(context, 12f))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF171D23.toInt(), 0xFF10151A.toInt())
            ).apply {
                cornerRadius = dp(context, 15f).toFloat()
                setStroke(dp(context, 1f), HAIRLINE_BRIGHT)
            }
            if (secret) {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            textDirection = View.TEXT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL or Gravity.LEFT
        }

    fun addFull(parent: LinearLayout, child: View, top: Int = 0, bottom: Int = 9) {
        parent.addView(child, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = top
            bottomMargin = dp(parent.context, bottom.toFloat())
        })
    }

    fun addWeighted(parent: LinearLayout, child: View, weight: Float = 1f) {
        parent.addView(child, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight))
    }

    fun match(context: Context): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    fun setChromeText(view: TextView, color: Int = TEXT) {
        view.setTextColor(color)
        view.textDirection = View.TEXT_DIRECTION_RTL
        view.setLineSpacing(3f, 1.04f)
    }

    private class ObsidianBackdrop(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = resources.displayMetrics.density
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            paint.shader = RadialGradient(
                w * 0.84f, h * 0.08f, w * 0.88f,
                intArrayOf(0x243E7882, 0x102C4650, 0x00080A0D),
                floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = RadialGradient(
                w * 0.08f, h * 0.62f, w * 0.72f,
                intArrayOf(0x183D5964, 0x0C27313A, 0x00080A0D),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            paint.color = 0x0FFFFFFF
            paint.strokeWidth = density
            val step = 34f * density
            var x = 0f
            while (x < w) {
                canvas.drawLine(x, 0f, x, h, paint)
                x += step
            }
            var y = 0f
            while (y < h) {
                canvas.drawLine(0f, y, w, y, paint)
                y += step
            }
        }
    }
}
