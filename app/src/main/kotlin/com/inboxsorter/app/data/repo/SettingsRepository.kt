package com.inboxsorter.app.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.settingsStore by preferencesDataStore("settings")

class SettingsRepository(context: Context) {
  private val store = context.applicationContext.settingsStore
  private val lastId = longPreferencesKey("last_synced_id")

  suspend fun lastSyncedId(): Long = store.data.first()[lastId] ?: 0L

  suspend fun saveLastSyncedId(id: Long) {
    store.edit { it[lastId] = id }
  }
}
