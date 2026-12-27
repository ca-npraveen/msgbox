package com.inboxsorter.app.data.telephony

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.util.LruCache
import com.inboxsorter.app.domain.classify.SenderHeader
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class Contact(val name: String, val thumbnail: Uri?)
data class ContactNumber(val name: String, val number: String)

class ContactsLookup(private val context: Context) {
  private val cache = LruCache<String, Contact>(512)
  private val missing = Contact("", null)
  private val watching = AtomicBoolean()
  private val version = MutableStateFlow(0)

  /** Changes whenever the phone's contacts change, so names on screen can be looked up again. */
  val changes = version.asStateFlow()

  private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean) {
      cache.evictAll()
      version.update { it + 1 }
    }
  }

  suspend fun find(address: String): Contact? = withContext(Dispatchers.IO) {
    val phone = SenderHeaderParser.parse(address) as? SenderHeader.PhoneNumber
      ?: return@withContext null
    if (!hasPermission()) return@withContext null
    val cached = cache.get(phone.normalized)
    if (cached != null) return@withContext cached.takeUnless { it == missing }
    val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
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

  suspend fun suggestions(text: String): List<ContactNumber> = withContext(Dispatchers.IO) {
    if (text.isBlank() || !hasPermission()) return@withContext emptyList()
    val uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(text))
    try {
      context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { cursor ->
        buildList {
          while (cursor.moveToNext() && size < 50) {
            val number = cursor.getString(1) ?: continue
            add(ContactNumber(cursor.getString(0).orEmpty().ifBlank { number }, number))
          }
        }
      }.orEmpty().distinctBy { it.name to SenderHeaderParser.parse(it.number).normalized }.take(8)
    } catch (_: SecurityException) {
      emptyList()
    }
  }

  /** Android only lets an app watch contacts once it may read them, so watching starts at the first allowed lookup. */
  private fun hasPermission(): Boolean {
    if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return false
    if (watching.compareAndSet(false, true)) {
      context.contentResolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer)
    }
    return true
  }
}
