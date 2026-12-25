package cn.cloudscape.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.cloudscape.weather.data.DailyForecast
import cn.cloudscape.weather.data.HourlyForecast
import cn.cloudscape.weather.data.WeatherInsight
import cn.cloudscape.weather.data.WeatherSnapshot
import java.time.Duration
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// 使用与首页玻璃卡片相同的浅色半透明层，让详情卡片透出当前的天空/夜间渐变。
private val tile = Color.White.copy(alpha = .12f)
private val tileBorder = Color.White.copy(alpha = .24f)
private val tileShape = RoundedCornerShape(12.dp)
private val muted = Color.White.copy(alpha = .78f)
private val track = Color.White.copy(alpha = .28f)
private val blue = Color(0xFF91C9FB)
private val cyan = Color(0xFF20C7D0)
private val violet = Color(0xFFAD87FF)
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")
private val seriesTimeFormat = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

@Composable
internal fun WeatherDetails(
    snapshot: WeatherSnapshot,
    today: DailyForecast?,
    hours: List<HourlyForecast>,
    useFahrenheit: Boolean,
) {
    val insights = today?.detailInsights.orEmpty()
    val observedAt = parseTime(today?.observedAt)
    val sunrise = parseTime(today?.almanac?.sunrise)
    val sunset = parseTime(today?.almanac?.sunset)
    val daylight = if (sunrise != null && sunset != null) Duration.between(sunrise, sunset).toMinutes().takeIf { it > 0 } else null
    val precipitation = if (hours.size == 24 && hours.all { it.rainAmount != null && it.snowAmount != null }) {
        hours.sumOf { (it.rainAmount ?: 0.0) + (it.snowAmount ?: 0.0) }
    } else null
    val moon = today?.almanac?.moonPhase?.takeIf(String::isNotBlank)
    val moonCode = today?.almanac?.moonPhaseCode
    val temperature = displayTemperature(snapshot.temperatureC, useFahrenheit)

    val cards: List<@Composable () -> Unit> = listOf(
        {
            DetailCard("温度", insights["Temperature"]) {
                TrendChart(insights["Temperature"], "trend", observedAt, cyan, shade = true)
                MetricValue(temperature)
            }
        },
        {
            DetailCard("体感温度", insights["FeelsLike"]) {
                TrendChart(insights["FeelsLike"], "feelsLikeTrend", observedAt, blue)
                MetricValue(displayTemperature(snapshot.feelsLikeC, useFahrenheit), "实际 $temperature")
            }
        },
        {
            DetailCard("云量", insights["CloudCover"], showHeadline = false) {
                Diagram(snapshot.condition) { cloudDiagram(snapshot.cloudCover) }
                MetricValue(snapshot.cloudCover?.let { "$it%" } ?: "--")
            }
        },
        {
            DetailCard("降水", insights["Precipitation"], headlinePrefix = "当前：", note = today?.todayPrecipitation?.let { "今日降水概率 $it%" }) {
                val amount = precipitation?.let { "${"%.2f".format(it)} mm" } ?: "--"
                Diagram(amount) { rainDiagram(precipitation) }
                MetricValue("未来 24 小时", large = false)
            }
        },
        {
            DetailCard("风速", insights["Wind"], note = snapshot.windGust?.let { "阵风 ${it.roundToInt()} km/h" }) {
                Compass(today?.windDegrees)
                val direction = listOfNotNull(snapshot.windDirection, today?.windDegrees?.let { "${it.roundToInt()}°" }).joinToString(" · ")
                MetricValue(snapshot.windSpeed?.let { "${it.roundToInt()} km/h" } ?: "--", direction)
            }
        },
        {
            DetailCard("湿度", insights["Humidity"]) {
                Diagram { humidityDiagram(insights["Humidity"].series("trend", observedAt), snapshot.humidity) }
                MetricValue(snapshot.humidity?.let { "$it%" } ?: "--", "露点 ${displayTemperature(snapshot.dewPointC, useFahrenheit)}")
            }
        },
        {
            DetailCard("紫外线", insights["UV"], fallbackStatus = snapshot.uvDescription) {
                Diagram(snapshot.uvIndex?.toString() ?: "--") {
                    gauge(snapshot.uvIndex, 11, listOf(Color(0xFF8CC234), Color.Yellow, Color(0xFFFF9800), Color(0xFFE34444), violet), listOf(0, 3, 6, 8, 10, 11))
                }
            }
        },
        {
            DetailCard("空气质量指数", insights["AQI"], fallbackStatus = snapshot.airQualityDescription, note = snapshot.primaryPollutant) {
                Diagram(snapshot.airQualityIndex?.toString() ?: "--") {
                    gauge(snapshot.airQualityIndex, 300, listOf(Color(0xFF86BD35), Color(0xFFE4C125), Color(0xFFF39D1B), Color(0xFFED5252), violet), listOf(0, 50, 100, 150, 200, 300), progressOnly = true)
                }
            }
        },
        {
            DetailCard("能见度", insights["Visibility"]) {
                Diagram { visibilityDiagram(snapshot.visibilityKm) }
                MetricValue(snapshot.visibilityKm?.let { "$it km" } ?: "--")
            }
        },
        {
            DetailCard("气压", insights["Pressure"]) {
                TrendChart(insights["Pressure"], "trend", observedAt, violet, startColor = blue)
                MetricValue(snapshot.pressureHpa?.let { "${it.roundToInt()} hPa" } ?: "--")
            }
        },
        {
            DetailCard("太阳") {
                Diagram { sunDiagram(sunrise, sunset, observedAt) }
                MetricValue("${sunrise?.format(clockFormat) ?: "--"} / ${sunset?.format(clockFormat) ?: "--"}",
                    "日出 / 日落" + (daylight?.let { "\n${it / 60} 小时 ${it % 60} 分钟" } ?: ""), large = false)
            }
        },
        {
            DetailCard("月相") {
                Diagram { moonDiagram(moonCode, moon) }
                MetricValue(moon ?: "--")
            }
        },
    )

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 640.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("天气详细信息", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(observedAt?.format(clockFormat) ?: snapshot.updatedAt, style = MaterialTheme.typography.labelMedium, color = muted)
            }
            cards.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { card ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .background(tile, tileShape)
                                .border(1.dp, tileBorder, tileShape)
                                .padding(10.dp),
                        ) {
                            card()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailCard(
    title: String,
    insight: WeatherInsight? = null,
    fallbackStatus: String? = null,
    note: String? = null,
    showHeadline: Boolean = true,
    headlinePrefix: String = "",
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = Color.White, style = MaterialTheme.typography.labelLarge)
        content()
        val headline = insight?.headlineText?.takeIf(String::isNotBlank) ?: fallbackStatus?.takeIf(String::isNotBlank)
        if (showHeadline && headline != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(headlinePrefix + headline, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f, fill = false))
                when (insight?.trend?.lowercase()) {
                    "increasing" -> TrendBadge("↗", Color(0xFFE57520))
                    "decreasing" -> TrendBadge("↘", Color(0xFF318BD3))
                    "steady" -> TrendBadge("→", Color(0xFFBD8622))
                }
            }
        }
        val summary = insight?.teaserText?.takeIf(String::isNotBlank) ?: insight?.fullText?.takeIf(String::isNotBlank)
        listOfNotNull(note?.takeIf(String::isNotBlank), summary).forEach {
            Text(it, color = muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun TrendBadge(symbol: String, color: Color) {
    Text(symbol, color = Color.White, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.background(color, RoundedCornerShape(50)).padding(horizontal = 3.dp))
}

@Composable
private fun MetricValue(value: String, caption: String? = null, large: Boolean = true) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium)
        if (!caption.isNullOrBlank()) Text(caption, color = muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Diagram(value: String? = null, draw: DrawScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().height(92.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize(), onDraw = draw)
        if (value != null) MetricValue(value)
    }
}

@Composable
private fun Compass(degrees: Double?) {
    Box(Modifier.fillMaxWidth().height(92.dp), contentAlignment = Alignment.Center) {
        Diagram { compassDiagram(degrees) }
        Box(Modifier.size(92.dp)) {
            listOf("北" to Alignment.TopCenter, "东" to Alignment.CenterEnd, "南" to Alignment.BottomCenter, "西" to Alignment.CenterStart)
                .forEach { (label, alignment) ->
                    Text(label, Modifier.align(alignment), color = muted, style = MaterialTheme.typography.labelSmall)
                }
        }
    }
}

private fun parseTime(value: String?): OffsetDateTime? = value?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

private fun WeatherInsight?.series(key: String, observedAt: OffsetDateTime?): List<Pair<LocalDateTime, Double>> =
    this?.timeSeries?.get(key).orEmpty().mapNotNull { (stamp, raw) ->
        val value = runCatching { raw?.asDouble }.getOrNull()?.takeIf { it.isFinite() } ?: return@mapNotNull null
        val time = runCatching { LocalDateTime.parse(stamp, seriesTimeFormat) }.getOrNull() ?: return@mapNotNull null
        if (observedAt != null && (time.isBefore(observedAt.toLocalDateTime().minusHours(6)) || time.isAfter(observedAt.toLocalDateTime().plusHours(6)))) return@mapNotNull null
        time to value
    }.sortedBy { it.first }

@Composable
private fun TrendChart(insight: WeatherInsight?, key: String, observedAt: OffsetDateTime?, color: Color, shade: Boolean = false, startColor: Color = color) {
    val series = insight.series(key, observedAt)
    Diagram {
        if (series.size < 2) return@Diagram
        val min = series.minOf { it.second }
        val span = (series.maxOf { it.second } - min).coerceAtLeast(2.0)
        val start = series.first().first
        val minutes = Duration.between(start, series.last().first).toMinutes().coerceAtLeast(1)
        val points = series.map { (time, value) ->
            Offset(size.width * (.05f + .9f * Duration.between(start, time).toMinutes() / minutes), size.height * (.7f - .46f * ((value - min) / span).toFloat()))
        }
        val currentIndex = if (observedAt == null) null else series.indexOfLast { !it.first.isAfter(observedAt.toLocalDateTime()) }.takeIf { it >= 0 }
        val measured = currentIndex?.let { points.take(it + 1) }.orEmpty()
        val lineWidth = 5.dp.toPx()
        drawPath(curve(points), track, style = Stroke(lineWidth, cap = StrokeCap.Round))
        if (measured.size >= 2) {
            if (shade) {
                val area = curve(measured).apply {
                    lineTo(measured.last().x, size.height * .9f)
                    lineTo(measured.first().x, size.height * .9f)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = .35f), Color.Transparent)))
            }
            drawPath(curve(measured), Brush.horizontalGradient(listOf(startColor, color), endX = measured.last().x), style = Stroke(lineWidth, cap = StrokeCap.Round))
        }
        currentIndex?.let { marker(points[it], color) }
    }
}

private fun curve(points: List<Offset>): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    points.zipWithNext().forEach { (a, b) ->
        val middle = (a.x + b.x) / 2
        cubicTo(middle, a.y, middle, b.y, b.x, b.y)
    }
}

private fun DrawScope.marker(position: Offset, color: Color) {
    drawCircle(Color.White, 6.dp.toPx(), position)
    drawCircle(color, 4.5.dp.toPx(), position)
}

private fun DrawScope.cloudDiagram(coverage: Int?) {
    val radius = size.minDimension * .47f
    drawCircle(track.copy(alpha = .7f), radius)
    if (coverage == null || coverage <= 0) return
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, radius)) }) {
        val clouds = listOf(Offset(-.66f, -.48f), Offset(.53f, .55f), Offset(-.6f, .7f), Offset(.5f, -.68f))
        clouds.take((coverage.coerceIn(1, 100) + 24) / 25).forEachIndexed { index, position ->
            val cloud = center + position * radius
            val color = if (index % 2 == 0) Color(0xFF6C799D) else Color(0xFF8592AF)
            drawOval(color, cloud - Offset(radius * .51f, radius * .17f), Size(radius * 1.04f, radius * .39f))
            drawCircle(color, radius * .30f, cloud - Offset(radius * .16f, radius * .15f))
            drawCircle(color, radius * .21f, cloud + Offset(radius * .19f, -radius * .10f))
        }
    }
    drawCircle(track, radius, style = Stroke(1.dp.toPx()))
}

private fun DrawScope.rainDiagram(amount: Double?) {
    val radius = size.minDimension * .47f
    drawCircle(track.copy(alpha = .7f), radius)
    if (amount != null && amount > 0.0) {
        val top = center.y + radius * (1f - (amount / 20.0).toFloat().coerceIn(.2f, 1.7f))
        val left = center.x - radius
        val wave = Path().apply {
            moveTo(left, top)
            repeat(5) { index ->
                val x = left + index * radius * .4f
                quadraticTo(x + radius * .1f, top - 4.dp.toPx(), x + radius * .2f, top)
                quadraticTo(x + radius * .3f, top + 4.dp.toPx(), x + radius * .4f, top)
            }
            lineTo(center.x + radius, center.y + radius)
            lineTo(left, center.y + radius)
            close()
        }
        clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, radius)) }) {
            drawPath(wave, Color(0xFF7698EA))
        }
    }
    drawCircle(track, radius, style = Stroke(1.dp.toPx()))
}

private fun DrawScope.compassDiagram(degrees: Double?) {
    val radius = size.minDimension * .41f
    drawCircle(track, radius, style = Stroke(3.dp.toPx()))
    repeat(4) { index ->
        val angle = index * PI / 2
        val axis = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        drawLine(muted, center + axis * (radius * .87f), center + axis * (radius * 1.07f), 1.dp.toPx())
    }
    if (degrees == null) return
    rotate(degrees.toFloat(), center) {
        val needle = Path().apply {
            moveTo(center.x, center.y - radius * .78f)
            lineTo(center.x + radius * .25f, center.y + radius * .40f)
            quadraticTo(center.x, center.y + radius * .59f, center.x - radius * .25f, center.y + radius * .40f)
            close()
        }
        drawPath(needle, blue)
    }
}

private fun DrawScope.humidityDiagram(series: List<Pair<LocalDateTime, Double>>, current: Int?) {
    val samples = if (series.size >= 7) List(7) { series[it * (series.size - 1) / 6].second } else series.map { it.second }
    val bars = samples.ifEmpty { listOfNotNull(current?.toDouble()) }
    val top = size.height * .13f
    val bottom = size.height * .87f
    val width = size.minDimension * .075f
    repeat(7) { index ->
        val x = size.width * (.16f + index * .68f / 6)
        drawLine(track, Offset(x, top), Offset(x, bottom), width, StrokeCap.Round)
        bars.getOrNull(index)?.let { value ->
            drawLine(Color(0xFF759AFA), Offset(x, bottom - (bottom - top) * (value / 100).toFloat().coerceIn(0f, 1f)), Offset(x, bottom), width, StrokeCap.Round)
        }
    }
}

private fun DrawScope.gauge(value: Int?, max: Int, colors: List<Color>, limits: List<Int>, progressOnly: Boolean = false) {
    val radius = size.minDimension * .43f
    val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
    val topLeft = center - Offset(radius, radius)
    val bounds = Size(radius * 2, radius * 2)
    val start = 120f
    val sweep = 300f
    val progress = value?.coerceIn(0, max)
    if (progressOnly) drawArc(track, start, sweep, false, topLeft, bounds, style = stroke)
    colors.forEachIndexed { index, color ->
        val from = limits[index]
        val to = if (progressOnly) minOf(limits[index + 1], progress ?: 0) else limits[index + 1]
        if (to > from) {
            val segment = sweep * (to - from) / max
            val gap = if (progressOnly) 0f else 7f
            drawArc(color, start + sweep * from / max + gap / 2, segment - gap, false, topLeft, bounds, style = stroke)
        }
    }
    if (progress != null) {
        val angle = (start + sweep * progress / max) * PI / 180
        val colorIndex = limits.dropLast(1).indexOfLast { progress >= it }
        marker(center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius, colors[colorIndex])
    }
}

private fun DrawScope.visibilityDiagram(kilometers: Double?) {
    repeat(5) { index ->
        val width = size.width * (.33f + index * .115f)
        val y = size.height * (.18f + index * .16f)
        val color = if (kilometers != null && kilometers >= listOf(1, 3, 5, 10, 20)[index]) {
            Color(0xFFA8DFC4).copy(red = .66f - .13f * index, green = .87f - .07f * index, blue = .77f - .14f * index)
        } else track
        drawLine(color, Offset(center.x - width / 2, y), Offset(center.x + width / 2, y), 5.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.sunDiagram(sunrise: OffsetDateTime?, sunset: OffsetDateTime?, observed: OffsetDateTime?) {
    val left = size.width * .07f
    val right = size.width * .93f
    val horizon = size.height * .62f
    drawLine(track, Offset(left, horizon), Offset(right, horizon), 1.dp.toPx())
    if (sunrise == null || sunset == null || !sunset.isAfter(sunrise)) return
    val midnight = sunrise.toLocalDate().atStartOfDay().atOffset(sunrise.offset)
    fun x(time: OffsetDateTime): Float = left + (right - left) * (Duration.between(midnight, time).toMinutes() / 1440f).coerceIn(0f, 1f)
    val start = x(sunrise)
    val end = x(sunset)
    val arc = (0..24).map { step ->
        val fraction = step / 24f
        Offset(start + (end - start) * fraction, horizon - size.height * .45f * sin(PI * fraction).toFloat())
    }
    drawPath(curve(listOf(Offset(left, size.height * .89f), arc.first())), track, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
    drawPath(curve(listOf(arc.last(), Offset(right, size.height * .89f))), track, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
    drawPath(curve(arc), Brush.horizontalGradient(listOf(Color(0xFFFFAC62), Color(0xFFD9494E), violet), start, end), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
    drawCircle(Color.White, 3.dp.toPx(), arc.first())
    drawCircle(Color.White, 3.dp.toPx(), arc.last())
    if (observed != null && observed.toLocalDate() == sunrise.toLocalDate()) {
        val dayFraction = Duration.between(sunrise, observed).toMinutes().toFloat() / Duration.between(sunrise, sunset).toMinutes().coerceAtLeast(1)
        val y = when {
            dayFraction < 0 -> horizon + size.height * .27f * (1f - (x(observed) - left) / (start - left).coerceAtLeast(1f))
            dayFraction > 1 -> horizon + size.height * .27f * ((x(observed) - end) / (right - end).coerceAtLeast(1f))
            else -> horizon - size.height * .45f * sin(PI * dayFraction).toFloat()
        }
        marker(Offset(x(observed), y), Color(0xFFFFD17A))
    }
}

private fun DrawScope.moonDiagram(code: String?, phase: String?) {
    val radius = size.minDimension * .45f
    val gold = Color(0xFFF3BC39)
    val waxing = code in listOf("WxCr", "FQtr", "WxGi") || phase?.startsWith("盈") == true || phase == "上弦月"
    val light = when (code) {
        "Full" -> 1f
        "WxGi", "WaGi" -> .75f
        "FQtr", "LQtr" -> .5f
        "WxCr", "WaCr" -> .25f
        "New" -> 0f
        else -> when (phase) {
            "满月" -> 1f
            "盈凸月", "亏凸月" -> .75f
            "上弦月", "下弦月" -> .5f
            "娥眉月", "残月", "盈眉月", "亏眉月" -> .25f
            else -> 0f
        }
    }
    drawCircle(track, radius)
    when {
        light == 1f -> drawCircle(gold, radius)
        light > 0f -> {
            val direction = if (waxing) 1f else -1f
            val limb = (0..32).map { step ->
                val angle = PI * step / 32
                center + Offset(direction * sin(angle).toFloat(), -cos(angle).toFloat()) * radius
            }
            val terminator = limb.asReversed().map { Offset(center.x + (it.x - center.x) * (1f - light * 2f), it.y) }
            val illuminated = Path().apply {
                moveTo(limb.first().x, limb.first().y)
                (limb.drop(1) + terminator).forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(illuminated, gold)
        }
    }
    drawCircle(muted.copy(alpha = .35f), radius, style = Stroke(1.dp.toPx()))
}
