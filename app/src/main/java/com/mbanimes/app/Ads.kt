package com.mbanimes.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.VideoListener
import com.startapp.sdk.adsbase.adlisteners.AdEventListener

/**
 * Anúncios Start.io.
 *  - Banner fixo por baixo do conteúdo (nunca em ecrã inteiro, nem com o teclado aberto, nem no player offline).
 *  - VÍDEO PREMIADO: cada episódio visto OU descarregado gasta 1 crédito. Com [perReward] créditos (3 por omissão),
 *    ao tentar abrir/baixar o episódio seguinte o utilizador escolhe ver um vídeo curto e ganha mais [perReward].
 *    O mesmo episódio (ver + baixar) conta uma só vez. Se o vídeo não carregar, o utilizador NÃO fica bloqueado.
 * O site liga/desliga e ajusta tudo em /api/v1/config -> "ads" (ver RemoteConfig). Builds debug/teste usam anúncios de teste.
 */
object Ads {
    private const val TAG = "MBAds"
    private const val PREFS = "mb_rewards"
    private const val LOAD_TIMEOUT_MS = 8000L

    @Volatile
    var enabled = BuildConfig.ADS_ENABLED
        private set

    private var initialized = false
    private var rewardedOn = true
    private var perReward = 3

    private var credits = -1                       // -1 = ainda não lido das preferências
    private val counted = HashSet<String>()        // episódios já contados nesta sessão
    private var rewarded: StartAppAd? = null
    private var ready = false
    private var loading = false
    private var generation = 0

    fun init(app: Application) {
        if (initialized || !enabled) return
        initialized = true
        StartAppSDK.setTestAdsEnabled(BuildConfig.TEST_ADS)   // builds de teste/debug: anúncios de teste (nunca cliques em anúncios reais da tua app)
        StartAppSDK.initParams(app, BuildConfig.STARTAPP_APP_ID)
            .setReturnAdsEnabled(false)                      // sem anúncio ao voltar para a app
            .init()
    }

    /** Valores vindos do site (/api/v1/config -> ads). Valores absurdos são corrigidos. */
    @Synchronized
    fun configure(enabled: Boolean, rewarded: Boolean, episodesPerReward: Int) {
        this.enabled = enabled && BuildConfig.ADS_ENABLED
        this.rewardedOn = rewarded
        this.perReward = episodesPerReward.coerceIn(1, 20)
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

    // ------------------------------------------------------------------ vídeo premiado

    private fun rewardActive() = enabled && initialized && rewardedOn

    /** "slug/temporada/episódio" a partir de /assistir/slug/T/E (null se não for um episódio). */
    fun episodeKey(path: String): String? =
        Regex("^/assistir/([^/]+)/(\\d+)/(\\d+)/?$").find(path)?.let { "${it.groupValues[1]}/${it.groupValues[2]}/${it.groupValues[3]}" }

    @Synchronized
    private fun loadCredits(ctx: Context): Int {
        if (credits < 0) credits = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("credits", perReward)
        return credits
    }

    @Synchronized
    private fun saveCredits(ctx: Context, value: Int) {
        credits = value.coerceAtLeast(0)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("credits", credits).apply()
    }

    /** true = acabaram os créditos: para abrir/baixar este episódio é preciso ver o vídeo. */
    @Synchronized
    fun needsReward(ctx: Context, key: String): Boolean {
        if (!rewardActive() || key in counted) return false
        return loadCredits(ctx) <= 0
    }

    /** Gasta 1 crédito por episódio (visto ou descarregado); o mesmo episódio só conta uma vez. */
    @Synchronized
    fun consume(activity: Activity, key: String) {
        if (!rewardActive() || !counted.add(key)) return
        saveCredits(activity, loadCredits(activity) - 1)
        preload(activity)
    }

    private fun grant(ctx: Context, key: String) {
        synchronized(this) {
            counted.add(key)
            saveCredits(ctx, perReward - 1)      // este episódio já gasta o primeiro dos novos créditos
        }
    }

    /** Prepara o vídeo premiado em segundo plano quando o próximo episódio já vai precisar dele. */
    @Synchronized
    fun preload(activity: Activity) {
        if (!rewardActive() || ready || loading || loadCredits(activity) > 1) return
        loading = true
        val gen = generation
        val ad = StartAppAd(activity)
        ad.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, object : AdEventListener {
            override fun onReceiveAd(received: Ad) {
                synchronized(this@Ads) {
                    if (gen != generation) return
                    loading = false
                    ready = true
                    rewarded = ad
                }
            }

            override fun onFailedToReceiveAd(failed: Ad?) {
                synchronized(this@Ads) {
                    if (gen != generation) return
                    loading = false
                }
                Log.d(TAG, "vídeo premiado: sem anúncio agora")
            }
        })
    }

    /**
     * Pergunta ao utilizador se quer ver o vídeo. [onResult](true) = pode continuar (viu o vídeo, ou não havia anúncio);
     * [onResult](false) = escolheu não ver. Se fechar o vídeo antes do fim, não há resultado e pode tentar de novo.
     */
    fun requireReward(activity: Activity, key: String, onResult: (Boolean) -> Unit) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.reward_title)
            .setMessage(activity.getString(R.string.reward_message, perReward))
            .setPositiveButton(R.string.reward_watch) { _, _ -> showRewarded(activity, key, onResult) }
            .setNegativeButton(R.string.reward_not_now) { _, _ -> onResult(false) }
            .setOnCancelListener { onResult(false) }
            .show()
    }

    private fun showRewarded(activity: Activity, key: String, onResult: (Boolean) -> Unit) {
        var ad: StartAppAd? = null
        synchronized(this) {
            if (ready && rewarded != null) {
                ad = rewarded
                rewarded = null
                ready = false
            }
        }
        val prepared = ad
        if (prepared != null) {
            present(activity, prepared, key, onResult)
            return
        }
        // não estava pronto: carrega agora (máx. 8 s). Sem anúncio, deixa passar: o utilizador não fica bloqueado
        val progress = MaterialAlertDialogBuilder(activity)
            .setMessage(R.string.reward_loading)
            .setCancelable(false)
            .show()
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        val noAd = Runnable {
            if (!finished) {
                finished = true
                progress.dismiss()
                grant(activity, key)
                onResult(true)
            }
        }
        handler.postDelayed(noAd, LOAD_TIMEOUT_MS)
        val fresh = StartAppAd(activity)
        fresh.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, object : AdEventListener {
            override fun onReceiveAd(received: Ad) {
                activity.runOnUiThread {
                    if (finished) return@runOnUiThread
                    finished = true
                    handler.removeCallbacks(noAd)
                    progress.dismiss()
                    present(activity, fresh, key, onResult)
                }
            }

            override fun onFailedToReceiveAd(failed: Ad?) {
                activity.runOnUiThread {
                    if (finished) return@runOnUiThread
                    finished = true
                    handler.removeCallbacks(noAd)
                    progress.dismiss()
                    grant(activity, key)
                    onResult(true)
                }
            }
        })
    }

    private fun present(activity: Activity, ad: StartAppAd, key: String, onResult: (Boolean) -> Unit) {
        ad.setVideoListener(object : VideoListener {
            override fun onVideoCompleted() {
                activity.runOnUiThread {
                    grant(activity, key)
                    Toast.makeText(activity, activity.getString(R.string.reward_granted, perReward), Toast.LENGTH_SHORT).show()
                    onResult(true)
                }
            }
        })
        ad.showAd()
    }

    /** A activity vai desaparecer: larga o vídeo preparado (está ligado a ela). */
    @Synchronized
    fun release() {
        generation++
        rewarded = null
        ready = false
        loading = false
    }
}
