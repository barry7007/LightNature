package com.thelightphone.sdk

import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.IdentityHashMap

/**
 * LOCAL ADDITION (not upstream). Ported from light-botany, where it was written for the
 * same job; see the note below on why it lives in `sdk/client` rather than in the tool.
 *
 * Shows photos in colour by switching the system display grayscale filter off while a screen
 * that wants colour is visible, and back on when it goes away.
 *
 * LightOS renders the entire UI in grayscale through Android's accessibility "monochromacy"
 * daltonizer — the LP3 has an ordinary colour LCD, not e-ink, so a photo is grey only because
 * of that filter. LightOS turns it off itself while its own Camera and Album show photos;
 * this is the same move, for a tool.
 *
 * **Tracks holders by identity rather than counting**, which the SDK's lifecycle makes
 * necessary: `LightActivity.onResume` calls `notifyWillShow` on the current screen, while
 * `onPause` calls `notifyAppPause` and *not* `notifyWillHide`. Show and hide are therefore
 * unbalanced — every trip out of the tool and back would add one to a counter that nothing
 * ever takes away, and the first screen to close would leave the whole phone in colour.
 * Re-acquiring with the same holder is a no-op here, so that cannot happen.
 *
 * Holders are identified by the screen's own [SealedLightContext], of which each
 * `SimpleLightScreen` constructs exactly one — so the receiver of [acquireColourDisplay]
 * doubles as the token, and screens never have to invent one.
 *
 * **Giving up colour is deferred by one main-loop turn; taking it is immediate.** Navigation
 * calls `notifyWillHide()` on the outgoing screen *before* `notifyWillShow()` on the incoming
 * one, so Camera → Result would otherwise write "grayscale on" and then "grayscale off" in
 * consecutive statements — two writes to a system display filter, and a plausible grey blink
 * on the app's main path. Posting only the release means the incoming screen's acquire lands
 * first and the posted check finds the holder set non-empty, so nothing is written at all.
 *
 * Lives in `sdk/client`, not in the tool: `Settings.Secure` needs a `Context`, which the
 * plugin's forbidden-API scan blocks in tool modules while exempting SDK ones (see
 * `LightSdkPlugin.SDK_MODULES`). It is a **new** file adding an extension on
 * [SealedLightContext] — the sanctioned shape for an SDK capability, and it modifies nothing
 * upstream owns.
 *
 * Requires `WRITE_SECURE_SETTINGS`, which is signature|privileged|development: declaring it
 * does nothing until it is granted once per install, over adb:
 * ```
 * adb shell pm grant com.nature.lp3 \
 *   android.permission.WRITE_SECURE_SETTINGS
 * ```
 * Every write is wrapped, so without the grant photos simply stay grayscale — no crash.
 */
object LightGrayscale {
    /** Hidden `Settings.Secure` key; no public constant exists, used verbatim as the OS does. */
    private const val KEY_ENABLED = "accessibility_display_daltonizer_enabled"

    /**
     * Set while this process has the filter switched off, cleared once it is back on.
     * Persisted so a crash or a kill mid-photo can be detected and undone at the next launch —
     * otherwise the whole phone, not just this tool, would be left in colour.
     */
    private val SUSPENDED = booleanPreferencesKey("light_grayscale_suspended")

    /** DataStore writes suspend, but the callers are non-suspending lifecycle hooks. The flag
     *  is only a crash-recovery breadcrumb, so fire-and-forget on its own scope is enough. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Identity set: two different screens are never "equal", and re-adding the same screen
     *  does nothing. Guarded by this object's monitor, never touched off the main thread. */
    private val holders: MutableSet<Any> = Collections.newSetFromMap(IdentityHashMap())

    /** Runs the deferred half of [release]. Main looper because that is where the lifecycle
     *  hooks already run, so "one turn later" means "after this navigation has finished". */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Last state actually written ("is colour on"), so navigating between two colour screens
     *  doesn't rewrite the setting at every step. **Null, not false, until the first
     *  successful write** — a fresh process does not know what the filter is set to, and
     *  assuming "grayscale is on" would make [recoverIfLeftOff] a no-op in exactly the case
     *  it exists for: a previous process that died with the filter off. */
    private var appliedColour: Boolean? = null

    /** Call while photos are on screen; pair with [release]. Safe to call repeatedly. */
    @Synchronized
    fun acquire(holder: SealedLightContext) {
        holders.add(holder)
        // Immediate: this is the direction the user is waiting to see.
        sync(holder)
    }

    /** Deferred by one main-loop turn — see the class doc. A screen navigated *to* acquires
     *  in the same turn, and then this finds the set non-empty and does nothing. */
    @Synchronized
    fun release(holder: SealedLightContext) {
        holders.remove(holder)
        mainHandler.post {
            synchronized(this) { sync(holder) }
        }
    }

    /**
     * The tool has left the foreground: force grayscale back on so the rest of LightOS is
     * never left in colour behind us. Holders are kept, so the screen still open re-applies
     * colour through its [acquire] on the way back in (`onResume` → `willShow`).
     *
     * Immediate, and it drops any deferred [release] still queued: that would recompute from
     * a holder set which still (correctly) contains the paused screen, and switch colour back
     * on just as the tool disappears.
     */
    @Synchronized
    fun pauseForBackground(holder: SealedLightContext) {
        mainHandler.removeCallbacksAndMessages(null)
        apply(holder, wantColour = false)
    }

    /**
     * Crash/kill safety net: if a *previous* process left the filter off, put it back. Does
     * nothing once anything in this process holds colour, and re-checks that at apply time
     * because the DataStore read is asynchronous and a screen may have acquired meanwhile.
     */
    fun recoverIfLeftOff(holder: SealedLightContext) {
        synchronized(this) { if (holders.isNotEmpty()) return }
        scope.launch {
            val suspended = runCatching { holder.dataStore.data.first()[SUSPENDED] }
                .getOrNull() ?: false
            if (!suspended) return@launch
            synchronized(this@LightGrayscale) {
                if (holders.isEmpty()) apply(holder, wantColour = false)
            }
        }
    }

    private fun sync(holder: SealedLightContext) = apply(holder, wantColour = holders.isNotEmpty())

    private fun apply(holder: SealedLightContext, wantColour: Boolean) {
        if (appliedColour == wantColour) return
        val ok = runCatching {
            Settings.Secure.putInt(
                holder.androidContext.contentResolver,
                KEY_ENABLED,
                if (wantColour) 0 else 1,
            )
        }.getOrDefault(false)
        // Without the WRITE_SECURE_SETTINGS grant nothing changed, so don't record that it
        // did: a stale "suspended" flag would switch grayscale on at the next launch for no
        // reason, and remembering a state we never reached would suppress the next attempt.
        if (!ok) return
        appliedColour = wantColour
        scope.launch {
            runCatching { holder.dataStore.edit { it[SUSPENDED] = wantColour } }
        }
    }
}

/**
 * Show this screen's photos in colour for as long as it is visible.
 *
 * Wire it from the screen's lifecycle hooks rather than a `DisposableEffect`, so colour
 * follows LightOS's own show/hide rather than Compose recomposition. A tool that navigates
 * inside one [LightScreen] — as Nature does — holds colour for as long as it is open, which
 * is right: its own interface is white on black either way, so the only thing the filter
 * changes there is the photographs.
 * ```
 * override fun willShow() = lightContext.acquireColourDisplay()
 * override fun willHide() = lightContext.releaseColourDisplay()
 * override fun onAppPause() = lightContext.pauseColourDisplay()
 * ```
 */
fun SealedLightContext.acquireColourDisplay() = LightGrayscale.acquire(this)

fun SealedLightContext.releaseColourDisplay() = LightGrayscale.release(this)

fun SealedLightContext.pauseColourDisplay() = LightGrayscale.pauseForBackground(this)

/** Call once from the tool's initial screen: undoes a filter left off by a killed process. */
fun SealedLightContext.restoreGrayscaleIfLeftOff() = LightGrayscale.recoverIfLeftOff(this)
