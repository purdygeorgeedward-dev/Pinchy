/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.storage

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.EditGithubDriveDialogBinding
import me.zhanghai.android.files.provider.github.GitHubFiles
import me.zhanghai.android.files.ui.UnfilteredArrayAdapter
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.showToast

/** Renames a GitHub drive, picks the branch it shows, or removes it. */
class EditGitHubDriveDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private lateinit var binding: EditGithubDriveDialogBinding

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(args.drive.fullName)
            .apply {
                binding = EditGithubDriveDialogBinding.inflate(context.layoutInflater)
                val drive = args.drive
                binding.nameLayout.placeholderText = drive.repository.name
                if (savedInstanceState == null) {
                    binding.nameEdit.setText(drive.getName(binding.nameEdit.context))
                    binding.branchEdit.setText(drive.repository.branch, false)
                }
                setBranches(listOf(drive.repository.branch))
                setView(binding.root)
            }
            .setPositiveButton(android.R.string.ok) { _, _ -> save() }
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .setNeutralButton(R.string.remove) { _, _ -> remove() }
            .create()

    override fun onStart() {
        super.onStart()

        val repository = args.drive.repository
        lifecycleScope.launch {
            val branches = try {
                runInterruptible(Dispatchers.IO) {
                    GitHubFiles.api().listBranches(repository.owner, repository.name)
                }
            } catch (e: IOException) {
                showToast(e.message ?: e.toString())
                return@launch
            }
            if (branches.isNotEmpty()) {
                setBranches(branches)
            }
        }
    }

    private fun setBranches(branches: List<String>) {
        val adapter: ArrayAdapter<String> = UnfilteredArrayAdapter(
            binding.branchEdit.context, R.layout.dropdown_item, objects = branches
        )
        binding.branchEdit.setAdapter(adapter)
    }

    private fun save() {
        val drive = args.drive
        val customName = binding.nameEdit.text.toString()
            .takeIf { it.isNotEmpty() && it != drive.repository.name }
        val branch = binding.branchEdit.text.toString().ifEmpty { drive.repository.branch }
        Storages.replace(
            GitHubDrive(drive.id, customName, drive.repository.copy(branch = branch))
        )
        finish()
    }

    private fun remove() {
        Storages.remove(args.drive)
        finish()
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        finish()
    }

    @Parcelize
    class Args(val drive: GitHubDrive) : ParcelableArgs
}
