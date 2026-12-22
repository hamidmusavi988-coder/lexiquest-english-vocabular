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
 * Placement: interstitial-only, shown AUTOMATICALLY at natural breaks
 * (study session complete, quiz finished) — no tap needed, including the
 * first-ever completed session. Capped at once per 90 seconds.
 */
object AdsManager {

    private const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3342467488268198/1086274279"

    private const val INTERSTITIAL_MIN_GAP_MS = 90_000L

    private var initialized = false
    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var lastInterstitialShownAt = 0L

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
}
