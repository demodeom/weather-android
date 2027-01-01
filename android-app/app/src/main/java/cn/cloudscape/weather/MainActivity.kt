package cn.cloudscape.weather

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.blur
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import cn.cloudscape.weather.worker.WeatherRefreshWorker
import cn.cloudscape.weather.widget.WeatherWidget
import java.util.concurrent.TimeUnit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Ink = Color.White
private val Muted = Color(0xB3FFFFFF)
private val LocalNightMode = staticCompositionLocalOf { false }
private val glassColor: Color
    @Composable get() = if (LocalNightMode.current) Color(0x57081028) else Color(0x38091B42)
private val glassBorder: Color
    @Composable get() = if (LocalNightMode.current) Color(0x29FFFFFF) else Color(0x33FFFFFF)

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
                val cities by cityFlow.collectAsState(initial = null)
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

@Composable
private fun WeatherApp(repository: WeatherRepository, loadedCities: List<SavedCity>?) {
    val cities = loadedCities.orEmpty()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) { context.getSharedPreferences("weather_preferences", Context.MODE_PRIVATE) }
    var defaultCityId by remember { mutableStateOf(preferences.getString("default_city", null)) }
    var pendingCityId by remember { mutableStateOf<String?>(null) }
    var cityChosenManually by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(true) }
    var initialized by remember { mutableStateOf(false) }
    var locationAttempt by remember { mutableStateOf(0) }
    var locationNotice by remember { mutableStateOf<LocationPrompt?>(null) }
    var showCities by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showSwipeHint by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf<DailyForecast?>(null) }
    var useFahrenheit by remember { mutableStateOf(preferences.getBoolean("fahrenheit", false)) }
    var nightMode by remember { mutableStateOf(preferences.getBoolean("night", false)) }
    var autoRefresh by remember { mutableStateOf(preferences.getBoolean("auto_refresh", true)) }
    var refreshingCityId by remember { mutableStateOf<String?>(null) }
    val snapshots by remember(repository) { repository.observeSnapshots() }.collectAsState(initial = emptyList())
    val snapshotsByCity = remember(snapshots) { snapshots.associateBy { it.cityId } }
    val dialogColor = if (nightMode) Color(0xFF152550) else Color(0xFF173B7B)
    // The empty weather page stays available for adding a city; About is always last.
    val cityPageCount = cities.size.coerceAtLeast(1)
    val pager = rememberPagerState { cityPageCount + 1 }
    val selectedCityId = cities.getOrNull(pager.settledPage)?.cityId.orEmpty()
    val backgroundCityId = selectedCityId.ifEmpty { cities.lastOrNull()?.cityId.orEmpty() }
    val loaded = loadedCities != null
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locationAttempt++
    }
    val openLocationSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (locationPrompt(context) == null) locationAttempt++
    }

    LaunchedEffect(autoRefresh) { scheduleBackgroundRefresh(context, autoRefresh) }
    BackHandler(showSearch || showCities) {
        if (showSearch) showSearch = false else showCities = false
    }

    LaunchedEffect(loaded, locationAttempt) {
        if (!loaded) return@LaunchedEffect
        if (!initialized && locationAttempt == 0) {
            val lastCityId = preferences.getString("last_city", null)
            val startupCity = cities.firstOrNull { it.cityId == defaultCityId }
                ?: cities.firstOrNull { it.cityId == lastCityId }
            if (startupCity != null) {
                pendingCityId = startupCity.cityId
                locating = false
                initialized = true
                return@LaunchedEffect
            }
        }
        locating = true
        val prompt = locationPrompt(context)
        if (prompt != null && !preferences.getBoolean("location_prompt_shown", false)) {
            locationNotice = prompt
            preferences.edit().putBoolean("location_prompt_shown", true).apply()
        }
        val previousLocation = cities.firstOrNull { it.isPinned }
        try {
            val deviceCity = findDeviceCity(context)
            val city = if (deviceCity != null) repository.saveDeviceLocation(deviceCity)
                else repository.resolveCurrentLocation()
            if (previousLocation?.cityId == defaultCityId && defaultCityId != null) {
                defaultCityId = city.cityId
                preferences.edit().putString("default_city", city.cityId).apply()
            }
            if (!cityChosenManually) pendingCityId = city.cityId
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!initialized && !cityChosenManually && previousLocation != null) pendingCityId = previousLocation.cityId
        } finally {
            locating = false
            initialized = true
        }
    }

    LaunchedEffect(pendingCityId, cities) {
        val target = pendingCityId ?: return@LaunchedEffect
        val index = cities.indexOfFirst { it.cityId == target }
        if (index >= 0) {
            pager.scrollToPage(index)
            pendingCityId = null
        }
    }
    LaunchedEffect(pager, cities, initialized, pendingCityId) {
        if (!initialized || pendingCityId != null) return@LaunchedEffect
        snapshotFlow { pager.settledPage }.collect { index ->
            cities.getOrNull(index)?.let { preferences.edit().putString("last_city", it.cityId).apply() }
        }
    }

    val canShowSwipeHint = initialized && pendingCityId == null && cities.size > 1 &&
        !showCities && !showSearch && locationNotice == null && selectedDay == null
    LaunchedEffect(canShowSwipeHint) {
        if (!canShowSwipeHint || preferences.getBoolean("city_swipe_hint_shown", false)) return@LaunchedEffect
        val initialPage = pager.settledPage
        if (initialPage !in cities.indices) return@LaunchedEffect
        preferences.edit().putBoolean("city_swipe_hint_shown", true).apply()
        showSwipeHint = true
        try {
            withTimeoutOrNull(3_000) { snapshotFlow { pager.settledPage }.first { it != initialPage } }
        } finally {
            showSwipeHint = false
        }
    }

    CompositionLocalProvider(LocalNightMode provides nightMode) {
        Scaffold(containerColor = Color.Transparent) { padding ->
            Box(Modifier.fillMaxSize()) {
                WeatherBackground(snapshotsByCity[backgroundCityId]?.condition, nightMode)
                Box(Modifier.fillMaxSize().padding(padding)) {
                    val layer = if (showSearch) Modifier.blur(18.dp).clearAndSetSemantics { } else Modifier
                    Box(Modifier.fillMaxSize().then(layer)) {
                        if (showCities) {
                            CitiesPage(
                                repository = repository,
                                cities = cities,
                                snapshots = snapshotsByCity,
                                selectedCityId = selectedCityId.ifEmpty { preferences.getString("last_city", "").orEmpty() },
                                defaultCityId = defaultCityId,
                                onToggleDefault = { city ->
                                    defaultCityId = city.cityId.takeUnless { it == defaultCityId }
                                    preferences.edit().putString("default_city", defaultCityId).apply()
                                },
                                onDeleted = { city ->
                                    if (defaultCityId == city.cityId) {
                                        defaultCityId = null
                                        preferences.edit().remove("default_city").apply()
                                    }
                                    if (preferences.getString("last_city", null) == city.cityId) {
                                        preferences.edit().remove("last_city").apply()
                                    }
                                },
                                useFahrenheit = useFahrenheit,
                                onSearch = { showSearch = true },
                                onBack = { showCities = false },
                                onSelect = { city ->
                                    cityChosenManually = true
                                    pendingCityId = city.cityId
                                    showCities = false
                                },
                            )
                        } else {
                            HorizontalPager(
                                state = pager,
                                modifier = Modifier.fillMaxSize(),
                                userScrollEnabled = !showSearch && initialized && pendingCityId == null,
                                key = { index -> if (index == cityPageCount) "about" else cities.getOrNull(index)?.let { "city:${it.cityId}" } ?: "empty" },
                                // Let the hourly scroll row consume horizontal drags before the pager.
                                pageNestedScrollConnection = remember { object : NestedScrollConnection {} },
                            ) { index ->
                                if (index == cityPageCount) {
                                    AboutPage(
                                        onCities = { showCities = true },
                                        useFahrenheit = useFahrenheit,
                                        onUnitChanged = { useFahrenheit = it; preferences.edit().putBoolean("fahrenheit", it).apply() },
                                        nightMode = nightMode,
                                        onNightModeChanged = { nightMode = it; preferences.edit().putBoolean("night", it).apply() },
                                        onClearData = { confirmReset = true },
                                        autoRefresh = autoRefresh,
                                        onAutoRefreshChanged = { autoRefresh = it; preferences.edit().putBoolean("auto_refresh", it).apply() },
                                    )
                                } else {
                                    val city = cities.getOrNull(index)
                                    val cityId = city?.cityId.orEmpty()
                                    val forecast by remember(cityId) { repository.observeForecast(cityId) }.collectAsState(initial = null)
                                    val cached = remember(forecast, cityId) { repository.parseForecast(forecast?.takeIf { it.cityId == cityId }) }
                                    val snapshot = city?.let { current ->
                                        snapshotsByCity[cityId]?.takeIf { it.latitude == current.latitude && it.longitude == current.longitude }
                                    }
                                    var selectedHour by remember { mutableStateOf(0) }
                                    LaunchedEffect(city, initialized && pendingCityId == null && pager.settledPage == index) {
                                        if (city != null && initialized && pendingCityId == null && pager.settledPage == index) {
                                            repository.refreshIfNeeded(city)
                                            if (city.isPinned) WeatherWidget().updateAll(context)
                                        }
                                    }
                                    WeatherPage(
                                        city = city,
                                        isDefault = city != null && cityId == defaultCityId,
                                        snapshot = snapshot,
                                        dailyForecast = if (snapshot != null) cached.first else emptyList(),
                                        hourlyForecast = if (snapshot != null) cached.second else emptyList(),
                                        selectedHourIndex = selectedHour,
                                        useFahrenheit = useFahrenheit,
                                        isRefreshing = refreshingCityId == cityId,
                                        locating = locating,
                                        cityPosition = if (city != null && cities.size > 1) "${index + 1} / ${cities.size}" else null,
                                        onRefresh = {
                                            if (city == null) {
                                                if (!locating) locationAttempt++
                                            } else if (refreshingCityId == null) {
                                                refreshingCityId = cityId
                                                scope.launch {
                                                    try {
                                                        repository.refresh(city)
                                                        if (city.isPinned) WeatherWidget().updateAll(context)
                                                        Toast.makeText(context, "天气已更新", Toast.LENGTH_SHORT).show()
                                                    } catch (cancelled: CancellationException) {
                                                        throw cancelled
                                                    } catch (_: Exception) {
                                                        val message = if (snapshot != null) "刷新失败，继续显示缓存" else "刷新失败，请稍后重试"
                                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                                    } finally {
                                                        refreshingCityId = null
                                                    }
                                                }
                                            }
                                        },
                                        onSearch = { showSearch = true },
                                        onAbout = { scope.launch { pager.animateScrollToPage(cityPageCount) } },
                                        onHourSelected = { selectedHour = it },
                                        onDaySelected = { selectedDay = it },
                                    )
                                }
                            }
                        }
                    }
                    if (showSwipeHint && canShowSwipeHint) {
                        Text(
                            "左右滑动切换城市",
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)
                                .background(Color(0xDD13305E), CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                            color = Ink,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    if (showSearch) {
                        CitySearchPage(
                            repository = repository,
                            cities = cities,
                            snapshots = snapshotsByCity,
                            selectedCityId = selectedCityId,
                            useFahrenheit = useFahrenheit,
                            onDismiss = { showSearch = false },
                            onAdded = { city ->
                                cityChosenManually = true
                                pendingCityId = city.cityId
                                showSearch = false
                                showCities = false
                            },
                        )
                    }
                }
            }
        }
    }

    locationNotice?.let { notice ->
        val permission = notice == LocationPrompt.PERMISSION
        AlertDialog(
            onDismissRequest = { locationNotice = null },
            containerColor = dialogColor,
            title = { Text(if (permission) "允许访问手机位置？" else "手机定位尚未开启") },
            text = { Text("无法使用手机定位时，云境天气会尝试通过 MSN 天气估算位置。开启手机定位可获得更准确的当地天气。") },
            dismissButton = { TextButton(onClick = { locationNotice = null }) { Text("暂不") } },
            confirmButton = {
                TextButton(onClick = {
                    locationNotice = null
                    if (permission) requestPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    else openLocationSettings.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }) { Text(if (permission) "授权定位" else "打开定位") }
            },
        )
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
                        val prompted = preferences.getBoolean("location_prompt_shown", false)
                        preferences.edit().clear().putBoolean("location_prompt_shown", prompted).apply()
                        defaultCityId = null
                        cityChosenManually = false
                        initialized = false
                        pendingCityId = null
                        showCities = false
                        locationAttempt++
                        useFahrenheit = false
                        nightMode = false
                        autoRefresh = true
                    }
                }) { Text("恢复默认") }
            },
        )
    }
    selectedDay?.let { day -> DailyDetailSheet(day, useFahrenheit, onDismiss = { selectedDay = null }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherPage(
    city: SavedCity?,
    isDefault: Boolean,
    snapshot: WeatherSnapshot?,
    dailyForecast: List<DailyForecast>,
    hourlyForecast: List<HourlyForecast>,
    selectedHourIndex: Int,
    useFahrenheit: Boolean,
    isRefreshing: Boolean,
    locating: Boolean,
    cityPosition: String?,
    onRefresh: () -> Unit,
    onSearch: () -> Unit,
    onAbout: () -> Unit,
    onHourSelected: (Int) -> Unit,
    onDaySelected: (DailyForecast) -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing || (city == null && locating),
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) weatherContent@{
            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                val titleWidth = if (isDefault) maxWidth / 2 - 38.dp else maxWidth - 52.dp
                Row(Modifier.align(Alignment.CenterStart).width(titleWidth), verticalAlignment = Alignment.CenterVertically) {
                    if (city?.isDeviceLocation == true) {
                        Box(Modifier.padding(end = 8.dp).size(32.dp).background(Color.White.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.LocationOn, "手机定位", Modifier.size(17.dp), tint = Ink)
                        }
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(city?.cityName ?: "云境天气", modifier = Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (cityPosition != null) {
                                Text(cityPosition, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                        val region = city?.region.orEmpty()
                        val subtitle = if (city?.isPinned == true && !city.isDeviceLocation) {
                            listOf(region, "MSN 估算").filter(String::isNotBlank).joinToString(" · ")
                        } else region.ifBlank { "我的城市" }
                        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (isDefault) {
                    Row(
                        Modifier.align(Alignment.Center).background(Color(0xFFDBEEFF), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val badgeColor = Color(0xFF164783)
                        Icon(Icons.Outlined.Home, null, Modifier.size(14.dp), tint = badgeColor)
                        Text("首页", color = badgeColor, style = MaterialTheme.typography.labelMedium)
                    }
                }
                IconButton(onClick = onSearch, modifier = Modifier.align(Alignment.CenterEnd).size(48.dp)) {
                    Icon(Icons.Outlined.Add, "添加城市", modifier = Modifier.size(20.dp), tint = Ink)
                }
            }
            if (city == null) {
                if (locating) Text("正在获取当前位置…", color = Muted, modifier = Modifier.padding(16.dp))
                else EmptyState("未能获取当前位置", "可下拉重试定位，或添加城市查看天气", onAdd = onSearch)
                return@weatherContent
            }
            HeroCard(snapshot, dailyForecast.firstOrNull(), useFahrenheit, isRefreshing)
            Spacer(Modifier.height(14.dp))
            GlassCard {
                SectionTitle("逐小时预报", "未来 24 小时 · 左右滑动", Icons.Outlined.AccessTime)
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
                SectionTitle("10 日预报", "点击任意一天查看详情", Icons.Outlined.Thermostat)
                Spacer(Modifier.height(4.dp))
                if (dailyForecast.isEmpty()) Text("暂无逐日预报", color = Muted)
                else {
                    val days = dailyForecast.take(10)
                    val minimum = days.mapNotNull { it.lowC }.minOrNull()
                    val maximum = days.mapNotNull { it.highC }.maxOrNull()
                    Column {
                        days.forEachIndexed { index, day ->
                            if (index > 0) HorizontalDivider(color = Color.White.copy(alpha = .10f))
                            ForecastRow(
                                day = day,
                                isToday = index == 0,
                                useFahrenheit = useFahrenheit,
                                minimum = minimum,
                                maximum = maximum,
                                onClick = { onDaySelected(day) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            snapshot?.let {
                WeatherSummary(it, dailyForecast.firstOrNull(), hourlyForecast, useFahrenheit)
            }
            Text("数据来源：MSN 天气（Microsoft）", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.fillMaxWidth().padding(top = 14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = onAbout, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("本应用仅供学习交流 · 查看免责声明 ›", color = Ink, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun HourlyForecastCard(hour: HourlyForecast, selected: Boolean, useFahrenheit: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier.width(62.dp).clip(shape)
            .background(if (selected) Color.White.copy(alpha = .20f) else Color.Transparent)
            .border(1.dp, if (selected) Color.White.copy(alpha = .30f) else Color.Transparent, shape)
            .clickable(onClick = onSelect).padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(hour.time.substringAfter('T', hour.time).take(5).ifBlank { "--:--" }, color = Muted, style = MaterialTheme.typography.labelSmall)
        WeatherConditionIcon(hour.condition, Modifier.size(34.dp), isNight = hour.time.substringAfter('T', hour.time).take(2).toIntOrNull()?.let { it < 6 || it >= 18 } ?: false)
        Text(displayTemperature(hour.temperatureC, useFahrenheit), color = Ink, fontWeight = FontWeight.SemiBold)
        val precipitation = hour.precipitation
        val precipitationColor = if (precipitation == null || precipitation == 0) Ink.copy(alpha = .42f) else Color(0xFFA5DCFF)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Icon(Icons.Filled.WaterDrop, "降水概率", Modifier.size(10.dp), tint = precipitationColor)
            Text(precipitation?.let { "$it%" } ?: "—", color = precipitationColor, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun HeroCard(snapshot: WeatherSnapshot?, today: DailyForecast?, useFahrenheit: Boolean, isRefreshing: Boolean) {
    Column(Modifier.fillMaxWidth().padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val status = if (isRefreshing) "正在更新天气…" else "实况 · ${snapshot?.updatedAt ?: "暂无数据"}"
            Row(
                Modifier.weight(1f, fill = false).background(Color(0x2E091B42), CircleShape)
                    .border(1.dp, Ink.copy(alpha = .15f), CircleShape).padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                val dot = if (isRefreshing) Color(0xFFFFD36B) else Color(0xFF7CF0B0)
                Box(Modifier.size(12.dp).background(dot.copy(alpha = .22f), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(6.dp).background(dot, CircleShape))
                }
                Text(status, color = Muted, style = MaterialTheme.typography.labelMedium)
            }
            if (!isRefreshing) Text("下拉刷新", color = Muted, style = MaterialTheme.typography.labelSmall)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            val artSize = (maxWidth * .44f).coerceAtMost(148.dp)
            val numberSize = (maxWidth.value * .29f).coerceAtMost(108f).sp
            val temperature = displayTemperature(snapshot?.temperatureC, useFahrenheit)
            Row(Modifier.fillMaxWidth().heightIn(min = artSize), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                    Text(temperature.substringBefore('°'), color = Ink, fontSize = numberSize, lineHeight = numberSize, letterSpacing = (-4).sp, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false)
                    if ('°' in temperature) Text(temperature.substring(temperature.indexOf('°')), Modifier.padding(start = 4.dp, top = 7.dp), color = Ink, fontSize = (numberSize.value * .34f).sp, fontWeight = FontWeight.Light, maxLines = 1)
                }
                Box(Modifier.size(artSize).background(Brush.radialGradient(listOf(Ink.copy(alpha = .23f), Color.Transparent)), CircleShape)) {
                    WeatherConditionIcon(snapshot?.condition, Modifier.fillMaxSize(), isNight = snapshot?.updatedAt?.substringAfter(' ')?.take(2)?.toIntOrNull()?.let { it < 6 || it >= 18 } ?: false)
                }
            }
        }
        Text(snapshot?.condition ?: "正在获取天气", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        if (snapshot != null) {
            Text(
                "体感 ${displayTemperature(snapshot.feelsLikeC, useFahrenheit)} · 最高 ${displayTemperature(snapshot.highC, useFahrenheit)} 最低 ${displayTemperature(snapshot.lowC, useFahrenheit)}",
                Modifier.padding(top = 4.dp), color = Ink.copy(alpha = .88f), fontSize = 13.sp,
            )
        }
        (today?.todayPrecipitation ?: today?.precipitation)?.let { rain ->
            Row(
                Modifier.padding(top = 12.dp).background(Color(0x33091B42), CircleShape)
                    .border(1.dp, Ink.copy(alpha = .16f), CircleShape).padding(start = 7.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(22.dp).background(Ink.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.WaterDrop, null, Modifier.size(12.dp), tint = Color(0xFFA5DCFF))
                }
                Text("今日降水概率 $rain%", color = Ink, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun SectionTitle(title: String, trailing: String, icon: ImageVector? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = Ink)
            Text(title, fontSize = 15.sp, color = Ink, fontWeight = FontWeight.SemiBold)
        }
        Text(trailing, modifier = Modifier.weight(1.3f), style = MaterialTheme.typography.labelSmall, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CitiesPage(
    repository: WeatherRepository,
    cities: List<SavedCity>,
    snapshots: Map<String, WeatherSnapshot>,
    selectedCityId: String,
    defaultCityId: String?,
    useFahrenheit: Boolean,
    onToggleDefault: (SavedCity) -> Unit,
    onDeleted: (SavedCity) -> Unit,
    onSearch: () -> Unit,
    onBack: () -> Unit,
    onSelect: (SavedCity) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Box(Modifier.size(36.dp).background(glassColor, CircleShape).border(1.dp, glassBorder, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回关于", Modifier.size(18.dp), tint = Ink)
                }
            }
            Column(Modifier.weight(1f)) {
                Text("城市管理", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
                Text("共 ${cities.size} 个城市", color = Muted, style = MaterialTheme.typography.labelMedium)
            }
            CityPill(if (editing) "完成" else "编辑", active = editing, onClick = { editing = !editing })
        }
        if (cities.isEmpty()) {
            EmptyState("还没有城市", "搜索并添加城市以查看天气", onAdd = onSearch)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cities.forEach { city ->
                    CityCard(
                        city = city,
                        snapshot = snapshots[city.cityId],
                        selected = city.cityId == selectedCityId,
                        isDefault = city.cityId == defaultCityId,
                        editing = editing,
                        useFahrenheit = useFahrenheit,
                        onSelect = { onSelect(city) },
                        onToggleDefault = { onToggleDefault(city) },
                        onDelete = {
                            scope.launch {
                                repository.removeCity(city.cityId)
                                onDeleted(city)
                            }
                        },
                    )
                }
            }
        }
        val shape = RoundedCornerShape(22.dp)
        Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(56.dp).clip(shape)
            .background(Ink.copy(alpha = .06f)).clickable(onClick = onSearch), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val line = 1.5.dp.toPx()
                drawRoundRect(Ink.copy(alpha = .36f), topLeft = androidx.compose.ui.geometry.Offset(line / 2, line / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - line, size.height - line), cornerRadius = CornerRadius(22.dp.toPx()),
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = Ink)
                Text("添加城市", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
        Text("点击城市查看天气 · 可设为默认首页", Modifier.fillMaxWidth().padding(top = 14.dp), color = Muted,
            style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CityCard(
    city: SavedCity,
    snapshot: WeatherSnapshot?,
    selected: Boolean,
    isDefault: Boolean,
    editing: Boolean,
    useFahrenheit: Boolean,
    onSelect: () -> Unit,
    onToggleDefault: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color.Transparent else glassColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Color.White.copy(alpha = .44f) else glassBorder),
    ) {
        val background = if (selected) Modifier.background(Brush.linearGradient(listOf(Ink.copy(alpha = .27f), Ink.copy(alpha = .10f)))) else Modifier
        Column(Modifier.fillMaxWidth().then(background).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !editing, onClick = onSelect).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(city.cityName, color = Ink, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    if (city.isPinned || isDefault || selected) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            when {
                                city.isDeviceLocation -> CityBadge("手机定位", Color(0xFFA5F7C8), Color(0x337CF0B0))
                                city.isPinned -> CityBadge("MSN 估算")
                            }
                            if (isDefault) CityBadge("首页", Color(0xFF164783), Color(0xFFDBEEFF))
                            if (selected) CityBadge("当前")
                        }
                    }
                    Text(city.region.ifBlank { city.country.ifBlank { "已添加城市" } }, color = Muted, style = MaterialTheme.typography.labelSmall)
                    Text(snapshot?.condition ?: "等待天气", color = Muted, fontSize = 13.sp)
                }
                if (snapshot != null) WeatherConditionIcon(snapshot.condition, Modifier.size(46.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(displayTemperature(snapshot?.temperatureC, useFahrenheit), color = Ink, fontSize = 35.sp, lineHeight = 38.sp, maxLines = 1)
                    if (snapshot != null) Text("${displayTemperature(snapshot.lowC, useFahrenheit)} / ${displayTemperature(snapshot.highC, useFahrenheit)}", color = Muted, fontSize = 11.sp, maxLines = 1)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                CityPill(if (isDefault) "取消首页" else "设为首页", isDefault, onToggleDefault, Icons.Outlined.Home)
                if (editing && !city.isPinned) IconButton(onClick = onDelete) {
                    Box(Modifier.size(28.dp).background(Color(0xFFFF4D4F), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Close, "删除${city.cityName}", Modifier.size(15.dp), tint = Ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun CityPill(label: String, active: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) {
        val foreground = if (active) Color(0xFF15418F) else Ink
        Row(Modifier.background(if (active) Ink else glassColor, CircleShape).border(1.dp, glassBorder, CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = foreground)
            Text(label, color = foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CityBadge(label: String, foreground: Color = Ink, background: Color = Ink.copy(alpha = .16f)) {
    Text(label, Modifier.background(background, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
        color = foreground, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ForecastRow(
    day: DailyForecast,
    isToday: Boolean,
    useFahrenheit: Boolean,
    minimum: Int?,
    maximum: Int?,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val date = day.date.take(10)
        val weekday = remember(date) { forecastWeekday(date) }
        Column(Modifier.widthIn(min = 44.dp)) {
            Text(if (isToday) "今天" else weekday ?: date.takeLast(5), color = if (isToday) Color(0xFFFFE08A) else Ink,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (isToday || weekday != null) Text(date.takeLast(5), color = Muted, fontSize = 10.sp, maxLines = 1)
        }
        WeatherConditionIcon(day.condition, Modifier.size(30.dp))
        Text(displayTemperature(day.lowC, useFahrenheit), Modifier.widthIn(min = 30.dp), color = Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        BoxWithConstraints(Modifier.weight(1f).height(6.dp).background(Color.White.copy(alpha = .16f), CircleShape)) {
            if (minimum != null && maximum != null && day.lowC != null && day.highC != null && maximum >= minimum) {
                val span = (maximum - minimum).coerceAtLeast(1).toFloat()
                val width = ((day.highC - day.lowC) / span).coerceIn(.09f, 1f)
                val start = ((day.lowC - minimum) / span).coerceIn(0f, 1f - width)
                Box(Modifier.offset(x = maxWidth * start).width(maxWidth * width).fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF8FE0FF), Color(0xFFFFE08A))), CircleShape))
            }
        }
        Text(displayTemperature(day.highC, useFahrenheit), Modifier.widthIn(min = 30.dp), color = Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Text(
            day.condition.ifBlank { "未知" },
            modifier = Modifier.width(64.dp),
            color = Muted,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun forecastWeekday(date: String): String? = runCatching {
    LocalDate.parse(date.take(10)).format(DateTimeFormatter.ofPattern("EEE", Locale.SIMPLIFIED_CHINESE))
}.getOrNull()

@Composable
private fun EmptyState(title: String, message: String, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Ink, style = MaterialTheme.typography.titleMedium)
        Text(message, color = Muted, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
        Button(onClick = onAdd) { Text("添加城市") }
    }
}

@Composable
internal fun GlassCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = glassColor), border = androidx.compose.foundation.BorderStroke(1.dp, glassBorder)) {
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
    val isMostlySunny = text.contains("大部晴") || text.contains("以晴为主")
    val isPartlySunny = text.contains("局部晴") || text.contains("部分晴")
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
        isMostlySunny -> if (isNight) "msn_mostly_clear_night" else "msn_mostly_sunny"
        isPartlySunny -> if (isNight) "msn_partly_cloudy_night" else "msn_partly_sunny"
        isPartlyCloudy -> if (isNight) "msn_partly_cloudy_night" else "msn_partly_cloudy_day"
        isMostlyCloudy -> if (isNight) "msn_mostly_cloudy_night" else "msn_mostly_cloudy_day"
        text.contains("晴") && isNight -> "msn_clear_night"
        text.contains("晴") -> "msn_sunny"
        else -> if (isNight) "msn_mostly_clear_night" else "msn_cloudy"
    }
}

@Composable
internal fun WeatherConditionIcon(condition: String?, modifier: Modifier = Modifier, isNight: Boolean = false) {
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

internal fun displayTemperature(celsius: Int?, useFahrenheit: Boolean): String = when {
    celsius == null -> "--"
    useFahrenheit -> "${(celsius * 9.0 / 5.0 + 32).roundToInt()}°F"
    else -> "$celsius°"
}
