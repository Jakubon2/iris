package cz.druheoci.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import cz.druheoci.ui.theme.LocalSemantic

/** Ikona podle druhu promluvy (ranní přehled, dopis, cenovka, nic nenalezeno). */
private fun spokenIcon(title: String): ImageVector {
  val t = title.lowercase()
  return when {
    "přehled" in t || "ráno" in t || "dobré" in t -> Icons.Filled.DateRange
    "dopis" in t || "dokument" in t -> Icons.Filled.Email
    "cen" in t || "měn" in t || "kurz" in t -> Icons.Filled.ShoppingCart
    "nic" in t || "nenaš" in t -> Icons.Filled.Search
    else -> Icons.Filled.Info
  }
}

/** Karta pro FlowState.Spoken: velký čitelný text toho, co aplikace řekla. */
@Composable
fun SpokenCard(title: String, text: String, dark: Boolean = false) {
  val container = if (dark) Color(0xFF16302D) else MaterialTheme.colorScheme.primaryContainer
  val content = if (dark) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
  Card(
      Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
      colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
      shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(spokenIcon(title), contentDescription = null, modifier = Modifier.size(32.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
      }
      Text(text, style = if (dark) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge)
    }
  }
}
