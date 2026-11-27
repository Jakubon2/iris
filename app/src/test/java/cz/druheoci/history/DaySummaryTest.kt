package cz.druheoci.history

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DaySummaryTest {
  private val today = LocalDate.of(2026, 11, 27)
  private val at = LocalDateTime.of(2026, 11, 27, 9, 0)

  private fun ev(t: EventType, a: LocalDateTime = at) = HistoryEvent(t, a)

  @Test fun empty() {
    assertEquals("Dnes zatím nic.", DaySummary.sentence(emptyList(), today))
    // Včerejší platby a dotazy na banku se nepočítají.
    assertEquals("Dnes zatím nic.", DaySummary.sentence(listOf(ev(EventType.PAID, at.minusDays(1)), ev(EventType.BANK_QUESTION)), today))
  }

  @Test fun forms() {
    assertEquals("Dnes Iris ověřila 1 platbu.", DaySummary.sentence(listOf(ev(EventType.PAID)), today))
    assertEquals("Dnes Iris ověřila 3 platby.", DaySummary.sentence(List(3) { ev(EventType.PAID) }, today))
    assertEquals("Dnes Iris ověřila 5 plateb.", DaySummary.sentence(List(5) { ev(EventType.CANCELLED) }, today))
  }

  @Test fun stoppedNotCountedTwiceWithReport() {
    val e = listOf(ev(EventType.PAID), ev(EventType.STOPPED), ev(EventType.REPORTED))
    assertEquals("Dnes Iris ověřila 2 platby a 1 zastavila.", DaySummary.sentence(e, today))
  }

  @Test fun scamText() {
    assertEquals("Dnes Iris upozornila na 1 podezřelou zprávu.", DaySummary.sentence(listOf(ev(EventType.SCAM_TEXT)), today))
    val e = listOf(ev(EventType.PAID), ev(EventType.SCAM_TEXT), ev(EventType.SCAM_TEXT))
    assertEquals("Dnes Iris ověřila 1 platbu a upozornila na 2 podezřelé zprávy.", DaySummary.sentence(e, today))
    val f = listOf(ev(EventType.PAID), ev(EventType.DUPLICATE), ev(EventType.SCAM_TEXT))
    assertEquals("Dnes Iris ověřila 2 platby a 1 zastavila, upozornila na 1 podezřelou zprávu.", DaySummary.sentence(f, today))
  }
}
