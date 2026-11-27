package cz.druheoci.camera

/**
 * Čistá logika kamery telefonu (testovatelná bez Androidu): kdy kamera nejde použít, co se řekne
 * a kdy se fotí (po zaostření, nebo hned, když náhled uvidí QR kód).
 */
object PhoneCameraPolicy {
  /** Proč kamera telefonu teď nefotí. */
  enum class Unavailable {
    /** Uživatel nepovolil oprávnění CAMERA. */
    NO_PERMISSION,
    /** Aplikace není na obrazovce (zamčený telefon, jiná aplikace) – Android kameru na pozadí nepustí. */
    NOT_FOREGROUND,
    /** Kameru se nepodařilo spustit (obsazená jinou aplikací, chyba CameraX). */
    FAILED,
  }

  /** Co uživatel vidí nad náhledem kamery. */
  enum class Status(val text: String) {
    OPENING("Zapínám kameru telefonu…"),
    FOCUSING("Namiřte telefon na QR kód, fakturu nebo dopis a držte ho v klidu."),
    QR_SEEN("QR kód vidím. Fotím."),
    SHOOTING("Fotím…"),
  }

  /** Jak dlouho nechat kameru zaostřit a vyrovnat expozici, než vyfotí (když QR kód nevidí dřív). */
  const val FOCUS_MS = 1_300L

  /** Nejdéle čekat na první snímek z kamery (start kamery). */
  const val FIRST_FRAME_MS = 2_500L

  /** Kdyby nešla analýza snímků, aspoň takhle dlouho počkat po spuštění kamery. */
  const val NO_ANALYSIS_WARMUP_MS = 700L

  /** null = kamera se může zapnout. Oprávnění má přednost (bez něj nepomůže ani aplikace v popředí). */
  fun unavailable(permissionGranted: Boolean, inForeground: Boolean): Unavailable? =
      when {
        !permissionGranted -> Unavailable.NO_PERMISSION
        !inForeground -> Unavailable.NOT_FOREGROUND
        else -> null
      }

  /** Česká věta, kterou Iris řekne, když kamera telefonu nefotí. */
  fun sentence(reason: Unavailable): String =
      when (reason) {
        Unavailable.NO_PERMISSION -> "Kamera telefonu není povolená. Povolte ji prosím v telefonu a ťukněte znovu."
        Unavailable.NOT_FOREGROUND ->
            "Kamera telefonu funguje jen s otevřenou aplikací Iris. Odemkněte telefon, otevřete Iris a ťukněte znovu."
        Unavailable.FAILED -> "Kameru telefonu se nepodařilo zapnout. Zkuste to prosím znovu."
      }

  /** Text pro TalkBack a popisek náhledu. */
  const val PREVIEW_DESCRIPTION = "Náhled zadní kamery telefonu"

  /** Vysvětlení před systémovým dotazem na oprávnění. */
  const val PERMISSION_TITLE = "Povolit kameru telefonu"
  const val PERMISSION_TEXT =
      "V režimu Kamera telefonu Iris vyfotí QR kód, fakturu nebo dopis zadní kamerou telefonu. " +
          "Fotka zůstává jen v telefonu a nikam se neposílá. V dalším okně prosím zvolte Povolit."
}
