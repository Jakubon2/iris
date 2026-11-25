package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import java.io.File
import java.time.LocalDate
import kotlin.test.Test

/** Zapíše SPAYD payloady demo scénářů do build/payloads.txt (podklad pro tools/make_qr.py). */
class PrintPayloads {
  @Test
  fun write() {
    val out = File("build/payloads.txt")
    out.parentFile.mkdirs()
    out.writeText(
        DemoData.Scenario.entries.joinToString("\n", postfix = "\n") {
          "${it.name}\t${DemoData.payload(it, LocalDate.of(2026, 11, 25))}"
        })
  }
}
