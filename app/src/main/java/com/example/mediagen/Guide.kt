package com.example.mediagen

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** 欢迎页（含全局主题色）与使用教程，两者都可以重放。 */
class Guide(
    private val act: Activity,
    private val ui: Ui,
    private val prefs: SharedPreferences,
    private val host: FrameLayout
) {
    private var overlay: FrameLayout? = null
    private fun dp(v: Int) = ui.dp(v).toInt()
    private val mp = LinearLayout.LayoutParams.MATCH_PARENT
    private val wc = LinearLayout.LayoutParams.WRAP_CONTENT

    private fun open(): LinearLayout {
        close()
        val o = FrameLayout(act).apply {
            background = ui.bg()
            isClickable = true
            elevation = ui.dp(40)   // 高于底部导航栏，避免被它盖住
        }
        ui.addBlobs(o)
        val col = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }
        o.addView(ScrollView(act).apply {
            isVerticalScrollBarEnabled = false
            addView(col)
        })
        host.addView(o, FrameLayout.LayoutParams(mp, mp))
        overlay = o
        return col
    }

    fun close() {
        overlay?.let { host.removeView(it) }
        overlay = null
    }

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val v = TextView(act)
        v.text = t
        v.textSize = size
        v.setTextColor(color)
        if (bold) v.setTypeface(v.typeface, Typeface.BOLD)
        v.setLineSpacing(0f, 1.2f)
        return v
    }

    private fun panel(): LinearLayout {
        val p = LinearLayout(act)
        p.orientation = LinearLayout.VERTICAL
        p.background = ui.glass(24)
        p.setPadding(dp(18), dp(16), dp(18), dp(18))
        return p
    }

    private fun LinearLayout.put(v: View, top: Int = 0) {
        addView(v, LinearLayout.LayoutParams(mp, wc).apply { topMargin = dp(top) })
    }

    private fun setSeed(color: Int) {
        prefs.edit().putInt("seed", color or 0xFF000000.toInt()).apply()
        act.recreate()
    }

    // ---------- 欢迎页 ----------
    fun splash(onDone: () -> Unit) {
        val col = open()
        val cover = ImageView(act)
        cover.setImageResource(R.drawable.cover)
        col.addView(cover, LinearLayout.LayoutParams(dp(120), dp(120)).apply { topMargin = dp(16) })
        col.put(tv("汐境", 36f, ui.fg, true), 12)
        col.put(tv("文本 · 图片 · 视频 · 语音，一个入口调用国内外大模型", 15f, ui.fgSub), 6)

        val intro = panel()
        intro.put(tv("软件简介", 13f, ui.fgSub, true))
        intro.put(
            tv(
                "汐境（MediaGen）把各家 AI 大模型的接口统一到一个界面里：填写 API 地址和 Key，拉取模型，" +
                    "就能生成文本、图片、视频和语音。支持保存多套配置，也可以同时进行多个任务。",
                15f, ui.fg
            ), 8
        )
        col.put(intro, 18)

        val author = panel()
        author.put(tv("作者", 13f, ui.fgSub, true))
        author.put(tv("汐渊_lvp", 24f, ui.fg, true), 8)
        author.put(tv("全平台同名：汐渊_lvp", 14f, ui.fgSub), 4)
        col.put(author, 14)

        val theme = panel()
        theme.put(tv("全局主题色", 13f, ui.fgSub, true))
        theme.put(tv("点一个颜色，背景、按钮和高光都会跟着变；也可以自定义。", 13f, ui.fgSub), 6)
        val row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        Ui.THEMES.forEach { (name, color) ->
            val selected = (ui.seed and 0xFFFFFF) == (color and 0xFFFFFF)
            val item = LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(6), dp(4), dp(6), dp(4))
            }
            val dot = View(act).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (selected) setStroke(dp(3), ui.fg) else setStroke(dp(1), ui.fgSub)
                }
            }
            item.addView(dot, LinearLayout.LayoutParams(dp(44), dp(44)))
            item.addView(tv(name, 12f, if (selected) ui.fg else ui.fgSub).apply { gravity = Gravity.CENTER })
            item.setOnClickListener { setSeed(color) }
            row.addView(item)
        }
        theme.put(HorizontalScrollView(act).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }, 10)

        val hex = EditText(act).apply {
            hint = "自定义颜色，例如 #FF6A00"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            ui.styleInput(this)
            if (Ui.THEMES.none { (it.second and 0xFFFFFF) == (ui.seed and 0xFFFFFF) }) {
                setText(String.format("#%06X", ui.seed and 0xFFFFFF))
            }
        }
        theme.put(hex, 12)
        theme.put(ui.btn("应用自定义颜色").apply {
            setOnClickListener {
                val raw = hex.text.toString().trim().let { if (it.startsWith("#")) it else "#$it" }
                try {
                    setSeed(Color.parseColor(raw))
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(act, "颜色格式不对，例如 #FF6A00", Toast.LENGTH_SHORT).show()
                }
            }
        }, 8)
        col.put(theme, 14)

        val tip = panel()
        tip.put(tv("小提示", 13f, ui.fgSub, true))
        tip.put(
            tv(
                "以后想再看这个页面：点底部「我的」，再点「欢迎页 / 主题色」。想看使用教程：同一页的「使用教程」。" +
                    "主题色随时可以在欢迎页里改。",
                14f, ui.fg
            ), 8
        )
        col.put(tip, 14)

        col.put(ui.btn("开始使用", true).apply {
            setOnClickListener {
                prefs.edit().putBoolean("pendingSplash", false).apply()
                close()
                onDone()
            }
        }, 20)
    }

    // ---------- 教程 ----------
    private val steps = listOf(
        "1 · 选服务商" to "点上方的服务商标签，会自动填好 API 地址。没有你的服务商就选「自定义」，自己填地址。",
        "2 · 填 Key，拉取模型" to "粘贴你的 API Key，点「拉取模型」。成功会提示模型数量；有的服务没有模型列表接口，直接手填模型名也可以。",
        "3 · 选模型" to "点模型栏会展开快捷列表，也可以直接输入模型名。",
        "4 · 选类型并生成" to "选「文本 / 图片 / 视频 / 语音」，写下内容，点「生成」。可以连续点多次，多个任务同时进行，结果按卡片排列。",
        "5 · 保存多套配置" to "点「保存当前配置」起个名字，下次在顶部下拉里一键切换，地址、Key、模型、类型都会一起带出来。",
        "6 · 处理结果" to "文本可复制；图片可保存到相册；视频和链接可下载；语音会自动播放，也可以保存到音乐目录。",
        "7 · 更多工具" to "生成按钮下方有「提示词库、多配置对比」；「任务」页里是结果和历史；可勾选「连续对话」和「批量」。「我的」页的「参数与设置」里能设尺寸、时长、温度、超时、重试、系统提示词，切换浅色/深色，查看请求日志，导出和导入配置。",
        "8 · 重看欢迎页和教程" to "底部「我的」页里有「欢迎页 / 主题色」和「使用教程」，随时可以重看；主题色在欢迎页里修改。"
    )

    fun tutorial(onDone: () -> Unit) {
        var i = 0
        val col = open()
        col.put(tv("使用教程", 28f, ui.fg, true), 20)
        val indicator = tv("", 13f, ui.fgSub)
        col.put(indicator, 6)
        val card = panel()
        val title = tv("", 20f, ui.fg, true)
        val body = tv("", 16f, ui.fg)
        card.put(title)
        card.put(body, 10)
        col.put(card, 16)

        val prev = ui.btn("上一步")
        val next = ui.btn("下一步", true)
        val row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        val lp = { LinearLayout.LayoutParams(0, wc, 1f).apply { leftMargin = dp(3); rightMargin = dp(3) } }
        row.addView(prev, lp())
        row.addView(next, lp())
        col.put(row, 16)
        val skip = ui.btn("跳过教程")
        col.put(skip, 10)

        fun render() {
            title.text = steps[i].first
            body.text = steps[i].second
            indicator.text = "第 ${i + 1} / ${steps.size} 步"
            prev.visibility = if (i == 0) View.INVISIBLE else View.VISIBLE
            next.text = if (i == steps.lastIndex) "完成" else "下一步"
        }

        fun finish() {
            prefs.edit().putBoolean("tutorialSeen", true).apply()
            close()
            onDone()
        }
        prev.setOnClickListener { if (i > 0) { i--; render() } }
        next.setOnClickListener { if (i < steps.lastIndex) { i++; render() } else finish() }
        skip.setOnClickListener { finish() }
        render()
    }
}
