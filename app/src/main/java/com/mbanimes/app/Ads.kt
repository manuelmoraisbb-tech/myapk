package com.mbanimes.app

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdEventListener

/**
 * Anúncios Start.io.
 *  - Banner fixo por baixo do conteúdo (nunca em ecrã inteiro, nem com o teclado aberto, nem no player offline).
 *  - Ecrã inteiro só ao abrir um episódio, com limite de frequência: os primeiros [firstFree] episódios são sem
 *    anúncio e depois um a cada [every] episódios, com pelo menos [minGapMs] entre anúncios.
 * O site pode ajustar/desligar tudo em /api/v1/config -> "ads" (ver RemoteConfig). Em debug usa sempre anúncios de teste.
 */
object Ads {
    private const val TAG = "MBAds"

    @Volatile
    var enabled = BuildConfig.ADS_ENABLED
        private set

    private var initialized = false
    private var firstFree = 2
    private var every = 3
    private var minGapMs = 5 * 60_000L

    private var opens = 0
    private var lastEpisodeUrl = ""
    private var lastShown = 0L

    private var interstitial: StartAppAd? = null
    private var ready = false
    private var loading = false
    private var generation = 0

    fun init(app: Application) {
        if (initialized || !enabled) return
        initialized = true
        StartAppSDK.setTestAdsEnabled(BuildConfig.DEBUG)   // nunca cliques em anúncios reais da tua própria app
        StartAppSDK.initParams(app, BuildConfig.STARTAPP_APP_ID)
            .setReturnAdsEnabled(false)                   // sem anúncio ao voltar para a app
            .init()
    }

    /** Valores vindos do site (/api/v1/config -> ads). Valores absurdos são corrigidos. */
    fun configure(enabled: Boolean, firstFree: Int, every: Int, minGapSec: Int) {
        this.enabled = enabled && BuildConfig.ADS_ENABLED
        this.firstFree = firstFree.coerceAtLeast(0)
        this.every = every.coerceAtLeast(1)
        this.minGapMs = minGapSec.coerceAtLeast(30) * 1000L
    }

    fun bannerAllowed(): Boolean = enabled && initialized

    /** Cria o banner uma única vez dentro do contentor; a visibilidade é decidida pelo MainActivity. */
    fun attachBanner(container: FrameLayout) {
        if (!bannerAllowed() || container.childCount > 0) return
        container.addView(
            Banner(container.context),
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
        )
    }

    /** Prepara o anúncio de ecrã inteiro em segundo plano (ligado à activity que o vai mostrar). */
    fun preload(activity: Activity) {
        if (!enabled || !initialized || ready || loading) return
        loading = true
        val gen = generation
        val ad = StartAppAd(activity)
        interstitial = ad
        ad.loadAd(object : AdEventListener {
            override fun onReceiveAd(received: Ad) {
                if (gen != generation) return
                loading = false
                ready = true
            }

            override fun onFailedToReceiveAd(failed: Ad?) {
                if (gen != generation) return
                loading = false
                interstitial = null
                Log.d(TAG, "interstitial: sem anúncio agora")
            }
        })
    }

    /** Chamado quando uma página acaba de carregar: conta os episódios abertos e decide se mostra o anúncio. */
    fun onPageFinished(activity: Activity, url: String?) {
        if (!enabled || !initialized || url.isNullOrEmpty()) return
        if (!Site.logicalPath(Uri.parse(url)).startsWith("/assistir")) return
        if (url == lastEpisodeUrl) return        // recarregar a mesma página não conta
        lastEpisodeUrl = url
        opens++
        if (opens <= firstFree || (opens - firstFree - 1) % every != 0) return
        if (System.currentTimeMillis() - lastShown < minGapMs) return
        val ad = interstitial
        if (!ready || ad == null) {
            preload(activity)
            return
        }
        ready = false
        interstitial = null
        lastShown = System.currentTimeMillis()
        ad.showAd()
    }

    /** A activity vai desaparecer: larga o anúncio preparado (está ligado a ela). */
    fun release() {
        generation++
        interstitial = null
        ready = false
        loading = false
    }
}
