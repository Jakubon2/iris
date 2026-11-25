package cz.druheoci.profile

import android.content.Context
import cz.druheoci.core.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Profil uživatele, blízká osoba a nastavení přístupnosti. Uloženo jen v telefonu. */
data class Profile(
    val userName: String = "Marie",
    val feminine: Boolean = true,
    /** Jméno blízké osoby v 1. pádě („Lenka“) – pro notifikace a nadpisy. */
    val contactName: String = "Lenka",
    /** Totéž ve 3. pádě („Lence“) – pro „Zavolat Lence“, „Chcete zavolat Lence?“. */
    val contactDative: String = "Lence",
    val contactPhone: String = "",
    /** Rodinný dohled: při zastavené platbě upozornit blízkou osobu. */
    val familyAlerts: Boolean = true,
    val slowSpeech: Boolean = false,
    val largeText: Boolean = false,
    val highContrast: Boolean = false,
    val haptics: Boolean = true,
    val onboardingDone: Boolean = false,
) {
  fun toUserProfile() =
      UserProfile(
          name = userName.ifBlank { "Marie" },
          feminine = feminine,
          trustedContactDative = contactDative.ifBlank { null },
      )
}

class ProfileStore(context: Context) {
  private val prefs = context.getSharedPreferences("profile", Context.MODE_PRIVATE)
  private val _profile = MutableStateFlow(load())
  val profile: StateFlow<Profile> = _profile.asStateFlow()

  fun update(change: (Profile) -> Profile) {
    val p = change(_profile.value)
    _profile.value = p
    prefs
        .edit()
        .putString("userName", p.userName)
        .putBoolean("feminine", p.feminine)
        .putString("contactName", p.contactName)
        .putString("contactDative", p.contactDative)
        .putString("contactPhone", p.contactPhone)
        .putBoolean("familyAlerts", p.familyAlerts)
        .putBoolean("slowSpeech", p.slowSpeech)
        .putBoolean("largeText", p.largeText)
        .putBoolean("highContrast", p.highContrast)
        .putBoolean("haptics", p.haptics)
        .putBoolean("onboardingDone", p.onboardingDone)
        .apply()
  }

  /** Klíč uložený s jiným typem (starší verze) by getBoolean/getString shodil → výchozí profil. */
  private fun load(): Profile = runCatching { loadUnsafe() }.getOrDefault(Profile())

  private fun loadUnsafe(): Profile {
    val d = Profile()
    return Profile(
        userName = prefs.getString("userName", d.userName) ?: d.userName,
        feminine = prefs.getBoolean("feminine", d.feminine),
        contactName = prefs.getString("contactName", d.contactName) ?: d.contactName,
        contactDative = prefs.getString("contactDative", d.contactDative) ?: d.contactDative,
        contactPhone = prefs.getString("contactPhone", d.contactPhone) ?: d.contactPhone,
        familyAlerts = prefs.getBoolean("familyAlerts", d.familyAlerts),
        slowSpeech = prefs.getBoolean("slowSpeech", d.slowSpeech),
        largeText = prefs.getBoolean("largeText", d.largeText),
        highContrast = prefs.getBoolean("highContrast", d.highContrast),
        haptics = prefs.getBoolean("haptics", d.haptics),
        onboardingDone = prefs.getBoolean("onboardingDone", d.onboardingDone),
    )
  }
}

/** „Lenka“ → „Lence“ – jednoduchý odhad 3. pádu pro běžná jména; uživatel ho může přepsat. */
fun guessDative(name: String): String {
  val n = name.trim()
  if (n.isEmpty()) return n
  return when {
    n.endsWith("ka") -> n.dropLast(2) + "ce"
    n.endsWith("ga") -> n.dropLast(2) + "ze"
    n.endsWith("ha") -> n.dropLast(2) + "ze"
    n.endsWith("ra") -> n.dropLast(2) + "ře"
    n.endsWith("a") -> n.dropLast(1) + "e"
    n.endsWith("e") || n.endsWith("i") || n.endsWith("y") -> n
    else -> n + "ovi"
  }
}
