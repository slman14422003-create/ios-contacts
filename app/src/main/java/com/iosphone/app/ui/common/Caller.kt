package com.iosphone.app.ui.common

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.iosphone.app.data.AppData
import com.iosphone.app.data.AppSettings
import com.iosuite.core.ContactPrefs
import com.iosphone.app.telecom.SimManager

const val VOICEMAIL = "voicemail"

private fun roamingNumber(context: Context, number: String, handle: PhoneAccountHandle?): String {
    if (!AppSettings.roamingAssist) return number
    if (number.length < 6 || number.startsWith("+") || number.startsWith("00") || number.any { it == '*' || it == '#' }) return number
    return runCatching {
        val base = context.getSystemService(TelephonyManager::class.java)
        val t = if (handle != null) base.createForPhoneAccountHandle(handle) ?: base else base
        if (!t.isNetworkRoaming) return@runCatching number
        val iso = t.simCountryIso.uppercase()
        if (iso.isEmpty()) number else PhoneNumberUtils.formatNumberToE164(number, iso) ?: number
    }.getOrDefault(number)
}

fun placeCall(context: Context, number: String, handle: PhoneAccountHandle? = null, video: Boolean = false) {
    val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    val uri = if (number == VOICEMAIL) {
        Uri.fromParts("voicemail", "", null)
    } else {
        Uri.fromParts("tel", roamingNumber(context, number, handle), null)
    }
    val extras = Bundle()
    if (handle != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
    if (video && number != VOICEMAIL) {
        extras.putInt(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, android.telecom.VideoProfile.STATE_BIDIRECTIONAL)
    }
    runCatching { tm.placeCall(uri, extras) }
}

fun resolveSim(context: Context, number: String, preferred: PhoneAccountHandle?): PhoneAccountHandle? {
    if (preferred != null) return preferred
    val sims = SimManager.list(context)
    if (sims.size < 2) return null
    AppData.shared.contactFor(number)?.let { c ->
        ContactPrefs.simOf(context, c.id)?.let { id -> SimManager.find(sims, id)?.let { return it.handle } }
    }
    SimManager.find(sims, AppSettings.defaultSim)?.let { return it.handle }
    val system = runCatching {
        context.getSystemService(Context.TELECOM_SERVICE).let { (it as TelecomManager).getDefaultOutgoingPhoneAccount("tel") }
    }.getOrNull()
    if (system != null && sims.any { it.handle == system }) return system
    return sims.first().handle
}

fun dispatchCall(context: Context, number: String, preferred: PhoneAccountHandle?, video: Boolean = false) {
    placeCall(context, number, resolveSim(context, number, preferred), video)
}

@Composable
fun rememberCaller(video: Boolean = false, simOverride: () -> PhoneAccountHandle? = { null }): (String) -> Unit {
    val context = LocalContext.current
    val override by rememberUpdatedState(simOverride)
    var pending by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val number = pending
        pending = null
        if (granted && number != null) dispatchCall(context, number, override(), video)
    }
    val start = remember(context, launcher) {
        { number: String ->
            if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                dispatchCall(context, number, override(), video)
            } else {
                pending = number
                launcher.launch(Manifest.permission.CALL_PHONE)
            }
        }
    }
    confirm?.let { number ->
        ConfirmSheet(
            title = androidx.compose.ui.res.stringResource(com.iosphone.app.R.string.call_confirm_title),
            message = com.iosphone.app.util.PhoneFormat.format(number),
            confirmLabel = androidx.compose.ui.res.stringResource(com.iosphone.app.R.string.call_action),
            cancelLabel = androidx.compose.ui.res.stringResource(com.iosphone.app.R.string.cancel),
            confirmColor = com.iosphone.app.ui.theme.Ios.colors.tint,
            onConfirm = {
                confirm = null
                start(number)
            },
            onDismiss = { confirm = null },
        )
    }
    return remember(start) {
        { number: String -> if (AppSettings.confirmCall) confirm = number else start(number) }
    }
}
