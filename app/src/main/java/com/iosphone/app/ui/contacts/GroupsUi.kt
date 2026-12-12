package com.iosphone.app.ui.contacts

import android.app.AlertDialog
import android.content.Context
import android.widget.EditText
import com.iosphone.app.R
import com.iosphone.app.data.ContactGroup

/** Asks for a text (group name) with a plain system dialog. */
fun askText(context: Context, title: String, initial: String, onDone: (String) -> Unit) {
    val input = EditText(context).apply {
        setText(initial)
        setSelection(initial.length)
        setSingleLine(true)
    }
    AlertDialog.Builder(context)
        .setTitle(title)
        .setView(input)
        .setPositiveButton(android.R.string.ok) { _, _ ->
            val text = input.text.toString().trim()
            if (text.isNotEmpty()) onDone(text)
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}

/** A list of groups to choose from, with a last entry that creates a new group. */
fun pickGroup(
    context: Context,
    groups: List<ContactGroup>,
    onPick: (ContactGroup) -> Unit,
    onCreate: (String) -> Unit,
) {
    val editable = groups.filter { !it.readOnly }
    val items = editable.map { it.title } + context.getString(R.string.new_group)
    AlertDialog.Builder(context)
        .setTitle(R.string.choose_group)
        .setItems(items.toTypedArray()) { _, which ->
            if (which < editable.size) {
                onPick(editable[which])
            } else {
                askText(context, context.getString(R.string.new_group), "", onCreate)
            }
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}
