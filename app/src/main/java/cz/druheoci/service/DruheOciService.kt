package cz.druheoci.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import cz.druheoci.MainActivity

/**
 * Služba na popředí: aplikace drží brýle, MediaSession (ťuknutí) a hlas i se zhasnutým telefonem.
 * Trvalá notifikace „Druhé oči jsou připravené – ťukněte na brýle“ s akcí Zastavit.
 * Android 14+: typ microphone jde spustit jen z popředí – spouští se z aktivity (onResume / průvodce / čip Brýle).
 */
class DruheOciService : Service() {
  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      AppGraph.vm(this).onServiceStopped()
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }
    ensureChannel(this)
    val n = notification(this)
    val started =
        tryStart(n, typesWithMic()) || tryStart(n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
    if (!started) {
      Log.w(TAG, "službu na popředí se nepodařilo spustit")
      stopSelf()
      return START_NOT_STICKY
    }
    AppGraph.vm(this).onServiceStarted()
    return START_STICKY
  }

  private fun typesWithMic(): Int =
      when {
        Build.VERSION.SDK_INT >= 30 ->
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        Build.VERSION.SDK_INT >= 29 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        else -> 0
      }

  private fun tryStart(n: Notification, types: Int): Boolean =
      try {
        ServiceCompat.startForeground(this, NOTIFICATION_ID, n, types)
        true
      } catch (e: Exception) {
        Log.w(TAG, "startForeground(typy=$types): ${e.javaClass.simpleName}")
        false
      }

  override fun onDestroy() {
    AppGraph.vm(this).onServiceStopped()
    super.onDestroy()
  }

  companion object {
    private const val TAG = "DruheOci"
    const val CHANNEL = "druheoci_ready"
    private const val NOTIFICATION_ID = 41
    private const val ACTION_STOP = "cz.druheoci.STOP_SERVICE"

    fun start(context: Context) {
      runCatching { ContextCompat.startForegroundService(context, Intent(context, DruheOciService::class.java)) }
          .onFailure { Log.w(TAG, "start služby: ${it.javaClass.simpleName}") }
    }

    fun stop(context: Context) {
      runCatching { context.startService(Intent(context, DruheOciService::class.java).setAction(ACTION_STOP)) }
    }

    fun ensureChannel(context: Context) {
      val nm = context.getSystemService(NotificationManager::class.java)
      if (nm.getNotificationChannel(CHANNEL) == null) {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Připravenost Druhých očí", NotificationManager.IMPORTANCE_LOW).apply {
              description = "Trvalé oznámení, že ťuknutí na brýle funguje i se zhasnutým telefonem."
              setShowBadge(false)
            })
      }
    }

    private fun notification(context: Context): Notification {
      val open =
          PendingIntent.getActivity(
              context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
              PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      val stop =
          PendingIntent.getService(
              context, 1, Intent(context, DruheOciService::class.java).setAction(ACTION_STOP),
              PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      return NotificationCompat.Builder(context, CHANNEL)
          .setSmallIcon(android.R.drawable.ic_menu_view)
          .setContentTitle("Druhé oči jsou připravené")
          .setContentText("Ťukněte na brýle: platba, dotaz na banku, dopis.")
          .setOngoing(true)
          .setContentIntent(open)
          .addAction(0, "Zastavit", stop)
          .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
          .build()
    }
  }
}
