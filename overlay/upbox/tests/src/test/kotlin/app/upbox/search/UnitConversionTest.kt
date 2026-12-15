// upbox: JVM tests for the unit conversion parser and all supported dimensions.
package app.upbox.search

import app.upbox.search.model.UnitConverter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UnitConversionTest {
    private fun convert(query: String): String? = UnitConverter.convert(query)?.result

    @Test
    fun milesToKilometersMatchesTheAcceptanceExample() {
        val answer = assertNotNull(UnitConverter.convert("5 mi in km"))
        assertEquals("8.04672 km", answer.result)
        assertEquals("5 mi in km", answer.subtitle)
    }

    @Test
    fun lengthMassVolumeSpeedAndAreaConvert() {
        assertEquals("1609.344 m", convert("1 mi to m"))
        assertEquals("2.204623 lb", convert("1 kg in lb"))
        assertEquals("1000 ml", convert("1 l in ml"))
        assertEquals("36 km/h", convert("10 m/s in km/h"))
        assertEquals("10.76391 ft2", convert("1 m2 in ft2"))
        assertEquals("0.5 ha", convert("5000 m2 in ha"))
    }

    @Test
    fun temperatureUsesAffineOffsets() {
        assertEquals("212 F", convert("100 c in f"))
        assertEquals("0 C", convert("32 F in C"))
        assertEquals("273.15 K", convert("0 °C in kelvin"))
        assertEquals("-40 F", convert("-40 C in F"))
    }

    @Test
    fun dataSizeSupportsDecimalAndBinaryUnits() {
        assertEquals("1000 MB", convert("1 GB in MB"))
        assertEquals("1 GiB", convert("1024 MiB in GiB"))
        assertEquals("8 bit", convert("1 byte in bits"))
    }

    @Test
    fun commaDecimalsAliasesAndQueriesWithoutSpaceAreAccepted() {
        assertEquals("8.04672 km", convert("5mi in kilometers"))
        assertEquals("5.5 km", convert("5500 m in km"))
        assertEquals("3.106856 mi", convert("5 km to miles"))
        assertEquals("5.5 m", convert("5,5 m in m"))
    }

    @Test
    fun invalidMismatchedAndCurrencyQueriesAreNotUnitConversions() {
        assertNull(UnitConverter.convert("hello in km"))
        assertNull(UnitConverter.convert("5 mi in kg"))
        assertNull(UnitConverter.convert("20 USD in EUR"))
        assertNull(UnitConverter.convert("5 mi"))
    }
}
