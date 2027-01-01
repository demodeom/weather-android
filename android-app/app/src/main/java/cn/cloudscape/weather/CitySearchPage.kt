package cn.cloudscape.weather

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.cloudscape.weather.data.PlaceSuggestion
import cn.cloudscape.weather.data.SavedCity
import cn.cloudscape.weather.data.WeatherRepository
import cn.cloudscape.weather.data.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray

private val PopularCities = listOf("北京", "上海", "广州", "深圳", "成都", "杭州", "哈尔滨", "东京", "伦敦")
private val SearchMuted = Color(0xC2FFFFFF)
private val SearchGlass = Color.White.copy(alpha = .12f)
private val AddedGreen = Color(0xFFA5F7C8)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CitySearchPage(
    repository: WeatherRepository,
    cities: List<SavedCity>,
    snapshots: Map<String, WeatherSnapshot>,
    selectedCityId: String,
    useFahrenheit: Boolean,
    onDismiss: () -> Unit,
    onAdded: (SavedCity) -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("weather_preferences", Context.MODE_PRIVATE) }
    val savedCities = cities.associateBy { it.cityId }
    val recentIds = remember(preferences) {
        val history = JSONArray(preferences.getString("recent_city_searches", "[]") ?: "[]")
        List(history.length()) { history.optString(it) }
    }
    val recentCities = recentIds.mapNotNull(savedCities::get)
    val otherCities = cities.filter { it.cityId != selectedCityId }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var addFailed by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var searchAttempt by remember { mutableStateOf(0) }
    var quickPick by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    fun choose(city: SavedCity) {
        val history = (listOf(city.cityId) + recentIds).distinct().take(6)
        preferences.edit().putString("recent_city_searches", JSONArray(history).toString()).apply()
        onAdded(city)
    }

    suspend fun chooseResult(place: PlaceSuggestion) {
        adding = true
        addFailed = false
        try {
            choose(savedCities[place.savedCityId] ?: repository.addCity(place))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            addFailed = true
        } finally {
            adding = false
        }
    }

    fun submitQuery(value: String, fromPopularCity: Boolean = false) {
        query = value
        quickPick = fromPopularCity
        results = emptyList()
        searchFailed = false
        addFailed = false
        loading = value.isNotBlank()
        searchAttempt++
    }

    LaunchedEffect(searchAttempt) {
        scroll.scrollTo(0)
        val keyword = query.trim()
        if (keyword.isBlank()) return@LaunchedEffect
        try {
            if (!quickPick) delay(350)
            results = repository.searchPlaces(keyword).value.filter { place ->
                place.savedCityId in savedCities || (place.geo?.latitude != null && place.geo.longitude != null)
            }.take(6)
            if (quickPick) {
                results.firstOrNull { it.name?.removeSuffix("市") == keyword }?.let { chooseResult(it) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            searchFailed = true
        }
        loading = false
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().background(Color(0x52040D24)).pointerInput(Unit) { detectTapGestures {} })
        val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        Column(
            Modifier.fillMaxSize().imePadding().padding(top = 24.dp).clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xA8194284), Color(0xE0071638))))
                .border(1.dp, Color.White.copy(alpha = .22f), shape),
        ) {
            Row(
                Modifier.padding(start = 16.dp, top = 18.dp, end = 18.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Box(Modifier.size(40.dp).background(Color(0x38091B42), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "关闭搜索", Modifier.size(19.dp), tint = Color.White)
                    }
                }
                Column {
                    Text("添加城市", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.semantics { heading() })
                    Text("搜索城市或区县，添加到天气页", color = SearchMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Box(Modifier.padding(horizontal = 18.dp)) {
                CitySearchField(query, enabled = !adding, onChange = { submitQuery(it) }, onSearch = {
                    if (query.isNotBlank()) submitQuery(query)
                })
            }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 24.dp)) {
                if (query.isBlank()) {
                    if (otherCities.isNotEmpty()) {
                        SearchSection("我的城市", "${otherCities.size} 个")
                        otherCities.forEachIndexed { index, city ->
                            if (index > 0) HorizontalDivider(color = Color.White.copy(alpha = .08f))
                            SearchCityRow(city.cityName, city.region.ifBlank { city.country }, true, snapshots[city.cityId], useFahrenheit, enabled = true) {
                                choose(city)
                            }
                        }
                    }
                    SearchSection("热门城市", "点击直接切换")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PopularCities.forEach { name ->
                            SearchChip(name) {
                                val existing = cities.firstOrNull { it.cityName.removeSuffix("市") == name }
                                if (existing != null) choose(existing) else submitQuery(name, fromPopularCity = true)
                            }
                        }
                    }
                    if (recentCities.isNotEmpty()) {
                        SearchSection("最近搜索")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recentCities.forEach { city -> SearchChip(city.cityName, recent = true) { choose(city) } }
                        }
                    }
                    SearchTip("支持按城市名、区县或拼音搜索，例如「hangzhou」「杭州」\n天气数据来源：MSN 天气")
                } else if (loading) {
                    SearchSection("正在搜索「${query.trim()}」…")
                    repeat(3) { SearchPlaceholder() }
                } else if (searchFailed) {
                    SearchMessage("搜索失败", "请检查网络后重试") {
                        TextButton(onClick = { submitQuery(query, fromPopularCity = quickPick) }) { Text("重试") }
                    }
                } else if (results.isEmpty()) {
                    SearchMessage("未找到「${query.trim()}」", "试试搜索城市名、区县或拼音，例如 hangzhou、杭州")
                } else {
                    SearchSection("搜索结果", "${results.size} 条")
                    if (addFailed) Text("无法添加此地点，请重试或选择其他地点", color = Color(0xFFFFC4C4), style = MaterialTheme.typography.bodySmall)
                    results.forEachIndexed { index, place ->
                        if (index > 0) HorizontalDivider(color = Color.White.copy(alpha = .08f))
                        val existing = savedCities[place.savedCityId]
                        val address = place.address
                        val area = listOfNotNull(address?.addressRegion, address?.addressSubregion).filter(String::isNotBlank).distinct().joinToString(" · ")
                        SearchCityRow(
                            place.name ?: "未命名地点", area.ifBlank { address?.text.orEmpty() },
                            existing != null, snapshots[place.savedCityId], useFahrenheit, enabled = !adding,
                        ) { if (!adding) scope.launch { chooseResult(place) } }
                    }
                    SearchTip("点击结果即可添加并切换天气")
                }
            }
        }
    }
}

@Composable
private fun CitySearchField(query: String, enabled: Boolean, onChange: (String) -> Unit, onSearch: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = query,
        onValueChange = onChange,
        enabled = enabled,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics {
            contentDescription = "搜索城市"
        },
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .background(Color.White.copy(alpha = if (focused) .16f else .12f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = if (focused) .46f else .20f), CircleShape)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(19.dp), tint = SearchMuted)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("搜索城市或区县（支持拼音）", color = SearchMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onChange("") }, enabled = enabled) {
                    Box(Modifier.size(26.dp).background(SearchGlass, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Close, "清空搜索", Modifier.size(15.dp), tint = Color.White)
                    }
                }
            }
        },
    )
}

@Composable
private fun SearchSection(title: String, detail: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = SearchMuted, style = MaterialTheme.typography.labelMedium)
        detail?.let { Text(it, color = SearchMuted, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun SearchChip(label: String, recent: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(SearchGlass).border(1.dp, Color.White.copy(alpha = .16f), CircleShape)
            .clickable(onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (recent) Icon(Icons.Outlined.History, null, Modifier.size(15.dp), tint = SearchMuted)
        Text(label, color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SearchCityRow(name: String, area: String, added: Boolean, snapshot: WeatherSnapshot?, useFahrenheit: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClickLabel = if (added) "查看天气" else "添加城市", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(36.dp).background(SearchGlass, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.LocationOn, null, Modifier.size(18.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, Modifier.weight(1f, fill = false), color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (added) Text("已添加", Modifier.background(SearchGlass, CircleShape).padding(horizontal = 6.dp, vertical = 1.dp), color = SearchMuted, style = MaterialTheme.typography.labelSmall)
            }
            if (area.isNotBlank()) Text(area, color = SearchMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (snapshot != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WeatherConditionIcon(snapshot.condition, Modifier.size(28.dp))
                Text(displayTemperature(snapshot.temperatureC, useFahrenheit), color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        Box(Modifier.size(26.dp).background(if (added) AddedGreen.copy(alpha = .18f) else SearchGlass, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (added) Icons.Outlined.Check else Icons.Outlined.Add, null, Modifier.size(15.dp), tint = if (added) AddedGreen else Color.White)
        }
    }
}

@Composable
private fun SearchPlaceholder() {
    val shape = RoundedCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).background(SearchGlass, shape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(.65f).height(12.dp).background(SearchGlass, shape))
            Box(Modifier.fillMaxWidth(.4f).height(10.dp).background(SearchGlass, shape))
        }
        Box(Modifier.size(26.dp).background(SearchGlass, CircleShape))
    }
}

@Composable
private fun SearchMessage(title: String, detail: String, action: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(top = 42.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(64.dp).background(SearchGlass, RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Search, null, Modifier.size(28.dp), tint = SearchMuted)
        }
        Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(detail, color = SearchMuted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        action()
    }
}

@Composable
private fun SearchTip(text: String) {
    Text(text, color = SearchMuted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
}
