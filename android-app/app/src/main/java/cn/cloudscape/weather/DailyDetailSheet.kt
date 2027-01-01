package cn.cloudscape.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import cn.cloudscape.weather.data.DailyForecast
import kotlin.math.roundToInt

private val SheetMuted = Color(0xBFFFFFFF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DailyDetailSheet(day: DailyForecast, useFahrenheit: Boolean, onDismiss: () -> Unit) {
    val configuration = LocalConfiguration.current
    val metricColumns = if (configuration.screenWidthDp < 360 || LocalDensity.current.fontScale > 1.2f) 2 else 3
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = Color(0xF20A183A),
        contentColor = Color.White,
        scrimColor = Color(0x85040A1C),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = .34f)) },
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
            }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = (configuration.screenHeightDp * .74f).dp)
                .verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val date = day.date.take(10)
                val title = listOfNotNull(date, forecastWeekday(date)).joinToString(" · ")
                Text(title, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onDismiss) {
                    Box(Modifier.size(34.dp).sheetTile(CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Close, "关闭详情", Modifier.size(16.dp))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().sheetTile(RoundedCornerShape(22.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WeatherConditionIcon(day.condition, Modifier.size(58.dp))
                Column(Modifier.weight(1f)) {
                    Text(day.condition.ifBlank { "暂无预报" }, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    day.daySummary?.takeIf(String::isNotBlank)?.let {
                        Text(it, color = SheetMuted, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(displayTemperature(day.highC, useFahrenheit), fontSize = 30.sp, lineHeight = 34.sp)
                    Text("最低 ${displayTemperature(day.lowC, useFahrenheit)}", color = SheetMuted, fontSize = 13.sp)
                }
            }
            val metrics = listOf(
                Triple(Icons.Outlined.Umbrella, "降水概率", (day.todayPrecipitation ?: day.precipitation)?.let { "$it%" }),
                Triple(Icons.Outlined.WaterDrop, "降水量", day.rainAmount?.let { "$it mm" }),
                Triple(Icons.Outlined.Air, "最大风速", day.windSpeed?.let { "${it.roundToInt()} km/h" }),
                Triple(Icons.Outlined.WaterDrop, "相对湿度", day.humidity?.let { "$it%" }),
                Triple(Icons.Outlined.WbSunny, "紫外线", day.uvIndex?.toString()),
                Triple(Icons.Outlined.Visibility, "能见度", day.visibilityKm?.let { "$it km" }),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                metrics.chunked(metricColumns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((icon, label, value) in row) {
                            Column(Modifier.weight(1f).sheetTile(RoundedCornerShape(16.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SheetLabel(icon, label)
                                Text(value ?: "—", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayPart(Modifier.weight(1f), Icons.Outlined.WbSunny, "白天", day.condition, day.daySummary, day.precipitation)
                DayPart(Modifier.weight(1f), Icons.Outlined.NightsStay, "夜间", day.nightCondition, day.nightSummary, day.nightPrecipitation)
            }
            Text("预报数据来自 MSN 天气 · 仅供参考", Modifier.fillMaxWidth(), color = SheetMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SheetLabel(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(12.dp), tint = SheetMuted)
        Text(label, color = SheetMuted, fontSize = 11.sp)
    }
}

@Composable
private fun DayPart(modifier: Modifier, icon: ImageVector, label: String, condition: String?, summary: String?, precipitation: Int?) {
    Column(modifier.sheetTile(RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SheetLabel(icon, label, Modifier.weight(1f))
            precipitation?.let { Text("降水 $it%", color = SheetMuted, fontSize = 11.sp) }
        }
        Text(condition?.takeIf(String::isNotBlank) ?: "暂无预报", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        summary?.takeIf(String::isNotBlank)?.let { Text(it, color = SheetMuted, fontSize = 11.sp, lineHeight = 17.sp) }
    }
}

private fun Modifier.sheetTile(shape: Shape): Modifier =
    background(Color.White.copy(alpha = .08f), shape).border(1.dp, Color.White.copy(alpha = .10f), shape)
