package cz.druheoci.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import cz.druheoci.service.AppGraph

/**
 * Příchozí SMS → LinkGuard (offline, v telefonu) → u podezřelé zprávy varování hlasem do brýlí.
 * Běžné zprávy nechá být. Text SMS neopouští telefon (žádné LLM, žádný log obsahu).
 */
class SmsScamReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
    try {
      val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
      // Dlouhá SMS přijde po částech; jedna zpráva = jeden odesílatel.
      parts.groupBy { it.displayOriginatingAddress }.values.forEach { msg ->
        val body = msg.joinToString("") { it.displayMessageBody.orEmpty() }
        if (body.isNotBlank()) AppGraph.vm(context).onIncomingSms(body)
      }
    } catch (e: Exception) {
      Log.w(TAG, "SMS: chyba ${e.javaClass.simpleName}")
    }
  }

  private companion object {
    const val TAG = "DruheOci"
  }
}
