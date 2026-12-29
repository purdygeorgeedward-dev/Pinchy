/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.commit
import androidx.fragment.app.commitNow
import java8.nio.file.Path
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.FileListActivityBinding
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.extraPath
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.valueCompat

class FileListActivity : AppActivity() {
    private lateinit var binding: FileListActivityBinding

    private lateinit var fragment: FileListFragment

    // Pinchy: two boxes.
    private var secondFragment: FileListFragment? = null

    private var isSecondPaneActive = false

    /** The box that was touched last. Back and keyboard shortcuts go to it. */
    val activePaneFragment: FileListFragment
        get() = secondFragment?.takeIf { isSecondPaneActive } ?: fragment

    /** No second box while another app is asking us to pick a file or folder. */
    val canUseTwoPanes: Boolean
        get() = when (intent.action) {
            Intent.ACTION_GET_CONTENT, Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_CREATE_DOCUMENT,
            Intent.ACTION_OPEN_DOCUMENT_TREE -> false
            else -> true
        }

    val isTwoPanes: Boolean
        get() = canUseTwoPanes && Settings.FILE_LIST_TWO_PANES.valueCompat

    val isSideBySide: Boolean
        get() = isTwoPanes && when (Settings.FILE_LIST_PANE_LAYOUT.valueCompat) {
            PaneLayout.AUTOMATIC ->
                resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            PaneLayout.STACKED -> false
            PaneLayout.SIDE_BY_SIDE -> true
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Pinchy: the screen is now a layout with room for two file lists.
        // // Calls ensureSubDecor().
        // findViewById<View>(android.R.id.content)
        binding = FileListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (savedInstanceState == null) {
            fragment = FileListFragment().putArgs(FileListFragment.Args(intent))
            // supportFragmentManager.commit { add(android.R.id.content, fragment) }
            supportFragmentManager.commit { add(R.id.firstPane, fragment) }
        } else {
            // fragment = supportFragmentManager.findFragmentById(android.R.id.content)
            fragment = supportFragmentManager.findFragmentById(R.id.firstPane)
                as FileListFragment
            secondFragment = supportFragmentManager.findFragmentById(R.id.secondPane)
                as FileListFragment?
            isSecondPaneActive = savedInstanceState.getBoolean(STATE_SECOND_PANE_ACTIVE)
        }
        binding.firstPane.onTouchDown = { isSecondPaneActive = false }
        binding.secondPane.onTouchDown = { isSecondPaneActive = true }
        ViewCompat.setOnApplyWindowInsetsListener(binding.firstPane) { _, insets ->
            trimPaneInsets(insets, true)
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.secondPane) { _, insets ->
            trimPaneInsets(insets, false)
        }
        Settings.FILE_LIST_TWO_PANES.observe(this) { updatePanes() }
        Settings.FILE_LIST_PANE_LAYOUT.observe(this) { updatePanes() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putBoolean(STATE_SECOND_PANE_ACTIVE, isSecondPaneActive)
    }

    private fun updatePanes() {
        val isTwoPanes = isTwoPanes
        if (isTwoPanes) {
            if (secondFragment == null) {
                // Start in the folder the first box shows.
                val path = fragment.currentPathOrNull
                val secondIntent = if (path != null) {
                    createViewIntent(path)
                } else {
                    FileListActivity::class.createIntent()
                }
                val newFragment = FileListFragment().putArgs(FileListFragment.Args(secondIntent))
                secondFragment = newFragment
                supportFragmentManager.commitNow { add(R.id.secondPane, newFragment) }
            }
        } else {
            secondFragment?.let {
                secondFragment = null
                isSecondPaneActive = false
                supportFragmentManager.commitNow { remove(it) }
            }
        }
        binding.paneDivider.isVisible = isTwoPanes
        binding.secondPane.isVisible = isTwoPanes
        val isSideBySide = isSideBySide
        binding.paneLayout.orientation =
            if (isSideBySide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        val dividerSize = (DIVIDER_SIZE_DP * resources.displayMetrics.density).toInt()
        arrayOf<View>(binding.firstPane, binding.secondPane).forEach {
            it.updateLayoutParams {
                width = if (isSideBySide) 0 else ViewGroup.LayoutParams.MATCH_PARENT
                height = if (isSideBySide) ViewGroup.LayoutParams.MATCH_PARENT else 0
            }
        }
        binding.paneDivider.updateLayoutParams {
            width = if (isSideBySide) dividerSize else ViewGroup.LayoutParams.MATCH_PARENT
            height = if (isSideBySide) ViewGroup.LayoutParams.MATCH_PARENT else dividerSize
        }
        ViewCompat.requestApplyInsets(binding.paneLayout)
    }

    // Each box only keeps the system bar space on the screen edges it touches.
    @Suppress("DEPRECATION")
    private fun trimPaneInsets(insets: WindowInsetsCompat, isFirst: Boolean): WindowInsetsCompat {
        if (!isTwoPanes) {
            return insets
        }
        var left = insets.systemWindowInsetLeft
        var top = insets.systemWindowInsetTop
        var right = insets.systemWindowInsetRight
        var bottom = insets.systemWindowInsetBottom
        if (isSideBySide) {
            val isRtl = binding.paneLayout.layoutDirection == View.LAYOUT_DIRECTION_RTL
            if (isFirst != isRtl) right = 0 else left = 0
        } else {
            if (isFirst) bottom = 0 else top = 0
        }
        return WindowInsetsCompat.Builder(insets)
            .setSystemWindowInsets(Insets.of(left, top, right, bottom))
            .build()
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        // if (fragment.onKeyShortcut(keyCode, event)) {
        if (activePaneFragment.onKeyShortcut(keyCode, event)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    companion object {
        private const val STATE_SECOND_PANE_ACTIVE = "second_pane_active"
        private const val DIVIDER_SIZE_DP = 2

        fun createViewIntent(path: Path): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_VIEW)
                .apply { extraPath = path }
    }

    class OpenFileContract : ActivityResultContract<List<MimeType>, Path?>() {
        override fun createIntent(context: Context, input: List<MimeType>): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_OPEN_DOCUMENT)
                .setType(MimeType.ANY.value)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_MIME_TYPES, input.map { it.value }.toTypedArray())

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }

    class CreateFileContract : ActivityResultContract<Triple<MimeType, String?, Path?>, Path?>() {
        override fun createIntent(
            context: Context,
            input: Triple<MimeType, String?, Path?>
        ): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_CREATE_DOCUMENT)
                .setType(input.first.value)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .apply {
                    input.second?.let { putExtra(Intent.EXTRA_TITLE, it) }
                    input.third?.let { extraPath = it }
                }

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }

    class OpenDirectoryContract : ActivityResultContract<Path?, Path?>() {
        override fun createIntent(context: Context, input: Path?): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .apply { input?.let { extraPath = it } }

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }
}
