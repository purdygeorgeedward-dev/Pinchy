/*
 * Pinchy: two boxes. GPL-3.0, same as the rest of the app.
 */

package me.zhanghai.android.files.filelist

/** How the two boxes are arranged. The position is what gets saved. */
enum class PaneLayout {
    /** Stacked in portrait, side by side in landscape. */
    AUTOMATIC,
    STACKED,
    SIDE_BY_SIDE
}
