// upbox: native-View bitweather Smartspace (real TextViews, provider font, pixel icons, clock/observer).
package app.upbox.weather

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.upbox.weather.model.BreezyForecastIntents
import app.upbox.weather.model.BreezyForecastTarget
import app.upbox.weather.model.TextMeasurement
import app.upbox.weather.model.WeatherDailyFilter
import app.upbox.weather.model.WeatherLabels
import app.upbox.weather.model.WeatherSnapshotV1
import app.upbox.weather.model.WeatherTextSizing
import com.android.launcher3.R
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class BitweatherSmartspaceView(
    context: Context,
    private val initialSnapshot: WeatherSnapshotV1? = null,
) : LinearLayout(context) {

    private val staleColor = 0xFFFFD166.toInt()
    private val shadowColor = 0xCC000000.toInt()
    private val gapPx = (resources.displayMetrics.density * 2f).toInt().coerceAtLeast(1)

    private val clockView = TextView(context)
    private val staleView = TextView(context)
    private val currentIconView = PixelIconView(context)
    private val dateView = TextView(context)
    private val placeView = TextView(context)
    private val forecastColumns = List(FORECAST_COLUMNS) { ForecastColumn(context) }

    private var snapshot: WeatherSnapshotV1? = null
    private var snapshotIcons: List<Bitmap?> = emptyList()
    private val renderedIcons = arrayOfNulls<Bitmap>(FORECAST_COLUMNS)
    private var lastLocalDate: LocalDate? = null
    private var typeface: Typeface = Typeface.MONOSPACE
    private var nativePx = 8
    private var stale = false
    private var staleText = ""
    private var clockText = ""
    private var dateText = ""
    private var placeText = ""
    private var locale: Locale = resources.configuration.locales[0]
    private var resourcesContext: Context = context
    private var contentRevision = 0
    private var lastSizedWidth = -1
    private var lastSizedHeight = -1
    private var lastSizedRevision = -1
    private var lastSizedNativePx = -1
    private var loadExecutor: ExecutorService? = null
    private var loadGeneration = 0

    private val measurePaint = Paint().apply {
        isAntiAlias = false
        isDither = false
        isSubpixelText = false
    }

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_TIME_TICK -> {
                    val now = System.currentTimeMillis()
                    val previousDate = lastLocalDate
                    val today = WeatherDailyFilter.localDate(now)
                    updateClockAndDate(now)
                    // Re-evaluate forecast columns when midnight passes without a system time change.
                    if (today != previousDate) reloadFromProvider()
                }
                Intent.ACTION_DATE_CHANGED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                -> {
                    updateClockAndDate(System.currentTimeMillis())
                    reloadFromProvider()
                }
                Intent.ACTION_LOCALE_CHANGED -> applyConfiguration(resources.configuration)
            }
        }
    }

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            reloadFromProvider()
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            reloadFromProvider()
        }
    }

    init {
        orientation = VERTICAL
        setPadding(0, 0, 0, 0)
        setBackgroundColor(Color.TRANSPARENT)
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES

        buildRow1()
        buildRow2()
        buildRow3()
        styleTextView(clockView, Gravity.START or Gravity.CENTER_VERTICAL)
        styleTextView(staleView, Gravity.CENTER_VERTICAL)
        staleView.setTextColor(staleColor)
        styleTextView(dateView, Gravity.START or Gravity.CENTER_VERTICAL)
        styleTextView(placeView, Gravity.END or Gravity.CENTER_VERTICAL)
        forecastColumns.forEach { column ->
            styleTextView(column.labelView, Gravity.CENTER)
            styleTextView(column.tempView, Gravity.CENTER)
        }

        clockView.setOnClickListener { UpboxBitweather.openClock(context) }
        dateView.setOnClickListener { UpboxBitweather.openCalendar(context) }
        currentIconView.setOnClickListener { UpboxBitweather.openWeather(context) }
        placeView.setOnClickListener { UpboxBitweather.openWeather(context) }
        forecastRow.setOnClickListener { UpboxBitweather.openWeather(context) }
        forecastColumns.forEach { column ->
            val listener = View.OnClickListener { openDailyForecast(column) }
            column.setOnClickListener(listener)
            column.labelView.setOnClickListener(listener)
            column.iconView.setOnClickListener(listener)
            column.tempView.setOnClickListener(listener)
        }

        forecastColumns.forEach { column ->
            column.labelView.text = PLACEHOLDER
            column.tempView.text = PLACEHOLDER
        }
        typeface = UpboxBitweather.typeface(context) ?: Typeface.MONOSPACE
        applyTypeface()
        staleView.visibility = GONE
        updateClockAndDate(System.currentTimeMillis())
        initialSnapshot?.let { snap ->
            applySnapshot(snap, typeface, null, emptyList(), System.currentTimeMillis())
        }
    }

    private lateinit var forecastRow: LinearLayout

    private fun openDailyForecast(column: ForecastColumn) {
        val target = column.dailyTarget ?: return
        UpboxBitweather.sendDailyForecast(context, target, column.dailyPendingIntent)
    }

    private fun buildRow1() {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        clockView.apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, 0)
        }
        staleView.apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            maxLines = 1
            isSingleLine = true
            setPadding(gapPx, 0, gapPx, 0)
        }
        currentIconView.apply {
            layoutParams = LayoutParams(16, 16)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(clockView)
        row.addView(staleView)
        row.addView(currentIconView)
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, 0, 34f))
    }

    private fun buildRow2() {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dateView.apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, gapPx, 0)
        }
        placeView.apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(gapPx, 0, 0, 0)
        }
        row.addView(dateView)
        row.addView(placeView)
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, 0, 24f))
    }

    private fun buildRow3() {
        forecastRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        forecastColumns.forEach { column ->
            column.apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, 0, 0, 0)
                labelView.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
                iconView.layoutParams = LayoutParams(16, 16)
                iconView.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                tempView.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
                addView(labelView)
                addView(iconView)
                addView(tempView)
            }
            forecastRow.addView(column, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(forecastRow, LayoutParams(LayoutParams.MATCH_PARENT, 0, 42f))
    }

    private fun styleTextView(view: TextView, gravity: Int) {
        view.typeface = typeface
        view.setTextColor(Color.WHITE)
        view.setShadowLayer(1f, 1f, 1f, shadowColor)
        view.includeFontPadding = false
        view.gravity = gravity
        view.maxLines = 1
        view.isSingleLine = true
        view.ellipsize = TextUtils.TruncateAt.END
        view.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun applyTypeface() {
        val views = ArrayList<TextView>()
        views.add(clockView)
        views.add(staleView)
        views.add(dateView)
        views.add(placeView)
        forecastColumns.forEach {
            views.add(it.labelView)
            views.add(it.tempView)
        }
        views.forEach { it.typeface = typeface }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED) // TIME_SET
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(timeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(timeReceiver, filter)
        }
        context.contentResolver.registerContentObserver(
            UpboxBitweather.BASE_URI,
            true,
            contentObserver,
        )
        updateClockAndDate(System.currentTimeMillis())
        reloadFromProvider()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyConfiguration(newConfig)
    }

    override fun onDetachedFromWindow() {
        loadGeneration++
        loadExecutor?.shutdownNow()
        loadExecutor = null
        runCatching { context.unregisterReceiver(timeReceiver) }
        runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
        super.onDetachedFromWindow()
    }

    private fun reloadFromProvider() {
        val appContext = context.applicationContext
        val generation = ++loadGeneration
        val executor = loadExecutor ?: Executors.newSingleThreadExecutor().also { loadExecutor = it }
        executor.execute {
            val snap = UpboxBitweather.readSnapshot(appContext) ?: return@execute
            val face = UpboxBitweather.typeface(appContext)
            val variant = if (snap.current.isDay) "day" else "night"
            val current = UpboxBitweather.icon(appContext, snap.current.condition, variant)
            // Load icons for every cached day: filtering may skip yesterday's entry, so the
            // fifth visible column can come from further down the snapshot.
            val dailyIcons = snap.daily.map {
                UpboxBitweather.icon(appContext, it.condition, "day")
            }
            post {
                if (generation == loadGeneration && isAttachedToWindow) {
                    applySnapshot(snap, face, current, dailyIcons, System.currentTimeMillis())
                }
            }
        }
    }

    private fun applySnapshot(
        snap: WeatherSnapshotV1,
        face: Typeface?,
        currentIcon: Bitmap?,
        dailyIcons: List<Bitmap?>,
        nowMillis: Long,
    ) {
        snapshot = snap
        nativePx = snap.font.nativePx.coerceAtLeast(1)
        typeface = face ?: Typeface.MONOSPACE
        applyTypeface()

        val newPlace = "${snap.place.trim().ifEmpty { "—" }} ${snap.current.temp}°"
        if (placeText != newPlace) {
            placeText = newPlace
            placeView.text = newPlace
        }
        stale = snap.stale
        updateStaleText()
        currentIconView.setBitmap(currentIcon)
        snapshotIcons = dailyIcons
        contentRevision++
        updateClockAndDate(nowMillis)
        updateContentDescription()
        requestLayout()
        invalidate()
    }

    private fun updateStaleText() {
        val text = if (stale) resourcesContext.getString(R.string.upbox_bitweather_stale) else ""
        if (text != staleText) {
            staleText = text
            staleView.text = text
        }
        staleView.visibility = if (stale) VISIBLE else GONE
    }

    private fun applyConfiguration(config: Configuration) {
        val newLocale = config.locales[0]
        if (newLocale == locale) return
        locale = newLocale
        resourcesContext = context.createConfigurationContext(config)
        clockText = ""
        dateText = ""
        staleText = ""
        updateStaleText()
        updateClockAndDate(System.currentTimeMillis())
        updateContentDescription()
    }

    private fun updateClockAndDate(nowMillis: Long) {
        var changed = false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val newClock = WeatherLabels.formatClock(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            locale,
        )
        if (newClock != clockText) {
            clockText = newClock
            clockView.text = newClock
            changed = true
        }
        val datePattern = DateFormat.getBestDateTimePattern(locale, WeatherLabels.DATE_SKELETON)
        val newDate = WeatherLabels.formatDate(nowMillis, locale, datePattern)
        if (newDate != dateText) {
            dateText = newDate
            dateView.text = newDate
            changed = true
        }
        val today = WeatherDailyFilter.localDate(nowMillis)
        lastLocalDate = today
        val snap = snapshot
        if (snap != null) {
            val todayLabel = resourcesContext.getString(R.string.upbox_bitweather_today)
            val visible = WeatherDailyFilter.filter(snap.daily, today)
            val targets = BreezyForecastIntents.targets(snap.daily, today)
            forecastColumns.forEachIndexed { index, column ->
                val daily = visible.getOrNull(index)
                val label: String
                val range: String
                val icon: Bitmap?
                if (daily == null) {
                    label = PLACEHOLDER
                    range = PLACEHOLDER
                    icon = null
                } else {
                    label = WeatherLabels.dayLabel(
                        date = daily.date,
                        today = today,
                        locale = locale,
                        todayLabel = todayLabel,
                    )
                    range = "${daily.max}°/${daily.min}°"
                    val originalIndex = snap.daily.indexOf(daily)
                    icon = snapshotIcons.getOrNull(originalIndex)
                }
                if (column.labelView.text.toString() != label) {
                    column.labelView.text = label
                    changed = true
                }
                if (column.tempView.text.toString() != range) {
                    column.tempView.text = range
                    changed = true
                }
                if (renderedIcons[index] !== icon) {
                    renderedIcons[index] = icon
                    column.iconView.setBitmap(icon)
                    changed = true
                }
                val target = targets.getOrNull(index)
                if (column.dailyTarget != target) {
                    column.dailyTarget = target
                    column.dailyPendingIntent = target?.let {
                        UpboxBitweather.createDailyForecastPendingIntent(context, it)
                    }
                } else if (target != null && column.dailyPendingIntent == null) {
                    column.dailyPendingIntent = UpboxBitweather.createDailyForecastPendingIntent(context, target)
                }
            }
        }
        if (changed) {
            contentRevision++
            updateContentDescription()
            requestLayout()
        }
    }

    private fun updateContentDescription() {
        val parts = ArrayList<String>()
        if (clockText.isNotEmpty()) parts.add(clockText)
        if (dateText.isNotEmpty()) parts.add(dateText)
        if (placeText.isNotEmpty()) parts.add(placeText)
        forecastColumns.forEach { column ->
            val label = column.labelView.text?.toString().orEmpty()
            val range = column.tempView.text?.toString().orEmpty()
            if (label.isNotEmpty()) parts.add("$label $range")
        }
        if (stale && staleText.isNotEmpty()) parts.add(staleText)
        contentDescription = parts.joinToString(", ")
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        if (width > 0 && height > 0 &&
            (width != lastSizedWidth || height != lastSizedHeight ||
                contentRevision != lastSizedRevision || nativePx != lastSizedNativePx)
        ) {
            updateSizes(width, height)
            lastSizedWidth = width
            lastSizedHeight = height
            lastSizedRevision = contentRevision
            lastSizedNativePx = nativePx
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun updateSizes(totalWidth: Int, totalHeight: Int) {
        val contentW = totalWidth - paddingLeft - paddingRight
        val contentH = totalHeight - paddingTop - paddingBottom
        if (contentW <= 0 || contentH <= 0) return
        val row1H = (contentH * 34 / 100).coerceAtLeast(1)
        val row2H = (contentH * 24 / 100).coerceAtLeast(1)
        val row3H = (contentH - row1H - row2H).coerceAtLeast(1)

        // Row 1: clock, optional localized stale marker, current icon (integer scale).
        val currentSourceW = currentIconView.bitmap?.width ?: 16
        val currentSourceH = currentIconView.bitmap?.height ?: 16
        val currentMaxW = (contentW / 5).coerceAtLeast(16)
        val currentMaxH = (row1H - gapPx * 2).coerceAtLeast(16)
        val currentScale = WeatherTextSizing.iconScale(
            currentSourceW,
            currentSourceH,
            currentMaxW,
            currentMaxH,
            maxScale = 8,
        )
        sizeIcon(currentIconView, currentScale)

        val stalePx = WeatherTextSizing.chooseTextSizePx(
            nativePx = nativePx,
            preferredMultiple = 2,
            minMultiple = 1,
            maxWidthPx = (contentW / 4).coerceAtLeast(1),
            maxHeightPx = (row1H / 2).coerceAtLeast(1),
        ) { px -> measureText(staleView.text.toString(), px) }
        if (staleView.textSize.toInt() != stalePx) setTextPx(staleView, stalePx)
        val staleW = if (stale) {
            measureText(staleView.text.toString(), stalePx).widthPx.toInt() + gapPx * 2
        } else {
            0
        }
        val clockMaxW = (contentW - currentSourceW * currentScale - staleW - gapPx * 2).coerceAtLeast(1)
        val clockPx = WeatherTextSizing.chooseTextSizePx(
            nativePx = nativePx,
            preferredMultiple = 6,
            minMultiple = 1,
            maxWidthPx = clockMaxW,
            maxHeightPx = (row1H - gapPx * 2).coerceAtLeast(1),
        ) { px -> measureText(clockText, px) }
        if (clockView.textSize.toInt() != clockPx) setTextPx(clockView, clockPx)

        // Row 2: date left, "<place> <temp>°" right.
        val row2TextMaxW = ((contentW - gapPx) / 2).coerceAtLeast(1)
        val row2TextMaxH = (row2H - gapPx * 2).coerceAtLeast(1)
        val datePx = WeatherTextSizing.chooseTextSizePx(
            nativePx = nativePx,
            preferredMultiple = 4,
            minMultiple = 1,
            maxWidthPx = row2TextMaxW,
            maxHeightPx = row2TextMaxH,
        ) { px -> measureText(dateText, px) }
        if (dateView.textSize.toInt() != datePx) setTextPx(dateView, datePx)
        val placePx = WeatherTextSizing.chooseTextSizePx(
            nativePx = nativePx,
            preferredMultiple = 4,
            minMultiple = 1,
            maxWidthPx = row2TextMaxW,
            maxHeightPx = row2TextMaxH,
        ) { px -> measureText(placeText, px) }
        if (placeView.textSize.toInt() != placePx) setTextPx(placeView, placePx)

        // Row 3: five equal columns with label, integer-scaled icon, max/min.
        val columnW = (contentW / FORECAST_COLUMNS).coerceAtLeast(1)
        val columnTextMaxW = (columnW - gapPx * 2).coerceAtLeast(1)
        val columnTextMaxH = (row3H * 30 / 100).coerceAtLeast(1)
        var maxTextHeight = 0f
        val labelPxs = IntArray(FORECAST_COLUMNS)
        val tempPxs = IntArray(FORECAST_COLUMNS)
        forecastColumns.forEachIndexed { index, column ->
            val labelPx = WeatherTextSizing.chooseTextSizePx(
                nativePx = nativePx,
                preferredMultiple = 3,
                minMultiple = 1,
                maxWidthPx = columnTextMaxW,
                maxHeightPx = columnTextMaxH,
            ) { px -> measureText(column.labelView.text.toString(), px) }
            val tempPx = WeatherTextSizing.chooseTextSizePx(
                nativePx = nativePx,
                preferredMultiple = 3,
                minMultiple = 1,
                maxWidthPx = columnTextMaxW,
                maxHeightPx = columnTextMaxH,
            ) { px -> measureText(column.tempView.text.toString(), px) }
            labelPxs[index] = labelPx
            tempPxs[index] = tempPx
            maxTextHeight = maxOf(
                maxTextHeight,
                measureText(column.labelView.text.toString(), labelPx).heightPx,
                measureText(column.tempView.text.toString(), tempPx).heightPx,
            )
        }
        val iconMaxH = (row3H - maxTextHeight * 2f - gapPx * 2).toInt().coerceAtLeast(1)
        val iconScale = WeatherTextSizing.iconScale(
            sourceWidth = forecastColumns.firstOrNull()?.iconView?.bitmap?.width ?: 16,
            sourceHeight = forecastColumns.firstOrNull()?.iconView?.bitmap?.height ?: 16,
            targetWidth = columnTextMaxW,
            targetHeight = iconMaxH,
            maxScale = 6,
        )
        forecastColumns.forEachIndexed { index, column ->
            if (column.labelView.textSize.toInt() != labelPxs[index]) {
                setTextPx(column.labelView, labelPxs[index])
            }
            if (column.tempView.textSize.toInt() != tempPxs[index]) {
                setTextPx(column.tempView, tempPxs[index])
            }
            sizeIcon(column.iconView, iconScale)
        }
    }

    private fun setTextPx(view: TextView, px: Int) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, px.toFloat())
    }

    private fun sizeIcon(view: PixelIconView, scale: Int) {
        val bitmap = view.bitmap
        val w = (bitmap?.width ?: 16) * scale
        val h = (bitmap?.height ?: 16) * scale
        view.setScale(scale)
        val lp = view.layoutParams ?: LinearLayout.LayoutParams(w, h)
        if (lp.width != w || lp.height != h) {
            lp.width = w
            lp.height = h
            view.layoutParams = lp
        }
    }

    private fun measureText(text: String, px: Int): TextMeasurement {
        measurePaint.typeface = typeface
        measurePaint.textSize = px.toFloat()
        val metrics = measurePaint.fontMetrics
        return TextMeasurement(
            widthPx = measurePaint.measureText(text),
            heightPx = metrics.descent - metrics.ascent,
        )
    }

    private class ForecastColumn(context: Context) : LinearLayout(context) {
        val labelView = TextView(context)
        val iconView = PixelIconView(context)
        val tempView = TextView(context)
        var dailyTarget: BreezyForecastTarget? = null
        var dailyPendingIntent: PendingIntent? = null
    }

    private class PixelIconView(context: Context) : View(context) {
        var bitmap: Bitmap? = null
            private set
        private var scale = 1
        private val paint = Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
        }

        fun setBitmap(bitmap: Bitmap?) {
            this.bitmap = bitmap
            invalidate()
            requestLayout()
        }

        fun setScale(scale: Int) {
            val safe = scale.coerceAtLeast(1)
            if (this.scale != safe) {
                this.scale = safe
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val source = bitmap ?: return
            val w = source.width * scale
            val h = source.height * scale
            val left = ((width - w) / 2)
            val top = ((height - h) / 2)
            canvas.drawBitmap(source, null, Rect(left, top, left + w, top + h), paint)
        }
    }

    companion object {
        private const val FORECAST_COLUMNS = WeatherDailyFilter.FORECAST_COLUMNS
        private const val PLACEHOLDER = WeatherLabels.PLACEHOLDER
    }
}
