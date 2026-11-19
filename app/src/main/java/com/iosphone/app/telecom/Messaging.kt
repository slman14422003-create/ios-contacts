package com.iosphone.app.telecom

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Hand-off to the companion iOS Messages app. When it is installed the conversation is opened in it directly
 * (even if another SMS app is the default); otherwise the normal system SMS chooser is used.
 */
object Messaging {
    const val PACKAGE = "app.ios.messages"

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun open(context: Context, number: String, body: String? = null, hero: com.iosuite.core.Hero? = null) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!body.isNullOrEmpty()) intent.putExtra("sms_body", body)
        val isInstalled = installed(context)
        if (isInstalled) intent.setPackage(PACKAGE)
        intent.putExtra(Transitions.EXTRA_RETURN, true)
        // Messages installed: shared-element hop (photo + name). Otherwise the regular push to the system SMS app.
        val ok = if (isInstalled) Transitions.startHero(context, intent, hero) else Transitions.start(context, intent)
        if (!ok && intent.`package` != null) {
            intent.setPackage(null)
            Transitions.start(context, intent)
        }
    }
}
