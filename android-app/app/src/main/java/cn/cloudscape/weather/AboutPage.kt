package cn.cloudscape.weather

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AboutMuted = Color(0xCCFFFFFF)
private val AboutSecondary = Color(0xAFFFFFFF)
private val Amber = Color(0xFFFFE2A6)
private val TileShape = RoundedCornerShape(11.dp)

@Composable
internal fun AboutPage(
    onCities: () -> Unit,
    useFahrenheit: Boolean,
    onUnitChanged: (Boolean) -> Unit,
    nightMode: Boolean,
    onNightModeChanged: (Boolean) -> Unit,
    autoRefresh: Boolean,
    onAutoRefreshChanged: (Boolean) -> Unit,
    onClearData: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val shape = RoundedCornerShape(24.dp)
            Box(
                Modifier.size(78.dp).shadow(12.dp, shape).background(
                    Brush.linearGradient(0f to Color(0xFF74CBFF), .55f to Color(0xFF2F7BF0), 1f to Color(0xFF1E4FD0)), shape,
                ).border(1.dp, Color.White.copy(alpha = .22f), shape),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.about_weather_logo), null, Modifier.size(54.dp))
            }
            Text("云境天气", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
            Text("简洁、克制的天气体验 · v$version", color = AboutMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
        AboutDisclaimer()
        GlassCard {
            AboutHeading(Icons.Outlined.Dns, "数据来源", "Data Source")
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SourceRow(Icons.Outlined.CloudQueue, "MSN 天气（Microsoft）", "提供实时天气、逐小时与 10 日预报、空气质量和生活指数。")
                Text("访问 MSN 天气 ›", Modifier.clickable(role = Role.Button) {
                    runCatching { uriHandler.openUri("https://www.msn.cn/zh-cn/weather") }
                }.padding(start = 42.dp, top = 4.dp, bottom = 4.dp), color = Color(0xFFB8E3FF), fontSize = 12.sp)
                SourceRow(Icons.Outlined.Search, "MSN 地点联想 AutoSuggest", "城市与区县搜索联想，支持中文名称与拼音检索。")
                SourceRow(Icons.Outlined.WbSunny, "MSN 天气图标库", "天气图标资源，版权归 Microsoft 所有。")
            }
            val shape = RoundedCornerShape(14.dp)
            Text(
                "以上数据与商标归 Microsoft 及其关联公司所有。Android 版通过 MSN 配置接口获取参数，再调用天气总览（overview）和地点搜索（AutoSuggest）。",
                Modifier.fillMaxWidth().padding(top = 12.dp).background(Color.White.copy(alpha = .07f), shape)
                    .border(1.dp, Color.White.copy(alpha = .10f), shape).padding(horizontal = 12.dp, vertical = 10.dp),
                color = AboutMuted, fontSize = 11.sp, lineHeight = 18.sp,
            )
        }
        GlassCard {
            AboutHeading(Icons.Outlined.Tune, "偏好设置", "Settings")
            SettingRow(Icons.Outlined.Apartment, "城市管理", "查看、添加或移除城市", Modifier.clickable(role = Role.Button, onClick = onCities)) {
                SettingChevron()
            }
            SettingDivider()
            SettingRow(Icons.Outlined.Thermostat, "温度单位", "同时影响所有页面的温度显示") {
                UnitSelector(useFahrenheit, onUnitChanged)
            }
            SettingDivider()
            SettingRow(Icons.Outlined.NightsStay, "夜间模式", "深色夜空背景与星光装饰") {
                AboutSwitch("夜间模式", nightMode, onNightModeChanged)
            }
            SettingDivider()
            SettingRow(Icons.Outlined.AccessTime, "自动刷新", "每 30 分钟更新一次天气") {
                AboutSwitch("自动刷新", autoRefresh, onAutoRefreshChanged)
            }
            SettingDivider()
            SettingRow(Icons.Outlined.DeleteOutline, "清除本地数据", "重置城市列表与偏好设置", Modifier.clickable(role = Role.Button, onClick = onClearData)) {
                SettingChevron()
            }
        }
        Text(
            "云境天气 · 学习项目 v$version\nMSN、Microsoft 等名称与商标归其各自权利人所有",
            Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
            color = AboutSecondary, textAlign = TextAlign.Center, fontSize = 11.sp, lineHeight = 20.sp,
        )
    }
}

@Composable
private fun AboutDisclaimer() {
    val shape = RoundedCornerShape(26.dp)
    val gold = Color(0xFFFFC454)
    Column(
        Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(gold.copy(alpha = .24f), gold.copy(alpha = .07f))), shape)
            .border(1.dp, Color(0x75FFD682), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).background(Color(0x40FFCE64), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.WarningAmber, null, Modifier.size(20.dp), tint = Amber)
            }
            Text("免责声明", Modifier.weight(1f).semantics { heading() }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("仅供学习", Modifier.background(Amber.copy(alpha = .22f), CircleShape)
                .border(1.dp, Amber.copy(alpha = .42f), CircleShape).padding(horizontal = 9.dp, vertical = 3.dp),
                color = Amber, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        val emphasis = SpanStyle(color = Amber, fontWeight = FontWeight.SemiBold)
        Text(buildAnnotatedString {
            append("本应用为")
            withStyle(emphasis) { append("个人学习与技术研究项目") }
            append("，并非 MSN / Microsoft 官方应用，与 Microsoft 及其关联公司无任何关联，也未获得其认可或授权。")
        }, color = Color(0xEBFFFFFF), fontSize = 13.sp, lineHeight = 22.sp)
        Text(buildAnnotatedString {
            append("天气数据来自 MSN 天气，仅用于功能演示与技术学习，")
            withStyle(emphasis) { append("不构成任何专业气象建议") }
            append("；实际天气请以当地气象部门发布的信息为准。")
        }, color = Color(0xEBFFFFFF), fontSize = 13.sp, lineHeight = 22.sp)
        Text("请勿将本应用用于任何商业用途。", color = Color(0xEBFFFFFF), fontSize = 13.sp, lineHeight = 22.sp)
    }
}

@Composable
private fun AboutHeading(icon: ImageVector, title: String, hint: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = Color.White)
        Text(title, Modifier.weight(1f).semantics { heading() }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(hint, color = AboutSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AboutIcon(icon)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = AboutMuted, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, detail: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AboutIcon(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = AboutSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        }
        trailing()
    }
}

@Composable
private fun AboutIcon(icon: ImageVector) {
    Box(Modifier.size(32.dp).background(Color.White.copy(alpha = .12f), TileShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(16.dp), tint = Color.White)
    }
}

@Composable
private fun SettingDivider() = HorizontalDivider(color = Color.White.copy(alpha = .08f))

@Composable
private fun SettingChevron() {
    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = AboutSecondary)
}

@Composable
private fun UnitSelector(useFahrenheit: Boolean, onUnitChanged: (Boolean) -> Unit) {
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.selectableGroup().background(Color(0x4D061434), CircleShape).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(false to "°C", true to "°F").forEach { (fahrenheit, label) ->
                val selected = useFahrenheit == fahrenheit
                Box(
                    Modifier.widthIn(min = 44.dp).heightIn(min = 30.dp).clip(CircleShape)
                        .background(if (selected) Color.White else Color.Transparent)
                        .selectable(selected, role = Role.RadioButton, onClick = { onUnitChanged(fahrenheit) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (selected) Color(0xFF16418F) else AboutMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AboutSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Box(
        Modifier.size(48.dp).toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(46.dp, 28.dp).background(if (checked) Color(0xFF4ADE9F) else Color.White.copy(alpha = .20f), CircleShape)
                .border(1.dp, Color.White.copy(alpha = if (checked) .30f else .16f), CircleShape).padding(horizontal = 4.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(20.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
        }
    }
}
