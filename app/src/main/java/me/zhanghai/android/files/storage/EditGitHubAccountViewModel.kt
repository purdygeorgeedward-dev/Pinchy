/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import me.zhanghai.android.files.provider.github.GitHubAccount
import me.zhanghai.android.files.provider.github.GitHubFiles
import me.zhanghai.android.files.provider.github.client.GitHubApi
import me.zhanghai.android.files.util.ActionState
import me.zhanghai.android.files.util.isFinished
import me.zhanghai.android.files.util.isReady

class EditGitHubAccountViewModel : ViewModel() {
    private val _connectState =
        MutableStateFlow<ActionState<Unit, List<GitHubApi.Repository>>>(ActionState.Ready())
    val connectState = _connectState.asStateFlow()

    /** Checks the token, stores it if it works, and lists the user's repositories. */
    fun connect(token: String) {
        viewModelScope.launch {
            check(_connectState.value.isReady)
            _connectState.value = ActionState.Running(Unit)
            _connectState.value = try {
                val repositories = runInterruptible(Dispatchers.IO) {
                    val api = GitHubApi(token)
                    val login = api.getUserLogin()
                    val repositories = api.listRepositories()
                    GitHubAccount.save(login, token)
                    GitHubFiles.clearCache()
                    repositories
                }
                ActionState.Success(Unit, repositories)
            } catch (e: Exception) {
                ActionState.Error(Unit, e)
            }
        }
    }

    fun finishConnecting() {
        viewModelScope.launch {
            check(_connectState.value.isFinished)
            _connectState.value = ActionState.Ready()
        }
    }
}
