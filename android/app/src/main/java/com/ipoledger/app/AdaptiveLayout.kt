package com.ipoledger.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
    } else {
        val largeText = window.fontScale > 1.3f
        Surface(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).testTag("navigation-bar"),
            shape = RoundedCornerShape(28.dp), color = Color.Transparent, shadowElevation = 18.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.background(glassBrush()).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (largeText) Text(selected, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    destinations.forEach { (label, icon) ->
                        val active = selected == label
                        val fill by animateColorAsState(if (active) MaterialTheme.colorScheme.primary else Color.Transparent, label = "destination selection")
                        val tint by animateColorAsState(if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, label = "destination icon")
                        Row(Modifier.weight(if (active && !largeText) 1.8f else 1f).animateContentSize()
                            .clip(RoundedCornerShape(21.dp)).background(fill)
                            .selectable(active, role = Role.Tab, onClick = { choose(label) })
                            .semantics { contentDescription = label }.heightIn(min = 50.dp).padding(horizontal = 5.dp),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, Modifier.size(22.dp), tint = tint)
                            if (active && !largeText) {
                                Spacer(Modifier.width(5.dp))
                                Text(if (label == "Applications") "Apps" else label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
