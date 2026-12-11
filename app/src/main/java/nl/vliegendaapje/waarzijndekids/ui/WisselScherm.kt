package nl.vliegendaapje.waarzijndekids.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import nl.vliegendaapje.waarzijndekids.data.fmtDatum
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.vliegendaapje.waarzijndekids.data.Blok
import nl.vliegendaapje.waarzijndekids.data.Inst
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.Manier
import nl.vliegendaapje.waarzijndekids.data.Ouder
import nl.vliegendaapje.waarzijndekids.data.Planner
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.Status
import nl.vliegendaapje.waarzijndekids.data.Wijziging
import nl.vliegendaapje.waarzijndekids.data.Wissel
import nl.vliegendaapje.waarzijndekids.data.beschrijfWijzigingen
import nl.vliegendaapje.waarzijndekids.data.beschrijfWissel
import nl.vliegendaapje.waarzijndekids.data.fmtDatumLang
import nl.vliegendaapje.waarzijndekids.data.tijdstip
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun WisselScherm(id: String?, startDatum: LocalDate?, klaar: () -> Unit) {
    val ctx = LocalContext.current
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    val bestaand = remember(id) { id?.let { i -> Repo.data.value.wissels.find { it.id == i } } }
    val zonderDeze = remember(data, id) { Planner(data.copy(wissels = data.wissels.filter { it.id != id })) }

    val datums = remember {
        mutableStateListOf<LocalDate>().apply {
            if (bestaand != null) addAll(bestaand.wijzigingen.map { it.datum }.distinct().sorted())
            else if (startDatum != null) add(startDatum)
        }
    }
    val keuzes = remember {
        mutableStateMapOf<Pair<LocalDate, Blok>, Ouder>().apply {
            bestaand?.wijzigingen?.forEach { put(it.datum to it.blok, it.naar) }
        }
    }
    var reden by remember { mutableStateOf(bestaand?.reden ?: "") }
    var manier by remember { mutableStateOf(bestaand?.manier ?: Manier.APP) }
    var status by remember { mutableStateOf(bestaand?.status ?: Status.AKKOORD) }
    var gevraagd by remember { mutableStateOf<Ouder?>(if (bestaand != null) bestaand.gevraagdDoor else Ouder.EX) }
    var notitie by remember { mutableStateOf(bestaand?.notitie ?: "") }
    val bewijs = remember { mutableStateListOf<String>().apply { bestaand?.bewijs?.let { addAll(it) } } }
    var groot by remember { mutableStateOf<String?>(null) }
    var verwijderVraag by remember { mutableStateOf(false) }
    var periodeOpen by remember { mutableStateOf(false) }

    val kiezer = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val naam = kopieerBewijs(ctx, uri)
            if (naam != null) bewijs.add(naam) else Toast.makeText(ctx, "Kon screenshot niet toevoegen", Toast.LENGTH_SHORT).show()
        }
    }

    fun opslaan() {
        val wijz = keuzes.entries
            .filter { it.key.first in datums }
            .map { Wijziging(it.key.first, it.key.second, it.value) }
            .sortedWith(compareBy({ it.datum }, { it.blok }))
        if (wijz.isEmpty()) {
            Toast.makeText(ctx, "Kies minstens één moment dat anders wordt", Toast.LENGTH_SHORT).show()
            return
        }
        val w = (bestaand ?: Wissel()).copy(
            status = status, wijzigingen = wijz, reden = reden.trim(), manier = manier,
            gevraagdDoor = gevraagd, bewijs = bewijs.toList(), notitie = notitie.trim(),
            gewijzigd = System.currentTimeMillis()
        )
        if (bestaand == null) {
            Repo.wijzig("Wissel toegevoegd", beschrijfWissel(w, inst)) { it.copy(wissels = it.wissels + w) }
        } else {
            val statusTekst = if (bestaand.status != w.status) "Status ${bestaand.status.label} → ${w.status.label}. " else ""
            Repo.wijzig("Wissel gewijzigd", statusTekst + beschrijfWissel(w, inst)) { a ->
                a.copy(wissels = a.wissels.map { if (it.id == w.id) w else it })
            }
        }
        klaar()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (bestaand != null) {
            Text("Vastgelegd op ${tijdstip(bestaand.aangemaakt)}", style = MaterialTheme.typography.bodySmall)
        }
        Sectie("Welke momenten worden anders?")
        datums.forEach { d ->
            DatumWijzigKaart(d, zonderDeze, inst, keuzes) {
                datums.remove(d)
                Blok.entries.forEach { keuzes.remove(d to it) }
            }
        }
        OutlinedButton(onClick = {
            kiesDatum(ctx, datums.lastOrNull()?.plusDays(1) ?: LocalDate.now()) { d ->
                if (d !in datums) {
                    val nieuw = (datums + d).sorted()
                    datums.clear(); datums.addAll(nieuw)
                }
            }
        }) {
            Icon(Icons.Filled.Add, null); Text(" Dag toevoegen")
        }
        OutlinedButton(onClick = { periodeOpen = true }) {
            Icon(Icons.Filled.DateRange, null); Text(" Periode toevoegen")
        }

        Sectie("Op verzoek van")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ouder.entries.forEach { o ->
                FilterChip(selected = gevraagd == o, onClick = { gevraagd = o }, label = { Text(inst.naam(o)) })
            }
            FilterChip(selected = gevraagd == null, onClick = { gevraagd = null }, label = { Text("In overleg") })
        }

        OutlinedTextField(
            value = reden, onValueChange = { reden = it }, label = { Text("Reden") },
            modifier = Modifier.fillMaxWidth(), minLines = 2
        )

        Sectie("Hoe afgesproken?")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Manier.entries.forEach { m ->
                FilterChip(selected = manier == m, onClick = { manier = m }, label = { Text(m.label) })
            }
        }

        Sectie("Status")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Status.entries.filter { it != Status.INGETROKKEN || status == it }.forEach { s ->
                FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s.label) })
            }
        }
        Text(
            "Alleen wissels met status Akkoord tellen mee in het schema. Voorstellen zie je met een gele rand.",
            style = MaterialTheme.typography.bodySmall
        )

        Sectie("Bewijs")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            bewijs.forEach { naam ->
                Box {
                    BewijsThumb(naam, 96.dp) { groot = naam }
                    IconButton(onClick = { bewijs.remove(naam) }, modifier = Modifier.align(Alignment.TopEnd).size(28.dp)) {
                        Icon(Icons.Filled.Close, "Verwijderen")
                    }
                }
            }
        }
        OutlinedButton(onClick = {
            kiezer.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) {
            Icon(Icons.Filled.Add, null); Text(if (bewijs.isEmpty()) " Screenshot toevoegen" else " Nog een screenshot")
        }

        OutlinedTextField(
            value = notitie, onValueChange = { notitie = it }, label = { Text("Notitie (optioneel)") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { opslaan() }, modifier = Modifier.weight(1f)) { Text("Opslaan") }
            if (bestaand != null) {
                OutlinedButton(onClick = { verwijderVraag = true }) {
                    Icon(Icons.Filled.Delete, null); Text(" Verwijderen")
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    groot?.let { GrootBeeld(it) { groot = null } }

    if (periodeOpen) {
        PeriodeWisselDialoog(
            inst = inst,
            start = datums.lastOrNull() ?: startDatum ?: LocalDate.now(),
            onSluit = { periodeOpen = false }
        ) { vanD, vanB, totD, totB, naar ->
            var d = vanD
            var b = vanB
            val nieuweDatums = (datums.toList()).toMutableSet()
            while (true) {
                keuzes[d to b] = naar
                nieuweDatums += d
                if (d == totD && b == totB) break
                if (b == Blok.AVOND) { d = d.plusDays(1); b = Blok.OCHTEND } else b = Blok.entries[b.ordinal + 1]
            }
            datums.clear(); datums.addAll(nieuweDatums.sorted())
            periodeOpen = false
        }
    }

    if (verwijderVraag && bestaand != null) {
        AlertDialog(
            onDismissRequest = { verwijderVraag = false },
            title = { Text("Wissel verwijderen?") },
            text = { Text("Tip: zet de status liever op Afgewezen, dan blijft de afspraak zichtbaar. Verwijderen wordt wel in het logboek vastgelegd.") },
            confirmButton = {
                TextButton(onClick = {
                    Repo.wijzig("Wissel verwijderd", beschrijfWissel(bestaand, inst)) { a ->
                        a.copy(wissels = a.wissels.filter { it.id != bestaand.id })
                    }
                    verwijderVraag = false
                    klaar()
                }) { Text("Verwijderen") }
            },
            dismissButton = { TextButton(onClick = { verwijderVraag = false }) { Text("Annuleren") } }
        )
    }
}

@Composable
private fun DatumWijzigKaart(
    d: LocalDate,
    planner: Planner,
    inst: Inst,
    keuzes: SnapshotStateMap<Pair<LocalDate, Blok>, Ouder>,
    onVerwijder: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.format(fmtDatumLang).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onVerwijder) { Icon(Icons.Filled.Close, "Dag weghalen") }
            }
            Blok.entries.forEach { b ->
                val nu = planner.actueel(d, b)
                Text("${b.label} — nu: ${nu?.let { inst.naam(it) } ?: "geen schema"}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = keuzes[d to b] == null, onClick = { keuzes.remove(d to b) }, label = { Text("Blijft") })
                    Ouder.entries.forEach { o ->
                        FilterChip(selected = keuzes[d to b] == o, onClick = { keuzes[d to b] = o }, label = { Text(inst.naam(o)) })
                    }
                }
            }
            Text("De ochtend volgt automatisch uit de avond ervoor; wijzig hem hier alleen als hij afwijkt.", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Saldo in blokken, statusfilter en lijst van alle wissels (onderdeel van Verdeling → Wissels). */
@Composable
fun WisselOverzicht(open: (Scherm) -> Unit) {
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    var filter by remember { mutableStateOf<Status?>(null) }
    val planner = remember(data) { Planner(data) }
    val vandaag = LocalDate.now()
    var open_ by remember { mutableStateOf(false) }
    // afspraken 'in overleg' zijn geen wissels op verzoek en horen niet in deze lijst
    val opVerzoek = data.wissels.filter { it.gevraagdDoor != null }
    val lijst = opVerzoek.filter { filter == null || it.status == filter }.sortedByDescending { it.eersteDatum }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open_ = !open_ }, verticalAlignment = Alignment.CenterVertically) {
            Icon(if (open_) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open_) "Inklappen" else "Uitklappen")
            Text(" Alle wissels (${opVerzoek.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { open(Scherm.WisselBewerk(null, LocalDate.now())) }) {
                Icon(Icons.Filled.Add, null); Text(" Nieuwe wissel")
            }
        }
        if (open_) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("Alle (${opVerzoek.size})") })
            Status.entries.filter { it != Status.INGETROKKEN }.forEach { s ->
                val n = opVerzoek.count { it.status == s }
                FilterChip(selected = filter == s, onClick = { filter = s }, label = { Text("${s.label} ($n)") })
            }
        }
        if (lijst.isEmpty()) Text("Nog geen wissels.", modifier = Modifier.padding(8.dp))
        lijst.forEach { w ->
            Card(
                onClick = { open(Scherm.WisselBewerk(w.id, null)) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            w.status.label, fontWeight = FontWeight.Bold,
                            color = when (w.status) {
                                Status.AKKOORD -> KleurAkkoord
                                Status.VOORGESTELD -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.outline
                            }
                        )
                        Text("  ·  ${w.manier.label}  ·  ${inst.herkomst(w.gevraagdDoor)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(beschrijfWijzigingen(w, inst), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (w.reden.isNotBlank()) Text("Reden: ${w.reden}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (w.bewijs.isNotEmpty()) Text("📎 ${w.bewijs.size} screenshot(s)", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    }
}

fun saldoTekst(n: Int, inst: Inst): String = when {
    n > 0 -> "${inst.mijnNaam} had de kinderen $n blok(ken) vaker dan afgesproken"
    n < 0 -> "${inst.exNaam} had de kinderen ${abs(n)} blok(ken) vaker dan afgesproken"
    else -> "in balans"
}

/** Kies begin en einde (datum + blok) en bij wie de kinderen in die hele periode zijn. */
@Composable
private fun PeriodeWisselDialoog(
    inst: Inst,
    start: LocalDate,
    onSluit: () -> Unit,
    onToevoegen: (LocalDate, Blok, LocalDate, Blok, Ouder) -> Unit
) {
    val ctx = LocalContext.current
    var vanD by remember { mutableStateOf(start) }
    var vanB by remember { mutableStateOf(Blok.MIDDAG) }
    var totD by remember { mutableStateOf(start.plusDays(1)) }
    var totB by remember { mutableStateOf(Blok.OCHTEND) }
    var naar by remember { mutableStateOf(Ouder.IK) }
    val geldig = totD.isAfter(vanD) || (totD == vanD && totB.ordinal >= vanB.ordinal)

    @Composable
    fun blokKeuze(huidig: Blok, zet: (Blok) -> Unit) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Blok.entries.forEach { b -> FilterChip(selected = huidig == b, onClick = { zet(b) }, label = { Text(b.kort) }) }
        }
    }

    AlertDialog(
        onDismissRequest = onSluit,
        title = { Text("Periode wisselen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Vanaf", fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { kiesDatum(ctx, vanD) { vanD = it; if (totD.isBefore(it)) totD = it } }) {
                    Text(vanD.format(fmtDatumLang))
                }
                blokKeuze(vanB) { vanB = it }
                Text("Tot en met", fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { kiesDatum(ctx, totD) { totD = it } }) {
                    Text(totD.format(fmtDatumLang))
                }
                blokKeuze(totB) { totB = it }
                Text("Kinderen in deze periode bij", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Ouder.entries.forEach { o -> FilterChip(selected = naar == o, onClick = { naar = o }, label = { Text(inst.naam(o)) }) }
                }
                if (!geldig) Text("Het einde ligt vóór het begin.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                else Text(
                    "Alle blokken van ${vanD.format(fmtDatum)} ${vanB.kort.lowercase()} t/m ${totD.format(fmtDatum)} ${totB.kort.lowercase()} worden ${inst.naam(naar)}. Daarna kun je per dag nog aanpassen.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(enabled = geldig, onClick = { onToevoegen(vanD, vanB, totD, totB, naar) }) { Text("Toevoegen") }
        },
        dismissButton = { TextButton(onClick = onSluit) { Text("Annuleren") } }
    )
}
