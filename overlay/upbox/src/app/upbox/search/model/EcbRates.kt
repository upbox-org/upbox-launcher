// upbox: ECB euro reference rates parser, daily cache and currency conversion.
package app.upbox.search.model

import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONObject

data class EcbRates(
    val date: String,
    val rates: Map<String, BigDecimal>,
) {
    fun rate(code: String): BigDecimal? {
        val upper = code.uppercase(Locale.ROOT)
        if (upper == "EUR") return BigDecimal.ONE
        return rates[upper]
    }

    fun hasCurrency(code: String): Boolean = rate(code) != null
}

object EcbXmlParser {
    private val cubeRegex = Regex("""<\s*Cube\b([^>]*)>""", RegexOption.IGNORE_CASE)
    private val attributeRegex = Regex("""([A-Za-z]+)\s*=\s*["']([^"']*)["']""")

    fun parse(xml: String): EcbRates? {
        var date: String? = null
        val rates = LinkedHashMap<String, BigDecimal>()
        for (cube in cubeRegex.findAll(xml)) {
            val attributes = attributeRegex.findAll(cube.groupValues[1]).associate {
                it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2]
            }
            attributes["time"]?.trim()?.takeIf { it.isNotEmpty() }?.let { date = it }
            val currency = attributes["currency"]?.trim()?.uppercase(Locale.ROOT)
            val rate = attributes["rate"]?.trim()?.toBigDecimalOrNull()
            if (!currency.isNullOrEmpty() && rate != null && rate.signum() > 0) {
                rates[currency] = rate
            }
        }
        val parsedDate = date?.takeIf { it.isNotBlank() } ?: return null
        if (rates.isEmpty()) return null
        rates["EUR"] = BigDecimal.ONE
        return EcbRates(parsedDate, rates)
    }
}

data class EcbCacheSnapshot(
    val rates: EcbRates?,
    val attemptDay: String?,
)

/** JSON cache with the last successful rates and the last day a fetch was attempted. */
class EcbRateCache(private val file: File) {
    fun read(): EcbCacheSnapshot {
        if (!file.isFile) return EcbCacheSnapshot(null, null)
        return try {
            val root = JSONObject(file.readText())
            val attemptDay = root.optString("attemptDay").takeIf { it.isNotBlank() }
            val fetchedDay = root.optString("fetchedDay").takeIf { it.isNotBlank() }
            val date = root.optString("date").takeIf { it.isNotBlank() }
            val ratesObject = root.optJSONObject("rates")
            val snapshot = if (date != null && ratesObject != null) {
                val rates = LinkedHashMap<String, BigDecimal>()
                val keys = ratesObject.keys()
                while (keys.hasNext()) {
                    val code = keys.next()
                    ratesObject.optString(code).toBigDecimalOrNull()?.let { rates[code.uppercase(Locale.ROOT)] = it }
                }
                if (rates.isEmpty()) {
                    null
                } else {
                    rates["EUR"] = BigDecimal.ONE
                    EcbRates(date, rates)
                }
            } else {
                null
            }
            EcbCacheSnapshot(
                rates = snapshot,
                attemptDay = attemptDay ?: fetchedDay,
            )
        } catch (_: Throwable) {
            EcbCacheSnapshot(null, null)
        }
    }

    fun readFetchedDay(): String? {
        if (!file.isFile) return null
        return try {
            JSONObject(file.readText()).optString("fetchedDay").takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    fun markAttempt(day: String) {
        val next = mutableMapOf<String, Any?>()
        val existing = try {
            if (file.isFile) JSONObject(file.readText()) else null
        } catch (_: Throwable) {
            null
        }
        existing?.let { root ->
            root.keys().forEach { key -> next[key] = root.opt(key) }
        }
        next["attemptDay"] = day
        write(next)
    }

    fun write(rates: EcbRates, day: String) {
        val ratesObject = JSONObject()
        rates.rates.forEach { (code, value) -> ratesObject.put(code, value.toPlainString()) }
        write(
            mapOf(
                "attemptDay" to day,
                "fetchedDay" to day,
                "date" to rates.date,
                "rates" to ratesObject,
            ),
        )
    }

    private fun write(values: Map<String, Any?>) {
        file.parentFile?.mkdirs()
        val json = JSONObject(values).toString()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(file)) {
            file.writeText(json)
            tmp.delete()
        }
    }
}

class EcbRatesRepository(
    private val cache: EcbRateCache,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    /**
     * Returns today's cached rates when they were already fetched today. Otherwise tries [fetch]
     * at most once per UTC day and falls back to the last cached rates when offline or invalid.
     */
    fun rates(fetch: () -> String?): EcbRates? {
        val now = nowMs()
        val today = utcDay(now)
        val cached = cache.read()
        val fetchedDay = cache.readFetchedDay()
        if (cached.rates != null && fetchedDay == today) return cached.rates
        if (cached.attemptDay == today) return cached.rates
        cache.markAttempt(today)
        val xml = try {
            fetch()
        } catch (_: Throwable) {
            null
        }
        val parsed = xml?.let(EcbXmlParser::parse)
        if (parsed != null) {
            cache.write(parsed, today)
            return parsed
        }
        return cached.rates
    }

    companion object {
        fun utcDay(epochMs: Long): String {
            val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            format.timeZone = TimeZone.getTimeZone("UTC")
            return format.format(Date(epochMs))
        }
    }
}

data class CurrencyQuery(val amount: BigDecimal, val from: String, val to: String)

object CurrencyConverter {
    fun parse(query: String): CurrencyQuery? {
        val (units, amount) = QueryParser.parse(query) ?: return null
        val from = units[0].uppercase(Locale.ROOT)
        val to = units[1].uppercase(Locale.ROOT)
        if (!from.matches(Regex("[A-Z]{3}")) || !to.matches(Regex("[A-Z]{3}"))) return null
        return CurrencyQuery(amount, from, to)
    }

    fun looksLikeCurrency(query: String): Boolean = parse(query) != null

    fun convert(query: String, rates: EcbRates): ConversionAnswer? {
        val parsed = parse(query) ?: return null
        val fromRate = rates.rate(parsed.from) ?: return null
        val toRate = rates.rate(parsed.to) ?: return null
        if (fromRate.signum() <= 0 || toRate.signum() <= 0) return null
        val value = parsed.amount
            .divide(fromRate, MathContext(16))
            .multiply(toRate)
        val result = "${Formatting.decimal(value)} ${parsed.to}"
        return ConversionAnswer(
            result = result,
            subtitle = "${query.trim()} · ECB ${rates.date}",
        )
    }
}
