package com.thelightphone.nature

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.sdk.checkPermission
import com.thelightphone.sdk.rememberPermissionRequestLauncher
import com.thelightphone.sdk.shared.LightServiceMethod
import com.thelightphone.sdk.shared.getOrNull
import com.thelightphone.sdk.ui.LightCameraCapture
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

private const val CAMERA = "android.permission.CAMERA"

/**
 * The PLANTS tab: a live viewfinder, immediately.
 *
 * Tapping PLANTS means "identify a plant", and any screen in between would be a screen
 * asking the user to confirm what they already said. The camera is therefore the tab's
 * root, which is also why FOUND is the tab the tool opens on — launching Nature must
 * never switch a camera on by itself.
 *
 * Permission goes through the SDK's own broker rather than Android's. Unlike location,
 * which LightOS refuses to grant a sideloaded tool, CAMERA is in the server's grantable
 * set, so this is the supported route and it needs no restricted-API opt-out.
 */
@Composable
fun ColumnScope.PlantCaptureScreen(
    busy: Boolean,
    error: String?,
    onCaptured: (ByteArray) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onOpenAlbum: () -> Unit,
    onPermissionPrompt: () -> Unit,
) {
    val strings = LocalStrings.current

    if (busy) {
        Message(strings.identifying)
        return
    }
    if (error != null) {
        // Tapping anywhere goes back to the viewfinder. The bottom bar is three fixed
        // destinations and the top bar has no back arrow at a tab root, so the message
        // itself has to be the way out — and after a failed photo the only thing anyone
        // wants is another go at it.
        Message("$error\n\n${strings.tapToTryAgain}", onTap = onRetry)
        return
    }

    val launcher = rememberPermissionRequestLauncher(CAMERA)
    // Re-created after a grant so the viewfinder starts rather than sitting on its
    // permission notice — the same trick the messages example uses.
    var attempt by remember { mutableStateOf(0) }

    key(attempt) {
        LightCameraCapture(
            onCaptured = onCaptured,
            onClose = onClose,
            checkCameraPermission = {
                val granted = checkPermission(CAMERA).getOrNull()?.permissionResult ==
                    LightServiceMethod.GetPermission.Result.Granted
                Result.success(granted)
            },
            launchCameraPermissionRequest = {
                // Stay on PLANTS when Light's prompt closes (it pauses the tool).
                onPermissionPrompt()
                launcher?.launch()
                attempt++
            },
            // weight, not fillMaxSize: inside the chrome's Column the viewfinder must
            // take the space between the two bars and no more, or it measures against
            // the whole screen and the top bar loses its title.
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // PLANTS → ALBUM (AlbumScreen.kt): in the camera's own strip, the one row it leaves visible
            onOpenAlbum = onOpenAlbum,
        )
    }
}

/** PLANTS before a Pl@ntNet key is entered. Tapping it opens the key editor. */
@Composable
fun ColumnScope.PlantNetKeyNotice(onEnterKey: () -> Unit) {
    Message(LocalStrings.current.plantNetKeyNeeded, onTap = onEnterKey)
}

/** The result of checking a Pl@ntNet key; tapping anywhere moves on. */
@Composable
fun ColumnScope.KeyResultScreen(text: String, onTap: () -> Unit) {
    Message(text, onTap = onTap)
}

/** Placeholder for the BIRDS tab until the recorder lands (section 5). */
@Composable
fun ColumnScope.BirdRecorderScreen() {
    Message(
        "Bird sound identification isn't built yet.\n\n" +
            "Next: record with the SDK's recorder, then run whoBIRD's model on it.",
    )
}

@Composable
private fun ColumnScope.Message(text: String, onTap: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .let { if (onTap != null) it.lightClickable(onClick = onTap) else it }
            .padding(horizontal = 1f.gridUnitsAsDp()),
        contentAlignment = Alignment.Center,
    ) {
        LightText(text = text, variant = LightTextVariant.Copy, align = TextAlign.Center)
    }
}
