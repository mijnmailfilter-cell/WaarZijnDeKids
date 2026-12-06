package nl.vliegendaapje.waarzijndekids.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.vliegendaapje.waarzijndekids.data.Afspraak
import nl.vliegendaapje.waarzijndekids.data.AgendaLezer
import nl.vliegendaapje.waarzijndekids.data.AppData
import nl.vliegendaapje.waarzijndekids.data.Blok
import nl.vliegendaapje.waarzijndekids.data.Inst
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.Planner
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.Status
import nl.vliegendaapje.waarzijndekids.data.fmtDatumKort
import nl.vliegendaapje.waarzijndekids.data.fmtDatumLang
import nl.vliegendaapje.waarzijndekids.data.maandagVan
import nl.vliegendaapje.waarzijndekids.data.weeknr
import nl.vliegendaapje.waarzijndekids.data.heeft53Weken
import nl.vliegendaapje.waarzijndekids.data.week53Sleutel
import nl.vliegendaapje.waarzijndekids.data.NL
import nl.vliegendaapje.waarzijndekids.data.beschrijfWijzigingen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fmtTijd = DateTimeFormatter.ofPattern("HH:mm", NL)
private val fmtDagKort = DateTimeFormatter.ofPattern("EEE", NL)
private val fmtMaandKort = DateTimeFormatter.ofPattern("MMM", NL)

fun afspraakTijd(a: Afspraak): String =
    if (a.heleDag) "hele dag"
    else Instant.ofEpochMilli(a.begin).atZone(ZoneId.systemDefault()).format(fmtTijd)

@Composable
fun WeekScherm(open: (Scherm) -> Unit) {
    val ctx = LocalContext.current
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    val planner = remember(data) { Planner(data) }
    var maandag by rememberSaveable { mutableStateOf(maandagVan(LocalDate.now())) }
    var detail by remember { mutableStateOf<LocalDate?>(null) }
    var afspraken by remember { mutableStateOf<Map<LocalDate, List<Afspraak>>>(emptyMap()) }

    LaunchedEffect(maandag, inst.agendaAan, inst.agendaIds) {
        afspraken = if (inst.agendaAan) withContext(Dispatchers.IO) {
            AgendaLezer.afspraken(ctx, maandag, maandag.plusDays(6), inst.agendaIds)
        } else emptyMap()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().pointerInput(Unit) {
            var totaal = 0f
            detectHorizontalDragGestures(
                onDragStart = { totaal = 0f },
                onDragEnd = {
                    if (totaal < -120) maandag = maandag.plusWeeks(1)
                    else if (totaal > 120) maandag = maandag.minusWeeks(1)
                },
                onHorizontalDrag = { _, dx -> totaal += dx }
            )
        }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { maandag = maandag.minusWeeks(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorige week")
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Week ${weeknr(maandag)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${maandag.format(fmtDatumKort)} – ${maandag.plusDays(6).format(fmtDatumKort)} ${maandag.plusDays(6).year}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = { maandag = maandag.plusWeeks(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Volgende week")
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { maandag = maandagVan(LocalDate.now()) }) { Text("Vandaag") }
                TextButton(onClick = { kiesDatum(ctx, maandag) { maandag = maandagVan(it) } }) {
                    Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp))
                    Text(" Kies datum")
                }
            }
            if (data.schemas.isEmpty()) {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Er is nog geen vast schema ingesteld.", fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { open(Scherm.Schema) }) { Text("Schema instellen") }
                    }
                }
            }
            val weekNr = weeknr(maandag)
            if (weekNr == 53) {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        "Week 53: na deze week volgt week 1, dus twee oneven weken achter elkaar. Volgens de regeling bepalen jullie dit weekend in overleg. Leg de afspraak vast als wissel.",
                        Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            val vandaag = LocalDate.now()
            val aantalOpen = planner.voorkomens.count { it.open && !it.datum.isBefore(vandaag.minusDays(14)) && it.datum.isBefore(vandaag.plusDays(366)) } +
                (vandaag.year..vandaag.year + 1).count { heeft53Weken(it) && data.besluiten[week53Sleutel(it)] == null }
            if (aantalOpen > 0) {
                Card(
                    onClick = { open(Scherm.Bijzonder) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = RandRegel.copy(alpha = 0.15f))
                ) {
                    Text(
                        "$aantalOpen bijzondere dag(en) wachten op een keuze — tik om te bekijken",
                        Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Legenda(inst)
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items((0..6).toList()) { i ->
                    val d = maandag.plusDays(i.toLong())
                    DagKaart(d, planner, data, inst, afspraken[d].orEmpty()) { detail = d }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                val vandaag = LocalDate.now()
                val start = if (!vandaag.isBefore(maandag) && !vandaag.isAfter(maandag.plusDays(6))) vandaag else maandag
                open(Scherm.WisselBewerk(null, start))
            },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Wissel") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }

    detail?.let { d ->
        DagDialoog(d, planner, data, inst, afspraken[d].orEmpty(), onSluit = { detail = null }, open = open)
    }
}

@Composable
fun DagKaart(d: LocalDate, planner: Planner, data: AppData, inst: Inst, afspraken: List<Afspraak>, onClick: () -> Unit) {
    val vandaag = d == LocalDate.now()
    val periodes = data.periodes.filter { it.bevat(d) }
    val notitie = data.notities[d]
    Card(
        onClick = onClick,
        border = if (vandaag) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(48.dp)) {
                    Text(d.format(fmtDagKort), style = MaterialTheme.typography.labelMedium)
                    Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(d.format(fmtMaandKort), style = MaterialTheme.typography.labelSmall)
                }
                Blok.entries.forEach { b ->
                    PlanVak(planner, d, b, inst, Modifier.weight(1f).padding(horizontal = 3.dp))
                }
            }
            if (periodes.isNotEmpty() || notitie != null || afspraken.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                periodes.forEach { p ->
                    Text("● ${p.type.label}: ${p.naam}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                }
                if (notitie != null) {
                    Text(notitie, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                afspraken.take(4).forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(Color(a.kleur), CircleShape))
                        Text(
                            " ${afspraakTijd(a)}  ${a.titel}", fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (afspraken.size > 4) Text("+ ${afspraken.size - 4} meer", fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun DagDialoog(
    d: LocalDate, planner: Planner, data: AppData, inst: Inst, afspraken: List<Afspraak>,
    onSluit: () -> Unit, open: (Scherm) -> Unit
) {
    var notitie by remember(d) { mutableStateOf(data.notities[d] ?: "") }
    val wissels = data.wissels.filter { w ->
        w.wijzigingen.any { it.datum == d || (it.blok == Blok.AVOND && it.datum == d.minusDays(1)) }
    }.sortedBy { it.aangemaakt }

    fun bewaarNotitie() {
        val oud = data.notities[d] ?: ""
        val nieuw = notitie.trim()
        if (oud == nieuw) return
        Repo.wijzig(
            if (nieuw.isEmpty()) "Opmerking verwijderd" else if (oud.isEmpty()) "Opmerking toegevoegd" else "Opmerking gewijzigd",
            "$d: $nieuw"
        ) { a -> a.copy(notities = if (nieuw.isEmpty()) a.notities - d else a.notities + (d to nieuw)) }
    }

    AlertDialog(
        onDismissRequest = { bewaarNotitie(); onSluit() },
        title = { Text(d.format(fmtDatumLang).replaceFirstChar { it.uppercase() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row {
                    Blok.entries.forEach { b ->
                        PlanVak(planner, d, b, inst, Modifier.weight(1f).padding(2.dp))
                    }
                }
                Blok.entries.filter { planner.gewijzigd(d, it) }.forEach { b ->
                    Text(
                        "${b.label}: volgens afspraak ${planner.basis(d, b)?.let { inst.naam(it) } ?: "-"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Blok.entries.filter { planner.afgewezen(d, it) }.forEach { b ->
                    Text("${b.label}: jouw verzoek is afgewezen", style = MaterialTheme.typography.bodySmall, color = RandAfgewezen)
                }
                Blok.entries.mapNotNull { planner.regelHit(d, it) }.distinctBy { it.sleutel }.forEach { h ->
                    RegelBesluitKaart(h, inst)
                }
                data.periodes.filter { it.bevat(d) }.forEach { p ->
                    Text("● ${p.type.label}: ${p.naam}", color = MaterialTheme.colorScheme.tertiary)
                }
                OutlinedTextField(
                    value = notitie, onValueChange = { notitie = it },
                    label = { Text("Opmerking bij deze dag") }, modifier = Modifier.fillMaxWidth()
                )
                if (wissels.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Wissels", fontWeight = FontWeight.SemiBold)
                    wissels.forEach { w ->
                        AssistChip(
                            onClick = { bewaarNotitie(); onSluit(); open(Scherm.WisselBewerk(w.id, null)) },
                            label = {
                                Text(
                                    "${w.status.label}: ${beschrijfWijzigingen(w, inst)}",
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    color = if (w.status == Status.AKKOORD) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                )
                            }
                        )
                    }
                }
                if (afspraken.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Mijn agenda", fontWeight = FontWeight.SemiBold)
                    afspraken.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(Color(a.kleur), CircleShape))
                            Text(" ${afspraakTijd(a)}  ${a.titel}", fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { bewaarNotitie(); onSluit() }) { Text("Sluiten") } },
        dismissButton = {
            TextButton(onClick = { bewaarNotitie(); onSluit(); open(Scherm.WisselBewerk(null, d)) }) { Text("Wissel maken") }
        }
    )
}
