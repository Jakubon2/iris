package cz.druheoci.bank

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import cz.druheoci.core.Authorizer
import cz.druheoci.core.Czech
import cz.druheoci.core.Iban
import cz.druheoci.core.PaymentRequest
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Otisk prstu = podpis platby. Částka a příjemce jsou přímo v promptu (dynamic linking podle PSD2).
 * Aktivitu dodává [activity] (null = aplikace není v popředí → neautorizovat).
 */
class BiometricAuthorizer(private val activity: () -> FragmentActivity?) : Authorizer {
  override suspend fun authorize(request: PaymentRequest): Boolean =
      withContext(Dispatchers.Main) {
        val act = activity() ?: return@withContext false
        // Zničená / končící aktivita nebo aktivita po onSaveInstanceState → BiometricPrompt hodí
        // IllegalStateException (FragmentManager). Raději neautorizovat než spadnout.
        if (act.isFinishing || act.isDestroyed ||
            !act.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
          return@withContext false
        }
        suspendCancellableCoroutine { cont ->
          val prompt =
              BiometricPrompt(
                  act,
                  ContextCompat.getMainExecutor(act),
                  object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                      if (cont.isActive) cont.resume(true)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                      if (cont.isActive) cont.resume(false)
                    }
                  })
          val amount = Czech.amountForDisplay(request.amountMinor ?: 0, request.currency)
          val who = request.recipientName ?: "Příjemce neuveden"
          val info =
              BiometricPrompt.PromptInfo.Builder()
                  .setTitle("Zaplatit $amount")
                  .setSubtitle("$who · účet končící ${Iban.last4(request.iban)}")
                  .setDescription("Jméno příjemce pochází z QR kódu, banka ho neověřuje.")
                  .setAllowedAuthenticators(BIOMETRIC_STRONG)
                  .setNegativeButtonText("Nezaplatit")
                  .build()
          cont.invokeOnCancellation { runCatching { prompt.cancelAuthentication() } }
          try {
            prompt.authenticate(info)
          } catch (e: Exception) {
            android.util.Log.w("DruheOci", "BiometricPrompt: ${e.javaClass.simpleName}")
            if (cont.isActive) cont.resume(false)
          }
        }
      }
}
