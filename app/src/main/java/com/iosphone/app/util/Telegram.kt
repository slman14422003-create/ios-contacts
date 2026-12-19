package com.iosphone.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens a Telegram chat for a phone number (only when Telegram is installed). */
object Telegram {
    private val packages = listOf("org.telegram.messenger", "org.telegram.messenger.web")

    fun installed(context: Context): Boolean = packages.any {
        runCatching { context.packageManager.getPackageInfo(it, 0) }.isSuccess
    }

    fun open(context: Context, number: String): Boolean {
        val digits = WhatsApp.international(context, number)
        if (digits.isEmpty()) return false
        val uri = Uri.parse("tg://resolve?phone=$digits")
        for (pkg in packages) {
            if (runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isFailure) continue
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            }
        }
        return false
    }
}
