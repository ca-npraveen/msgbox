package com.inboxsorter.app.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.inboxsorter.app.work.BackupWorker
import com.inboxsorter.app.work.CleanupWorker
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("settings")

enum class InboxTheme(val label: String) { SYSTEM("Same as phone"), LIGHT("Light"), DARK("Dark") }

enum class NotificationType(val label: String, val defaultEnabled: Boolean) {
  PERSONAL("Personal", true), TRANSACTIONS("Transactions", true), OTP("One-time passwords", true),
  PROMOTIONS("Promotions", false), REMINDERS("Reminders", true),
}

enum class StartTab(val label: String) { PERSONAL("Personal"), TRANSACTIONS("Transactions"), PROMOTIONS("Promotions") }

enum class SwipeAction(val label: String) {
  READ("Mark read or unread"), MOVE("Move to another tab"), STAR("Star"), DELETE("Delete"), NONE("Nothing"),
}

enum class Retention(val key: String, val label: String) {
  OTP("otp_days", "Delete old OTPs"), PROMOTIONS("promotion_days", "Delete old promotions"),
  BLOCKED("blocked_days", "Delete old blocked messages"),
}

data class AppSettings(
  val theme: InboxTheme = InboxTheme.SYSTEM,
  val financeLock: Boolean = false,
  val retention: Map<Retention, Int> = Retention.entries.associateWith { 0 },
  val notifications: Map<NotificationType, Boolean> = NotificationType.entries.associateWith { it.defaultEnabled },
  val startTab: StartTab = StartTab.PERSONAL,
  val swipeRight: SwipeAction = SwipeAction.MOVE,
  val swipeLeft: SwipeAction = SwipeAction.READ,
  val signature: String = "",
  val backupFolder: String? = null,
  val backupEveryDays: Int = 0,
  val lastBackup: Long = 0,
  val backupFailed: Boolean = false,
) {
  val cleans get() = retention.values.any { it > 0 }
}

class SettingsRepository(private val context: Context) {
  private val store = context.applicationContext.settingsStore
  private val lastId = longPreferencesKey("last_synced_id")
  private val theme = stringPreferencesKey("theme")
  private val lock = booleanPreferencesKey("finance_lock")
  private val startTab = stringPreferencesKey("start_tab")
  private val swipeRight = stringPreferencesKey("swipe_right")
  private val swipeLeft = stringPreferencesKey("swipe_left")
  private val signature = stringPreferencesKey("signature")
  private val backupFolder = stringPreferencesKey("backup_folder")
  private val backupEvery = intPreferencesKey("backup_every_days")
  private val lastBackup = longPreferencesKey("last_backup")
  private val backupFailed = booleanPreferencesKey("backup_failed")
  private val retentionKeys = Retention.entries.associateWith { intPreferencesKey(it.key) }
  private val notificationKeys = NotificationType.entries.associateWith { booleanPreferencesKey("notify_${it.name}") }
  val config = store.data.map { values ->
    AppSettings(
      theme = pick(values[theme], InboxTheme.SYSTEM),
      financeLock = values[lock] ?: false,
      retention = retentionKeys.mapValues { values[it.value] ?: 0 },
      notifications = notificationKeys.mapValues { (type, key) -> values[key] ?: type.defaultEnabled },
      startTab = pick(values[startTab], StartTab.PERSONAL),
      swipeRight = pick(values[swipeRight], SwipeAction.MOVE),
      swipeLeft = pick(values[swipeLeft], SwipeAction.READ),
      signature = values[signature].orEmpty(),
      backupFolder = values[backupFolder],
      backupEveryDays = values[backupEvery] ?: 0,
      lastBackup = values[lastBackup] ?: 0,
      backupFailed = values[backupFailed] ?: false,
    )
  }.catch { error ->
    if (error is IOException) emit(AppSettings(financeLock = true)) else throw error
  }

  suspend fun current(): AppSettings = config.first()

  suspend fun setTheme(value: InboxTheme) { store.edit { it[theme] = value.name } }
  suspend fun setFinanceLock(enabled: Boolean) { store.edit { it[lock] = enabled } }
  suspend fun setStartTab(value: StartTab) { store.edit { it[startTab] = value.name } }
  suspend fun setSwipe(right: Boolean, value: SwipeAction) {
    store.edit { it[if (right) swipeRight else swipeLeft] = value.name }
  }
  suspend fun setSignature(value: String) { store.edit { it[signature] = value.trim() } }
  suspend fun setNotification(type: NotificationType, enabled: Boolean) {
    store.edit { it[notificationKeys.getValue(type)] = enabled }
  }
  suspend fun setRetention(kind: Retention, days: Int) {
    require(days in 0..365)
    store.edit { it[retentionKeys.getValue(kind)] = days }
    CleanupWorker.schedule(context, current().cleans)
  }
  suspend fun setAutoBackup(folder: String?, everyDays: Int) {
    store.edit {
      if (folder == null) it.remove(backupFolder) else it[backupFolder] = folder
      it[backupEvery] = everyDays
      it[backupFailed] = false
    }
    BackupWorker.schedule(context, folder != null && everyDays > 0)
  }
  suspend fun backupFinished(succeeded: Boolean) {
    store.edit {
      it[backupFailed] = !succeeded
      if (succeeded) it[lastBackup] = System.currentTimeMillis()
    }
  }

  suspend fun lastSyncedId(): Long = store.data.first()[lastId] ?: 0L

  suspend fun saveLastSyncedId(id: Long) {
    store.edit { it[lastId] = id }
  }

  private inline fun <reified T : Enum<T>> pick(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
}
