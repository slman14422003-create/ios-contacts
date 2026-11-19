package com.iosphone.app.telecom

import android.content.Context
import android.content.Intent

/**
 * Hand-off to the companion iOS Phone app for what only a dialer can do: the call recordings of a contact,
 * and the call history / block screen of a number. Both controls are hidden when the Phone app is missing.
 */
object PhoneLink {
    const val PACKAGE = "com.iosphone.app"
    private const val ACTION_RECORDINGS = "com.iosphone.app.action.RECORDINGS"
    private const val ACTION_CALL_INFO = "com.iosphone.app.action.CALL_INFO"

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    }.getOrDefault(false)

    private fun launch(context: Context, intent: Intent, hero: com.iosuite.core.Hero? = null) {
        intent.setPackage(PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(Transitions.EXTRA_RETURN, true)
        Transitions.startHero(context, intent, hero)
    }

    fun openRecordings(context: Context, contactId: Long) {
        launch(context, Intent(ACTION_RECORDINGS).putExtra("contact_id", contactId))
    }

    fun openCallInfo(context: Context, number: String, hero: com.iosuite.core.Hero? = null) {
        launch(context, Intent(ACTION_CALL_INFO).putExtra("number", number), hero)
    }
}
