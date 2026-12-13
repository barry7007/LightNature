package com.thelightphone.sdk.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.view.View
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream

/**
 * Full-screen in-app camera: live CameraX preview, a shutter, a Photo/Selfie mode strip, and
 * a flash toggle (hidden when the active lens has no flash). Capturing hands the caller the
 * upright JPEG bytes via [onCaptured]; [onClose] leaves the camera. Never leaves the app.
 *
 * Host apps must declare [android.Manifest.permission.CAMERA] and drive
 * [checkCameraPermission] / [launchCameraPermissionRequest] (e.g. a standard Compose
 * `RequestPermission` launcher wrapped in `key(granted)`), mirroring [LightQrCodeScanner].
 */
@Composable
fun LightCameraCapture(
    onCaptured: (ByteArray) -> Unit,
    onClose: () -> Unit,
    checkCameraPermission: suspend () -> Result<Boolean>,
    launchCameraPermissionRequest: suspend () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * When set, an ALBUM entry after PHOTO · SELFIE in the mode strip that calls this: pick a
     * photo already taken instead (Nature, Spør; 2026-11-13). The strip is the one row of the
     * camera that stays visible — the camera covers the host's top bar.
     */
    onOpenAlbum: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LightThemeTokens.colors
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    var launchedPermissionRequest by remember { mutableStateOf(false) }
    var uiState by remember { mutableStateOf(LightCameraUiState.Loading) }

    // Same permission flow as LightQrCodeScanner (broker-free; host drives the lambdas).
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val permissionCheck = checkCameraPermission()
            if (permissionCheck.isFailure) {
                uiState = LightCameraUiState.PermissionError
            } else if (permissionCheck.getOrNull() == false) {
                if (!launchedPermissionRequest) {
                    launchCameraPermissionRequest()
                    launchedPermissionRequest = true
                } else {
                    uiState = LightCameraUiState.PermissionDenied
                }
            } else {
                uiState = LightCameraUiState.Active
            }
        }
    }

    var mode by remember { mutableStateOf(LightCaptureMode.Photo) }
    var flash by remember { mutableStateOf(LightFlashMode.Off) }
    var hasFlash by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }

    val onCapturedState = rememberUpdatedState(onCaptured)
    val onCloseState = rememberUpdatedState(onClose)

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        }
    }

    // Lens follows the selected mode (Photo → back, Selfie → front). Only the lens differs.
    LaunchedEffect(mode) {
        controller.cameraSelector = when (mode) {
            LightCaptureMode.Selfie -> CameraSelector.DEFAULT_FRONT_CAMERA
            else -> CameraSelector.DEFAULT_BACK_CAMERA
        }
    }
    LaunchedEffect(flash) {
        controller.imageCaptureFlashMode = when (flash) {
            LightFlashMode.On -> ImageCapture.FLASH_MODE_ON
            LightFlashMode.Auto -> ImageCapture.FLASH_MODE_AUTO
            LightFlashMode.Off -> ImageCapture.FLASH_MODE_OFF
        }
    }
    // Re-check the flash unit after the camera (re)binds; hide/disable flash on lenses without
    // one (e.g. most front cameras) and reset the mode to Off there.
    LaunchedEffect(mode, uiState) {
        if (uiState != LightCameraUiState.Active) return@LaunchedEffect
        delay(300) // let the rebind settle so cameraInfo reflects the current lens
        hasFlash = runCatching { controller.cameraInfo?.hasFlashUnit() == true }.getOrDefault(false)
        if (!hasFlash) flash = LightFlashMode.Off
    }

    fun capture() {
        if (capturing || uiState != LightCameraUiState.Active) return
        capturing = true
        controller.takePicture(
            mainExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bytes = runCatching { image.toUprightJpegBytes() }.getOrNull()
                    image.close()
                    capturing = false
                    if (bytes != null) onCapturedState.value(bytes)
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                }
            },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        if (uiState == LightCameraUiState.Active) {
            LightCameraPreview(
                controller = controller,
                lifecycleOwner = lifecycleOwner,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: close (X) on the left, flash toggle on the right when available.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 1f.gridUnitsAsDp(), vertical = 1f.gridUnitsAsDp()),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LightIcon(
                    icon = LightIcons.CLOSE,
                    size = 2f,
                    contentDescription = "Close camera",
                    modifier = Modifier.lightClickable { onCloseState.value() },
                )
                if (uiState == LightCameraUiState.Active && hasFlash) {
                    LightIcon(
                        icon = when (flash) {
                            LightFlashMode.On -> LightIcons.CAMERA_FLASH_ON
                            LightFlashMode.Auto -> LightIcons.CAMERA_FLASH_AUTO
                            LightFlashMode.Off -> LightIcons.CAMERA_FLASH_OFF
                        },
                        size = 2f,
                        contentDescription = "Flash: ${flash.name}",
                        modifier = Modifier.lightClickable { flash = flash.next() },
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (uiState != LightCameraUiState.Active) {
                    if (uiState == LightCameraUiState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else {
                        LightText(
                            text = if (uiState == LightCameraUiState.PermissionDenied) {
                                "Camera permission is required to take a photo."
                            } else {
                                "Error: unable to request camera permission!"
                            },
                            variant = LightTextVariant.Copy,
                            align = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 2f.gridUnitsAsDp()),
                        )
                    }
                }
            }

            if (uiState == LightCameraUiState.Active) {
                // Mode strip (extend LightCaptureMode with e.g. Video to add a third option).
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 0.75f.gridUnitsAsDp()),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    LightCaptureMode.entries.forEachIndexed { index, m ->
                        if (index > 0) Box(modifier = Modifier.padding(horizontal = 0.75f.gridUnitsAsDp()))
                        LightText(
                            text = m.label,
                            variant = LightTextVariant.Detail,
                            lighten = m != mode,
                            modifier = Modifier.lightClickable { mode = m },
                        )
                    }
                    if (onOpenAlbum != null) {
                        Box(modifier = Modifier.padding(horizontal = 0.75f.gridUnitsAsDp()))
                        LightText(
                            text = "ALBUM",
                            variant = LightTextVariant.Detail,
                            lighten = true,
                            modifier = Modifier.lightClickable(onClick = onOpenAlbum),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 1.5f.gridUnitsAsDp()),
                    contentAlignment = Alignment.Center,
                ) {
                    ShutterButton(enabled = !capturing, onClick = { capture() })
                }
            }
        }
    }
}

/** Shutter: a ring with a filled centre, in the theme's content colour. */
@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val content = LightThemeTokens.colors.content
    Box(
        modifier = Modifier
            .size(4.5f.gridUnitsAsDp())
            .clip(CircleShape)
            .border(width = 0.25f.gridUnitsAsDp(), color = content, shape = CircleShape)
            .let { if (enabled) it.lightClickable(onClick = onClick) else it },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(3.25f.gridUnitsAsDp())
                .clip(CircleShape)
                .background(content),
        )
    }
}

@Composable
private fun LightCameraPreview(
    controller: LifecycleCameraController,
    lifecycleOwner: LifecycleOwner,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                this.controller = controller
                addOnAttachStateChangeListener(
                    object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(view: View) {
                            runCatching { controller.bindToLifecycle(lifecycleOwner) }
                        }

                        override fun onViewDetachedFromWindow(view: View) {
                            controller.unbind()
                        }
                    },
                )
            }
        },
        update = { previewView ->
            if (previewView.isAttachedToWindow) {
                previewView.post { runCatching { controller.bindToLifecycle(lifecycleOwner) } }
            }
        },
    )
}

/**
 * Extracts the JPEG bytes from a captured [ImageProxy] and bakes the sensor rotation into the
 * pixels (so downstream decoders that ignore EXIF still show it upright).
 */
private fun ImageProxy.toUprightJpegBytes(): ByteArray {
    val buffer = planes[0].buffer
    val jpeg = ByteArray(buffer.remaining()).also { buffer.get(it) }
    val rotation = imageInfo.rotationDegrees
    if (rotation == 0) return jpeg

    val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    return ByteArrayOutputStream().use { out ->
        rotated.compress(Bitmap.CompressFormat.JPEG, 95, out)
        out.toByteArray()
    }
}

/** Capture modes shown in the strip. Photo = back lens, Selfie = front lens. */
private enum class LightCaptureMode(val label: String) {
    Photo("PHOTO"),
    Selfie("SELFIE"),
}

/** Flash modes cycled by the flash toggle. */
enum class LightFlashMode {
    Off,
    On,
    Auto,
    ;

    fun next(): LightFlashMode = entries[(ordinal + 1) % entries.size]
}

private enum class LightCameraUiState {
    Loading, PermissionError, PermissionDenied, Active
}
