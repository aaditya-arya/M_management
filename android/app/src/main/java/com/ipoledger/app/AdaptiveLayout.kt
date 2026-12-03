package com.ipoledger.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

data class AdaptiveWindow(val widthDp: Int, val heightDp: Int, val fontScale: Float) {
    val useRail: Boolean get() = widthDp >= 600 || (widthDp >= 480 && heightDp < 480)
    val stackAmounts: Boolean get() = (widthDp < 400 && fontScale >= 1.3f) || (widthDp < 600 && fontScale >= 1.6f)
    val compactHeader: Boolean get() = widthDp < 400 || heightDp < 480 || fontScale > 1.3f
}

@Composable
fun currentAdaptiveWindow(): AdaptiveWindow {
    val configuration = LocalConfiguration.current
    return AdaptiveWindow(configuration.screenWidthDp, configuration.screenHeightDp, LocalDensity.current.fontScale)
}

/** Give enlarged text a full line instead of squeezing two monetary columns. */
@Composable
fun AdaptiveAmounts(modifier: Modifier = Modifier, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (currentAdaptiveWindow().stackAmounts) Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth())
    } else Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        first(Modifier.weight(1f)); second(Modifier.weight(1f))
    }
}

val RecordStateSaver = Saver<Pair<String, JSONObject>?, String>(
    save = { value -> value?.let { it.first + "\n" + it.second.toString() } ?: "" },
    restore = { value -> if (value.isBlank()) null else value.substringBefore('\n') to JSONObject(value.substringAfter('\n')) }
)
val StringFieldsSaver = mapSaver<SnapshotStateMap<String, String>>(
    save = { it.toMap() }, restore = { saved -> mutableStateMapOf<String, String>().apply { saved.forEach { (key, value) -> put(key, value as String) } } }
)
val CheckedFieldsSaver = mapSaver<SnapshotStateMap<String, Boolean>>(
    save = { it.toMap() }, restore = { saved -> mutableStateMapOf<String, Boolean>().apply { saved.forEach { (key, value) -> put(key, value as Boolean) } } }
)

private val destinations = listOf("Home" to Icons.Default.Home, "IPOs" to Icons.Default.Business,
    "Applications" to Icons.Default.Description, "People" to Icons.Default.People, "More" to Icons.Default.MoreHoriz)

@Composable
fun AdaptiveNavigation(selected: String, window: AdaptiveWindow, choose: (String) -> Unit) {
    if (window.useRail) Column(Modifier.width(88.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
        .verticalScroll(rememberScrollState()).padding(vertical = 8.dp).testTag("navigation-rail"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (window.heightDp >= 600) { Icon(Icons.Default.StackedBarChart, null, Modifier.padding(vertical = 12.dp).size(26.dp), tint = MaterialTheme.colorScheme.secondary) }
        destinations.forEach { (label, icon) ->
            NavigationRailItem(selected = selected == label, onClick = { choose(label) }, icon = { Icon(icon, label) },
                label = if (window.heightDp >= 480) ({ Text(if (label == "Applications") "IPO apps" else label, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }) else null,
                colors = NavigationRailItemDefaults.colors(selectedIconColor = LedgerInk, indicatorColor = LedgerLime))
        }
    } else NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp).clip(RoundedCornerShape(22.dp))
            .heightIn(min = if (window.fontScale > 1.3f) 104.dp else 80.dp).testTag("navigation-bar")) {
        destinations.forEach { (label, icon) ->
            NavigationBarItem(selected = selected == label, onClick = { choose(label) }, icon = { Icon(icon, label) },
                modifier = Modifier.weight(if (window.fontScale > 1.3f && selected == label) 1.6f else 1f),
                alwaysShowLabel = window.fontScale <= 1.3f,
                label = { Text(if (label == "Applications") "IPO apps" else label, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = LedgerInk, indicatorColor = LedgerLime))
        }
    }
}
