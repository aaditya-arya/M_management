package com.ipoledger.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Statements from posted journal records. Downloads respect your access permissions and are audited.", fontSize = 13.sp)
        ReportChoice("Report", kind, listOf("capital" to "Capital", "ipo" to "IPO performance", "participant" to "Participant statement", "profit" to "Profit & loss", "settlement" to "Settlements", "ledger" to "Complete ledger")) { kind = it }
        ReportChoice("Participant", participant, listOf("" to "All accessible participants") + (model.data?.rows("people")?.map { it.s("id") to it.s("name") } ?: emptyList())) { participant = it }
        ReportChoice("IPO", ipo, listOf("" to "All IPOs") + (model.data?.rows("ipos")?.map { it.s("id") to it.s("company") } ?: emptyList())) { ipo = it }
        OutlinedTextField(from, { from = it }, label = { Text("From (YYYY-MM-DD, optional)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(to, { to = it }, label = { Text("To (YYYY-MM-DD, optional)") }, modifier = Modifier.fillMaxWidth())
        listOf("pdf", "xlsx", "csv").forEach { format ->
            Button(onClick = {
                val params = listOf("participant_id" to participant, "ipo_id" to ipo, "start" to from, "end" to to).filter { it.second.isNotBlank() }
                    .joinToString("&") { (key,value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
                save("/reports/$kind.$format?$params", "ipo-ledger-$kind${if (model.data?.optBoolean("demo") == true) "-demo" else ""}.$format")
            }, enabled = !model.busy && !model.offline, modifier = Modifier.fillMaxWidth()) { Text("Save ${format.uppercase()} statement") }
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
fun ReportChoice(label:String, value:String, choices:List<Pair<String,String>>, choose:(String)->Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={open=true}, modifier=Modifier.fillMaxWidth()) { Text("$label: ${choices.find{it.first==value}?.second?:"All"}") }
        DropdownMenu(open,{open=false}) { choices.forEach { (key,title) -> DropdownMenuItem(text={Text(title)},onClick={choose(key);open=false}) } }
    }
}
