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

private val Blue = Color(0xFF3568C8)
private val Ink = Color(0xFF17243B)
private val Muted = Color(0xFF728099)
private val Canvas = Color(0xFFF3F6FC)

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
            MaterialTheme {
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

private enum class AppPage { WEATHER, CITIES }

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
                    onForecast = { city ->
                        scope.launch { runCatching { repository.refresh(city) }.onSuccess { detail = it } }
                    },
                )
            } else {
                CitiesPage(
                    repository = repository,
                    cities = cities,
                    selectedCityId = selectedCityId,
                    onBack = { page = AppPage.WEATHER },
                    onSelect = { city -> selectedCityId = city.cityId; page = AppPage.WEATHER },
                )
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
    onForecast: (SavedCity) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.LocationOn, null, tint = Blue)
            Column(Modifier.weight(1f).clickable(onClick = onCities).padding(start = 4.dp)) {
                Text(city?.cityName ?: "云境天气", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
                Text(city?.region?.takeIf(String::isNotBlank) ?: "我的城市", style = MaterialTheme.typography.labelMedium, color = Muted)
            }
            IconButton(onClick = onCities) { Icon(Icons.Outlined.Search, contentDescription = "搜索城市") }
            IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                if (isRefreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, contentDescription = "刷新天气")
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            HeroCard(snapshot)
            Spacer(Modifier.height(14.dp))
            SectionTitle("天气详情", "最近更新 ${snapshot?.updatedAt ?: "--"}")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("体感温度", snapshot?.feelsLikeC?.let { "$it°" } ?: "--", Modifier.weight(1f))
                MetricCard("湿度", snapshot?.humidity?.let { "$it%" } ?: "--", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("风速", snapshot?.windSpeed?.let { "${it.toInt()} km/h" } ?: "--", Modifier.weight(1f))
                MetricCard("紫外线", snapshot?.uvIndex?.toString() ?: "--", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("能见度", snapshot?.visibilityKm?.let { "${it} km" } ?: "--", Modifier.weight(1f))
                MetricCard("今日温度", if (snapshot?.highC != null && snapshot.lowC != null) "${snapshot.highC}° / ${snapshot.lowC}°" else "--", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("气压", snapshot?.pressureHpa?.let { "${it.toInt()} hPa" } ?: "--", Modifier.weight(1f))
                MetricCard("云量", snapshot?.cloudCover?.let { "$it%" } ?: "--", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("空气质量", snapshot?.airQualityIndex?.let { "$it AQI" } ?: "--", Modifier.weight(1f))
                MetricCard("风向", snapshot?.windDirection ?: "--", Modifier.weight(1f))
            }
            snapshot?.primaryPollutant?.takeIf(String::isNotBlank)?.let {
                Text("主要污染物：$it", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            }
            Spacer(Modifier.height(14.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    SectionTitle("逐小时预报", "未来 24 小时")
                    Spacer(Modifier.height(10.dp))
                    if (hourlyForecast.isEmpty()) Text("暂无逐小时预报", color = Muted)
                    else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        hourlyForecast.take(12).forEach { HourlyForecastCard(it) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    SectionTitle("未来预报", "${dailyForecast.size.coerceAtMost(10)} 天")
                    Spacer(Modifier.height(8.dp))
                    if (dailyForecast.isEmpty()) Text("暂无逐日预报", color = Muted)
                    else dailyForecast.take(10).forEach { ForecastRow(it) }
                    Text("刷新天气以更新预报", color = Blue, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clickable { city?.let(onForecast) }.padding(top = 8.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        BottomNavigation(page = AppPage.WEATHER, onWeather = {}, onCities = onCities)
    }
}

@Composable
private fun HourlyForecastCard(hour: HourlyForecast) {
    Column(
        modifier = Modifier.background(Color(0xFFF3F6FC), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(hour.time.takeLast(5).ifBlank { "--:--" }, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(hour.temperatureC?.let { "$it°" } ?: "--", color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp))
        Text(hour.condition.take(5), color = Muted, style = MaterialTheme.typography.labelSmall)
        hour.precipitation?.let { Text("降水 $it%", color = Blue, style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun HeroCard(snapshot: WeatherSnapshot?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = Blue),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp)) {
            Text(snapshot?.condition ?: "正在获取天气", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(snapshot?.temperatureC?.let { "$it°" } ?: "--°", color = Color.White, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Light)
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
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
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
        BottomNavigation(page = AppPage.CITIES, onWeather = onBack, onCities = {})
    }
    if (showSearch) CitySearchDialog(repository, cities, onDismiss = { showSearch = false }, onAdded = { city -> showSearch = false; onSelect(city) })
}

@Composable
private fun CityCard(city: SavedCity, selected: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFFE8F0FF) else Color.White),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 13.dp, bottom = 13.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(if (selected) Blue else Color(0xFFEAF0FB), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LocationOn, null, tint = if (selected) Color.White else Blue)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(city.cityName, color = Ink, fontWeight = FontWeight.SemiBold)
                Text(city.region.ifBlank { city.country.ifBlank { "已添加城市" } }, color = Muted, style = MaterialTheme.typography.labelMedium)
            }
            if (city.isPinned) Text("定位", color = Blue, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 8.dp))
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
private fun ForecastRow(day: DailyForecast) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(day.date.take(10), modifier = Modifier.weight(1.2f), color = Ink, style = MaterialTheme.typography.labelMedium)
        Text(day.condition, modifier = Modifier.weight(1.4f), color = Muted, style = MaterialTheme.typography.labelMedium)
        Text(if (day.highC != null && day.lowC != null) "${day.highC}°/${day.lowC}°" else "--", color = Ink, style = MaterialTheme.typography.labelMedium)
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
private fun BottomNavigation(page: AppPage, onWeather: () -> Unit, onCities: () -> Unit) {
    TabRow(selectedTabIndex = if (page == AppPage.WEATHER) 0 else 1, containerColor = Color.White) {
        Tab(selected = page == AppPage.WEATHER, onClick = onWeather, text = { Text("天气") })
        Tab(selected = page == AppPage.CITIES, onClick = onCities, text = { Text("城市") })
    }
}
