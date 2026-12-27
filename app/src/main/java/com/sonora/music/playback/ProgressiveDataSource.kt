package com.sonora.music.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks file-backed streams that are still being produced (native FairPlay ALAC -> FLAC/WAV).
 * The media DataSource blocks at the growing tail instead of treating the current EOF as the end
 * of the track, and wakes as soon as the transcoder appends more bytes or finalizes the file.
 */
class ProgressiveFileState {
    @Volatile
    var error: String? = null
        private set

    @Volatile
    var isTerminated: Boolean = false
        private set

    private val lock = Object()

    fun markComplete() {
        synchronized(lock) {
            if (isTerminated) return
            isTerminated = true
            lock.notifyAll()
        }
    }

    fun markFailed(message: String?) {
        synchronized(lock) {
            if (isTerminated) return
            error = message
            isTerminated = true
            lock.notifyAll()
        }
    }

    fun awaitChange(timeoutMs: Long) {
        synchronized(lock) {
            if (isTerminated) return
            try {
                lock.wait(timeoutMs)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Progressive stream wait interrupted")
            }
        }
    }
}

object ProgressiveFileRegistry {
    private val states = ConcurrentHashMap<String, ProgressiveFileState>()

    private fun key(file: File): String = file.absolutePath

    fun register(file: File): ProgressiveFileState {
        val state = ProgressiveFileState()
        states[key(file)] = state
        return state
    }

    fun get(file: File): ProgressiveFileState? = states[key(file)]

    fun get(path: String): ProgressiveFileState? = states[File(path).absolutePath]

    fun isRegistered(file: File): Boolean = states.containsKey(key(file))

    fun markComplete(file: File) {
        states.remove(key(file))?.markComplete()
    }

    fun markFailed(file: File, message: String?) {
        states.remove(key(file))?.markFailed(message)
    }
}

@OptIn(UnstableApi::class)
class SonoraDataSourceFactory(private val delegate: DataSource.Factory) : DataSource.Factory {
    override fun createDataSource(): DataSource = SonoraDataSource(delegate.createDataSource())
}

@OptIn(UnstableApi::class)
private class SonoraDataSource(private val delegate: DataSource) : DataSource {
    private var progressive: GrowingFileDataSource? = null

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
        delegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        if (dataSpec.uri.scheme == "file") {
            val path = dataSpec.uri.path
            if (path != null) {
                val state = ProgressiveFileRegistry.get(path)
                if (state != null) {
                    val growing = GrowingFileDataSource(File(path), state)
                    progressive = growing
                    return growing.open(dataSpec)
                }
            }
        }
        progressive = null
        return delegate.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val growing = progressive
        return if (growing != null) growing.read(buffer, offset, length) else delegate.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = progressive?.currentUri ?: delegate.uri

    override fun close() {
        val growing = progressive
        progressive = null
        growing?.close()
        delegate.close()
    }
}

@OptIn(UnstableApi::class)
private class GrowingFileDataSource(
    private val file: File,
    private val state: ProgressiveFileState,
) : BaseDataSource(false) {
    private var raf: RandomAccessFile? = null
    private var position: Long = 0L
    var currentUri: Uri? = null
        private set

    override fun open(dataSpec: DataSpec): Long {
        closeQuietly()
        currentUri = dataSpec.uri
        position = dataSpec.position
        transferInitializing(dataSpec)
        val handle = try {
            RandomAccessFile(file, "r")
        } catch (error: IOException) {
            transferEnded()
            throw error
        }
        raf = handle
        transferStarted(dataSpec)
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val handle = raf ?: return C.RESULT_END_OF_INPUT
        while (true) {
            val available = if (file.exists()) file.length() else 0L
            if (position < available) {
                handle.seek(position)
                val read = handle.read(buffer, offset, length)
                if (read > 0) {
                    position += read
                    bytesTransferred(read)
                    return read
                }
            }
            if (state.isTerminated) {
                return C.RESULT_END_OF_INPUT
            }
            state.awaitChange(100L)
            if (raf == null) return C.RESULT_END_OF_INPUT
        }
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        closeQuietly()
    }

    private fun closeQuietly() {
        val handle = raf
        raf = null
        if (handle != null) {
            runCatching { handle.close() }
            transferEnded()
        }
    }
}
