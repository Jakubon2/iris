package cz.druheoci.ui

import androidx.activity.compose.BackHandler
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cz.druheoci.camera.PhoneCameraPhotoSource
import cz.druheoci.camera.PhoneCameraPolicy
import cz.druheoci.ui.theme.IrisTheme

/**
 * Živý náhled kamery telefonu přes celou obrazovku, dokud [PhoneCameraPhotoSource] fotí (režim
 * „Kamera telefonu“ i záloha za brýle). Rámeček ukazuje, kam dát QR kód; tlačítko Zrušit ukončí
 * interakci. Kreslí se nad celou aplikací (z MainActivity), ne v MainScreen.
 */
@Composable
fun PhoneCameraOverlay(
    camera: PhoneCameraPhotoSource,
    largeText: Boolean,
    onCancel: () -> Unit,
) {
  val active by camera.active.collectAsState()
  if (!active) return
  val status by camera.status.collectAsState()
  val haptics = LocalHapticFeedback.current
  // Slabozraký člověk nemusí text číst: krátké zavibrování, když kamera QR kód uvidí a když má fotku.
  LaunchedEffect(status) {
    if (status == PhoneCameraPolicy.Status.QR_SEEN || status == PhoneCameraPolicy.Status.DONE) {
      haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }
  val waiting = status == PhoneCameraPolicy.Status.FOCUSING || status == PhoneCameraPolicy.Status.HINT
  val done = status == PhoneCameraPolicy.Status.DONE
  IrisTheme(largeText = largeText, dark = true) {
    BackHandler { onCancel() }
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black)
            // Ťuknutí na náhled nesmí projít do aplikace pod ním.
            .pointerInput(Unit) { detectTapGestures {} }) {
          AndroidView(
              factory = { ctx ->
                PreviewView(ctx).apply {
                  scaleType = PreviewView.ScaleType.FILL_CENTER
                  implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                  // Kamera čeká na člověka – obrazovka nesmí mezitím zhasnout.
                  keepScreenOn = true
                  camera.attachPreview(surfaceProvider)
                }
              },
              modifier =
                  Modifier.fillMaxSize().semantics { contentDescription = PhoneCameraPolicy.PREVIEW_DESCRIPTION },
          )
          DisposableEffect(Unit) { onDispose { camera.attachPreview(null) } }

          // Po fotce ztlumit náhled – je jasné, že už se nemíří.
          if (done) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))

          // Rámeček na QR kód / doklad: bílý při hledání, limetkový, když kód vidí nebo je vyfoceno.
          val found = status == PhoneCameraPolicy.Status.QR_SEEN || done
          Box(
              Modifier.align(Alignment.Center)
                  .size(260.dp)
                  .border(
                      if (found) 8.dp else 4.dp,
                      if (found) MaterialTheme.colorScheme.primary else Color.White,
                      RoundedCornerShape(24.dp)))

          Column(
              Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
              verticalArrangement = Arrangement.SpaceBetween,
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
                status.text,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier.fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .padding(16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              // Dopis nebo faktura bez QR kódu: vyfotit hned, nečekat na konec hledání.
              if (waiting) {
                Button(
                    onClick = { camera.shootNow() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                ) {
                  Text("Vyfotit", style = MaterialTheme.typography.titleLarge)
                }
              }
              Button(
                  onClick = onCancel,
                  modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                  colors =
                      ButtonDefaults.buttonColors(
                          containerColor = Color.White,
                          contentColor = Color.Black,
                      ),
              ) {
                Text("Zrušit", style = MaterialTheme.typography.titleLarge)
              }
            }
          }
        }
  }
}

/** Vysvětlení před systémovým dotazem na oprávnění kamery (velké a česky). */
@Composable
fun CameraPermissionDialog(largeText: Boolean, onAllow: () -> Unit, onDismiss: () -> Unit) {
  IrisTheme(largeText = largeText) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(PhoneCameraPolicy.PERMISSION_TITLE, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(PhoneCameraPolicy.PERMISSION_TEXT, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
          Button(onClick = onAllow, modifier = Modifier.heightIn(min = 56.dp)) {
            Text("Povolit kameru", style = MaterialTheme.typography.titleMedium)
          }
        },
        dismissButton = {
          TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 56.dp)) {
            Text("Teď ne", style = MaterialTheme.typography.titleMedium)
          }
        },
    )
  }
}
