package cn.cloudscape.weather

import android.os.Bundle
import android.content.Context
import android.widget.Toast
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import cn.cloudscape.weather.data.DailyForecast
import cn.cloudscape.weather.data.HourlyForecast
import cn.cloudscape.weather.data.SavedCity
import cn.cloudscape.weather.data.WeatherDatabase
import cn.cloudscape.weather.data.WeatherRepository
import cn.cloudscape.weather.data.WeatherSnapshot
import cn.cloudscape.weather.data.PlaceSuggestion
import cn.cloudscape.weather.worker.WeatherRefreshWorker
import cn.cloudscape.weather.widget.WeatherWidget
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Ink = Color.White
private val Muted = Color(0xB3FFFFFF)
private val Glass = Color(0x33203366)
private val GlassLine = Color(0x40FFFFFF)
private val SkyBackground = Brush.linearGradient(listOf(Color(0xFF164FC4), Color(0xFF2B74E2), Color(0xFF4F95F2), Color(0xFF74B3FB)))
private val NightBackground = Brush.linearGradient(listOf(Color(0xFF0B1430), Color(0xFF162951), Color(0xFF315586)))

class MainActivity : ComponentActivity() {
    private lateinit var repository: WeatherRepository
    private lateinit var cityFlow: Flow<List<SavedCity>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val database = WeatherDatabase.getInstance(applicationContext)
        repository = WeatherRepository(database.weatherDao(), database.cityDao())
        cityFlow = repository.observeCities()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF8FCBFF), surface = Color(0xFF17345F), onSurface = Color.White)) {
                val cities by cityFlow.collectAsState(initial = emptyList())
                WeatherApp(repository, cities)
            }
        }
    }

}

private fun scheduleBackgroundRefresh(context: Context, enabled: Boolean) {
    val manager = WorkManager.getInstance(context)
    if (enabled) {
        val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(
            WeatherRefreshWorker.UNIQUE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    } else {
        manager.cancelUniqueWork(WeatherRefreshWorker.UNIQUE_WORK)
    }
}

private enum class AppPage { WEATHER, CITIES, ABOUT }

@Composable
private fun WeatherApp(repository: WeatherRepository, cities: List<SavedCity>) {
    var page by remember { mutableStateOf(AppPage.WEATHER) }
    var manuallySelectedCityId by remember { mutableStateOf<String?>(null) }
    val selectedCity = cities.firstOrNull { it.cityId == manuallySelectedCityId } ?: cities.firstOrNull()
    val selectedCityId = selectedCity?.cityId.orEmpty()
    val forecastCache by remember(selectedCityId) { repository.observeForecast(selectedCityId) }
        .collectAsState(initial = null)
    val cityForecast = forecastCache?.takeIf { it.cityId == selectedCityId }
    val cachedForecast = remember(cityForecast) { repository.parseForecast(cityForecast) }
    val snapshots by remember(repository) { repository.observeSnapshots() }.collectAsState(initial = emptyList())
    val snapshotsByCity = remember(snapshots) { snapshots.associateBy { it.cityId } }
    val snapshot = snapshotsByCity[selectedCityId]
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(true) }
    var locationAttempt by remember { mutableStateOf(0) }
    var selectedHourIndex by remember(selectedCityId) { mutableStateOf(0) }
    var selectedDay by remember { mutableStateOf<DailyForecast?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val preferences = remember(context) { context.getSharedPreferences("weather_preferences", Context.MODE_PRIVATE) }
    var useFahrenheit by remember { mutableStateOf(preferences.getBoolean("fahrenheit", false)) }
    var nightMode by remember { mutableStateOf(preferences.getBoolean("night", false)) }
    var autoRefresh by remember { mutableStateOf(preferences.getBoolean("auto_refresh", true)) }
    val background = if (nightMode) NightBackground else SkyBackground
    val dialogColor = if (nightMode) Color(0xFF162951) else Color(0xFF173B7B)

    LaunchedEffect(autoRefresh) { scheduleBackgroundRefresh(context, autoRefresh) }
    BackHandler(showSearch || page != AppPage.WEATHER) {
        if (showSearch) showSearch = false else page = AppPage.WEATHER
    }

    LaunchedEffect(locationAttempt) {
        locating = true
        try {
            repository.resolveCurrentLocation()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Keep the last successful location and any saved cities available offline.
        } finally {
            locating = false
        }
    }
    LaunchedEffect(selectedCity) {
        if (selectedCity != null) {
            repository.refreshIfNeeded(selectedCity)
            if (selectedCity.isPinned) WeatherWidget().updateAll(context)
        }
    }

    Scaffold(containerColor = Color.Transparent) { padding ->
        Column(Modifier.fillMaxSize().background(background).padding(padding)) {
            if (showSearch) {
                CitySearchPage(repository, cities, onDismiss = { showSearch = false }, onAdded = { city ->
                    manuallySelectedCityId = city.cityId
                    showSearch = false
                    page = AppPage.WEATHER
                })
            } else if (page == AppPage.WEATHER) {
                WeatherPage(
                    city = selectedCity,
                    snapshot = snapshot,
                    dailyForecast = cachedForecast.first,
                    hourlyForecast = cachedForecast.second,
                    selectedHourIndex = selectedHourIndex,
                    useFahrenheit = useFahrenheit,
                    isRefreshing = refreshing,
                    locating = locating,
                    onRefresh = {
                        val city = selectedCity
                        if (city == null) {
                            locationAttempt++
                            return@WeatherPage
                        }
                        scope.launch {
                            refreshing = true
                            try {
                                runCatching { repository.refresh(city) }
                                    .onSuccess {
                                        WeatherWidget().updateAll(context)
                                        Toast.makeText(context, "天气已更新", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { Toast.makeText(context, "刷新失败，继续显示缓存", Toast.LENGTH_SHORT).show() }
                            } finally {
                                refreshing = false
                            }
                        }
                    },
                    onCities = { page = AppPage.CITIES },
                    onSearch = { showSearch = true },
                    onAbout = { page = AppPage.ABOUT },
                    onHourSelected = { selectedHourIndex = it },
                    onDaySelected = { selectedDay = it },
                )
            } else if (page == AppPage.CITIES) {
                CitiesPage(
                    repository = repository,
                    cities = cities,
                    snapshots = snapshotsByCity,
                    selectedCityId = selectedCityId,
                    useFahrenheit = useFahrenheit,
                    onSearch = { showSearch = true },
                    onBack = { page = AppPage.WEATHER },
                    onAbout = { page = AppPage.ABOUT },
                    onSelect = { city -> manuallySelectedCityId = city.cityId; page = AppPage.WEATHER },
                )
            } else {
                AboutPage(
                    onWeather = { page = AppPage.WEATHER },
                    onCities = { page = AppPage.CITIES },
                    useFahrenheit = useFahrenheit,
                    onUnitChanged = {
                        useFahrenheit = it
                        preferences.edit().putBoolean("fahrenheit", it).apply()
                    },
                    nightMode = nightMode,
                    onNightModeChanged = {
                        nightMode = it
                        preferences.edit().putBoolean("night", it).apply()
                    },
                    onClearData = { confirmReset = true },
                    autoRefresh = autoRefresh,
                    onAutoRefreshChanged = { enabled ->
                        autoRefresh = enabled
                        preferences.edit().putBoolean("auto_refresh", enabled).apply()
                    },
                )
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = dialogColor,
            title = { Text("恢复默认设置？") },
            text = { Text("已添加的城市将被移除，温度单位、夜间模式和自动刷新将恢复默认值。") },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch {
                        repository.removeAddedCities()
                        preferences.edit().clear().apply()
                        manuallySelectedCityId = null
                        locationAttempt++
                        useFahrenheit = false
                        nightMode = false
                        autoRefresh = true
                        page = AppPage.WEATHER
                    }
                }) { Text("恢复默认") }
            },
        )
    }
    selectedDay?.let { day -> DailyDetailDialog(day, useFahrenheit, dialogColor, onDismiss = { selectedDay = null }) }
}

@Composable
private fun WeatherPage(
    city: SavedCity?,
    snapshot: WeatherSnapshot?,
    dailyForecast: List<DailyForecast>,
    hourlyForecast: List<HourlyForecast>,
    selectedHourIndex: Int,
    useFahrenheit: Boolean,
    isRefreshing: Boolean,
    locating: Boolean,
    onRefresh: () -> Unit,
    onCities: () -> Unit,
    onSearch: () -> Unit,
    onAbout: () -> Unit,
    onHourSelected: (Int) -> Unit,
    onDaySelected: (DailyForecast) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onSearch, modifier = Modifier.background(Color.White.copy(alpha = .16f), CircleShape)) {
                Icon(Icons.Outlined.LocationOn, "查找地点", tint = Color.White)
            }
            Column(Modifier.weight(1f).clickable(onClick = onCities).padding(start = 4.dp)) {
                Text(city?.cityName ?: "云境天气", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
                Text(city?.region?.takeIf(String::isNotBlank) ?: "我的城市", style = MaterialTheme.typography.labelMedium, color = Muted)
            }
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = "搜索城市", tint = Color.White) }
            IconButton(onClick = onRefresh, enabled = !isRefreshing && !(city == null && locating)) {
                if (isRefreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, contentDescription = "刷新天气", tint = Color.White)
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) weatherContent@{
            if (city == null) {
                if (locating) Text("正在获取当前位置…", color = Muted, modifier = Modifier.padding(16.dp))
                else EmptyState("未能获取当前位置", "可重试定位或搜索城市查看天气", onAdd = onSearch)
                return@weatherContent
            }
            HeroCard(snapshot, useFahrenheit)
            Spacer(Modifier.height(14.dp))
            GlassCard {
                SectionTitle("◷  逐小时预报", "未来 24 小时 · 左右滑动")
                Spacer(Modifier.height(10.dp))
                if (hourlyForecast.isEmpty()) Text("暂无逐小时预报", color = Muted)
                else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    hourlyForecast.take(24).forEachIndexed { index, hour ->
                        HourlyForecastCard(hour, index == selectedHourIndex, useFahrenheit) { onHourSelected(index) }
                    }
                }
                hourlyForecast.getOrNull(selectedHourIndex)?.let { hour ->
                    HorizontalDivider(color = Color.White.copy(alpha = .16f), modifier = Modifier.padding(top = 9.dp, bottom = 7.dp))
                    val precipitation = hour.precipitation?.let { "$it%" } ?: "--"
                    val wind = hour.windSpeed?.let { "${it.roundToInt()} km/h" } ?: "--"
                    Text("${hour.time.substringAfter('T', hour.time).take(5)} · ${hour.condition} · 降水 $precipitation · 风 $wind", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionTitle("♧  10 日预报", "点击任意一天查看详情")
                Spacer(Modifier.height(4.dp))
                if (dailyForecast.isEmpty()) Text("暂无逐日预报", color = Muted)
                else {
                    val days = dailyForecast.take(10)
                    val minimum = days.mapNotNull { it.lowC }.minOrNull()
                    val maximum = days.mapNotNull { it.highC }.maxOrNull()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        days.chunked(3).forEachIndexed { rowIndex, row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEachIndexed { columnIndex, day ->
                                    ForecastCell(
                                        day = day,
                                        isToday = rowIndex == 0 && columnIndex == 0,
                                        useFahrenheit = useFahrenheit,
                                        minimum = minimum,
                                        maximum = maximum,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onDaySelected(day) },
                                    )
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            snapshot?.let {
                WeatherDetails(it, dailyForecast.firstOrNull(), hourlyForecast, useFahrenheit)
            }
            Text("数据来源：MSN 天气（Microsoft）· 仅供学习交流", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(16.dp))
        }
        BottomNavigation(page = AppPage.WEATHER, onWeather = {}, onCities = onCities, onAbout = onAbout)
    }
}

@Composable
private fun HourlyForecastCard(hour: HourlyForecast, selected: Boolean, useFahrenheit: Boolean, onSelect: () -> Unit) {
    Column(
            modifier = Modifier.width(62.dp).background(if (selected) Color.White.copy(alpha = .20f) else Color.White.copy(alpha = .10f), RoundedCornerShape(18.dp)).clickable(onClick = onSelect).padding(horizontal = 7.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(hour.time.substringAfter('T', hour.time).take(5).ifBlank { "--:--" }, color = Muted, style = MaterialTheme.typography.labelSmall)
        WeatherConditionIcon(hour.condition, Modifier.padding(vertical = 3.dp).size(38.dp), isNight = hour.time.substringAfter('T', hour.time).take(2).toIntOrNull()?.let { it < 6 || it >= 18 } ?: false)
        Text(displayTemperature(hour.temperatureC, useFahrenheit), color = Ink, fontWeight = FontWeight.SemiBold)
        Text(hour.condition.take(5), color = Muted, style = MaterialTheme.typography.labelSmall)
        hour.precipitation?.let { precipitation ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(
                    imageVector = Icons.Filled.WaterDrop,
                    contentDescription = "降水概率",
                    tint = Color(0xFFA5DCFF),
                    modifier = Modifier.size(12.dp),
                )
                Text("$precipitation%", color = Color(0xFFA5DCFF), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun HeroCard(snapshot: WeatherSnapshot?, useFahrenheit: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp)) {
            Text("实况 · ${snapshot?.updatedAt ?: "正在获取天气"}", color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.background(Color.White.copy(alpha = .13f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(displayTemperature(snapshot?.temperatureC, useFahrenheit), color = Color.White, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Light)
                WeatherConditionIcon(snapshot?.condition, Modifier.size(104.dp), isNight = snapshot?.updatedAt?.substringAfter(' ')?.take(2)?.toIntOrNull()?.let { it < 6 || it >= 18 } ?: false)
            }
            Text(snapshot?.condition ?: "正在获取天气", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                if (snapshot != null) "最高 ${displayTemperature(snapshot.highC, useFahrenheit)} · 最低 ${displayTemperature(snapshot.lowC, useFahrenheit)}" else "今日天气概况",
                color = Color.White.copy(alpha = 0.88f),
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, trailing: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(trailing, style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}

@Composable
private fun CitiesPage(
    repository: WeatherRepository,
    cities: List<SavedCity>,
    snapshots: Map<String, WeatherSnapshot>,
    selectedCityId: String,
    useFahrenheit: Boolean,
    onSearch: () -> Unit,
    onBack: () -> Unit,
    onAbout: () -> Unit,
    onSelect: (SavedCity) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("城市", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text("已添加 ${cities.size} 个城市 · 当前：${cities.firstOrNull { it.cityId == selectedCityId }?.cityName.orEmpty()}", color = Muted, style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = { editing = !editing }) { Text(if (editing) "完成" else "编辑", color = Color.White) }
        }
        if (cities.isEmpty()) {
            EmptyState("还没有城市", "搜索并添加城市以查看天气", onAdd = onSearch)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cities.forEach { city ->
                        CityCard(city, snapshots[city.cityId], city.cityId == selectedCityId, editing, useFahrenheit, onSelect = { onSelect(city) }, onDelete = {
                        if (!city.isPinned) scope.launch { repository.removeCity(city.cityId) }
                    })
                }
            }
        }
        OutlinedButton(onClick = onSearch, modifier = Modifier.fillMaxWidth().padding(top = 14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .4f)), colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
            Icon(Icons.Outlined.Add, null)
            Text("添加城市", modifier = Modifier.padding(start = 8.dp))
        }
        Text("点击城市卡片切换天气 · 开启「编辑」可移除城市\n当前定位城市不可移除，数据来源 MSN 天气", color = Muted, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
        }
        BottomNavigation(page = AppPage.CITIES, onWeather = onBack, onCities = {}, onAbout = onAbout)
    }
}

@Composable
private fun CityCard(city: SavedCity, snapshot: WeatherSnapshot?, selected: Boolean, editing: Boolean, useFahrenheit: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !editing, onClick = onSelect),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color.White.copy(alpha = .22f) else Glass),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Color.White.copy(alpha = .48f) else GlassLine),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(Color.White.copy(alpha = if (selected) .24f else .12f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LocationOn, null, tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(city.cityName, color = Ink, fontWeight = FontWeight.SemiBold)
                Text(city.region.ifBlank { city.country.ifBlank { "已添加城市" } }, color = Muted, style = MaterialTheme.typography.labelMedium)
                Text(snapshot?.condition ?: "点击切换 · 等待天气", color = Muted, style = MaterialTheme.typography.labelSmall)
                if (snapshot != null) Text("最高 ${displayTemperature(snapshot.highC, useFahrenheit)} / 最低 ${displayTemperature(snapshot.lowC, useFahrenheit)}", color = Muted, style = MaterialTheme.typography.labelSmall)
            }
            Text(displayTemperature(snapshot?.temperatureC, useFahrenheit), color = Color.White, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
            if (snapshot != null) WeatherConditionIcon(snapshot.condition, Modifier.padding(horizontal = 8.dp).size(40.dp), isNight = snapshot.updatedAt.substringAfter(' ').take(2).toIntOrNull()?.let { it < 6 || it >= 18 } ?: false)
            if (city.isPinned) Text("定位", color = Color(0xFF9AF2C0), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 8.dp))
            else if (editing) IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除${city.cityName}", tint = Color(0xFFFF9A9A)) }
        }
    }
}

@Composable
private fun CitySearchPage(
    repository: WeatherRepository,
    cities: List<SavedCity>,
    onDismiss: () -> Unit,
    onAdded: (SavedCity) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var addError by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var searchAttempt by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(query, searchAttempt) {
        results = emptyList()
        error = null
        addError = null
        loading = query.isNotBlank()
        if (query.isNotBlank()) {
            delay(350)
            try {
                results = repository.searchPlaces(query.trim()).value
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "搜索失败，请检查网络后重试"
            }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "关闭搜索", tint = Color.White) }
                    Text("搜索城市", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("搜索城市或区县（支持拼音）", color = Muted) },
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = .45f), cursorColor = Color.White, focusedLeadingIconColor = Color.White, unfocusedLeadingIconColor = Color.White),
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "清空") } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { searchAttempt++ }),
                )
                Spacer(Modifier.height(12.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (loading) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(12.dp), color = Color.White)
                error?.let { Text(it, color = Color(0xFFFFC4C4), modifier = Modifier.padding(vertical = 8.dp)) }
                addError?.let { Text(it, color = Color(0xFFFFC4C4), modifier = Modifier.padding(vertical = 8.dp)) }
                if (query.isBlank()) {
                    Text("热门城市", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(vertical = 8.dp))
                    val popular = listOf("上海", "北京", "深圳", "杭州", "成都")
                    popular.forEach { name ->
                        Row(Modifier.fillMaxWidth().clickable { query = name }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.LocationOn, null, tint = Color.White)
                            Text(name, modifier = Modifier.padding(start = 10.dp), color = Ink)
                        }
                    }
                } else if (!loading && results.isEmpty() && error == null) {
                    Text("没有找到匹配的城市或区县", color = Muted, modifier = Modifier.padding(vertical = 12.dp))
                }
                results.take(6).forEach { place ->
                    val alreadyAdded = cities.any { it.cityId == place.id }
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !alreadyAdded && !adding) {
                            adding = true
                            addError = null
                            scope.launch {
                                try {
                                    onAdded(repository.addCity(place))
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    addError = "无法添加此地点，请重试或选择其他地点"
                                } finally {
                                    adding = false
                                }
                            }
                        }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.LocationOn, null, tint = Color.White)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(place.name ?: "未命名地点", color = Ink, fontWeight = FontWeight.Medium)
                            val address = place.address
                            val area = listOfNotNull(address?.addressRegion, address?.addressSubregion)
                                .filter(String::isNotBlank).distinct().joinToString(" · ")
                            Text(area.ifBlank { address?.text.orEmpty() }, color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        if (alreadyAdded) Text("已添加", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = .16f))
                }
                }
                Text("支持城市名、区县或拼音搜索，例如 hangzhou、杭州", color = Muted, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
    }
}

@Composable
private fun ForecastCell(
    day: DailyForecast,
    isToday: Boolean,
    useFahrenheit: Boolean,
    minimum: Int?,
    maximum: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier.background(Color.White.copy(alpha = .08f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(if (isToday) "今天" else day.date.take(10).takeLast(5), color = if (isToday) Color(0xFFFFE08A) else Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        WeatherConditionIcon(day.condition, Modifier.size(34.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(displayTemperature(day.lowC, useFahrenheit), color = Muted, style = MaterialTheme.typography.labelMedium)
            Text(displayTemperature(day.highC, useFahrenheit), color = Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = .16f), CircleShape)) {
            if (minimum != null && maximum != null && day.lowC != null && day.highC != null && maximum >= minimum) {
                val span = (maximum - minimum).coerceAtLeast(1).toFloat()
                val start = ((day.lowC - minimum) / span).coerceIn(0f, .97f)
                val end = ((day.highC - minimum) / span).coerceIn(start + .03f, 1f)
                Box(Modifier.offset(x = maxWidth * start).width(maxWidth * (end - start)).fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF8FE0FF), Color(0xFFFFE08A))), CircleShape))
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, message: String, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Ink, style = MaterialTheme.typography.titleMedium)
        Text(message, color = Muted, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
        Button(onClick = onAdd) { Text("添加城市") }
    }
}

@Composable
private fun BottomNavigation(page: AppPage, onWeather: () -> Unit, onCities: () -> Unit, onAbout: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp).background(Color(0x66304A7A), RoundedCornerShape(32.dp)).padding(5.dp)) {
        listOf(Triple("☼", "天气", AppPage.WEATHER to onWeather), Triple("▦", "城市", AppPage.CITIES to onCities), Triple("ⓘ", "关于", AppPage.ABOUT to onAbout)).forEach { (icon, label, action) ->
            val selected = page == action.first
            Column(Modifier.weight(1f).background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(28.dp)).clickable { action.second() }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(icon, color = if (selected) Color(0xFF16418F) else Color.White, style = MaterialTheme.typography.titleMedium)
                Text(label, color = if (selected) Color(0xFF16418F) else Color.White.copy(alpha = .78f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Glass), border = androidx.compose.foundation.BorderStroke(1.dp, GlassLine)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), content = { content() })
    }
}

private fun weatherIconResource(condition: String?, isNight: Boolean = false): String {
    val text = condition.orEmpty()
    val isThunder = text.contains("雷") || text.contains("雷暴")
    val isSnow = text.contains("雪")
    val isHail = text.contains("雹") || text.contains("冰粒")
    val isRain = text.contains("雨") || text.contains("阵雨") || text.contains("毛毛雨")
    val isFog = text.contains("雾") || text.contains("霾") || text.contains("烟")
    val isWindy = text.contains("风")
    val isPartlyCloudy = text.contains("晴") && text.contains("云")
    val isMostlyCloudy = text.contains("多云") || text.contains("阴")
    return when {
        isThunder -> "msn_thunderstorms"
        isHail -> if (isNight) "msn_hail_night" else "msn_hail_day"
        isSnow && isRain -> "msn_rain_snow"
        isSnow && isWindy -> "msn_blowing_snow"
        isSnow && text.contains("阵") -> if (isNight) "msn_snow_showers_night" else "msn_snow_showers_day"
        isSnow && (text.contains("大") || text.contains("暴")) -> "msn_heavy_snow"
        isSnow && (text.contains("小") || text.contains("轻")) -> "msn_light_snow"
        isSnow -> "msn_snow"
        isRain && isFog -> "msn_freezing_rain"
        isRain && isWindy -> "msn_heavy_drizzle"
        isRain && text.contains("阵") -> if (isNight) "msn_rain_showers_night" else "msn_rain_showers_day"
        isRain && (text.contains("大") || text.contains("暴")) -> "msn_moderate_rain"
        isRain && text.contains("小") -> "msn_light_rain"
        isRain -> "msn_moderate_rain"
        isFog -> "msn_fog"
        isWindy -> "msn_windy"
        isPartlyCloudy -> if (isNight) "msn_partly_cloudy_night" else "msn_partly_cloudy_day"
        isMostlyCloudy -> if (isNight) "msn_mostly_cloudy_night" else "msn_mostly_cloudy_day"
        text.contains("晴") && isNight -> "msn_clear_night"
        text.contains("晴") -> "msn_sunny"
        else -> if (isNight) "msn_mostly_clear_night" else "msn_cloudy"
    }
}

@Composable
private fun WeatherConditionIcon(condition: String?, modifier: Modifier = Modifier, isNight: Boolean = false) {
    val iconName = weatherIconResource(condition, isNight)
    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            WebView(viewContext).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = true
                settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                webViewClient = WebViewClient()
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL(
                "file:///android_asset/weather_icons/",
                "<html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>html,body{margin:0;width:100%;height:100%;overflow:hidden;background:transparent}body{box-sizing:border-box;padding:5%}svg{display:block;width:100%;height:100%;overflow:visible}</style></head><body>${assetsSvg(webView.context, iconName)}</body></html>",
                "text/html",
                "UTF-8",
                null,
            )
        },
        onRelease = WebView::destroy,
    )
}

private fun assetsSvg(context: Context, iconName: String): String =
    context.assets.open("weather_icons/$iconName.svg").bufferedReader().use { it.readText() }

@Composable
private fun AboutPage(
    onWeather: () -> Unit,
    onCities: () -> Unit,
    useFahrenheit: Boolean,
    onUnitChanged: (Boolean) -> Unit,
    nightMode: Boolean,
    onNightModeChanged: (Boolean) -> Unit,
    autoRefresh: Boolean,
    onAutoRefreshChanged: (Boolean) -> Unit,
    onClearData: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(78.dp).background(Brush.linearGradient(listOf(Color(0xFF74CBFF), Color(0xFF2F7BF0), Color(0xFF1E4FD0))), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                Text("☀", color = Color(0xFFFFD36B), style = MaterialTheme.typography.displayMedium)
            }
            Text("云境天气", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text("简洁、克制的天气体验 · Android", color = Muted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(18.dp))
            GlassCard {
                SectionTitle("⚠  免责声明", "仅供学习")
                Spacer(Modifier.height(8.dp))
                Text("本应用为个人学习与技术研究项目，并非 MSN / Microsoft 官方应用，与 Microsoft 及其关联公司无任何关联，也未获得其认可或授权。天气数据仅用于功能演示，不构成专业气象建议；实际天气请以当地气象部门发布的信息为准。", color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionTitle("▤  数据来源", "Data Source")
                Spacer(Modifier.height(8.dp))
                Text("MSN 天气（Microsoft）\n实时天气、逐小时与 10 日预报和空气质量。\n\nMSN 地点联想 AutoSuggest\n支持城市、区县与拼音搜索。", color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionTitle("☷  偏好设置", "Settings")
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("温度单位", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("同时影响天气和预报温度", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Row(Modifier.background(Color(0x55203058), CircleShape).padding(3.dp)) {
                        listOf(false to "°C", true to "°F").forEach { (fahrenheit, label) ->
                            TextButton(
                                onClick = { onUnitChanged(fahrenheit) },
                                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = if (useFahrenheit == fahrenheit) Color(0xFF16418F) else Color.White),
                                modifier = Modifier.background(if (useFahrenheit == fahrenheit) Color.White else Color.Transparent, CircleShape),
                            ) { Text(label, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = .14f), modifier = Modifier.padding(vertical = 10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("夜间模式", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("所有页面使用深色背景", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(checked = nightMode, onCheckedChange = onNightModeChanged, modifier = Modifier.semantics { contentDescription = "夜间模式" })
                }
                HorizontalDivider(color = Color.White.copy(alpha = .14f), modifier = Modifier.padding(vertical = 10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("自动刷新", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("每 30 分钟更新一次天气", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(checked = autoRefresh, onCheckedChange = onAutoRefreshChanged, modifier = Modifier.semantics { contentDescription = "自动刷新" })
                }
                HorizontalDivider(color = Color.White.copy(alpha = .14f), modifier = Modifier.padding(vertical = 10.dp))
                Row(Modifier.fillMaxWidth().clickable(onClick = onClearData).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("清除本地城市数据", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("移除已添加城市并恢复默认城市", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color.White)
                }
            }
        }
        BottomNavigation(page = AppPage.ABOUT, onWeather = onWeather, onCities = onCities, onAbout = {})
    }
}

internal fun displayTemperature(celsius: Int?, useFahrenheit: Boolean): String = when {
    celsius == null -> "--"
    useFahrenheit -> "${(celsius * 9.0 / 5.0 + 32).roundToInt()}°F"
    else -> "$celsius°"
}

@Composable
private fun DailyDetailDialog(day: DailyForecast, useFahrenheit: Boolean, background: Color, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = background,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("${day.date.take(10)} 天气详情", color = Color.White) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    WeatherConditionIcon(day.condition, Modifier.size(64.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(day.condition, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(14.dp))
                listOf(
                    "最高温度" to displayTemperature(day.highC, useFahrenheit),
                    "最低温度" to displayTemperature(day.lowC, useFahrenheit),
                    "降水量" to (day.rainAmount?.let { "$it mm" } ?: "--"),
                    "最大风速" to (day.windSpeed?.let { "${it.roundToInt()} km/h" } ?: "--"),
                    "相对湿度" to (day.humidity?.let { "$it%" } ?: "--"),
                    "紫外线" to (day.uvIndex?.toString() ?: "--"),
                    "能见度" to (day.visibilityKm?.let { "$it km" } ?: "--"),
                ).chunked(2).forEach { metrics ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((label, value) in metrics) {
                            DailyMetric(label, value, Modifier.weight(1f))
                        }
                        if (metrics.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                DayPartCard("白天", day.condition, day.daySummary, day.precipitation)
                Spacer(Modifier.height(8.dp))
                DayPartCard("夜间", day.nightCondition, day.nightSummary, day.nightPrecipitation)
                Text("预报数据来自 MSN 天气", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun DailyMetric(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(Color.White.copy(alpha = .12f), RoundedCornerShape(14.dp)).padding(9.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DayPartCard(label: String, condition: String?, summary: String?, precipitation: Int?) {
    Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = .12f), RoundedCornerShape(14.dp)).padding(12.dp)) {
        val rain = precipitation?.let { "$it%" } ?: "--"
        SectionTitle(label, "降水 $rain")
        Text(condition ?: "暂无预报", style = MaterialTheme.typography.bodyMedium, color = Color.White)
        if (!summary.isNullOrBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}
