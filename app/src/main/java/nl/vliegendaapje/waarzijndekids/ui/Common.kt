package nl.vliegendaapje.waarzijndekids.ui

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import nl.vliegendaapje.waarzijndekids.data.Inst
import nl.vliegendaapje.waarzijndekids.data.Ouder
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.fmtDatum
import nl.vliegendaapje.waarzijndekids.data.laadBitmap
import nl.vliegendaapje.waarzijndekids.data.nieuwId
import java.io.File
import java.time.LocalDate
import java.util.Calendar

val KleurIk = Color(0xFF2E7D6B)
val KleurEx = Color(0xFFC0602A)
val KleurOnbekend = Color(0xFF9E9E9E)

fun ouderKleur(o: Ouder?): Color = when (o) {
    Ouder.IK -> KleurIk
    Ouder.EX -> KleurEx
    null -> KleurOnbekend
}

@Composable
fun Thema(content: @Composable () -> Unit) {
    val schema = if (isSystemInDarkTheme())
        darkColorScheme(primary = Color(0xFF7FCBB6), secondary = Color(0xFFF2A65A))
    else
        lightColorScheme(primary = KleurIk, secondary = KleurEx, background = Color(0xFFF7F7F4), surface = Color(0xFFF7F7F4))
    MaterialTheme(colorScheme = schema, content = content)
}

@Composable
fun SlotScherm(onOntgrendel: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("WaarZijnDeKids is vergrendeld", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onOntgrendel) { Text("Ontgrendelen") }
    }
}

sealed class Scherm(val titel: String) {
    data object Week : Scherm("Week")
    data object Wissels : Scherm("Wissels")
    data object Stats : Scherm("Verdeling")
    data object Meer : Scherm("Meer")
    data class WisselBewerk(val id: String?, val datum: LocalDate?) : Scherm(if (id == null) "Nieuwe wissel" else "Wissel")
    data object Schema : Scherm("Vast schema")
    data class SchemaBewerk(val id: String?) : Scherm(if (id == null) "Nieuwe schemaversie" else "Schema bewerken")
    data object Vakanties : Scherm("Vakanties & studiedagen")
    data object Log : Scherm("Logboek")
    data object Export : Scherm("Exporteren")
    data object Instellingen : Scherm("Instellingen")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot() {
    val stapel = remember { mutableStateListOf<Scherm>(Scherm.Week) }
    val huidig = stapel.last()
    val open: (Scherm) -> Unit = { stapel.add(it) }
    val terug: () -> Unit = { if (stapel.size > 1) stapel.removeAt(stapel.lastIndex) }
    BackHandler(enabled = stapel.size > 1) { terug() }

    val meldingToestemming = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) meldingToestemming.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val tabs = listOf(
        Triple(Scherm.Week, Icons.Filled.DateRange, "Week"),
        Triple(Scherm.Wissels, Icons.Filled.Refresh, "Wissels"),
        Triple(Scherm.Stats, Icons.Filled.Info, "Verdeling"),
        Triple(Scherm.Meer, Icons.Filled.Menu, "Meer")
    )
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(huidig.titel) },
                navigationIcon = {
                    if (stapel.size > 1) IconButton(onClick = terug) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Terug")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEach { (s, icoon, label) ->
                    NavigationBarItem(
                        selected = stapel.first() == s,
                        onClick = { stapel.clear(); stapel.add(s) },
                        icon = { Icon(icoon, null) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (val s = huidig) {
                Scherm.Week -> WeekScherm(open)
                Scherm.Wissels -> WisselsScherm(open)
                Scherm.Stats -> StatsScherm()
                Scherm.Meer -> MeerScherm(open)
                is Scherm.WisselBewerk -> WisselScherm(s.id, s.datum, terug)
                Scherm.Schema -> SchemaScherm(open)
                is Scherm.SchemaBewerk -> SchemaBewerkScherm(s.id, terug)
                Scherm.Vakanties -> VakantiesScherm()
                Scherm.Log -> LogScherm()
                Scherm.Export -> ExportScherm()
                Scherm.Instellingen -> InstellingenScherm()
            }
        }
    }
}

fun kiesDatum(ctx: Context, start: LocalDate, onKies: (LocalDate) -> Unit) {
    DatePickerDialog(ctx, { _, j, m, d -> onKies(LocalDate.of(j, m + 1, d)) }, start.year, start.monthValue - 1, start.dayOfMonth)
        .apply { datePicker.firstDayOfWeek = Calendar.MONDAY }
        .show()
}

@Composable
fun BlokVak(
    ouder: Ouder?,
    inst: Inst,
    label: String,
    modifier: Modifier = Modifier,
    gewijzigd: Boolean = false,
    voorstel: Ouder? = null,
    afgeleid: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val vorm = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(vorm)
            .background(ouderKleur(ouder).copy(alpha = if (afgeleid) 0.45f else 1f))
            .then(if (gewijzigd) Modifier.border(3.dp, Color(0xFF222222), vorm) else Modifier)
            .then(if (voorstel != null && voorstel != ouder) Modifier.border(3.dp, Color(0xFFFFC107), vorm) else Modifier)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
        Text(
            ouder?.let { inst.naam(it) } ?: "?",
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        when {
            gewijzigd -> Text("gewisseld", fontSize = 9.sp, color = Color.White, maxLines = 1)
            voorstel != null && voorstel != ouder ->
                Text("voorstel: ${inst.naam(voorstel)}", fontSize = 9.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Legenda(inst: Inst) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(KleurIk))
        Text(" ${inst.mijnNaam}   ", style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(KleurEx))
        Text(" ${inst.exNaam}   ", style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(12.dp).border(2.dp, Color(0xFF222222), RoundedCornerShape(3.dp)))
        Text(" gewisseld   ", style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(12.dp).border(2.dp, Color(0xFFFFC107), RoundedCornerShape(3.dp)))
        Text(" voorstel", style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun BereikKiezer(van: LocalDate, tot: LocalDate, eersteIngang: LocalDate?, onWijzig: (LocalDate, LocalDate) -> Unit) {
    val ctx = LocalContext.current
    val vandaag = LocalDate.now()
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val opties = buildList {
                add("Deze maand" to (vandaag.withDayOfMonth(1) to vandaag.withDayOfMonth(vandaag.lengthOfMonth())))
                add("Dit jaar" to (vandaag.withDayOfYear(1) to vandaag))
                add("Laatste 12 mnd" to (vandaag.minusYears(1).plusDays(1) to vandaag))
                if (eersteIngang != null) add("Sinds schema" to (eersteIngang to vandaag))
            }
            opties.forEach { (label, r) ->
                FilterChip(selected = van == r.first && tot == r.second, onClick = { onWijzig(r.first, r.second) }, label = { Text(label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { kiesDatum(ctx, van) { onWijzig(it, if (it.isAfter(tot)) it else tot) } }, modifier = Modifier.weight(1f)) {
                Text("Van ${van.format(fmtDatum)}", maxLines = 1, fontSize = 12.sp)
            }
            OutlinedButton(onClick = { kiesDatum(ctx, tot) { onWijzig(if (it.isBefore(van)) it else van, it) } }, modifier = Modifier.weight(1f)) {
                Text("t/m ${tot.format(fmtDatum)}", maxLines = 1, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun Sectie(titel: String) {
    Text(titel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun BewijsThumb(naam: String, grootte: Dp, onClick: () -> Unit) {
    val bmp = remember(naam) { laadBitmap(File(Repo.bewijsDir, naam), 300) }
    if (bmp != null) {
        Image(
            bmp.asImageBitmap(), "Screenshot",
            Modifier.size(grootte).clip(RoundedCornerShape(8.dp)).clickable { onClick() },
            contentScale = ContentScale.Crop
        )
    } else {
        Box(Modifier.size(grootte).clip(RoundedCornerShape(8.dp)).background(KleurOnbekend).clickable { onClick() })
    }
}

@Composable
fun GrootBeeld(naam: String, onSluit: () -> Unit) {
    val bmp = remember(naam) { laadBitmap(File(Repo.bewijsDir, naam), 2000) }
    Dialog(onDismissRequest = onSluit, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable { onSluit() }, contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp.asImageBitmap(), "Screenshot", Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
        }
    }
}

/** Kopieert een gekozen afbeelding naar de eigen opslag van de app. */
fun kopieerBewijs(ctx: Context, uri: Uri): String? = runCatching {
    val ext = when (ctx.contentResolver.getType(uri)) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        else -> "jpg"
    }
    val naam = "${nieuwId()}.$ext"
    ctx.contentResolver.openInputStream(uri)!!.use { input ->
        File(Repo.bewijsDir, naam).outputStream().use { input.copyTo(it) }
    }
    naam
}.getOrNull()
