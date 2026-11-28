package cz.druheoci.ui

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cz.druheoci.bank.csas.CsasSession
import cz.druheoci.ui.theme.LocalSemantic

/**
 * Přihlášení ke Spořitelně přímo v aplikaci. Sandbox po Confirm přesměruje na
 * https://localhost/callback?code=… – tuhle adresu nenačítáme, jen z ní vezmeme kód.
 * Iris kreslí jen hlavičku nad stránkou banky (mockup `11-drobnosti.html`).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CsasLoginScreen(session: CsasSession, onCode: (String) -> Unit, onClose: () -> Unit) {
  // Systémové Zpět zavře jen přihlášení (dřív zavřelo celou aplikaci a průvodce začal znovu).
  androidx.activity.compose.BackHandler { onClose() }
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
      WebHeader(
          title = "Připojit účet Spořitelny",
          action = { TextButton(onClick = onClose) { Text("Zavřít", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface) } },
      ) {
        NoteStrip {
          KitIcon(KitGlyph.LOCK, tint = LocalSemantic.current.muted, size = 18.dp)
          Text("Přihlašujete se přímo u banky. Iris heslo nevidí.", style = MaterialTheme.typography.bodyMedium, color = LocalSemantic.current.muted)
        }
      }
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
    }
  }
}

/** Hlavička nad WebView: titulek, „sandbox“ na druhém řádku, akce vpravo a pruh pod tím. */
@Composable
private fun WebHeader(title: String, action: (@Composable () -> Unit)? = null, strip: @Composable () -> Unit) {
  Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text("sandbox", style = MaterialTheme.typography.bodySmall, color = LocalSemantic.current.muted)
      }
      action?.invoke()
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) { strip() }
    KitDivider()
  }
}

@Composable
private fun NoteStrip(content: @Composable () -> Unit) {
  Row(
      Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, MaterialTheme.shapes.small).padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    content()
  }
}

/** Řádek se stavem připojení a tlačítkem. Bez zůstatku a bez čísla účtu. */
@Composable
fun CsasConnectRow(session: CsasSession, loggedIn: Boolean, onConnect: () -> Unit) {
  if (loggedIn) {
    KitList {
      KitInfoRow(KitGlyph.BANK, "Připojeno (sandbox)", "Zůstatek, výdaje a platby jdou přes API Spořitelny.")
      KitDivider()
      Row(
          Modifier.fillMaxWidth()
              .heightIn(min = 56.dp)
              .clickable(role = Role.Button, onClick = session::logout)
              .padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Outlined.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        Text("Odpojit účet", style = MaterialTheme.typography.titleSmall)
      }
    }
  } else {
    KitPrimaryButton("Připojit účet Spořitelny", onConnect)
  }
}

/**
 * Podpis platby v Georgi (federovaná autorizace ČS, sandbox). Stav platby se zjišťuje pollingem
 * v CsasBank; obrazovka zmizí sama, když platba doběhne. „Zrušit“ = platba se nezaplatí.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CsasSignScreen(url: String, onClose: () -> Unit) {
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
      WebHeader(title = "Potvrďte platbu v Georgi") {
        NoteStrip {
          Text("Podpis platby probíhá na stránce banky.", style = MaterialTheme.typography.bodyMedium, color = LocalSemantic.current.muted)
        }
      }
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
      KitDivider()
      Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          KitIcon(KitGlyph.HOURGLASS, size = 20.dp)
          Text("Až platbu potvrdíte, aplikace to pozná sama.", style = MaterialTheme.typography.bodyMedium)
        }
        KitOutlineButton("Zrušit platbu", onClose, modifier = Modifier.padding(top = 14.dp))
      }
    }
  }
}
