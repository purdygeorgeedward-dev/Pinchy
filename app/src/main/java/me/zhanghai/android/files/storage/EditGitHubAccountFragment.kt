/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.storage

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.EditGithubAccountFragmentBinding
import me.zhanghai.android.files.provider.github.GitHubAccount
import me.zhanghai.android.files.provider.github.GitHubFiles
import me.zhanghai.android.files.provider.github.client.GitHubApi
import me.zhanghai.android.files.util.ActionState
import me.zhanghai.android.files.util.fadeToVisibilityUnsafe
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.hideTextInputLayoutErrorOnTextChange
import me.zhanghai.android.files.util.isReady
import me.zhanghai.android.files.util.setResult
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.startActivitySafe
import me.zhanghai.android.files.util.viewModels

class EditGitHubAccountFragment : Fragment() {
    private val viewModel by viewModels { { EditGitHubAccountViewModel() } }

    private lateinit var binding: EditGithubAccountFragmentBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launchWhenStarted {
            launch { viewModel.connectState.collect { onConnectStateChanged(it) } }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View =
        EditGithubAccountFragmentBinding.inflate(inflater, container, false)
            .also { binding = it }
            .root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val activity = requireActivity() as AppCompatActivity
        activity.lifecycleScope.launchWhenCreated {
            activity.setSupportActionBar(binding.toolbar)
            activity.supportActionBar!!.setDisplayHomeAsUpEnabled(true)
            activity.setTitle(R.string.storage_github_title)
        }

        val login = GitHubAccount.login.takeIf { GitHubAccount.isConnected }
        binding.statusText.isVisible = login != null
        if (login != null) {
            binding.statusText.text = getString(R.string.storage_github_connected_format, login)
            binding.tokenLayout.hint = getString(R.string.storage_github_token_replace)
            binding.connectButton.setText(R.string.storage_github_refresh)
        }
        binding.disconnectButton.isVisible = login != null
        binding.tokenEdit.hideTextInputLayoutErrorOnTextChange(binding.tokenLayout)
        binding.tokenPageButton.setOnClickListener {
            startActivitySafe(Intent(Intent.ACTION_VIEW, TOKEN_PAGE.toUri()))
        }
        binding.connectButton.setOnClickListener { connect() }
        binding.cancelButton.setOnClickListener { finish() }
        binding.disconnectButton.setOnClickListener { disconnect() }
    }

    private fun connect() {
        if (!viewModel.connectState.value.isReady) {
            return
        }
        val token = binding.tokenEdit.text.toString().trim().ifEmpty { GitHubAccount.token }
        if (token == null) {
            binding.tokenLayout.error = getString(R.string.storage_github_token_error_empty)
            return
        }
        // A token is plain printable text. Anything else can't be sent in a header.
        if (token.any { it <= ' ' || it > '~' }) {
            binding.tokenLayout.error = getString(R.string.storage_github_token_error_invalid)
            return
        }
        viewModel.connect(token)
    }

    private fun disconnect() {
        GitHubAccount.remove()
        GitHubFiles.clearCache()
        GitHubDrives.removeAll()
        setResult(Activity.RESULT_OK)
        finish()
    }

    private fun onConnectStateChanged(state: ActionState<Unit, List<GitHubApi.Repository>>) {
        when (state) {
            is ActionState.Ready, is ActionState.Running -> {
                val isConnecting = state is ActionState.Running
                binding.progress.fadeToVisibilityUnsafe(isConnecting)
                binding.scrollView.fadeToVisibilityUnsafe(!isConnecting)
                binding.connectButton.isEnabled = !isConnecting
                binding.disconnectButton.isEnabled = !isConnecting
            }
            is ActionState.Success -> {
                GitHubDrives.sync(state.result)
                showToast(
                    getString(R.string.storage_github_drives_added_format, state.result.size)
                )
                setResult(Activity.RESULT_OK)
                finish()
            }
            is ActionState.Error -> {
                val throwable = state.throwable
                throwable.printStackTrace()
                showToast(throwable.message ?: throwable.toString())
                viewModel.finishConnecting()
            }
        }
    }

    companion object {
        private const val TOKEN_PAGE = "https://github.com/settings/personal-access-tokens/new" +
            "?name=Pinchy&description=Push+files+from+Pinchy&contents=write"
    }
}
