package com.example.mediagen

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView

/** 视觉层：跟随系统深浅色，磨砂玻璃（半透明 + 高光 + 描边）+ 缓慢漂移的彩色光斑背景。 */
class Ui(private val ctx: Context, seedColor: Int = 0xFF4F7CFF.toInt(), themeMode: Int = 0) {
    companion object {
        /** 预设主题色：名称 to 颜色 */
        val THEMES = listOf(
            "海洋蓝" to 0xFF4F7CFF.toInt(),
            "薰衣紫" to 0xFF8B5CF6.toInt(),
            "薄荷绿" to 0xFF10B981.toInt(),
            "日落橙" to 0xFFF97316.toInt(),
            "樱花粉" to 0xFFEC4899.toInt(),
            "琥珀金" to 0xFFF59E0B.toInt(),
            "石墨灰" to 0xFF64748B.toInt()
        )
    }

    val dark = when (themeMode) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun c(x: Long): Int = x.toInt()

    val fg = if (dark) c(0xFFF3F4F6L) else c(0xFF111827L)
    val fgSub = if (dark) c(0xFFA1A8B8L) else c(0xFF5B6475L)
    val seed = seedColor or c(0xFF000000L)
    val accent = if (dark) mix(seed, Color.WHITE, 0.18f) else seed
    val accent2 = shift(seed, 40f)
    private val bgTop = if (dark) mix(c(0xFF0A0D18L), seed, 0.16f) else mix(Color.WHITE, seed, 0.10f)
    private val bgBottom =
        if (dark) mix(c(0xFF0A0D18L), shift(seed, 50f), 0.22f) else mix(Color.WHITE, shift(seed, 50f), 0.12f)

    private fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) * (1 - t) + Color.red(b) * t).toInt(),
        (Color.green(a) * (1 - t) + Color.green(b) * t).toInt(),
        (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt()
    )

    private fun shift(col: Int, deg: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(col, hsv)
        hsv[0] = (hsv[0] + deg + 360f) % 360f
        return Color.HSVToColor(hsv)
    }

    fun dp(v: Int): Float = v * ctx.resources.displayMetrics.density
    private fun dpi(v: Int): Int = dp(v).toInt()

    fun bg(): Drawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(bgTop, bgBottom))

    @Suppress("DEPRECATION")
    fun setupWindow(a: Activity) {
        a.window.statusBarColor = bgTop
        a.window.navigationBarColor = bgBottom
        if (!dark) {
            a.window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    /** 玻璃面板：半透明填充 + 顶部高光 + 细描边。 */
    fun glass(r: Int): Drawable {
        val fill = GradientDrawable().apply {
            cornerRadius = dp(r)
            setColor(if (dark) c(0x24FFFFFFL) else c(0x8CFFFFFFL))
            setStroke(dpi(1), if (dark) c(0x40FFFFFFL) else c(0xB3FFFFFFL))
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(if (dark) c(0x2EFFFFFFL) else c(0x66FFFFFFL), 0)
        ).apply { cornerRadius = dp(r) }
        return LayerDrawable(arrayOf(fill, sheen))
    }

    fun input(): Drawable = GradientDrawable().apply {
        cornerRadius = dp(14)
        setColor(if (dark) c(0x33000000L) else c(0x12000000L))
        setStroke(dpi(1), if (dark) c(0x26FFFFFFL) else c(0x1F000000L))
    }

    fun styleInput(e: EditText) {
        e.background = input()
        e.setTextColor(fg)
        e.setHintTextColor(fgSub)
        e.setPadding(dpi(14), dpi(12), dpi(14), dpi(12))
    }

    /** 按下缩小、松手弹性回弹（参照 LiquidButton 的按压手感）。 */
    @SuppressLint("ClickableViewAccessibility")
    fun pressable(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(120)
                        .setInterpolator(DecelerateInterpolator()).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(420)
                        .setInterpolator(OvershootInterpolator(3f)).start()
            }
            false
        }
    }

    fun btn(t: String, primary: Boolean = false): Button {
        val b = Button(ctx)
        b.text = t
        b.isAllCaps = false
        b.textSize = 15f
        b.stateListAnimator = null
        b.elevation = 0f
        b.setTextColor(if (primary) Color.WHITE else fg)
        b.background = if (primary) {
            GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(accent, accent2)
            ).apply { cornerRadius = dp(26) }
        } else glass(26)
        b.minHeight = dpi(48)
        b.minimumHeight = dpi(48)
        b.setPadding(dpi(16), 0, dpi(16), 0)
        pressable(b)
        return b
    }

    fun chip(t: String): TextView {
        val tv = TextView(ctx)
        tv.text = t
        tv.textSize = 13f
        tv.setPadding(dpi(14), dpi(8), dpi(14), dpi(8))
        styleChip(tv, false)
        pressable(tv)
        return tv
    }

    fun styleChip(tv: TextView, selected: Boolean) {
        tv.setTextColor(if (selected) Color.WHITE else fg)
        tv.background = if (selected) {
            GradientDrawable().apply { cornerRadius = dp(20); setColor(accent) }
        } else glass(20)
    }

    /** 背景里三团缓慢漂移的彩色光斑，让上层玻璃有“折射”的层次。 */
    fun addBlobs(stage: FrameLayout) {
        val specs = listOf(
            Triple(seed, 340, Gravity.TOP or Gravity.START),
            Triple(shift(seed, 60f), 320, Gravity.CENTER_VERTICAL or Gravity.END),
            Triple(shift(seed, -60f), 300, Gravity.BOTTOM or Gravity.START)
        )
        val alpha = if (dark) 0x99 else 0x77
        specs.forEachIndexed { i, (color, size, grav) ->
            val center = (color and 0x00FFFFFF) or (alpha shl 24)
            val edge = color and 0x00FFFFFF
            val v = View(ctx)
            v.background = GradientDrawable().apply {
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(size) / 2f
                colors = intArrayOf(center, edge)
            }
            if (Build.VERSION.SDK_INT >= 31) v.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
            stage.addView(v, FrameLayout.LayoutParams(dpi(size), dpi(size), grav))
            ObjectAnimator.ofFloat(v, View.TRANSLATION_X, -dp(50), dp(50)).apply {
                duration = 9000L + i * 2500L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
            ObjectAnimator.ofFloat(v, View.TRANSLATION_Y, dp(40), -dp(40)).apply {
                duration = 11000L + i * 1500L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
        }
    }
}
