/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java8.nio.channels.SeekableByteChannel
import me.zhanghai.android.files.provider.common.ForceableChannel

/**
 * A channel on a local copy of a GitHub file. If it was opened for writing and something changed,
 * closing it commits the new content.
 */
internal class GitHubByteChannel(
    private val file: File,
    private val commit: ((File) -> Unit)?,
    isAppend: Boolean,
    private var isModified: Boolean
) : ForceableChannel, SeekableByteChannel {
    private val channel = RandomAccessFile(file, if (commit != null) "rw" else "r").channel
        .apply { if (isAppend) position(size()) }

    private var isClosed = false

    override fun read(destination: ByteBuffer): Int = channel.read(destination)

    override fun write(source: ByteBuffer): Int {
        isModified = true
        return channel.write(source)
    }

    override fun position(): Long = channel.position()

    override fun position(newPosition: Long): SeekableByteChannel {
        channel.position(newPosition)
        return this
    }

    override fun size(): Long = channel.size()

    override fun truncate(size: Long): SeekableByteChannel {
        isModified = true
        channel.truncate(size)
        return this
    }

    override fun force(metaData: Boolean) {
        channel.force(metaData)
    }

    override fun isOpen(): Boolean = !isClosed

    @Throws(IOException::class)
    override fun close() {
        if (isClosed) {
            return
        }
        isClosed = true
        try {
            channel.close()
            if (commit != null && isModified) {
                commit.invoke(file)
            }
        } finally {
            file.delete()
        }
    }
}

/** Collects the new content of a file and commits it on close. */
internal class GitHubOutputStream(
    private val file: File,
    private val commit: (File) -> Unit
) : FilterOutputStream(FileOutputStream(file)) {
    private var isClosed = false

    override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
    }

    @Throws(IOException::class)
    override fun close() {
        if (isClosed) {
            return
        }
        isClosed = true
        try {
            out.close()
            commit(file)
        } finally {
            file.delete()
        }
    }
}
