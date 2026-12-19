package com.example.mediagen

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** 应用内更新：读取 GitHub 最新 Release → 后台下载（系统下载器）→ 应用内安装。 */
class Updater(
    private val act: Activity,
    private val prefs: SharedPreferences,
    private val onStatus: (String) -> Unit
) {
    data class Info(val code: Int, val name: String, val url: String, val notes: String)

    private fun repo(): String =
        (prefs.getString("ghrepo", "") ?: "").trim().ifEmpty { BuildConfig.GH_REPO }

    private fun dir(): File? = act.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)

    fun check(silent: Boolean) {
        thread {
            val repo = repo()
            if (repo.isEmpty()) {
                if (!silent) onStatus("还没有仓库信息：请在下方填 GitHub 仓库（owner/name）")
                return@thread
            }
            try {
                if (!silent) onStatus("检查中…")
                val c = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 15000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "MediaGen")
                val code = c.responseCode
                if (code != 200) {
                    if (!silent) onStatus(
                        if (code == 404) "没有找到发布版本：仓库需要公开，并且至少成功打包发布过一次"
                        else "检查失败 HTTP $code"
                    )
                    return@thread
                }
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val tag = j.optString("tag_name")
                val n = Regex("(\\d+)$").find(tag)?.value?.toIntOrNull() ?: 0
                var url: String? = null
                val assets = j.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk")) url = a.optString("browser_download_url")
                    }
                }
                if (n > BuildConfig.VERSION_CODE && url != null) {
                    val info = Info(n, tag, url, j.optString("body"))
                    act.runOnUiThread {
                        onStatus("发现新版本 $tag（当前构建 ${BuildConfig.VERSION_CODE}）")
                        AlertDialog.Builder(act)
                            .setTitle("发现新版本 $tag")
                            .setMessage(info.notes.take(400) + "\n\n会在后台下载，通知栏可看进度；下载完成后在应用内安装。")
                            .setPositiveButton("后台下载更新") { _, _ -> download(info) }
                            .setNegativeButton("稍后", null)
                            .show()
                    }
                } else if (!silent) {
                    onStatus("已是最新版本（构建 ${BuildConfig.VERSION_CODE}）")
                }
            } catch (e: Exception) {
                if (!silent) onStatus("检查失败：${e.message}")
            }
        }
    }

    fun download(info: Info) {
        val proxy = (prefs.getString("ghproxy", "") ?: "").trim()
        val name = "MediaGen-${info.code}.apk"
        dir()?.let { File(it, name).delete() }
        val req = DownloadManager.Request(Uri.parse(proxy + info.url))
            .setTitle("汐境 更新 ${info.name}")
            .addRequestHeader("User-Agent", "MediaGen")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(act, Environment.DIRECTORY_DOWNLOADS, name)
        val dm = act.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(req)
        prefs.edit().putLong("updId", id).putInt("updCode", info.code).putString("updName", name).apply()
        onStatus("后台下载中…（可以离开应用，通知栏有进度）")
        thread {
            while (true) {
                Thread.sleep(800)
                val q = dm.query(DownloadManager.Query().setFilterById(id))
                if (q == null || !q.moveToFirst()) {
                    q?.close()
                    break
                }
                val st = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val got = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                q.close()
                if (st == DownloadManager.STATUS_SUCCESSFUL) {
                    onStatus("下载完成，准备安装…")
                    dir()?.let { install(File(it, name)) }
                    break
                }
                if (st == DownloadManager.STATUS_FAILED) {
                    onStatus("下载失败，请稍后重试（可在下方设置下载加速前缀）")
                    break
                }
                if (total > 0) onStatus("下载中 ${(got * 100 / total)}%")
            }
        }
    }

    /** 上次已下载完但没安装：下次打开时提示安装。 */
    fun resumePending(): Boolean {
        val code = prefs.getInt("updCode", 0)
        val name = prefs.getString("updName", "") ?: ""
        val f = dir()?.let { File(it, name) }
        if (code <= BuildConfig.VERSION_CODE || name.isEmpty() || f == null || !f.exists() || f.length() < 100000) return false
        act.runOnUiThread {
            onStatus("新版本（构建 $code）已下载，可以安装")
            AlertDialog.Builder(act)
                .setTitle("更新已下载")
                .setMessage("构建 $code 已在后台下载完成，现在安装吗？")
                .setPositiveButton("安装") { _, _ -> install(f) }
                .setNegativeButton("稍后", null)
                .show()
        }
        return true
    }

    fun install(file: File) {
        if (!act.packageManager.canRequestPackageInstalls()) {
            act.runOnUiThread {
                Toast.makeText(act, "请先允许 汐境「安装未知应用」，返回后再点「立即检查更新」", Toast.LENGTH_LONG).show()
                act.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${act.packageName}")))
            }
            return
        }
        try {
            val pi = act.packageManager.packageInstaller
            val sid = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
            pi.openSession(sid).use { s ->
                s.openWrite("update.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    s.fsync(out)
                }
                val pend = PendingIntent.getBroadcast(
                    act, sid, Intent(act, InstallReceiver::class.java), PendingIntent.FLAG_MUTABLE
                )
                s.commit(pend.intentSender)
            }
        } catch (e: Exception) {
            onStatus("安装失败：${e.message}")
        }
    }
}
