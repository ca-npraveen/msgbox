package com.inboxsorter.app.data.db

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "messages", indices = [Index("normalizedAddress", "dateMillis")])
data class MessageEntity(
  @PrimaryKey val providerId: Long,
  val threadId: Long,
  val address: String,
  val normalizedAddress: String,
  val body: String,
  val dateMillis: Long,
  val type: Int,
  val read: Boolean,
  val subId: Int?,
  val category: String,
  val isOtp: Boolean,
  val otpCode: String?,
  val starred: Boolean,
  val parserVersion: Int,
  @ColumnInfo(defaultValue = "0") val dateSentMillis: Long = 0,
)
