package me.zhanghai.android.files.filejob

import android.text.TextUtils
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.MutableLiveData

/** Process-local snapshots. Jobs never hold an Activity or a View. */
internal object GitHubPushProgress {
    private data class State(
        val id: Int, val label: String, val percent: Int?, val finished: Boolean,
        val cancellable: Boolean
    )

    private val jobs = linkedMapOf<Int, State>()
    private val changes = MutableLiveData<Unit>()

    @Synchronized
    fun update(id: Int, label: String, percent: Int? = null, finished: Boolean = false,
               cancellable: Boolean = true) {
        jobs[id] = State(id, label, percent, finished, cancellable)
        // Bound history when pushes finish while the file list is closed.
        jobs.values.filter { it.finished }.dropLast(8).forEach { jobs.remove(it.id) }
        changes.postValue(Unit)
    }

    @Synchronized
    fun cancel(id: Int) {
        val state = jobs[id] ?: return
        if (!state.finished && state.cancellable) {
            update(id, state.label.substringBefore('\n') + "\nPush stopped · Check branch before retrying", finished = true)
        }
    }

    @Synchronized
    private fun dismiss(id: Int) {
        if (jobs[id]?.finished == true) jobs.remove(id)
        changes.postValue(Unit)
    }

    @Synchronized
    private fun snapshot() = jobs.values.sortedBy { it.finished }

    fun attach(panel: LinearLayout, owner: LifecycleOwner) {
        val context = panel.context
        val rows = mutableMapOf<Int, LinearLayout>()
        changes.observe(owner) {
            val states = snapshot()
            panel.visibility = if (states.isEmpty()) View.GONE else View.VISIBLE
            val ids = states.map { state -> state.id }
            if (rows.keys.toList() != ids) {
                rows.clear()
                panel.removeAllViews()
                for (id in ids) {
                    val row = LinearLayout(context)
                    val body = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        val pad = (8 * resources.displayMetrics.density).toInt()
                        setPadding(pad, pad, pad, pad)
                        addView(TextView(context).apply {
                            maxLines = 8
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal),
                            LinearLayout.LayoutParams(-1, -2))
                    }
                    row.gravity = android.view.Gravity.CENTER_VERTICAL
                    row.addView(body, LinearLayout.LayoutParams(0, -2, 1f))
                    row.addView(Button(context))
                    panel.addView(row)
                    rows[id] = row
                }
            }
            for (state in states) {
                val row = rows.getValue(state.id)
                val body = row.getChildAt(0) as LinearLayout
                (body.getChildAt(0) as TextView).text = state.label
                (body.getChildAt(1) as ProgressBar).apply {
                    visibility = if (state.finished && state.percent == null) View.GONE else View.VISIBLE
                    isIndeterminate = state.percent == null
                    progress = state.percent ?: 0
                }
                (row.getChildAt(1) as Button).apply {
                    isEnabled = state.finished || state.cancellable
                    setText(if (state.finished) android.R.string.ok else android.R.string.cancel)
                    setOnClickListener {
                        if (state.finished) dismiss(state.id) else FileJobService.cancelJob(state.id)
                    }
                }
            }
        }
    }
}
