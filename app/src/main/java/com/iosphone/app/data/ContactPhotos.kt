package com.iosphone.app.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reading and shrinking contact pictures (editor, vCard import and export). */
object ContactPhotos {
    private fun sampleFor(w: Int, h: Int, max: Int): Int {
        var sample = 1
        while (w / (sample * 2) >= max && h / (sample * 2) >= max) sample *= 2
        return sample
    }

    /** Decodes [bytes], scales the longest side down to [max] pixels and returns a JPEG; null if it is not an image. */
    fun shrink(bytes: ByteArray, max: Int = 512, quality: Int = 82): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, max) }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
        val scale = max.toFloat() / maxOf(decoded.width, decoded.height)
        val out = if (scale < 1f) {
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true)
        } else {
            decoded
        }
        val stream = ByteArrayOutputStream()
        out.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        if (out !== decoded) decoded.recycle()
        out.recycle()
        stream.toByteArray()
    }.getOrNull()

    /** A picture the user picked (content URI) as a small JPEG, ready to be stored as the contact photo. */
    suspend fun fromUri(context: Context, uri: Uri, max: Int = 720): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            shrink(bytes, max, 85)
        }.getOrNull()
    }

    /** The contact's picture as a small JPEG (for the vCard export); null when the contact has none. */
    fun forExport(context: Context, contactId: Long, max: Int = 384): ByteArray? = runCatching {
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        val bytes = ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, uri, true)
            ?.use { it.readBytes() } ?: return@runCatching null
        shrink(bytes, max, 80)
    }.getOrNull()
}
