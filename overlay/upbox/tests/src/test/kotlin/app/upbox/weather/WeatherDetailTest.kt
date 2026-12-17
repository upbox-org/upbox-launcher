// upbox: unit tests for the configurable bitweather detail row.
package app.upbox.weather

import app.upbox.weather.model.CompassSector
import app.upbox.weather.model.TextMeasurement
import app.upbox.weather.model.WeatherDetail
import app.upbox.weather.model.WeatherDetailLayoutPlanner
import app.upbox.weather.model.WeatherDetailMetric
import app.upbox.weather.model.WeatherDetailSettings
import app.upbox.weather.model.WeatherPrecip
import app.upbox.weather.model.WeatherSnapshotParser
import app.upbox.weather.model.WindUnit
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeatherDetailTest {
    private fun readStrings(path: String): Map<String, String> {
        val file = File(path)
        assertTrue(file.isFile, "missing $path")
        val text = file.readText()
        return Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)
            .associate { it.groupValues[1] to it.groupValues[2] }
    }

    private val englishStrings by lazy { readStrings("../res/values/strings.xml") }
    private val germanStrings by lazy { readStrings("../res/values-de/strings.xml") }

    private fun directionLabels(strings: Map<String, String>): List<String> =
        CompassSector.entries.map { strings.getValue(it.labelKey) }

    @Test
    fun compassSectorMapsBordersToTheNextSectorClockwise() {
        assertEquals(CompassSector.N, WeatherDetail.compassSector(0.0))
        assertEquals(CompassSector.N, WeatherDetail.compassSector(22.4))
        assertEquals(CompassSector.NE, WeatherDetail.compassSector(22.5))
        assertEquals(CompassSector.NE, WeatherDetail.compassSector(67.4))
        assertEquals(CompassSector.E, WeatherDetail.compassSector(67.5))
        assertEquals(CompassSector.E, WeatherDetail.compassSector(90.0))
        assertEquals(CompassSector.SE, WeatherDetail.compassSector(112.5))
        assertEquals(CompassSector.S, WeatherDetail.compassSector(180.0))
        assertEquals(CompassSector.SW, WeatherDetail.compassSector(225.0))
        assertEquals(CompassSector.W, WeatherDetail.compassSector(270.0))
        assertEquals(CompassSector.NW, WeatherDetail.compassSector(337.4))
        assertEquals(CompassSector.N, WeatherDetail.compassSector(337.5))
        assertEquals(CompassSector.N, WeatherDetail.compassSector(359.9))
        assertEquals(CompassSector.N, WeatherDetail.compassSector(360.0))
        assertEquals(CompassSector.N, WeatherDetail.compassSector(-22.5))
        assertEquals(CompassSector.NE, WeatherDetail.compassSector(-337.5))
    }

    @Test
    fun beaufortThresholdsMatchTheStandardKmhScale() {
        val expected = listOf(
            0.0 to 0,
            0.9 to 0,
            1.0 to 1,
            5.9 to 1,
            6.0 to 2,
            11.9 to 2,
            12.0 to 3,
            19.9 to 3,
            20.0 to 4,
            28.9 to 4,
            29.0 to 5,
            38.9 to 5,
            39.0 to 6,
            49.9 to 6,
            50.0 to 7,
            61.9 to 7,
            62.0 to 8,
            74.9 to 8,
            75.0 to 9,
            88.9 to 9,
            89.0 to 10,
            102.9 to 10,
            103.0 to 11,
            117.9 to 11,
            118.0 to 12,
            200.0 to 12,
        )
        for ((kmh, beaufort) in expected) {
            assertEquals(beaufort, WeatherDetail.beaufort(kmh), "$kmh km/h")
        }
        assertEquals(0, WeatherDetail.beaufort(-3.0))
        assertEquals(12, WeatherDetail.windSpeedValue(12.0, WindUnit.KMH))
        assertEquals(3, WeatherDetail.windSpeedValue(12.0, WindUnit.BEAUFORT))
    }

    @Test
    fun precipitationTextCoversDryStartsLaterOngoingAndHiddenTimes() {
        val dry = WeatherPrecip(probMax = 60, startsAt = null, endsAt = null, ongoing = false)
        assertEquals("60%", WeatherDetail.precipitationText(dry, is24Hour = true))

        val later = WeatherPrecip(
            probMax = 60,
            startsAt = "2026-12-17T15:00:00+01:00",
            endsAt = "2026-12-17T17:00:00+01:00",
            ongoing = false,
        )
        assertEquals("60% 15-17", WeatherDetail.precipitationText(later, is24Hour = true))
        assertEquals(
            "60% 3-5 PM",
            WeatherDetail.precipitationText(later, is24Hour = false, locale = Locale.US),
        )

        val morning = later.copy(
            startsAt = "2026-12-17T09:00:00+01:00",
            endsAt = "2026-12-17T11:00:00+01:00",
        )
        assertEquals("60% 09-11", WeatherDetail.precipitationText(morning, is24Hour = true))
        assertEquals(
            "60% 9-11 AM",
            WeatherDetail.precipitationText(morning, is24Hour = false, locale = Locale.US),
        )

        val crossingNoon = later.copy(
            startsAt = "2026-12-17T11:00:00+01:00",
            endsAt = "2026-12-17T13:00:00+01:00",
        )
        assertEquals(
            "60% 11 AM-1 PM",
            WeatherDetail.precipitationText(crossingNoon, is24Hour = false, locale = Locale.US),
        )

        val ongoing = WeatherPrecip(
            probMax = 60,
            startsAt = null,
            endsAt = "2026-12-17T17:00:00+01:00",
            ongoing = true,
        )
        assertEquals("60% -17", WeatherDetail.precipitationText(ongoing, is24Hour = true))
        assertEquals(
            "60% -5 PM",
            WeatherDetail.precipitationText(ongoing, is24Hour = false, locale = Locale.US),
        )

        val ongoingBeyondWindow = ongoing.copy(endsAt = null)
        assertEquals("60%", WeatherDetail.precipitationText(ongoingBeyondWindow, is24Hour = true))

        val openEndedLater = later.copy(endsAt = null)
        assertEquals("60% 15-", WeatherDetail.precipitationText(openEndedLater, is24Hour = true))

        assertEquals("--", WeatherDetail.precipitationText(null, is24Hour = true))
        assertEquals(
            "--",
            WeatherDetail.precipitationText(
                WeatherPrecip(probMax = null, startsAt = null, endsAt = null, ongoing = false),
                is24Hour = true,
            ),
        )
        assertEquals(
            "60%",
            WeatherDetail.precipitationText(
                WeatherPrecip(
                    probMax = 60,
                    startsAt = "not-a-date",
                    endsAt = null,
                    ongoing = false,
                ),
                is24Hour = true,
            ),
        )
    }

    @Test
    fun germanAndEnglishDirectionLabelsComeFromStringResources() {
        val english = directionLabels(englishStrings)
        val german = directionLabels(germanStrings)
        assertEquals(listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW"), english)
        assertEquals(listOf("N", "NO", "O", "SO", "S", "SW", "W", "NW"), german)
        assertEquals(8, CompassSector.entries.size)
        assertEquals(
            "NE 3",
            WeatherDetail.windText(45.0, 12.0, WindUnit.BEAUFORT, english),
        )
        assertEquals(
            "NO 3",
            WeatherDetail.windText(45.0, 12.0, WindUnit.BEAUFORT, german),
        )
        assertEquals(
            "O 12",
            WeatherDetail.windText(90.0, 12.4, WindUnit.KMH, german),
        )
        assertEquals("--", WeatherDetail.windText(null, 12.0, WindUnit.KMH, english))
        assertEquals("--", WeatherDetail.windText(90.0, null, WindUnit.KMH, english))
    }

    @Test
    fun slotDefaultsAreFourFixedMetricsPlusOptionalPressure() {
        val defaults = WeatherDetailSettings.defaults()
        assertTrue(defaults.enabled)
        assertEquals(
            listOf(
                WeatherDetailMetric.FEELS_LIKE,
                WeatherDetailMetric.HUMIDITY,
                WeatherDetailMetric.WIND,
                WeatherDetailMetric.PRECIPITATION,
                WeatherDetailMetric.PRESSURE,
            ),
            defaults.slots,
        )
        assertEquals(WindUnit.KMH, defaults.windUnit)
        assertEquals(4, WeatherDetailSettings.FIXED_SLOT_COUNT)
        assertEquals(5, WeatherDetailSettings.SLOT_COUNT)

        val fromMissing = WeatherDetailSettings.fromStored(
            enabled = true,
            slotKeys = emptyList(),
            windUnitKey = null,
        )
        assertEquals(defaults, fromMissing)

        val fromUnknown = WeatherDetailSettings.fromStored(
            enabled = false,
            slotKeys = listOf("uv", "bogus", "none"),
            windUnitKey = "knots",
        )
        assertEquals(
            listOf(
                WeatherDetailMetric.UV,
                WeatherDetailMetric.HUMIDITY,
                WeatherDetailMetric.NONE,
                WeatherDetailMetric.PRECIPITATION,
                WeatherDetailMetric.PRESSURE,
            ),
            fromUnknown.slots,
        )
        assertEquals(WindUnit.KMH, fromUnknown.windUnit)
        assertFalse(fromUnknown.enabled)
    }

    @Test
    fun fifthSlotIsShownOnlyWhenAllFiveFitTheWidth() {
        val texts = listOf("2", "81%", "N 12", "60% 15-17", "1013")
        val icons = List(5) { true }
        val measure: (String, Int) -> TextMeasurement = { text, px ->
            TextMeasurement(text.length * px.toFloat(), px.toFloat())
        }

        val wide = WeatherDetailLayoutPlanner.plan(
            slotTexts = texts,
            slotHasIcon = icons,
            fifthSlotActive = true,
            nativePx = 8,
            availableWidthPx = 1000,
            availableHeightPx = 80,
            gapPx = 4,
            measureText = measure,
        )
        assertEquals(5, wide.visibleSlots)
        assertEquals(16, wide.textSizePx)
        assertEquals(0, wide.textSizePx % 8)

        val narrow = WeatherDetailLayoutPlanner.plan(
            slotTexts = texts,
            slotHasIcon = icons,
            fifthSlotActive = true,
            nativePx = 8,
            availableWidthPx = 800,
            availableHeightPx = 80,
            gapPx = 4,
            measureText = measure,
        )
        assertEquals(4, narrow.visibleSlots)
        assertEquals(16, narrow.textSizePx)

        val fifthInactive = WeatherDetailLayoutPlanner.plan(
            slotTexts = texts,
            slotHasIcon = icons,
            fifthSlotActive = false,
            nativePx = 8,
            availableWidthPx = 1000,
            availableHeightPx = 80,
            gapPx = 4,
            measureText = measure,
        )
        assertEquals(4, fifthInactive.visibleSlots)
    }

    @Test
    fun snapshotWithoutNewKeysKeepsOldFieldsAndShowsPlaceholderDetailRow() {
        val oldJson = """
            {"version":1,"place":"Berlin","updatedAt":"2026-12-15T11:00:00Z","stale":false,
             "source":"open-meteo","unit":"C","current":{"temp":4,"condition":"CLOUDY","isDay":false},
             "daily":[
               {"date":"2026-12-15","max":6,"min":-1,"condition":"CLEAR"},
               {"date":"2026-12-16","max":5,"min":-2,"condition":"RAIN"},
               {"date":"2026-12-17","max":4,"min":-3,"condition":"SNOW"},
               {"date":"2026-12-18","max":3,"min":-4,"condition":"FOG"},
               {"date":"2026-12-19","max":2,"min":-5,"condition":"WIND"}
             ],"font":{"nativePx":8}}
        """.trimIndent()
        val snapshot = assertNotNull(WeatherSnapshotParser.parse(oldJson))
        assertEquals(4, snapshot.current.temp)
        assertEquals("CLOUDY", snapshot.current.condition)
        assertFalse(snapshot.current.isDay)
        assertNull(snapshot.current.feelsLike)
        assertNull(snapshot.current.humidity)
        assertNull(snapshot.current.windSpeedKmh)
        assertNull(snapshot.current.windDirDegrees)
        assertNull(snapshot.current.pressureHpa)
        assertNull(snapshot.current.uvIndex)
        assertNull(snapshot.precip)
        assertEquals(5, snapshot.daily.size)

        val contents = WeatherDetail.contents(
            snapshot = snapshot,
            settings = WeatherDetailSettings.defaults(),
            directionLabels = directionLabels(englishStrings),
            is24Hour = true,
            locale = Locale.US,
        )
        assertEquals(
            listOf(
                WeatherDetailMetric.FEELS_LIKE,
                WeatherDetailMetric.HUMIDITY,
                WeatherDetailMetric.WIND,
                WeatherDetailMetric.PRECIPITATION,
                WeatherDetailMetric.PRESSURE,
            ),
            contents.map { it.metric },
        )
        assertEquals(listOf("--", "--", "--", "--", "--"), contents.map { it.text })
        assertEquals(listOf("feels", "humidity", null, "precip", "pressure"), contents.map { it.iconName })
    }

    @Test
    fun snapshotWithNewKeysFormatsEveryDefaultMetric() {
        val json = """
            {"version":1,"place":"Berlin","updatedAt":"2026-12-17T02:30:00Z","stale":false,
             "source":"open-meteo","unit":"C","current":{"temp":4,"condition":"CLOUDY","isDay":false,
             "feelsLike":1,"humidity":89,"windSpeed":10.8,"windDir":195,"pressure":1015.4,"uv":0.0},
             "precip":{"probMax":60,"startsAt":"2026-12-17T15:00:00+01:00",
             "endsAt":"2026-12-17T17:00:00+01:00","ongoing":false},
             "daily":[
               {"date":"2026-12-17","max":6,"min":-1,"condition":"CLEAR"},
               {"date":"2026-12-18","max":5,"min":-2,"condition":"RAIN"},
               {"date":"2026-12-19","max":4,"min":-3,"condition":"SNOW"},
               {"date":"2026-12-20","max":3,"min":-4,"condition":"FOG"},
               {"date":"2026-12-21","max":2,"min":-5,"condition":"WIND"}
             ],"font":{"nativePx":8}}
        """.trimIndent()
        val snapshot = assertNotNull(WeatherSnapshotParser.parse(json))
        assertEquals(1, snapshot.current.feelsLike)
        assertEquals(89, snapshot.current.humidity)
        assertEquals(10.8, snapshot.current.windSpeedKmh)
        assertEquals(195, snapshot.current.windDirDegrees)
        assertEquals(1015.4, snapshot.current.pressureHpa)
        assertEquals(0.0, snapshot.current.uvIndex)
        val precip = assertNotNull(snapshot.precip)
        assertEquals(60, precip.probMax)
        assertEquals("2026-12-17T15:00:00+01:00", precip.startsAt)
        assertEquals("2026-12-17T17:00:00+01:00", precip.endsAt)
        assertFalse(precip.ongoing)

        val contents = WeatherDetail.contents(
            snapshot = snapshot,
            settings = WeatherDetailSettings.defaults(),
            directionLabels = directionLabels(englishStrings),
            is24Hour = true,
            locale = Locale.US,
        )
        assertEquals(listOf("1", "89%", "S 11", "60% 15-17", "1015"), contents.map { it.text })
        assertEquals(
            listOf("feels", "humidity", "wind_s", "precip", "pressure"),
            contents.map { it.iconName },
        )
    }
}
