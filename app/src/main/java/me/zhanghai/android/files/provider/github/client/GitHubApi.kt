/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github.client

import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject

/**
 * The parts of the GitHub REST API that Pinchy uses. This class has no Android dependency.
 *
 * The token is only ever sent in the Authorization header to [baseUrl]. It is never logged and never
 * put into an exception message.
 */
class GitHubApi(
    private val token: String,
    private val baseUrl: String = API_BASE_URL,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val onWait: (Long) -> Unit = {},
    private val pacer: GitHubRequestPacer = if (baseUrl == API_BASE_URL) sharedPacer else GitHubRequestPacer()
) {
    class Repository(
        val owner: String,
        val name: String,
        val defaultBranch: String,
        val isPrivate: Boolean
    )

    /** type is "blob", "tree" or "commit" (a submodule). */
    class TreeEntry(val name: String, val mode: String, val type: String, val sha: String)

    /** An entry of a directory listing. */
    class Content(val name: String, val isDirectory: Boolean, val size: Long, val sha: String)

    /** A new file for [createTree]. Exactly one of [sha] and [content] is set. */
    class NewEntry(val path: String, val mode: String, val sha: String?, val content: String?)

    fun getUserLogin(): String = getJson("/user").getString("login")

    /** The repositories owned by the token's user. */
    fun listRepositories(): List<Repository> =
        getPages("/user/repos?affiliation=owner&sort=full_name").map {
            Repository(
                it.getJSONObject("owner").getString("login"), it.getString("name"),
                it.getString("default_branch"), it.optBoolean("private")
            )
        }

    fun listBranches(owner: String, repo: String): List<String> =
        getPages("${repositoryPath(owner, repo)}/branches").map { it.getString("name") }

    /** Lists a directory. [path] is relative to the repository root and empty for the root. */
    fun listDirectory(owner: String, repo: String, branch: String, path: String): List<Content> {
        val url = buildString {
            append(repositoryPath(owner, repo))
            append("/contents")
            if (path.isNotEmpty()) {
                append('/')
                append(encodePath(path))
            }
            append("?ref=")
            append(encodeSegment(branch))
        }
        val text = try {
            execute("GET", url).use { it.body!!.string() }
        } catch (e: GitHubException) {
            // A repository without any commit answers 404 for its root.
            if (e.code == 404 && path.isEmpty() && isEmptyRepository(owner, repo)) {
                return emptyList()
            }
            throw e
        }
        if (!text.trimStart().startsWith("[")) {
            throw GitHubException("Not a folder: $path")
        }
        val array = JSONArray(text)
        return List(array.length()) {
            val entry = array.getJSONObject(it)
            Content(
                entry.getString("name"), entry.getString("type") == "dir", entry.optLong("size"),
                entry.getString("sha")
            )
        }
    }

    /** The raw content of a file. The caller closes the stream. */
    fun openFile(owner: String, repo: String, branch: String, path: String): InputStream {
        val url = "${repositoryPath(owner, repo)}/contents/${encodePath(path)}" +
            "?ref=${encodeSegment(branch)}"
        return execute("GET", url, accept = "application/vnd.github.raw+json").body!!.byteStream()
    }

    /** The commit a branch points at, or null if the repository has no commit yet. */
    fun getBranchHead(owner: String, repo: String, branch: String): String? =
        try {
            getJson("${repositoryPath(owner, repo)}/git/ref/heads/${encodePath(branch)}")
                .getJSONObject("object").getString("sha")
        } catch (e: GitHubException) {
            when {
                e.code == 409 -> null
                e.code == 404 && isEmptyRepository(owner, repo) -> null
                e.code == 404 -> throw GitHubException(
                    "Branch \"$branch\" was not found in $owner/$repo, or the token can't see it.",
                    404, e
                )
                else -> throw e
            }
        }

    private fun isEmptyRepository(owner: String, repo: String): Boolean =
        try {
            execute("GET", "${repositoryPath(owner, repo)}/commits?per_page=1").use { false }
        } catch (e: GitHubException) {
            e.code == 409
        }

    fun getCommitTree(owner: String, repo: String, commitSha: String): String =
        getJson("${repositoryPath(owner, repo)}/git/commits/$commitSha")
            .getJSONObject("tree").getString("sha")

    fun getTree(owner: String, repo: String, treeSha: String): List<TreeEntry> {
        val json = getJson("${repositoryPath(owner, repo)}/git/trees/$treeSha")
        if (json.optBoolean("truncated")) {
            throw GitHubException("A folder in this repository is too large for GitHub to list.")
        }
        val array = json.getJSONArray("tree")
        return List(array.length()) {
            val entry = array.getJSONObject(it)
            TreeEntry(
                entry.getString("path"), entry.getString("mode"), entry.getString("type"),
                entry.getString("sha")
            )
        }
    }

    /** Uploads [size] bytes read from [open] without holding the whole file in memory. */
    fun createBlob(owner: String, repo: String, size: Long, open: () -> InputStream): String =
        execute(
            "POST", "${repositoryPath(owner, repo)}/git/blobs",
            Base64JsonBody("{\"encoding\":\"base64\",\"content\":\"", size, open, "\"}")
        ).use { JSONObject(it.body!!.string()).getString("sha") }

    fun createTree(
        owner: String,
        repo: String,
        baseTree: String,
        entries: List<NewEntry>
    ): String {
        val array = JSONArray()
        for (entry in entries) {
            val json = JSONObject()
                .put("path", entry.path)
                .put("mode", entry.mode)
                .put("type", "blob")
            if (entry.sha != null) {
                json.put("sha", entry.sha)
            } else {
                json.put("content", entry.content)
            }
            array.put(json)
        }
        return sendJson(
            "POST", "${repositoryPath(owner, repo)}/git/trees",
            JSONObject().put("base_tree", baseTree).put("tree", array)
        ).getString("sha")
    }

    fun createCommit(
        owner: String,
        repo: String,
        message: String,
        tree: String,
        parent: String
    ): String =
        sendJson(
            "POST", "${repositoryPath(owner, repo)}/git/commits",
            JSONObject()
                .put("message", message)
                .put("tree", tree)
                .put("parents", JSONArray().put(parent))
        ).getString("sha")

    /** Moves a branch forward. Fails instead of overwriting newer commits. */
    fun updateBranch(owner: String, repo: String, branch: String, commitSha: String) {
        sendJson(
            "PATCH", "${repositoryPath(owner, repo)}/git/refs/heads/${encodePath(branch)}",
            JSONObject().put("sha", commitSha).put("force", false)
        )
    }

    /**
     * Creates one file as its own commit on the default branch. Only used for the first file of an
     * empty repository, where the Git data API does not work.
     */
    fun createFirstFile(
        owner: String,
        repo: String,
        path: String,
        message: String,
        size: Long,
        open: () -> InputStream
    ) {
        val prefix = "{\"message\":${JSONObject.quote(message)},\"content\":\""
        execute(
            "PUT", "${repositoryPath(owner, repo)}/contents/${encodePath(path)}",
            Base64JsonBody(prefix, size, open, "\"}")
        ).close()
    }

    private fun getJson(url: String): JSONObject =
        execute("GET", url).use { JSONObject(it.body!!.string()) }

    private fun getPages(url: String): List<JSONObject> {
        val results = mutableListOf<JSONObject>()
        val separator = if ('?' in url) '&' else '?'
        var page = 1
        while (true) {
            val array = execute("GET", "$url${separator}per_page=100&page=$page")
                .use { JSONArray(it.body!!.string()) }
            for (i in 0 until array.length()) {
                results.add(array.getJSONObject(i))
            }
            if (array.length() < 100) {
                return results
            }
            ++page
        }
    }

    private fun sendJson(method: String, url: String, json: JSONObject): JSONObject =
        execute(method, url, json.toString().toByteArray().toRequestBody(JSON_MEDIA_TYPE))
            .use { JSONObject(it.body!!.string()) }

    private fun execute(
        method: String,
        url: String,
        body: RequestBody? = null,
        accept: String = "application/vnd.github+json"
    ): Response {
        val request = Request.Builder()
            .url(baseUrl + url)
            .header("Authorization", "Bearer $token")
            .header("Accept", accept)
            .header("User-Agent", "Pinchy")
            .method(method, body)
            .build()
        var attempt = 0
        val mutation = method != "GET" && method != "HEAD" && method != "OPTIONS"
        while (true) {
            checkInterrupted()
            pacer.acquire(mutation, { sleep(it) }, { onWait(it) })
            try {
                checkInterrupted()
                val response = try {
                    client.newCall(request).execute()
                } catch (e: InterruptedIOException) {
                    if (Thread.currentThread().isInterrupted) throw e
                    throw GitHubException("GitHub took too long to answer. Try again.", 0, e)
                } catch (e: IOException) {
                    throw GitHubException(
                        "Can't reach GitHub. Check the connection. (${e.message})", 0, e
                    )
                }
                val code = response.code
                val retryAfter = response.header("Retry-After")?.toLongOrNull()
                val exhausted = response.header("X-RateLimit-Remaining") == "0"
                val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
                val wallSeconds = System.currentTimeMillis() / 1000
                if (response.isSuccessful) {
                    // The last successful request can exhaust the primary budget. Proactively wait.
                    if (exhausted && reset != null) {
                        pacer.deferFor(GitHubRequestPacer.retryWaitMillis(null, true, reset, wallSeconds, 0))
                    }
                    return response
                }
                val message = response.use { errorMessage(it) }
                // Replay reads and immutable Git objects only. A blob body opens a fresh stream.
                // Ref updates are reconciled by the uploader before any repeat write.
                val replayable = !mutation || (method == "POST" &&
                    (url.endsWith("/git/blobs") || url.endsWith("/git/trees") ||
                        url.endsWith("/git/commits")))
                if (replayable && code in 502..504 && attempt < MAX_RETRIES) {
                    val delay = maxOf(2000L shl attempt,
                        (retryAfter ?: 0L).coerceIn(0L, 86400L) * 1000L)
                    if (delay <= GitHubRequestPacer.MAX_AUTO_WAIT_MILLIS) {
                        pacer.deferFor(delay)
                        ++attempt
                        continue
                    }
                }
                val isRateLimit = code == 429 || (code == 403 &&
                    (retryAfter != null || exhausted || message.contains("rate limit", ignoreCase = true)))
                if (isRateLimit) {
                    val wait = GitHubRequestPacer.retryWaitMillis(
                        retryAfter, exhausted, reset, wallSeconds, attempt
                    )
                    // Record cooldown even when retry is exhausted; other jobs must not keep hitting GitHub.
                    pacer.deferFor(wait)
                    if (wait <= GitHubRequestPacer.MAX_AUTO_WAIT_MILLIS && attempt < MAX_RETRIES) {
                        ++attempt
                        continue // acquire() waits and reports before making the next request.
                    }
                    throw GitHubException(
                        "GitHub's rate limit is reached. Try again in about ${wait / 60_000 + 1} minutes.",
                        code
                    )
                }
                throw GitHubException(
                    when (code) {
                        401 -> "GitHub did not accept the token. Make a new one and connect again."
                        403 -> "GitHub refused: $message. Check what the token is allowed to do."
                        404 -> "Not found on GitHub, or the token can't see it: $message"
                        else -> "GitHub error $code: $message"
                    },
                    code
                )
            } finally {
                pacer.release(mutation)
            }
        }
    }

    private fun errorMessage(response: Response): String {
        val text = try {
            response.body!!.string()
        } catch (e: IOException) {
            return response.message
        }
        return try {
            JSONObject(text).optString("message", response.message)
        } catch (e: org.json.JSONException) {
            response.message
        }
    }

    private fun checkInterrupted() {
        if (Thread.currentThread().isInterrupted) {
            throw InterruptedIOException()
        }
    }

    private fun repositoryPath(owner: String, repo: String): String =
        "/repos/${encodeSegment(owner)}/${encodeSegment(repo)}"

    private fun encodePath(path: String): String =
        path.split('/').joinToString("/") { encodeSegment(it) }

    private fun encodeSegment(segment: String): String =
        java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    /** A JSON object with one large Base64 string in it, written out in chunks. */
    private class Base64JsonBody(
        prefix: String,
        private val size: Long,
        private val open: () -> InputStream,
        suffix: String
    ) : RequestBody() {
        private val prefixBytes = prefix.toByteArray()
        private val suffixBytes = suffix.toByteArray()

        override fun contentType(): MediaType = JSON_MEDIA_TYPE

        override fun contentLength(): Long =
            prefixBytes.size + (size + 2) / 3 * 4 + suffixBytes.size

        override fun writeTo(sink: BufferedSink) {
            sink.write(prefixBytes)
            var total = 0L
            open().use { input ->
                // A multiple of 3, so that every chunk but the last encodes without padding.
                val buffer = ByteArray(3 * 16 * 1024)
                while (true) {
                    var count = 0
                    while (count < buffer.size) {
                        val read = input.read(buffer, count, buffer.size - count)
                        if (read == -1) {
                            break
                        }
                        count += read
                    }
                    if (count == 0) {
                        break
                    }
                    total += count
                    sink.writeUtf8(buffer.toByteString(0, count).base64())
                    if (count < buffer.size) {
                        break
                    }
                }
            }
            if (total != size) {
                throw IOException("The file changed while it was being uploaded.")
            }
            sink.write(suffixBytes)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private const val API_BASE_URL = "https://api.github.com"
        private const val MAX_RETRIES = 5
        private val sharedPacer = GitHubRequestPacer()

        private val client by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build()
        }
    }
}
