package com.example.ui.components

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.call.FirestoreMediaRelay
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

@Composable
fun WebRtcVideoSurface(
    videoTrack: VideoTrack?,
    eglBase: EglBase,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val holder = remember(eglBase) { WebRtcSinkHolder() }

    DisposableEffect(eglBase) {
        onDispose {
            holder.release()
        }
    }

    AndroidView(
        factory = { context ->
            createRenderer(context, eglBase, mirror, isOverlay).also {
                holder.renderer = it
                holder.attach(videoTrack)
            }
        },
        update = { renderer ->
            renderer.setMirror(mirror)
            holder.renderer = renderer
            holder.attach(videoTrack)
        },
        modifier = modifier
    )
}

private fun createRenderer(
    context: Context,
    eglBase: EglBase,
    mirror: Boolean,
    isOverlay: Boolean
): SurfaceViewRenderer {
    return SurfaceViewRenderer(context).apply {
        init(eglBase.eglBaseContext, null)
        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        setEnableHardwareScaler(true)
        setMirror(mirror)
        if (isOverlay) {
            setZOrderMediaOverlay(true)
        }
    }
}

private class WebRtcSinkHolder {
    var renderer: SurfaceViewRenderer? = null
    private var attachedTrack: VideoTrack? = null

    fun attach(nextTrack: VideoTrack?) {
        val currentRenderer = renderer ?: return
        if (attachedTrack === nextTrack) return
        try {
            attachedTrack?.removeSink(currentRenderer)
        } catch (_: Throwable) {
        }
        attachedTrack = nextTrack
        if (nextTrack != null) {
            try {
                nextTrack.addSink(currentRenderer)
            } catch (_: Throwable) {
            }
        }
    }

    fun release() {
        val currentRenderer = renderer
        if (currentRenderer != null) {
            try {
                attachedTrack?.removeSink(currentRenderer)
            } catch (_: Throwable) {
            }
            try {
                currentRenderer.release()
            } catch (_: Throwable) {
            }
        }
        attachedTrack = null
        renderer = null
    }
}

@Composable
fun CameraXPreviewAndRelaySurface(
    isFrontCamera: Boolean,
    enableRelayFrameCapture: Boolean,
    relayMaxDimension: Int = 360,
    relayQuality: Int = 44,
    relayIntervalMs: Long = 280L,
    onFrameEncoded: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnFrame = rememberUpdatedState(onFrameEncoded)
    val latestMaxDim = rememberUpdatedState(relayMaxDimension)
    val latestQuality = rememberUpdatedState(relayQuality)
    val latestIntervalMs = rememberUpdatedState(relayIntervalMs)
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(isFrontCamera, enableRelayFrameCapture, lifecycleOwner) {
        var boundProvider: ProcessCameraProvider? = null
        val analysisExecutor = if (enableRelayFrameCapture) {
            Executors.newSingleThreadExecutor()
        } else {
            null
        }
        val lastSentAtMs = AtomicLong(0L)
        val future = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        future.addListener({
            try {
                val provider = future.get()
                boundProvider = provider
                val preview = Preview.Builder().build().apply {
                    setSurfaceProvider(previewView.surfaceProvider)
                }
                val selector = if (isFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                provider.unbindAll()

                if (enableRelayFrameCapture && analysisExecutor != null) {
                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(640, 480),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .apply {
                            setAnalyzer(analysisExecutor) { proxy ->
                                try {
                                    val now = System.currentTimeMillis()
                                    if (now - lastSentAtMs.get() >= latestIntervalMs.value) {
                                        lastSentAtMs.set(now)
                                        val encoded = FirestoreMediaRelay.encodeImageProxyToBase64(
                                            imageProxy = proxy,
                                            maxDimension = latestMaxDim.value,
                                            quality = latestQuality.value
                                        )
                                        if (!encoded.isNullOrEmpty()) {
                                            latestOnFrame.value(encoded)
                                        }
                                    }
                                } finally {
                                    proxy.close()
                                }
                            }
                        }
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, imageAnalysis)
                } else {
                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                }
            } catch (_: Throwable) {
            }
        }, mainExecutor)

        onDispose {
            try {
                boundProvider?.unbindAll()
            } catch (_: Throwable) {
            }
            analysisExecutor?.shutdownNow()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}
