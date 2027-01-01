package cn.cloudscape.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Palette and gradient stops correspond to ui-design/ui-assets/css/base.css.
private enum class WeatherPalette(val colors: List<Color>, val glow: Float, val clouds: Float = 0f) {
    SUNNY(listOf(Color(0xFF164FC4), Color(0xFF2B74E2), Color(0xFF4F95F2), Color(0xFF74B3FB)), .85f),
    CLEAR(listOf(Color(0xFF0D45A8), Color(0xFF1C63D0), Color(0xFF3F88E9), Color(0xFF6EA9F6)), .95f),
    PARTLY(listOf(Color(0xFF1C4DB5), Color(0xFF356ECF), Color(0xFF5A8EE3), Color(0xFF82B0EF)), .50f, .55f),
    CLOUDY(listOf(Color(0xFF33445F), Color(0xFF4B5F7E), Color(0xFF6A809F), Color(0xFF8EA2C0)), .16f, .85f),
    RAIN(listOf(Color(0xFF1A2C4D), Color(0xFF2C4670), Color(0xFF456894), Color(0xFF6687AF)), 0f, .60f),
    SNOW(listOf(Color(0xFF2B486F), Color(0xFF416690), Color(0xFF6388B1), Color(0xFF89A9CB)), 0f, .45f),
    NIGHT(listOf(Color(0xFF050A18), Color(0xFF0B1430), Color(0xFF152550), Color(0xFF22376C)), 0f),
}

private val stars = Random(12).let { random ->
    List(32) { Offset(random.nextFloat(), random.nextFloat()) }
}

@Composable
internal fun WeatherBackground(condition: String?, night: Boolean) {
    val text = condition.orEmpty()
    val weather = when {
        '雪' in text || '雹' in text -> WeatherPalette.SNOW
        '雨' in text || '雷' in text -> WeatherPalette.RAIN
        (('云' in text || "局部" in text || "部分" in text) && '晴' in text) || "少云" in text -> WeatherPalette.PARTLY
        listOf('云', '阴', '雾', '霾').any { it in text } -> WeatherPalette.CLOUDY
        text == "晴" || text == "晴朗" -> WeatherPalette.CLEAR
        else -> WeatherPalette.SUNNY
    }
    val palette = if (night) WeatherPalette.NIGHT else weather
    Canvas(Modifier.fillMaxSize()) {
        // CSS 168deg points mostly downward. Project the viewport corners onto that axis.
        val direction = Offset(sin(Math.toRadians(168.0)).toFloat(), -cos(Math.toRadians(168.0)).toFloat())
        val extent = (size.width * direction.x + size.height * direction.y) / 2f
        val colors = palette.colors
        drawRect(Brush.linearGradient(0f to colors[0], .36f to colors[1], .68f to colors[2], 1f to colors[3], start = center - direction * extent, end = center + direction * extent))

        if (palette.glow > 0f) {
            val light = Color(0xFFFFECAA)
            drawRect(Brush.radialGradient(
                0f to light.copy(alpha = .72f * palette.glow),
                .46f to light.copy(alpha = .16f * palette.glow),
                .70f to Color.Transparent,
                center = Offset(size.width * .84f, size.height * .12f), radius = 170.dp.toPx(),
            ))
        }
        if (weather.clouds > 0f) {
            val mist = Color.White.copy(alpha = .29f * weather.clouds)
            drawRect(Brush.radialGradient(listOf(mist, Color.Transparent), center = Offset(size.width * .10f, size.height * .13f), radius = 105.dp.toPx()))
            drawRect(Brush.radialGradient(listOf(mist, Color.Transparent), center = Offset(size.width * .91f, size.height * .75f), radius = 90.dp.toPx()))
        }
        if (night) {
            stars.forEachIndexed { index, star ->
                drawCircle(Color.White.copy(alpha = if (index % 4 == 0) .66f else .34f), radius = (if (index % 4 == 0) 1.2.dp else .65.dp).toPx(), center = Offset(size.width * star.x, size.height * star.y))
            }
        }
    }
}
