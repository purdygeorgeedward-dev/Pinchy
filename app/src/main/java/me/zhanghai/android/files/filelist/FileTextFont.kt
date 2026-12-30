/* Pinchy: file browser font choices. Bundled fonts retain their original OFL licences. */
package me.zhanghai.android.files.filelist

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.StringRes
import androidx.core.content.res.ResourcesCompat
import me.zhanghai.android.files.R

enum class FileTextFont(val key: String, @StringRes val labelRes: Int) {
    ROUNDED("rounded", R.string.file_font_rounded),
    SYSTEM("system", R.string.file_font_system),
    LATO("lato", R.string.file_font_lato),
    FIRA("fira", R.string.file_font_fira),
    SOURCE("source", R.string.file_font_source),
    SERIF("serif", R.string.file_font_serif),
    MONO("mono", R.string.file_font_mono);

    fun typeface(context: Context, style: Int = Typeface.NORMAL): Typeface {
        val base = when (this) {
            ROUNDED -> ResourcesCompat.getFont(context, R.font.pinchy_rounded)
            LATO -> ResourcesCompat.getFont(context, R.font.pinchy_lato)
            FIRA -> ResourcesCompat.getFont(context, R.font.pinchy_fira_sans)
            SOURCE -> ResourcesCompat.getFont(context, R.font.pinchy_source_sans)
            SYSTEM -> Typeface.SANS_SERIF
            SERIF -> Typeface.SERIF
            MONO -> Typeface.MONOSPACE
        }
        return Typeface.create(base ?: Typeface.DEFAULT, style)
    }

    companion object {
        fun fromKey(key: String): FileTextFont = values().firstOrNull { it.key == key } ?: ROUNDED
    }
}
