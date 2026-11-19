package com.iosphone.app.data

data class ContactPhone(val number: String, val label: String)

data class ContactEmail(val address: String, val label: String)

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
)
