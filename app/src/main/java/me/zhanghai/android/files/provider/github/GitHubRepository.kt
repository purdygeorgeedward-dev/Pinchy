/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.provider.common.UriAuthority

/** One branch of one repository. Each is its own file system. */
@Parcelize
data class GitHubRepository(
    val owner: String,
    val name: String,
    val branch: String
) : Parcelable {
    // Git branch names can't contain ':', and neither can GitHub owner or repository names.
    fun toUriAuthority(): UriAuthority = UriAuthority("$owner:$name:$branch", HOST, null)

    override fun toString(): String = toUriAuthority().toString()

    companion object {
        const val SCHEME = "github"
        const val HOST = "github.com"

        fun fromUriUserInfo(userInfo: String): GitHubRepository {
            val parts = userInfo.split(':', limit = 3)
            require(parts.size == 3) { "GitHub URI must name owner, repository and branch" }
            return GitHubRepository(parts[0], parts[1], parts[2])
        }
    }
}
