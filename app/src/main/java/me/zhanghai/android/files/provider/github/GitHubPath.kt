/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import android.os.Parcel
import android.os.Parcelable
import java.io.File
import java.io.IOException
import java8.nio.file.FileSystem
import java8.nio.file.LinkOption
import java8.nio.file.Path
import java8.nio.file.ProviderMismatchException
import java8.nio.file.WatchEvent
import java8.nio.file.WatchKey
import java8.nio.file.WatchService
import me.zhanghai.android.files.provider.common.ByteString
import me.zhanghai.android.files.provider.common.ByteStringListPath
import me.zhanghai.android.files.provider.common.LocalWatchService
import me.zhanghai.android.files.provider.common.UriAuthority
import me.zhanghai.android.files.util.readParcelable

internal class GitHubPath : ByteStringListPath<GitHubPath> {
    private val fileSystem: GitHubFileSystem

    constructor(
        fileSystem: GitHubFileSystem,
        path: ByteString
    ) : super(GitHubFileSystem.SEPARATOR, path) {
        this.fileSystem = fileSystem
    }

    private constructor(
        fileSystem: GitHubFileSystem,
        absolute: Boolean,
        segments: List<ByteString>
    ) : super(GitHubFileSystem.SEPARATOR, absolute, segments) {
        this.fileSystem = fileSystem
    }

    val repository: GitHubRepository
        get() = fileSystem.repository

    /** The path as GitHub knows it: no leading slash, and empty for the root. */
    val repositoryPath: String
        get() = toAbsolutePath().normalize().toString().trim('/')

    override fun isPathAbsolute(path: ByteString): Boolean =
        path.isNotEmpty() && path[0] == GitHubFileSystem.SEPARATOR

    override fun createPath(path: ByteString): GitHubPath = GitHubPath(fileSystem, path)

    override fun createPath(absolute: Boolean, segments: List<ByteString>): GitHubPath =
        GitHubPath(fileSystem, absolute, segments)

    override val uriScheme: String
        get() = GitHubRepository.SCHEME

    override val uriAuthority: UriAuthority
        get() = repository.toUriAuthority()

    override val defaultDirectory: GitHubPath
        get() = fileSystem.rootDirectory

    override fun getFileSystem(): FileSystem = fileSystem

    override fun getRoot(): GitHubPath? = if (isAbsolute) fileSystem.rootDirectory else null

    @Throws(IOException::class)
    override fun toRealPath(vararg options: LinkOption): GitHubPath {
        throw UnsupportedOperationException()
    }

    override fun toFile(): File {
        throw UnsupportedOperationException()
    }

    @Throws(IOException::class)
    override fun register(
        watcher: WatchService,
        events: Array<WatchEvent.Kind<*>>,
        vararg modifiers: WatchEvent.Modifier
    ): WatchKey {
        if (watcher !is LocalWatchService) {
            throw ProviderMismatchException(watcher.toString())
        }
        return watcher.register(this, events, *modifiers)
    }

    private constructor(source: Parcel) : super(source) {
        fileSystem = source.readParcelable()!!
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        super.writeToParcel(dest, flags)

        dest.writeParcelable(fileSystem, flags)
    }

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<GitHubPath> {
            override fun createFromParcel(source: Parcel): GitHubPath = GitHubPath(source)

            override fun newArray(size: Int): Array<GitHubPath?> = arrayOfNulls(size)
        }
    }
}

val Path.isGitHubPath: Boolean
    get() = this is GitHubPath

val Path.gitHubRepository: GitHubRepository
    get() = (this as GitHubPath).repository

/** The path inside the repository, empty for its root. */
val Path.gitHubRepositoryPath: String
    get() = (this as GitHubPath).repositoryPath

fun GitHubRepository.createRootPath(): Path =
    GitHubFileSystemProvider.getOrNewFileSystem(this).rootDirectory
