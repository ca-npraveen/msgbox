package com.inboxsorter.app.data.repo

import com.inboxsorter.app.data.db.MessageDao
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.domain.offers.OfferParser
import com.inboxsorter.app.domain.offers.ParsedOffer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class Offer(val message: MessageEntity, val label: String, val details: ParsedOffer)

class OfferRepository(private val dao: MessageDao, private val label: (String) -> String) {
  /** Offers from the last 60 days that have not expired, one per sender and code. */
  val current: Flow<List<Offer>> = flow {
    emitAll(dao.promotions(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(60)))
  }.map { messages ->
    val today = LocalDate.now()
    messages.mapNotNull { sms ->
      val sent = Instant.ofEpochMilli(sms.dateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
      val parsed = OfferParser.parse(sms.body, sent) ?: return@mapNotNull null
      if (parsed.expires?.isBefore(today) == true) null else Offer(sms, label(sms.address), parsed)
    }.distinctBy { Triple(it.message.normalizedAddress, it.details.code, it.details.headline) }
  }.flowOn(Dispatchers.Default)
}
