package com.inboxsorter.app.domain.classify

enum class Category { PERSONAL, TRANSACTION, PROMOTION }

data class Classification(val category: Category, val otpCode: String?)

object MessageClassifier {
  const val parserVersion = 3
  private val transactionSignals = signals(
    "debited", "credited", "a/c", "acct", "upi", "txn", "otp", "balance", "avl bal",
    "due", "pnr", "booked", "order", "delivered", "shipped", "refund", "emi", "bill",
  )
  private val promotionSignals = signals(
    "offer", "% off", "cashback", "sale", "discount", "win", "free", "hurry",
    "limited", "t&c", "click", "unsubscribe", "pre-approved", "voucher", "coupon",
  )

  fun classify(address: String, body: String, override: Category? = null): Classification {
    val otp = OtpExtractor.extract(body)
    val sender = SenderHeaderParser.parse(address)
    val category = override ?: when {
      otp != null -> Category.TRANSACTION
      sender is SenderHeader.PhoneNumber -> Category.PERSONAL
      sender is SenderHeader.Alphanumeric && sender.suffix == "P" -> Category.PROMOTION
      sender is SenderHeader.Alphanumeric && sender.suffix != null -> Category.TRANSACTION
      sender is SenderHeader.Alphanumeric || sender is SenderHeader.ShortCode -> {
        if (transactionSignals.count { it.containsMatchIn(body) } >=
          promotionSignals.count { it.containsMatchIn(body) }
        ) Category.TRANSACTION else Category.PROMOTION
      }
      else -> Category.PERSONAL
    }
    return Classification(category, otp)
  }

  private fun signals(vararg words: String) = words.map {
    Regex("""(?<![\p{L}\d])${Regex.escape(it)}(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
  }
}
