package nl.vliegendaapje.waarzijndekids.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.lazy.LazyListState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.style.TextAlign
import java.time.temporal.ChronoUnit
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

private val fmtTijd = DateTimeFormatter.ofPattern("HH:mm", NL)
private val fmtDagKort = DateTimeFormatter.ofPattern("EEE", NL)
private val fmtMaandKort = DateTimeFormatter.ofPattern("MMM", NL)

fun afspraakTijd(a: Afspraak): String =
    if (a.heleDag) "hele dag"
    else Instant.ofEpochMilli(a.begin).atZone(ZoneId.systemDefault()).format(fmtTijd)

/** De lijst begint bij de week waarin het (eerste) schema ingaat. */
private val startMaandag: LocalDate
    get() = maandagVan(Repo.data.value.schemas.minOfOrNull { it.ingang } ?: LocalDate.now())
private val AANTAL_WEKEN: Int
    get() = ChronoUnit.WEEKS.between(startMaandag, maandagVan(LocalDate.now())).toInt() + 520
fun weekIndex(d: LocalDate): Int =
    ChronoUnit.WEEKS.between(startMaandag, maandagVan(d)).toInt().coerceIn(0, AANTAL_WEKEN - 1)
private fun maandagBij(index: Int): LocalDate = startMaandag.plusWeeks(index.toLong())

private val fmtDagMaandNr = DateTimeFormatter.ofPattern("dd-MM", NL)
private val fmtMaandKop = DateTimeFormatter.ofPattern("MMM", NL)
private val fmtMaandJaar = DateTimeFormatter.ofPattern("MMMM yyyy", NL)

/** "Week 49 · 30-11 – 6-12" (met jaartal als het niet dit jaar is). */
fun weekTitel(ma: LocalDate, kort: Boolean = false): String {
    val zo = ma.plusDays(6)
    val jaar = if (zo.year != LocalDate.now().year) " (${zo.year})" else ""
    return "${if (kort) "Wk" else "Week"} ${weeknr(ma)} · ${ma.format(fmtDagMaandNr)} – ${zo.format(fmtDagMaandNr)}$jaar"
}

@Composable
fun WeekScherm(open: (Scherm) -> Unit, lijst: LazyListState) {
    val ctx = LocalContext.current
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    val planner = remember(data) { Planner(data) }
    val scope = rememberCoroutineScope()
    val zichtbaar by remember { derivedStateOf { lijst.firstVisibleItemIndex } }
    val maandag = maandagBij(zichtbaar)
    // schat welke dag bovenaan staat (weekkop + 7 dagregels per week-item)
    val bovensteDag by remember {
        derivedStateOf {
            val info = lijst.layoutInfo.visibleItemsInfo.firstOrNull()
            val ma = maandagBij(lijst.firstVisibleItemIndex)
            if (info == null || info.size <= 0) ma
            else {
                val fractie = lijst.firstVisibleItemScrollOffset.toFloat() / info.size
                val dag = ((fractie * 8f) - 1f).toInt().coerceIn(0, 6)
                ma.plusDays(dag.toLong())
            }
        }
    }
    var detail by remember { mutableStateOf<LocalDate?>(null) }
    val agendaToestemming = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Instellingen.wijzig { it.copy(agendaAan = true) }
    }
    var afspraken by remember { mutableStateOf<Map<LocalDate, List<Afspraak>>>(emptyMap()) }

    // agenda laden voor een venster rond de zichtbare week
    LaunchedEffect(zichtbaar / 4, inst.agendaAan, inst.agendaIds) {
        afspraken = if (inst.agendaAan) withContext(Dispatchers.IO) {
            val van = maandagBij(zichtbaar).minusWeeks(4)
            AgendaLezer.afspraken(ctx, van, van.plusWeeks(12).minusDays(1), inst.agendaIds)
        } else emptyMap()
    }

    fun gaNaar(d: LocalDate) { scope.launch { lijst.scrollToItem(weekIndex(d)) } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 0.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { lijst.animateScrollToItem((zichtbaar - 1).coerceAtLeast(0)) } }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorige week")
                }
                Text(
                    weekTitel(maandag, kort = true), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false
                )
                IconButton(onClick = { scope.launch { lijst.animateScrollToItem((zichtbaar + 1).coerceAtMost(AANTAL_WEKEN - 1)) } }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Volgende week")
                }
                IconButton(onClick = { gaNaar(LocalDate.now()) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.Home, "Vandaag") }
                IconButton(onClick = { kiesDatum(ctx, maandag) { gaNaar(it) } }, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.Search, "Ga naar datum") }
                IconButton(onClick = {
                    if (inst.agendaAan) Instellingen.wijzig { it.copy(agendaAan = false) }
                    else if (AgendaLezer.heeftToestemming(ctx)) Instellingen.wijzig { it.copy(agendaAan = true) }
                    else agendaToestemming.launch(android.Manifest.permission.READ_CALENDAR)
                }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.DateRange, if (inst.agendaAan) "Agenda verbergen" else "Agenda tonen",
                        tint = if (inst.agendaAan) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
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
            val vandaag = LocalDate.now()
            val aantalOpen = planner.voorkomens.count { it.open && !it.datum.isBefore(vandaag.minusDays(14)) && it.datum.isBefore(vandaag.plusDays(366)) } +
                (vandaag.year..vandaag.year + 1).count { heeft53Weken(it) && data.besluiten[week53Sleutel(it)] == null }
            if (aantalOpen > 0) {
                Card(
                    onClick = { open(Scherm.Bijzonder) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = RandRegel.copy(alpha = 0.15f))
                ) {
                    Text(
                        "$aantalOpen bijzondere dag${if (aantalOpen == 1) "" else "en"} — tik om te bekijken",
                        Modifier.padding(horizontal = 12.dp, vertical = 5.dp), fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Legenda(inst)
            // vaste kop boven de kolommen; blijft staan tijdens scrollen, links de maand van de bovenste dag
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    bovensteDag.format(fmtMaandKop) + if (bovensteDag.year != LocalDate.now().year) " '${bovensteDag.year % 100}" else "",
                    modifier = Modifier.width(46.dp),
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1
                )
                Blok.entries.forEach { b ->
                    Text(
                        b.label, modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 1
                    )
                }
            }
            HorizontalDivider()
            LazyColumn(
                state = lijst,
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 0.dp, bottom = 88.dp)
            ) {
                items(AANTAL_WEKEN) { index ->
                    val ma = maandagBij(index)
                    Column(
                        Modifier.fillMaxWidth().padding(top = if (index == 0) 4.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            weekTitel(ma),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp, bottom = 1.dp)
                        )
                        if (weeknr(ma) == 53) {
                            Text(
                                "Week 53: daarna volgt week 1 (twee oneven weken achter elkaar). Spreek dit weekend in overleg af en leg het vast als wissel.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                        for (i in 0..6) {
                            val d = ma.plusDays(i.toLong())
                            if (d.dayOfMonth == 1) {
                                Text(
                                    d.format(fmtMaandJaar),
                                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                )
                            }
                            DagKaart(d, planner, data, inst, afspraken[d].orEmpty()) { detail = d }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                val nu = LocalDate.now()
                val start = if (!nu.isBefore(maandag) && !nu.isAfter(maandag.plusDays(6))) nu else maandag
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
    val vorm = RoundedCornerShape(6.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(vorm)
            .background(if (vandaag) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .then(if (vandaag) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, vorm) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${d.format(fmtDagKort)} ${d.dayOfMonth}",
                modifier = Modifier.width(44.dp),
                fontSize = 13.sp, lineHeight = 15.sp,
                fontWeight = if (vandaag) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            Blok.entries.forEach { b ->
                PlanVak(planner, d, b, inst, Modifier.weight(1f).padding(horizontal = 2.dp), toonLabel = false)
            }
        }
        if (periodes.isNotEmpty() || notitie != null || afspraken.isNotEmpty()) {
            Column(Modifier.padding(start = 44.dp, top = 1.dp, bottom = 1.dp)) {
                periodes.forEach { p ->
                    Text("● ${p.type.label}: ${p.naam}", fontSize = 11.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.tertiary)
                }
                if (notitie != null) {
                    Text(notitie, fontSize = 11.sp, lineHeight = 13.sp, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                afspraken.take(4).forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(Color(a.kleur), CircleShape))
                        Text(" ${afspraakTijd(a)}  ${a.titel}", fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (afspraken.size > 4) Text("+ ${afspraken.size - 4} meer", fontSize = 10.sp, lineHeight = 12.sp)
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
                    RegelBesluitKaart(h, inst, planner)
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
