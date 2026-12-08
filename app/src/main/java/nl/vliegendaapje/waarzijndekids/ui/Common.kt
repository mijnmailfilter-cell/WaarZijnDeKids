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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import nl.vliegendaapje.waarzijndekids.data.Palet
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
import nl.vliegendaapje.waarzijndekids.data.Blok
import nl.vliegendaapje.waarzijndekids.data.Inst
import nl.vliegendaapje.waarzijndekids.data.Planner
import nl.vliegendaapje.waarzijndekids.data.Ouder
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.fmtDatum
import nl.vliegendaapje.waarzijndekids.data.laadBitmap
import nl.vliegendaapje.waarzijndekids.data.nieuwId
import java.io.File
import java.time.LocalDate
import java.util.Calendar

// kleuren komen uit de instellingen (Palet); afgeleide tinten worden berekend
val KleurIk: Color get() = Color(Palet.ik)
val KleurEx: Color get() = Color(Palet.ex)
val KleurIkTekst: Color get() = tekstTint(KleurIk)
val KleurExTekst: Color get() = tekstTint(KleurEx)

/** Donkere, goed leesbare variant van een kleur (voor tekst). */
fun tekstTint(c: Color): Color = if (c.luminance() > 0.35f) lerp(c, Color.Black, 0.6f) else c

fun donkerTint(c: Color): Color = lerp(c, Color.Black, 0.4f)
val KleurAkkoord = Color(0xFF2E7D6B)
val KleurOnbekend = Color(0xFF9E9E9E)
val KleurIkBijzonder: Color get() = donkerTint(KleurIk)
val KleurExBijzonder: Color get() = donkerTint(KleurEx)
val RandGewisseld = Color(0xFF222222)
val RandVoorstel = Color(0xFFFFC107)
val RandAfgewezen = Color(0xFFE53935)
val RandRegel = Color(0xFF8E24AA)

fun ouderTekstKleur(o: Ouder?): Color = when (o) {
    Ouder.IK -> KleurIkTekst
    Ouder.EX -> KleurExTekst
    null -> Color(0xFF616161)
}

/** Tekstkleur in een blok: donker op pastel, wit op de donkere 'bijzondere dag'-tint. */
fun blokTekstKleur(o: Ouder?, bijzonder: Boolean): Color {
    val achter = ouderKleur(o, bijzonder)
    return if (achter.luminance() > 0.45f) tekstTint(achter) else Color.White
}

fun ouderKleur(o: Ouder?, bijzonder: Boolean = false): Color = when (o) {
    Ouder.IK -> if (bijzonder) KleurIkBijzonder else KleurIk
    Ouder.EX -> if (bijzonder) KleurExBijzonder else KleurEx
    null -> KleurOnbekend
}

@Composable
fun Thema(content: @Composable () -> Unit) {
    val schema = if (isSystemInDarkTheme())
        darkColorScheme(primary = KleurIk, secondary = KleurEx)
    else
        lightColorScheme(primary = KleurIkTekst, secondary = KleurExTekst, background = Color(0xFFF7F7F4), surface = Color(0xFFF7F7F4))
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
    data object Regels : Scherm("Verdeelregels")
    data object Bijzonder : Scherm("Bijzondere dagen")
    data object Instellingen : Scherm("Instellingen")
}

@Composable
fun AppRoot() {
    val stapel = remember { mutableStateListOf<Scherm>(Scherm.Week) }
    // bewaard zolang de app open is, zodat je na een wissel terugkomt waar je was
    val weekLijst = rememberLazyListState(initialFirstVisibleItemIndex = weekIndex(LocalDate.now()))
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
        Triple(Scherm.Stats, Icons.Filled.Info, "Verdeling"),
        Triple(Scherm.Meer, Icons.Filled.Menu, "Meer")
    )
    Scaffold(
        topBar = {
            if (stapel.size > 1) {
                Row(
                    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = terug) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Terug") }
                    Text(huidig.titel, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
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
        Box(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) {
            when (val s = huidig) {
                Scherm.Week -> WeekScherm(open, weekLijst)
                Scherm.Wissels -> StatsScherm(open)
                Scherm.Stats -> StatsScherm(open)
                Scherm.Meer -> MeerScherm(open)
                is Scherm.WisselBewerk -> WisselScherm(s.id, s.datum, terug)
                Scherm.Schema -> SchemaScherm(open)
                is Scherm.SchemaBewerk -> SchemaBewerkScherm(s.id, terug)
                Scherm.Vakanties -> VakantiesScherm()
                Scherm.Log -> LogScherm()
                Scherm.Export -> ExportScherm()
                Scherm.Regels -> RegelsScherm(open)
                Scherm.Bijzonder -> BijzondereDagenScherm(open)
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
    afgewezen: Boolean = false,
    regelOpen: Boolean = false,
    bijzonder: Boolean = false,
    regelNaam: String? = null,
    onClick: (() -> Unit)? = null
) {
    val vorm = RoundedCornerShape(7.dp)
    val heeftVoorstel = voorstel != null && voorstel != ouder
    val rand: Color? = when {
        gewijzigd -> RandGewisseld
        afgewezen -> RandAfgewezen
        heeftVoorstel -> RandVoorstel
        regelOpen -> RandRegel
        else -> null
    }
    Column(
        modifier
            .clip(vorm)
            .background(ouderKleur(ouder, bijzonder).copy(alpha = if (afgeleid) 0.45f else 1f))
            .then(if (rand != null) Modifier.border(3.dp, rand, vorm) else Modifier)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val tk = blokTekstKleur(ouder, bijzonder)
        if (label.isNotEmpty()) Text(label, fontSize = 9.sp, lineHeight = 10.sp, color = tk.copy(alpha = 0.8f), maxLines = 1)
        Text(
            ouder?.let { inst.naam(it) } ?: "?",
            fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = tk,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val extra = when {
            gewijzigd -> "gewisseld"
            afgewezen -> "verzoek afgewezen"
            heeftVoorstel -> "voorstel: ${inst.naam(voorstel!!)}"
            regelNaam != null && bijzonder -> "★ $regelNaam"
            regelNaam != null && regelOpen -> "? $regelNaam"
            else -> null
        }
        if (extra != null) Text(extra, fontSize = 8.sp, lineHeight = 9.sp, color = tk, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Blokvak met alle kenmerken uit de planner. */
@Composable
fun PlanVak(p: Planner, d: LocalDate, b: Blok, inst: Inst, modifier: Modifier = Modifier, toonLabel: Boolean = true) {
    val gew = p.gewijzigd(d, b)
    // een afspraak in overleg gaat voor de regel: dan geen regel-markering
    val hit = p.regelHit(d, b)?.takeIf { it.toegepast && !p.inOverleg(d, b) }
    BlokVak(
        p.actueel(d, b), inst, if (toonLabel) b.kort else "", modifier,
        gewijzigd = gew,
        voorstel = p.voorgesteld(d, b),
        afgewezen = p.afgewezen(d, b),
        regelOpen = hit?.open == true && !gew,
        bijzonder = hit != null && !hit.open && !gew,
        regelNaam = hit?.regel?.naam
    )
}

@Composable
fun Legenda(inst: Inst) {
    @Composable
    fun vlak(kleur: Color, tekst: String) {
        Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(kleur))
        Text(" $tekst", style = MaterialTheme.typography.labelSmall)
    }
    @Composable
    fun rand(kleur: Color, tekst: String) {
        Box(Modifier.size(11.dp).border(2.dp, kleur, RoundedCornerShape(3.dp)))
        Text(" $tekst", style = MaterialTheme.typography.labelSmall)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        vlak(KleurIkBijzonder, "bijzonder")
        rand(RandGewisseld, "wissel")
        rand(RandVoorstel, "voorstel")
        rand(RandAfgewezen, "afgewezen")
        rand(RandRegel, "bevestigen")
    }
}

@Composable
fun LegendaDialoog(inst: Inst, onSluit: () -> Unit) {
    @Composable
    fun regel(vlak: Color?, rand: Color?, tekst: String) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
            Box(
                Modifier.size(width = 36.dp, height = 18.dp).clip(RoundedCornerShape(5.dp))
                    .background(vlak ?: KleurOnbekend.copy(alpha = 0.3f))
                    .then(if (rand != null) Modifier.border(3.dp, rand, RoundedCornerShape(5.dp)) else Modifier)
            )
            Text("  $tekst", style = MaterialTheme.typography.bodyMedium)
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onSluit,
        title = { Text("Uitleg kleuren") },
        text = {
            Column {
                regel(KleurIk, null, inst.mijnNaam)
                regel(KleurEx, null, inst.exNaam)
                regel(KleurIkBijzonder, null, "Bijzondere dag, bevestigd (donkerder, met ★)")
                regel(null, RandRegel, "Bijzondere dag, nog kiezen")
                regel(null, RandGewisseld, "Gewisseld")
                regel(null, RandVoorstel, "Voorstel (nog niet akkoord)")
                regel(null, RandAfgewezen, "Jouw verzoek is afgewezen")
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onSluit) { Text("Sluiten") } }
    )
}

@Composable
fun BereikKiezer(
    van: LocalDate, tot: LocalDate, eersteIngang: LocalDate?,
    laatsteWissel: LocalDate? = null,
    onWijzig: (LocalDate, LocalDate) -> Unit
) {
    val ctx = LocalContext.current
    val vandaag = LocalDate.now()
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val opties = buildList {
                add("Deze maand" to (vandaag.withDayOfMonth(1) to vandaag.withDayOfMonth(vandaag.lengthOfMonth())))
                add("Dit jaar" to (vandaag.withDayOfYear(1) to vandaag.withDayOfYear(vandaag.lengthOfYear())))
                add("Laatste 12 mnd" to (vandaag.minusYears(1).plusDays(1) to vandaag))
                if (eersteIngang != null) add("Sinds schema" to (eersteIngang to vandaag))
                if (eersteIngang != null && laatsteWissel != null) add("Alle wissels" to (eersteIngang to maxOf(eersteIngang, laatsteWissel)))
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
