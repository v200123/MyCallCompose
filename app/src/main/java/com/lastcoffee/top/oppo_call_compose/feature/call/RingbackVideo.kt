package com.lastcoffee.top.oppo_call_compose.feature.call

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import com.lastcoffee.top.oppo_call_compose.data.BadgeRule
import kotlinx.coroutines.delay

private const val EXIT_FADE_MS = 280

internal class RingbackPlayback(
    val revision: Long,
    val playCount: Int,
    val deadlineMillis: Long?,
    val onStarted: () -> Unit,
    val onFinished: () -> Unit,
    val onError: () -> Unit,
)

internal data class RingbackTimeline(val startMillis: Long, val clipMillis: Long) {
    /** Avoid exposing a black final frame or the first fraction of another loop at pickup. */
    fun visualEndMillis(deadline: Long?, playCount: Int): Long? {
        if (clipMillis <= 0) return deadline
        val lastPlayEnd = if (playCount > 0) startMillis + clipMillis * playCount else null
        if (deadline == null) return lastPlayEnd
        val end = minOf(deadline, lastPlayEnd ?: deadline)
        val total = end - startMillis
        val partialLoop = total % clipMillis
        return if (total >= clipMillis && partialLoop <= minOf(750L, clipMillis / 4)) end - partialLoop else end
    }
}

@Composable
internal fun RingbackVideoLayer(
    path: String?,
    playback: RingbackPlayback?,
    badgeRule: BadgeRule?,
    compactHeader: Boolean,
) {
    var firstFrame by remember { mutableStateOf<RingbackTimeline?>(null) }
    val timeline = firstFrame
    if (path == null && timeline == null) return

    val opacity = remember { Animatable(0f) }
    // Keep the last badge layout stable while the video fades back to the wallpaper.
    var displayedBadge by remember { mutableStateOf(badgeRule to compactHeader) }
    if (path != null) SideEffect { displayedBadge = badgeRule to compactHeader }
    val fadeOut = tween<Float>(EXIT_FADE_MS, easing = EaseInOutSine)
    LaunchedEffect(path, timeline, playback?.deadlineMillis, playback?.playCount) {
        when {
            path == null -> {
                if (opacity.value > 0f) opacity.animateTo(0f, fadeOut)
                firstFrame = null
            }
            timeline != null && playback != null -> {
                opacity.animateTo(1f, tween(380, easing = EaseInOutSine))
                val end = timeline.visualEndMillis(playback.deadlineMillis, playback.playCount)
                if (end != null) {
                    // Only fade the image. Playback and call deadlines are owned by the rule.
                    delay(end - SystemClock.elapsedRealtime() - EXIT_FADE_MS - 80L)
                    opacity.animateTo(0f, fadeOut)
                }
            }
            else -> opacity.snapTo(0f)
        }
    }
    // Lay out the whole layer ahead of time. TextureView needs a draw to deliver a frame.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value.coerceAtLeast(0.001f) }) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { RingbackVideoView(it) { frame -> firstFrame = frame } },
            update = { view ->
                if (path == null) view.freeze() else view.bind(path, playback)
            },
            onRelease = { it.release() },
        )
        // The single 40% mask and badges fade with the video, below the call controls.
        Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        val (rule, compact) = displayedBadge
        if (rule != null) InCallRingbackBadges(rule, compact, animated = timeline != null)
    }
}

/** TextureView keeps the wallpaper visible until the decoder has supplied a real frame. */
internal class RingbackVideoView(
    context: Context,
    private val onFrameReady: (RingbackTimeline?) -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener {
    private var path: String? = null
    private var playback: RingbackPlayback? = null
    private var player: MediaPlayer? = null
    var prepared = false
        private set
    private var started = false
    private var failed = false
    var frameReady = false
        private set
    private var completedPlays = 0

    val isPlaying get() = started && player?.isPlaying == true
    val currentPosition get() = if (started) player?.currentPosition ?: 0 else 0

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun bind(file: String, request: RingbackPlayback?) {
        // A failed speculative prepare gets one fresh attempt when the rule actually starts.
        val retryPreload = failed && playback == null && request != null
        if (path != file || retryPreload || (playback != null && playback?.revision != request?.revision)) {
            release()
            path = file
        }
        playback = request
        if (player == null) {
            surfaceTexture?.let { prepare(it) }
        } else {
            startIfReady()
        }
    }

    private fun prepare(texture: SurfaceTexture) {
        val file = path ?: return
        if (player != null || failed) return
        val media = MediaPlayer()
        player = media
        runCatching {
            media.setAudioAttributes(callAudioAttributes)
            val surface = Surface(texture)
            try {
                media.setSurface(surface)
            } finally {
                surface.release()
            }
            media.setOnVideoSizeChangedListener { _, w, h -> fitVideo(w, h) }
            media.setOnPreparedListener {
                prepared = true
                fitVideo(it.videoWidth, it.videoHeight)
                startIfReady()
            }
            media.setOnCompletionListener {
                val request = playback ?: return@setOnCompletionListener
                if (++completedPlays < request.playCount) runCatching { it.start() }.onFailure { fail() }
                else request.onFinished()
            }
            media.setOnErrorListener { _, _, _ -> fail(); true }
            media.setDataSource(file)
            media.prepareAsync()
        }.onFailure { fail() }
    }

    private fun startIfReady() {
        val request = playback ?: return
        val media = player ?: return
        if (!prepared || started) return
        runCatching {
            media.isLooping = request.playCount == 0
            media.start()
        }.onSuccess {
            started = true
            request.onStarted()
        }.onFailure { fail() }
    }

    private fun fail() {
        releasePlayer()
        failed = true
        // Preloading must not advance the dialing step or show a playback error.
        playback?.onError?.invoke()
    }

    /** Stop sound and callbacks now, but keep the last texture through the exit fade. */
    fun freeze() {
        if (path == null) return
        path = null
        playback = null
        if (started) runCatching { player?.pause() }.onFailure { releasePlayer() }
        started = false
    }

    fun release() {
        path = null
        playback = null
        releasePlayer()
        failed = false
        frameReady = false
        onFrameReady(null)
    }

    private fun releasePlayer() {
        player?.apply {
            setOnPreparedListener(null)
            setOnVideoSizeChangedListener(null)
            setOnCompletionListener(null)
            setOnErrorListener(null)
            release()
        }
        player = null
        started = false
        prepared = false
        completedPlays = 0
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        prepare(texture)
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
        if (started && !frameReady) {
            val media = player ?: return
            frameReady = true
            onFrameReady(RingbackTimeline(SystemClock.elapsedRealtime() - media.currentPosition, media.duration.toLong()))
        }
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        if (prepared) player?.let { fitVideo(it.videoWidth, it.videoHeight) }
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        releasePlayer()
        frameReady = false
        onFrameReady(null)
        return true
    }

    private fun fitVideo(videoWidth: Int, videoHeight: Int) {
        if (videoWidth <= 0 || videoHeight <= 0 || width <= 0 || height <= 0) return
        val ratio = (videoWidth.toFloat() / videoHeight) / (width.toFloat() / height)
        setTransform(Matrix().apply {
            setScale(minOf(1f, ratio), minOf(1f, 1f / ratio), width / 2f, height / 2f)
        })
    }
}
