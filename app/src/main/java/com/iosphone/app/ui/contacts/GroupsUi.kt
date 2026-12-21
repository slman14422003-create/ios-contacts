package com.iosphone.app.ui.contacts

import android.content.Context
import com.iosphone.app.R
import com.iosphone.app.data.ContactGroup
import com.iosphone.app.ui.common.IosPrompt

fun askText(context: Context, title: String, initial: String, onDone: (String) -> Unit) {
    IosPrompt.current = IosPrompt.Text(title, initial, false, onDone)
}

fun pickGroup(
    context: Context,
    groups: List<ContactGroup>,
    onPick: (ContactGroup) -> Unit,
    onCreate: (String) -> Unit,
) {
    val editable = groups.filter { !it.readOnly }
    val items = editable.map { it.title } + context.getString(R.string.new_group)
    IosPrompt.current = IosPrompt.Choice(context.getString(R.string.choose_group), items) { which ->
        if (which < editable.size) {
            onPick(editable[which])
        } else {
            askText(context, context.getString(R.string.new_group), "", onCreate)
        }
    }
}
