package com.lexiquest.vocab

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * AdMob ads (interstitial + rewarded) with UMP consent.
 *
 * ⚠️ TEST IDs ONLY. REPLACE with real AdMob IDs before Play release:
 *  - App ID:      AndroidManifest.xml meta-data
 *                 com.google.android.gms.ads.APPLICATION_ID
 *  - Interstitial: INTERSTITIAL_AD_UNIT_ID below
 *  - Rewarded:     REWARDED_AD_UNIT_ID below
 * The ca-app-pub-3940256099942544 IDs are Google's public test IDs; they
 * serve test ads and earn nothing. Never click your own real ads.
 *
 * Placement rules (keep them gentle — learning first):
 *  - Interstitial: only at natural breaks (study session complete, quiz
 *    finished), at most once per 3 minutes, never at the first-ever break.
 *  - Rewarded: only when the user taps the Bonus XP card on Home.
 */
object AdsManager {

    // TEST ad unit IDs — REPLACE with real AdMob IDs before Play release.
    private const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    private const val REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    private const val INTERSTITIAL_MIN_GAP_MS = 3 * 60_000L

    private var initialized = false
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var loadingInterstitial = false
    private var loadingRewarded = false
    private var lastInterstitialShownAt = 0L

    /** Compose-observable so the Home Bonus XP card can show ready/loading. */
    var rewardedReady by mutableStateOf(false)
        private set

    /**
     * UMP consent flow, then MobileAds init. Call once from MainActivity.
     * Follows Google's guidance: request consent info, show the consent
     * form if required, and initialize the SDK only when canRequestAds().
     * On a consent error we still initialize if canRequestAds() allows it
     * (e.g. consent was obtained in a previous session).
     */
    fun initialize(activity: Activity) {
        if (initialized) return
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()
        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (consentInfo.canRequestAds()) initMobileAds(activity)
                }
            },
            {
                if (consentInfo.canRequestAds()) initMobileAds(activity)
            }
        )
        // Consent may already be on file from a previous session.
        if (consentInfo.canRequestAds()) initMobileAds(activity)
    }

    private fun initMobileAds(context: Context) {
        if (initialized) return
        initialized = true
        val appContext = context.applicationContext
        MobileAds.initialize(appContext) {
            preloadInterstitial(appContext)
            preloadRewarded(appContext)
        }
    }

    /** Make sure both formats are loading/loaded (safe to call often). */
    fun ensureLoaded(context: Context) {
        if (!initialized) return
        val appContext = context.applicationContext
        preloadInterstitial(appContext)
        preloadRewarded(appContext)
    }

    private fun preloadInterstitial(context: Context) {
        if (!initialized || interstitial != null || loadingInterstitial) return
        loadingInterstitial = true
        InterstitialAd.load(
            context,
            INTERSTITIAL_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loadingInterstitial = false
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingInterstitial = false
                    interstitial = null
                }
            }
        )
    }

    private fun preloadRewarded(context: Context) {
        if (!initialized || rewarded != null || loadingRewarded) return
        loadingRewarded = true
        RewardedAd.load(
            context,
            REWARDED_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    loadingRewarded = false
                    rewarded = ad
                    rewardedReady = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingRewarded = false
                    rewarded = null
                    rewardedReady = false
                }
            }
        )
    }

    /**
     * Show an interstitial at a natural break (study session complete /
     * quiz finished), subject to the caps. Skips silently when no ad is
     * loaded, the 3-minute gap has not passed, or this is the user's
     * first-ever break.
     */
    fun maybeShowInterstitial(activity: Activity, store: Store) {
        if (!store.firstBreakDone) {
            // First-ever completed session/quiz: no ad, just remember it.
            store.firstBreakDone = true
            store.save()
            ensureLoaded(activity)
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastInterstitialShownAt < INTERSTITIAL_MIN_GAP_MS) return
        val ad = interstitial
        if (ad == null) {
            ensureLoaded(activity)
            return
        }
        if (activity.isFinishing || activity.isDestroyed) return
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                lastInterstitialShownAt = System.currentTimeMillis()
            }

            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity.applicationContext)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                preloadInterstitial(activity.applicationContext)
            }
        }
        ad.show(activity)
    }

    /**
     * Show the rewarded ad for the Home Bonus XP card. [onReward] fires
     * only when the user actually earns the reward; [onUnavailable] when
     * no ad is loaded yet (a reload is kicked off either way).
     */
    fun showRewarded(
        activity: Activity,
        onReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        val ad = rewarded
        if (ad == null || activity.isFinishing || activity.isDestroyed) {
            ensureLoaded(activity)
            onUnavailable()
            return
        }
        rewarded = null
        rewardedReady = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadRewarded(activity.applicationContext)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                preloadRewarded(activity.applicationContext)
            }
        }
        ad.show(activity) { onReward() }
    }
}
