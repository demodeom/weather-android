package cn.cloudscape.weather

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import cn.cloudscape.weather.data.DailyForecast
import cn.cloudscape.weather.data.HourlyForecast
import cn.cloudscape.weather.data.SavedCity
import cn.cloudscape.weather.data.WeatherDatabase
import cn.cloudscape.weather.data.WeatherOverview
import cn.cloudscape.weather.data.WeatherRepository
import cn.cloudscape.weather.data.WeatherSnapshot
import cn.cloudscape.weather.data.PlaceSuggestion
import cn.cloudscape.weather.worker.WeatherRefreshWorker
import cn.cloudscape.weather.widget.WeatherWidget
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

private val Blue = Color(0xFF164FC4)
private val Ink = Color.White
private val Muted = Color(0xB3FFFFFF)
private val Canvas = Color(0xFF164FC4)
private val Glass = Color(0x33203366)
private val GlassLine = Color(0x40FFFFFF)

class MainActivity : ComponentActivity() {
    private lateinit var repository: WeatherRepository
    private lateinit var cityFlow: Flow<List<SavedCity>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = WeatherDatabase.getInstance(applicationContext)
        repository = WeatherRepository(database.weatherDao(), database.cityDao())
        cityFlow = repository.observeCities()
        scheduleBackgroundRefresh()
        lifecycleScope.launch { repository.ensureDefaultCity() }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF8FCBFF), surface = Color(0xFF17345F), onSurface = Color.White)) {
                val cities by cityFlow.collectAsState(initial = emptyList())
                WeatherApp(repository, cities)
            }
        }
    }

    private fun scheduleBackgroundRefresh() {
        val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            WeatherRefreshWorker.UNIQUE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

private enum class AppPage { WEATHER, CITIES, ABOUT }

@Composable
private fun WeatherApp(repository: WeatherRepository, cities: List<SavedCity>) {
    var page by remember { mutableStateOf(AppPage.WEATHER) }
    var selectedCityId by remember { mutableStateOf("guangzhou") }
    LaunchedEffect(cities, selectedCityId) {
        if (cities.isNotEmpty() && cities.none { it.cityId == selectedCityId }) {
            selectedCityId = cities.first().cityId
        }
    }
    val snapshotFlow = remember(selectedCityId) { repository.observe(selectedCityId) }
    val snapshot by snapshotFlow.collectAsState(initial = null)
    val forecastCache by remember(selectedCityId) { repository.observeForecast(selectedCityId) }
        .collectAsState(initial = null)
    val cachedForecast = remember(forecastCache) { repository.parseForecast(forecastCache) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<WeatherOverview?>(null) }

    LaunchedEffect(cities, selectedCityId, snapshot) {
        val selected = cities.firstOrNull { it.cityId == selectedCityId } ?: cities.firstOrNull() ?: return@LaunchedEffect
        if (repositorySnapshotMissing(snapshot)) {
            runCatching { repository.refresh(selected) }
        }
    }

    Scaffold(containerColor = Canvas) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (page == AppPage.WEATHER) {
                WeatherPage(
                    city = cities.firstOrNull { it.cityId == selectedCityId },
                    snapshot = snapshot,
                    dailyForecast = cachedForecast.first,
                    hourlyForecast = cachedForecast.second,
                    isRefreshing = refreshing,
                    onRefresh = {
                        val city = cities.firstOrNull { it.cityId == selectedCityId } ?: return@WeatherPage
                        scope.launch {
                            refreshing = true
                            try {
                                runCatching { repository.refresh(city) }
                                    .onSuccess {
                                        detail = it
                                        WeatherWidget().updateAll(context)
                                    }
                                    .onFailure { Toast.makeText(context, "刷新失败，继续显示缓存", Toast.LENGTH_SHORT).show() }
                            } finally {
                                refreshing = false
                            }
                        }
                    },
                    onCities = { page = AppPage.CITIES },
                    onAbout = { page = AppPage.ABOUT },
                    onForecast = { city ->
                        scope.launch { runCatching { repository.refresh(city) }.onSuccess { detail = it } }
                    },
                )
            } else if (page == AppPage.CITIES) {
                CitiesPage(
                    repository = repository,
                    cities = cities,
                    selectedCityId = selectedCityId,
                    onBack = { page = AppPage.WEATHER },
                    onSelect = { city -> selectedCityId = city.cityId; page = AppPage.WEATHER },
                )
            } else {
                AboutPage(onWeather = { page = AppPage.WEATHER }, onCities = { page = AppPage.CITIES })
            }
        }
    }

    detail?.let { overview ->
        ForecastDialog(overview.forecast, onDismiss = { detail = null })
    }
}

private fun repositorySnapshotMissing(snapshot: WeatherSnapshot?) = snapshot == null

@Composable
private fun WeatherPage(
    city: SavedCity?,
    snapshot: WeatherSnapshot?,
    dailyForecast: List<DailyForecast>,
    hourlyForecast: List<HourlyForecast>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onCities: () -> Unit,
    onAbout: () -> Unit,
    onForecast: (SavedCity) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF164FC4), Color(0xFF2B74E2), Color(0xFF4F95F2), Color(0xFF74B3FB))))) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).background(Color.White.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LocationOn, null, tint = Color.White)
            }
            Column(Modifier.weight(1f).clickable(onClick = onCities).padding(start = 4.dp)) {
                Text(city?.cityName ?: "云境天气", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
                Text(city?.region?.takeIf(String::isNotBlank) ?: "我的城市", style = MaterialTheme.typography.labelMedium, color = Muted)
            }
            IconButton(onClick = onCities) { Icon(Icons.Outlined.Search, contentDescription = "搜索城市", tint = Color.White) }
            IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                if (isRefreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, contentDescription = "刷新天气", tint = Color.White)
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            HeroCard(snapshot)
            Spacer(Modifier.height(14.dp))
            GlassCard {
                SectionTitle("◷  逐小时预报", "未来 24 小时 · 左右滑动")
                Spacer(Modifier.height(10.dp))
                if (hourlyForecast.isEmpty()) Text("暂无逐小时预报", color = Muted)
                else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    hourlyForecast.take(24).forEach { HourlyForecastCard(it) }
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionTitle("♧  10 日预报", "点击任意一天查看详情")
                Spacer(Modifier.height(4.dp))
                if (dailyForecast.isEmpty()) Text("暂无逐日预报", color = Muted)
                else dailyForecast.take(10).forEachIndexed { index, day -> ForecastRow(day, index == 0) }
            }
            Spacer(Modifier.height(12.dp))
            snapshot?.let { WeatherDetails(it) }
            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionTitle("♥  生活指数", "今日建议")
                Spacer(Modifier.height(10.dp))
                listOf("穿衣" to "舒适 · 薄长袖或衬衫", "雨伞" to "无需带伞 · 降水概率低", "运动" to "适宜 · 适合户外活动", "紫外线" to "中等 · 注意补水防晒").chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        row.forEach { (label, value) -> Column(Modifier.weight(1f).background(Color.White.copy(alpha = .09f), RoundedCornerShape(16.dp)).padding(11.dp)) {
                            Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
                            Text(value, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        } }
                    }
                }
            }
            Text("数据来源：MSN 天气（Microsoft）· 仅供学习交流", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(16.dp))
        }
        BottomNavigation(page = AppPage.WEATHER, onWeather = {}, onCities = onCities, onAbout = onAbout)
    }
}

@Composable
private fun HourlyForecastCard(hour: HourlyForecast) {
    Column(
            modifier = Modifier.background(Color.White.copy(alpha = .10f), RoundedCornerShape(18.dp)).padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(hour.time.substringAfter('T', hour.time).take(5).ifBlank { "--:--" }, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(weatherMark(hour.condition), color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 3.dp))
        Text(hour.temperatureC?.let { "$it°" } ?: "--", color = Ink, fontWeight = FontWeight.SemiBold)
        Text(hour.condition.take(5), color = Muted, style = MaterialTheme.typography.labelSmall)
        hour.precipitation?.let { Text("降水 $it%", color = Color(0xFFA5DCFF), style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun HeroCard(snapshot: WeatherSnapshot?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp)) {
            Text("实况 · ${snapshot?.updatedAt ?: "正在获取天气"}", color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.background(Color.White.copy(alpha = .13f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(snapshot?.temperatureC?.let { "$it°" } ?: "--°", color = Color.White, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Light)
                Text(weatherMark(snapshot?.condition), color = Color.White, style = MaterialTheme.typography.displayLarge)
            }
            Text(snapshot?.condition ?: "正在获取天气", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                if (snapshot?.highC != null && snapshot.lowC != null) "最高 ${snapshot.highC}°  ·  最低 ${snapshot.lowC}°" else "今日天气概况",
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
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Glass), shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.dp, GlassLine)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(title, color = Muted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))
            Text(value, color = Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CitiesPage(
    repository: WeatherRepository,
    cities: List<SavedCity>,
    selectedCityId: String,
    onBack: () -> Unit,
    onSelect: (SavedCity) -> Unit,
) {
    var showSearch by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回天气") }
            Text("我的城市", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { showSearch = true }) { Icon(Icons.Outlined.Add, contentDescription = "添加城市") }
        }
        if (cities.isEmpty()) {
            EmptyState("还没有城市", "搜索并添加城市以查看天气", onAdd = { showSearch = true })
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(cities, key = { it.cityId }) { city ->
                    CityCard(city, city.cityId == selectedCityId, onSelect = { onSelect(city) }, onDelete = {
                        if (!city.isPinned) scope.launch { repository.removeCity(city.cityId) }
                    })
                }
            }
        }
        BottomNavigation(page = AppPage.CITIES, onWeather = onBack, onCities = {}, onAbout = {})
    }
    if (showSearch) CitySearchDialog(repository, cities, onDismiss = { showSearch = false }, onAdded = { city -> showSearch = false; onSelect(city) })
}

@Composable
private fun CityCard(city: SavedCity, selected: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color.White.copy(alpha = .22f) else Glass),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Color.White.copy(alpha = .48f) else GlassLine),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 13.dp, bottom = 13.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(Color.White.copy(alpha = if (selected) .24f else .12f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LocationOn, null, tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(city.cityName, color = Ink, fontWeight = FontWeight.SemiBold)
                Text(city.region.ifBlank { city.country.ifBlank { "已添加城市" } }, color = Muted, style = MaterialTheme.typography.labelMedium)
            }
            if (city.isPinned) Text("定位", color = Color(0xFF9AF2C0), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 8.dp))
            else IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除${city.cityName}", tint = Muted) }
        }
    }
}

@Composable
private fun CitySearchDialog(
    repository: WeatherRepository,
    cities: List<SavedCity>,
    onDismiss: () -> Unit,
    onAdded: (SavedCity) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var searchJob by remember { mutableStateOf<Job?>(null) }

    fun search(keyword: String) {
        searchJob?.cancel()
        if (keyword.isBlank()) { results = emptyList(); error = null; loading = false; return }
        searchJob = scope.launch {
            delay(350)
            loading = true
            error = null
            runCatching { repository.searchPlaces(keyword.trim()).value }
                .onSuccess { results = it }
                .onFailure { results = emptyList(); error = "搜索失败，请检查网络后重试" }
            loading = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("搜索城市") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; search(it) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("输入城市、区县或拼音") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = ""; search("") }) { Icon(Icons.Outlined.Close, "清空") } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search(query) }),
                )
                Spacer(Modifier.height(12.dp))
                if (loading) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(12.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
                if (query.isBlank()) {
                    Text("热门城市", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(vertical = 8.dp))
                    val popular = listOf("上海", "北京", "深圳", "杭州", "成都")
                    popular.forEach { name ->
                        Row(Modifier.fillMaxWidth().clickable { query = name; search(name) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.LocationOn, null, tint = Blue)
                            Text(name, modifier = Modifier.padding(start = 10.dp), color = Ink)
                        }
                    }
                } else if (!loading && results.isEmpty() && error == null) {
                    Text("没有找到匹配城市", color = Muted, modifier = Modifier.padding(vertical = 12.dp))
                }
                results.take(6).forEach { place ->
                    val alreadyAdded = cities.any { it.cityId == place.id }
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !alreadyAdded) {
                            scope.launch { runCatching { repository.addCity(place) }.onSuccess(onAdded) }
                        }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.LocationOn, null, tint = Blue)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(place.name ?: "未命名地点", color = Ink, fontWeight = FontWeight.Medium)
                            Text(place.address?.text ?: place.address?.addressRegion.orEmpty(), color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        if (alreadyAdded) Text("已添加", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    HorizontalDivider(color = Color(0xFFE9EDF4))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

@Composable
private fun ForecastDialog(forecast: List<DailyForecast>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("未来天气") },
        text = {
            if (forecast.isEmpty()) Text("暂无逐日预报数据")
            else LazyColumn {
                items(forecast.take(10)) { day -> ForecastRow(day) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun ForecastRow(day: DailyForecast, isToday: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (isToday) "今天" else day.date.take(10).takeLast(5), modifier = Modifier.weight(1f), color = if (isToday) Color(0xFFFFE08A) else Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text(weatherMark(day.condition), modifier = Modifier.width(34.dp), color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(day.lowC?.let { "$it°" } ?: "--", modifier = Modifier.width(34.dp), color = Muted, style = MaterialTheme.typography.labelMedium)
        Box(Modifier.weight(1f).height(6.dp).background(Color.White.copy(alpha = .16f), CircleShape)) {
            Box(Modifier.fillMaxWidth(.68f).height(6.dp).background(Brush.horizontalGradient(listOf(Color(0xFF8FE0FF), Color(0xFFFFE08A)), startX = 0f, endX = 300f), CircleShape))
        }
        Text(day.highC?.let { "$it°" } ?: "--", modifier = Modifier.width(34.dp), color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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

private fun weatherMark(condition: String?): String = when {
    condition.isNullOrBlank() -> "☀"
    condition.contains("雨") -> "☂"
    condition.contains("雪") -> "❄"
    condition.contains("阴") || condition.contains("云") -> "☁"
    condition.contains("雾") || condition.contains("霾") -> "≋"
    else -> "☀"
}

@Composable
private fun WeatherDetails(snapshot: WeatherSnapshot) {
    GlassCard {
        SectionTitle("☷  当前详情", "实时观测 · ${snapshot.condition}")
        Spacer(Modifier.height(10.dp))
        listOf(
            "湿度" to (snapshot.humidity?.let { "$it%" } ?: "--"),
            "风速" to (snapshot.windSpeed?.let { "${it.toInt()} km/h" } ?: "--"),
            "紫外线" to (snapshot.uvIndex?.toString() ?: "--"),
            "能见度" to (snapshot.visibilityKm?.let { "$it km" } ?: "--"),
            "气压" to (snapshot.pressureHpa?.let { "${it.toInt()} hPa" } ?: "--"),
            "云量" to (snapshot.cloudCover?.let { "$it%" } ?: "--"),
        ).chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp)) {
                row.forEach { (label, value) -> Column(Modifier.weight(1f).background(Color.White.copy(alpha = .08f), RoundedCornerShape(20.dp)).padding(13.dp)) {
                    Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
                    Text(value, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                } }
            }
        }
        snapshot.airQualityIndex?.let { Text("空气质量  $it AQI   ${snapshot.primaryPollutant.orEmpty()}", color = Color.White, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun AboutPage(onWeather: () -> Unit, onCities: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF164FC4), Color(0xFF2B74E2), Color(0xFF74B3FB))))) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("☀", color = Color(0xFFFFD36B), style = MaterialTheme.typography.displayMedium)
            Text("云境天气", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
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
                Text("MSN 天气（Microsoft）\n实时天气、逐小时与 10 日预报、空气质量和生活指数。\n\nMSN 地点联想 AutoSuggest\n支持城市、区县与拼音搜索。", color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
        BottomNavigation(page = AppPage.ABOUT, onWeather = onWeather, onCities = onCities, onAbout = {})
    }
}
