package cz.druheoci.ui

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import cz.druheoci.bank.csas.CsasSession

/**
 * Přihlášení ke Spořitelně přímo v aplikaci. Sandbox po Confirm přesměruje na
 * https://localhost/callback?code=… – tuhle adresu nenačítáme, jen z ní vezmeme kód.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CsasLoginScreen(session: CsasSession, onCode: (String) -> Unit, onClose: () -> Unit) {
  Surface(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
          "Připojit účet Spořitelny (sandbox)",
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.semantics { heading() },
      )
      AndroidView(
          modifier = Modifier.fillMaxWidth().weight(1f),
          factory = { ctx ->
            WebView(ctx).apply {
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              webViewClient =
                  object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                      val code = session.codeFrom(request.url.toString()) ?: return false
                      onCode(code)
                      return true
                    }
                  }
              loadUrl(session.authUrl)
            }
          },
      )
      OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) {
        Text("Zavřít", fontSize = 18.sp)
      }
    }
  }
}

/** Řádek se stavem připojení a tlačítkem. */
@Composable
fun CsasConnectRow(session: CsasSession, loggedIn: Boolean, onConnect: () -> Unit) {
  if (loggedIn) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Účet Spořitelny připojen (sandbox)", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
      OutlinedButton(onClick = session::logout, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
        Text("Odpojit účet")
      }
    }
  } else {
    Button(onClick = onConnect, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp)) {
      Text("Připojit účet Spořitelny", fontSize = 20.sp, modifier = Modifier.padding(vertical = 8.dp))
    }
  }
}

/**
 * Podpis platby v Georgi (federovaná autorizace ČS, sandbox). Stav platby se zjišťuje pollingem
 * v CsasBank; obrazovka zmizí sama, když platba doběhne. „Zrušit“ = platba se nezaplatí.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CsasSignScreen(url: String, onClose: () -> Unit) {
  Surface(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
          "Potvrďte platbu v Georgi (sandbox)",
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.semantics { heading() },
      )
      AndroidView(
          modifier = Modifier.fillMaxWidth().weight(1f),
          factory = { ctx ->
            WebView(ctx).apply {
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              webViewClient =
                  object : WebViewClient() {
                    // Návrat na registrovanou adresu po podpisu nenačítat (localhost na telefonu neběží).
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                        request.url.toString().startsWith(CsasSession.REDIRECT_URI)
                  }
              loadUrl(url)
            }
          },
      )
      Text("Až platbu potvrdíte, aplikace to pozná sama.", fontSize = 16.sp)
      OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) {
        Text("Zrušit platbu", fontSize = 18.sp)
      }
    }
  }
}
