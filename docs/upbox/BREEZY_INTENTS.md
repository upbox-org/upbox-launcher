# Breezy Weather daily-forecast intent

This document records the Breezy Weather intent contract used by the
bitweather forecast day columns in Wobblechair. Source references are from a
read-only shallow clone of
`https://github.com/breezy-weather/breezy-weather` at commit
`fa39225469be79ae89aaa4929d7fb7a4a9c9c804` (2026-12-16, cloned to `/tmp` and
never committed to this repository). Paths below are relative to that
repository root.

## Manifest declaration

`app/src/main/AndroidManifest.xml`:

- Lines 107–135: `org.breezyweather.ui.main.MainActivity` is exported
  (`android:exported="true"`).
- Lines 118–126: an intent filter declares the actions
  `${applicationId}.Main`, `${applicationId}.ACTION_SHOW_ALERTS`,
  `${applicationId}.ACTION_SHOW_DAILY_FORECAST` and
  `${applicationId}.ACTION_MANAGEMENT` with category
  `android.intent.category.DEFAULT`. There is no data URI/path filter and no
  extra requirement in the manifest.
- `app/build.gradle.kts` lines 26 and 55: `applicationId = "org.breezyweather"`;
  the debug build type adds the suffix `.debug`. The action therefore is
  `org.breezyweather.ACTION_SHOW_DAILY_FORECAST` for the release package and
  `org.breezyweather.debug.ACTION_SHOW_DAILY_FORECAST` for the debug package.

## Activity handling and extras

`app/src/main/kotlin/org/breezyweather/ui/main/MainActivity.kt`:

- Line 123: `ACTION_MAIN = "${BuildConfig.APPLICATION_ID}.Main"`.
- Line 124:
  `KEY_MAIN_ACTIVITY_LOCATION_FORMATTED_ID = "MAIN_ACTIVITY_LOCATION_FORMATTED_ID"`.
- Line 130:
  `ACTION_SHOW_DAILY_FORECAST = "${BuildConfig.APPLICATION_ID}.ACTION_SHOW_DAILY_FORECAST"`.
- Line 132: `KEY_DAILY_INDEX = "DAILY_INDEX"`.
- Line 248 (`onCreate`) and lines 263–266 (`onNewIntent`) call
  `consumeIntentAction(...)`.
- Lines 743–759 (`consumeIntentAction`): for
  `ACTION_SHOW_DAILY_FORECAST` it reads
  - `KEY_MAIN_ACTIVITY_LOCATION_FORMATTED_ID` as a nullable `String` via
    `intent.getStringExtra(...)` (line 746), and
  - `DAILY_INDEX` as an `Int` via `intent.getIntExtra(KEY_DAILY_INDEX, 0)`
    (line 757; default `0` when the extra is missing).
  It then calls `IntentHelper.startDailyWeatherActivity(this, formattedId, index)`
  (line 758).

`app/src/main/kotlin/org/breezyweather/common/utils/helpers/IntentHelper.kt`:

- Lines 84–98 (`buildMainActivityShowDailyForecastIntent(location, index)`):
  builds `Intent(MainActivity.ACTION_SHOW_DAILY_FORECAST)` with
  `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TOP` and puts:
  - `MAIN_ACTIVITY_LOCATION_FORMATTED_ID` (`String?`, `location.formattedId`;
    nullable), and
  - `DAILY_INDEX` (`Int`, `index`).
- Lines 100–117 (`startDailyWeatherActivity`): starts `DetailsActivity` with
  `KEY_FORMATTED_LOCATION_ID = "FORMATTED_LOCATION_ID"` and, when `index` is
  non-null, `CURRENT_DAILY_INDEX = "CURRENT_DAILY_INDEX"` (`DetailsActivity.kt`
  line 41).

`app/src/main/kotlin/org/breezyweather/ui/details/DetailsViewModel.kt`:

- Lines 43–44 read `FORMATTED_LOCATION_ID` and `CURRENT_DAILY_INDEX`.
- Lines 93–103: `initialIndex` is the supplied `dailyIndex` if it is not
  `null`, not `-1`, and `< weather.dailyForecast.size`; otherwise it falls back
  to `weather.todayIndex ?: 0`.

`app/src/main/kotlin/org/breezyweather/ui/details/DetailsScreen.kt` lines
150–154: the details pager pages are `location.weather.dailyForecast` in list
order and `rememberPagerState(initialPage = detailsUiState.initialIndex)`.

`domain/src/main/kotlin/breezyweather/domain/weather/model/Weather.kt`:

- Lines 56–58: `todayIndex = dailyForecast.indexOfFirst { it.date.time > Date().time - 1.days }`.
- Lines 66–70: `dailyForecastStartingToday = dailyForecast.subList(todayIndex, dailyForecast.size)`.

### Meaning of `DAILY_INDEX`

- Name: `DAILY_INDEX` (`MainActivity.KEY_DAILY_INDEX`).
- Type: `Int` (`getIntExtra` / `putExtra(String, Int)`).
- Meaning: a **0-based index into the selected location's stored
  `weather.dailyForecast` list**, i.e. the full daily list, not a date, not an
  epoch timestamp and not the column position of a widget/forecast view.
  Index `0` is the first entry of `dailyForecast` (normally today, but it
  shifts whenever the stored list starts with an earlier/past entry).
  Breezy's own widgets map their "today first" display list by adding
  `todayIndex` to the column position (see below); Wobblechair maps a tapped
  column to this index by the column's **date** in the complete snapshot
  `daily` list, so `--` placeholder columns have no index and fire no intent.
- Omitted extra: `getIntExtra(..., 0)` returns `0`, so an action without the
  extra opens the default index (usually today).
- `MAIN_ACTIVITY_LOCATION_FORMATTED_ID` (String, optional): Breezy location
  `formattedId`. Wobblechair does not know that id and omits it; Breezy then
  falls back to its first location in `DetailsViewModel` (`formattedId` is
  null/empty → `locationRepository.getFirstLocation(...)`, lines 69–74).

## How Breezy's own widgets build the intent

`app/src/main/kotlin/org/breezyweather/remoteviews/presenters/AbstractRemoteViewsPresenter.kt`
lines 227–240 (`getDailyForecastPendingIntent`):

```kotlin
PendingIntent.getActivity(
    context,
    requestCode,
    IntentHelper.buildMainActivityShowDailyForecastIntent(location, index),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
)
```

So the widgets use `PendingIntent.getActivity` with a distinct request code per
column and the `ACTION_SHOW_DAILY_FORECAST` intent carrying
`DAILY_INDEX = index` and `MAIN_ACTIVITY_LOCATION_FORMATTED_ID`.

Widget callers compute the index from `weather.todayIndex`, never from a plain
column offset when today is not at index 0:

- `DayWeekWidgetIMP.kt` lines 125–135 display
  `weather.dailyForecastStartingToday`, and lines 481–527 build the five column
  intents with `val index = location.weather?.todayIndex ?: 0` and
  `index + 0`, `index + 1`, `index + 2`, `index + 3`, `index + 4`
  (request codes `Widgets.DAY_WEEK_PENDING_INTENT_CODE_DAILY_FORECAST_1..5`,
  `Widgets.kt` lines 42–46).
- `WeekWidgetIMP.kt` lines 115–130 display `dailyForecastStartingToday`, and
  lines 234–282 use the same `todayIndex ?: 0` plus `0..4` with
  `Widgets.WEEK_PENDING_INTENT_CODE_DAILY_FORECAST_1..5` (`Widgets.kt`
  lines 34–38).
- `ClockDayWeekWidgetIMP.kt` lines 196–208 display
  `dailyForecastStartingToday`, and lines 353–399 use `todayIndex ?: 0` plus
  `0..4` with `Widgets.CLOCK_DAY_WEEK_PENDING_INTENT_CODE_DAILY_FORECAST_1..5`
  (`Widgets.kt` lines 78–82).

## Wobblechair mapping

Wobblechair builds one `PendingIntent` per visible forecast column (distinct
request code per column, `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`) with action
`<package>.ACTION_SHOW_DAILY_FORECAST` and `DAILY_INDEX` set to the index of
that column's date in the complete snapshot `daily` list. Past days hidden by
`WeatherDailyFilter` therefore still occupy their real index; `--` placeholder
columns have no target and fire no intent. Target package order is
`org.breezyweather`, then `org.breezyweather.debug` if only that is installed;
if neither is installed the launcher shows a toast and starts nothing.

## Emulator verification

Verified on the `upbox-nogms` AVD (Android 16, API 36, German system locale)
with Breezy Weather v6.2.3 standard x86_64 release APK
(`breezy-weather-x86_64-v6.2.3_standard.apk` from GitHub Releases) installed as
`org.breezyweather` and added via first-run manual search for Berlin:

- bitweather 0.3.0 was granted `org.breezyweather.READ_PROVIDER` and refreshed;
  its snapshot had `source: "BREEZY"` with daily dates starting at the past day
  2026-12-16 (index 0), 2026-12-17 (index 1), 2026-12-18 (index 2),
  2026-12-19 (index 3), etc. Breezy's own details pager also contained the past
  day 2026-12-16 as index 0, followed by 17, 18, 19.
- The bitweather view hid 2026-12-16 and showed `Heute`, `Fr.`, `Sa.`, `So.`,
  `Mo.`; tapping `Fr.` opened Breezy on `Morg. 18 Dez` (Friday, 5° / 2.7°) and
  tapping `Sa.` opened Breezy on `Sa. 19 Dez` (Saturday, 6.1° / 4.1°).
- Screenshots:
  - `docs/upbox/screenshots/e-breezy-friday-column.png` — Breezy shows Friday,
    18 December (page `Morg. 18 Dez` selected).
  - `docs/upbox/screenshots/f-breezy-saturday-column.png` — Breezy shows
    Saturday, 19 December (page `Sa. 19 Dez` selected).
