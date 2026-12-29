/*
 * Pinchy: how folders are drawn. GPL-3.0, same as the rest of the app.
 */

package me.zhanghai.android.files.filelist

import androidx.annotation.DrawableRes
import me.zhanghai.android.files.R

// The order matches settings_folder_style_entries, and the position is what gets saved.
enum class FolderStyle(@DrawableRes val iconRes: Int, @DrawableRes val thumbnailRes: Int) {
    CLASSIC(R.drawable.file_directory_icon, R.drawable.file_directory_thumbnail),
    THEME_COLOR(R.drawable.folder_theme_icon, R.drawable.folder_theme_thumbnail),
    MANILA(R.drawable.folder_manila_icon, R.drawable.folder_manila_thumbnail),
    PINCHY(R.drawable.folder_pinchy_icon, R.drawable.folder_pinchy_thumbnail),
    BLUE(R.drawable.folder_blue_icon, R.drawable.folder_blue_thumbnail),
    RED(R.drawable.folder_red_icon, R.drawable.folder_red_thumbnail),
    OUTLINE(R.drawable.folder_outline_icon, R.drawable.folder_outline_thumbnail)
}
