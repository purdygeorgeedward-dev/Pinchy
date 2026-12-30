/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.storage

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import java8.nio.file.Path
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.provider.github.GitHubRepository
import me.zhanghai.android.files.provider.github.client.GitHubApi
import me.zhanghai.android.files.provider.github.createRootPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.valueCompat
import kotlin.random.Random

/** A GitHub repository shown as a drive. The token is kept elsewhere, never in this object. */
@Parcelize
class GitHubDrive(
    override val id: Long,
    override val customName: String?,
    val repository: GitHubRepository
) : Storage() {
    override val iconRes: Int
        @DrawableRes
        get() = R.drawable.github_icon_white_24dp

    override fun getDefaultName(context: Context): String = repository.name

    override val description: String
        get() = "$fullName (${repository.branch})"

    override val path: Path
        get() = repository.createRootPath()

    val fullName: String
        get() = "${repository.owner}/${repository.name}"

    override fun createEditIntent(): Intent =
        EditGitHubDriveDialogActivity::class.createIntent()
            .putArgs(EditGitHubDriveDialogFragment.Args(this))
}

object GitHubDrives {
    val all: List<GitHubDrive>
        get() = Settings.STORAGES.valueCompat.filterIsInstance<GitHubDrive>()

    /**
     * Adds a drive for every repository that has none yet, and removes drives whose repository is no
     * longer listed. Existing drives keep their name and branch.
     */
    fun sync(repositories: List<GitHubApi.Repository>) {
        val fullNames = repositories.map { "${it.owner}/${it.name}" }.toSet()
        val storages = Settings.STORAGES.valueCompat.toMutableList()
        storages.removeAll { it is GitHubDrive && it.fullName !in fullNames }
        val existing = storages.filterIsInstance<GitHubDrive>().map { it.fullName }.toSet()
        for (repository in repositories) {
            if ("${repository.owner}/${repository.name}" !in existing) {
                storages.add(
                    GitHubDrive(
                        Random.nextLong(), null,
                        GitHubRepository(
                            repository.owner, repository.name, repository.defaultBranch
                        )
                    )
                )
            }
        }
        Settings.STORAGES.putValue(storages)
    }

    fun removeAll() {
        val storages = Settings.STORAGES.valueCompat.filter { it !is GitHubDrive }
        Settings.STORAGES.putValue(storages)
    }
}
