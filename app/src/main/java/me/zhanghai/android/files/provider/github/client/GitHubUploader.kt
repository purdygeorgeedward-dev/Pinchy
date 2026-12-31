/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github.client

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

/**
 * Uploads several files to one branch in verified batches. This class has no Android dependency.
 *
 * Files that are already the same on GitHub are not sent again. Nothing is deleted, and the branch is
 * only ever moved forward.
 */
class GitHubUploader(private val api: GitHubApi) {
    /** [path] is relative to the repository root. */
    class Source(val path: String, val size: Long, val open: () -> InputStream)

    class Result(
        /** Null if nothing had to be changed. */
        val commitSha: String?,
        val uploadedCount: Int,
        val unchangedCount: Int
    )

    interface Listener {
        fun onStage(label: String, publishing: Boolean = false) {}
        fun onBytes(sent: Long, total: Long) {}
        fun onPreparing(done: Int, total: Int, path: String) {}

        fun onUploading(done: Int, total: Int, path: String) {}

        /** One commit per group of up to ten changed files. */
        fun onBatch(batch: Int, batches: Int, done: Int, total: Int) {}

        /** Called before files that exist with other content are replaced. */
        fun confirmReplace(paths: List<String>): Boolean = true
    }

    private class Change(
        val source: Source,
        val sha: String,
        val mode: String,
        val replaces: Boolean
    )

    @Throws(IOException::class)
    fun upload(
        owner: String,
        repo: String,
        branch: String,
        sources: List<Source>,
        message: String,
        listener: Listener = object : Listener {}
    ): Result {
        validate(sources)
        listener.onStage("Checking branch…")
        var head = api.getBranchHead(owner, repo, branch)
        var remaining = sources
        var publishedCount = 0
        var skipped = 0
        var lastCommitSha: String? = null
        if (head == null) {
            // An empty repository: its first file has to be committed on its own.
            val first = sources.first()
            checkInterrupted()
            listener.onStage("Committing first file · ${first.path}", true)
            api.createFirstFile(owner, repo, first.path, message, first.size, first.open)
            publishedCount = 1
            remaining = sources.drop(1)
            head = api.getBranchHead(owner, repo, branch)
                ?: throw GitHubException("GitHub did not create the first commit.")
            lastCommitSha = head
            if (remaining.isEmpty()) {
                return Result(head, 1, 0)
            }
        }
        val uploadedBlobs = mutableSetOf<String>()
        val confirmedPaths = mutableSetOf<String>()
        val trees = mutableMapOf<String, List<GitHubApi.TreeEntry>>()
        var attempt = 0
        scan@ while (true) {
            var currentHead: String = head!!
            listener.onStage("Checking repository…")
            val rootTree = api.getCommitTree(owner, repo, currentHead)
            val changes = mutableListOf<Change>()
            var unchangedCount = 0
            for ((index, source) in remaining.withIndex()) {
                checkInterrupted()
                listener.onPreparing(index, remaining.size, source.path)
                val existing = findEntry(owner, repo, rootTree, source.path, trees)
                if (existing != null && existing.type == "tree") {
                    throw GitHubException(
                        "\"${source.path}\" is a folder on GitHub, so a file can't replace it."
                    )
                }
                val sha = blobSha(source)
                val mode = if (existing != null && existing.mode == MODE_EXECUTABLE) {
                    MODE_EXECUTABLE
                } else {
                    MODE_FILE
                }
                if (existing != null && existing.sha == sha && existing.mode == mode) {
                    ++unchangedCount
                } else {
                    changes.add(Change(source, sha, mode, existing != null))
                }
            }
            skipped += unchangedCount
            if (changes.isEmpty()) {
                return Result(lastCommitSha, publishedCount, skipped)
            }
            val replaced = changes.filter { it.replaces && it.source.path !in confirmedPaths }
                .map { it.source.path }
            if (replaced.isNotEmpty()) {
                if (!listener.confirmReplace(replaced)) {
                    throw InterruptedIOException("Cancelled")
                }
                confirmedPaths.addAll(replaced)
            }
            var tree = rootTree
            val batch = mutableListOf<GitHubApi.NewEntry>()
            var batchSize = 0
            val batches = GitHubRequestPacer.batches(changes.size)
            val totalBytes = changes.sumOf { it.source.size }
            var sent = 0L
            for ((index, change) in changes.withIndex()) {
                checkInterrupted()
                if (index % GitHubRequestPacer.FILES_PER_BATCH == 0) {
                    listener.onBatch(GitHubRequestPacer.batchForIndex(index), batches, index, changes.size)
                }
                listener.onUploading(index, changes.size, change.source.path)
                // Small text files travel inside the tree request, which saves a request each.
                val text = inlineText(change.source)
                if (text != null) {
                    batch.add(GitHubApi.NewEntry(change.source.path, change.mode, null, text))
                    batchSize += text.length
                } else {
                    if (change.sha !in uploadedBlobs) {
                        val sha = api.createBlob(
                            owner, repo, change.source.size
                        ) {
                            object : java.io.FilterInputStream(change.source.open()) {
                                private var count = 0L
                                override fun read(b: ByteArray, off: Int, len: Int): Int {
                                    checkInterrupted()
                                    val n = super.read(b, off, len)
                                    if (n > 0) {
                                        count += n
                                        listener.onBytes(sent + count, totalBytes)
                                    }
                                    return n
                                }
                            }
                        }
                        if (sha != change.sha) {
                            throw GitHubException(
                                "\"${change.source.path}\" changed while it was being uploaded."
                            )
                        }
                        uploadedBlobs.add(sha)
                    }
                    batch.add(
                        GitHubApi.NewEntry(change.source.path, change.mode, change.sha, null)
                    )
                }
                sent += change.source.size
                listener.onBytes(sent, totalBytes)
                val boundary = (index + 1) % GitHubRequestPacer.FILES_PER_BATCH == 0 || index == changes.lastIndex
                if (boundary ||
                    batch.size >= MAX_BATCH_COUNT || batchSize >= MAX_BATCH_SIZE) {
                    checkInterrupted()
                    listener.onStage("Writing file tree…")
                    tree = api.createTree(owner, repo, tree, batch)
                    batch.clear()
                    batchSize = 0
                }
                if (!boundary) continue
                checkInterrupted()
                listener.onStage("Creating commit…")
                val commit = api.createCommit(owner, repo, message, tree, currentHead)
                try {
                    checkInterrupted()
                    listener.onStage("Publishing to $branch…", true)
                    var retries = 0
                    while (true) {
                        checkInterrupted()
                        try {
                            api.updateBranch(owner, repo, branch, commit)
                            break
                        } catch (error: GitHubException) {
                            if (error.code !in 502..504 && error.code != 0 && error.code != 422) throw error
                            listener.onStage("Verifying $branch after interrupted publish…", true)
                            val actual = api.getBranchHead(owner, repo, branch)
                            if (actual == commit) break
                            if (actual != currentHead || error.code == 422 || retries >= 3) throw error
                            listener.onStage("Retrying publish ${retries + 1}/3…", true)
                            try {
                                Thread.sleep(2000L shl retries)
                            } catch (interrupted: InterruptedException) {
                                Thread.currentThread().interrupt()
                                throw InterruptedIOException()
                            }
                            ++retries
                        }
                    }
                    listener.onStage("Verifying commit ${commit.take(8)}…", true)
                    if (api.getBranchHead(owner, repo, branch) != commit) {
                        throw GitHubException("Branch changed during verification. Retry to check remaining files.")
                    }
                    currentHead = commit
                    lastCommitSha = commit
                    publishedCount += GitHubRequestPacer.batchFileCount(changes.size,
                        index - index % GitHubRequestPacer.FILES_PER_BATCH)
                    attempt = 0
                    listener.onStage("Verified ${commit.take(8)} · $publishedCount files committed")
                } catch (e: GitHubException) {
                    // 422 means someone else pushed in the meantime. Start over on top of their commit.
                    val newHead = if (e.code == 422) api.getBranchHead(owner, repo, branch) else null
                    if (newHead == null || newHead == currentHead || ++attempt > MAX_CONFLICTS) {
                        throw e
                    }
                    val start = index - index % GitHubRequestPacer.FILES_PER_BATCH
                    remaining = changes.drop(start).map { it.source }
                    confirmedPaths.clear()
                    head = newHead
                    continue@scan
                }
            }
            return Result(lastCommitSha, publishedCount, skipped)
        }
    }

    private fun validate(sources: List<Source>) {
        if (sources.isEmpty()) {
            throw GitHubException("There are no files to upload. Git does not keep empty folders.")
        }
        val paths = mutableSetOf<String>()
        for (source in sources) {
            val segments = source.path.split('/')
            if (segments.any { it.isEmpty() || it == "." || it == ".." || it == ".git" }) {
                throw GitHubException("\"${source.path}\" is not a name that Git accepts.")
            }
            if (source.size > MAX_FILE_SIZE) {
                throw GitHubException("\"${source.path}\" is over GitHub's 100 MB limit.")
            }
            if (!paths.add(source.path)) {
                throw GitHubException("Two selected items are both named \"${source.path}\".")
            }
        }
    }

    /** The entry at [path] in the tree, or null if there is none. */
    private fun findEntry(
        owner: String,
        repo: String,
        rootTree: String,
        path: String,
        cache: MutableMap<String, List<GitHubApi.TreeEntry>>
    ): GitHubApi.TreeEntry? {
        val segments = path.split('/')
        var tree = rootTree
        for ((index, segment) in segments.withIndex()) {
            val entries = cache.getOrPut(tree) { api.getTree(owner, repo, tree) }
            val entry = entries.firstOrNull { it.name == segment } ?: return null
            if (index == segments.lastIndex) {
                return entry
            }
            if (entry.type != "tree") {
                throw GitHubException(
                    "\"${segments.subList(0, index + 1).joinToString("/")}\" is a file on GitHub," +
                        " so it can't also be a folder."
                )
            }
            tree = entry.sha
        }
        return null
    }

    private fun blobSha(source: Source): String {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${source.size}\u0000".toByteArray())
        var total = 0L
        source.open().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                checkInterrupted()
                val read = input.read(buffer)
                if (read == -1) {
                    break
                }
                digest.update(buffer, 0, read)
                total += read
            }
        }
        if (total != source.size) {
            throw IOException("\"${source.path}\" changed while it was being read.")
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /**
     * The content as text if it survives the trip exactly, otherwise null. Anything with a NUL or a
     * carriage return is sent as bytes instead.
     */
    private fun inlineText(source: Source): String? {
        if (source.size > MAX_INLINE_SIZE) {
            return null
        }
        val bytes = source.open().use { input ->
            val output = ByteArrayOutputStream()
            input.copyTo(output)
            output.toByteArray()
        }
        if (bytes.size.toLong() != source.size) {
            throw IOException("\"${source.path}\" changed while it was being read.")
        }
        if (bytes.any { it == 0.toByte() || it == '\r'.code.toByte() }) {
            return null
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            null
        }
    }

    private fun checkInterrupted() {
        if (Thread.currentThread().isInterrupted) {
            throw InterruptedIOException()
        }
    }

    companion object {
        private const val MODE_FILE = "100644"
        private const val MODE_EXECUTABLE = "100755"

        private const val MAX_FILE_SIZE = 100L * 1024 * 1024
        private const val MAX_INLINE_SIZE = 256L * 1024
        private const val MAX_BATCH_COUNT = 200
        private const val MAX_BATCH_SIZE = 2 * 1024 * 1024
        private const val MAX_CONFLICTS = 3
    }
}
