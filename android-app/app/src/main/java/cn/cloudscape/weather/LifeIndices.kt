package cn.cloudscape.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.cloudscape.weather.data.LifeIndex

private val healthAndSafetyIndices = listOf(
    Triple(10, "带伞指数", Icons.Filled.Umbrella),
    Triple(11, "户外运动", Icons.AutoMirrored.Filled.DirectionsRun),
    Triple(2, "紫外线指数", Icons.Filled.WbSunny),
    Triple(12, "驾驶安全", Icons.Filled.DirectionsCar),
    Triple(1, "穿衣指数", Icons.Filled.Checkroom),
    Triple(4, "中暑", Icons.Filled.Thermostat),
    Triple(3, "风寒", Icons.Filled.Thermostat),
)

private val activityIndices = listOf(
    Triple(24, "跑步", Icons.AutoMirrored.Filled.DirectionsRun),
    Triple(26, "步行", Icons.AutoMirrored.Filled.DirectionsWalk),
    Triple(20, "骑行", Icons.AutoMirrored.Filled.DirectionsBike),
    Triple(22, "徒步", Icons.Filled.Landscape),
    Triple(27, "野餐", Icons.Filled.Fastfood),
    Triple(21, "园艺", Icons.Filled.FilterVintage),
    Triple(25, "观星", Icons.Filled.NightsStay),
)

@Composable
internal fun LifeIndices(indices: List<LifeIndex>) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val indicesByType = indices.associateBy { it.subType }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent, contentColor = Color.White) {
            listOf("健康和安全", "活动").forEachIndexed { index, label ->
                Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
            }
        }
        val entries = if (selectedTab == 0) healthAndSafetyIndices else activityIndices
        for ((type, title, icon) in entries) {
            val index = indicesByType[type]
            val status = index?.taskbarSummary?.takeIf { it.isNotBlank() }
                ?: index?.shortSummary?.takeIf { it.isNotBlank() }
                ?: index?.summary?.takeIf { it.isNotBlank() }
            val dotColor = if (status == null) null else when {
                type == 1 -> Color(0xFF9B9FF0)
                index?.category == 1 -> Color(0xFF76DB77)
                index?.category == 2 -> Color(0xFFABD569)
                index?.category == 3 -> Color(0xFFFFD36B)
                index?.category == 4 -> Color(0xFFFFA45B)
                index?.category == 5 -> Color(0xFFFF6371)
                else -> null
            }
            Row(
                modifier = Modifier.fillMaxWidth().background(Color.White.copy(alpha = .08f), RoundedCornerShape(14.dp)).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(34.dp).background(Color.Black.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Color(0xFFA5DCFF), modifier = Modifier.size(19.dp))
                }
                Text(title, modifier = Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(status ?: "暂无数据", modifier = Modifier.weight(1f, fill = false), color = Color(0xFFDCE7FF), style = MaterialTheme.typography.labelMedium)
                dotColor?.let { Box(Modifier.size(8.dp).background(it, CircleShape)) }
            }
        }
    }
}
