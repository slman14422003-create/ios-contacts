package com.iosphone.app

import android.app.Application
import android.content.Context
import com.iosphone.app.data.AppSettings
import com.iosphone.app.util.LocaleHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ContactsApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        com.iosuite.core.SuiteNotif.ensureGroup(this)
        com.iosuite.core.SuiteBridge.handler = ContactsBridge
        // One contacts observer per process (inside the cache); the list data hears about changes through it.
        com.iosuite.core.ContactCache.get(this).addListener { com.iosphone.app.data.AppData.shared.onCacheDelta(it) }
        com.iosuite.core.ContactCache.get(this).watch()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val log = File(filesDir, "crash.log")
                if (log.exists() && log.length() > 256 * 1024) log.delete()
                log.appendText("$stamp ${thread.name}\n${error.stackTraceToString()}\n\n")
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
