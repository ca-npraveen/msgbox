package com.inboxsorter.app.data.telephony

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.util.LruCache
import com.inboxsorter.app.domain.classify.SenderHeader
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Contact(val name: String, val thumbnail: Uri?)

class ContactsLookup(private val context: Context) {
  private val cache = LruCache<String, Contact>(512)
  private val missing = Contact("", null)

  suspend fun find(address: String): Contact? = withContext(Dispatchers.IO) {
    val phone = SenderHeaderParser.parse(address) as? SenderHeader.PhoneNumber
      ?: return@withContext null
    if (!hasPermission()) return@withContext null
    val cached = cache.get(phone.normalized)
    if (cached != null) return@withContext cached.takeUnless { it == missing }
    val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phone.normalized))
    val contact = try {
      context.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_THUMBNAIL_URI), null, null, null)
        ?.use { cursor ->
          if (!cursor.moveToFirst()) null else Contact(cursor.getString(0).orEmpty(), cursor.getString(1)?.let(Uri::parse))
        }
    } catch (_: SecurityException) {
      null
    }
    cache.put(phone.normalized, contact ?: missing)
    contact
  }

  suspend fun search(text: String): List<String> = withContext(Dispatchers.IO) {
    if (text.isBlank() || !hasPermission()) return@withContext emptyList()
    val uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(text))
    try {
      context.contentResolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)?.use { cursor ->
        buildSet {
          while (cursor.moveToNext() && size < 500) {
            cursor.getString(0)?.let { add(SenderHeaderParser.parse(it).normalized) }
          }
        }.toList()
      }.orEmpty()
    } catch (_: SecurityException) {
      emptyList()
    }
  }

  private fun hasPermission() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
    PackageManager.PERMISSION_GRANTED
}
