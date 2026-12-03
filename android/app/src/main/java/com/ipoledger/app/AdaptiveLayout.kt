package com.ipoledger.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.StackedBarChart
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

private data class NavDestination(val key: String, val outlineIcon: ImageVector, val activeIcon: ImageVector, val railLabel: String)

private val destinations = listOf(
    NavDestination("Home", Icons.Outlined.Home, Icons.Rounded.Home, "Home"),
    NavDestination("IPOs", Icons.AutoMirrored.Outlined.ShowChart, Icons.AutoMirrored.Rounded.ShowChart, "Issues"),
    NavDestination("Applications", Icons.Outlined.SwapHoriz, Icons.Rounded.SwapHoriz, "Apps"),
    NavDestination("People", Icons.Outlined.PeopleOutline, Icons.Rounded.People, "People"),
    NavDestination("More", Icons.Rounded.Menu, Icons.Rounded.Menu, "More")
)

@Composable
fun AdaptiveNavigation(selected: String, window: AdaptiveWindow, choose: (String) -> Unit) {
    val feedback = LocalHapticFeedback.current
    if (window.useRail) {
        Column(
            Modifier
                .width(88.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp)
                .testTag("navigation-rail"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (window.heightDp >= 600) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 10.dp).size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.StackedBarChart,
                            null,
                            Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
            destinations.forEach { dest ->
                val active = selected == dest.key
                NavigationRailItem(
                    selected = active,
                    onClick = {
                        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        choose(dest.key)
                    },
                    icon = { Icon(if (active) dest.activeIcon else dest.outlineIcon, dest.key) },
                    label = if (window.heightDp >= 480) ({
                        Text(
                            dest.railLabel,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }) else null,
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                        indicatorColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    } else {
        val largeText = window.fontScale > 1.3f
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(36.dp), elevation = 10.dp)
                    .testTag("navigation-bar"),
                shape = RoundedCornerShape(36.dp),
                color = Color.Transparent,
                shadowElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (largeText) {
                        Text(
                            text = selected,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        destinations.forEach { dest ->
                            val active = selected == dest.key
                            val fill by animateColorAsState(
                                targetValue = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                label = "nav fill ${dest.key}"
                            )
                            val tint by animateColorAsState(
                                targetValue = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                label = "nav tint ${dest.key}"
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (active) 1f else 0.94f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "nav scale ${dest.key}"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(if (active && !largeText && window.widthDp >= 360) 2f else 1f)
                                    .height(50.dp)
                                    .selectable(
                                        selected = active,
                                        role = Role.Tab,
                                        onClick = {
                                            feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            choose(dest.key)
                                        }
                                    )
                                    .semantics { contentDescription = dest.key },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .fillMaxWidth()
                                        .graphicsLayer { scaleX = scale; scaleY = scale }
                                        .clip(RoundedCornerShape(26.dp))
                                        .background(fill),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (active) dest.activeIcon else dest.outlineIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = tint
                                    )
                                    if (active && !largeText && window.widthDp >= 360) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(dest.railLabel, color = tint, fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
