package nl.vliegendaapje.waarzijndekids.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import nl.vliegendaapje.waarzijndekids.data.AppData
import nl.vliegendaapje.waarzijndekids.data.Ouder
import nl.vliegendaapje.waarzijndekids.data.Status
import nl.vliegendaapje.waarzijndekids.data.Blok
import nl.vliegendaapje.waarzijndekids.data.BlokTelling
import nl.vliegendaapje.waarzijndekids.data.Inst
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.Planner
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.pct
import nl.vliegendaapje.waarzijndekids.data.fmtDatum
import androidx.compose.ui.Alignment
import java.time.LocalDate

@Composable
fun StatsScherm(open: (Scherm) -> Unit) {
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    val planner = remember(data) { Planner(data) }
    var van by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfYear(1)) }
    var tot by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfYear(LocalDate.now().lengthOfYear())) }
    // pas rekenen vanaf de start van het (eerste) schema
    val start = planner.eersteIngang
    val rekenVan = if (start != null && van.isBefore(start)) start else van
    val telling = remember(data, rekenVan, tot) { planner.tel(rekenVan, tot) }
    val totaal = remember(telling) { telling.values.reduce { a, b -> a.plus(b) } }

    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
    TabRow(selectedTabIndex = tab) {
        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Verdeling") })
        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Wissels") })
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BereikKiezer(van, tot, planner.eersteIngang, data.wissels.mapNotNull { it.laatsteDatum }.maxOrNull()) { a, b -> van = a; tot = b }
        if (start != null && van.isBefore(start)) {
            Text("Gerekend vanaf ${start.format(fmtDatum)} (start van het schema).", style = MaterialTheme.typography.labelSmall)
        }
        if (tab == 1) {
            ToegezegdSaldo(data, inst, van, tot)
            WisselStats(data, inst, van, tot)
            HorizontalDivider()
            WisselOverzicht(open)
        } else {

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Werkelijke verdeling", style = MaterialTheme.typography.titleMedium)
                Blok.entries.forEach { b -> StatRegel(b.label, telling.getValue(b), inst) }
                HorizontalDivider()
                StatRegel("Totaal gemiddeld", totaal, inst, vet = true)
                Text(
                    "Overnachtingen: ${inst.mijnNaam} ${telling.getValue(Blok.AVOND).ik} · ${inst.exNaam} ${telling.getValue(Blok.AVOND).ex}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (totaal.onbekend > 0 && false) {
                    Text(
                        "${totaal.onbekend} blok(ken) vallen buiten het schema en tellen niet mee.",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Schema vs. werkelijk (${inst.mijnNaam})", style = MaterialTheme.typography.titleMedium)
                (Blok.entries.map { it.label to telling.getValue(it) } + listOf("Totaal" to totaal)).forEach { (label, t) ->
                    val n = t.schemaIk + t.schemaEx
                    val schemaPct = if (n == 0) 0.0 else t.schemaIk * 100.0 / n
                    val echtPct = if (n == 0) 0.0 else t.werkelijkIkVergelijk * 100.0 / n
                    val s = t.saldo
                    Text(
                        "$label: schema ${pct(schemaPct)} → werkelijk ${pct(echtPct)}  (${if (s > 0) "+" else ""}$s)",
                        fontWeight = if (label == "Totaal") FontWeight.Bold else FontWeight.Normal
                    )
                }
                Text(saldoTekst(totaal.saldo, inst).replaceFirstChar { it.uppercase() } + " in deze periode.", style = MaterialTheme.typography.bodySmall)
            }
        }
        }
    }
    }
}

@Composable
private fun StatRegel(label: String, t: BlokTelling, inst: Inst, vet: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, fontWeight = if (vet) FontWeight.Bold else FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${t.totaal} blokken", style = MaterialTheme.typography.labelSmall)
        }
        Row(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp)).background(KleurOnbekend.copy(alpha = 0.3f))) {
            if (t.totaal > 0) {
                if (t.ik > 0) Box(Modifier.weight(t.ik.toFloat()).fillMaxHeight().background(KleurIk))
                if (t.ex > 0) Box(Modifier.weight(t.ex.toFloat()).fillMaxHeight().background(KleurEx))
            }
        }
        Row {
            Text("${inst.mijnNaam} ${pct(t.pctIk())}", color = KleurIkTekst, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${inst.exNaam} ${pct(t.pctEx())}", color = KleurExTekst, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun WisselStats(data: AppData, inst: Inst, van: LocalDate, tot: LocalDate) {
    val inPeriode = data.wissels.filter { w ->
        val d = w.eersteDatum ?: return@filter false
        !d.isBefore(van) && !d.isAfter(tot)
    }
    Text("Wisselverzoeken met een eerste datum in deze periode.", style = MaterialTheme.typography.bodySmall)
    listOf<Ouder?>(Ouder.IK, Ouder.EX, null).filter { o -> o != null || inPeriode.any { it.gevraagdDoor == null } }.forEach { o ->
        val v = inPeriode.filter { it.gevraagdDoor == o }
        val akkoord = v.count { it.status == Status.AKKOORD }
        val afgewezen = v.count { it.status == Status.AFGEWEZEN }
        val ingetrokken = v.count { it.status == Status.INGETROKKEN }
        val open = v.count { it.status == Status.VOORGESTELD }
        val beslist = akkoord + afgewezen
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (o == null) "In overleg" else "Gevraagd door ${inst.naam(o)}", style = MaterialTheme.typography.titleMedium, color = ouderTekstKleur(o))
                Text("${v.size} ${if (o == null) "afspraak/afspraken" else "verzoek(en)"}", fontWeight = FontWeight.SemiBold)
                Text("Akkoord: $akkoord · Afgewezen: $afgewezen · Ingetrokken: $ingetrokken · Nog open: $open")
                if (beslist > 0) {
                    val pctAkkoord = akkoord * 100.0 / beslist
                    Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(6.dp)).background(KleurOnbekend.copy(alpha = 0.3f))) {
                        if (akkoord > 0) Box(Modifier.weight(akkoord.toFloat()).fillMaxHeight().background(KleurAkkoord))
                        if (afgewezen > 0) Box(Modifier.weight(afgewezen.toFloat()).fillMaxHeight().background(RandAfgewezen))
                    }
                    Text("${pct(pctAkkoord)} akkoord, ${pct(100 - pctAkkoord)} afgewezen (van de besliste verzoeken)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    val totaal = inPeriode.count { it.gevraagdDoor != null }
    if (totaal > 0) {
        val ik = inPeriode.count { it.gevraagdDoor == Ouder.IK }
        Text(
            "Van alle ${totaal} verzoeken (afspraken in overleg niet meegeteld) kwam ${pct(ik * 100.0 / totaal)} van ${inst.mijnNaam} en ${pct((totaal - ik) * 100.0 / totaal)} van ${inst.exNaam}.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** Aantal toegezegde wissels per ouder (verzoek van de ander, status akkoord) en het verschil. */
@Composable
private fun ToegezegdSaldo(data: AppData, inst: Inst, van: LocalDate, tot: LocalDate) {
    val inPeriode = data.wissels.filter { w ->
        val d = w.eersteDatum ?: return@filter false
        !d.isBefore(van) && !d.isAfter(tot) && w.status == Status.AKKOORD
    }
    val ikGaf = inPeriode.count { it.gevraagdDoor == Ouder.EX }   // ik heb toegezegd
    val exGaf = inPeriode.count { it.gevraagdDoor == Ouder.IK }   // ex heeft toegestaan
    val verschil = ikGaf - exGaf
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Toegezegde wissels", fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(inst.mijnNaam, color = ouderTekstKleur(Ouder.IK), fontWeight = FontWeight.SemiBold)
                    Text("$ikGaf", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("toegezegd", style = MaterialTheme.typography.labelSmall)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(inst.exNaam, color = ouderTekstKleur(Ouder.EX), fontWeight = FontWeight.SemiBold)
                    Text("$exGaf", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("toegestaan", style = MaterialTheme.typography.labelSmall)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text("Saldo: ${if (verschil > 0) "+" else ""}$verschil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                when {
                    verschil > 0 -> "${inst.mijnNaam} heeft $verschil wissel(s) meer toegezegd dan ${inst.exNaam}"
                    verschil < 0 -> "${inst.exNaam} heeft ${-verschil} wissel(s) meer toegestaan dan ${inst.mijnNaam}"
                    else -> "Evenveel wissels toegezegd"
                },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
