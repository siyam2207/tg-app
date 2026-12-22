package com.siyam.tgapp

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** Size as shown on screen (rotation already applied). */
data class VideoInfo(val width: Int, val height: Int, val durationSec: Int) {
    val quality: Int get() = minOf(width, height)
}

fun readVideoInfo(file: File): VideoInfo {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(file.absolutePath)
        fun num(key: Int) = r.extractMetadata(key)?.toLongOrNull() ?: 0L
        var w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
        var h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
        val turned = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
        if (turned == 90L || turned == 270L) w = h.also { h = w }
        require(w > 0 && h > 0) { "This file has no readable video" }
        return VideoInfo(w, h, (num(MediaMetadataRetriever.METADATA_KEY_DURATION) / 1000).toInt())
    } finally {
        r.release()
    }
}

private fun bitrateFor(quality: Int) = when (quality) {
    720 -> 2_500_000
    480 -> 1_200_000
    360 -> 700_000
    else -> 400_000
}

/** Makes an H.264/AAC MP4 copy of [input] whose short side is [quality]. Uses the phone's video chip. */
@OptIn(UnstableApi::class)
suspend fun transcode(
    ctx: Context,
    input: File,
    output: File,
    source: VideoInfo,
    quality: Int,
    onProgress: (Int) -> Unit,
) = withContext(Dispatchers.Main) {
    // Presentation takes the output height; for upright videos the short side is the width.
    val outHeight = if (source.width >= source.height) quality
    else (quality.toFloat() * source.height / source.width / 2).roundToInt() * 2

    var transformer: Transformer? = null
    val progress = launch {
        val holder = ProgressHolder()
        while (isActive) {
            delay(500)
            if (transformer?.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
        }
    }
    try {
        suspendCancellableCoroutine<Unit> { cont ->
            val encoder = DefaultEncoderFactory.Builder(ctx)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrateFor(quality)).build())
                .build()
            val t = Transformer.Builder(ctx)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoder)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        cont.resumeWithException(exportException)
                    }
                })
                .build()
            transformer = t
            val item = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input)))
                .setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(outHeight))))
                .build()
            cont.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { t.cancel() } }
            t.start(item, output.absolutePath)
        }
    } finally {
        progress.cancel()
    }
}
