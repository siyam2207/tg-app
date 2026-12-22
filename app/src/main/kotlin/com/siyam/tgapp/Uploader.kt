package com.siyam.tgapp

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class Picked(val file: File, val name: String, val info: VideoInfo)

data class UploadState(
    val picked: Picked? = null,
    /** True while a file is being copied in or uploaded. */
    val running: Boolean = false,
    val status: String = "",
)

/** Copies the chosen video in, then sends it and its smaller copies one at a time. */
class Uploader(private val ctx: Context, private val repo: TdRepo, private val scope: CoroutineScope) {

    val state = MutableStateFlow(UploadState())
    private var job: Job? = null
    private val dir = File(ctx.cacheDir, "upload")

    fun pick(uri: Uri) {
        if (state.value.running) return
        state.value = UploadState(running = true, status = "Reading the video…")
        job = scope.launch {
            try {
                val picked = withContext(Dispatchers.IO) { copyIn(uri) }
                state.value = UploadState(picked = picked)
            } catch (e: CancellationException) {
                state.value = UploadState()
                throw e
            } catch (e: Exception) {
                state.value = UploadState(status = e.message ?: e.toString())
            }
        }
    }

    private suspend fun copyIn(uri: Uri): Picked {
        dir.deleteRecursively()
        dir.mkdirs()
        var name = "video.mp4"
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        val ext = name.substringAfterLast('.', "mp4")
        val file = File(dir, "source.$ext")
        val input = ctx.contentResolver.openInputStream(uri) ?: error("Can't open that file")
        input.use { src ->
            file.outputStream().use { out ->
                val buffer = ByteArray(1 shl 20)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = src.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            }
        }
        return Picked(file, name.substringBeforeLast('.'), readVideoInfo(file))
    }

    fun upload(chatId: Long, title: String, tags: String, qualities: List<Int>, onDone: () -> Unit) {
        val picked = state.value.picked ?: return
        if (state.value.running) return
        val source = picked.info
        val safeName = title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().take(60).ifBlank { "video" }
        fun caption(q: Int) = title.trim() + "\n" + (tags.trim() + " #${q}p").trim()
        fun say(text: String) { state.value = state.value.copy(status = text) }

        state.value = state.value.copy(running = true)
        job = scope.launch {
            var sent = 0
            val total = qualities.size + 1
            try {
                // the original goes last to be deleted, because every copy is made from it
                val original = File(dir, "$safeName ${source.quality}p.${picked.file.extension}")
                check(picked.file.renameTo(original)) { "Couldn't prepare the file" }
                state.value = state.value.copy(picked = picked.copy(file = original))
                say("1/$total: uploading ${source.quality}p…")
                repo.sendVideo(chatId, original.absolutePath, caption(source.quality), source.durationSec, source.width, source.height)
                sent++
                for ((i, q) in qualities.sortedDescending().withIndex()) {
                    val out = File(dir, "$safeName ${q}p.mp4")
                    val step = "${i + 2}/$total"
                    say("$step: converting to ${q}p…")
                    transcode(ctx, original, out, source, q) { say("$step: converting to ${q}p… $it%") }
                    val info = withContext(Dispatchers.IO) { readVideoInfo(out) }
                    say("$step: uploading ${q}p…")
                    repo.sendVideo(chatId, out.absolutePath, caption(q), info.durationSec, info.width, info.height)
                    out.delete()
                    sent++
                }
                state.value = UploadState(status = "Done: $sent of $total uploaded")
            } catch (e: CancellationException) {
                state.value = UploadState(status = "Cancelled: $sent of $total uploaded")
                throw e
            } catch (e: Exception) {
                state.value = UploadState(status = "Stopped after $sent of $total: ${e.message ?: e}")
            } finally {
                dir.deleteRecursively()
                if (sent > 0) onDone()
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }
}
