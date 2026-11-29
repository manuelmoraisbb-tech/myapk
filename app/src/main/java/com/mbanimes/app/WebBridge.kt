package com.mbanimes.app

import android.webkit.JavascriptInterface
import com.mbanimes.app.download.DlState
import com.mbanimes.app.download.DownloadItem
import com.mbanimes.app.download.DownloadStore
import com.mbanimes.app.download.Downloads
import com.mbanimes.app.download.PublicStorage
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.adlisteners.AdEventListener
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.AdMode
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener

/** Ponte entre o JavaScript do site (window.MBApp) e o gestor de downloads nativo. */
class WebBridge(private val activity: MainActivity) {

    @JavascriptInterface
    fun download(json: String): String {
        if (!activity.isTrustedPage()) return "error:pagina-nao-confiavel"
        return try {
            val o = JSONObject(json)
            val url = o.getString("url")
            if (!(url.startsWith("https://") || url.startsWith("http://"))) return "error:link-invalido"

            val slug = o.optString("slug")
            val season = o.optInt("season")
            val ep = o.optInt("ep")
            // "legendado" mantém o id antigo (downloads já feitos continuam válidos); "dublado" ganha sufixo
            val audio = o.optString("audio").lowercase()
            val id = if (slug.isNotEmpty() && ep > 0) {
                ("${slug}_${season}_${ep}" + if (audio == "dublado") "_dub" else "").replace(Regex("[^A-Za-z0-9_-]"), "-")
            } else {
                sha1(url)
            }
            var episodeLabel = o.optString("episode")
            if (audio == "dublado" && !episodeLabel.contains("dublado", ignoreCase = true)) {
                episodeLabel = if (episodeLabel.isEmpty()) "Dublado" else "$episodeLabel · Dublado"
            }

            val ctx = activity.applicationContext
            val old = DownloadStore.get(id)
            if (old != null) {
                if (PublicStorage.available(ctx, old)) return "exists"
                if (old.state == DlState.QUEUED || old.state == DlState.DOWNLOADING) return "busy"
                if (old.url != url) Downloads.wipe(ctx, id) // fonte diferente: não reaproveita parciais
            }

            val fresh = DownloadItem(
                id = id,
                title = o.optString("title").ifEmpty { slug },
                episode = episodeLabel,
                poster = o.optString("poster"),
                url = url,
                pageUrl = o.optString("page"),
                createdAt = System.currentTimeMillis()
            )
            val base = if (old != null && old.url == url && old.state != DlState.DONE) old else fresh

            // Contador partilhado e persistente: mostra anúncio em cada 2.º pedido válido.
            val prefs = ctx.getSharedPreferences("startio_download_ads", android.content.Context.MODE_PRIVATE)
            val count = prefs.getInt("download_count", 0) + 1
            prefs.edit().putInt("download_count", count).apply()

            activity.runOnUiThread {
                activity.ensureNotificationPermission()
                if (count % 2 == 0) {
                    showAdThenDownload(base)
                } else {
                    startDownload(base)
                }
            }
            "ok"
        } catch (e: Exception) {
            "error:" + (e.message ?: "falha")
        }
    }


    private fun startDownload(item: DownloadItem) {
        Downloads.start(activity.applicationContext, item)
    }

    private fun showAdThenDownload(item: DownloadItem) {
        val ad = StartAppAd(activity)
        var continued = false
        fun continueOnce() {
            if (continued) return
            continued = true
            startDownload(item)
        }
        try {
            ad.loadAd(AdMode.AUTOMATIC, object : AdEventListener {
                override fun onReceiveAd(loadedAd: Ad) {
                    ad.showAd(object : AdDisplayListener {
                        override fun adHidden(ad: Ad) = continueOnce()
                        override fun adDisplayed(ad: Ad) {}
                        override fun adClicked(ad: Ad) {}
                        override fun adNotDisplayed(ad: Ad) = continueOnce()
                    })
                }
                override fun onFailedToReceiveAd(ad: Ad?) = continueOnce()
            })
        } catch (_: Exception) {
            continueOnce()
        }
    }

    @JavascriptInterface
    fun status(id: String): String =
        DownloadStore.get(id)?.state?.name?.lowercase() ?: "none"

    @JavascriptInterface
    fun openDownloads() {
        if (!activity.isTrustedPage()) return
        activity.runOnUiThread { activity.showDownloads() }
    }

    @JavascriptInterface
    fun version(): String = BuildConfig.VERSION_NAME

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }.take(16)
}
