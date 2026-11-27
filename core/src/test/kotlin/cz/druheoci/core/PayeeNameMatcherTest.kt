package cz.druheoci.core

import cz.druheoci.core.NameMatch.CLOSE_MATCH
import cz.druheoci.core.NameMatch.MATCH
import cz.druheoci.core.NameMatch.NO_MATCH
import cz.druheoci.core.NameMatch.UNAVAILABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sada párů (jméno z QR, jméno v registru, očekávání), na které jsou naladěné prahy. Jména jsou smyšlená. */
class PayeeNameMatcherTest {
  private val cases: List<Triple<String, String, NameMatch>> =
      listOf(
          // --- stejný subjekt, jiný zápis → MATCH ---
          Triple("Energie Praha", "Energie Praha a.s.", MATCH),
          Triple("ENERGIE PRAHA", "Energie Praha, a. s.", MATCH),
          Triple("Energie Plus", "Energie Plus s.r.o.", MATCH),
          Triple("Instalatér Novák", "Instalatér Novák s.r.o.", MATCH),
          Triple("Instalater Novak", "Instalatér Novák", MATCH),
          Triple("Jan Novák", "Novák Jan", MATCH),
          Triple("Ing. Jan Novák", "Jan Novák", MATCH),
          Triple("MUDr. Petra Svobodová, Ph.D.", "Petra Svobodová", MATCH),
          Triple("Novák Jan", "Ing. Jan Novák, CSc.", MATCH),
          Triple("Pekárna U Mlýna s.r.o.", "PEKÁRNA U MLÝNA, spol. s r.o.", MATCH),
          Triple("Zelená zahrada z.s.", "Zelená zahrada, z. s.", MATCH),
          Triple("Nadační fond Evy Matějkové", "Nadační fond Evy Matějkové", MATCH),
          Triple("Autoservis Dvořák", "Autoservis Dvořák v.o.s.", MATCH),
          Triple("Kavárna Slunce", "Kavarna Slunce", MATCH),
          Triple("Marie Dvořáková", "Dvořáková Marie", MATCH),
          Triple("Tomáš Černý", "Tomas Cerny", MATCH),
          Triple("Vodárny Kladno", "Vodárny Kladno a.s.", MATCH),
          // překlepy
          Triple("Instalatér Novak", "Instalatér Novák s.r.o.", MATCH),
          Triple("Energie Praha", "Energie Prha a.s.", MATCH),
          Triple("Jan Novak", "Jan Nováck", MATCH),
          Triple("Pekarna U Mlyna", "Pekárna U Mlýna", MATCH),
          Triple("Svobodova Petra", "Petra Svobodová", MATCH),
          Triple("Kominictví Horák", "Kominictvi Horak s.r.o.", MATCH),
          Triple("Doc. MUDr. Eva Malá, Th.D.", "Eva Malá", MATCH),

          // --- zkrácené nebo podobné jméno → CLOSE_MATCH ---
          Triple("O2", "O2 Czech Republic a.s.", CLOSE_MATCH),
          Triple("Energie", "Energie Praha a.s.", CLOSE_MATCH),
          Triple("Novák", "Jan Novák", CLOSE_MATCH),
          Triple("Pekárna U Mlýna", "Pekárna U Mlýna Kladno s.r.o.", CLOSE_MATCH),
          Triple("Autoservis Dvořák", "Autoservis Petr Dvořák", CLOSE_MATCH),
          Triple("Vodárny", "Vodárny Kladno a.s.", CLOSE_MATCH),
          Triple("Kavárna Slunce Praha", "Kavárna Slunce", CLOSE_MATCH),
          Triple("Zelená zahrada", "Spolek Zelená zahrada z.s.", CLOSE_MATCH),
          Triple("Jana Nováková", "Jana Novákova-Dvořáková", CLOSE_MATCH),
          Triple("Kominictví Horák", "Kominictví Horák a syn", CLOSE_MATCH),

          // --- jiný subjekt → NO_MATCH ---
          Triple("Energie Plus", "Petr Kolář", NO_MATCH), // scénář FAKE_ENERGY
          Triple("Energie Praha", "Rychlé půjčky s.r.o.", NO_MATCH),
          Triple("Parkování Praha", "Martin Beneš", NO_MATCH),
          Triple("Instalatér Novák", "Jan Novotný", NO_MATCH),
          Triple("Jan Novák", "Petr Novák", NO_MATCH),
          Triple("Jan Novák", "Jana Nováková", NO_MATCH),
          Triple("Marie Dvořáková", "Marek Dvořák", NO_MATCH),
          Triple("Tomáš Černý", "Tomáš Černík", NO_MATCH),
          Triple("O2", "T-Mobile Czech Republic a.s.", NO_MATCH),
          Triple("Vodárny Kladno", "Vodárny Plzeň a.s.", NO_MATCH),
          Triple("Pekárna U Mlýna", "Kavárna U Mostu", NO_MATCH),
          Triple("Finanční úřad", "Jiří Malý", NO_MATCH),
          Triple("Policie ČR", "Investice Plus s.r.o.", NO_MATCH),
          Triple("Česká pošta", "Pavel Šimek", NO_MATCH),
          Triple("Charita Praha", "Lukáš Veselý", NO_MATCH),
          Triple("Nadační fond Evy Matějkové", "Nadační fond Pomoc dětem", NO_MATCH),
          Triple("Dopravní podnik", "Petra Horáková", NO_MATCH),
          // vydávání se za firmu: podobné, ale jiné
          Triple("Energie Praha", "Energie Prodej Plus s.r.o.", NO_MATCH),
          Triple("Česká spořitelna", "Česká spořitelní služba s.r.o.", NO_MATCH),
          Triple("Vodárny Kladno", "Vodní servis Kladno", NO_MATCH),
          Triple("Parkování Praha", "Parkovací služby s.r.o.", NO_MATCH),
          Triple("Autoservis Dvořák", "Autobazar Dvořáček", NO_MATCH),
          Triple("Kominictví Horák", "Komunální služby Hora", NO_MATCH),
          Triple("Instalatér Novák", "Instalace Nový s.r.o.", NO_MATCH),

          // --- chybí jméno → UNAVAILABLE ---
          Triple("", "Energie Praha a.s.", UNAVAILABLE),
          Triple("Energie Praha", "", UNAVAILABLE),
          Triple("s.r.o.", "Energie Praha a.s.", UNAVAILABLE),
      )

  @Test
  fun `vsechny pary v sade`() {
    val wrong =
        cases.mapNotNull { (qr, reg, expected) ->
          val got = PayeeNameMatcher.check(qr, reg).result
          if (got == expected) null
          else "„$qr“ × „$reg“: čekáno $expected, je $got (skóre %.3f)".format(PayeeNameMatcher.similarity(qr, reg))
        }
    assertTrue(wrong.isEmpty(), "Chybně zařazeno ${wrong.size}/${cases.size}:\n" + wrong.joinToString("\n"))
    assertTrue(cases.size >= 60, "sada má mít aspoň 60 párů, má ${cases.size}")
  }

  @Test
  fun `pri neshode se jmeno z registru nikdy nevraci`() {
    for ((qr, reg, _) in cases) {
      val c = PayeeNameMatcher.check(qr, reg)
      if (c.result != CLOSE_MATCH) assertNull(c.registeredName, "„$qr“ × „$reg“")
    }
  }

  @Test
  fun `blizka shoda vraci jmeno z registru`() {
    assertEquals("O2 Czech Republic a.s.", PayeeNameMatcher.check("O2", "O2 Czech Republic a.s.").registeredName)
  }

  @Test
  fun `normalizace odstrani tituly pravni formy a diakritiku`() {
    assertEquals(listOf("jan", "novak"), PayeeNameMatcher.tokens("Ing. Jan Novák, Ph.D."))
    assertEquals(listOf("energie", "praha"), PayeeNameMatcher.tokens("ENERGIE PRAHA, a. s."))
    assertEquals(listOf("mlyna", "pekarna", "u"), PayeeNameMatcher.tokens("Pekárna U Mlýna, spol. s r.o."))
  }
}
