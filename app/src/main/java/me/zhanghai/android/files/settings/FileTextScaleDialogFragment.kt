/* Pinchy: independently adjust file font and text size using a live pinch preview. */
package me.zhanghai.android.files.settings

import android.annotation.SuppressLint
import android.app.Dialog
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.FileGallerySizing
import me.zhanghai.android.files.filelist.FileTextFont
import me.zhanghai.android.files.ui.PinchZoomDetector
import me.zhanghai.android.files.ui.applyPinchyFont
import me.zhanghai.android.files.util.valueCompat
import kotlin.math.roundToInt

class FileTextScaleDialogFragment : AppCompatDialogFragment() {
    private var draftPercent = 100
    private var draftFont = FileTextFont.ROUNDED

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val builder = MaterialAlertDialogBuilder(requireContext(), theme)
        val context = builder.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        draftPercent = savedInstanceState?.getInt(STATE_SCALE, 100)
            ?: (FileGallerySizing.textScale(Settings.FILE_LIST_TEXT_SCALE.valueCompat) * 100).roundToInt()
        draftFont = FileTextFont.fromKey(savedInstanceState?.getString(STATE_FONT)
            ?: Settings.FILE_LIST_FONT.valueCompat)
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(8))
        }
        fun label(res: Int, size: Float) = TextView(context).apply {
            setText(res)
            textSize = size
            applyPinchyFont()
        }
        content.addView(label(R.string.file_text_scale_font_label, 14f))
        val fonts = FileTextFont.values()
        val spinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item,
                fonts.map { context.getString(it.labelRes) }).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            setSelection(fonts.indexOf(draftFont).coerceAtLeast(0))
        }
        content.addView(spinner, LinearLayout.LayoutParams(-1, -2))
        val hint = label(R.string.file_text_scale_hint, 14f).apply {
            setPadding(0, dp(12), 0, dp(4))
        }
        content.addView(hint)
        val demo = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(140)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            isClickable = true
        }
        val name = label(R.string.file_text_scale_sample_name, 16f)
        val detail = label(R.string.file_text_scale_sample_detail, 12f).apply {
            setPadding(0, 0, 0, dp(10))
        }
        val gallery = label(R.string.file_text_scale_sample_gallery, 12f)
        val samples = listOf(name, detail, gallery)
        val baseSizes = samples.map { it.textSize }
        val baseStyles = samples.map { it.typeface?.style ?: android.graphics.Typeface.NORMAL }
        samples.forEach { demo.addView(it, LinearLayout.LayoutParams(-1, -2)) }
        content.addView(demo, LinearLayout.LayoutParams(-1, -2))
        val percent = TextView(context).apply { gravity = Gravity.CENTER; applyPinchyFont() }
        content.addView(percent, LinearLayout.LayoutParams(-1, -2))
        val slider = SeekBar(context).apply {
            max = FileGallerySizing.MAX_TEXT_PERCENT - FileGallerySizing.MIN_TEXT_PERCENT
            contentDescription = getString(R.string.settings_file_list_text_scale_title)
        }
        content.addView(slider, LinearLayout.LayoutParams(-1, -2))
        fun updateDemo(size: Float) {
            draftPercent = (FileGallerySizing.clampTextScale(size) * 100f).roundToInt()
            val scale = draftPercent / 100f
            samples.forEachIndexed { i, sample ->
                sample.typeface = draftFont.typeface(context, baseStyles[i])
                sample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, baseSizes[i] * scale)
            }
            percent.text = getString(R.string.file_text_scale_percent, draftPercent)
            slider.progress = draftPercent - FileGallerySizing.MIN_TEXT_PERCENT
        }
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                draftFont = fonts[position]
                updateDemo(draftPercent / 100f)
            }
        }
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) updateDemo((progress + FileGallerySizing.MIN_TEXT_PERCENT) / 100f)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
        val detector = PinchZoomDetector(context, { draftPercent / 100f }, ::updateDemo,
            FileGallerySizing::clampTextScale, ::updateDemo)
        demo.setOnTouchListener { view, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                view.parent.requestDisallowInterceptTouchEvent(true)
            }
            detector.onTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                view.parent.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP) view.performClick()
            }
            true
        }
        updateDemo(draftPercent / 100f)
        val scroll = ScrollView(context).apply { addView(content, ViewGroup.LayoutParams(-1, -2)) }
        return builder.setTitle(R.string.settings_file_list_text_scale_title)
            .setView(scroll)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                Settings.FILE_LIST_TEXT_SCALE.putValue(draftPercent.toString())
                Settings.FILE_LIST_FONT.putValue(draftFont.key)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.reset, null)
            .create().apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { updateDemo(1f) }
                }
            }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SCALE, draftPercent)
        outState.putString(STATE_FONT, draftFont.key)
    }

    companion object {
        const val TAG = "pinchy-file-text-scale"
        private const val STATE_SCALE = "scale"
        private const val STATE_FONT = "font"
    }
}
