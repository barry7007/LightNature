package com.thelightphone.nature

import com.thelightphone.sdk.callRemoteServiceMethod
import com.thelightphone.sdk.checkPermission
import com.thelightphone.sdk.shared.LightServiceMethod
import com.thelightphone.sdk.shared.getOrNull
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Where a find was made, through Light's location API (2026-11-16). Since LightOS 596 the
 * in-app prompt grants ACCESS_FINE_LOCATION and the API answers self-signed tools; before
 * that it said "untrusted caller" and Nature read Android's LocationManager after an adb grant.
 * Same shape as Sanntid's Tool Library build.
 */

const val FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"

private const val FIX_ATTEMPTS = 20
private const val FIX_POLL_MS = 500L

// LightOS hands back its last cached fix first, which can be hours old (seen 2026-11-16).
private const val MAX_FIX_AGE_MS = 2 * 60 * 1000L

suspend fun locationGranted(): Boolean =
    checkPermission(FINE_LOCATION).getOrNull()?.permissionResult ==
        LightServiceMethod.GetPermission.Result.Granted

/** A recent fix, or null without permission or after ~10 s with nothing fresh. */
suspend fun lightLocation(): Pair<Double, Double>? {
    if (!locationGranted()) return null
    callRemoteServiceMethod(LightServiceMethod.RequestLocationUpdates, Unit)
    try {
        repeat(FIX_ATTEMPTS) {
            val fix = callRemoteServiceMethod(LightServiceMethod.GetCurrentLocation, Unit).getOrNull()
            val latitude = fix?.latitude
            val longitude = fix?.longitude
            val age = fix?.timestampMs?.let { System.currentTimeMillis() - it }
            if (latitude != null && longitude != null && (age == null || age < MAX_FIX_AGE_MS)) {
                return latitude to longitude
            }
            delay(FIX_POLL_MS)
        }
        return null
    } finally {
        withContext(NonCancellable) {
            callRemoteServiceMethod(LightServiceMethod.ReleaseLocationUpdates, Unit)
        }
    }
}
