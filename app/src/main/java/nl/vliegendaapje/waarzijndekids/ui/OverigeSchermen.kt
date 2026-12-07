package nl.vliegendaapje.waarzijndekids.ui

import android.Manifest
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.activity.result.IntentSenderRequest
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import nl.vliegendaapje.waarzijndekids.data.Drive
import nl.vliegendaapje.waarzijndekids.data.DriveBestand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.vliegendaapje.waarzijndekids.data.AgendaLezer
import nl.vliegendaapje.waarzijndekids.data.Backup
import nl.vliegendaapje.waarzijndekids.data.Export
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.Periode
import nl.vliegendaapje.waarzijndekids.data.PeriodeType
import nl.vliegendaapje.waarzijndekids.data.Planner
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.data.fmtDatum
import nl.vliegendaapje.waarzijndekids.data.tijdstip
import java.time.LocalDate

@Composable
fun MeerScherm(open: (Scherm) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        listOf(
            Triple(Scherm.Regels, Icons.Filled.Build, "Verjaardagen, feestdagen (even/oneven jaren) en het vaste schema"),
            Triple(Scherm.Bijzonder, Icons.Filled.CheckCircle, "Kies per bijzondere dag of de regel zo blijft"),
            Triple(Scherm.Schema, Icons.Filled.Edit, "Het vaste schema (even/oneven weken) en eerdere versies"),
            Triple(Scherm.Vakanties, Icons.Filled.Star, "Schoolvakanties, studiedagen en studiemiddagen"),
            Triple(Scherm.Log, Icons.AutoMirrored.Filled.List, "Alle wijzigingen met datum en tijd"),
            Triple(Scherm.Export, Icons.Filled.Share, "PDF of Excel (CSV) van een periode"),
            Triple(Scherm.Instellingen, Icons.Filled.Settings, "Namen, agenda, backup, app-slot")
        ).forEach { (s, icoon, uitleg) ->
            ListItem(
                headlineContent = { Text(s.titel) },
                supportingContent = { Text(uitleg) },
                leadingContent = { Icon(icoon, null) },
                modifier = Modifier.clickable { open(s) }
            )
            HorizontalDivider()
        }
    }
}

// ---------------- Vakanties ----------------

@Composable
fun VakantiesScherm() {
    val data by Repo.data.collectAsState()
    var bewerk by remember { mutableStateOf<Periode?>(null) }
    var nieuw by remember { mutableStateOf(false) }
    val lijst = data.periodes.sortedBy { it.van }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (lijst.isEmpty()) item { Text("Nog niets ingevuld.", modifier = Modifier.padding(8.dp)) }
            var jaar = -1
            lijst.forEach { p ->
                if (p.van.year != jaar) {
                    jaar = p.van.year
                    val j = jaar
                    item(key = "jaar$j") { Sectie(j.toString()) }
                }
                item(key = p.id) {
                    Card(
                        onClick = { bewerk = p },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text("${p.type.label}: ${p.naam}", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (p.van == p.tot) p.van.format(fmtDatum) else "${p.van.format(fmtDatum)} t/m ${p.tot.format(fmtDatum)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { nieuw = true },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Toevoegen") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
    if (nieuw) PeriodeDialoog(null) { nieuw = false }
    bewerk?.let { p -> PeriodeDialoog(p) { bewerk = null } }
}

@Composable
private fun PeriodeDialoog(bestaand: Periode?, onSluit: () -> Unit) {
    val ctx = LocalContext.current
    var type by remember { mutableStateOf(bestaand?.type ?: PeriodeType.VAKANTIE) }
    var naam by remember { mutableStateOf(bestaand?.naam ?: "") }
    var van by remember { mutableStateOf(bestaand?.van ?: LocalDate.now()) }
    var tot by remember { mutableStateOf(bestaand?.tot ?: LocalDate.now()) }

    AlertDialog(
        onDismissRequest = onSluit,
        title = { Text(if (bestaand == null) "Toevoegen" else "Bewerken") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PeriodeType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(value = naam, onValueChange = { naam = it }, label = { Text("Naam (bijv. Kerstvakantie)") }, singleLine = true)
                OutlinedButton(onClick = { kiesDatum(ctx, van) { van = it; if (tot.isBefore(it)) tot = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Van ${van.format(fmtDatum)}")
                }
                OutlinedButton(onClick = { kiesDatum(ctx, tot) { tot = if (it.isBefore(van)) van else it } }, modifier = Modifier.fillMaxWidth()) {
                    Text("t/m ${tot.format(fmtDatum)}")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = Periode(id = bestaand?.id ?: nl.vliegendaapje.waarzijndekids.data.nieuwId(), type = type,
                    naam = naam.trim().ifEmpty { type.label }, van = van, tot = tot)
                Repo.wijzig(if (bestaand == null) "Periode toegevoegd" else "Periode gewijzigd", "${p.type.label}: ${p.naam}, ${p.van} t/m ${p.tot}") { a ->
                    a.copy(periodes = a.periodes.filter { it.id != p.id } + p)
                }
                onSluit()
            }) { Text("Opslaan") }
        },
        dismissButton = {
            Row {
                if (bestaand != null) TextButton(onClick = {
                    Repo.wijzig("Periode verwijderd", "${bestaand.type.label}: ${bestaand.naam}, ${bestaand.van} t/m ${bestaand.tot}") { a ->
                        a.copy(periodes = a.periodes.filter { it.id != bestaand.id })
                    }
                    onSluit()
                }) { Text("Verwijderen", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onSluit) { Text("Annuleren") }
            }
        }
    )
}

// ---------------- Logboek ----------------

@Composable
fun LogScherm() {
    val data by Repo.data.collectAsState()
    val lijst = data.log.asReversed()
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text("Elke wijziging wordt hier automatisch vastgelegd en kan niet worden aangepast.", style = MaterialTheme.typography.bodySmall)
        }
        if (lijst.isEmpty()) item { Text("Nog geen wijzigingen.") }
        items(lijst) { l ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("${tijdstip(l.tijd)} · ${l.actie}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                if (l.details.isNotBlank()) Text(l.details, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
    }
}

// ---------------- Export ----------------

@Composable
fun ExportScherm() {
    val ctx = LocalContext.current
    val data by Repo.data.collectAsState()
    val inst by Instellingen.state.collectAsState()
    val planner = remember(data) { Planner(data) }
    var van by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var tot by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth())) }
    var bezig by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun maak(pdf: Boolean) {
        bezig = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { if (pdf) Export.pdf(ctx, data, inst, van, tot) else Export.csv(ctx, data, inst, van, tot) }
            }
            bezig = false
            r.onSuccess { f ->
                Export.deel(ctx, f, if (pdf) "application/pdf" else "text/csv", "WaarZijnDeKids ${van} t/m ${tot}")
            }.onFailure { Toast.makeText(ctx, "Export mislukt: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kies een periode. De PDF bevat de verdeling, een overzicht per dag, alle wissels met reden en de screenshots als bewijs.",
            style = MaterialTheme.typography.bodyMedium)
        BereikKiezer(van, tot, planner.eersteIngang) { a, b -> van = a; tot = b }
        if (bezig) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(onClick = { maak(true) }, enabled = !bezig, modifier = Modifier.fillMaxWidth()) { Text("PDF maken en delen") }
        OutlinedButton(onClick = { maak(false) }, enabled = !bezig, modifier = Modifier.fillMaxWidth()) { Text("Excel (CSV) maken en delen") }
    }
}

// ---------------- Instellingen ----------------

@Composable
fun InstellingenScherm() {
    val ctx = LocalContext.current
    val activity = ctx as? android.app.Activity
    val inst by Instellingen.state.collectAsState()
    val scope = rememberCoroutineScope()
    val klembord = LocalClipboardManager.current
    var mijnNaam by remember { mutableStateOf(inst.mijnNaam) }
    var exNaam by remember { mutableStateOf(inst.exNaam) }
    var email by remember { mutableStateOf(inst.email) }
    var wachtwoord by remember { mutableStateOf(inst.backupWachtwoord) }
    var agendaVersie by remember { mutableStateOf(0) }
    val agendas = remember(inst.agendaAan, agendaVersie) { if (inst.agendaAan) AgendaLezer.agendas(ctx) else emptyList() }
    var herstelUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var herstelDrive by remember { mutableStateOf<DriveBestand?>(null) }
    var driveLijst by remember { mutableStateOf<List<DriveBestand>?>(null) }
    var herstelWw by remember { mutableStateOf("") }
    var bezig by remember { mutableStateOf(false) }
    val sha1 = remember { Backup.sha1(ctx) }

    fun melding(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_LONG).show()

    fun bewaarTeksten() {
        Instellingen.wijzig {
            it.copy(
                mijnNaam = mijnNaam.trim().ifEmpty { "Ik" }, exNaam = exNaam.trim().ifEmpty { "Ex" },
                email = email.trim(), backupWachtwoord = wachtwoord
            )
        }
    }

    fun backupNu() {
        bewaarTeksten(); bezig = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { Backup.voerUit(ctx) }
            bezig = false
            melding(r.fold({ "Backup staat in Google Drive" }, { "Mislukt: ${it.message}" }))
        }
    }

    fun koppelingGelukt(r: AuthorizationResult) {
        @Suppress("DEPRECATION")
        val account = runCatching { r.toGoogleSignInAccount()?.email }.getOrNull()
        Instellingen.wijzig { it.copy(driveGekoppeld = true, googleAccount = account ?: it.googleAccount) }
        melding("Google Drive gekoppeld" + (account?.let { " ($it)" } ?: ""))
        if (Instellingen.huidig.backupWachtwoord.isNotEmpty()) backupNu()
    }

    val koppelScherm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        runCatching { Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(res.data) }
            .onSuccess { koppelingGelukt(it) }
            .onFailure { melding("Koppelen afgebroken: ${it.message}") }
    }

    fun koppelDrive() {
        val client = if (activity != null) Identity.getAuthorizationClient(activity) else Identity.getAuthorizationClient(ctx)
        client.authorize(Drive.verzoek(null))
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) koppelScherm.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                else koppelingGelukt(r)
            }
            .addOnFailureListener {
                melding("Koppelen mislukt: ${it.message}. Staat de app goed ingesteld in Google Cloud Console (pakketnaam + SHA-1)?")
            }
    }

    val agendaToestemming = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { Instellingen.wijzig { it.copy(agendaAan = true) }; agendaVersie++ }
        else melding("Zonder toestemming kan de app je agenda niet tonen")
    }
    val herstelKiezer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { herstelUri = uri; herstelWw = inst.backupWachtwoord }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Sectie("Namen")
        OutlinedTextField(value = mijnNaam, onValueChange = { mijnNaam = it }, label = { Text("Mijn naam") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = exNaam, onValueChange = { exNaam = it }, label = { Text("Naam andere ouder") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { bewaarTeksten(); melding("Opgeslagen") }) { Text("Namen opslaan") }

        HorizontalDivider()
        KleurenSectie(inst)

        HorizontalDivider()
        Sectie("Beveiliging")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("App-slot")
                Text("Vingerafdruk of pincode bij openen (en na 5 minuten weg).", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = inst.slot, onCheckedChange = { v -> Instellingen.wijzig { it.copy(slot = v) } })
        }

        HorizontalDivider()
        Sectie("Agenda")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mijn Google-agenda tonen")
                Text("Alleen lezen. Afspraken verschijnen in de weekweergave.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = inst.agendaAan, onCheckedChange = { v ->
                if (!v) Instellingen.wijzig { it.copy(agendaAan = false) }
                else if (AgendaLezer.heeftToestemming(ctx)) { Instellingen.wijzig { it.copy(agendaAan = true) }; agendaVersie++ }
                else agendaToestemming.launch(Manifest.permission.READ_CALENDAR)
            })
        }
        if (inst.agendaAan) {
            if (agendas.isEmpty()) Text("Geen Google-agenda's gevonden op deze telefoon.", style = MaterialTheme.typography.bodySmall)
            agendas.forEach { a ->
                val aan = inst.agendaIds.isEmpty() || a.id in inst.agendaIds
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = aan, onCheckedChange = { v ->
                        Instellingen.wijzig { s ->
                            val huidig = if (s.agendaIds.isEmpty()) agendas.map { it.id }.toSet() else s.agendaIds
                            val nieuw = if (v) huidig + a.id else huidig - a.id
                            s.copy(agendaIds = if (nieuw.size == agendas.size) emptySet() else nieuw.ifEmpty { setOf(-1L) })
                        }
                    })
                    Column {
                        Text(a.naam, color = Color(a.kleur).copy(alpha = 1f))
                        Text(a.account, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        HorizontalDivider()
        Sectie("Backup naar Google Drive")
        Text(
            "Een half uur na je laatste wijziging zet de app automatisch een versleutelde backup in een verborgen map in je eigen Google Drive " +
                "(alleen deze app kan daar bij; de laatste 30 blijven bewaard). Lukt dat niet, dan krijg je een melding om de backup naar jezelf te mailen.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
            value = wachtwoord, onValueChange = { wachtwoord = it }, label = { Text("Wachtwoord voor backup (verplicht)") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth()
        )
        Text(
            "De backup wordt met AES-256 versleuteld. Zonder dit wachtwoord kan niemand hem openen, ook jij niet: bewaar het goed (bijv. in je wachtwoordmanager).",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
            value = email, onValueChange = { email = it }, label = { Text("Mijn e-mailadres (voor backup per mail)") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { bewaarTeksten(); melding("Opgeslagen") }) { Text("Wachtwoord en e-mail opslaan") }

        Text(
            if (inst.driveGekoppeld) "Gekoppeld met Google Drive${inst.googleAccount?.let { " ($it)" } ?: ""}" else "Google Drive is nog niet gekoppeld",
            fontWeight = FontWeight.SemiBold,
            color = if (inst.driveGekoppeld) KleurAkkoord else MaterialTheme.colorScheme.error
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { bewaarTeksten(); koppelDrive() }) { Text(if (inst.driveGekoppeld) "Opnieuw koppelen" else "Google Drive koppelen") }
            if (inst.driveGekoppeld) TextButton(onClick = {
                Instellingen.wijzig { it.copy(driveGekoppeld = false, googleAccount = null) }
            }) { Text("Ontkoppelen") }
        }
        if (inst.laatsteBackup > 0) {
            Text(
                "Laatste backup: ${tijdstip(inst.laatsteBackup)} — ${if (inst.laatsteBackupOk) "gelukt" else "mislukt"}. ${inst.laatsteBackupMelding}",
                style = MaterialTheme.typography.bodySmall,
                color = if (inst.laatsteBackupOk) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            )
        }
        if (bezig) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !bezig, onClick = { backupNu() }) { Text("Nu backup maken") }
            OutlinedButton(enabled = !bezig, onClick = {
                bewaarTeksten(); bezig = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Backup.mailIntent(ctx) } }
                    bezig = false
                    r.onSuccess { ctx.startActivity(it) }.onFailure { melding("Mislukt: ${it.message}") }
                }
            }) { Text("Backup mailen") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = inst.driveGekoppeld && !bezig, onClick = {
                bezig = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Drive.lijst(Drive.tokenStil(ctx)) } }
                    bezig = false
                    r.onSuccess { driveLijst = it }.onFailure { melding("Ophalen mislukt: ${it.message}") }
                }
            }) { Text("Terugzetten uit Drive…") }
            TextButton(onClick = { herstelKiezer.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) {
                Text("Terugzetten uit bestand…")
            }
        }

        HorizontalDivider()
        Sectie("Voor de koppeling in Google Cloud Console")
        Text("Pakketnaam: ${ctx.packageName}", style = MaterialTheme.typography.bodySmall)
        Text("SHA-1: $sha1", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { klembord.setText(AnnotatedString(sha1)); melding("SHA-1 gekopieerd") }) { Text("SHA-1 kopiëren") }

        Spacer(Modifier.height(24.dp))
        val versie = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
        Text("WaarZijnDeKids $versie", style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(24.dp))
    }

    driveLijst?.let { lijst ->
        AlertDialog(
            onDismissRequest = { driveLijst = null },
            title = { Text("Kies een backup") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (lijst.isEmpty()) Text("Nog geen backups in Google Drive.")
                    lijst.forEach { b ->
                        ListItem(
                            headlineContent = { Text(b.naam.removePrefix("WaarZijnDeKids-backup-").removeSuffix(".zip")) },
                            supportingContent = { Text("${b.grootte / 1024} kB") },
                            modifier = Modifier.clickable { herstelDrive = b; herstelWw = inst.backupWachtwoord; driveLijst = null }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { driveLijst = null }) { Text("Sluiten") } }
        )
    }

    if (herstelUri != null || herstelDrive != null) {
        val uri = herstelUri
        val drive = herstelDrive
        AlertDialog(
            onDismissRequest = { herstelUri = null; herstelDrive = null },
            title = { Text("Backup terugzetten?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Alle huidige gegevens in de app worden vervangen door de inhoud van de backup.")
                    OutlinedTextField(
                        value = herstelWw, onValueChange = { herstelWw = it }, label = { Text("Wachtwoord van de backup") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ww = herstelWw
                    herstelUri = null; herstelDrive = null
                    bezig = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching {
                                if (drive != null) {
                                    val f = java.io.File(java.io.File(ctx.cacheDir, "deel").apply { mkdirs() }, "herstel.zip")
                                    Drive.download(Drive.tokenStil(ctx), drive.id, f)
                                    f.inputStream().use { Backup.herstel(it, ww) }
                                    f.delete()
                                } else if (uri != null) {
                                    ctx.contentResolver.openInputStream(uri)!!.use { Backup.herstel(it, ww) }
                                }
                            }
                        }
                        bezig = false
                        melding(r.fold({ "Backup teruggezet" }, { "Terugzetten mislukt (wachtwoord juist?): ${it.message}" }))
                    }
                }) { Text("Terugzetten") }
            },
            dismissButton = { TextButton(onClick = { herstelUri = null; herstelDrive = null }) { Text("Annuleren") } }
        )
    }
}
