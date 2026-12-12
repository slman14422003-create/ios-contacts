package com.iosphone.app.data

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal

/** A phone number. [type] is the Android Phone.TYPE_* value; [custom] is the user's own label when type is TYPE_CUSTOM. */
data class ContactPhone(
    val number: String,
    val label: String,
    val type: Int = Phone.TYPE_MOBILE,
    val custom: String = "",
)

data class ContactEmail(
    val address: String,
    val label: String,
    val type: Int = Email.TYPE_HOME,
    val custom: String = "",
)

data class ContactAddress(
    val text: String,
    val label: String,
    val type: Int = StructuredPostal.TYPE_HOME,
    val custom: String = "",
)

/** Birthday, anniversary or another date. [date] is stored the way the provider stores it (yyyy-MM-dd or --MM-dd). */
data class ContactEvent(
    val date: String,
    val label: String,
    val type: Int = Event.TYPE_BIRTHDAY,
    val custom: String = "",
)

data class ContactIm(
    val value: String,
    val label: String,
    val protocol: Int = Im.PROTOCOL_CUSTOM,
    val customProtocol: String = "",
)

data class Contact(
    val id: Long,
    val lookupKey: String?,
    val name: String,
    val given: String,
    val family: String,
    val company: String,
    val starred: Boolean,
    val thumbUri: String?,
    val photoUri: String?,
    val phones: List<ContactPhone>,
    val emails: List<ContactEmail>,
    val note: String,
    val nickname: String = "",
    val prefix: String = "",
    val middle: String = "",
    val suffix: String = "",
    val jobTitle: String = "",
    val addresses: List<ContactAddress> = emptyList(),
    val events: List<ContactEvent> = emptyList(),
    val websites: List<String> = emptyList(),
    val ims: List<ContactIm> = emptyList(),
    val groupIds: Set<Long> = emptySet(),
    val sources: Set<String> = emptySet(),
    val ringtone: String? = null,
)

/** A contact group (label). [accountName]/[accountType] tell which account owns it; [count] is the number of members. */
data class ContactGroup(
    val id: Long,
    val title: String,
    val accountName: String?,
    val accountType: String?,
    val count: Int,
    val readOnly: Boolean,
)

/** An account that owns contacts. [key] is "type|name" ("|" for the device-only account). */
data class ContactSource(
    val key: String,
    val name: String,
    val type: String,
    val count: Int,
) {
    val isDevice: Boolean get() = name.isEmpty() && type.isEmpty()
}

object SourceKeys {
    fun of(accountName: String?, accountType: String?): String = (accountType.orEmpty()) + "|" + (accountName.orEmpty())

    fun split(key: String): Pair<String, String> {
        val i = key.indexOf('|')
        return if (i < 0) "" to key else key.substring(i + 1) to key.substring(0, i)
    }
}
