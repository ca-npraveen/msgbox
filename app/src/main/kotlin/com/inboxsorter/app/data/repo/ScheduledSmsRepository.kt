package com.inboxsorter.app.data.repo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.inboxsorter.app.data.db.ScheduledSms
import com.inboxsorter.app.data.db.ScheduledSmsDao
import com.inboxsorter.app.data.telephony.SmsSender
import com.inboxsorter.app.notifications.MessageNotifier
import com.inboxsorter.app.receivers.ScheduledSmsReceiver
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ScheduledSmsRepository(
  private val context: Context,
  private val dao: ScheduledSmsDao,
  private val sender: SmsSender,
  private val notifier: MessageNotifier,
) {
  private val alarms = context.getSystemService(AlarmManager::class.java)
  private val claims = Mutex()
  private var recovered = false
  val all = dao.all()

  /** Without this permission Android may deliver the alarm several minutes late. */
  fun exact(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

  suspend fun schedule(recipients: List<String>, body: String, subId: Int?, sendAt: Long) {
    require(recipients.isNotEmpty() && body.isNotBlank()) { "Enter a number and a message" }
    require(sendAt > System.currentTimeMillis()) { "Choose a future time" }
    val message = ScheduledSms(recipients = recipients.joinToString(";"), body = body, subId = subId, sendAtMillis = sendAt)
    arm(message.copy(id = dao.add(message)))
  }

  suspend fun cancel(id: Long) = claims.withLock {
    alarms.cancel(alarm(id))
    dao.delete(id)
  }

  /** Android forgets alarms after a restart, so they are set again from the database. */
  suspend fun rearm() {
    claims.withLock { recoverOnce() }
    dao.pending().forEach(::arm)
  }

  suspend fun fire(id: Long) {
    val message = claims.withLock {
      recoverOnce()
      val found = dao.find(id)?.takeIf { it.status == ScheduledSms.PENDING } ?: return
      // Claimed before sending: a crash must never send the same SMS twice.
      dao.update(id, ScheduledSms.SENDING, found.recipients)
      found
    }
    val tooLate = System.currentTimeMillis() - message.sendAtMillis > TimeUnit.DAYS.toMillis(1)
    val failed = message.recipients.split(';').filter { recipient -> tooLate || !send(recipient, message) }
    if (failed.isEmpty()) dao.delete(id) else {
      dao.update(id, ScheduledSms.FAILED, failed.joinToString(";"))
      notifier.scheduledFailed(id, failed.size)
    }
  }

  private suspend fun send(recipient: String, message: ScheduledSms): Boolean = try {
    sender.send(recipient, message.body, message.subId)
    true
  } catch (error: CancellationException) {
    throw error
  } catch (_: RuntimeException) {
    false
  }

  private suspend fun recoverOnce() {
    if (recovered) return
    dao.failInterrupted()
    recovered = true
  }

  private fun arm(message: ScheduledSms) {
    val pending = alarm(message.id)
    try {
      if (exact()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.sendAtMillis, pending)
      else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.sendAtMillis, pending)
    } catch (_: SecurityException) {
      // The user can withdraw exact timing between the check and the call.
      alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.sendAtMillis, pending)
    }
  }

  private fun alarm(id: Long): PendingIntent = PendingIntent.getBroadcast(
    context, 0,
    Intent(context, ScheduledSmsReceiver::class.java).setData(Uri.parse("inbox-sorter://scheduled/$id")),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
  )
}
