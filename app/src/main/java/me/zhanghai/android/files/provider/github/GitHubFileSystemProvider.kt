/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java8.nio.channels.FileChannel
import java8.nio.channels.SeekableByteChannel
import java8.nio.file.AccessMode
import java8.nio.file.CopyOption
import java8.nio.file.DirectoryStream
import java8.nio.file.FileAlreadyExistsException
import java8.nio.file.FileStore
import java8.nio.file.FileSystem
import java8.nio.file.FileSystemAlreadyExistsException
import java8.nio.file.FileSystemException
import java8.nio.file.FileSystemNotFoundException
import java8.nio.file.LinkOption
import java8.nio.file.NoSuchFileException
import java8.nio.file.NotLinkException
import java8.nio.file.OpenOption
import java8.nio.file.Path
import java8.nio.file.ProviderMismatchException
import java8.nio.file.StandardOpenOption
import java8.nio.file.attribute.BasicFileAttributes
import java8.nio.file.attribute.FileAttribute
import java8.nio.file.attribute.FileAttributeView
import java8.nio.file.spi.FileSystemProvider
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.common.ForeignCopyMove
import me.zhanghai.android.files.provider.common.PathListDirectoryStream
import me.zhanghai.android.files.provider.common.PathObservable
import me.zhanghai.android.files.provider.common.PathObservableProvider
import me.zhanghai.android.files.provider.common.Searchable
import me.zhanghai.android.files.provider.common.WalkFileTreeSearchable
import me.zhanghai.android.files.provider.common.decodedPathByteString
import me.zhanghai.android.files.provider.common.toAccessModes
import me.zhanghai.android.files.provider.common.toByteString
import me.zhanghai.android.files.provider.common.toOpenOptions
import me.zhanghai.android.files.provider.github.client.GitHubException
import me.zhanghai.android.files.provider.github.client.GitHubUploader

/**
 * Shows a branch of a GitHub repository as a drive. Every change is a commit. Deleting, moving and
 * renaming are not supported.
 */
object GitHubFileSystemProvider : FileSystemProvider(), PathObservableProvider, Searchable {
    private const val FOLDER_PLACEHOLDER = ".gitkeep"

    private val fileSystems = mutableMapOf<GitHubRepository, GitHubFileSystem>()

    private val lock = Any()

    override fun getScheme(): String = GitHubRepository.SCHEME

    override fun newFileSystem(uri: URI, env: Map<String, *>): FileSystem {
        val repository = uri.repository
        synchronized(lock) {
            if (fileSystems[repository] != null) {
                throw FileSystemAlreadyExistsException(repository.toString())
            }
            return newFileSystemLocked(repository)
        }
    }

    internal fun getOrNewFileSystem(repository: GitHubRepository): GitHubFileSystem =
        synchronized(lock) { fileSystems[repository] ?: newFileSystemLocked(repository) }

    private fun newFileSystemLocked(repository: GitHubRepository): GitHubFileSystem {
        val fileSystem = GitHubFileSystem(this, repository)
        fileSystems[repository] = fileSystem
        return fileSystem
    }

    override fun getFileSystem(uri: URI): FileSystem {
        val repository = uri.repository
        return synchronized(lock) { fileSystems[repository] }
            ?: throw FileSystemNotFoundException(repository.toString())
    }

    internal fun removeFileSystem(fileSystem: GitHubFileSystem) {
        synchronized(lock) { fileSystems.remove(fileSystem.repository) }
    }

    override fun getPath(uri: URI): Path {
        val repository = uri.repository
        val path = uri.decodedPathByteString
            ?: throw IllegalArgumentException("URI must have a path")
        return getOrNewFileSystem(repository).getPath(path)
    }

    private val URI.repository: GitHubRepository
        get() {
            require(scheme == GitHubRepository.SCHEME) { "URI scheme $scheme must be github" }
            return GitHubRepository.fromUriUserInfo(userInfo.orEmpty())
        }

    @Throws(IOException::class)
    override fun newInputStream(file: Path, vararg options: OpenOption): InputStream {
        val path = file.toGitHubPath()
        val openOptions = options.toOpenOptions()
        if (openOptions.write || openOptions.append || openOptions.truncateExisting) {
            throw UnsupportedOperationException(StandardOpenOption.WRITE.toString())
        }
        return open(path)
    }

    private fun open(path: GitHubPath): InputStream {
        val repository = path.repository
        return GitHubFiles.api()
            .openFile(repository.owner, repository.name, repository.branch, path.repositoryPath)
    }

    @Throws(IOException::class)
    override fun newOutputStream(file: Path, vararg options: OpenOption): OutputStream {
        val path = file.toGitHubPath()
        val optionsSet = mutableSetOf(*options)
        if (optionsSet.isEmpty()) {
            optionsSet += StandardOpenOption.CREATE
            optionsSet += StandardOpenOption.TRUNCATE_EXISTING
        }
        optionsSet += StandardOpenOption.WRITE
        val openOptions = optionsSet.toOpenOptions()
        if (!openOptions.truncateExisting && !openOptions.createNew) {
            throw UnsupportedOperationException("Missing ${StandardOpenOption.TRUNCATE_EXISTING}")
        }
        val exists = exists(path)
        if (openOptions.createNew && exists) {
            throw FileAlreadyExistsException(path.toString())
        }
        if (!(openOptions.create || openOptions.createNew) && !exists) {
            throw NoSuchFileException(path.toString())
        }
        return GitHubOutputStream(createTemporaryFile()) { commit(path, it, exists) }
    }

    @Throws(IOException::class)
    override fun newFileChannel(
        file: Path,
        options: Set<OpenOption>,
        vararg attributes: FileAttribute<*>
    ): FileChannel {
        file.toGitHubPath()
        throw UnsupportedOperationException()
    }

    @Throws(IOException::class)
    override fun newByteChannel(
        file: Path,
        options: Set<OpenOption>,
        vararg attributes: FileAttribute<*>
    ): SeekableByteChannel {
        val path = file.toGitHubPath()
        if (attributes.isNotEmpty()) {
            throw UnsupportedOperationException(attributes.contentToString())
        }
        val openOptions = options.toOpenOptions()
        val exists = exists(path)
        if (openOptions.createNew && exists) {
            throw FileAlreadyExistsException(path.toString())
        }
        if (!exists && !(openOptions.write && (openOptions.create || openOptions.createNew))) {
            throw NoSuchFileException(path.toString())
        }
        val temporaryFile = createTemporaryFile()
        var successful = false
        try {
            if (exists && !(openOptions.write && openOptions.truncateExisting)) {
                open(path).use { input ->
                    temporaryFile.outputStream().use { input.copyTo(it) }
                }
            }
            val commit: ((File) -> Unit)? = if (openOptions.write) {
                { newFile -> commit(path, newFile, exists) }
            } else {
                null
            }
            val channel = GitHubByteChannel(
                temporaryFile, commit, openOptions.append,
                !exists || openOptions.truncateExisting
            )
            successful = true
            return channel
        } finally {
            if (!successful) {
                temporaryFile.delete()
            }
        }
    }

    private fun createTemporaryFile(): File =
        File.createTempFile("github", null, application.cacheDir)

    /** Commits one file. */
    private fun commit(path: GitHubPath, file: File, existed: Boolean) {
        val repository = path.repository
        val repositoryPath = path.repositoryPath
        val source = GitHubUploader.Source(repositoryPath, file.length()) { file.inputStream() }
        val verb = if (existed) "Update" else "Add"
        try {
            GitHubUploader(GitHubFiles.api()).upload(
                repository.owner, repository.name, repository.branch, listOf(source),
                "$verb $repositoryPath from Pinchy"
            )
        } finally {
            GitHubFiles.onChanged(repository)
        }
    }

    private fun exists(path: GitHubPath): Boolean {
        val repositoryPath = path.repositoryPath
        return repositoryPath.isEmpty() ||
            GitHubFiles.find(path.repository, repositoryPath) != null
    }

    @Throws(IOException::class)
    override fun newDirectoryStream(
        directory: Path,
        filter: DirectoryStream.Filter<in Path>
    ): DirectoryStream<Path> {
        val path = directory.toGitHubPath()
        val paths: List<Path> = GitHubFiles.list(path.repository, path.repositoryPath)
            .keys.map { path.resolve(it.toByteString()) }
        return PathListDirectoryStream(paths, filter)
    }

    // Git has no empty folders, so a new folder gets an empty placeholder file.
    @Throws(IOException::class)
    override fun createDirectory(directory: Path, vararg attributes: FileAttribute<*>) {
        val path = directory.toGitHubPath()
        if (attributes.isNotEmpty()) {
            throw UnsupportedOperationException(attributes.contentToString())
        }
        if (exists(path)) {
            throw FileAlreadyExistsException(path.toString())
        }
        val placeholder = path.resolve(FOLDER_PLACEHOLDER.toByteString())
        val temporaryFile = createTemporaryFile()
        try {
            commit(placeholder, temporaryFile, false)
        } finally {
            temporaryFile.delete()
        }
    }

    override fun createSymbolicLink(link: Path, target: Path, vararg attributes: FileAttribute<*>) {
        link.toGitHubPath()
        throw UnsupportedOperationException()
    }

    override fun createLink(link: Path, existing: Path) {
        link.toGitHubPath()
        throw UnsupportedOperationException()
    }

    @Throws(IOException::class)
    override fun delete(path: Path) {
        val gitHubPath = path.toGitHubPath()
        if (!exists(gitHubPath)) {
            throw NoSuchFileException(path.toString())
        }
        throw FileSystemException(
            path.toString(), null, "Deleting in a GitHub drive isn't supported yet"
        )
    }

    override fun readSymbolicLink(link: Path): Path {
        link.toGitHubPath()
        throw NotLinkException(link.toString())
    }

    @Throws(IOException::class)
    override fun copy(source: Path, target: Path, vararg options: CopyOption) {
        source.toGitHubPath()
        target.toGitHubPath()
        ForeignCopyMove.copy(source, target, *options)
    }

    @Throws(IOException::class)
    override fun move(source: Path, target: Path, vararg options: CopyOption) {
        source.toGitHubPath()
        target.toGitHubPath()
        throw FileSystemException(
            source.toString(), target.toString(),
            "Moving and renaming in a GitHub drive isn't supported yet"
        )
    }

    override fun isSameFile(path: Path, path2: Path): Boolean {
        path.toGitHubPath()
        return path == path2
    }

    override fun isHidden(path: Path): Boolean {
        val fileName = path.toGitHubPath().fileNameByteString ?: return false
        return fileName.toString().startsWith(".")
    }

    override fun getFileStore(path: Path): FileStore {
        path.toGitHubPath()
        throw UnsupportedOperationException()
    }

    @Throws(IOException::class)
    override fun checkAccess(path: Path, vararg modes: AccessMode) {
        val gitHubPath = path.toGitHubPath()
        val accessModes = modes.toAccessModes()
        if (accessModes.write) {
            throw UnsupportedOperationException(AccessMode.WRITE.toString())
        }
        if (accessModes.execute) {
            throw UnsupportedOperationException(AccessMode.EXECUTE.toString())
        }
        if (!exists(gitHubPath)) {
            throw NoSuchFileException(path.toString())
        }
    }

    override fun <V : FileAttributeView> getFileAttributeView(
        path: Path,
        type: Class<V>,
        vararg options: LinkOption
    ): V? {
        if (!type.isAssignableFrom(GitHubFileAttributeView::class.java)) {
            return null
        }
        @Suppress("UNCHECKED_CAST")
        return GitHubFileAttributeView(path.toGitHubPath()) as V
    }

    @Throws(IOException::class)
    override fun <A : BasicFileAttributes> readAttributes(
        path: Path,
        type: Class<A>,
        vararg options: LinkOption
    ): A {
        if (!type.isAssignableFrom(BasicFileAttributes::class.java)) {
            throw UnsupportedOperationException(type.toString())
        }
        @Suppress("UNCHECKED_CAST")
        return GitHubFileAttributeView(path.toGitHubPath()).readAttributes() as A
    }

    override fun readAttributes(
        path: Path,
        attributes: String,
        vararg options: LinkOption
    ): Map<String, Any> {
        path.toGitHubPath()
        throw UnsupportedOperationException()
    }

    override fun setAttribute(
        path: Path,
        attribute: String,
        value: Any,
        vararg options: LinkOption
    ) {
        path.toGitHubPath()
        throw UnsupportedOperationException()
    }

    @Throws(IOException::class)
    override fun observe(path: Path, intervalMillis: Long): PathObservable =
        GitHubPathObservable(path.toGitHubPath().repository, intervalMillis)

    @Throws(IOException::class)
    override fun search(
        directory: Path,
        query: String,
        intervalMillis: Long,
        listener: (List<Path>) -> Unit
    ) {
        directory.toGitHubPath()
        WalkFileTreeSearchable.search(directory, query, intervalMillis, listener)
    }

    private fun Path.toGitHubPath(): GitHubPath =
        this as? GitHubPath ?: throw ProviderMismatchException(toString())
}
