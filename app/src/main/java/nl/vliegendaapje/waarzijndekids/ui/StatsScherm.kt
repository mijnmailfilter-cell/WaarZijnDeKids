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
import nl.vliegendaapje.waarzijndekids.data.Wissel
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
    listOf(Ouder.IK, Ouder.EX).forEach { o ->
        val v = inPeriode.filter { it.gevraagdDoor == o }
        val akkoord = v.count { it.status == Status.AKKOORD }
        val afgewezen = v.count { it.status == Status.AFGEWEZEN }
        val open = v.count { it.status == Status.VOORGESTELD }
        val beslist = akkoord + afgewezen
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (o == null) "In overleg" else "Gevraagd door ${inst.naam(o)}", style = MaterialTheme.typography.titleMedium, color = ouderTekstKleur(o))
                Text("${v.size} ${if (o == null) "afspraak/afspraken" else "verzoek(en)"}", fontWeight = FontWeight.SemiBold)
                Text("Akkoord: $akkoord")
                Text("Afgewezen: $afgewezen")
                Text("Nog open: $open")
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

/** Aantal blokken dat een wissel werkelijk verandert (een avond telt ook de ochtend erna mee). */
fun geruildeBlokken(data: AppData, w: Wissel): Int {
    val zonder = Planner(data.copy(wissels = data.wissels.filter { it.id != w.id }))
    val expliciet = w.wijzigingen.map { it.datum to it.blok }.toSet()
    var n = 0
    w.wijzigingen.forEach { z ->
        if (zonder.actueel(z.datum, z.blok) != z.naar) n++
        if (z.blok == Blok.AVOND) {
            val ochtend = z.datum.plusDays(1)
            if ((ochtend to Blok.OCHTEND) !in expliciet && zonder.actueel(ochtend, Blok.OCHTEND) != z.naar) n++
        }
    }
    return n
}

/** Toegezegde verzoeken en geruilde blokken per ouder (verzoek van de ander, status akkoord). */
@Composable
private fun ToegezegdSaldo(data: AppData, inst: Inst, van: LocalDate, tot: LocalDate) {
    val inPeriode = data.wissels.filter { w ->
        val d = w.eersteDatum ?: return@filter false
        !d.isBefore(van) && !d.isAfter(tot) && w.status == Status.AKKOORD && w.gevraagdDoor != null
    }
    val blokken = remember(data, van, tot) { inPeriode.associate { it.id to geruildeBlokken(data, it) } }
    val ikVerzoeken = inPeriode.filter { it.gevraagdDoor == Ouder.EX }   // door mij toegezegd
    val exVerzoeken = inPeriode.filter { it.gevraagdDoor == Ouder.IK }   // door ex toegezegd
    val ikBlokken = ikVerzoeken.sumOf { blokken[it.id] ?: 0 }
    val exBlokken = exVerzoeken.sumOf { blokken[it.id] ?: 0 }
    fun plus(n: Int) = if (n > 0) "+$n" else "$n"

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text("Wissels", fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
            @Composable
            fun rij(label: String, links: String, rechts: String, kop: Boolean = false, groot: Boolean = false) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    listOf(links to Ouder.IK, rechts to Ouder.EX).forEach { (t, o) ->
                        Text(
                            t, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = if (kop || groot) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (kop) ouderTekstKleur(o) else MaterialTheme.colorScheme.onPrimaryContainer,
                            style = if (groot) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
            rij("", inst.mijnNaam, inst.exNaam, kop = true)
            rij("Verzoeken", "${ikVerzoeken.size}", "${exVerzoeken.size}", groot = true)
            rij("Blokken", "$ikBlokken", "$exBlokken", groot = true)
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text(
                "Saldo: verzoeken ${plus(ikVerzoeken.size - exVerzoeken.size)} · blokken ${plus(ikBlokken - exBlokken)}",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
