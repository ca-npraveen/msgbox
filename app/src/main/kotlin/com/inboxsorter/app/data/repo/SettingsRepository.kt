package com.inboxsorter.app.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.inboxsorter.app.work.CleanupWorker
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("settings")

enum class InboxTheme { SYSTEM, LIGHT, DARK }

enum class NotificationType(val label: String, val defaultEnabled: Boolean) {
  PERSONAL("Personal", true), TRANSACTIONS("Transactions", true), OTP("One-time passwords", true),
  PROMOTIONS("Promotions", false), REMINDERS("Reminders", true),
}

data class AppSettings(
  val theme: InboxTheme = InboxTheme.SYSTEM,
  val financeLock: Boolean = false,
  val otpDays: Int = 0,
  val promotionDays: Int = 0,
  val notifications: Map<NotificationType, Boolean> = NotificationType.entries.associateWith { it.defaultEnabled },
)

class SettingsRepository(private val context: Context) {
  private val store = context.applicationContext.settingsStore
  private val lastId = longPreferencesKey("last_synced_id")
  private val theme = stringPreferencesKey("theme")
  private val lock = booleanPreferencesKey("finance_lock")
  private val otpDays = intPreferencesKey("otp_days")
  private val promotionDays = intPreferencesKey("promotion_days")
  private val notificationKeys = NotificationType.entries.associateWith { booleanPreferencesKey("notify_${it.name}") }
  val config = store.data.catch { error ->
    if (error is IOException) emit(emptyPreferences()) else throw error
  }.map { values ->
    AppSettings(
      InboxTheme.entries.firstOrNull { it.name == values[theme] } ?: InboxTheme.SYSTEM,
      values[lock] ?: false, values[otpDays] ?: 0, values[promotionDays] ?: 0,
      notificationKeys.mapValues { (type, key) -> values[key] ?: type.defaultEnabled },
    )
  }

  suspend fun current(): AppSettings = config.first()

  suspend fun setTheme(value: InboxTheme) { store.edit { it[theme] = value.name } }
  suspend fun setFinanceLock(enabled: Boolean) { store.edit { it[lock] = enabled } }
  suspend fun setNotification(type: NotificationType, enabled: Boolean) {
    store.edit { it[notificationKeys.getValue(type)] = enabled }
  }
  suspend fun setRetention(otp: Boolean, days: Int) {
    require(days in 0..365)
    val updated = store.edit { it[if (otp) otpDays else promotionDays] = days }
    CleanupWorker.schedule(context, (updated[otpDays] ?: 0) > 0 || (updated[promotionDays] ?: 0) > 0)
  }

  suspend fun lastSyncedId(): Long = store.data.first()[lastId] ?: 0L

  suspend fun saveLastSyncedId(id: Long) {
    store.edit { it[lastId] = id }
  }
}
