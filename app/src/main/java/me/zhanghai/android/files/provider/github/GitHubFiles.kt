/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import android.os.SystemClock
import me.zhanghai.android.files.provider.github.client.GitHubApi
import me.zhanghai.android.files.provider.github.client.GitHubException

/** The API with the stored token, plus a short-lived cache of folder listings. */
object GitHubFiles {
    private const val CACHE_MILLIS = 60_000L

    private class Listing(val time: Long, val entries: Map<String, GitHubApi.Content>)

    private val listings = mutableMapOf<Pair<GitHubRepository, String>, Listing>()

    private val changeListeners = mutableMapOf<() -> Unit, GitHubRepository>()

    fun api(onWait: (Long) -> Unit = {}): GitHubApi {
        val token = GitHubAccount.token ?: throw GitHubException(
            "Not connected to GitHub. Open the side menu, Add storage, then GitHub."
        )
        return GitHubApi(token, onWait = onWait)
    }

    /** Lists a folder from GitHub and remembers the answer. */
    fun list(repository: GitHubRepository, path: String): Map<String, GitHubApi.Content> {
        val entries = api()
            .listDirectory(repository.owner, repository.name, repository.branch, path)
            .associateBy { it.name }
        synchronized(listings) {
            listings[repository to path] = Listing(SystemClock.elapsedRealtime(), entries)
        }
        return entries
    }

    /** The entry at a path below the root, or null if there is none. */
    fun find(repository: GitHubRepository, path: String): GitHubApi.Content? {
        val parent = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        val cached = synchronized(listings) { listings[repository to parent] }
        val entries = if (cached != null &&
            SystemClock.elapsedRealtime() - cached.time < CACHE_MILLIS) {
            cached.entries
        } else {
            try {
                list(repository, parent)
            } catch (e: GitHubException) {
                if (e.code == 404) {
                    return null
                }
                throw e
            }
        }
        return entries[name]
    }

    /** Forgets cached listings of a repository and refreshes the screens that show it. */
    fun onChanged(repository: GitHubRepository) {
        synchronized(listings) {
            listings.keys.removeAll {
                it.first.owner == repository.owner && it.first.name == repository.name
            }
        }
        val listeners = synchronized(changeListeners) {
            changeListeners.filterValues {
                it.owner == repository.owner && it.name == repository.name
            }.keys.toList()
        }
        listeners.forEach { it() }
    }

    fun clearCache() {
        synchronized(listings) { listings.clear() }
    }

    fun addChangeListener(repository: GitHubRepository, listener: () -> Unit) {
        synchronized(changeListeners) { changeListeners[listener] = repository }
    }

    fun removeChangeListener(listener: () -> Unit) {
        synchronized(changeListeners) { changeListeners.remove(listener) }
    }
}
