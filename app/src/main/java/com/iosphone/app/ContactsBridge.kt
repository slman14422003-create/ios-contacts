package com.iosphone.app

import android.content.Context
import com.iosuite.core.ContactCache
import com.iosuite.core.SuiteBridge

object ContactsBridge : SuiteBridge.Handler {
    override fun onContactsChanged(context: Context) {
        ContactCache.get(context).syncNow()
    }
}
