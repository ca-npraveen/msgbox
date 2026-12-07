package com.inboxsorter.app.data.repo

import android.provider.Telephony.Sms
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.data.db.TransactionDao
import com.inboxsorter.app.data.db.TransactionEntity
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.finance.TransactionParser
import java.time.YearMonth
import java.time.ZoneId

class FinanceRepository(private val dao: TransactionDao) {
  val accounts = dao.accounts()

  fun totals(month: YearMonth = YearMonth.now(), zone: ZoneId = ZoneId.systemDefault()) = dao.totals(
    month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
    month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
  )

  fun entries(key: String, limit: Int) = dao.entries(key, limit)

  suspend fun index(messages: List<MessageEntity>, labels: Map<String, String>) {
    if (messages.isEmpty()) return
    val transactions = messages.mapNotNull { message ->
      if (message.category != Category.TRANSACTION.name || message.isOtp || message.type != Sms.MESSAGE_TYPE_INBOX) {
        return@mapNotNull null
      }
      val parsed = TransactionParser.parse(message.address, message.body, labels) ?: return@mapNotNull null
      TransactionEntity(
        message.providerId, parsed.accountKey, parsed.bankLabel, message.normalizedAddress,
        parsed.last4, parsed.direction.name, parsed.amountPaise, parsed.balancePaise,
        parsed.counterparty, parsed.mode.name, message.dateMillis,
      )
    }
    dao.delete(messages.map { it.providerId })
    if (transactions.isNotEmpty()) dao.upsert(transactions)
  }
}
