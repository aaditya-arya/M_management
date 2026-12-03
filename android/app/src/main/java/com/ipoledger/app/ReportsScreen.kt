package com.ipoledger.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.URLEncoder

@Composable
fun ReportScreen(model: LedgerModel, save: (String, String) -> Unit) {
    var kind by rememberSaveable { mutableStateOf("capital") }
    var participant by rememberSaveable { mutableStateOf("") }
    var ipo by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Statements from posted journal records. Downloads respect your access permissions and are audited.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ReportChoice(
            "Report",
            kind,
            listOf(
                "capital" to "Capital",
                "ipo" to "Issue performance",
                "participant" to "Participant statement",
                "profit" to "Profit & loss",
                "settlement" to "Settlements",
                "ledger" to "Complete ledger"
            )
        ) { kind = it }
        ReportChoice(
            "Participant",
            participant,
            listOf("" to "All accessible participants") + (model.data?.rows("people")?.map { it.s("id") to it.s("name") } ?: emptyList())
        ) { participant = it }
        ReportChoice(
            "Issue",
            ipo,
            listOf("" to "All issues") + (model.data?.rows("ipos")?.map { it.s("id") to it.s("company") } ?: emptyList())
        ) { ipo = it }
        GlassTextField(
            from,
            { from = it },
            label = { Text("From (YYYY-MM-DD, optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        GlassTextField(
            to,
            { to = it },
            label = { Text("To (YYYY-MM-DD, optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        listOf("pdf", "xlsx", "csv").forEach { format ->
            LiquidButton(
                onClick = {
                    val params = listOf("participant_id" to participant, "ipo_id" to ipo, "start" to from, "end" to to)
                        .filter { it.second.isNotBlank() }
                        .joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
                    save(
                        "/reports/$kind.$format?$params",
                        "ledger-$kind${if (model.data?.optBoolean("demo") == true) "-demo" else ""}.$format"
                    )
                },
                enabled = !model.busy && !model.offline,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save ${format.uppercase()} statement")
            }
        }
        Spacer(Modifier.height(92.dp))
    }
}

@Composable
fun ReportChoice(label: String, value: String, choices: List<Pair<String, String>>, choose: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { open = true }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        choices.find { it.first == value }?.second ?: "All",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(open, { open = false }) {
            choices.forEach { (key, title) ->
                DropdownMenuItem(text = { Text(title) }, onClick = { choose(key); open = false })
            }
        }
    }
}
