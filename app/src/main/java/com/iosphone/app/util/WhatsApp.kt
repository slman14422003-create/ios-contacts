package com.iosphone.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale

/** Opens a WhatsApp chat (WhatsApp or WhatsApp Business) for a phone number. */
object WhatsApp {
    private val packages = listOf("com.whatsapp", "com.whatsapp.w4b")

    private fun countryIso(context: Context): String {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val iso = tm?.simCountryIso?.takeIf { it.isNotEmpty() }
            ?: tm?.networkCountryIso?.takeIf { it.isNotEmpty() }
            ?: Locale.getDefault().country
        return iso.uppercase(Locale.ROOT)
    }

    /** Digits only, with the country code (WhatsApp rejects local numbers that start with 0). */
    fun international(context: Context, number: String): String {
        val e164 = runCatching { PhoneNumberUtils.formatNumberToE164(number, countryIso(context)) }.getOrNull()
        return (e164 ?: number).filter { it.isDigit() }
    }

    fun installed(context: Context): Boolean = packages.any {
        runCatching { context.packageManager.getPackageInfo(it, 0) }.isSuccess
    }

    fun open(context: Context, number: String): Boolean {
        val digits = international(context, number)
        if (digits.isEmpty()) return false
        val uri = Uri.parse("https://wa.me/$digits")
        for (pkg in packages) {
            if (runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isFailure) continue
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            }
        }
        // Not installed: the link opens in the browser, which offers to install WhatsApp.
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }
}
