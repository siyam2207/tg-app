package com.siyam.tgapp

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException

/** Media3 data source that streams a Telegram file through TDLib. URI form: td:///<fileId>?size=<bytes> */
@OptIn(UnstableApi::class)
class TdDataSource(private val repo: TdRepo) : BaseDataSource(/* isNetwork = */ true) {

    private var uri: Uri? = null
    private var fileId = 0
    private var size = 0L
    private var pos = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        fileId = dataSpec.uri.lastPathSegment?.toIntOrNull() ?: throw IOException("Bad td uri")
        size = dataSpec.uri.getQueryParameter("size")?.toLongOrNull() ?: 0L
        transferInitializing(dataSpec)
        pos = dataSpec.position
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else size - pos
        repo.startDownload(fileId, pos)
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0L) return C.RESULT_END_OF_INPUT
        val want = minOf(length.toLong(), remaining, 256L * 1024).toInt()
        val data = repo.readAt(fileId, pos, want)
        if (data.isEmpty()) throw IOException("Empty read from TDLib")
        System.arraycopy(data, 0, buffer, offset, data.size)
        pos += data.size
        remaining -= data.size
        bytesTransferred(data.size)
        return data.size
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
            repo.cancelDownload(fileId)
        }
        uri = null
    }

    class Factory(private val repo: TdRepo) : DataSource.Factory {
        override fun createDataSource(): DataSource = TdDataSource(repo)
    }
}
