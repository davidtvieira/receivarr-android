package tv.receivarr.app.core.player

import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import java.util.concurrent.atomic.AtomicInteger
import tv.receivarr.core.BuildConfig
import tv.receivarr.app.core.net.Http

/** Builds the app's players and stream sources: one set of buffering, decoder and TS rules. */
@OptIn(UnstableApi::class)
class PlayerFactory(
    private val context: Context,
    /** Settings' video decoder is on Software. */
    private val preferSoftware: () -> Boolean = { false },
    /**
     * Let the TS reader find where pictures start, for streams without access unit delimiters.
     * It hands each field of an interlaced picture over on its own, which TV decoders take but
     * phone decoders don't (nothing shows, or it freezes or turns green): off there.
     */
    private val splitAccessUnits: Boolean = true,
    /** How much video is held before playing starts, in ms (Settings, else the server's). */
    private val startBuffer: () -> Int,
    /** Local rewind's length in seconds (Settings); 0 = off. */
    private val localRewind: () -> Int = { 0 },
) {
    val startBufferMs: Int get() = startBuffer()

    /** How much the main player keeps behind the picture, as set now; 0 = none. */
    val localRewindMs: Long get() = localRewind() * 1_000L

    /** Software video decoders go first: picked in Settings. */
    val softwareVideo: Boolean get() = preferSoftware()

    /** The app's buffering rules; [keepBehindMs] > 0: local rewind's too. */
    fun loadControl(keepBehindMs: Long = 0): DefaultLoadControl {
        val startMs = startBufferMs
        // A bigger start buffer also keeps more ahead while playing.
        val maxMs = maxOf(30_000, startMs * 5)
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                maxOf(startMs, 2_000),
                // Local rewind: the stream carries on arriving while the viewer is back in it or paused.
                if (keepBehindMs > 0) (keepBehindMs + 30_000).toInt() else maxMs,
                startMs, maxOf(startMs, 1_500),
            )
            .apply {
                if (keepBehindMs > 0) {
                    setBackBuffer(keepBehindMs.toInt(), true)
                    setTargetBufferBytes((rewindBudgetBytes() + (32L shl 20)).toInt())
                }
            }
            .build()
    }

    /** A bare player with the app's buffering and decoder rules (also used by Multiview's screens). */
    fun newPlayer(meter: FrameRateMeter = FrameRateMeter(), keepBehindMs: Long = 0): ExoPlayer {
        val loadControl = loadControl(keepBehindMs)
        // Debug builds on an emulator without a host GPU: its "goldfish" decoders freeze there, so
        // they go last (set with `adb shell setprop debug.receivarr.softdecoder 1`). On emulators with a
        // GPU the software decoder can't draw instead; real TVs have no goldfish decoders at all.
        val softFirst = BuildConfig.DEBUG && systemProperty("debug.receivarr.softdecoder") == "1"
        val codecs = MediaCodecSelector { mime, secure, tunneling ->
            MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
                .let { list -> if (softFirst) list.sortedBy { "goldfish" in it.name } else list }
                .let { list -> if (softwareVideo && mime.startsWith("video/")) list.sortedByDescending { it.softwareOnly } else list }
        }
        // The usual renderers, with the video one that evens out frame times.
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>,
            ) {
                out.add(
                    SmoothVideoRenderer(
                        MediaCodecVideoRenderer.Builder(context)
                            .setMediaCodecSelector(mediaCodecSelector)
                            .setEnableDecoderFallback(enableDecoderFallback)
                            .setEventHandler(eventHandler)
                            .setEventListener(eventListener)
                            .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                            .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY),
                        meter,
                    ),
                )
            }
        }
        return ExoPlayer.Builder(context, renderers.setMediaCodecSelector(codecs))
            .setLoadControl(loadControl)
            // Keeps the stream coming with the screen off, and pauses when headphones are pulled out.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    /**
     * [openStreams]: counts this connection while it is open (the main player's own stream).
     * [live]: a live channel that can be jumped ahead in (see [SkippableExtractors]).
     */
    fun mediaSource(
        url: String, openStreams: AtomicInteger? = null, live: Boolean = false, about: MediaMetadata = MediaMetadata.EMPTY,
        rewind: RewindHolder? = null,
    ): MediaSource {
        val ok = OkHttpDataSource.Factory(Http.client)
        val counting: DataSource.Factory = if (openStreams == null) ok else DataSource.Factory { CountedSource(ok.createDataSource(), openStreams) }
        val metered = if (rewind == null) counting else DataSource.Factory { MeteredSource(counting.createDataSource(), rewind) }
        val data: DataSource.Factory = if (!live) counting else DataSource.Factory { FromNowDataSource(metered.createDataSource()) }
        val item = MediaItem.Builder().setUri(url).setMediaMetadata(about).build()
        if (url.endsWith(".m3u8")) return HlsMediaSource.Factory(counting).createMediaSource(item)
        // Live MPEG-TS: start on the first keyframe-like access unit instead of waiting for an IDR.
        val split = if (splitAccessUnits) DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS else 0
        val extractors = DefaultExtractorsFactory().setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or split,
        )
        val source = ProgressiveMediaSource.Factory(data, if (live) SkippableExtractors(extractors) else extractors)
            .setContinueLoadingCheckIntervalBytes(256 * 1024)
            .createMediaSource(item)
        return if (live && rewind != null) RewindingSource(source, rewind) else source
    }
}

/** An Android system property ("" when unset or unreadable). */
@android.annotation.SuppressLint("PrivateApi")
fun systemProperty(name: String): String = runCatching {
    Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as String
}.getOrDefault("")

/** A data source that counts itself in [open] while its connection is open. */
@OptIn(UnstableApi::class)
private class CountedSource(private val inner: DataSource, private val open: AtomicInteger) : DataSource by inner {
    private var counted = false

    override fun open(dataSpec: DataSpec): Long {
        val n = inner.open(dataSpec)
        if (!counted) { counted = true; open.incrementAndGet() }
        return n
    }

    override fun close() {
        try {
            inner.close()
        } finally {
            if (counted) { counted = false; open.decrementAndGet() }
        }
    }
}
