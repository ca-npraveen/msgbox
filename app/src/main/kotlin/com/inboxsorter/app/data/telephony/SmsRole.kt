package com.inboxsorter.app.data.telephony

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent

class SmsRole(context: Context) {
  private val manager = context.getSystemService(RoleManager::class.java)
  fun held(): Boolean = manager?.isRoleHeld(RoleManager.ROLE_SMS) == true
  fun requestIntent(): Intent? = manager
    ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_SMS) }
    ?.createRequestRoleIntent(RoleManager.ROLE_SMS)
}
