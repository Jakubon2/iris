package cz.druheoci.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import cz.druheoci.glasses.GlassesIssue
import cz.druheoci.ui.GlassesIssueBanner
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Banner problému s brýlemi na Domů (v Robolectricu brýle žádný problém nehlásí, proto zvlášť). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h923dp-420dpi")
class GlassesBannerShots {
  @get:Rule val rule = createComposeRule()

  private fun banners(fontScale: Float, name: String) {
    rule.setContent {
      Themed(fontScale = fontScale) {
        Column(
            Modifier.background(MaterialTheme.colorScheme.background).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          GlassesIssueBanner(GlassesIssue.NOT_CONNECTED) {}
          GlassesIssueBanner(GlassesIssue.APP_UPDATE_REQUIRED) {}
          GlassesIssueBanner(GlassesIssue.BATTERY_LOW) {}
        }
      }
    }
    rule.shot(name)
  }

  @Test fun light() = banners(1f, "light_01d_domu_banner_bryle")

  @Test fun large() = banners(1.6f, "bigfont_01d_domu_banner_bryle")
}
