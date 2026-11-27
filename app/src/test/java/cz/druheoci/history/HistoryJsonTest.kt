package cz.druheoci.history

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryJsonTest {
  private val at = LocalDateTime.of(2026, 11, 27, 9, 12)

  @Test fun roundTripWithNewFields() {
    val events =
        listOf(
            HistoryEvent(
                EventType.STOPPED, at, 320_000, "Energie Plus", "4821", "Jméno nesedí s účtem",
                source = "QR", variableSymbol = "2611202601", message = "Záloha prosinec",
                riskLevel = "NAME_MISMATCH", neverPaidBefore = true),
            HistoryEvent(EventType.PAID, at.minusDays(1), 124_900, "O2", "7890", neverPaidBefore = false, riskLevel = "KNOWN"),
            HistoryEvent(EventType.BANK_QUESTION, at, detail = "Na účtu máte 23 400 Kč.", question = "kolik mám na účtu"),
            HistoryEvent(
                EventType.SCAM_TEXT, at, detail = "Zásilka čeká na doplacení.", domain = "bit.ly",
                reasons = listOf("SHORT_LINK", "URGENCY")),
            HistoryEvent(EventType.CANCELLED, at),
        )
    assertEquals(events, HistoryJson.decode(HistoryJson.encode(events)))
  }

  @Test fun oldFormatLoadsWithDefaults() {
    val old =
        """[{"type":"PAID","at":"2026-11-20T10:00","amount":124900,"label":"O2","last4":"7890","detail":null},
           {"type":"BANK_QUESTION","at":"2026-11-21T08:00","amount":null,"label":null,"last4":null,"detail":"Odpověď"}]"""
    val list = HistoryJson.decode(old)
    assertEquals(2, list.size)
    val paid = list[0]
    assertEquals(EventType.PAID, paid.type)
    assertEquals(124_900L, paid.amountMinor)
    assertEquals("7890", paid.accountLast4)
    assertNull(paid.detail)
    assertNull(paid.source)
    assertNull(paid.variableSymbol)
    assertNull(paid.riskLevel)
    assertNull(paid.neverPaidBefore)
    assertTrue(paid.reasons.isEmpty())
    assertNull(list[1].question)
    assertEquals("Odpověď", list[1].detail)
  }

  @Test fun brokenOrUnknownEntriesAreSkipped() {
    val json = """[{"type":"FUTURE_TYPE","at":"2026-11-20T10:00"},{"type":"PAID"},{"type":"CANCELLED","at":"2026-11-20T10:00"}]"""
    assertEquals(listOf(EventType.CANCELLED), HistoryJson.decode(json).map { it.type })
    assertTrue(HistoryJson.decode("nonsense").isEmpty())
    assertTrue(HistoryJson.decode(null).isEmpty())
  }

  @Test fun titlesNeverSayStrazce() {
    EventType.entries.forEach { assertFalse(it.title, it.title.contains("Strážce")) }
  }
}
