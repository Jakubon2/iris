package cz.druheoci.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import cz.druheoci.DruheOciApp
import cz.druheoci.MainActivity
import cz.druheoci.core.Czech
import cz.druheoci.core.PaymentRequest
import cz.druheoci.flow.MainViewModel

/**
 * Jediný stav aplikace pro aktivitu i službu: MainViewModel žije v ViewModelStore na úrovni Application,
 * takže brýle, tok platby, hlas a MediaSession přežijí zavření aktivity, dokud běží služba.
 */
object AppGraph {
  fun vm(context: Context): MainViewModel = (context.applicationContext as DruheOciApp).vm
}

/** Otisk prstu, když je aplikace na pozadí / telefon zamčený: full-screen oznámení otevře aktivitu s BiometricPrompt. */
object AuthNotifier {
  private const val CHANNEL = "druheoci_auth"
  private const val ID = 42
  const val EXTRA_AUTH = "cz.druheoci.AUTH"

  fun show(context: Context, request: PaymentRequest) {
    val nm = context.getSystemService(NotificationManager::class.java)
    if (nm.getNotificationChannel(CHANNEL) == null) {
      nm.createNotificationChannel(
          NotificationChannel(CHANNEL, "Potvrzení platby", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Otevře aplikaci pro potvrzení platby otiskem prstu."
          })
    }
    val intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_AUTH, true)
    val pi = PendingIntent.getActivity(context, 2, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val amount = Czech.amountForDisplay(request.amountMinor ?: 0, request.currency)
    val n =
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Potvrďte platbu $amount")
            .setContentText("Přiložte prst k telefonu.")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 300, 150, 300))
            .build()
    runCatching { nm.notify(ID, n) }
  }

  fun cancel(context: Context) {
    context.getSystemService(NotificationManager::class.java).cancel(ID)
  }
}
