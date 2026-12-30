/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.IOException
import java8.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.GithubPushDialogBinding
import me.zhanghai.android.files.provider.github.GitHubFiles
import me.zhanghai.android.files.provider.github.GitHubRepository
import me.zhanghai.android.files.provider.github.createRootPath
import me.zhanghai.android.files.provider.github.gitHubRepository
import me.zhanghai.android.files.provider.github.gitHubRepositoryPath
import me.zhanghai.android.files.provider.github.isGitHubPath
import me.zhanghai.android.files.storage.GitHubDrives
import me.zhanghai.android.files.ui.UnfilteredArrayAdapter
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.launchSafe
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.show
import me.zhanghai.android.files.util.showToast

/** Asks where on GitHub the selected files go, and for the commit message. */
class GitHubPushDialogFragment : AppCompatDialogFragment() {
    private val openDirectoryLauncher = registerForActivityResult(
        FileListActivity.OpenDirectoryContract(), ::onOpenDirectoryResult
    )

    private val args by args<Args>()

    private lateinit var binding: GithubPushDialogBinding

    private val listener: Listener
        get() = requireParentFragment() as Listener

    private val repositories: List<GitHubRepository>
        get() {
            val drives = GitHubDrives.all.map { it.repository }
            // The folder being pasted into may be on a drive that has since changed.
            val initial = args.repository
            return if (initial != null && drives.none { it.fullName == initial.fullName }) {
                drives + initial
            } else {
                drives
            }
        }

    private var branchesJob: Job? = null

    private var branchesRepository: String? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.github_push_title)
            .apply {
                binding = GithubPushDialogBinding.inflate(context.layoutInflater)
                binding.repositoryEdit.setAdapter(
                    UnfilteredArrayAdapter(
                        binding.repositoryEdit.context, R.layout.dropdown_item,
                        objects = repositories.map { it.fullName }.distinct()
                    )
                )
                binding.repositoryEdit.doAfterTextChanged { loadBranches() }
                binding.browseButton.setOnClickListener { browse() }
                binding.messageEdit.doAfterTextChanged { binding.messageLayout.error = null }
                binding.originalsText.isVisible = args.isMove
                if (savedInstanceState == null) {
                    val repository = args.repository ?: repositories.firstOrNull()
                    if (repository != null) {
                        binding.branchEdit.setText(repository.branch, false)
                        binding.repositoryEdit.setText(repository.fullName, false)
                    }
                    binding.folderEdit.setText(args.folder)
                    binding.messageEdit.setText(defaultMessage())
                }
                setView(binding.root)
            }
            .setPositiveButton(R.string.github_push_action, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
            .apply {
                // Set the listener here so that the dialog stays open if something is missing.
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { push() }
                }
            }

    private fun defaultMessage(): String {
        val files = args.files
        return if (files.size == 1) {
            getString(R.string.github_push_message_one_format, files.single().name)
        } else {
            getString(R.string.github_push_message_multiple_format, files.size)
        }
    }

    private val selectedRepository: GitHubRepository?
        get() {
            val fullName = binding.repositoryEdit.text.toString()
            return repositories.firstOrNull { it.fullName == fullName }
        }

    private fun loadBranches() {
        val repository = selectedRepository ?: return
        if (repository.fullName == branchesRepository) {
            return
        }
        branchesRepository = repository.fullName
        branchesJob?.cancel()
        setBranches(listOf(repository.branch))
        branchesJob = lifecycleScope.launch {
            val branches = try {
                runInterruptible(Dispatchers.IO) {
                    GitHubFiles.api().listBranches(repository.owner, repository.name)
                }
            } catch (e: IOException) {
                showToast(e.message ?: e.toString())
                return@launch
            }
            // An empty repository has no branch yet. Keep its default one.
            if (branches.isNotEmpty()) {
                setBranches(branches)
                if (binding.branchEdit.text.toString() !in branches) {
                    val branch = if (repository.branch in branches) {
                        repository.branch
                    } else {
                        branches.first()
                    }
                    binding.branchEdit.setText(branch, false)
                }
            }
        }
    }

    private fun setBranches(branches: List<String>) {
        binding.branchEdit.setAdapter(
            UnfilteredArrayAdapter(
                binding.branchEdit.context, R.layout.dropdown_item, objects = branches
            )
        )
        if (binding.branchEdit.text.isEmpty()) {
            binding.branchEdit.setText(branches.first(), false)
        }
    }

    private fun browse() {
        val repository = selectedRepository ?: return
        val branch = binding.branchEdit.text.toString().ifEmpty { repository.branch }
        openDirectoryLauncher.launchSafe(
            repository.copy(branch = branch).createRootPath(), this
        )
    }

    private fun onOpenDirectoryResult(path: Path?) {
        path ?: return
        if (!path.isGitHubPath) {
            showToast(R.string.github_push_error_not_github)
            return
        }
        val repository = path.gitHubRepository
        binding.branchEdit.setText(repository.branch, false)
        binding.repositoryEdit.setText("${repository.owner}/${repository.name}", false)
        binding.folderEdit.setText(path.gitHubRepositoryPath)
    }

    private fun push() {
        val repository = selectedRepository
        if (repository == null) {
            showToast(R.string.github_push_error_repository)
            return
        }
        val message = binding.messageEdit.text.toString().trim()
        if (message.isEmpty()) {
            binding.messageLayout.error = getString(R.string.github_push_error_message)
            return
        }
        val folder = binding.folderEdit.text.toString().trim().trim('/')
        val branch = binding.branchEdit.text.toString().ifEmpty { repository.branch }
        listener.pushToGitHub(
            args.files, repository.copy(branch = branch), folder, message, args.isFromPaste,
            args.isMove
        )
        dismiss()
    }

    private val GitHubRepository.fullName: String
        get() = "$owner/$name"

    companion object {
        /**
         * @param repository where to push, if already known from the folder being pasted into
         */
        fun show(
            files: FileItemSet,
            repository: GitHubRepository?,
            folder: String,
            isFromPaste: Boolean,
            isMove: Boolean,
            fragment: Fragment
        ) {
            GitHubPushDialogFragment()
                .putArgs(Args(files, repository, folder, isFromPaste, isMove))
                .show(fragment)
        }
    }

    @Parcelize
    class Args(
        val files: FileItemSet,
        val repository: GitHubRepository?,
        val folder: String,
        val isFromPaste: Boolean,
        val isMove: Boolean
    ) : ParcelableArgs

    interface Listener {
        fun pushToGitHub(
            files: FileItemSet,
            repository: GitHubRepository,
            folder: String,
            message: String,
            isFromPaste: Boolean,
            isMove: Boolean
        )
    }
}
