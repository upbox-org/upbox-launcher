// upbox: JVM tests for ECB XML parsing, daily caching and currency conversion.
package app.upbox.search

import app.upbox.search.model.CurrencyConverter
import app.upbox.search.model.EcbRateCache
import app.upbox.search.model.EcbRates
import app.upbox.search.model.EcbRatesRepository
import app.upbox.search.model.EcbXmlParser
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EcbRatesTest {
    private val sampleXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <gesmes:Envelope xmlns:gesmes="http://www.gesmes.org/xml/2002-08-01"
            xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref">
          <gesmes:subject>Reference rates</gesmes:subject>
          <gesmes:Sender><gesmes:name>European Central Bank</gesmes:name></gesmes:Sender>
          <Cube>
            <Cube time='2024-01-02'>
              <Cube currency='USD' rate='1.0951'/>
              <Cube currency='GBP' rate='0.86370'/>
              <Cube currency='JPY' rate='155.43'/>
            </Cube>
          </Cube>
        </gesmes:Envelope>
    """.trimIndent()

    @Test
    fun parsesDateAndRatesFromEcbXml() {
        val rates = assertNotNull(EcbXmlParser.parse(sampleXml))
        assertEquals("2024-01-02", rates.date)
        assertEquals(BigDecimal("1.0951"), rates.rate("USD"))
        assertEquals(BigDecimal("0.86370"), rates.rate("GBP"))
        assertEquals(BigDecimal("155.43"), rates.rate("JPY"))
        assertEquals(BigDecimal.ONE, rates.rate("EUR"))
        assertFalse(rates.hasCurrency("CHF"))
    }

    @Test
    fun rejectsMalformedOrEmptyXml() {
        assertNull(EcbXmlParser.parse(""))
        assertNull(EcbXmlParser.parse("<html><body>not ecb</body></html>"))
        assertNull(EcbXmlParser.parse("<Cube time='2024-01-02'></Cube>"))
        assertNull(EcbXmlParser.parse("<Cube><Cube currency='USD' rate='1.1'/></Cube>"))
    }

    @Test
    fun fetchesAtMostOncePerDayAndUsesCache() {
        val dir = Files.createTempDirectory("upbox-ecb").toFile()
        try {
            val file = File(dir, "rates.json")
            var now = Instant.parse("2024-01-02T10:00:00Z").toEpochMilli()
            val repository = EcbRatesRepository(EcbRateCache(file)) { now }
            var fetches = 0
            val fetch: () -> String = {
                fetches++
                sampleXml
            }

            val first = assertNotNull(repository.rates(fetch))
            assertEquals("2024-01-02", first.date)
            assertEquals(1, fetches)

            val second = assertNotNull(repository.rates(fetch))
            assertEquals("2024-01-02", second.date)
            assertEquals(1, fetches)

            // A later UTC day fetches exactly one new response.
            now = Instant.parse("2024-01-03T08:00:00Z").toEpochMilli()
            val nextDayXml = sampleXml.replace("2024-01-02", "2024-01-03")
                .replace("1.0951", "1.1000")
            val third = assertNotNull(repository.rates { fetches++; nextDayXml })
            assertEquals("2024-01-03", third.date)
            assertEquals(BigDecimal("1.1000"), third.rate("USD"))
            assertEquals(2, fetches)
            assertNotNull(repository.rates { fetches++; nextDayXml })
            assertEquals(2, fetches)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun worksOfflineWithLastCachedRatesAndDoesNotHammerTheNetwork() {
        val dir = Files.createTempDirectory("upbox-ecb-offline").toFile()
        try {
            val file = File(dir, "rates.json")
            var now = Instant.parse("2024-01-02T10:00:00Z").toEpochMilli()
            val repository = EcbRatesRepository(EcbRateCache(file)) { now }
            assertNotNull(repository.rates { sampleXml })

            now = Instant.parse("2024-01-05T12:00:00Z").toEpochMilli()
            var failedFetches = 0
            val offline: () -> String? = {
                failedFetches++
                null
            }
            val cached = assertNotNull(repository.rates(offline))
            assertEquals("2024-01-02", cached.date)
            assertEquals(BigDecimal("1.0951"), cached.rate("USD"))
            assertEquals(1, failedFetches)

            // Same day after the failed attempt: no second network request.
            val cachedAgain = assertNotNull(repository.rates(offline))
            assertEquals("2024-01-02", cachedAgain.date)
            assertEquals(1, failedFetches)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aFailedFetchOnTheFirstDayIsOnlyAttemptedOncePerDay() {
        val dir = Files.createTempDirectory("upbox-ecb-fail").toFile()
        try {
            val file = File(dir, "rates.json")
            val now = Instant.parse("2024-01-02T10:00:00Z").toEpochMilli()
            val repository = EcbRatesRepository(EcbRateCache(file)) { now }
            var fetches = 0
            assertNull(
                repository.rates {
                    fetches++
                    throw IllegalStateException("offline")
                },
            )
            assertEquals(1, fetches)
            assertNull(repository.rates { fetches++; sampleXml })
            assertEquals(1, fetches)
            assertTrue(file.isFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun currencyConversionUsesEcbRatesAndShowsRateDate() {
        val rates = EcbRates(
            date = "2024-01-02",
            rates = mapOf(
                "USD" to BigDecimal("1.25"),
                "EUR" to BigDecimal.ONE,
            ),
        )
        val usdToEur = assertNotNull(CurrencyConverter.convert("20 USD in EUR", rates))
        assertEquals("16 EUR", usdToEur.result)
        assertTrue(usdToEur.subtitle.contains("2024-01-02"))

        val eurToUsd = assertNotNull(CurrencyConverter.convert("20 eur to usd", rates))
        assertEquals("25 USD", eurToUsd.result)

        assertNull(CurrencyConverter.convert("20 USD in CHF", rates))
        assertNull(CurrencyConverter.convert("5 mi in km", rates))
        assertFalse(CurrencyConverter.looksLikeCurrency("5 mi in km"))
        assertTrue(CurrencyConverter.looksLikeCurrency("20 USD in EUR"))
    }
}
