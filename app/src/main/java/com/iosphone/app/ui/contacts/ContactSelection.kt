package com.iosphone.app.ui.contacts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Edit mode state: whether selection is on and which contact ids are ticked. */
class ContactSelection {
    var active by mutableStateOf(false)
        private set
    var ids by mutableStateOf<Set<Long>>(emptySet())
        private set

    fun start(id: Long? = null) {
        active = true
        ids = if (id != null) setOf(id) else emptySet()
    }

    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun replace(all: Collection<Long>) {
        ids = all.toSet()
    }

    fun stop() {
        active = false
        ids = emptySet()
    }
}
