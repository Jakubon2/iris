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
    OPENING("Zapínám kameru…"),
    FOCUSING("Namiřte telefon na QR kód. Vyfotím ho sama, jakmile ho uvidím."),
    /** Po [HINT_MS] bez QR kódu: rada, ne spěch. Dopis bez QR kódu se vyfotí tlačítkem (nebo sám na konci). */
    HINT("Nespěchejte. Jakmile uvidím QR kód, vyfotím ho sama. Dopis vyfotíte tlačítkem Vyfotit."),
    QR_SEEN("Mám QR kód."),
    SHOOTING("Fotím…"),
    /** Po fotce chvíli zůstane náhled s potvrzením – žádný skok zpět na Domů uprostřed pohybu. */
    DONE("Mám to. Čtu…"),
  }

  /**
   * Režim Kamera telefonu: kamera čeká, dokud náhled neuvidí QR kód, nebo dokud člověk neklepne na Vyfotit
   * či Zrušit – nikdo nemá být ve stresu. Tohle je jen pojistka (zapomenutý telefon), pak se vyfotí.
   */
  const val SCAN_MS = 120_000L

  /** Časový limit fotky pro tok v režimu Kamera telefonu: celé čekání + start kamery a fotka. */
  const val PHONE_CAPTURE_TIMEOUT_MS = SCAN_MS + 8_000L

  /** Kolikrát za sebou musí náhled vidět stejný neprázdný QR kód, než se fotí (proti falešnému „Mám to“). */
  const val QR_STABLE_FRAMES = 2

  fun qrConfirmed(streak: Int): Boolean = streak >= QR_STABLE_FRAMES

  /** Po kolika ms bez QR kódu ukázat radu [Status.HINT]. */
  const val HINT_MS = 3_000L

  /** Jak dlouho po fotce nechat náhled s „Mám to.“, než zmizí. Nový pokus ho převezme bez probliknutí. */
  const val DONE_HOLD_MS = 900L

  /**
   * Doba hledání QR kódu: v režimu Kamera telefonu člověk míří telefonem a má mít čas ([SCAN_MS]);
   * jako záloha za brýle (telefon v ruce nečeká) jen krátké zaostření ([FOCUS_MS]) – záloha má od toku jen ~3,5 s.
   */
  fun scanMs(phoneCameraMode: Boolean): Long = if (phoneCameraMode) SCAN_MS else FOCUS_MS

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
