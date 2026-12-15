// upbox: offline unit conversion and ECB currency conversion for search.
// Android-free so the JVM tests can exercise the parser and all dimensions.
package app.upbox.search.model

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

enum class Dimension { LENGTH, MASS, VOLUME, TEMPERATURE, SPEED, AREA, DATA }

data class ConversionAnswer(
    val result: String,
    val subtitle: String,
)

private data class UnitDef(
    val symbol: String,
    val dimension: Dimension,
    val factor: BigDecimal? = null,
)

private fun unit(
    symbol: String,
    dimension: Dimension,
    factor: String,
    vararg aliases: String,
): Pair<List<String>, UnitDef> {
    val names = (listOf(symbol) + aliases).map { it.lowercase(Locale.ROOT) }
    return names to UnitDef(symbol, dimension, BigDecimal(factor))
}

private val UNIT_TABLE: Map<String, UnitDef> = buildMap {
    fun add(entry: Pair<List<String>, UnitDef>) {
        val def = entry.second
        entry.first.forEach { name -> put(name, def) }
    }

    // Length, base meter.
    add(unit("mm", Dimension.LENGTH, "0.001", "millimeter", "millimeters", "millimetre", "millimetres"))
    add(unit("cm", Dimension.LENGTH, "0.01", "centimeter", "centimeters", "centimetre", "centimetres"))
    add(unit("m", Dimension.LENGTH, "1", "meter", "meters", "metre", "metres"))
    add(unit("km", Dimension.LENGTH, "1000", "kilometer", "kilometers", "kilometre", "kilometres"))
    add(unit("in", Dimension.LENGTH, "0.0254", "inch", "inches"))
    add(unit("ft", Dimension.LENGTH, "0.3048", "foot", "feet"))
    add(unit("yd", Dimension.LENGTH, "0.9144", "yard", "yards"))
    add(unit("mi", Dimension.LENGTH, "1609.344", "mile", "miles"))
    add(unit("nmi", Dimension.LENGTH, "1852", "nauticalmile", "nauticalmiles"))

    // Mass, base kilogram.
    add(unit("mg", Dimension.MASS, "0.000001", "milligram", "milligrams"))
    add(unit("g", Dimension.MASS, "0.001", "gram", "grams"))
    add(unit("kg", Dimension.MASS, "1", "kilogram", "kilograms"))
    add(unit("t", Dimension.MASS, "1000", "tonne", "tonnes", "metricton", "metrictons"))
    add(unit("oz", Dimension.MASS, "0.028349523125", "ounce", "ounces"))
    add(unit("lb", Dimension.MASS, "0.45359237", "lbs", "pound", "pounds"))
    add(unit("st", Dimension.MASS, "6.35029318", "stone", "stones"))

    // Volume, base liter.
    add(unit("ml", Dimension.VOLUME, "0.001", "milliliter", "milliliters", "millilitre", "millilitres"))
    add(unit("l", Dimension.VOLUME, "1", "liter", "liters", "litre", "litres"))
    add(unit("m3", Dimension.VOLUME, "1000", "cubicmeter", "cubicmeters"))
    add(unit("cm3", Dimension.VOLUME, "0.001", "cubiccentimeter", "cubiccentimeters"))
    add(unit("gal", Dimension.VOLUME, "3.785411784", "gallon", "gallons"))
    add(unit("qt", Dimension.VOLUME, "0.946352946", "quart", "quarts"))
    add(unit("pt", Dimension.VOLUME, "0.473176473", "pint", "pints"))
    add(unit("cup", Dimension.VOLUME, "0.2365882365", "cups"))
    add(unit("tbsp", Dimension.VOLUME, "0.014786764781", "tablespoon", "tablespoons"))
    add(unit("tsp", Dimension.VOLUME, "0.004928921594", "teaspoon", "teaspoons"))

    // Speed, base km/h.
    add(unit("m/s", Dimension.SPEED, "3.6", "mps", "meterspersecond", "metrespersecond"))
    add(unit("km/h", Dimension.SPEED, "1", "kmh", "kph", "kilometersperhour", "kilometresperhour"))
    add(unit("mph", Dimension.SPEED, "1.609344", "milesperhour"))
    add(unit("kn", Dimension.SPEED, "1.852", "kt", "knot", "knots"))
    add(unit("ft/s", Dimension.SPEED, "1.09728", "fps", "feetpersecond"))

    // Area, base square meter.
    add(unit("mm2", Dimension.AREA, "0.000001", "sqmm", "squaremillimeter", "squaremillimeters"))
    add(unit("cm2", Dimension.AREA, "0.0001", "sqcm", "squarecentimeter", "squarecentimeters"))
    add(unit("m2", Dimension.AREA, "1", "sqm", "squaremeter", "squaremeters", "squaremetre", "squaremetres"))
    add(unit("km2", Dimension.AREA, "1000000", "sqkm", "squarekilometer", "squarekilometers"))
    add(unit("ha", Dimension.AREA, "10000", "hectare", "hectares"))
    add(unit("acre", Dimension.AREA, "4046.8564224", "acres"))
    add(unit("ft2", Dimension.AREA, "0.09290304", "sqft", "squarefoot", "squarefeet"))
    add(unit("in2", Dimension.AREA, "0.00064516", "sqin", "squareinch", "squareinches"))
    add(unit("yd2", Dimension.AREA, "0.83612736", "sqyd", "squareyard", "squareyards"))
    add(unit("mi2", Dimension.AREA, "2589988.110336", "sqmi", "squaremile", "squaremiles"))

    // Data size, base byte (decimal KB/MB/GB, binary KiB/MiB/GiB).
    add(unit("bit", Dimension.DATA, "0.125", "bits"))
    add(unit("B", Dimension.DATA, "1", "b", "byte", "bytes"))
    add(unit("KB", Dimension.DATA, "1000", "kb", "kilobyte", "kilobytes"))
    add(unit("MB", Dimension.DATA, "1000000", "mb", "megabyte", "megabytes"))
    add(unit("GB", Dimension.DATA, "1000000000", "gb", "gigabyte", "gigabytes"))
    add(unit("TB", Dimension.DATA, "1000000000000", "tb", "terabyte", "terabytes"))
    add(unit("PB", Dimension.DATA, "1000000000000000", "pb", "petabyte", "petabytes"))
    add(unit("KiB", Dimension.DATA, "1024", "kib", "kibibyte", "kibibytes"))
    add(unit("MiB", Dimension.DATA, "1048576", "mib", "mebibyte", "mebibytes"))
    add(unit("GiB", Dimension.DATA, "1073741824", "gib", "gibibyte", "gibibytes"))
    add(unit("TiB", Dimension.DATA, "1099511627776", "tib", "tebibyte", "tebibytes"))
    add(unit("PiB", Dimension.DATA, "1125899906842624", "pib", "pebibyte", "pebibytes"))
}

private val TEMPERATURE_UNITS = mapOf(
    "c" to "C",
    "°c" to "C",
    "celsius" to "C",
    "f" to "F",
    "°f" to "F",
    "fahrenheit" to "F",
    "k" to "K",
    "kelvin" to "K",
)

object QueryParser {
    private val pattern = Regex(
        """^\s*([+-]?(?:\d+(?:[.,]\d+)?|[.,]\d+))\s*([a-zA-Zµ°²³0-9/]+)\s+(?:in|to|->|=)\s+([a-zA-Zµ°²³0-9/]+)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(query: String): Pair<List<String>, BigDecimal>? {
        val match = pattern.matchEntire(query) ?: return null
        val amount = match.groupValues[1].replace(',', '.').toBigDecimalOrNull() ?: return null
        val from = match.groupValues[2].lowercase(Locale.ROOT)
        val to = match.groupValues[3].lowercase(Locale.ROOT)
        return listOf(from, to) to amount
    }
}

object Formatting {
    fun decimal(value: BigDecimal, maxFraction: Int = 6): String {
        val rounded = value.setScale(maxFraction, RoundingMode.HALF_UP).stripTrailingZeros()
        val plain = rounded.toPlainString()
        return if (plain == "-0") "0" else plain
    }
}

object UnitConverter {
    fun convert(query: String): ConversionAnswer? {
        val (units, amount) = QueryParser.parse(query) ?: return null
        val (fromName, toName) = units
        val fromTemp = TEMPERATURE_UNITS[fromName]
        val toTemp = TEMPERATURE_UNITS[toName]
        if (fromTemp != null || toTemp != null) {
            if (fromTemp == null || toTemp == null) return null
            val result = convertTemperature(amount, fromTemp, toTemp)
            return ConversionAnswer(
                result = "${Formatting.decimal(result)} $toTemp",
                subtitle = query.trim(),
            )
        }
        val from = UNIT_TABLE[fromName] ?: return null
        val to = UNIT_TABLE[toName] ?: return null
        if (from.dimension != to.dimension) return null
        val fromFactor = from.factor ?: return null
        val toFactor = to.factor ?: return null
        if (toFactor.signum() == 0) return null
        val result = amount.multiply(fromFactor).divide(toFactor, MathContext(16))
        return ConversionAnswer(
            result = "${Formatting.decimal(result)} ${to.symbol}",
            subtitle = query.trim(),
        )
    }

    private fun convertTemperature(amount: BigDecimal, from: String, to: String): BigDecimal {
        if (from == to) return amount
        val celsius = when (from) {
            "C" -> amount
            "F" -> amount.subtract(BigDecimal("32")).multiply(BigDecimal(5)).divide(BigDecimal(9), MathContext(16))
            "K" -> amount.subtract(BigDecimal("273.15"))
            else -> amount
        }
        return when (to) {
            "C" -> celsius
            "F" -> celsius.multiply(BigDecimal(9)).divide(BigDecimal(5), MathContext(16)).add(BigDecimal("32"))
            "K" -> celsius.add(BigDecimal("273.15"))
            else -> celsius
        }
    }
}
