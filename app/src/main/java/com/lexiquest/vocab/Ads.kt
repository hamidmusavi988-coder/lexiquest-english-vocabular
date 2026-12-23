package com.lexiquest.vocab

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * AdMob interstitial ads (automatic at natural breaks) with UMP consent.
 *
 * Real AdMob IDs are in use:
 *  - App ID:       AndroidManifest.xml meta-data
 *                  com.google.android.gms.ads.APPLICATION_ID
 *  - Interstitial: INTERSTITIAL_AD_UNIT_ID below
 * Never click your own real ads — that can get the AdMob account
 * suspended for invalid traffic. Use a test device for ad testing.
 *
 * Placement: interstitials shown AUTOMATICALLY at natural breaks
 * (study session complete, quiz finished) — no tap needed, including the
 * first-ever completed session. Capped at once per 90 seconds.
 *
 * Plus ONE selectable rewarded ad (Words tab, "Watch a short ad, earn
 * +50 XP") — only ever shown when the user taps Watch.
 */
object AdsManager {

    private const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3342467488268198/1086274279"

    // TODO REPLACE with the real rewarded ad unit ID once it is created in
    // AdMob (Apps > LexiBeacon > Ad units > Add ad unit > Rewarded).
    // Until then this is Google's official TEST rewarded unit — test ads
    // only, earns nothing, safe to tap.
    private const val REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    private const val INTERSTITIAL_MIN_GAP_MS = 90_000L

    private var initialized = false
    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var lastInterstitialShownAt = 0L

    private var rewarded: RewardedAd? = null
    private var loadingRewarded = false

    /** True when a rewarded ad is loaded and Watch can show it. Compose-observable. */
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

    /** Make sure an interstitial is loading/loaded (safe to call often). */
    fun ensureLoaded(context: Context) {
        if (!initialized) return
        preloadInterstitial(context.applicationContext)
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

    /**
     * Show an interstitial automatically at a natural break (study session
     * complete / quiz finished), including the first-ever one. Skips
     * silently when no ad is loaded yet or the 90-second gap has not
     * passed. [store] kept in the signature for call-site stability.
     */
    fun maybeShowInterstitial(activity: Activity, store: Store) {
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

    /** Make sure a rewarded ad is loading/loaded (safe to call often). */
    fun ensureRewardedLoaded(context: Context) {
        if (!initialized) return
        preloadRewarded(context.applicationContext)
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
     * Show the optional rewarded ad (Words tab Watch button).
     * [onReward] fires ONLY when the user watches to completion and earns
     * the reward — grant XP there, nowhere else. [onUnavailable] fires if
     * no ad is loaded (a preload is kicked off for next time).
     */
    fun showRewarded(
        activity: Activity,
        onReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        val ad = rewarded
        if (ad == null || activity.isFinishing || activity.isDestroyed) {
            ensureRewardedLoaded(activity)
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
