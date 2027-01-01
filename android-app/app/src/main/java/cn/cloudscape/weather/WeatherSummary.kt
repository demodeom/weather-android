package cn.cloudscape.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.cloudscape.weather.data.DailyForecast
import cn.cloudscape.weather.data.HourlyForecast
import cn.cloudscape.weather.data.WeatherSnapshot
import kotlin.math.abs
import kotlin.math.roundToInt

private val summaryMuted = Color(0xC2FFFFFF)
private val aqiTicks = listOf(0, 50, 100, 150, 200, 300)
private val aqiGradient = listOf(0xFF56E39F, 0xFFC9E85A, 0xFFFFD25E, 0xFFFF9B52, 0xFFFF6B6B, 0xFFC084FC, 0xFFB04A6A).map(::Color)
private val summaryTileShape = RoundedCornerShape(18.dp)

// Outline paths from the life-index symbols in ui-design/index.html.
private val lifeShirt = lifeIcon("m8.5 3.8 3.5 2 3.5-2L20 6.5l-2.6 3.2-1.9-1.2V20H8.5V8.5L6.6 9.7 4 6.5l4.5-2.7Z")
private val lifeUmbrella = lifeIcon("M12 3a9 9 0 0 1 9 9H3a9 9 0 0 1 9-9Z M12 12v6.6a2 2 0 0 1-4 0")
private val lifeSun = lifeIcon("M8 12a4 4 0 1 0 8 0 4 4 0 1 0-8 0 M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M18.7 5.3l-1.6 1.6M6.9 17.1l-1.6 1.6")
private val lifePulse = lifeIcon("M3 12h4l2.4-6 4.8 12 2.4-6H21")
private val lifeCar = lifeIcon("M4.5 14v-1.2l1.8-5A2 2 0 0 1 8.2 6.5h7.6a2 2 0 0 1 1.9 1.3l1.8 5V14 M4.8 14h14.4a1.8 1.8 0 0 1 1.8 1.8v.8a1.8 1.8 0 0 1-1.8 1.8H4.8A1.8 1.8 0 0 1 3 16.6v-.8A1.8 1.8 0 0 1 4.8 14Z M7.3 18.4v1.2M16.7 18.4v1.2")
private val lifeHeart = lifeIcon("M12 20s-7-4.3-7-9.5A4.2 4.2 0 0 1 12 7.6 4.2 4.2 0 0 1 19 10.5C19 15.7 12 20 12 20Z")

private fun lifeIcon(path: String): ImageVector = ImageVector.Builder(
    defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Color.White),
    strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).build()

@Composable
internal fun WeatherSummary(snapshot: WeatherSnapshot, today: DailyForecast?, hours: List<HourlyForecast>, useFahrenheit: Boolean) {
    var showCharts by remember(snapshot.cityId) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AirQualityCard(snapshot, today)
        GlassCard {
            SectionTitle("当前详情", "实时观测 · ${snapshot.condition}", Icons.Outlined.Tune)
            SummaryGrid(currentMetrics(snapshot, today, useFahrenheit))
            TextButton(onClick = { showCharts = !showCharts }) { Text(if (showCharts) "收起详细图表" else "查看详细图表") }
        }
        GlassCard {
            SectionTitle("生活指数", "今日建议", lifeHeart)
            SummaryGrid(lifeMetrics(snapshot, today, hours, useFahrenheit))
        }
        if (showCharts) WeatherDetails(snapshot, today, hours, useFahrenheit)
    }
}

@Composable
private fun AirQualityCard(snapshot: WeatherSnapshot, today: DailyForecast?) {
    val aqi = snapshot.airQualityIndex?.takeIf { it >= 0 }
    val (grade, tone) = when {
        aqi == null -> "暂无 AQI" to summaryMuted
        aqi <= 50 -> "优" to Color(0xFF8DF2BD)
        aqi <= 100 -> "良" to Color(0xFFE6EF82)
        aqi <= 150 -> "轻度污染" to Color(0xFFFFD25E)
        aqi <= 200 -> "中度污染" to Color(0xFFFFAA72)
        aqi <= 300 -> "重度污染" to Color(0xFFFF9797)
        else -> "严重污染" to Color(0xFFE2B5FF)
    }
    val pollutant = snapshot.primaryPollutant?.takeIf(String::isNotBlank)
    val visibility = snapshot.visibilityKm ?: today?.visibilityKm
    val visibilityLabel = if (snapshot.visibilityKm != null) "能见度参考" else "今日能见度预报"
    val insight = today?.detailInsights?.get("AQI")
    val note = if (aqi != null) {
        insight?.teaserText?.takeIf(String::isNotBlank) ?: when {
            aqi <= 50 -> "空气质量良好，可正常安排户外活动。"
            aqi <= 100 -> "空气质量尚可，敏感人群可根据情况调整户外活动。"
            else -> "空气污染水平偏高，建议减少长时间户外活动。"
        }
    } else if (visibility != null) {
        "当前没有空气质量指数。能见度仅供天气参考。"
    } else {
        "当前没有空气质量指数。"
    }
    GlassCard {
        SectionTitle("空气质量", if (aqi != null) "AQI 指数 · 实时" else "AQI 指数 · 暂缺", Icons.Outlined.Eco)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(aqi?.toString() ?: "—", color = Color.White, style = MaterialTheme.typography.displaySmall)
            Text(grade, color = tone, style = MaterialTheme.typography.labelMedium, modifier = Modifier.background(tone.copy(alpha = .16f), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                when {
                    pollutant != null -> {
                        Text("首要污染物", color = summaryMuted, style = MaterialTheme.typography.labelSmall)
                        Text(pollutant, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    visibility != null -> {
                        Text(visibilityLabel, color = summaryMuted, style = MaterialTheme.typography.labelSmall)
                        Text("${visibility.roundToInt()} km", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val barHeight = 8.dp.toPx()
            drawRoundRect(Brush.horizontalGradient(aqiGradient), topLeft = Offset(0f, (size.height - barHeight) / 2), size = Size(size.width, barHeight), cornerRadius = CornerRadius(barHeight / 2))
            if (aqi != null) {
                val marker = 4.dp.toPx()
                val x = (aqi.coerceAtMost(300) / 300f) * (size.width - marker)
                drawRoundRect(Color.White, topLeft = Offset(x, 0f), size = Size(marker, size.height), cornerRadius = CornerRadius(marker / 2))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(20.dp)) {
            val tickWidth = 24.dp
            aqiTicks.forEach { tick ->
                val offset = (maxWidth - tickWidth) * (tick / 300f)
                Box(Modifier.offset(x = offset).size(width = tickWidth, height = 20.dp), contentAlignment = Alignment.Center) {
                    Text(tick.toString(), color = summaryMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Color.White.copy(alpha = .12f))
        Text(note, color = summaryMuted, style = MaterialTheme.typography.bodySmall)
    }
}

private data class SummaryMetric(val icon: ImageVector, val title: String, val value: String, val note: String, val direction: Double? = null)

private fun currentMetrics(snapshot: WeatherSnapshot, today: DailyForecast?, fahrenheit: Boolean): List<SummaryMetric> {
    val humidity = snapshot.humidity ?: today?.humidity
    val wind = snapshot.windSpeed ?: today?.windSpeed
    val uv = snapshot.uvIndex ?: today?.uvIndex
    val visibility = snapshot.visibilityKm ?: today?.visibilityKm
    val windNote = listOfNotNull(snapshot.windDirection?.takeIf(String::isNotBlank), snapshot.windGust?.let { "阵风 ${it.roundToInt()} km/h" }).joinToString(" · ")
    return listOf(
        SummaryMetric(Icons.Outlined.WaterDrop, "湿度", humidity?.let { "$it%" } ?: "—", when {
            snapshot.humidity == null && humidity != null -> "今日湿度预报"
            snapshot.dewPointC != null -> "露点 ${displayTemperature(snapshot.dewPointC, fahrenheit)}"
            else -> "体感 ${displayTemperature(snapshot.feelsLikeC ?: snapshot.temperatureC, fahrenheit)}"
        }),
        SummaryMetric(Icons.Outlined.Air, "风速", wind?.let { "${it.roundToInt()} km/h" } ?: "—", when {
            snapshot.windSpeed == null && wind != null -> "今日最大风速预报"
            windNote.isNotBlank() -> windNote
            else -> "当前天气：${snapshot.condition}"
        }, direction = today?.windDegrees.takeIf { snapshot.windSpeed != null }),
        SummaryMetric(Icons.Outlined.WbSunny, "紫外线", uv?.toString() ?: "—", when {
            uv == null -> "当前无紫外线数据"
            snapshot.uvIndex == null -> "今日预报 · ${uvLevel(uv)}"
            else -> snapshot.uvDescription?.takeIf(String::isNotBlank) ?: uvLevel(uv)
        }),
        SummaryMetric(Icons.Outlined.Visibility, "能见度", visibility?.let { "${it.roundToInt()} km" } ?: "—", when {
            visibility == null -> "当前天气：${snapshot.condition}"
            snapshot.visibilityKm == null -> "今日能见度预报"
            visibility >= 15 -> "能见度良好"
            visibility >= 5 -> "能见度一般"
            else -> "能见度较低"
        }),
        snapshot.pressureHpa?.let { SummaryMetric(Icons.Outlined.Speed, "气压", "${it.roundToInt()} hPa", when {
            it >= 1025 -> "气压偏高"
            it >= 1010 -> "接近标准气压"
            else -> "气压偏低"
        }) } ?: SummaryMetric(Icons.Outlined.Speed, "体感温度", displayTemperature(snapshot.feelsLikeC ?: snapshot.temperatureC, fahrenheit), if (snapshot.feelsLikeC != null) "气压暂缺 · 显示体感" else "气压暂缺 · 显示实况气温"),
        snapshot.cloudCover?.let { SummaryMetric(Icons.Outlined.Cloud, "云量", "$it%", snapshot.condition) }
            ?: SummaryMetric(Icons.Outlined.Cloud, "天气状况", snapshot.condition, "云量暂缺 · 实况概况"),
    )
}

private fun uvLevel(index: Int): String = when {
    index <= 2 -> "低"
    index <= 5 -> "中等"
    index <= 7 -> "高"
    index <= 10 -> "很高"
    else -> "极高"
}

private fun lifeMetrics(snapshot: WeatherSnapshot, today: DailyForecast?, hours: List<HourlyForecast>, fahrenheit: Boolean): List<SummaryMetric> {
    val feels = snapshot.feelsLikeC ?: snapshot.temperatureC
    val rain = today?.todayPrecipitation ?: today?.precipitation ?: hours.maxOfOrNull { it.precipitation ?: -1 }?.takeIf { it >= 0 }
    val uv = snapshot.uvIndex ?: today?.uvIndex
    val aqi = snapshot.airQualityIndex?.takeIf { it >= 0 }
    val high = today?.highC ?: snapshot.highC
    val low = today?.lowC ?: snapshot.lowC
    val range = if (high != null && low != null) abs(high - low) else null
    val displayRange = range?.let { if (fahrenheit) "${(it * 1.8).roundToInt()}°F" else "$it°C" }
    val rainNote = rain?.let { "降水预报 $it%" } ?: "实况 · ${snapshot.condition}"
    val metrics = listOf(
        SummaryMetric(lifeShirt, "穿衣", when {
            feels < 10 -> "建议厚外套"
            feels < 19 -> "建议加外套"
            feels < 25 -> "薄长袖"
            else -> "轻薄透气衣物"
        }, "${if (snapshot.feelsLikeC != null) "体感" else "实况"} ${displayTemperature(feels, fahrenheit)}"),
        SummaryMetric(lifeUmbrella, "雨伞", when {
            rain == null -> if (snapshot.condition.contains("雨")) "可备雨伞" else "参考实况"
            rain >= 40 -> "建议带伞"
            else -> "无需带伞"
        }, rainNote),
        SummaryMetric(lifeSun, "紫外线", uv?.let(::uvLevel) ?: "暂无指数", when {
            uv == null -> "外出可按日照情况防护"
            snapshot.uvIndex == null -> "今日预报 $uv"
            else -> "实况指数 $uv"
        }),
        SummaryMetric(lifePulse, "运动", when {
            aqi != null && aqi > 100 -> "宜在室内"
            rain != null && rain >= 60 -> "留意降水"
            else -> "视天气而定"
        }, when {
            aqi != null && aqi > 100 -> "AQI $aqi"
            rain != null && rain >= 60 -> rainNote
            else -> "参考实况 · ${snapshot.condition}"
        }),
        SummaryMetric(lifeCar, "洗车", when {
            rain == null -> "关注降水"
            rain >= 40 -> "暂缓洗车"
            else -> "可洗车"
        }, rainNote),
        SummaryMetric(lifeHeart, "感冒", if (range != null && range >= 8) "注意温差" else "适时添衣",
            if (displayRange == null) "实况 ${displayTemperature(snapshot.temperatureC, fahrenheit)}"
            else "昼夜温差 $displayRange"),
    )
    return metrics.map { metric ->
        val index = today?.lifeIndices.orEmpty().firstOrNull { item ->
            listOfNotNull(item.taskbarSummary, item.shortSummary, item.summary).any { it.contains(metric.title) }
        }
        val level = index?.taskbarSummary?.takeIf(String::isNotBlank) ?: index?.shortSummary?.takeIf(String::isNotBlank)
        if (level == null) metric else metric.copy(value = level, note = index?.summary?.takeIf { it.isNotBlank() && it != level } ?: "MSN 今日建议")
    }
}

@Composable
private fun SummaryGrid(metrics: List<SummaryMetric>) {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        metrics.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { metric ->
                    Row(
                        Modifier.weight(1f).heightIn(min = 72.dp)
                            .background(Color.White.copy(alpha = .08f), summaryTileShape)
                            .border(1.dp, Color.White.copy(alpha = .10f), summaryTileShape)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier.size(36.dp).background(Color.White.copy(alpha = .14f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(metric.icon, null, Modifier.size(18.dp), tint = Color.White)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(metric.title, color = summaryMuted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
                                metric.direction?.let {
                                    Icon(Icons.Outlined.Navigation, "风向 ${it.roundToInt()}°", Modifier.size(13.dp).rotate(it.toFloat()), tint = summaryMuted)
                                }
                            }
                            Text(metric.value, color = Color.White, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(metric.note, color = summaryMuted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
