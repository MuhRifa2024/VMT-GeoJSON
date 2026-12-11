package com.muhrifa.vmt

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Memeriksa rilis terbaru di GitHub saat aplikasi dibuka dan menawarkan halaman unduhannya.
 * Pemasangan tetap manual, karena aplikasi hanya punya izin INTERNET dan ACCESS_NETWORK_STATE.
 * Semua kegagalan (offline, batas permintaan GitHub, data aneh) diabaikan tanpa pesan.
 */
object UpdateChecker {
    private const val LATEST_URL = "https://api.github.com/repos/MuhRifa2024/VMT-GeoJSON/releases/latest"
    private const val RELEASES_PREFIX = "https://github.com/MuhRifa2024/VMT-GeoJSON/releases/"
    private const val TIMEOUT_MS = 5000

    /** Sekali per proses, supaya memutar layar atau kembali ke landing tidak memeriksa ulang. */
    @Volatile private var checked = false

    fun check(activity: AppCompatActivity) {
        if (checked) return
        checked = true
        val installed = runCatching {
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
        }.getOrNull()
        // Build debug (0.0.0-dev) tidak diperiksa.
        if (parseVersion(installed) == null) return

        val main = Handler(Looper.getMainLooper())
        Thread {
            val latest = runCatching { fetchLatest() }.getOrNull() ?: return@Thread
            if (!isNewer(latest.first, installed)) return@Thread
            main.post {
                if (!activity.isFinishing && !activity.isDestroyed) showDialog(activity, latest.first, installed!!, latest.second)
            }
        }.start()
    }

    /** Mengembalikan (tag, alamat halaman rilis) atau null. */
    private fun fetchLatest(): Pair<String, String>? {
        val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "VMT-Bandung-Android")
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name")
            val page = json.optString("html_url")
            // Hanya membuka halaman rilis repo ini, apa pun isi jawaban server.
            if (!page.startsWith(RELEASES_PREFIX)) return null
            return tag to page
        } finally {
            conn.disconnect()
        }
    }

    private fun showDialog(activity: AppCompatActivity, latest: String, installed: String, page: String) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_title)
            .setMessage(activity.getString(R.string.update_message, latest.removePrefix("v"), installed))
            .setPositiveButton(R.string.update_download) { _, _ ->
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
                } catch (e: ActivityNotFoundException) {
                    // Tidak ada browser; abaikan.
                }
            }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    /** "v1.2.3" atau "1.2.3" menjadi [1, 2, 3]; selain itu null. */
    fun parseVersion(text: String?): IntArray? {
        val match = Regex("""^v?(\d+)\.(\d+)\.(\d+)$""").matchEntire(text?.trim() ?: return null) ?: return null
        return match.groupValues.drop(1).map { it.toIntOrNull() ?: return null }.toIntArray()
    }

    fun isNewer(latest: String?, installed: String?): Boolean {
        val a = parseVersion(latest) ?: return false
        val b = parseVersion(installed) ?: return false
        for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }
}
