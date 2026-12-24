package com.iosphone.app

import java.io.File
import java.io.InputStream
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.util.Base64
import com.iosphone.app.data.AppSettings
import com.iosphone.app.data.Contact
import com.iosphone.app.data.ContactAddress
import com.iosphone.app.data.ContactEmail
import com.iosphone.app.data.ContactEvent
import com.iosphone.app.data.ContactPhone
import com.iosphone.app.data.ContactPhotos
import com.iosphone.app.data.ContactSource
import com.iosphone.app.data.ContactsRepository
import com.iosphone.app.data.ContactsWriter
import com.iosphone.app.data.PhoneLabels
import java.io.ByteArrayOutputStream
import java.io.Writer
import java.nio.charset.Charset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What another app (or the system) asked the Contacts app to do. */
sealed interface ContactsRequest {
    data class Open(val uri: Uri) : ContactsRequest
    data class Edit(val uri: Uri) : ContactsRequest
    data class New(
        val name: String?,
        val number: String?,
        val email: String?,
        val company: String?,
        val note: String?,
        val jobTitle: String? = null,
        val address: String? = null,
    ) : ContactsRequest
    data class InsertOrEdit(
        val name: String?,
        val number: String?,
        val email: String?,
        val company: String?,
        val note: String?,
        val jobTitle: String? = null,
        val address: String? = null,
    ) : ContactsRequest
    data class ImportVcard(val uri: Uri) : ContactsRequest
}

/** The app was opened to pick something (ACTION_PICK / ACTION_GET_CONTENT). */
enum class PickKind { Contact, Phone, Email }

object ContactIntents {
    private const val ActionShowOrCreate = "com.android.contacts.action.SHOW_OR_CREATE_CONTACT"
    private const val ActionQuickContact = "android.provider.action.QUICK_CONTACT"
    private const val ActionQuickContactLegacy = "com.android.contacts.action.QUICK_CONTACT"

    fun parse(intent: Intent?): ContactsRequest? {
        intent ?: return null
        val data = intent.data
        val type = intent.type
        fun extra(key: String): String? = intent.getStringExtra(key)?.takeIf { it.isNotBlank() }
        // tel: / mailto: data (SHOW_OR_CREATE_CONTACT, INSERT_OR_EDIT from the dialer or a mail app).
        val dataNumber = data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.takeIf { it.isNotBlank() }
        val dataEmail = data?.takeIf { it.scheme == "mailto" }?.schemeSpecificPart?.substringBefore('?')?.takeIf { it.isNotBlank() }
        return when (intent.action) {
            Intent.ACTION_VIEW -> when {
                data != null && isVcard(type, data) -> ContactsRequest.ImportVcard(data)
                data != null && data.authority == ContactsContract.AUTHORITY && data.pathSegments.size >= 2 ->
                    ContactsRequest.Open(data)
                else -> null
            }
            ActionQuickContact, ActionQuickContactLegacy ->
                data?.takeIf { it.authority == ContactsContract.AUTHORITY }?.let { ContactsRequest.Open(it) }
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (stream != null && isVcard(type, stream)) ContactsRequest.ImportVcard(stream) else null
            }
            Intent.ACTION_EDIT -> data?.let { ContactsRequest.Edit(it) }
            Intent.ACTION_INSERT -> ContactsRequest.New(
                extra(ContactsContract.Intents.Insert.NAME),
                extra(ContactsContract.Intents.Insert.PHONE) ?: dataNumber,
                extra(ContactsContract.Intents.Insert.EMAIL) ?: dataEmail,
                extra(ContactsContract.Intents.Insert.COMPANY),
                extra(ContactsContract.Intents.Insert.NOTES),
                extra(ContactsContract.Intents.Insert.JOB_TITLE),
                extra(ContactsContract.Intents.Insert.POSTAL),
            )
            Intent.ACTION_INSERT_OR_EDIT, ActionShowOrCreate -> ContactsRequest.InsertOrEdit(
                extra(ContactsContract.Intents.Insert.NAME),
                extra(ContactsContract.Intents.Insert.PHONE) ?: dataNumber,
                extra(ContactsContract.Intents.Insert.EMAIL) ?: dataEmail,
                extra(ContactsContract.Intents.Insert.COMPANY),
                extra(ContactsContract.Intents.Insert.NOTES),
                extra(ContactsContract.Intents.Insert.JOB_TITLE),
                extra(ContactsContract.Intents.Insert.POSTAL),
            )
            else -> null
        }
    }

    fun quickId(uri: Uri): Long? {
        if (uri.authority != ContactsContract.AUTHORITY) return null
        val segs = uri.pathSegments
        if (segs.firstOrNull() != "contacts") return null
        return if (segs.getOrNull(1) == "lookup") {
            if (segs.size >= 4) segs[3].toLongOrNull() else null
        } else {
            segs.getOrNull(1)?.toLongOrNull()
        }
    }

    fun pickKind(intent: Intent?): PickKind? {
        intent ?: return null
        if (intent.action != Intent.ACTION_PICK && intent.action != Intent.ACTION_GET_CONTENT) return null
        val data = intent.data?.toString().orEmpty()
        return when {
            intent.type == Phone.CONTENT_TYPE || intent.type == Phone.CONTENT_ITEM_TYPE -> PickKind.Phone
            intent.type == Email.CONTENT_TYPE || intent.type == Email.CONTENT_ITEM_TYPE -> PickKind.Email
            data.startsWith(Phone.CONTENT_URI.toString()) -> PickKind.Phone
            data.startsWith(Email.CONTENT_URI.toString()) -> PickKind.Email
            else -> PickKind.Contact
        }
    }

    private fun isVcard(type: String?, uri: Uri?): Boolean {
        val t = type?.lowercase().orEmpty()
        if (t.contains("vcard") || t == "text/directory") return true
        val path = uri?.path?.lowercase().orEmpty()
        return path.endsWith(".vcf") || path.contains("as_vcard")
    }

    /** Turns a contacts / lookup / data / raw_contacts URI into a contact id. */
    suspend fun resolveContactId(context: Context, uri: Uri): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val segs = uri.pathSegments
            when (segs.firstOrNull()) {
                "contacts" -> if (segs.getOrNull(1) == "lookup") {
                    ContactsContract.Contacts.lookupContact(context.contentResolver, uri)?.lastPathSegment?.toLongOrNull()
                } else {
                    segs.getOrNull(1)?.toLongOrNull()
                }
                "data" -> queryId(context, uri, ContactsContract.Data.CONTACT_ID)
                "raw_contacts" -> queryId(context, uri, ContactsContract.RawContacts.CONTACT_ID)
                else -> null
            }
        }.getOrNull()
    }

    private fun queryId(context: Context, uri: Uri, column: String): Long? =
        context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    /** Imports every card of a .vcf file into [account] (null = this device). Returns how many contacts were saved. */
    suspend fun importVcard(context: Context, uri: Uri, account: ContactSource? = null): Int = withContext(Dispatchers.IO) {
        if (isPrivateFile(context, uri)) return@withContext 0
        val drafts = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it) }
            bytes?.let { b -> VCards.parse(String(b, Charsets.UTF_8)).map { it.toDraft() } }
        }.getOrElse { if (it is Exception || it is OutOfMemoryError) null else throw it }
            ?: return@withContext 0
        val target = account ?: ContactsRepository.sources(context).firstOrNull { it.key == AppSettings.defaultSource }
        ContactsWriter.saveMany(context, drafts, target)
    }

    private fun isPrivateFile(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        return runCatching {
            val path = File(uri.path.orEmpty()).canonicalPath
            val own = File(context.applicationInfo.dataDir).canonicalPath
            path.startsWith(own + File.separator) || path.startsWith("/proc/")
        }.getOrDefault(true)
    }

    private fun readLimited(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > VCARD_LIMIT) return null
            out.write(buffer, 0, n)
        }
    }

    private const val VCARD_LIMIT = 32 * 1024 * 1024
}

class VCard {
    var prefix = ""
    var given = ""
    var middle = ""
    var family = ""
    var suffix = ""
    var formatted = ""
    var nickname = ""
    var company = ""
    var title = ""
    var note = ""
    var photoBase64: String? = null
    val phones = ArrayList<ContactPhone>()
    val emails = ArrayList<ContactEmail>()
    val addresses = ArrayList<ContactAddress>()
    val events = ArrayList<ContactEvent>()
    val websites = ArrayList<String>()

    fun isEmpty(): Boolean =
        given.isBlank() && family.isBlank() && formatted.isBlank() && company.isBlank() && phones.isEmpty() && emails.isEmpty()

    fun toDraft(): ContactsWriter.Draft {
        val photo = photoBase64?.let { b64 ->
            runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()?.let { ContactPhotos.shrink(it, 512, 82) }
        }
        return ContactsWriter.Draft(
            prefix = prefix,
            given = given,
            middle = middle,
            family = family,
            suffix = suffix,
            nickname = nickname,
            company = company,
            jobTitle = title,
            phones = phones,
            emails = emails,
            addresses = addresses,
            events = events,
            websites = websites,
            note = note,
            photo = photo,
        )
    }
}

/** vCard 2.1 / 3.0 / 4.0 reader and 3.0 writer: names, nickname, organisation, phones, emails, addresses, dates, urls, note, photo. */
object VCards {
    fun parse(rawText: String): List<VCard> {
        val text = rawText.removePrefix("\uFEFF")
        val result = ArrayList<VCard>()
        var card: VCard? = null
        for (line in unfold(text)) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val head = line.substring(0, colon)
            val raw = line.substring(colon + 1)
            val parts = head.split(';')
            val name = parts[0].substringAfterLast('.').trim().uppercase()
            val params = parts.drop(1).map { it.trim().uppercase() }
            if (name == "BEGIN" && raw.trim().equals("VCARD", ignoreCase = true)) {
                card = VCard()
                continue
            }
            if (name == "END" && raw.trim().equals("VCARD", ignoreCase = true)) {
                card?.let { c ->
                    if (c.given.isBlank() && c.family.isBlank()) c.given = c.formatted
                    if (!c.isEmpty()) result.add(c)
                }
                card = null
                continue
            }
            val c = card ?: continue
            val charset = params.firstOrNull { it.startsWith("CHARSET=") }
                ?.substringAfter('=')
                ?.let { runCatching { Charset.forName(it) }.getOrNull() }
                ?: Charsets.UTF_8
            val qp = params.any { it.contains("QUOTED-PRINTABLE") }
            val value = if (qp) decodeQp(raw, charset) else raw
            val typeText = params.joinToString(",")
            when (name) {
                "FN" -> c.formatted = unescape(value).trim()
                "N" -> {
                    val f = splitUnescaped(value, ';')
                    c.family = f.getOrElse(0) { "" }.trim()
                    c.given = f.getOrElse(1) { "" }.trim()
                    c.middle = f.getOrElse(2) { "" }.trim()
                    c.prefix = f.getOrElse(3) { "" }.trim()
                    c.suffix = f.getOrElse(4) { "" }.trim()
                }
                "NICKNAME" -> c.nickname = splitUnescaped(value, ',').firstOrNull().orEmpty().trim()
                "TEL" -> {
                    val number = unescape(value).trim().removePrefix("tel:").trim()
                    if (number.isNotEmpty()) c.phones.add(ContactPhone(number, "", PhoneLabels.typeOfVcard(typeText), ""))
                }
                "EMAIL" -> unescape(value).trim().takeIf { it.isNotEmpty() }?.let {
                    c.emails.add(ContactEmail(it, "", emailTypeOf(typeText), ""))
                }
                "ADR" -> {
                    val f = splitUnescaped(value, ';')
                    // pobox;extended;street;city;region;postcode;country
                    val text2 = listOf(2, 1, 0, 3, 4, 5, 6).mapNotNull { f.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                        .joinToString(", ")
                    if (text2.isNotEmpty()) c.addresses.add(ContactAddress(text2, "", addressTypeOf(typeText), ""))
                }
                "ORG" -> c.company = splitUnescaped(value, ';').firstOrNull().orEmpty().trim()
                "TITLE" -> c.title = unescape(value).trim()
                "URL" -> unescape(value).trim().takeIf { it.isNotEmpty() }?.let { c.websites.add(it) }
                "BDAY" -> dateOf(value)?.let { c.events.add(ContactEvent(it, "", Event.TYPE_BIRTHDAY, "")) }
                "ANNIVERSARY", "X-ANNIVERSARY" -> dateOf(value)?.let { c.events.add(ContactEvent(it, "", Event.TYPE_ANNIVERSARY, "")) }
                "NOTE" -> c.note = unescape(value).trim()
                "PHOTO" -> {
                    val b64 = params.any { it.contains("BASE64") || it == "ENCODING=B" || it == "B" } || value.startsWith("data:")
                    if (b64 && c.photoBase64 == null) {
                        c.photoBase64 = value.substringAfter("base64,", value).trim()
                    }
                }
            }
        }
        return result
    }

    /** vCard dates come as 19900131, 1990-01-31 or --0131 (no year); the provider wants yyyy-MM-dd or --MM-dd. */
    private fun dateOf(v: String): String? {
        val s = v.trim().substringBefore('T')
        return when {
            Regex("""\d{4}-\d{2}-\d{2}""").matches(s) -> s
            Regex("""\d{8}""").matches(s) -> s.substring(0, 4) + "-" + s.substring(4, 6) + "-" + s.substring(6, 8)
            Regex("""--\d{2}-?\d{2}""").matches(s) -> {
                val d = s.removePrefix("--").replace("-", "")
                "--" + d.substring(0, 2) + "-" + d.substring(2, 4)
            }
            else -> null
        }
    }

    private fun emailTypeOf(params: String): Int = when {
        params.contains("WORK") -> Email.TYPE_WORK
        params.contains("HOME") -> Email.TYPE_HOME
        params.contains("CELL") || params.contains("MOBILE") -> Email.TYPE_MOBILE
        params.contains("OTHER") -> Email.TYPE_OTHER
        else -> Email.TYPE_HOME
    }

    private fun addressTypeOf(params: String): Int = when {
        params.contains("WORK") -> StructuredPostal.TYPE_WORK
        params.contains("HOME") -> StructuredPostal.TYPE_HOME
        else -> StructuredPostal.TYPE_OTHER
    }

    /**
     * Writes contacts as vCard 3.0. [photoOf] supplies a small JPEG for a contact (null = none); it is called one
     * contact at a time and the result is written straight out, so a big address book never sits in memory.
     */
    fun writeTo(out: Writer, contacts: List<Contact>, photoOf: ((Contact) -> ByteArray?)? = null) {
        for (c in contacts) {
            val given = c.given.ifEmpty { if (c.family.isEmpty()) c.name else "" }
            out.append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
            out.append("N:").append(escape(c.family)).append(';').append(escape(given)).append(';')
                .append(escape(c.middle)).append(';').append(escape(c.prefix)).append(';').append(escape(c.suffix)).append("\r\n")
            out.append("FN:").append(escape(c.name)).append("\r\n")
            if (c.nickname.isNotBlank()) out.append("NICKNAME:").append(escape(c.nickname)).append("\r\n")
            if (c.company.isNotBlank()) out.append("ORG:").append(escape(c.company)).append("\r\n")
            if (c.jobTitle.isNotBlank()) out.append("TITLE:").append(escape(c.jobTitle)).append("\r\n")
            for (p in c.phones) {
                out.append("TEL;TYPE=").append(PhoneLabels.vcardType(p.type)).append(':').append(p.number.trim()).append("\r\n")
            }
            for (e in c.emails) {
                out.append("EMAIL;TYPE=INTERNET,").append(emailTypeName(e.type)).append(':').append(e.address.trim()).append("\r\n")
            }
            for (a in c.addresses) {
                out.append("ADR;TYPE=").append(addressTypeName(a.type)).append(":;;").append(escape(a.text)).append(";;;;\r\n")
            }
            for (w in c.websites) out.append("URL:").append(escape(w)).append("\r\n")
            for (ev in c.events) {
                when (ev.type) {
                    Event.TYPE_BIRTHDAY -> out.append("BDAY:").append(ev.date).append("\r\n")
                    Event.TYPE_ANNIVERSARY -> out.append("X-ANNIVERSARY:").append(ev.date).append("\r\n")
                }
            }
            if (c.note.isNotBlank()) out.append("NOTE:").append(escape(c.note)).append("\r\n")
            val photo = photoOf?.invoke(c)
            if (photo != null && photo.isNotEmpty()) {
                val b64 = Base64.encodeToString(photo, Base64.NO_WRAP)
                out.append(fold("PHOTO;ENCODING=b;TYPE=JPEG:$b64")).append("\r\n")
            }
            out.append("END:VCARD\r\n")
        }
    }

    fun write(contacts: List<Contact>): String {
        val sw = java.io.StringWriter()
        writeTo(sw, contacts, null)
        return sw.toString()
    }

    private fun emailTypeName(type: Int) = when (type) {
        Email.TYPE_WORK -> "WORK"
        Email.TYPE_MOBILE -> "CELL"
        Email.TYPE_OTHER -> "OTHER"
        else -> "HOME"
    }

    private fun addressTypeName(type: Int) = when (type) {
        StructuredPostal.TYPE_WORK -> "WORK"
        StructuredPostal.TYPE_OTHER -> "OTHER"
        else -> "HOME"
    }

    /** Lines longer than 75 characters continue on the next line after one space (RFC 2425). */
    private fun fold(line: String): String {
        if (line.length <= 75) return line
        val sb = StringBuilder()
        sb.append(line, 0, 75)
        var i = 75
        while (i < line.length) {
            sb.append("\r\n ")
            val end = minOf(i + 74, line.length)
            sb.append(line, i, end)
            i = end
        }
        return sb.toString()
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\r\n", "\\n").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    /** Splits on [sep] where it is not escaped with a backslash, and unescapes every part. */
    private fun splitUnescaped(s: String, sep: Char): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                ch == '\\' && i + 1 < s.length -> {
                    val next = s[i + 1]
                    cur.append(if (next == 'n' || next == 'N') '\n' else next)
                    i += 2
                }
                ch == sep -> {
                    out.add(cur.toString())
                    cur.setLength(0)
                    i++
                }
                else -> {
                    cur.append(ch)
                    i++
                }
            }
        }
        out.add(cur.toString())
        return out
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                val next = s[i + 1]
                sb.append(if (next == 'n' || next == 'N') '\n' else next)
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun unfold(text: String): List<String> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = ArrayList<String>()
        var i = 0
        while (i < lines.size) {
            var cur = lines[i]
            i++
            while (i < lines.size) {
                val next = lines[i]
                val softBreak = cur.uppercase().contains("QUOTED-PRINTABLE") && cur.endsWith("=")
                if (softBreak) {
                    cur = cur.dropLast(1) + next
                    i++
                } else if (next.startsWith(" ") || next.startsWith("\t")) {
                    cur += next.substring(1)
                    i++
                } else {
                    break
                }
            }
            if (cur.isNotEmpty()) out.add(cur)
        }
        return out
    }

    private fun decodeQp(s: String, charset: Charset): String {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            val hex = if (ch == '=' && i + 3 <= s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (hex != null) {
                out.write(hex)
                i += 3
            } else {
                out.write(ch.toString().toByteArray(charset))
                i++
            }
        }
        return String(out.toByteArray(), charset)
    }
}
