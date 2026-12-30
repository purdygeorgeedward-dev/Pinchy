/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github.client

import java.io.IOException

/** An error answered by GitHub. The message is written to be shown to the user. */
class GitHubException(
    message: String,
    val code: Int = 0,
    cause: Throwable? = null
) : IOException(message, cause)
