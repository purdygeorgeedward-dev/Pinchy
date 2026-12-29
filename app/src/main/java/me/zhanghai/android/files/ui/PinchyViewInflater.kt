/*
 * Pinchy.
 */

package me.zhanghai.android.files.ui

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.widget.TextView
import androidx.annotation.Keep
import androidx.appcompat.widget.AppCompatAutoCompleteTextView
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatCheckedTextView
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.theme.MaterialComponentsViewInflater
import me.zhanghai.android.files.R

/** Puts the rounded font on a text view, keeping its bold or italic. */
fun TextView.applyPinchyFont() {
    val font = ResourcesCompat.getFont(context, R.font.pinchy_rounded) ?: return
    typeface = Typeface.create(font, typeface?.style ?: Typeface.NORMAL)
}

/**
 * Gives every text view made from a layout the rounded font. Named in the theme as
 * viewInflaterClass, so it is created by name.
 */
@Keep
class PinchyViewInflater : MaterialComponentsViewInflater() {
    override fun createTextView(context: Context, attrs: AttributeSet): AppCompatTextView =
        super.createTextView(context, attrs).apply { applyPinchyFont() }

    override fun createButton(context: Context, attrs: AttributeSet): AppCompatButton =
        super.createButton(context, attrs).apply { applyPinchyFont() }

    override fun createEditText(context: Context, attrs: AttributeSet): AppCompatEditText =
        super.createEditText(context, attrs).apply { applyPinchyFont() }

    override fun createCheckBox(context: Context, attrs: AttributeSet): AppCompatCheckBox =
        super.createCheckBox(context, attrs).apply { applyPinchyFont() }

    override fun createRadioButton(context: Context, attrs: AttributeSet): AppCompatRadioButton =
        super.createRadioButton(context, attrs).apply { applyPinchyFont() }

    override fun createCheckedTextView(
        context: Context,
        attrs: AttributeSet
    ): AppCompatCheckedTextView =
        super.createCheckedTextView(context, attrs).apply { applyPinchyFont() }

    override fun createAutoCompleteTextView(
        context: Context,
        attrs: AttributeSet? // Material declares this one nullable.
    ): AppCompatAutoCompleteTextView =
        super.createAutoCompleteTextView(context, attrs).apply { applyPinchyFont() }
}
