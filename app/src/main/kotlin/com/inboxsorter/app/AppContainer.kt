package com.inboxsorter.app

import android.content.Context
import androidx.room.Room
import com.inboxsorter.app.data.db.AppDatabase

class AppContainer(context: Context) {
  private val applicationContext = context.applicationContext

  val database: AppDatabase by lazy {
    Room.databaseBuilder(applicationContext, AppDatabase::class.java, "inbox-sorter.db")
      .build()
  }
}
