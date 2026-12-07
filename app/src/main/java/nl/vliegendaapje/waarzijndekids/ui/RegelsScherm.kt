package nl.vliegendaapje.waarzijndekids.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.vliegendaapje.waarzijndekids.data.Besluit
import nl.vliegendaapje.waarzijndekids.data.Blok
import nl.vliegendaapje.waarzijndekids.data.Inst
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.NL
import nl.vliegendaapje.waarzijndekids.data.Ouder
import nl.vliegendaapje.waarzijndekids.data.Planner
import nl.vliegendaapje.waarzijndekids.data.Regel
import nl.vliegendaapje.waarzijndekids.data.RegelHit
import nl.vliegendaapje.waarzijndekids.data.RegelSoort
import nl.vliegendaapje.waarzijndekids.data.RegelVerdeling
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.fmtDatum
import nl.vliegendaapje.waarzijndekids.data.heeft53Weken
import nl.vliegendaapje.waarzijndekids.data.week53Sleutel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val fmtDagMaand = DateTimeFormatter.ofPattern("d MMMM", NL)

fun regelBlokken(r: Regel): String =
    listOfNotNull(
        if (r.nachtVoor) "nacht ervoor" else null,
        if (r.middag) "middag" else null,
        if (r.nachtNa) "nacht erna" else null
    ).joinToString(", ").ifEmpty { "geen blokken" }

fun regelVerdelingTekst(r: Regel, inst: Inst): String =
    if (r.verdeling == RegelVerdeling.ALTIJD) "Altijd bij ${inst.naam(r.ouder)}"
    else "Even jaren bij ${inst.naam(r.ouder)}, oneven bij ${inst.naam(r.ouder.ander())}"

@Composable
fun RegelsScherm(open: (Scherm) -> Unit) {
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    var bewerk by remember { mutableStateOf<Regel?>(null) }
    var nieuwSoort by remember { mutableStateOf<RegelSoort?>(null) }
    val verjaardagen = data.regels.filter { it.soort == RegelSoort.VERJAARDAG }.sortedWith(compareBy({ it.maand }, { it.dag }))
    val feestdagen = data.regels.filter { it.soort == RegelSoort.FEESTDAG }
        .sortedBy { it.datumIn(LocalDate.now().year).dayOfYear }
    val jaar = LocalDate.now().year

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                "Hier leg je de vaste afspraken één keer vast. Bijzondere dagen gaan vóór het vaste schema; " +
                    "een wissel gaat daar weer vóór. Elke keer dat een bijzondere dag eraan komt, kies je of het zo blijft.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { open(Scherm.Schema) }, modifier = Modifier.weight(1f)) { Text("Vast schema") }
                OutlinedButton(onClick = { open(Scherm.Bijzonder) }, modifier = Modifier.weight(1f)) { Text("Keuzes per jaar") }
            }
        }

        item { Sectie("Verjaardagen") }
        if (verjaardagen.isEmpty()) item { Text("Nog geen verjaardagen.", style = MaterialTheme.typography.bodySmall) }
        items(verjaardagen, key = { it.id }) { r ->
            RegelRij(r, inst, toonVink = false) { bewerk = r }
        }
        item {
            OutlinedButton(onClick = { nieuwSoort = RegelSoort.VERJAARDAG }) { Icon(Icons.Filled.Add, null); Text(" Verjaardag toevoegen") }
        }

        item { Sectie("Feestdagen") }
        item { Text("Vink aan welke feestdagen onder de regeling vallen en tik erop om in te stellen wie de even jaren heeft.", style = MaterialTheme.typography.bodySmall) }
        items(feestdagen, key = { it.id }) { r ->
            RegelRij(r, inst, toonVink = true) { bewerk = r }
        }
        item {
            OutlinedButton(onClick = { nieuwSoort = RegelSoort.FEESTDAG }) { Icon(Icons.Filled.Add, null); Text(" Eigen dag toevoegen") }
        }

        item { Sectie("Jaren met 53 weken") }
        item {
            val jaren = (jaar..jaar + 12).filter { heeft53Weken(it) }
            Text(
                "In ${jaren.joinToString(", ")} is er een week 53. Daarna volgen twee oneven weken achter elkaar; " +
                    "volgens de regeling bepalen jullie dat weekend in overleg. De app waarschuwt in die week.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    bewerk?.let { r -> RegelDialoog(r, r.soort, inst) { bewerk = null } }
    nieuwSoort?.let { s -> RegelDialoog(null, s, inst) { nieuwSoort = null } }
}

@Composable
private fun RegelRij(r: Regel, inst: Inst, toonVink: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (toonVink) {
                Checkbox(checked = r.actief, onCheckedChange = { v ->
                    Repo.wijzig(if (v) "Regel aangezet" else "Regel uitgezet", "${r.naam}: ${regelVerdelingTekst(r, inst)}") { a ->
                        a.copy(regels = a.regels.map { if (it.id == r.id) it.copy(actief = v) else it })
                    }
                })
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                val datum = if (r.feestdag != null) "datum ${LocalDate.now().year}: ${r.datumIn(LocalDate.now().year).format(fmtDatum)}"
                else runCatching { LocalDate.of(2000, r.maand, r.dag).format(fmtDagMaand) }.getOrDefault("${r.dag}-${r.maand}")
                Text(r.naam, fontWeight = FontWeight.SemiBold)
                Text(datum, style = MaterialTheme.typography.bodySmall)
                if (r.actief) Text("${regelVerdelingTekst(r, inst)} · ${regelBlokken(r)}", style = MaterialTheme.typography.bodySmall)
                else Text("valt niet onder de regeling", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable
private fun RegelDialoog(bestaand: Regel?, soort: RegelSoort, inst: Inst, onSluit: () -> Unit) {
    val ctx = LocalContext.current
    val vast = bestaand?.feestdag != null
    var naam by remember { mutableStateOf(bestaand?.naam ?: "") }
    var maand by remember { mutableStateOf(bestaand?.maand ?: LocalDate.now().monthValue) }
    var dag by remember { mutableStateOf(bestaand?.dag ?: LocalDate.now().dayOfMonth) }
    var actief by remember { mutableStateOf(bestaand?.actief ?: true) }
    var verdeling by remember { mutableStateOf(bestaand?.verdeling ?: RegelVerdeling.OM_HET_JAAR) }
    var ouder by remember { mutableStateOf(bestaand?.ouder ?: Ouder.IK) }
    var nachtVoor by remember { mutableStateOf(bestaand?.nachtVoor ?: (soort == RegelSoort.VERJAARDAG)) }
    var middag by remember { mutableStateOf(bestaand?.middag ?: true) }
    var nachtNa by remember { mutableStateOf(bestaand?.nachtNa ?: (soort == RegelSoort.VERJAARDAG)) }
    var verwijderVraag by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onSluit,
        title = { Text(if (vast) naam else if (bestaand == null) "${soort.label} toevoegen" else "${soort.label} bewerken") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!vast) {
                    OutlinedTextField(
                        value = naam, onValueChange = { naam = it }, singleLine = true,
                        label = { Text(if (soort == RegelSoort.VERJAARDAG) "Naam (bijv. Verjaardag Daniel)" else "Naam") }
                    )
                    OutlinedButton(onClick = {
                        kiesDatum(ctx, runCatching { LocalDate.of(2000, maand, dag) }.getOrDefault(LocalDate.now())) { maand = it.monthValue; dag = it.dayOfMonth }
                    }) {
                        Text("Datum: " + runCatching { LocalDate.of(2000, maand, dag).format(fmtDagMaand) }.getOrDefault("$dag-$maand") + " (elk jaar)")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Valt onder de regeling", modifier = Modifier.weight(1f))
                    Switch(checked = actief, onCheckedChange = { actief = it })
                }
                Text("Verdeling", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RegelVerdeling.entries.forEach { v ->
                        FilterChip(selected = verdeling == v, onClick = { verdeling = v }, label = { Text(v.label) })
                    }
                }
                Text(if (verdeling == RegelVerdeling.OM_HET_JAAR) "Even jaren bij:" else "Altijd bij:")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Ouder.entries.forEach { o ->
                        FilterChip(selected = ouder == o, onClick = { ouder = o }, label = { Text(inst.naam(o)) })
                    }
                }
                if (verdeling == RegelVerdeling.OM_HET_JAAR) {
                    Text("Oneven jaren bij: ${inst.naam(ouder.ander())}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Welke blokken", fontWeight = FontWeight.SemiBold)
                Vinkje("Avond & nacht vóór de dag", nachtVoor) { nachtVoor = it }
                Vinkje("Middag (de dag zelf)", middag) { middag = it }
                Vinkje("Avond & nacht van de dag", nachtNa) { nachtNa = it }
                Text("De ochtenden volgen automatisch uit de nachten.", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val r = (bestaand ?: Regel(soort = soort, naam = "")).copy(
                    naam = if (vast) bestaand!!.naam else naam.trim().ifEmpty { soort.label },
                    maand = maand, dag = dag, actief = actief, verdeling = verdeling, ouder = ouder,
                    nachtVoor = nachtVoor, middag = middag, nachtNa = nachtNa
                )
                Repo.wijzig(
                    if (bestaand == null) "Regel toegevoegd" else "Regel gewijzigd",
                    "${r.naam}: ${if (r.actief) regelVerdelingTekst(r, inst) + " (" + regelBlokken(r) + ")" else "valt niet onder de regeling"}"
                ) { a -> a.copy(regels = a.regels.filter { it.id != r.id } + r) }
                onSluit()
            }) { Text("Opslaan") }
        },
        dismissButton = {
            Row {
                if (bestaand != null && !vast) TextButton(onClick = { verwijderVraag = true }) {
                    Text("Verwijderen", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onSluit) { Text("Annuleren") }
            }
        }
    )

    if (verwijderVraag && bestaand != null) {
        AlertDialog(
            onDismissRequest = { verwijderVraag = false },
            title = { Text("${bestaand.naam} verwijderen?") },
            confirmButton = {
                TextButton(onClick = {
                    Repo.wijzig("Regel verwijderd", bestaand.naam) { a -> a.copy(regels = a.regels.filter { it.id != bestaand.id }) }
                    verwijderVraag = false
                    onSluit()
                }) { Text("Verwijderen") }
            },
            dismissButton = { TextButton(onClick = { verwijderVraag = false }) { Text("Annuleren") } }
        )
    }
}

@Composable
private fun Vinkje(tekst: String, waarde: Boolean, onWijzig: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onWijzig(!waarde) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = waarde, onCheckedChange = onWijzig)
        Text(tekst)
    }
}

/** Kaart met een bijzondere dag en de keuze: zo laten / niet toepassen / wissel maken. */
@Composable
fun RegelBesluitKaart(h: RegelHit, inst: Inst, planner: Planner, open: ((Scherm) -> Unit)? = null) {
    // vergelijk de regel met het gewone schema, per blok
    val blokken = listOfNotNull(
        if (h.regel.nachtVoor) h.datum.minusDays(1) to Blok.AVOND else null,
        if (h.regel.middag) h.datum to Blok.MIDDAG else null,
        if (h.regel.nachtNa) h.datum to Blok.AVOND else null
    )
    val afwijkend = blokken.filter { (d, b) -> planner.schema(d, b) != null && planner.schema(d, b) != h.ouder }
    fun zet(b: Besluit?) {
        val tekst = "${h.regel.naam} ${h.datum.format(fmtDatum)} (bij ${inst.naam(h.ouder)})"
        Repo.wijzig(
            when (b) {
                Besluit.BEVESTIGD -> "Bijzondere dag bevestigd"
                Besluit.NIET_TOEPASSEN -> "Bijzondere dag niet toegepast"
                null -> "Keuze bijzondere dag teruggezet"
            }, tekst
        ) { a -> a.copy(besluiten = if (b == null) a.besluiten - h.sleutel else a.besluiten + (h.sleutel to b)) }
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (h.open) RandRegel.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${h.regel.naam} · ${h.datum.format(fmtDatum)}", fontWeight = FontWeight.SemiBold)
            Text("Volgens de regel bij ${inst.naam(h.ouder)} (${regelBlokken(h.regel)})", style = MaterialTheme.typography.bodySmall)
            if (afwijkend.isEmpty()) {
                Text("✓ Komt overeen met het gewone schema: er verandert niets.", style = MaterialTheme.typography.bodySmall, color = KleurAkkoord)
            } else {
                Text("Wijkt af van het gewone schema:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = RandAfgewezen)
                afwijkend.forEach { (d, b) ->
                    Text(
                        "• ${d.format(fmtDatum)} ${b.label.lowercase()}: schema ${planner.schema(d, b)?.let { inst.naam(it) }} → regel ${inst.naam(h.ouder)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            when (h.besluit) {
                null -> {
                    Text("Nog kiezen: blijft dit zo?", color = RandRegel, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { zet(Besluit.BEVESTIGD) }) { Text("Zo laten") }
                        TextButton(onClick = { zet(Besluit.NIET_TOEPASSEN) }) { Text("Niet toepassen") }
                        if (open != null) TextButton(onClick = { open(Scherm.WisselBewerk(null, h.datum)) }) { Text("Wissel") }
                    }
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(h.besluit?.label ?: "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { zet(null) }) { Text("Keuze wijzigen") }
                }
            }
        }
    }
}

@Composable
fun BijzondereDagenScherm(open: (Scherm) -> Unit) {
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    val planner = remember(data) { Planner(data) }
    val vandaag = LocalDate.now()
    val komend = planner.voorkomens.filter { !it.datum.isBefore(vandaag.minusDays(14)) && it.datum.isBefore(vandaag.plusDays(366)) }
    val openLijst = komend.filter { it.open }
    val gekozen = komend.filter { !it.open }
    val weken53 = (vandaag.year..vandaag.year + 1).filter { heeft53Weken(it) }

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (data.regels.none { it.actief }) item {
            Column {
                Text("Er zijn nog geen verjaardagen of feestdagen ingesteld.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { open(Scherm.Regels) }) { Text("Naar verdeelregels") }
            }
        }
        weken53.forEach { j ->
            val sleutel = week53Sleutel(j)
            item(key = sleutel) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text("Week 53 in $j", fontWeight = FontWeight.SemiBold)
                        Text("Twee oneven weken achter elkaar. Spreek af waar de kinderen dat weekend zijn en leg het vast als wissel.", style = MaterialTheme.typography.bodySmall)
                        if (data.besluiten[sleutel] == null) {
                            TextButton(onClick = {
                                Repo.wijzig("Week 53 afgehandeld", j.toString()) { a -> a.copy(besluiten = a.besluiten + (sleutel to Besluit.BEVESTIGD)) }
                            }) { Text("Afgehandeld") }
                        } else Text("Afgehandeld", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (openLijst.isNotEmpty()) item { Sectie("Nog kiezen (${openLijst.size})") }
        items(openLijst, key = { "o" + it.sleutel }) { h -> RegelBesluitKaart(h, inst, planner, open) }
        if (gekozen.isNotEmpty()) item { Sectie("Al gekozen") }
        items(gekozen, key = { "g" + it.sleutel }) { h -> RegelBesluitKaart(h, inst, planner, open) }
    }
}
