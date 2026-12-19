package com.example.mediagen

import android.Manifest
import android.animation.ObjectAnimator
import android.graphics.drawable.GradientDrawable
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.biometrics.BiometricPrompt
import android.media.MediaRecorder
import android.os.Build
import android.os.CancellationSignal
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

data class Cfg(
    val name: String,
    val base: String,
    val key: String,
    val model: String,
    val mode: String,
    val imgPath: String,
    val vidPath: String,
    val chatPath: String,
    val audioPath: String,
    val voice: String
)

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var spinner: Spinner
    private lateinit var baseEt: EditText
    private lateinit var keyEt: EditText
    private lateinit var modelEt: AutoCompleteTextView
    private lateinit var imgRb: RadioButton
    private lateinit var videoRb: RadioButton
    private lateinit var textRb: RadioButton
    private lateinit var audioRb: RadioButton
    private lateinit var voiceEt: EditText
    private lateinit var chatPathEt: EditText
    private lateinit var audioPathEt: EditText
    private lateinit var guide: Guide
    private lateinit var pages: List<ScrollView>
    private var curPage = 0
    private lateinit var tabInd: View
    private val tabTexts = mutableListOf<TextView>()
    private var tabW = 0
    private lateinit var historyBox: LinearLayout
    private lateinit var updateTv: TextView
    private lateinit var updater: Updater
    private lateinit var stage: FrameLayout
    private lateinit var sttRb: RadioButton
    private lateinit var refBox: LinearLayout
    private lateinit var refTv: TextView
    private lateinit var sttBox: LinearLayout
    private lateinit var sttTv: TextView
    private lateinit var recBtn: Button
    private var refImg: String? = null
    private var refBytes: ByteArray? = null
    private var audioBytes: ByteArray? = null
    private var audioName = ""
    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private val activeVideos = AtomicInteger(0)
    private var lockOverlay: FrameLayout? = null
    private var inFg = true
    private lateinit var convoCb: CheckBox
    private lateinit var batchCb: CheckBox
    private val history = JSONArray()
    private val logs = ArrayList<String>()
    private var player: MediaPlayer? = null
    private lateinit var promptEt: EditText
    private lateinit var imgPathEt: EditText
    private lateinit var vidPathEt: EditText
    private lateinit var testTv: TextView
    private lateinit var resultsBox: LinearLayout
    private lateinit var ui: Ui
    private val chips = mutableListOf<TextView>()

    private val profiles = mutableListOf<Cfg>()
    private var spinnerPos = 0

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun w() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        .apply { leftMargin = dp(3); rightMargin = dp(3) }
    private fun pathOf(p: String, def: String) = if (p.isEmpty()) def else if (p.startsWith("/")) p else "/$p"

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        when (prefs.getInt("themeMode", 0)) {
            1 -> setTheme(android.R.style.Theme_DeviceDefault_Light)
            2 -> setTheme(android.R.style.Theme_DeviceDefault)
        }
        super.onCreate(savedInstanceState)
        ui = Ui(this, prefs.getInt("seed", 0xFF4F7CFF.toInt()), prefs.getInt("themeMode", 0))
        actionBar?.hide()

        stage = FrameLayout(this).apply { background = ui.bg() }
        ui.addBlobs(stage)
        fun newPage(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(120))
        }
        val r1 = newPage()
        val r2 = newPage()
        val r3 = newPage()
        var root = r1
        pages = listOf(r1, r2, r3).map { r ->
            ScrollView(this).apply {
                isVerticalScrollBarEnabled = false
                addView(r)
            }
        }
        pages.forEachIndexed { i, p ->
            stage.addView(p)
            p.visibility = if (i == 0) View.VISIBLE else View.GONE
        }
        setContentView(stage)
        buildTabBar()
        ui.setupWindow(this)
        guide = Guide(this, ui, prefs, stage)

        fun <T : View> LinearLayout.put(v: T, top: Int = 0): T {
            addView(
                v,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(top) }
            )
            return v
        }

        fun card(title: String): LinearLayout {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ui.glass(24)
                setPadding(dp(16), dp(14), dp(16), dp(16))
            }
            c.put(TextView(this).apply {
                text = title
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ui.fgSub)
            })
            root.put(c, 14)
            return c
        }

        root.put(TextView(this).apply {
            text = "汐境 · MediaGen"
            textSize = 30f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ui.fg)
        }, 4)
        root.put(TextView(this).apply {
            text = "文本 · 图片 · 视频 · 语音，一个入口"
            textSize = 13f
            setTextColor(ui.fgSub)
        }, 2)

        // 已保存的配置
        val cp = card("已保存的配置（可保存多套，随时切换）")
        spinner = cp.put(Spinner(this).apply {
            background = ui.input()
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }, 10)
        val prow = cp.put(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }, 10)
        prow.addView(ui.btn("保存当前配置").apply { setOnClickListener { saveProfileDialog() } }, w())
        prow.addView(ui.btn("删除所选").apply { setOnClickListener { deleteProfile() } }, w())

        // 服务商：预设 + 地址 + Key
        val cs = card("服务商（点选预设自动填地址，也可自己填）")
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        PRESETS.forEachIndexed { i, p ->
            val ch = ui.chip(p.name)
            ch.setOnClickListener { selectPreset(i) }
            chipRow.addView(
                ch,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(8) }
            )
            chips.add(ch)
        }
        cs.put(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
        }, 10)
        baseEt = cs.put(EditText(this).apply {
            hint = "API 地址，例如 https://api.openai.com/v1"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            ui.styleInput(this)
            setText(prefs.getString("base", ""))
        }, 12)
        keyEt = cs.put(EditText(this).apply {
            hint = "API Key / Token"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            ui.styleInput(this)
            setText(prefs.getString("key", ""))
        }, 8)
        cs.put(ui.btn("拉取模型（同时测试联通）", true).apply { setOnClickListener { testConnection() } }, 12)
        testTv = cs.put(TextView(this).apply {
            textSize = 13f
            setTextColor(ui.fgSub)
            setPadding(0, dp(8), 0, 0)
        })

        // 生成
        val cg = card("生成")
        modelEt = cg.put(AutoCompleteTextView(this).apply {
            hint = "模型名：点击展开快捷选择，也可手动输入"
            isSingleLine = true
            threshold = 0
            ui.styleInput(this)
            setText(prefs.getString("model", ""), false)
            setOnClickListener { if (adapter != null) showDropDown() }
            onFocusChangeListener = View.OnFocusChangeListener { _, focused ->
                if (focused && adapter != null) showDropDown()
            }
        }, 10)
        textRb = RadioButton(this).apply { text = "文本"; id = View.generateViewId(); setTextColor(ui.fg) }
        imgRb = RadioButton(this).apply { text = "图片"; id = View.generateViewId(); setTextColor(ui.fg) }
        videoRb = RadioButton(this).apply { text = "视频"; id = View.generateViewId(); setTextColor(ui.fg) }
        audioRb = RadioButton(this).apply { text = "语音"; id = View.generateViewId(); setTextColor(ui.fg) }
        sttRb = RadioButton(this).apply { text = "转写"; id = View.generateViewId(); setTextColor(ui.fg) }
        val modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            addView(textRb)
            addView(imgRb)
            addView(videoRb)
            addView(audioRb)
            addView(sttRb)
        }
        cg.put(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(modeGroup)
        }, 8)
        setMode(prefs.getString("mode", "image") ?: "image")
        voiceEt = cg.put(EditText(this).apply {
            hint = "音色（语音模式用，如 alloy；各服务商名称不同）"
            isSingleLine = true
            ui.styleInput(this)
            setText(prefs.getString("voice", ""))
        }, 8)
        promptEt = cg.put(EditText(this).apply {
            hint = "描述你想生成的内容"
            minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            ui.styleInput(this)
            setText(prefs.getString("prompt", ""))
        }, 8)
        cg.put(ui.btn("✨ 优化提示词（用文本模型润色）").apply { setOnClickListener { optimizePrompt() } }, 8)
        refBox = cg.put(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }, 8)
        val refRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        refRow.addView(ui.btn("选择参考图").apply { setOnClickListener { pick("image/*", 101) } }, w())
        refRow.addView(ui.btn("清除参考图").apply {
            setOnClickListener {
                refImg = null
                refBytes = null
                refTv.text = "未选择参考图（图生图 / 图生视频用）"
            }
        }, w())
        refBox.addView(refRow)
        refTv = TextView(this).apply {
            text = "未选择参考图（图生图 / 图生视频用）"
            textSize = 12f
            setTextColor(ui.fgSub)
        }
        refBox.addView(refTv)
        sttBox = cg.put(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }, 8)
        val sttRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sttRow.addView(ui.btn("选音频文件").apply { setOnClickListener { pick("audio/*", 102) } }, w())
        recBtn = ui.btn("● 录音").apply { setOnClickListener { toggleRecord() } }
        sttRow.addView(recBtn, w())
        sttBox.addView(sttRow)
        sttTv = TextView(this).apply {
            text = "转写：选一个音频文件，或现场录一段"
            textSize = 12f
            setTextColor(ui.fgSub)
        }
        sttBox.addView(sttTv)
        convoCb = CheckBox(this).apply { text = "连续对话（文本模式保留上下文）"; setTextColor(ui.fg) }
        batchCb = CheckBox(this).apply { text = "批量：每行一条提示词，各生成一次"; setTextColor(ui.fg) }
        cg.put(convoCb, 8)
        cg.put(batchCb)
        cg.put(ui.btn("生成（可连续点，多个任务同时进行）", true).apply { setOnClickListener { runGenerate() } }, 12)
        val tools = cg.put(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }, 8)
        tools.addView(ui.btn("提示词库").apply { setOnClickListener { promptLibrary() } }, w())
        tools.addView(ui.btn("多配置对比").apply { setOnClickListener { compareDialog() } }, w())
        modeGroup.setOnCheckedChangeListener { _, _ -> onModeChanged() }
        onModeChanged()

        // ===== 第二页：任务与历史 =====
        root = r2
        root.put(TextView(this).apply {
            text = "任务与历史"
            textSize = 30f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ui.fg)
        }, 4)
        root.put(TextView(this).apply {
            text = "点「生成」后会自动来到这里"
            textSize = 13f
            setTextColor(ui.fgSub)
        }, 2)
        root.put(TextView(this).apply {
            text = "任务结果（最新在最上面）"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ui.fgSub)
            setPadding(dp(4), 0, 0, 0)
        }, 14)
        resultsBox = root.put(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL })
        val chist = card("历史记录（最近 10 条，点开可重新生成）")
        historyBox = chist.put(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }, 8)
        val hrow = chist.put(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }, 10)
        hrow.addView(ui.btn("搜索全部历史").apply { setOnClickListener { historyDialog() } }, w())
        hrow.addView(ui.btn("清空历史").apply {
            setOnClickListener {
                prefs.edit().remove("hist").apply()
                refreshHistory()
            }
        }, w())

        // ===== 第三页：我的（个人主页 / 设置 / 更新）=====
        root = r3
        root.put(TextView(this).apply {
            text = "我的"
            textSize = 30f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ui.fg)
        }, 4)
        val cpf = card("个人主页")
        val prow0 = cpf.put(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }, 10)
        val av = ImageView(this)
        av.setImageResource(R.drawable.cover)
        prow0.addView(av, LinearLayout.LayoutParams(dp(72), dp(72)))
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        info.addView(TextView(this).apply {
            text = "汐渊_lvp"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ui.fg)
        })
        info.addView(TextView(this).apply {
            text = "全平台同名"
            textSize = 13f
            setTextColor(ui.fgSub)
        })
        info.addView(TextView(this).apply {
            text = "汐境 · MediaGen v${BuildConfig.VERSION_NAME}（构建 ${BuildConfig.VERSION_CODE}）"
            textSize = 12f
            setTextColor(ui.fgSub)
        })
        prow0.addView(info)
        val prow1 = cpf.put(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }, 12)
        prow1.addView(ui.btn("欢迎页 / 主题色").apply { setOnClickListener { replaySplash() } }, w())
        prow1.addView(ui.btn("使用教程").apply { setOnClickListener { guide.tutorial {} } }, w())
        cpf.put(TextView(this).apply {
            text = "想改全局主题色或重看欢迎页，点「欢迎页 / 主题色」；想重看教程，点「使用教程」。"
            textSize = 12f
            setTextColor(ui.fgSub)
        }, 8)

        val cu = card("软件更新（每次打开会自动检查）")
        updateTv = cu.put(TextView(this).apply {
            text = "当前版本 v${BuildConfig.VERSION_NAME}"
            textSize = 14f
            setTextColor(ui.fg)
        }, 8)
        cu.put(ui.btn("立即检查更新", true).apply { setOnClickListener { updater.check(false) } }, 10)
        paramEt(cu, "ghrepo", "GitHub 仓库 owner/name（留空则用打包时的仓库）")
        paramEt(cu, "ghproxy", "下载加速前缀（可选）")

        // 参数与设置
        val cm = card("参数与设置（都是可选项）")
        cm.put(TextView(this).apply { text = "界面模式"; textSize = 13f; setTextColor(ui.fgSub) }, 10)
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("跟随系统", "浅色", "深色").forEachIndexed { i, n ->
            val ch = ui.chip(n)
            ui.styleChip(ch, prefs.getInt("themeMode", 0) == i)
            ch.setOnClickListener {
                prefs.edit().putInt("themeMode", i).apply()
                persist()
                recreate()
            }
            modeRow.addView(
                ch,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(8) }
            )
        }
        cm.put(modeRow, 8)
        paramEt(cm, "sys", "系统提示词（文本模式，可选）", true)
        paramEt(cm, "size", "图片尺寸，如 1024x1024")
        paramEt(cm, "vsize", "视频尺寸，如 1280x720")
        paramEt(cm, "duration", "视频时长（秒）")
        paramEt(cm, "temp", "文本温度，如 0.7")
        paramEt(cm, "maxtok", "文本最大输出长度（token）")
        paramEt(cm, "count", "每次点生成，同时开几个任务（默认 1，最多 8）")
        paramEt(cm, "timeout", "请求超时（秒，默认 180）")
        paramEt(cm, "retry", "失败自动重试次数（默认 0，最多 5）")
        paramEt(cm, "optmodel", "提示词优化用的文本模型名（用当前服务商）")
        paramEt(cm, "ttsmodel", "朗读用的语音模型名（用当前服务商）")
        paramEt(cm, "sttpath", "转写接口路径（默认 /audio/transcriptions）")
        paramEt(cm, "imgkey", "参考图字段名（默认 image，部分服务商用 image_url）")
        val lockCb = CheckBox(this).apply {
            text = "应用锁（离开 30 秒后需指纹或锁屏密码）"
            setTextColor(ui.fg)
            isChecked = prefs.getBoolean("applock", false)
        }
        lockCb.setOnCheckedChangeListener { b, on ->
            if (on && !prefs.getBoolean("applock", false)) {
                authenticate("开启应用锁") { ok ->
                    if (ok) {
                        prefs.edit().putBoolean("applock", true).apply()
                    } else {
                        b.isChecked = false
                    }
                }
            } else if (!on) {
                prefs.edit().putBoolean("applock", false).apply()
            }
        }
        cm.put(lockCb, 10)
        val t1 = cm.put(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }, 12)
        t1.addView(ui.btn("清空对话上下文").apply {
            setOnClickListener {
                synchronized(history) { while (history.length() > 0) history.remove(0) }
                toast("已清空")
            }
        }, w())
        t1.addView(ui.btn("请求日志").apply { setOnClickListener { logDialog() } }, w())
        val t2 = cm.put(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }, 8)
        t2.addView(ui.btn("导出配置").apply { setOnClickListener { exportCfg() } }, w())
        t2.addView(ui.btn("导入配置").apply { setOnClickListener { importDialog() } }, w())

        // 高级
        val ca = card("高级 · 接口路径（一般不用改，用于适配中转服务）")
        imgPathEt = ca.put(EditText(this).apply {
            hint = "/images/generations"
            isSingleLine = true
            ui.styleInput(this)
            setText(prefs.getString("imgPath", ""))
        }, 10)
        vidPathEt = ca.put(EditText(this).apply {
            hint = "/videos"
            isSingleLine = true
            ui.styleInput(this)
            setText(prefs.getString("vidPath", ""))
        }, 8)
        chatPathEt = ca.put(EditText(this).apply {
            hint = "/chat/completions"
            isSingleLine = true
            ui.styleInput(this)
            setText(prefs.getString("chatPath", ""))
        }, 8)
        audioPathEt = ca.put(EditText(this).apply {
            hint = "/audio/speech"
            isSingleLine = true
            ui.styleInput(this)
            setText(prefs.getString("audioPath", ""))
        }, 8)


        // 配置列表
        loadProfiles()
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (pos == spinnerPos) return
                spinnerPos = pos
                val c = profiles.getOrNull(pos - 1) ?: return
                applyCfg(c)
                prefs.edit().putString("last", c.name).apply()
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        refreshSpinner(prefs.getString("last", null))
        syncChips()
        setModels(hintsFor(baseEt.text.toString()))
        if (prefs.getBoolean("pendingSplash", true)) guide.splash { afterSplash() }
        refreshHistory()
        updater = Updater(this, prefs) { msg -> runOnUiThread { updateTv.text = msg } }
        if (!updater.resumePending()) updater.check(true)
    }

    // ---------- 工具：参数 / 列表 / 复制 / 日志 ----------
    private fun pf(k: String): String = (prefs.getString(k, "") ?: "").trim()

    private fun timeoutMs(): Int = ((pf("timeout").toIntOrNull() ?: 180).coerceIn(10, 900)) * 1000

    private fun copy(t: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("t", t))
    }

    private fun loadList(k: String): MutableList<String> {
        val a = try { JSONArray(prefs.getString(k, "[]")) } catch (_: Exception) { JSONArray() }
        return MutableList(a.length()) { a.optString(it) }
    }

    private fun saveList(k: String, l: List<String>) {
        prefs.edit().putString(k, JSONArray(l).toString()).apply()
    }

    private fun paramEt(parent: LinearLayout, key: String, hint: String, multi: Boolean = false): EditText {
        val e = EditText(this)
        e.hint = hint
        if (multi) e.minLines = 2 else e.isSingleLine = true
        ui.styleInput(e)
        e.setText(prefs.getString(key, ""))
        e.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                prefs.edit().putString(key, s.toString()).apply()
            }

            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        parent.addView(
            e,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        )
        return e
    }

    private fun logReq(method: String, url: String, body: String?, code: Int, resp: String) {
        synchronized(logs) {
            val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            logs.add("$t $method $url -> $code\n请求：${(body ?: "").take(300)}\n返回：${resp.take(500)}")
            while (logs.size > 60) logs.removeAt(0)
        }
    }

    private fun logDialog() {
        val tv = TextView(this).apply {
            setTextIsSelectable(true)
            textSize = 12f
            setPadding(dp(16), dp(8), dp(16), dp(8))
            text = synchronized(logs) {
                if (logs.isEmpty()) "还没有请求记录" else logs.reversed().joinToString("\n\n")
            }
        }
        AlertDialog.Builder(this)
            .setTitle("请求日志（最近 60 条，不含 Key）")
            .setView(ScrollView(this).apply { addView(tv) })
            .setPositiveButton("复制") { _, _ -> copy(tv.text.toString()) }
            .setNeutralButton("清空") { _, _ -> synchronized(logs) { logs.clear() } }
            .setNegativeButton("关闭", null)
            .show()
    }

    // ---------- 提示词库 ----------
    private fun promptLibrary() {
        val arr = loadList("plib")
        val b = AlertDialog.Builder(this).setTitle("提示词库（点一条插入）")
        if (arr.isEmpty()) {
            b.setMessage("还没有收藏。写好提示词后点「收藏当前」。")
        } else {
            b.setItems(arr.map { it.take(60) }.toTypedArray()) { _, i -> promptEt.setText(arr[i]) }
        }
        b.setPositiveButton("收藏当前") { _, _ ->
            val p = promptEt.text.toString().trim()
            if (p.isNotEmpty() && p !in arr) {
                arr.add(0, p)
                saveList("plib", arr)
                toast("已收藏")
            }
        }
        if (arr.isNotEmpty()) {
            b.setNeutralButton("删除一条") { _, _ ->
                AlertDialog.Builder(this).setTitle("删除哪一条？")
                    .setItems(arr.map { it.take(60) }.toTypedArray()) { _, i ->
                        arr.removeAt(i)
                        saveList("plib", arr)
                        toast("已删除")
                    }.show()
            }
        }
        b.setNegativeButton("关闭", null).show()
    }

    // ---------- 历史记录 ----------
    private fun addHistory(cfg: Cfg, prompt: String, out: String) {
        synchronized(this) {
            val arr = try { JSONArray(prefs.getString("hist", "[]")) } catch (_: Exception) { JSONArray() }
            val o = JSONObject()
                .put("t", SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date()))
                .put("mode", cfg.mode).put("model", cfg.model)
                .put("prompt", prompt).put("out", out.take(4000))
            val na = JSONArray().put(o)
            for (i in 0 until minOf(arr.length(), 99)) na.put(arr.getJSONObject(i))
            prefs.edit().putString("hist", na.toString()).apply()
        }
        runOnUiThread { if (::historyBox.isInitialized) refreshHistory() }
    }

    private fun historyDialog() {
        val arr = try { JSONArray(prefs.getString("hist", "[]")) } catch (_: Exception) { JSONArray() }
        val items = (0 until arr.length()).map { arr.getJSONObject(it) }
        if (items.isEmpty()) {
            toast("还没有历史记录")
            return
        }
        fun label(o: JSONObject) =
            "${o.optString("t")} ${modeName(o.optString("mode"))}·${o.optString("model")}\n${o.optString("prompt").take(60)}"
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
        }
        val search = EditText(this).apply {
            hint = "搜索提示词或结果"
            isSingleLine = true
        }
        val lv = ListView(this)
        var cur: List<JSONObject> = items
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, ArrayList(cur.map { label(it) }))
        lv.adapter = adapter
        box.addView(search)
        box.addView(lv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(360)))
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim()
                cur = items.filter { q.isEmpty() || (label(it) + it.optString("out")).contains(q, true) }
                adapter.clear()
                adapter.addAll(cur.map { label(it) })
            }

            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        val dlg = AlertDialog.Builder(this)
            .setTitle("历史记录")
            .setView(box)
            .setNeutralButton("清空") { _, _ ->
                prefs.edit().remove("hist").apply()
                toast("已清空")
            }
            .setNegativeButton("关闭", null)
            .create()
        lv.setOnItemClickListener { _, _, pos, _ ->
            historyDetail(cur[pos])
            dlg.dismiss()
        }
        dlg.show()
    }

    private fun historyDetail(o: JSONObject) {
        val out = o.optString("out")
        AlertDialog.Builder(this)
            .setTitle("${modeName(o.optString("mode"))} · ${o.optString("model")}")
            .setMessage(
                "提示词：${o.optString("prompt")}\n\n" +
                    if (out.isEmpty()) "（图片/语音的文件本身不在历史里保存）" else "结果：$out"
            )
            .setPositiveButton("重新生成") { _, _ ->
                promptEt.setText(o.optString("prompt"))
                modelEt.setText(o.optString("model"), false)
                setMode(o.optString("mode"))
                runGenerate()
            }
            .setNeutralButton("复制结果") { _, _ -> copy(if (out.isEmpty()) o.optString("prompt") else out) }
            .setNegativeButton("关闭", null)
            .show()
    }

    // ---------- 多配置对比 ----------
    private fun compareDialog() {
        if (profiles.isEmpty()) {
            toast("先保存至少一套配置，再来对比")
            return
        }
        val names = profiles.map { it.name }.toTypedArray()
        val checked = BooleanArray(names.size)
        AlertDialog.Builder(this)
            .setTitle("选择要对比的配置（同一提示词，当前类型）")
            .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
            .setPositiveButton("开始对比") { _, _ ->
                val prompt = promptEt.text.toString().trim()
                if (prompt.isEmpty()) {
                    toast("先写好提示词")
                } else {
                    val m = curMode()
                    names.indices.filter { checked[it] }.forEach { i -> launchTask(profiles[i].copy(mode = m), prompt) }
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- 配置导出 / 导入 ----------
    private fun exportCfg() {
        val o = JSONObject().put("app", "MediaGen")
            .put("profiles", try { JSONArray(prefs.getString("profiles", "[]")) } catch (_: Exception) { JSONArray() })
            .put("plib", JSONArray(loadList("plib")))
        copy(o.toString())
        toast("配置已复制到剪贴板（含 Key，请妥善保管）")
    }

    private fun importDialog() {
        val et = EditText(this).apply {
            hint = "粘贴导出的配置文本"
            minLines = 4
            ui.styleInput(this)
        }
        AlertDialog.Builder(this)
            .setTitle("导入配置")
            .setView(et)
            .setPositiveButton("导入") { _, _ ->
                try {
                    val o = JSONObject(et.text.toString().trim())
                    val old = JSONArray(prefs.getString("profiles", "[]"))
                    val inc = o.getJSONArray("profiles")
                    val names = HashSet<String>()
                    for (i in 0 until inc.length()) names.add(inc.getJSONObject(i).optString("name"))
                    val merged = JSONArray()
                    for (i in 0 until old.length()) {
                        if (old.getJSONObject(i).optString("name") !in names) merged.put(old.get(i))
                    }
                    for (i in 0 until inc.length()) merged.put(inc.get(i))
                    prefs.edit().putString("profiles", merged.toString()).apply()
                    val lib = loadList("plib")
                    o.optJSONArray("plib")?.let {
                        for (i in 0 until it.length()) {
                            val p = it.optString(i)
                            if (p !in lib) lib.add(p)
                        }
                    }
                    saveList("plib", lib)
                    loadProfiles()
                    refreshSpinner(prefs.getString("last", null))
                    toast("已导入 ${inc.length()} 套配置")
                } catch (e: Exception) {
                    toast("格式不对，导入失败")
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- 第二批：参考图 / 转写 / 朗读 / 优化 / 通知 / 应用锁 ----------
    private fun imgKey() = pf("imgkey").ifEmpty { "image" }

    private fun pick(type: String, code: Int) {
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE), code)
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (i >= 0) return c.getString(i)
            }
        }
        return "audio.m4a"
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        thread {
            try {
                val raw = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                if (requestCode == 101) {
                    var bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                    val m = maxOf(bmp.width, bmp.height)
                    if (m > 1280) {
                        val k = 1280f / m
                        bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true)
                    }
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    val jpg = out.toByteArray()
                    refBytes = jpg
                    refImg = "data:image/jpeg;base64," + Base64.encodeToString(jpg, Base64.NO_WRAP)
                    runOnUiThread { refTv.text = "已选参考图：${jpg.size / 1024} KB" }
                } else if (requestCode == 102) {
                    if (raw.size > 25 * 1024 * 1024) {
                        runOnUiThread { toast("音频超过 25MB，请换小一点的文件") }
                    } else {
                        audioBytes = raw
                        audioName = displayName(uri)
                        runOnUiThread { sttTv.text = "已选音频：$audioName（${raw.size / 1024} KB）" }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("读取失败：${e.message}") }
            }
        }
    }

    private fun toggleRecord() {
        if (recorder != null) {
            stopRecord()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 12)
            return
        }
        try {
            val f = File(cacheDir, "rec_${System.currentTimeMillis()}.m4a")
            recorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(f.absolutePath)
                prepare()
                start()
            }
            recFile = f
            recBtn.text = "■ 停止录音"
            sttTv.text = "录音中…"
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            toast("无法录音：${e.message}")
        }
    }

    private fun stopRecord() {
        val r = recorder ?: return
        try { r.stop() } catch (_: Exception) {}
        r.release()
        recorder = null
        recBtn.text = "● 录音"
        recFile?.let {
            audioBytes = it.readBytes()
            audioName = "录音.m4a"
            sttTv.text = "已录音：${it.length() / 1024} KB"
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 12 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) toggleRecord()
    }

    private fun multipart(
        cfg: Cfg, url: String, fields: Map<String, String>,
        fileField: String, fileName: String, fileType: String, data: ByteArray
    ): Pair<Int, String> {
        val bd = "----MG${System.nanoTime()}"
        val out = ByteArrayOutputStream()
        fun w(s: String) = out.write(s.toByteArray())
        for ((k, v) in fields) w("--$bd\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n")
        w("--$bd\r\nContent-Disposition: form-data; name=\"$fileField\"; filename=\"$fileName\"\r\nContent-Type: $fileType\r\n\r\n")
        out.write(data)
        w("\r\n--$bd--\r\n")
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 20000
        c.readTimeout = timeoutMs()
        c.doOutput = true
        c.setRequestProperty("Authorization", "Bearer ${cfg.key}")
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$bd")
        c.outputStream.use { it.write(out.toByteArray()) }
        val code = c.responseCode
        val text = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        c.disconnect()
        logReq("POST", url, "(multipart $fileField ${data.size}B)", code, text)
        return Pair(code, text)
    }

    private fun speak(cfg: Cfg, text: String) {
        val m = pf("ttsmodel")
        if (m.isEmpty()) {
            toast("先在「参数与设置」里填朗读用的语音模型")
            return
        }
        toast("合成中…")
        thread {
            try {
                val body = JSONObject().put("model", m).put("input", text.take(4000))
                    .put("voice", cfg.voice.ifEmpty { "alloy" }).toString()
                val (code, bytes, type) = reqBin(cfg, "POST", cfg.base + pathOf(cfg.audioPath, "/audio/speech"), body)
                if (code !in 200..299) {
                    runOnUiThread { toast("朗读失败 HTTP $code") }
                    return@thread
                }
                if (type.contains("json")) {
                    runOnUiThread { toast("该服务返回的不是音频流，暂不支持朗读") }
                    return@thread
                }
                val f = File(cacheDir, "say_${System.nanoTime()}.audio")
                f.writeBytes(bytes)
                playFile(f.absolutePath)
            } catch (e: Exception) {
                runOnUiThread { toast("朗读失败：${e.message}") }
            }
        }
    }

    private fun optimizePrompt() {
        val cfg = readCfg(currentName() ?: "")
        val m = pf("optmodel")
        val p = promptEt.text.toString().trim()
        if (cfg.base.isEmpty() || cfg.key.isEmpty()) {
            toast("先填 API 地址和 Key")
            return
        }
        if (m.isEmpty()) {
            toast("先在「参数与设置」里填提示词优化用的文本模型")
            return
        }
        if (p.isEmpty()) {
            toast("先写一点提示词")
            return
        }
        val sys = when (curMode()) {
            "text" -> "你是提示词优化助手。把用户的问题改写得更清晰、具体、可执行，保持原意和语言，只输出改写后的内容。"
            "video" -> "你是视频生成提示词专家。把用户的描述扩写成细节丰富的视频提示词：主体、动作、镜头运动、光线、风格。保持原意，只输出提示词本身。"
            else -> "你是图像生成提示词专家。把用户的描述扩写成细节丰富的画面提示词：主体、环境、构图、光线、风格、质感。保持原意，只输出提示词本身。"
        }
        toast("优化中…")
        thread {
            try {
                val msgs = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", sys))
                    .put(JSONObject().put("role", "user").put("content", p))
                val body = JSONObject().put("model", m).put("messages", msgs).toString()
                val (code, text) = req(cfg, "POST", cfg.base + pathOf(cfg.chatPath, "/chat/completions"), body)
                if (code !in 200..299) {
                    runOnUiThread { toast("优化失败 HTTP $code") }
                    return@thread
                }
                val out = JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optString("content").orEmpty().trim()
                runOnUiThread {
                    if (out.isEmpty()) {
                        toast("没有拿到结果")
                    } else {
                        promptEt.setText(out)
                        toast("已替换为优化后的提示词（原文可在历史里找回）")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("优化失败：${e.message}") }
            }
        }
    }

    private fun videoStarted() {
        if (activeVideos.getAndIncrement() == 0) {
            if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("askedNotif", false)) {
                prefs.edit().putBoolean("askedNotif", true).apply()
                runOnUiThread { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 13) }
            }
            try { startForegroundService(Intent(this, KeepAliveService::class.java)) } catch (_: Exception) {}
        }
    }

    private fun videoEnded(title: String) {
        if (activeVideos.decrementAndGet() <= 0) {
            activeVideos.set(0)
            stopService(Intent(this, KeepAliveService::class.java))
        }
        if (!inFg) notifyDone("视频任务已结束", title)
    }

    private fun notifyDone(head: String, body: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("done", "任务完成", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(
                (System.currentTimeMillis() % 100000).toInt() + 100,
                Notification.Builder(this, "done")
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(head).setContentText(body)
                    .setContentIntent(pi).setAutoCancel(true).build()
            )
        } catch (_: Exception) {}
    }

    @Suppress("DEPRECATION")
    private fun authenticate(title: String, cb: (Boolean) -> Unit) {
        try {
            val p = BiometricPrompt.Builder(this).setTitle(title).setDeviceCredentialAllowed(true).build()
            p.authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { cb(true) }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    toast("验证未通过：$errString")
                    cb(false)
                }
            })
        } catch (e: Exception) {
            toast("此设备无法使用应用锁：${e.message}")
            cb(false)
        }
    }

    private fun showLock() {
        if (lockOverlay != null) return
        val o = FrameLayout(this).apply {
            background = ui.bg()
            isClickable = true
            elevation = dp(40).toFloat()
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
        }
        col.addView(TextView(this).apply {
            text = "汐境 已锁定"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ui.fg)
            gravity = Gravity.CENTER
        })
        col.addView(
            ui.btn("解锁", true).apply { setOnClickListener { tryUnlock() } },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(24) }
        )
        o.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        stage.addView(o, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        lockOverlay = o
        tryUnlock()
    }

    private fun tryUnlock() {
        authenticate("解锁 汐境") { ok ->
            if (ok) {
                lockOverlay?.let { stage.removeView(it) }
                lockOverlay = null
                prefs.edit().putLong("lastActive", System.currentTimeMillis()).apply()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        inFg = true
        if (prefs.getBoolean("applock", false) && lockOverlay == null &&
            System.currentTimeMillis() - prefs.getLong("lastActive", 0L) > 30000L
        ) showLock()
    }

    override fun onStop() {
        inFg = false
        prefs.edit().putLong("lastActive", System.currentTimeMillis()).apply()
        super.onStop()
    }

    // ---------- 三页导航：玻璃底栏 + 滑动镜片指示器 ----------
    private fun buildTabBar() {
        val h = dp(60)
        val bar = FrameLayout(this).apply {
            background = ui.glass(30)
            elevation = dp(8).toFloat()
        }
        tabInd = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor((ui.accent and 0x00FFFFFF) or (0x44 shl 24))
                setStroke(dp(1), 0x77FFFFFF)
            }
        }
        bar.addView(tabInd, FrameLayout.LayoutParams(dp(60), h - dp(10)).apply {
            topMargin = dp(5)
            leftMargin = dp(5)
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("✨ 生成", "🗂 任务", "👤 我的").forEachIndexed { i, n ->
            val tv = TextView(this).apply {
                text = n
                textSize = 15f
                gravity = Gravity.CENTER
                setOnClickListener { switchPage(i) }
            }
            tabTexts.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(0, h, 1f))
        }
        bar.addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, h))
        stage.addView(
            bar,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, h, Gravity.BOTTOM)
                .apply { setMargins(dp(24), 0, dp(24), dp(18)) }
        )
        bar.post {
            tabW = bar.width / 3
            tabInd.layoutParams = (tabInd.layoutParams as FrameLayout.LayoutParams).apply { width = tabW - dp(10) }
            tabInd.translationX = (curPage * tabW).toFloat()
        }
        styleTabs()
    }

    private fun styleTabs() {
        tabTexts.forEachIndexed { i, tv ->
            tv.setTextColor(if (i == curPage) ui.fg else ui.fgSub)
            tv.setTypeface(null, if (i == curPage) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun switchPage(i: Int) {
        if (i == curPage) return
        val old = curPage
        curPage = i
        styleTabs()
        val dir = if (i > old) 1 else -1
        pages.forEachIndexed { k, p ->
            p.animate().cancel()
            if (k != i && k != old) p.visibility = View.GONE
        }
        val to = pages[i]
        val from = pages[old]
        val shift = dp(40).toFloat()
        to.visibility = View.VISIBLE
        to.alpha = 0f
        to.translationX = dir * shift
        to.animate().alpha(1f).translationX(0f).setDuration(340).setInterpolator(DecelerateInterpolator()).start()
        from.animate().alpha(0f).translationX(-dir * shift).setDuration(220).withEndAction {
            if (from !== pages[curPage]) from.visibility = View.GONE
            from.alpha = 1f
            from.translationX = 0f
        }.start()
        // 镜片：弹性滑动 + 横向拉伸再回弹（液态手感）
        ObjectAnimator.ofFloat(tabInd, View.TRANSLATION_X, (i * tabW).toFloat()).apply {
            duration = 480
            interpolator = OvershootInterpolator(1.1f)
            start()
        }
        ObjectAnimator.ofFloat(tabInd, View.SCALE_X, 1f, 1.22f, 1f).apply {
            duration = 480
            interpolator = DecelerateInterpolator()
            start()
        }
        if (i == 1) refreshHistory()
    }

    override fun onBackPressed() {
        if (curPage != 0) switchPage(0) else super.onBackPressed()
    }

    private fun refreshHistory() {
        historyBox.removeAllViews()
        val arr = try { JSONArray(prefs.getString("hist", "[]")) } catch (_: Exception) { JSONArray() }
        if (arr.length() == 0) {
            historyBox.addView(TextView(this).apply {
                text = "还没有历史记录"
                textSize = 13f
                setTextColor(ui.fgSub)
            })
            return
        }
        for (i in 0 until minOf(arr.length(), 10)) {
            val o = arr.getJSONObject(i)
            val row = TextView(this).apply {
                text = "${o.optString("t")}  ${modeName(o.optString("mode"))} · ${o.optString("model")}\n${o.optString("prompt").take(50)}"
                textSize = 13f
                setTextColor(ui.fg)
                background = ui.input()
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener { historyDetail(o) }
            }
            historyBox.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            )
        }
    }

    // ---------- 欢迎页 / 教程入口 ----------
    private fun replaySplash() {
        prefs.edit().putBoolean("pendingSplash", true).apply()
        guide.splash { afterSplash() }
    }

    private fun afterSplash() {
        if (!prefs.getBoolean("tutorialSeen", false)) {
            guide.tutorial { toast("想再看欢迎页或教程：底部点「我的」") }
        } else {
            toast("想再看欢迎页或教程：底部点「我的」")
        }
    }

    // ---------- 类型切换 ----------
    private fun setMode(m: String) {
        when (m) {
            "text" -> textRb.isChecked = true
            "video" -> videoRb.isChecked = true
            "audio" -> audioRb.isChecked = true
            "stt" -> sttRb.isChecked = true
            else -> imgRb.isChecked = true
        }
    }

    private fun curMode() = when {
        textRb.isChecked -> "text"
        videoRb.isChecked -> "video"
        audioRb.isChecked -> "audio"
        sttRb.isChecked -> "stt"
        else -> "image"
    }

    private fun modeName(m: String) = when (m) {
        "text" -> "文本"
        "video" -> "视频"
        "audio" -> "语音"
        "stt" -> "转写"
        else -> "图片"
    }

    private fun onModeChanged() {
        val m = curMode()
        voiceEt.visibility = if (m == "audio") View.VISIBLE else View.GONE
        refBox.visibility = if (m == "image" || m == "video") View.VISIBLE else View.GONE
        sttBox.visibility = if (m == "stt") View.VISIBLE else View.GONE
        promptEt.visibility = if (m == "stt") View.GONE else View.VISIBLE
        promptEt.hint = when (m) {
            "text" -> "输入你想问的问题或指令"
            "video" -> "描述想生成的视频"
            "audio" -> "输入要朗读的文字"
            else -> "描述想生成的图片"
        }
    }

    private fun playFile(path: String) {
        runOnUiThread {
            try {
                player?.release()
                player = MediaPlayer().apply {
                    setDataSource(path)
                    prepare()
                    start()
                }
            } catch (e: Exception) {
                toast("播放失败：${e.message}")
            }
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    // ---------- 服务商预设与模型候选 ----------
    private fun setModels(list: List<String>) {
        modelEt.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, ArrayList(list)))
    }

    private fun hintsFor(base: String): List<String> =
        PRESETS.firstOrNull { it.base.isNotEmpty() && base.trim().startsWith(it.base) }?.models ?: emptyList()

    private fun syncChips() {
        val base = baseEt.text.toString().trim()
        val idx = PRESETS.indexOfFirst { it.base.isNotEmpty() && base.startsWith(it.base) }
        val sel = if (idx >= 0) idx else PRESETS.lastIndex
        chips.forEachIndexed { i, tv -> ui.styleChip(tv, i == sel) }
    }

    private fun selectPreset(i: Int) {
        val p = PRESETS[i]
        if (p.base.isNotEmpty()) baseEt.setText(p.base)
        setModels(p.models)
        testTv.text = if (p.models.isEmpty()) "填入 Key 后点「拉取模型」"
        else "已填入地址。可直接用模型框里的常用模型，或点「拉取模型」获取完整列表"
        chips.forEachIndexed { idx, tv -> ui.styleChip(tv, idx == i) }
    }

    // ---------- 配置管理 ----------
    private fun loadProfiles() {
        profiles.clear()
        try {
            val arr = JSONArray(prefs.getString("profiles", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                profiles.add(
                    Cfg(
                        o.optString("name"), o.optString("base"), o.optString("key"),
                        o.optString("model"),
                        o.optString("mode").ifEmpty { if (o.optBoolean("video")) "video" else "image" },
                        o.optString("imgPath"), o.optString("vidPath"),
                        o.optString("chatPath"), o.optString("audioPath"), o.optString("voice")
                    )
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun storeProfiles() {
        val arr = JSONArray()
        for (c in profiles) {
            arr.put(
                JSONObject().put("name", c.name).put("base", c.base).put("key", c.key)
                    .put("model", c.model).put("mode", c.mode)
                    .put("imgPath", c.imgPath).put("vidPath", c.vidPath)
                    .put("chatPath", c.chatPath).put("audioPath", c.audioPath).put("voice", c.voice)
            )
        }
        prefs.edit().putString("profiles", arr.toString()).apply()
    }

    private fun refreshSpinner(select: String?) {
        val names = listOf("当前配置（未保存）") + profiles.map { it.name }
        val idx = if (select == null) 0 else profiles.indexOfFirst { it.name == select } + 1
        spinnerPos = idx
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        spinner.setSelection(idx)
    }

    private fun currentName(): String? =
        if (spinnerPos > 0) profiles.getOrNull(spinnerPos - 1)?.name else null

    private fun readCfg(name: String) = Cfg(
        name,
        baseEt.text.toString().trim().trimEnd('/'),
        keyEt.text.toString().trim(),
        modelEt.text.toString().trim(),
        curMode(),
        imgPathEt.text.toString().trim(),
        vidPathEt.text.toString().trim(),
        chatPathEt.text.toString().trim(),
        audioPathEt.text.toString().trim(),
        voiceEt.text.toString().trim()
    )

    private fun applyCfg(c: Cfg) {
        baseEt.setText(c.base)
        keyEt.setText(c.key)
        modelEt.setText(c.model, false)
        setModels(hintsFor(c.base))
        syncChips()
        setMode(c.mode)
        imgPathEt.setText(c.imgPath)
        vidPathEt.setText(c.vidPath)
        chatPathEt.setText(c.chatPath)
        audioPathEt.setText(c.audioPath)
        voiceEt.setText(c.voice)
        testTv.text = ""
    }

    private fun saveProfileDialog() {
        val et = EditText(this).apply {
            hint = "配置名称，如：智谱免费图片"
            setText(currentName() ?: "")
        }
        AlertDialog.Builder(this)
            .setTitle("保存配置")
            .setView(et)
            .setPositiveButton("保存") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isEmpty()) {
                    toast("名称不能为空")
                } else {
                    val c = readCfg(name)
                    val i = profiles.indexOfFirst { it.name == name }
                    if (i >= 0) profiles[i] = c else profiles.add(c)
                    storeProfiles()
                    prefs.edit().putString("last", name).apply()
                    refreshSpinner(name)
                    toast("已保存")
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun deleteProfile() {
        val name = currentName()
        if (name == null) {
            toast("请先在上方选择一个已保存的配置")
            return
        }
        profiles.removeAll { it.name == name }
        storeProfiles()
        prefs.edit().remove("last").apply()
        refreshSpinner(null)
        toast("已删除")
    }

    private fun persist() {
        prefs.edit()
            .putString("base", baseEt.text.toString().trim())
            .putString("key", keyEt.text.toString().trim())
            .putString("model", modelEt.text.toString().trim())
            .putString("mode", curMode())
            .putString("prompt", promptEt.text.toString())
            .putString("imgPath", imgPathEt.text.toString().trim())
            .putString("vidPath", vidPathEt.text.toString().trim())
            .putString("chatPath", chatPathEt.text.toString().trim())
            .putString("audioPath", audioPathEt.text.toString().trim())
            .putString("voice", voiceEt.text.toString().trim())
            .apply()
    }

    // ---------- 网络工具 ----------
    private fun req(cfg: Cfg, method: String, url: String, body: String? = null): Pair<Int, String> {
        var last: Pair<Int, String> = Pair(0, "")
        val tries = 1 + (pf("retry").toIntOrNull() ?: 0).coerceIn(0, 5)
        for (a in 1..tries) {
            try {
                last = reqOnce(cfg, method, url, body)
                logReq(method, url, body, last.first, last.second)
                if (last.first < 500 && last.first != 429) return last
            } catch (e: Exception) {
                logReq(method, url, body, -1, e.toString())
                if (a == tries) throw e
            }
            if (a < tries) Thread.sleep(1500L * a)
        }
        return last
    }

    private fun reqOnce(cfg: Cfg, method: String, url: String, body: String? = null): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20000
        c.readTimeout = timeoutMs()
        c.setRequestProperty("Authorization", "Bearer ${cfg.key}")
        c.setRequestProperty("Accept", "application/json")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val stream = if (code >= 400) c.errorStream else c.inputStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        return Pair(code, text)
    }

    private fun reqBin(cfg: Cfg, method: String, url: String, body: String?): Triple<Int, ByteArray, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20000
        c.readTimeout = timeoutMs()
        c.setRequestProperty("Authorization", "Bearer ${cfg.key}")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val stream = if (code >= 400) c.errorStream else c.inputStream
        val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
        val type = c.contentType ?: ""
        c.disconnect()
        return Triple(code, bytes, type)
    }

    private fun fetchBytes(cfg: Cfg, url: String, auth: Boolean): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20000
        c.readTimeout = 120000
        if (auth) c.setRequestProperty("Authorization", "Bearer ${cfg.key}")
        return c.inputStream.use { it.readBytes() }
    }

    private fun findUrl(o: Any?): String? {
        if (o is JSONObject) {
            val keys = o.keys().asSequence().toList()
            for (k in keys) {
                val v = o.opt(k)
                if (v is String && k.lowercase().contains("url") && v.startsWith("http")) return v
            }
            for (k in keys) {
                findUrl(o.opt(k))?.let { return it }
            }
        } else if (o is JSONArray) {
            for (i in 0 until o.length()) {
                findUrl(o.opt(i))?.let { return it }
            }
        }
        return null
    }

    // ---------- 测试联通 ----------
    private fun testConnection() {
        persist()
        val cfg = readCfg("")
        if (cfg.base.isEmpty() || cfg.key.isEmpty()) {
            testTv.text = "请先填写 API 地址和 Key"
            return
        }
        testTv.text = "测试中…"
        thread {
            try {
                val (code, text) = req(cfg, "GET", "${cfg.base}/models")
                if (code in 200..299) {
                    val ids = mutableListOf<String>()
                    val arr = JSONObject(text).optJSONArray("data")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                            if (id.isNotEmpty()) ids.add(id)
                        }
                    }
                    ids.sort()
                    runOnUiThread {
                        modelEt.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, ids))
                        testTv.text = "✅ 连通成功，获取到 ${ids.size} 个模型，点模型框选择"
                    }
                } else {
                    runOnUiThread {
                        testTv.text = "❌ HTTP $code：${text.take(200)}\n（有的服务没有模型列表接口，可直接手填模型名）"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { testTv.text = "❌ 无法连接：${e.message}" }
            }
        }
    }

    // ---------- 生成：每次点击都是一个独立任务 ----------
    private fun runGenerate() {
        persist()
        val cfg = readCfg(currentName() ?: "")
        if (cfg.mode == "stt") {
            if (audioBytes == null) {
                toast("先选择音频文件，或录一段音")
                return
            }
            launchTask(cfg, audioName.ifEmpty { "录音" })
            return
        }
        val raw = promptEt.text.toString().trim()
        val prompts = if (batchCb.isChecked) raw.lines().map { it.trim() }.filter { it.isNotEmpty() } else listOf(raw)
        val n = (pf("count").toIntOrNull() ?: 1).coerceIn(1, 8)
        if (prompts.size * n > 20) {
            toast("一次最多 20 个任务，请减少批量条数或数量")
            return
        }
        for (p in prompts) repeat(n) { launchTask(cfg, p) }
    }

    private fun launchTask(cfg: Cfg, prompt: String) {
        if (cfg.base.isEmpty() || cfg.key.isEmpty() || cfg.model.isEmpty() || prompt.isEmpty()) {
            testTv.text = "请填全：API 地址、Key、模型、关键词"
            return
        }
        val prefix = if (cfg.name.isNotEmpty()) "${cfg.name} · " else ""
        val title = "$prefix${cfg.model} · ${modeName(cfg.mode)}：${prompt.take(30)}"
        val t = TaskUi(cfg, prompt, title)
        resultsBox.addView(t.card, 0)
        t.start()
        switchPage(1)
    }

    private inner class TaskUi(private val cfg: Cfg, private val prompt: String, private val title: String) {
        private var dlUrl: String? = null
        private var dlKind = "image"
        private var dlAuth = false
        private var dlBytes: ByteArray? = null
        private var dlText: String? = null
        private var dlFile: File? = null
        private val sttData = audioBytes
        private val sttName = audioName
        private val ref = refImg
        private val refB = refBytes

        val card = LinearLayout(this@MainActivity)
        private val statusTv = TextView(this@MainActivity)
        private val img = ImageView(this@MainActivity)
        private val link = TextView(this@MainActivity)
        private val copyBtn = ui.btn("复制链接")
        private val saveBtn = ui.btn("下载/保存")
        private val playBtn = ui.btn("▶ 播放")
        private val shareBtn = ui.btn("分享")
        private val speakBtn = ui.btn("朗读")
        private val textOut = TextView(this@MainActivity)

        init {
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(12), dp(10), dp(12), dp(10))
            card.background = ui.glass(20)
            card.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }

            card.addView(TextView(this@MainActivity).apply { text = title; textSize = 13f })
            statusTv.textSize = 14f
            statusTv.setPadding(0, dp(6), 0, dp(6))
            statusTv.text = "排队中…"
            card.addView(statusTv)

            textOut.textSize = 15f
            textOut.setTextIsSelectable(true)
            textOut.setTextColor(ui.fg)
            textOut.visibility = View.GONE
            card.addView(textOut)

            img.adjustViewBounds = true
            img.visibility = View.GONE
            card.addView(img)

            link.setTextIsSelectable(true)
            link.visibility = View.GONE
            card.addView(link)

            copyBtn.text = "复制链接"
            copyBtn.visibility = View.GONE
            copyBtn.setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("t", dlText ?: dlUrl ?: ""))
                toast("已复制")
            }
            saveBtn.text = "下载/保存"
            saveBtn.visibility = View.GONE
            saveBtn.setOnClickListener { saveResult() }
            val removeBtn = ui.btn("移除")
            removeBtn.text = "移除"
            removeBtn.setOnClickListener { resultsBox.removeView(card) }

            val row = LinearLayout(this@MainActivity)
            row.orientation = LinearLayout.HORIZONTAL
            playBtn.visibility = View.GONE
            playBtn.setOnClickListener { dlFile?.let { playFile(it.absolutePath) } }
            row.addView(playBtn, w())
            row.addView(copyBtn, w())
            row.addView(saveBtn, w())
            card.addView(row)
            shareBtn.visibility = View.GONE
            shareBtn.setOnClickListener {
                val t = dlText ?: dlUrl
                if (t != null) {
                    startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "分享"
                        )
                    )
                } else {
                    dlBytes?.let { shareMedia(it) }
                }
            }
            speakBtn.visibility = View.GONE
            speakBtn.setOnClickListener { dlText?.let { speak(cfg, it) } }
            val row2 = LinearLayout(this@MainActivity)
            row2.orientation = LinearLayout.HORIZONTAL
            row2.addView(shareBtn, w())
            row2.addView(speakBtn, w())
            row2.addView(removeBtn, w())
            card.addView(row2)
        }

        private fun setStatus(t: String) {
            runOnUiThread { statusTv.text = t }
        }

        fun start() {
            thread {
                try {
                    when (cfg.mode) {
                        "text" -> runText()
                        "stt" -> runStt()
                        "video" -> {
                            videoStarted()
                            try {
                                runVideo()
                            } finally {
                                videoEnded(title)
                            }
                        }
                        "audio" -> runAudio()
                        else -> runImage()
                    }
                } catch (e: Exception) {
                    setStatus("❌ ${e.message}")
                }
            }
        }

        private fun runImage() {
            setStatus("生成中…")
            val bj = JSONObject().put("model", cfg.model).put("prompt", prompt)
            if (pf("size").isNotEmpty()) bj.put("size", pf("size"))
            val path = pathOf(cfg.imgPath, "/images/generations")
            val (code, text) = if (ref != null && refB != null && path.contains("edits")) {
                val f = mutableMapOf("model" to cfg.model, "prompt" to prompt)
                if (pf("size").isNotEmpty()) f["size"] = pf("size")
                multipart(cfg, cfg.base + path, f, "image", "ref.jpg", "image/jpeg", refB)
            } else {
                if (ref != null) bj.put(imgKey(), ref)
                req(cfg, "POST", cfg.base + path, bj.toString())
            }
            if (code !in 200..299) {
                setStatus("❌ HTTP $code：${text.take(300)}")
                return
            }
            val json = JSONObject(text)
            val b64 = json.optJSONArray("data")?.optJSONObject(0)?.optString("b64_json").orEmpty()
            if (b64.isNotEmpty() && b64 != "null") {
                addHistory(cfg, prompt, "")
                showBitmap(Base64.decode(b64, Base64.DEFAULT))
                return
            }
            val url = findUrl(json)
            if (url != null) showUrl(url, "image") else setStatus("❌ 未找到结果：${text.take(300)}")
        }

        private fun runVideo() {
            setStatus("已提交视频任务…")
            val vp = pathOf(cfg.vidPath, "/videos")
            val bj = JSONObject().put("model", cfg.model).put("prompt", prompt)
            if (pf("vsize").isNotEmpty()) bj.put("size", pf("vsize"))
            if (pf("duration").isNotEmpty()) bj.put("seconds", pf("duration"))
            if (ref != null) bj.put(imgKey(), ref)
            val body = bj.toString()
            val (code, text) = req(cfg, "POST", cfg.base + vp, body)
            if (code !in 200..299) {
                setStatus("❌ HTTP $code：${text.take(300)}")
                return
            }
            var json = JSONObject(text)
            findUrl(json)?.let { showUrl(it, "video"); return }
            val id = json.optString("id").ifEmpty { json.optString("task_id") }
            if (id.isEmpty()) {
                setStatus("❌ 未找到任务 ID：${text.take(300)}")
                return
            }
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < 15 * 60 * 1000L) {
                Thread.sleep(5000)
                val (c2, t2) = req(cfg, "GET", "${cfg.base}$vp/$id")
                if (c2 !in 200..299) {
                    setStatus("❌ 查询失败 HTTP $c2：${t2.take(200)}")
                    return
                }
                json = JSONObject(t2)
                val st = json.optString("status").lowercase()
                val progress = if (json.has("progress") && !json.isNull("progress")) " ${json.opt("progress")}%" else ""
                setStatus("视频生成中… 状态：$st$progress")
                findUrl(json)?.let { showUrl(it, "video"); return }
                if (st == "completed" || st == "succeeded" || st == "success") {
                    showUrl("${cfg.base}$vp/$id/content", "video", true)
                    return
                }
                if (st == "failed" || st == "error" || st == "cancelled") {
                    val msg = json.optJSONObject("error")?.optString("message") ?: t2.take(200)
                    setStatus("❌ 生成失败：$msg")
                    return
                }
            }
            setStatus("⏱ 等待超时（15 分钟），任务 ID：$id")
        }

        private fun runText() {
            setStatus("生成中…")
            val msgs = JSONArray()
            pf("sys").takeIf { it.isNotEmpty() }?.let {
                msgs.put(JSONObject().put("role", "system").put("content", it))
            }
            val useCtx = convoCb.isChecked
            if (useCtx) synchronized(history) { for (k in 0 until history.length()) msgs.put(history.get(k)) }
            msgs.put(JSONObject().put("role", "user").put("content", prompt))
            val bj = JSONObject().put("model", cfg.model).put("messages", msgs).put("stream", true)
            pf("temp").toDoubleOrNull()?.let { bj.put("temperature", it) }
            pf("maxtok").toIntOrNull()?.let { bj.put("max_tokens", it) }
            val url = cfg.base + pathOf(cfg.chatPath, "/chat/completions")
            val c = URL(url).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 20000
            c.readTimeout = timeoutMs()
            c.setRequestProperty("Authorization", "Bearer ${cfg.key}")
            c.setRequestProperty("Content-Type", "application/json")
            c.doOutput = true
            c.outputStream.use { it.write(bj.toString().toByteArray()) }
            val code = c.responseCode
            if (code !in 200..299) {
                val t = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                logReq("POST", url, bj.toString(), code, t)
                setStatus("❌ HTTP $code：${t.take(300)}")
                return
            }
            val sb = StringBuilder()
            if ((c.contentType ?: "").contains("event-stream")) {
                c.inputStream.bufferedReader().use { r ->
                    while (true) {
                        val line = r.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val d = line.removePrefix("data:").trim()
                        if (d == "[DONE]") break
                        val piece = try {
                            JSONObject(d).optJSONArray("choices")?.optJSONObject(0)
                                ?.optJSONObject("delta")?.optString("content").orEmpty()
                        } catch (_: Exception) {
                            ""
                        }
                        if (piece.isNotEmpty() && piece != "null") {
                            sb.append(piece)
                            val now = sb.toString()
                            runOnUiThread {
                                textOut.text = now
                                textOut.visibility = View.VISIBLE
                            }
                        }
                    }
                }
                logReq("POST", url, bj.toString(), code, sb.toString())
            } else {
                val t = c.inputStream.bufferedReader().use { it.readText() }
                logReq("POST", url, bj.toString(), code, t)
                val first = JSONObject(t).optJSONArray("choices")?.optJSONObject(0)
                sb.append(
                    first?.optJSONObject("message")?.optString("content").orEmpty()
                        .ifEmpty { first?.optString("text").orEmpty() }
                )
            }
            val out = sb.toString()
            if (out.isEmpty() || out == "null") {
                setStatus("❌ 未找到文本结果")
                return
            }
            if (useCtx) synchronized(history) {
                history.put(JSONObject().put("role", "user").put("content", prompt))
                history.put(JSONObject().put("role", "assistant").put("content", out))
            }
            addHistory(cfg, prompt, out)
            dlText = out
            runOnUiThread {
                statusTv.text = "✅ 完成"
                textOut.text = out
                textOut.visibility = View.VISIBLE
                copyBtn.text = "复制文本"
                copyBtn.visibility = View.VISIBLE
                shareBtn.visibility = View.VISIBLE
                speakBtn.visibility = View.VISIBLE
            }
        }

        private fun runStt() {
            setStatus("转写中…")
            val data = sttData
            if (data == null) {
                setStatus("❌ 还没有音频")
                return
            }
            val (code, text) = multipart(
                cfg, cfg.base + pathOf(pf("sttpath"), "/audio/transcriptions"),
                mapOf("model" to cfg.model), "file", sttName.ifEmpty { "audio.m4a" },
                "application/octet-stream", data
            )
            if (code !in 200..299) {
                setStatus("❌ HTTP $code：${text.take(300)}")
                return
            }
            val out = try { JSONObject(text).optString("text") } catch (_: Exception) { text }
            if (out.isEmpty()) setStatus("❌ 没有转写结果：${text.take(300)}") else finishText(out)
        }

        private fun finishText(out: String) {
            addHistory(cfg, prompt, out)
            dlText = out
            runOnUiThread {
                statusTv.text = "✅ 完成"
                textOut.text = out
                textOut.visibility = View.VISIBLE
                copyBtn.text = "复制文本"
                copyBtn.visibility = View.VISIBLE
                shareBtn.visibility = View.VISIBLE
                speakBtn.visibility = View.VISIBLE
            }
        }

        private fun shareMedia(bytes: ByteArray) {
            val audio = dlKind == "audio"
            val wav = audio && bytes.size > 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF"
            val mime = if (audio) (if (wav) "audio/wav" else "audio/mpeg") else "image/png"
            val name = "mg_${System.currentTimeMillis()}." + if (audio) (if (wav) "wav" else "mp3") else "png"
            val v = ContentValues()
            val table: Uri
            if (audio) {
                v.put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                v.put(MediaStore.Audio.Media.MIME_TYPE, mime)
                v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/MediaGen")
                table = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            } else {
                v.put(MediaStore.Images.Media.DISPLAY_NAME, name)
                v.put(MediaStore.Images.Media.MIME_TYPE, mime)
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MediaGen")
                table = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val uri = contentResolver.insert(table, v)
            if (uri == null) {
                toast("分享失败")
                return
            }
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "分享"
                )
            )
        }

        private fun runAudio() {
            setStatus("合成中…")
            val body = JSONObject().put("model", cfg.model).put("input", prompt)
                .put("voice", cfg.voice.ifEmpty { "alloy" }).toString()
            val (code, bytes, type) =
                reqBin(cfg, "POST", cfg.base + pathOf(cfg.audioPath, "/audio/speech"), body)
            if (code !in 200..299) {
                setStatus("❌ HTTP $code：${String(bytes).take(300)}")
                return
            }
            if (type.contains("json")) {
                val url = findUrl(JSONObject(String(bytes)))
                if (url != null) showUrl(url, "audio") else setStatus("❌ 未找到音频：${String(bytes).take(300)}")
                return
            }
            addHistory(cfg, prompt, "")
            dlBytes = bytes
            dlKind = "audio"
            val f = File(cacheDir, "tts_${System.nanoTime()}.audio")
            f.writeBytes(bytes)
            dlFile = f
            runOnUiThread {
                statusTv.text = "✅ 完成"
                playBtn.visibility = View.VISIBLE
                saveBtn.visibility = View.VISIBLE
                shareBtn.visibility = View.VISIBLE
            }
            playFile(f.absolutePath)
        }

        private fun saveAudio(bytes: ByteArray) {
            val wav = bytes.size > 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF"
            val v = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, "tts_${System.currentTimeMillis()}." + if (wav) "wav" else "mp3")
                put(MediaStore.Audio.Media.MIME_TYPE, if (wav) "audio/wav" else "audio/mpeg")
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/MediaGen")
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v)
            if (uri == null) {
                toast("保存失败")
                return
            }
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            toast("已保存到音乐目录")
        }

        private fun showBitmap(bytes: ByteArray) {
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            runOnUiThread {
                if (bmp == null) {
                    statusTv.text = "❌ 返回内容无法解析为图片"
                } else {
                    dlBytes = bytes
                    img.setImageBitmap(bmp)
                    img.visibility = View.VISIBLE
                    saveBtn.visibility = View.VISIBLE
                    shareBtn.visibility = View.VISIBLE
                    statusTv.text = "✅ 完成"
                }
            }
        }

        private fun showUrl(url: String, kind: String, needAuth: Boolean = url.startsWith(cfg.base)) {
            dlUrl = url
            dlKind = kind
            dlAuth = needAuth
            addHistory(cfg, prompt, url)
            runOnUiThread {
                statusTv.text = "✅ 完成"
                link.text = url
                link.visibility = View.VISIBLE
                copyBtn.visibility = View.VISIBLE
                saveBtn.visibility = View.VISIBLE
                shareBtn.visibility = View.VISIBLE
            }
            if (kind == "image") {
                try {
                    showBitmap(fetchBytes(cfg, url, needAuth))
                } catch (_: Exception) {
                }
            }
        }

        private fun saveResult() {
            val url = dlUrl
            val bytes = dlBytes
            if (dlKind == "audio" && url == null && bytes != null) {
                saveAudio(bytes)
                return
            }
            if (url == null && bytes != null) {
                val v = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "gen_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MediaGen")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
                if (uri == null) {
                    toast("保存失败")
                    return
                }
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                toast("已保存到相册")
            } else if (url != null) {
                val ext = Uri.parse(url).lastPathSegment?.substringAfterLast('.', "")
                    ?.takeIf { it.length in 3..4 } ?: when (dlKind) {
                        "video" -> "mp4"
                        "audio" -> "mp3"
                        else -> "png"
                    }
                val r = DownloadManager.Request(Uri.parse(url))
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, "gen_${System.currentTimeMillis()}.$ext"
                    )
                if (dlAuth) r.addRequestHeader("Authorization", "Bearer ${cfg.key}")
                (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(r)
                toast("已开始下载，完成后见通知栏 / 下载目录")
            }
        }
    }
}
