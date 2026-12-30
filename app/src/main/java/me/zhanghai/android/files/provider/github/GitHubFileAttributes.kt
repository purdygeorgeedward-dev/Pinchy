/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import android.os.Parcelable
import java8.nio.file.attribute.BasicFileAttributeView
import java8.nio.file.attribute.FileTime
import java8.nio.file.NoSuchFileException
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.WriteWith
import me.zhanghai.android.files.provider.common.AbstractBasicFileAttributes
import me.zhanghai.android.files.provider.common.BasicFileType
import me.zhanghai.android.files.provider.common.EPOCH
import me.zhanghai.android.files.provider.common.FileTimeParceler

/** GitHub's folder listing has no dates, so all times are the epoch and the list hides them. */
@Parcelize
internal data class GitHubFileAttributes(
    override val lastModifiedTime: @WriteWith<FileTimeParceler> FileTime,
    override val lastAccessTime: @WriteWith<FileTimeParceler> FileTime,
    override val creationTime: @WriteWith<FileTimeParceler> FileTime,
    override val type: BasicFileType,
    override val size: Long,
    override val fileKey: Parcelable
) : AbstractBasicFileAttributes() {
    companion object {
        fun from(isDirectory: Boolean, size: Long, path: GitHubPath): GitHubFileAttributes {
            val time = FileTime::class.EPOCH
            val type = if (isDirectory) BasicFileType.DIRECTORY else BasicFileType.REGULAR_FILE
            return GitHubFileAttributes(time, time, time, type, size, path)
        }
    }
}

internal class GitHubFileAttributeView(private val path: GitHubPath) : BasicFileAttributeView {
    override fun name(): String = NAME

    override fun readAttributes(): GitHubFileAttributes {
        val repositoryPath = path.repositoryPath
        if (repositoryPath.isEmpty()) {
            return GitHubFileAttributes.from(true, 0, path)
        }
        val content = GitHubFiles.find(path.repository, repositoryPath)
            ?: throw NoSuchFileException(path.toString())
        return GitHubFileAttributes.from(content.isDirectory, content.size, path)
    }

    override fun setTimes(
        lastModifiedTime: FileTime?,
        lastAccessTime: FileTime?,
        createTime: FileTime?
    ) {
        throw UnsupportedOperationException("GitHub does not keep file times")
    }

    companion object {
        private val NAME = GitHubRepository.SCHEME

        val SUPPORTED_NAMES = setOf("basic", NAME)
    }
}
