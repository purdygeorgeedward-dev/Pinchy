/* Pinchy: optional neutral gray list rules or alternating pairs of rows. */
package me.zhanghai.android.files.filelist

import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import androidx.recyclerview.widget.RecyclerView

/** No layout offsets and no change to selection/ripple drawables. Draw behind normal list rows. */
class FileListRowDecoration(private val isList: () -> Boolean) : RecyclerView.ItemDecoration() {
    var style = "plain"
    private val paint = Paint()

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (!isList() || (style != "lines" && style != "bars")) return
        val resources = parent.resources
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        // Composites onto white/black as #D6D6D6/#333333 (lines), #F7F7F7/#0F0F0F (bars).
        paint.color = when (style) {
            "lines" -> if (dark) 0x33FFFFFF else 0x29000000
            else -> if (dark) 0x0FFFFFFF else 0x08000000
        }
        val thickness = (0.5f * resources.displayMetrics.density).coerceAtLeast(1f)
        val saved = canvas.save()
        canvas.clipRect(parent.paddingLeft, parent.paddingTop,
            parent.width - parent.paddingRight, parent.height - parent.paddingBottom)
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION) continue
            val top = child.top + child.translationY
            val bottom = child.bottom + child.translationY
            val left = child.left + child.translationX
            val right = child.right + child.translationX
            if (style == "bars") {
                if (position % 4 < 2) canvas.drawRect(left, top, right, bottom, paint)
            } else if (position > 0) {
                canvas.drawRect(left, top, right, top + thickness, paint)
            }
        }
        canvas.restoreToCount(saved)
    }
}
