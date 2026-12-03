package com.ipoledger.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.math.BigDecimal

@Composable
fun AccountDetailsScreen(
    model: LedgerModel,
    initialAccount: String = "",
    onBack: () -> Unit,
    onOpen: (String, JSONObject) -> Unit,
    onReport: () -> Unit
) {
    val data = model.data ?: return
    val k = data.optJSONObject("kpis") ?: JSONObject()
    var selectedAccount by rememberSaveable(initialAccount) { mutableStateOf(initialAccount) }
    var menuOpen by remember { mutableStateOf(false) }

    val accountOptions = remember(model.isAdmin) {
        buildList {
            add("" to "All accounts")
            if (model.isAdmin) add("bank" to "Cash")
            add("advances" to "Advances")
            add("investments" to "Invested")
            add("receivables" to "Receivables")
            add("suspense" to "Reconciliation")
        }
    }

    val segments = remember(data, model.isAdmin) {
        val list = buildList {
            if (model.isAdmin) {
                add(AllocationSegment("bank", "Cash", k.s("cash").toBigDecimalOrNull() ?: BigDecimal.ZERO, SegmentPattern.AuroraGradient))
            }
            add(AllocationSegment("advances", "Advances", k.s("advances").toBigDecimalOrNull() ?: BigDecimal.ZERO, SegmentPattern.Dotted))
            add(AllocationSegment("investments", "Invested", k.s("invested").toBigDecimalOrNull() ?: BigDecimal.ZERO, SegmentPattern.DiagonalHatch))
            val other = (k.s("receivables").toBigDecimalOrNull() ?: BigDecimal.ZERO) +
                (k.s("suspense").toBigDecimalOrNull() ?: BigDecimal.ZERO)
            add(AllocationSegment("receivables", "Other", other, SegmentPattern.VerticalTint))
        }
        list
    }

    val totalCapital = segments.fold(BigDecimal.ZERO) { sum, seg -> sum + seg.amount.max(BigDecimal.ZERO) }
    val displayValue = when (selectedAccount) {
        "bank" -> k.s("cash")
        "advances" -> k.s("advances")
        "investments" -> k.s("invested")
        "receivables" -> k.s("receivables")
        "suspense" -> k.s("suspense")
        else -> if (model.isAdmin) k.s("capital").ifBlank { totalCapital.toPlainString() } else totalCapital.toPlainString()
    }
    val displayLabel = when (selectedAccount) {
        "bank" -> "Available Cash"
        "advances" -> "Participant Advances"
        "investments" -> "Invested in Shares"
        "receivables" -> "Sale Receivables"
        "suspense" -> "Awaiting Reconciliation"
        else -> if (model.isAdmin) "Total Capital" else "Active Capital"
    }
    val realized = k.s("realized").toBigDecimalOrNull() ?: BigDecimal.ZERO
    val realizedPositive = realized.signum() >= 0

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onBack)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(20.dp))
                    }
                }
                Text(
                    "Account Details",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onReport)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MoreVert, "Open reports", Modifier.size(20.dp))
                    }
                }
            }
        }

        item {
            GlassPanel(Modifier.fillMaxWidth(), radius = 28.dp) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            displayLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Box {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { menuOpen = true }
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        accountOptions.find { it.first == selectedAccount }?.second ?: "All accounts",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp))
                                }
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                accountOptions.forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = { selectedAccount = key; menuOpen = false }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(Modifier.weight(1f)) {
                            if (model.hideBalances) {
                                Text(
                                    "₹ •••••••",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                AutoFitMoney(
                                    value = displayValue,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maximum = 32f
                                )
                            }
                        }
                        if (!model.hideBalances) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                            ) {
                                Text(
                                    (if (realizedPositive) "+" else "") + currency(realized.toPlainString()),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (realizedPositive) MintPositive else RoseNegative
                                )
                                Icon(
                                    imageVector = if (realizedPositive) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                    contentDescription = null,
                                    tint = if (realizedPositive) MintPositive else RoseNegative,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    SegmentedAllocationBar(
                        segments = segments,
                        onSelect = { tappedKey ->
                            selectedAccount = if (selectedAccount == tappedKey) "" else tappedKey
                        },
                        height = 84.dp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        segments.filter { it.amount.signum() > 0 }.forEach { seg ->
                            val isSelected = selectedAccount == seg.key
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedAccount = if (isSelected) "" else seg.key }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val dotModifier = Modifier.size(8.dp).clip(CircleShape)
                                when (seg.pattern) {
                                    SegmentPattern.AuroraGradient -> Box(
                                        dotModifier.background(Brush.linearGradient(listOf(AuroraPink, AuroraViolet)))
                                    )
                                    SegmentPattern.Dotted -> Box(dotModifier.background(SlateMuted))
                                    SegmentPattern.DiagonalHatch -> Box(dotModifier.background(MaterialTheme.colorScheme.outline))
                                    SegmentPattern.VerticalTint -> Box(dotModifier.background(AuroraBlue))
                                }
                                Text(
                                    text = seg.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            key(selectedAccount) {
                NativeLedger(
                    data = data,
                    initialAccount = selectedAccount,
                    hideBalances = model.hideBalances,
                    onOpen = onOpen,
                    onReport = onReport
                )
            }
        }
    }
}
