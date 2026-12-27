package com.inboxsorter.app.data.telephony

import android.net.Uri
import com.inboxsorter.app.domain.compose.RecipientNormalizer

fun smsRecipients(uri: Uri?): List<String> {
  if (uri?.scheme?.lowercase() !in setOf("sms", "smsto", "mms", "mmsto")) return emptyList()
  return RecipientNormalizer.all(Uri.decode(uri?.encodedSchemeSpecificPart.orEmpty().substringBefore('?')).removePrefix("//"))
}
