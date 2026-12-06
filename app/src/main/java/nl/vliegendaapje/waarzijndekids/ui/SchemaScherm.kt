package nl.vliegendaapje.waarzijndekids.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.vliegendaapje.waarzijndekids.data.Blok
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.Ouder
import nl.vliegendaapje.waarzijndekids.data.Planner
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.SchemaDag
import nl.vliegendaapje.waarzijndekids.data.SchemaVersie
import nl.vliegendaapje.waarzijndekids.data.fmtDatumLang
import nl.vliegendaapje.waarzijndekids.data.maandagVan
import java.time.LocalDate

private val dagNamen = listOf("ma", "di", "wo", "do", "vr", "za", "zo")

@Composable
fun SchemaScherm(open: (Scherm) -> Unit) {
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    val vandaag = LocalDate.now()
    val planner = remember(data) { Planner(data) }
    val actief = planner.schemaVoor(vandaag)
    val versies = data.schemas.sortedByDescending { it.ingang }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    "Het vaste schema volgt even en oneven weeknummers. Verandert de verdeling? Maak dan een nieuwe versie met een ingangsdatum. " +
                        "Eerdere weken blijven dan berekend met het oude schema.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (versies.isEmpty()) item { Text("Nog geen schema. Tik op ‘Nieuwe versie’.", modifier = Modifier.padding(8.dp)) }
            items(versies, key = { it.id }) { s ->
                val label = when {
                    s.id == actief?.id -> "actief"
                    s.ingang.isAfter(vandaag) -> "toekomstig"
                    else -> "vervallen"
                }
                Card(
                    onClick = { open(Scherm.SchemaBewerk(s.id)) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text("Vanaf ${s.ingang.format(fmtDatumLang)}", fontWeight = FontWeight.SemiBold)
                        Text(label, color = if (label == "actief") KleurAkkoord else MaterialTheme.colorScheme.outline)
                        val ikAvond = s.dagen.count { it.avond == Ouder.IK }
                        val ikMiddag = s.dagen.count { it.middag == Ouder.IK }
                        Text(
                            "Per even+oneven week bij ${inst.mijnNaam}: $ikMiddag middagen, $ikAvond nachten · bij ${inst.exNaam}: ${14 - ikMiddag} middagen, ${14 - ikAvond} nachten",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { open(Scherm.SchemaBewerk(null)) },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Nieuwe versie") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
}

@Composable
fun SchemaBewerkScherm(id: String?, klaar: () -> Unit) {
    val ctx = LocalContext.current
    val inst by Instellingen.state.collectAsState()
    val bestaand = remember(id) { id?.let { i -> Repo.data.value.schemas.find { it.id == i } } }
    val sjabloon = remember { bestaand ?: Repo.data.value.schemas.maxByOrNull { it.ingang } }
    var ingang by remember { mutableStateOf(bestaand?.ingang ?: maandagVan(LocalDate.now()).plusWeeks(1)) }
    val dagen = remember {
        mutableStateListOf<SchemaDag>().apply { addAll(sjabloon?.dagen ?: List(14) { SchemaDag(Ouder.IK, Ouder.IK) }) }
    }
    var verwijderVraag by remember { mutableStateOf(false) }

    fun samenvatting(s: SchemaVersie) =
        "vanaf ${s.ingang}; " + (0..1).joinToString(" | ") { w ->
            (if (w == 0) "even week: " else "oneven week: ") + (0..6).joinToString(" ") { d ->
                val dag = s.dagen[w * 7 + d]
                "${dagNamen[d]} ${inst.naam(dag.middag).take(1)}/${inst.naam(dag.avond).take(1)}"
            }
        }

    fun opslaan() {
        val s = SchemaVersie(id = bestaand?.id ?: nl.vliegendaapje.waarzijndekids.data.nieuwId(), ingang = ingang, dagen = dagen.toList())
        Repo.wijzig(if (bestaand == null) "Schemaversie toegevoegd" else "Schemaversie gewijzigd", samenvatting(s)) { a ->
            val overig = a.schemas.filter { it.id != s.id && it.ingang != s.ingang }
            a.copy(schemas = overig + s)
        }
        klaar()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Sectie("Ingangsdatum")
        OutlinedButton(onClick = { kiesDatum(ctx, ingang) { ingang = it } }) {
            Text(ingang.format(fmtDatumLang))
        }
        Text(
            "Het schema volgt de weeknummers: even weken en oneven weken. Week ${nl.vliegendaapje.waarzijndekids.data.weeknr(ingang)} " +
                "(van de ingangsdatum) is een ${if (nl.vliegendaapje.waarzijndekids.data.isEvenWeek(ingang)) "even" else "oneven"} week.",
            style = MaterialTheme.typography.bodySmall
        )
        TextButton(onClick = {
            val std = Repo.standaardSchema(ingang)
            dagen.clear(); dagen.addAll(std.dagen)
        }) { Text("Vul in volgens de besproken regeling") }
        Text(
            "Tik op een middag- of avondblok om te wisselen tussen ${inst.mijnNaam} en ${inst.exNaam}. " +
                "De ochtend volgt automatisch uit de avond ervoor.",
            style = MaterialTheme.typography.bodySmall
        )
        Legenda(inst)
        (0..1).forEach { week ->
            Sectie(if (week == 0) "Even week" else "Oneven week")
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(36.dp))
                Blok.entries.forEach { b ->
                    Text(b.kort, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f).padding(start = 4.dp))
                }
            }
            (0..6).forEach { dag ->
                val idx = week * 7 + dag
                val vorige = (idx + 13) % 14
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(dagNamen[dag], modifier = Modifier.width(36.dp), fontWeight = FontWeight.SemiBold)
                    BlokVak(dagen[vorige].avond, inst, "Ochtend", Modifier.weight(1f).padding(2.dp), afgeleid = true)
                    BlokVak(dagen[idx].middag, inst, "Middag", Modifier.weight(1f).padding(2.dp)) {
                        dagen[idx] = dagen[idx].copy(middag = dagen[idx].middag.ander())
                    }
                    BlokVak(dagen[idx].avond, inst, "Avond", Modifier.weight(1f).padding(2.dp)) {
                        dagen[idx] = dagen[idx].copy(avond = dagen[idx].avond.ander())
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { opslaan() }, modifier = Modifier.weight(1f)) { Text("Opslaan") }
            if (bestaand != null) {
                OutlinedButton(onClick = { verwijderVraag = true }) { Icon(Icons.Filled.Delete, null); Text(" Verwijderen") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (verwijderVraag && bestaand != null) {
        AlertDialog(
            onDismissRequest = { verwijderVraag = false },
            title = { Text("Schemaversie verwijderen?") },
            text = { Text("De dagen vanaf ${bestaand.ingang.format(fmtDatumLang)} worden dan berekend met de vorige versie (als die er is).") },
            confirmButton = {
                TextButton(onClick = {
                    Repo.wijzig("Schemaversie verwijderd", samenvatting(bestaand)) { a -> a.copy(schemas = a.schemas.filter { it.id != bestaand.id }) }
                    verwijderVraag = false
                    klaar()
                }) { Text("Verwijderen") }
            },
            dismissButton = { TextButton(onClick = { verwijderVraag = false }) { Text("Annuleren") } }
        )
    }
}
