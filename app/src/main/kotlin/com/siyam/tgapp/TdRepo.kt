package com.siyam.tgapp

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.IOException
import java.util.concurrent.CountDownLatch
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class TdException(val code: Int, message: String) : Exception(message)

/** Thin wrapper around the TDLib client: auth, chat listing, video listing, file streaming. */
class TdRepo(private val ctx: Context) {

    private var client: Client? = null
    private var apiId = 0
    private var apiHash = ""

    val authState = MutableStateFlow<TdApi.AuthorizationState?>(null)

    fun start(apiId: Int, apiHash: String) {
        if (client != null) return
        this.apiId = apiId
        this.apiHash = apiHash
        Client.execute(TdApi.SetLogVerbosityLevel(1))
        client = Client.create({ obj -> onUpdate(obj) }, null, null)
    }

    /** Outcome of sent messages, keyed by the temporary message id. */
    private val sends = java.util.concurrent.ConcurrentHashMap<Long, CompletableDeferred<String?>>()

    private fun sendResult(tempId: Long) = sends.getOrPut(tempId) { CompletableDeferred() }

    private fun onUpdate(obj: TdApi.Object) {
        if (obj is TdApi.UpdateMessageSendSucceeded) sendResult(obj.oldMessageId).complete(null)
        if (obj is TdApi.UpdateMessageSendFailed) sendResult(obj.oldMessageId).complete(obj.error.message)
        if (obj is TdApi.UpdateAuthorizationState) {
            val state = obj.authorizationState
            if (state is TdApi.AuthorizationStateWaitTdlibParameters) {
                val p = TdApi.SetTdlibParameters()
                p.useTestDc = false
                p.databaseDirectory = ctx.filesDir.absolutePath + "/td"
                p.filesDirectory = ctx.filesDir.absolutePath + "/td-files"
                p.databaseEncryptionKey = ByteArray(0)
                p.useFileDatabase = true
                p.useChatInfoDatabase = true
                p.useMessageDatabase = true
                p.useSecretChats = false
                p.apiId = apiId
                p.apiHash = apiHash
                p.systemLanguageCode = "en"
                p.deviceModel = Build.MODEL
                p.systemVersion = Build.VERSION.RELEASE
                p.applicationVersion = "0.1.0"
                client?.send(p, null)
            }
            authState.value = state
        }
    }

    // ---- calling helpers -------------------------------------------------

    suspend fun call(f: TdApi.Function<*>): TdApi.Object = suspendCancellableCoroutine { cont ->
        val c = client
        if (c == null) {
            cont.resumeWithException(TdException(-1, "TDLib not started"))
        } else {
            c.send(f) { r ->
                if (r is TdApi.Error) cont.resumeWithException(TdException(r.code, r.message))
                else cont.resume(r)
            }
        }
    }

    fun callBlocking(f: TdApi.Function<*>): TdApi.Object {
        val c = client ?: throw IOException("TDLib not started")
        val latch = CountDownLatch(1)
        var result: TdApi.Object? = null
        c.send(f) { r -> result = r; latch.countDown() }
        latch.await()
        val r = result!!
        if (r is TdApi.Error) throw IOException("TDLib error ${r.code}: ${r.message}")
        return r
    }

    // ---- auth ------------------------------------------------------------

    suspend fun sendPhone(phone: String) { call(TdApi.SetAuthenticationPhoneNumber(phone, null)) }
    suspend fun sendCode(code: String) { call(TdApi.CheckAuthenticationCode(code)) }
    suspend fun sendPassword(pw: String) { call(TdApi.CheckAuthenticationPassword(pw)) }

    // ---- chats -----------------------------------------------------------

    suspend fun listChats(): List<Pair<Long, String>> {
        try {
            call(TdApi.LoadChats(TdApi.ChatListMain(), 200))
        } catch (e: TdException) {
            // 404 just means everything is already loaded
        }
        val chats = call(TdApi.GetChats(TdApi.ChatListMain(), 200)) as TdApi.Chats
        return chats.chatIds.map { id ->
            val chat = call(TdApi.GetChat(id)) as TdApi.Chat
            id to chat.title
        }
    }

    // ---- upload ----------------------------------------------------------

    /** Posts a local video file to [chatId] and returns once Telegram has all of it. */
    suspend fun sendVideo(chatId: Long, path: String, caption: String, durationSec: Int, width: Int, height: Int) {
        val content = TdApi.InputMessageVideo()
        content.video = TdApi.InputFileLocal(path)
        content.addedStickerFileIds = IntArray(0)
        content.duration = durationSec
        content.width = width
        content.height = height
        content.supportsStreaming = true
        content.caption = TdApi.FormattedText(caption, arrayOf())
        val request = TdApi.SendMessage()
        request.chatId = chatId
        request.inputMessageContent = content
        val temp = call(request) as TdApi.Message
        try {
            val error = sendResult(temp.id).await()
            if (error != null) throw TdException(-1, "Upload failed: $error")
        } catch (e: kotlinx.coroutines.CancellationException) {
            client?.send(TdApi.DeleteMessages(chatId, longArrayOf(temp.id), true), null)
            throw e
        } finally {
            sends.remove(temp.id)
        }
    }

    // ---- videos ----------------------------------------------------------

    suspend fun loadVideos(chatId: Long, maxMessages: Int = 3000): List<VideoItem> {
        val out = mutableListOf<VideoItem>()
        var from = 0L
        var fetched = 0
        while (fetched < maxMessages) {
            val msgs = (call(TdApi.GetChatHistory(chatId, from, 0, 100, false)) as TdApi.Messages).messages
            if (msgs.isEmpty()) break
            fetched += msgs.size
            for (m in msgs) toItem(chatId, m)?.let { out.add(it) }
            from = msgs.last().id
        }
        return out
    }

    private fun toItem(chatId: Long, m: TdApi.Message): VideoItem? {
        val c = m.content
        val file: TdApi.File
        val fileName: String
        val duration: Int
        val caption: String
        val thumb: Int
        when (c) {
            is TdApi.MessageVideo -> {
                file = c.video.video
                fileName = c.video.fileName ?: ""
                duration = c.video.duration
                thumb = c.video.thumbnail?.file?.id ?: 0
                caption = c.caption?.text ?: ""
            }
            is TdApi.MessageDocument -> {
                val mime = c.document.mimeType ?: ""
                val name = c.document.fileName ?: ""
                val isVideo = mime.startsWith("video/") ||
                    name.lowercase().let { it.endsWith(".mkv") || it.endsWith(".mp4") || it.endsWith(".webm") }
                if (!isVideo) return null
                file = c.document.document
                fileName = name
                duration = 0
                thumb = c.document.thumbnail?.file?.id ?: 0
                caption = c.caption?.text ?: ""
            }
            else -> return null
        }
        val size = maxOf(file.size, file.expectedSize)
        val label = caption.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
            ?: fileName.substringBeforeLast('.').ifBlank { "Video ${m.id}" }
        val (series, episode) = parseSeries(label)
        return VideoItem(chatId, m.id, file.id, size, label, series, episode, duration, thumb, "$caption $fileName")
    }

    // ---- thumbnails ------------------------------------------------------

    private val thumbCache = java.util.concurrent.ConcurrentHashMap<Int, String>()

    fun cachedThumb(fileId: Int): String? = thumbCache[fileId]

    suspend fun thumbPath(fileId: Int): String? {
        thumbCache[fileId]?.let { return it }
        return try {
            val f = call(TdApi.DownloadFile(fileId, 1, 0, 0, true)) as TdApi.File
            val path = f.local.path
            if (f.local.isDownloadingCompleted && !path.isNullOrEmpty()) {
                thumbCache[fileId] = path
                path
            } else null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    // ---- streaming -------------------------------------------------------

    fun startDownload(fileId: Int, offset: Long) {
        client?.send(TdApi.DownloadFile(fileId, 32, offset, 0, false), null)
    }

    /** Removes the locally cached copy of a file (it stays on Telegram). */
    fun deleteFile(fileId: Int) {
        client?.send(TdApi.DeleteFile(fileId), null)
    }

    /** Deletes every cached download. */
    suspend fun clearCache() {
        val o = TdApi.OptimizeStorage()
        o.size = 0
        o.ttl = 0
        o.count = 0
        o.immunityDelay = 0
        o.fileTypes = arrayOf()
        o.chatIds = longArrayOf()
        o.excludeChatIds = longArrayOf()
        o.returnDeletedFileStatistics = false
        o.chatLimit = 0
        call(o)
    }

    fun cancelDownload(fileId: Int) {
        client?.send(TdApi.CancelDownloadFile(fileId, false), null)
    }

    /** Blocks until bytes at [pos] are available locally, then returns up to [want] of them. */
    fun readAt(fileId: Int, pos: Long, want: Int): ByteArray {
        val began = System.currentTimeMillis()
        var lastKick = began
        while (true) {
            val f = callBlocking(TdApi.GetFile(fileId)) as TdApi.File
            val l = f.local
            val total = maxOf(f.size, f.expectedSize)
            val start = if (l.isDownloadingCompleted) 0L else l.downloadOffset
            val end = if (l.isDownloadingCompleted) total else l.downloadOffset + l.downloadedPrefixSize
            if (pos in start until end) {
                val n = minOf(want.toLong(), end - pos)
                val part = callBlocking(TdApi.ReadFilePart(fileId, pos, n)) as TdApi.Data
                return part.data
            }
            val now = System.currentTimeMillis()
            if (now - began > 90_000) throw IOException("Timed out waiting for Telegram download")
            if (now - lastKick > 1_500) {
                startDownload(fileId, pos)
                lastKick = now
            }
            try {
                Thread.sleep(150)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted")
            }
        }
    }
}
