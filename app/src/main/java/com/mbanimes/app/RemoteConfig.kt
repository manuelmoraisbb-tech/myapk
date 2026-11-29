package com.mbanimes.app

import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONObject

/**
 * Lê /api/v1/config (o site já a fornece): modo manutenção, atualização obrigatória e aviso de versão nova.
 * No site, em app/config.php: 'maintenance' => true, 'maintenance_message' => '...',
 * 'app_min_version' => N (versionCode mínimo), 'app_latest_version' => N, 'app_update_url' => 'https://...'.
 * Falhas de rede são ignoradas (o app funciona na mesma, também offline).
 */
object RemoteConfig {
    private const val EVERY_MS = 10 * 60 * 1000L

    @Volatile
    private var lastCheck = 0L
    private var dismissedLatest = 0
    private var showing: AlertDialog? = null

    fun check(activity: AppCompatActivity) {
        val now = System.currentTimeMillis()
        if (now - lastCheck < EVERY_MS) return
        lastCheck = now
        Thread {
            val cfg: JSONObject = try {
                Api.get("/config")
            } catch (e: Exception) {
                return@Thread
            }
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) apply(activity, cfg)
            }
        }.start()
    }

    private fun apply(a: AppCompatActivity, c: JSONObject) {
        // anúncios: o site liga/desliga e ajusta a frequência sem nova versão do app
        c.optJSONObject("ads")?.let { ads ->
            Ads.configure(
                ads.optBoolean("enabled", true),
                ads.optInt("firstFree", 2),
                ads.optInt("every", 3),
                ads.optInt("minGapSec", 300)
            )
            (a as? MainActivity)?.refreshAds()
        }
        if (showing?.isShowing == true) return
        val min = c.optInt("minAppVersion", 1)
        val latest = c.optInt("latestAppVersion", 1)
        val url = c.optString("updateUrl")
        val canOpen = url.startsWith("https://") || url.startsWith("http://")

        if (c.optBoolean("maintenance", false)) {
            val msg = c.optString("maintenanceMessage").ifEmpty { a.getString(R.string.maintenance_default) }
            val b = MaterialAlertDialogBuilder(a)
                .setTitle(R.string.maintenance_title)
                .setMessage(msg)
                .setCancelable(false)
                .setPositiveButton(R.string.error_retry) { _, _ ->
                    lastCheck = 0L
                    check(a)
                }
                .setNegativeButton(R.string.close) { _, _ -> a.finishAffinity() }
            if (a is MainActivity) {
                b.setNeutralButton(R.string.error_downloads) { _, _ -> a.showDownloads() }
            }
            showing = b.show()
            return
        }

        if (BuildConfig.VERSION_CODE < min) {
            val b = MaterialAlertDialogBuilder(a)
                .setTitle(R.string.update_required_title)
                .setMessage(R.string.update_required_text)
                .setCancelable(false)
                .setNegativeButton(R.string.close) { _, _ -> a.finishAffinity() }
            if (canOpen) b.setPositiveButton(R.string.update_now) { _, _ -> open(a, url) }
            showing = b.show()
            return
        }

        if (BuildConfig.VERSION_CODE < latest && latest > dismissedLatest && canOpen) {
            showing = MaterialAlertDialogBuilder(a)
                .setTitle(R.string.update_available_title)
                .setMessage(R.string.update_available_text)
                .setPositiveButton(R.string.update_now) { _, _ -> open(a, url) }
                .setNegativeButton(R.string.update_later) { _, _ -> dismissedLatest = latest }
                .show()
        }
    }

    private fun open(a: AppCompatActivity, url: String) {
        try {
            a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            // nenhuma app para abrir o link
        }
    }
}
