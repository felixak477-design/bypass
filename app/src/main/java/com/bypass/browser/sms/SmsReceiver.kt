package com.bypass.browser.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Telephony.Sms.Intents.SMS_DELIVER_ACTION == intent.action) {
            val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            Log.i("BYPASS_SMS", "SMS delivery broadcast received with ${parts.size} part(s).")
        }
    }
}
