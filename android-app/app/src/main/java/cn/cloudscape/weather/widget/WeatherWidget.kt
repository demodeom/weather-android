package cn.cloudscape.weather.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.text.FontWeight
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.unit.dp
import cn.cloudscape.weather.MainActivity
import cn.cloudscape.weather.data.WeatherDatabase
import cn.cloudscape.weather.data.WeatherRepository
import kotlinx.coroutines.flow.first

class WeatherWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: android.content.Context, id: GlanceId) {
        val database = WeatherDatabase.getInstance(context)
        val snapshot = database.weatherDao().observe("guangzhou").first()
        provideContent {
            WidgetContent(city = snapshot?.cityName ?: "广州", temperature = snapshot?.temperatureC?.let { "$it°" } ?: "--°", condition = snapshot?.condition ?: "天气加载中")
        }
    }
}

@Composable
private fun WidgetContent(city: String, temperature: String, condition: String) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(ColorProvider(Color(0xFF3568C8)))
            .clickable(actionStartActivity<MainActivity>())
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(city, style = TextStyle(color = ColorProvider(Color.White), fontWeight = FontWeight.Medium))
        Text("$temperature  $condition", style = TextStyle(color = ColorProvider(Color.White), fontWeight = FontWeight.Bold))
        Text("最近天气缓存 · 点按查看", style = TextStyle(color = ColorProvider(Color(0xFFDCE7FF))))
    }
}

class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}
