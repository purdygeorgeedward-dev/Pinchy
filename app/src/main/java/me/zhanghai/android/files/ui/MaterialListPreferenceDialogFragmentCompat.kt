/*
 * Copyright (c) 2022 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */
package me.zhanghai.android.files.ui

import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.FolderStyle
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.app.AlertDialog
import androidx.preference.ListPreference
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.util.ParcelableState
import me.zhanghai.android.files.util.getState
import me.zhanghai.android.files.util.putState

class MaterialListPreferenceDialogFragmentCompat : MaterialPreferenceDialogFragmentCompat() {
    override val preference: ListPreference
        get() = super.preference as ListPreference

    private lateinit var entries: Array<CharSequence>
    private lateinit var entryValues: Array<CharSequence>

    private var checkedEntryIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            val preference = preference
            entries = preference.entries
            entryValues = preference.entryValues
            checkedEntryIndex = preference.findIndexOfValue(preference.value)
        } else {
            val state = savedInstanceState.getState<State>()
            entries = state.entries
            entryValues = state.entryValues
            checkedEntryIndex = state.checkedEntryIndex
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putState(State(entries, entryValues, checkedEntryIndex))
    }

    override fun onPrepareDialogBuilder(builder: AlertDialog.Builder) {
        super.onPrepareDialogBuilder(builder)

        val choose = DialogInterface.OnClickListener { dialog, which ->
            checkedEntryIndex = which
            onClick(dialog, DialogInterface.BUTTON_POSITIVE)
            dialog.dismiss()
        }
        if (preference.key == getString(R.string.pref_key_folder_style)) {
            val context = requireContext()
            val adapter = object : ArrayAdapter<CharSequence>(
                context, android.R.layout.select_dialog_singlechoice, entries
            ) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val row = super.getView(position, convertView, parent) as TextView
                    val style = FolderStyle.entries.getOrNull(entryValues[position].toString().toIntOrNull() ?: -1)
                    val icon = style?.let { AppCompatResources.getDrawable(context, it.iconRes) }
                    row.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
                    row.compoundDrawablePadding = (12 * context.resources.displayMetrics.density).toInt()
                    return row
                }
            }
            builder.setSingleChoiceItems(adapter, checkedEntryIndex, choose)
        } else {
            builder.setSingleChoiceItems(entries, checkedEntryIndex, choose)
        }
        builder.setPositiveButton(null, null)
    }

    override fun onDialogClosed(positiveResult: Boolean) {
        if (positiveResult && checkedEntryIndex >= 0) {
            val value = entryValues[checkedEntryIndex].toString()
            val preference = preference
            if (preference.callChangeListener(value)) {
                preference.value = value
            }
        }
    }

    @Parcelize
    private class State(
        val entries: Array<CharSequence>,
        val entryValues: Array<CharSequence>,
        val checkedEntryIndex: Int
    ) : ParcelableState
}
