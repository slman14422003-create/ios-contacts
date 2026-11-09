package com.iosphone.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.iosphone.app.data.Contact
import com.iosphone.app.data.ContactsWriter
import com.iosphone.app.data.PhoneLabels
import java.io.ByteArrayOutputStream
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
    ) : ContactsRequest
    data class InsertOrEdit(
        val name: String?,
        val number: String?,
        val email: String?,
        val company: String?,
        val note: String?,
    ) : ContactsRequest
    data class ImportVcard(val uri: Uri) : ContactsRequest
}

/** The app was opened to pick something (ACTION_PICK / ACTION_GET_CONTENT). */
enum class PickKind { Contact, Phone, Email }

object ContactIntents {
    fun parse(intent: Intent?): ContactsRequest? {
        intent ?: return null
        val data = intent.data
        val type = intent.type
        fun extra(key: String): String? = intent.getStringExtra(key)?.takeIf { it.isNotBlank() }
        return when (intent.action) {
            Intent.ACTION_VIEW -> when {
                data != null && isVcard(type, data) -> ContactsRequest.ImportVcard(data)
                data != null && data.authority == ContactsContract.AUTHORITY && data.pathSegments.size >= 2 ->
                    ContactsRequest.Open(data)
                else -> null
            }
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (stream != null && isVcard(type, stream)) ContactsRequest.ImportVcard(stream) else null
            }
            Intent.ACTION_EDIT -> data?.let { ContactsRequest.Edit(it) }
            Intent.ACTION_INSERT -> ContactsRequest.New(
                extra(ContactsContract.Intents.Insert.NAME),
                extra(ContactsContract.Intents.Insert.PHONE),
                extra(ContactsContract.Intents.Insert.EMAIL),
                extra(ContactsContract.Intents.Insert.COMPANY),
                extra(ContactsContract.Intents.Insert.NOTES),
            )
            Intent.ACTION_INSERT_OR_EDIT -> ContactsRequest.InsertOrEdit(
                extra(ContactsContract.Intents.Insert.NAME),
                extra(ContactsContract.Intents.Insert.PHONE),
                extra(ContactsContract.Intents.Insert.EMAIL),
                extra(ContactsContract.Intents.Insert.COMPANY),
                extra(ContactsContract.Intents.Insert.NOTES),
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

    /** Imports every card of a .vcf file. Returns how many contacts were saved. */
    suspend fun importVcard(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            ?: return@withContext 0
        var count = 0
        for (card in VCards.parse(bytes.toString(Charsets.UTF_8))) {
            val ok = ContactsWriter.save(
                context,
                null,
                card.given,
                card.family,
                card.company,
                card.phones.map { it.first },
                card.emails,
                card.note,
                card.phones.map { it.second },
            )
            if (ok) count++
        }
        count
    }
}

class VCard {
    var given = ""
    var family = ""
    var formatted = ""
    var company = ""
    var note = ""
    val phones = ArrayList<Pair<String, String>>()
    val emails = ArrayList<String>()

    fun isEmpty(): Boolean = given.isBlank() && family.isBlank() && formatted.isBlank() && phones.isEmpty() && emails.isEmpty()
}

/** Small vCard 2.1 / 3.0 / 4.0 reader (names, phones, emails, organisation, note; quoted-printable and charsets). */
object VCards {
    fun parse(text: String): List<VCard> {
        val result = ArrayList<VCard>()
        var card: VCard? = null
        for (line in unfold(text)) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val head = line.substring(0, colon)
            val raw = line.substring(colon + 1)
            val parts = head.split(';')
            val name = parts[0].substringAfterLast('.').uppercase()
            val params = parts.drop(1).map { it.uppercase() }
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
            when (name) {
                "FN" -> c.formatted = unescape(value).trim()
                "N" -> {
                    val f = value.split(';')
                    c.family = unescape(f.getOrElse(0) { "" }).trim()
                    c.given = unescape(f.getOrElse(1) { "" }).trim()
                }
                "TEL" -> {
                    val number = unescape(value).trim().removePrefix("tel:").trim()
                    if (number.isNotEmpty()) c.phones.add(number to labelOf(params))
                }
                "EMAIL" -> unescape(value).trim().takeIf { it.isNotEmpty() }?.let { c.emails.add(it) }
                "ORG" -> c.company = unescape(value.split(';').firstOrNull().orEmpty()).trim()
                "NOTE" -> c.note = unescape(value).trim()
            }
        }
        return result
    }

    /** Writes contacts as a vCard 3.0 file (names, phones, emails, organisation, note). */
    fun write(contacts: List<Contact>): String {
        val sb = StringBuilder()
        for (c in contacts) {
            val given = c.given.ifEmpty { if (c.family.isEmpty()) c.name else "" }
            sb.append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
            sb.append("N:").append(escape(c.family)).append(';').append(escape(given)).append(";;;\r\n")
            sb.append("FN:").append(escape(c.name)).append("\r\n")
            if (c.company.isNotBlank()) sb.append("ORG:").append(escape(c.company)).append("\r\n")
            for (p in c.phones) {
                sb.append("TEL;TYPE=").append(typeOf(p.label)).append(':').append(p.number.trim()).append("\r\n")
            }
            for (e in c.emails) sb.append("EMAIL;TYPE=INTERNET:").append(e.address.trim()).append("\r\n")
            if (c.note.isNotBlank()) sb.append("NOTE:").append(escape(c.note)).append("\r\n")
            sb.append("END:VCARD\r\n")
        }
        return sb.toString()
    }

    private fun typeOf(label: String): String {
        val l = label.lowercase()
        return when {
            l.contains("home") -> "HOME"
            l.contains("work") -> "WORK"
            l.contains("main") || l.contains("other") -> "VOICE"
            else -> "CELL"
        }
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\r\n", "\\n").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun labelOf(params: List<String>): String {
        val all = params.joinToString(",")
        return PhoneLabels.normalize(
            when {
                all.contains("HOME") -> "home"
                all.contains("WORK") -> "work"
                all.contains("MAIN") -> "main"
                all.contains("CELL") || all.contains("MOBILE") -> "mobile"
                else -> "mobile"
            },
        )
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
            val hex = if (ch == '=' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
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

    private fun unescape(s: String): String =
        s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")
}
