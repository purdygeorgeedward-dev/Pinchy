/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import me.zhanghai.android.files.provider.common.AbstractPathObservable

/** GitHub is not polled. A screen refreshes when Pinchy itself changes the repository. */
internal class GitHubPathObservable(
    repository: GitHubRepository,
    intervalMillis: Long
) : AbstractPathObservable(intervalMillis) {
    private val listener: () -> Unit = { notifyObservers() }

    init {
        GitHubFiles.addChangeListener(repository, listener)
    }

    override fun onCloseLocked() {
        GitHubFiles.removeChangeListener(listener)
    }
}
