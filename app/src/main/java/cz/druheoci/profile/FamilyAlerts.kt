package cz.druheoci.profile

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Rodinný dohled a haptika.
 * Prototyp: upozornění blízké osobě je lokální notifikace na tomto telefonu (v produkci push
 * do aplikace blízké osoby). SMS se jen připraví v aplikaci pro zprávy – odeslání potvrdí uživatel.
 */
class FamilyAlerts(private val context: Context) {
  init {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(NotificationManager::class.java)
      nm.createNotificationChannel(
          NotificationChannel(CHANNEL, "Rodinný dohled", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Upozornění pro blízkou osobu, když Strážce zastaví podezřelou platbu"
          })
    }
  }

  fun notifyContact(profile: Profile, text: String) {
    if (!profile.familyAlerts) return
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
        return
    val n =
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Upozornění pro ${profile.contactName.ifBlank { "blízkou osobu" }}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
    runCatching { NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % 100000).toInt(), n) }
  }

  /** Připravená SMS v aplikaci pro zprávy (nic se neodešle bez potvrzení uživatele). */
  fun smsIntent(profile: Profile, text: String): Intent? {
    val phone = profile.contactPhone.filter { it.isDigit() || it == '+' }
    if (phone.isBlank()) return null
    return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).putExtra("sms_body", text)
  }

  enum class Haptic { WARNING, SUCCESS, TAP }

  fun vibrate(profile: Profile, kind: Haptic) {
    if (!profile.haptics) return
    val vibrator =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    vibrator ?: return
    val effect =
        when (kind) {
          // Výrazný, nezaměnitelný vzor: tři dlouhé silné pulzy.
          Haptic.WARNING ->
              VibrationEffect.createWaveform(longArrayOf(0, 400, 150, 400, 150, 600), intArrayOf(0, 255, 0, 255, 0, 255), -1)
          Haptic.SUCCESS -> VibrationEffect.createWaveform(longArrayOf(0, 60, 80, 60), intArrayOf(0, 160, 0, 160), -1)
          Haptic.TAP -> VibrationEffect.createOneShot(30, 120)
        }
    runCatching { vibrator.vibrate(effect) }
  }

  companion object {
    private const val CHANNEL = "family"
  }
}
