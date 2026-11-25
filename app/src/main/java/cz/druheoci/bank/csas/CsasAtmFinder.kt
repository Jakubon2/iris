package cz.druheoci.bank.csas

import android.util.Log
import cz.druheoci.core.Atm
import cz.druheoci.core.AtmFinder
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Nejbližší bankomat ČS (Public – Places API v3, jen `WEB-API-key`).
 *
 * 1. `GET /v3/places/atms` – celý seznam (~3 800 bankomatů s polohou, ~1,4 MB), cache 1 h.
 *    `/atms/within` v sandboxu ignoruje parametry (vrací pevně 2 bankomaty), proto vzdálenost
 *    počítáme sami (haversine).
 * 2. Pro 5 nejbližších `GET /v3/places/atms/{id}?detail=FULL` → `services[].flag` (FOR_BLIND_ATM)
 *    a `openingHours`. Sandbox vrací u detailu pořád stejný bankomat (id 392) – detail bereme jen,
 *    když `id` sedí.
 * 3. forBlind = true → nejbližší bankomat pro nevidomé mezi těmi pěti, jinak prostě nejbližší.
 */
class CsasAtmFinder(
    private val apiKey: String,
    private val sandbox: Boolean = true,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) : AtmFinder {
  private val mutex = Mutex()
  private var list: List<Listed>? = null
  private var loadedAt = 0L

  internal data class Listed(
      val id: Long,
      val name: String,
      val address: String,
      val city: String,
      val lat: Double,
      val lng: Double,
      val accessType: String?,
  )

  internal data class Detail(val id: Long, val forBlind: Boolean, val hours: Map<DayOfWeek, List<Pair<LocalTime, LocalTime>>>)

  override suspend fun nearest(lat: Double, lng: Double, forBlind: Boolean): Atm? {
    val all = load() ?: return null
    val candidates = all.map { it to distanceM(lat, lng, it.lat, it.lng) }.sortedBy { it.second }.take(CANDIDATES)
    if (candidates.isEmpty()) return null
    val details: List<Detail?> = coroutineScope {
      candidates.map { (a, _) -> async { withTimeoutOrNull(4_000) { detail(a.id) } } }.map { it.await() }
    }
    val atms =
        candidates.mapIndexed { i, (a, d) ->
          val det = details[i]
          val openNow = det?.hours?.takeIf { it.isNotEmpty() }?.let { isOpen(it, now()) }
          Atm(
              name = a.name,
              address = a.address,
              city = a.city,
              distanceM = d.roundToInt(),
              forBlind = det?.forBlind == true,
              openNow = openNow,
              hoursText = hoursText(a.accessType, det),
          )
        }
    return (if (forBlind) atms.firstOrNull { it.forBlind } else null) ?: atms.first()
  }

  private suspend fun load(): List<Listed>? =
      mutex.withLock {
        list?.takeIf { System.currentTimeMillis() - loadedAt < CACHE_MS }?.let { return it }
        try {
          val body = CsasPublicApi.get("${CsasPublicApi.base(sandbox)}/v3/places/atms", apiKey, 10_000)
          parseList(body).also {
            list = it
            loadedAt = System.currentTimeMillis()
            Log.i(TAG, "Bankomaty: ${it.size}")
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Bankomaty nedostupné: ${e.message}")
          list
        }
      }

  private suspend fun detail(id: Long): Detail? =
      try {
        parseDetail(CsasPublicApi.get("${CsasPublicApi.base(sandbox)}/v3/places/atms/$id?detail=FULL", apiKey, 4_000))
            ?.takeIf { it.id == id }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        null
      }

  /** Předem načíst seznam (při startu aplikace). */
  suspend fun warmUp(): Int = load()?.size ?: 0

  companion object {
    private const val TAG = "DruheOci"
    private const val CANDIDATES = 5
    private const val CACHE_MS = 60 * 60_000L

    internal fun distanceM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
      val r = 6_371_000.0
      val p1 = Math.toRadians(lat1)
      val p2 = Math.toRadians(lat2)
      val dp = p2 - p1
      val dl = Math.toRadians(lng2 - lng1)
      val h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
      return 2 * r * asin(sqrt(h))
    }

    internal fun parseList(body: String): List<Listed> {
      val items = JSONObject(body).optJSONArray("items") ?: return emptyList()
      val out = ArrayList<Listed>(items.length())
      for (i in 0 until items.length()) {
        val o = items.getJSONObject(i)
        val loc = o.optJSONObject("location") ?: continue
        out +=
            Listed(
                id = o.optLong("id"),
                name = o.optString("name").trim(),
                address = o.optString("address").trim(),
                city = o.optString("city").trim(),
                lat = loc.optDouble("lat"),
                lng = loc.optDouble("lng"),
                accessType = o.optString("accessType").takeIf { it.isNotBlank() },
            )
      }
      return out
    }

    internal fun parseDetail(body: String): Detail? {
      val o = JSONObject(body)
      if (!o.has("id")) return null
      val services = o.optJSONArray("services")
      var blind = false
      if (services != null) for (i in 0 until services.length()) if (services.getJSONObject(i).optString("flag") == "FOR_BLIND_ATM") blind = true
      val hours = mutableMapOf<DayOfWeek, List<Pair<LocalTime, LocalTime>>>()
      val oh = o.optJSONArray("openingHours")
      if (oh != null) {
        for (i in 0 until oh.length()) {
          val d = oh.getJSONObject(i)
          val day = runCatching { DayOfWeek.valueOf(d.optString("weekday")) }.getOrNull() ?: continue
          val ints = d.optJSONArray("intervals") ?: continue
          hours[day] =
              (0 until ints.length()).mapNotNull { j ->
                val it = ints.getJSONObject(j)
                val from = runCatching { LocalTime.parse(it.optString("from")) }.getOrNull()
                val to = runCatching { LocalTime.parse(it.optString("to")) }.getOrNull()
                if (from != null && to != null) from to to else null
              }
        }
      }
      return Detail(o.optLong("id"), blind, hours)
    }

    internal fun isOpen(hours: Map<DayOfWeek, List<Pair<LocalTime, LocalTime>>>, at: LocalDateTime): Boolean {
      val t = at.toLocalTime()
      return hours[at.dayOfWeek].orEmpty().any { (from, to) -> !t.isBefore(from) && (!t.isAfter(to) || to == LocalTime.of(23, 59)) }
    }

    /** „nonstop“, když je bankomat nepřetržitě, jinak text z accessType („denně 07:00–22:00“). */
    internal fun hoursText(accessType: String?, detail: Detail?): String? {
      val allDay =
          detail?.hours?.takeIf { it.size == 7 }?.values?.all { day ->
            day.any { it.first == LocalTime.MIDNIGHT && !it.second.isBefore(LocalTime.of(23, 59)) }
          } == true
      if (allDay) return "nonstop"
      val a = accessType?.trim() ?: return null
      if (a.equals("nepřetržitě", ignoreCase = true)) return "nonstop"
      return a.replace(Regex("(\\d{2}:\\d{2})-(\\d{2}:\\d{2})"), "$1–$2")
    }
  }
}
