package nl.vliegendaapje.waarzijndekids.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** Alle gegevens staan lokaal in de app (data.json + map bewijs/). */
object Repo {
    private var bestand: File? = null
    private var appCtx: Context? = null
    lateinit var bewijsDir: File
        private set

    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data

    @Synchronized
    fun init(ctx: Context) {
        if (bestand != null) return
        val f = File(ctx.filesDir, "data.json")
        bewijsDir = File(ctx.filesDir, "bewijs").apply { mkdirs() }
        if (f.exists()) {
            runCatching { _data.value = Json.vanJson(JSONObject(f.readText())) }
        }
        bestand = f
        appCtx = ctx.applicationContext
        vulStandaard()
    }

    /** Eerste start: schema uit de besproken regeling, en de lijst feestdagen (uitgevinkt). */
    private fun vulStandaard() {
        var d = _data.value
        var gewijzigd = false
        if (d.schemas.isEmpty() && d.log.isEmpty()) {
            d = d.copy(
                schemas = listOf(standaardSchema(maandagVan(LocalDate.now()))),
                log = d.log + LogItem(System.currentTimeMillis(), "Schemaversie toegevoegd", "Standaardschema uit de besproken regeling (even/oneven weken)")
            )
            gewijzigd = true
        }
        val ontbrekend = Feestdag.entries.filter { f -> d.regels.none { it.feestdag == f } }
        if (ontbrekend.isNotEmpty()) {
            d = d.copy(regels = d.regels + ontbrekend.map { f ->
                val alleenAvond = f == Feestdag.KERSTAVOND || f == Feestdag.OUDJAAR || f == Feestdag.SINTERKLAAS
                Regel(
                    soort = RegelSoort.FEESTDAG, naam = f.label, feestdag = f, actief = false,
                    nachtVoor = false, middag = true, nachtNa = alleenAvond
                )
            })
            gewijzigd = true
        }
        val marker = "import:schooljaar-2026-2027"
        if (d.besluiten[marker] == null) {
            fun dag(s: String) = LocalDate.parse(s)
            val V = PeriodeType.VAKANTIE; val S = PeriodeType.STUDIEDAG; val M = PeriodeType.STUDIEMIDDAG; val F = PeriodeType.FEESTDAG
            val lijst = listOf(
                Periode(type = V, naam = "Herfstvakantie", van = dag("2026-10-19"), tot = dag("2026-10-23")),
                Periode(type = V, naam = "Kerstvakantie", van = dag("2026-12-21"), tot = dag("2027-01-01")),
                Periode(type = V, naam = "Carnavalsvakantie", van = dag("2027-02-08"), tot = dag("2027-02-12")),
                Periode(type = F, naam = "Goede Vrijdag (school vrij)", van = dag("2027-03-26"), tot = dag("2027-03-26")),
                Periode(type = F, naam = "Tweede Paasdag (school vrij)", van = dag("2027-03-29"), tot = dag("2027-03-29")),
                Periode(type = V, naam = "Meivakantie (incl. Hemelvaart)", van = dag("2027-04-26"), tot = dag("2027-05-07")),
                Periode(type = F, naam = "Tweede Pinksterdag (school vrij)", van = dag("2027-05-17"), tot = dag("2027-05-17")),
                Periode(type = V, naam = "Zomervakantie", van = dag("2027-07-26"), tot = dag("2027-09-03"))
            ) + listOf("2026-09-24", "2026-10-05", "2026-11-17", "2026-12-07", "2027-04-15", "2027-05-14", "2027-06-28").map {
                Periode(type = S, naam = "Studiedag (kinderen vrij)", van = dag(it), tot = dag(it))
            } + listOf("2026-10-16", "2026-12-04", "2026-12-18", "2027-02-05", "2027-02-26", "2027-04-23", "2027-06-25", "2027-07-23").map {
                Periode(type = M, naam = "Vrije middag (12.15 uit)", van = dag(it), tot = dag(it))
            }
            val nieuw = lijst.filter { p -> d.periodes.none { it.van == p.van && it.type == p.type } }
            d = d.copy(
                periodes = d.periodes + nieuw,
                besluiten = d.besluiten + (marker to Besluit.BEVESTIGD),
                log = d.log + LogItem(System.currentTimeMillis(), "Schoolvakanties toegevoegd", "Schooljaar 2026-2027: ${nieuw.size} vakanties, studiedagen en vrije middagen")
            )
            gewijzigd = true
        }
        val kerstMarker = "import:excel-kerst-2026"
        if (d.besluiten[kerstMarker] == null) {
            d = voegExcelPeriodeToe(d, kerstMarker)
            gewijzigd = true
        }
        val overlegMarker = "migratie:kerst-in-overleg"
        if (d.besluiten[overlegMarker] == null) {
            d = d.copy(
                wissels = d.wissels.map {
                    if (it.reden.startsWith("Afspraken kerstvakantie en week 53")) it.copy(gevraagdDoor = null, notitie = "Automatisch ingevoerd uit het Excel-overzicht.") else it
                },
                besluiten = d.besluiten + (overlegMarker to Besluit.BEVESTIGD)
            )
            gewijzigd = true
        }
        val volledigMarker = "migratie:excel-kerst-volledig"
        if (d.besluiten[volledigMarker] == null) {
            val oud = d.wissels.find { it.reden.startsWith("Afspraken kerstvakantie en week 53") }
            val excel = "DDD DDI III III III IDD DDD DDD DDD DII III III III III IID DDD DDD DDD DDD DDI III III III".split(" ")
            val eerste = LocalDate.of(2026, 12, 12)
            fun ouder(c: Char) = if (c == 'D') Ouder.IK else Ouder.EX
            val wijz = excel.flatMapIndexed { i, x ->
                val dag = eerste.plusDays(i.toLong())
                listOf(
                    Wijziging(dag, Blok.OCHTEND, ouder(x[0])),
                    Wijziging(dag, Blok.MIDDAG, ouder(x[1])),
                    Wijziging(dag, Blok.AVOND, ouder(x[2]))
                )
            }
            // even oud als de oorspronkelijke import, zodat latere wissels op verzoek blijven voorgaan
            val tijd = oud?.aangemaakt ?: ((d.wissels.minOfOrNull { it.aangemaakt } ?: System.currentTimeMillis()) - 1)
            val w = (oud ?: Wissel()).copy(
                aangemaakt = tijd,
                gewijzigd = System.currentTimeMillis(),
                status = Status.AKKOORD,
                wijzigingen = wijz,
                gevraagdDoor = null,
                manier = Manier.APP,
                reden = "Afspraken kerstvakantie en week 53 (12 december t/m 3 januari), in overleg, volgens het Excel-overzicht",
                notitie = "Alle blokken van deze periode zijn vastgelegd, zodat schema en feestdagregels hier niets meer veranderen."
            )
            d = d.copy(
                wissels = d.wissels.filter { it.id != w.id } + w,
                besluiten = d.besluiten + (volledigMarker to Besluit.BEVESTIGD),
                log = d.log + LogItem(System.currentTimeMillis(), "Wissel gewijzigd", "Kerstvakantie/week 53 volledig volgens Excel vastgelegd (in overleg, ${wijz.size} blokken)")
            )
            gewijzigd = true
        }
        if (gewijzigd) {
            _data.value = d
            bewaar()
        }
    }

    /**
     * Verdeling 12-12-2026 t/m 3-1-2027 uit het Excel-overzicht (ochtend/middag/avond; D = ik, I = ex).
     * Alleen blokken die afwijken van schema + regels worden als één akkoord-wissel vastgelegd.
     */
    private fun voegExcelPeriodeToe(start: AppData, marker: String): AppData {
        val excel = "DDD DDI III III III IDD DDD DDD DDD DII III III III III IID DDD DDD DDD DDD DDI III III III".split(" ")
        val eerste = LocalDate.of(2026, 12, 12)
        fun ouder(c: Char) = if (c == 'D') Ouder.IK else Ouder.EX
        val basis = Planner(start)
        val wijz = ArrayList<Wijziging>()
        excel.forEachIndexed { i, x ->
            val d = eerste.plusDays(i.toLong())
            if (basis.basis(d, Blok.MIDDAG) != ouder(x[1])) wijz += Wijziging(d, Blok.MIDDAG, ouder(x[1]))
            if (basis.basis(d, Blok.AVOND) != ouder(x[2])) wijz += Wijziging(d, Blok.AVOND, ouder(x[2]))
        }
        val tijdelijk = Wissel(status = Status.AKKOORD, wijzigingen = wijz)
        val met = Planner(start.copy(wissels = start.wissels + tijdelijk))
        excel.forEachIndexed { i, x ->
            val d = eerste.plusDays(i.toLong())
            if (met.actueel(d, Blok.OCHTEND) != ouder(x[0])) wijz += Wijziging(d, Blok.OCHTEND, ouder(x[0]))
        }
        var d = start.copy(besluiten = start.besluiten + (marker to Besluit.BEVESTIGD))
        if (wijz.isNotEmpty()) {
            val w = Wissel(
                status = Status.AKKOORD,
                wijzigingen = wijz.sortedWith(compareBy({ it.datum }, { it.blok })),
                reden = "Afspraken kerstvakantie en week 53 (12 december t/m 3 januari), overgenomen uit het Excel-overzicht",
                manier = Manier.APP,
                gevraagdDoor = null,
                notitie = "Automatisch ingevoerd uit het Excel-overzicht."
            )
            d = d.copy(wissels = d.wissels + w)
        }
        val notities = mapOf(
            LocalDate.of(2026, 12, 14) to "Hof van Saksen",
            LocalDate.of(2026, 12, 15) to "Hof van Saksen",
            LocalDate.of(2026, 12, 16) to "Hof van Saksen",
            LocalDate.of(2026, 12, 17) to "Hof van Saksen",
            LocalDate.of(2026, 12, 18) to "Hof van Saksen",
            LocalDate.of(2026, 12, 21) to "Zitting Shinyhunters 13.00",
            LocalDate.of(2026, 12, 31) to "Oud & Nieuw"
        ).filterKeys { it !in d.notities }
        return d.copy(
            notities = d.notities + notities,
            besluiten = d.besluiten + (week53Sleutel(2026) to Besluit.BEVESTIGD),
            log = d.log + LogItem(
                System.currentTimeMillis(), "Wissel toegevoegd",
                "Verdeling 12-12-2026 t/m 3-1-2027 uit Excel: ${wijz.size} afwijkende blokken als akkoord-wissel; ${notities.size} opmerkingen; week 53 afgehandeld"
            )
        )
    }

    fun standaardSchema(ingang: LocalDate): SchemaVersie {
        val I = Ouder.IK; val E = Ouder.EX
        // middag/avond; ochtend volgt uit de avond ervoor
        val even = listOf(SchemaDag(E, E), SchemaDag(E, E), SchemaDag(E, E), SchemaDag(I, I), SchemaDag(I, I), SchemaDag(I, I), SchemaDag(I, E))
        val oneven = listOf(SchemaDag(E, E), SchemaDag(E, E), SchemaDag(E, I), SchemaDag(I, I), SchemaDag(E, E), SchemaDag(E, E), SchemaDag(E, E))
        return SchemaVersie(ingang = ingang, dagen = even + oneven)
    }

    /** Elke wijziging komt automatisch in het logboek. */
    @Synchronized
    fun wijzig(actie: String, details: String, f: (AppData) -> AppData) {
        val nieuw = f(_data.value)
        _data.value = nieuw.copy(log = nieuw.log + LogItem(System.currentTimeMillis(), actie, details))
        bewaar()
        appCtx?.let { BackupWorker.planNaWijziging(it) }
    }

    @Synchronized
    fun vervangAlles(nieuw: AppData, details: String) {
        _data.value = nieuw.copy(log = nieuw.log + LogItem(System.currentTimeMillis(), "Backup teruggezet", details))
        vulStandaard()
        bewaar()
    }

    fun alsJsonTekst(): String = Json.naarJson(_data.value).toString(2)

    private fun bewaar() {
        val f = bestand ?: return
        val tmp = File(f.parentFile, "data.json.tmp")
        tmp.writeText(Json.naarJson(_data.value).toString())
        if (!tmp.renameTo(f)) {
            f.delete(); tmp.renameTo(f)
        }
    }
}

const val STANDAARD_KLEUR_IK = 0xFF9FB6DA.toInt()
const val STANDAARD_KLEUR_EX = 0xFFF4B8CB.toInt()

/** Huidige blokkleuren als Compose-state, zodat schermen direct meekleuren. */
object Palet {
    var ik by androidx.compose.runtime.mutableIntStateOf(STANDAARD_KLEUR_IK)
    var ex by androidx.compose.runtime.mutableIntStateOf(STANDAARD_KLEUR_EX)
}

data class Inst(
    val mijnNaam: String = "Dimar",
    val exNaam: String = "Inge",
    val email: String = "",
    val driveGekoppeld: Boolean = false,
    val googleAccount: String? = null,
    val backupWachtwoord: String = "",
    val slot: Boolean = true,
    val agendaAan: Boolean = false,
    val agendaIds: Set<Long> = emptySet(),
    val laatsteBackup: Long = 0,
    val laatsteBackupOk: Boolean = true,
    val laatsteBackupMelding: String = "",
    val kleurIk: Int = STANDAARD_KLEUR_IK,
    val kleurEx: Int = STANDAARD_KLEUR_EX
) {
    fun naam(o: Ouder): String = if (o == Ouder.IK) mijnNaam else exNaam
    fun herkomst(o: Ouder?): String = if (o == null) "in overleg" else "gevraagd door ${naam(o)}"
}

object Instellingen {
    private lateinit var sp: SharedPreferences
    private val _s = MutableStateFlow(Inst())
    val state: StateFlow<Inst> = _s
    val huidig: Inst get() = _s.value

    @Synchronized
    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.getSharedPreferences("instellingen", Context.MODE_PRIVATE)
        _s.value = Inst(
            mijnNaam = sp.getString("mijnNaam", "Dimar") ?: "Dimar",
            exNaam = sp.getString("exNaam", "Inge") ?: "Inge",
            email = sp.getString("email", "") ?: "",
            driveGekoppeld = sp.getBoolean("driveGekoppeld", false),
            googleAccount = sp.getString("googleAccount", null),
            backupWachtwoord = sp.getString("backupWachtwoord", "") ?: "",
            slot = sp.getBoolean("slot", true),
            agendaAan = sp.getBoolean("agendaAan", false),
            agendaIds = sp.getStringSet("agendaIds", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet(),
            laatsteBackup = sp.getLong("laatsteBackup", 0),
            laatsteBackupOk = sp.getBoolean("laatsteBackupOk", true),
            laatsteBackupMelding = sp.getString("laatsteBackupMelding", "") ?: "",
            kleurIk = sp.getInt("kleurIk", STANDAARD_KLEUR_IK),
            kleurEx = sp.getInt("kleurEx", STANDAARD_KLEUR_EX)
        )
        Palet.ik = _s.value.kleurIk; Palet.ex = _s.value.kleurEx
    }

    @Synchronized
    fun wijzig(f: (Inst) -> Inst) {
        val n = f(_s.value)
        _s.value = n
        Palet.ik = n.kleurIk; Palet.ex = n.kleurEx
        sp.edit()
            .putString("mijnNaam", n.mijnNaam)
            .putString("exNaam", n.exNaam)
            .putString("email", n.email)
            .putBoolean("driveGekoppeld", n.driveGekoppeld)
            .putString("googleAccount", n.googleAccount)
            .putString("backupWachtwoord", n.backupWachtwoord)
            .putBoolean("slot", n.slot)
            .putBoolean("agendaAan", n.agendaAan)
            .putStringSet("agendaIds", n.agendaIds.map { it.toString() }.toSet())
            .putLong("laatsteBackup", n.laatsteBackup)
            .putBoolean("laatsteBackupOk", n.laatsteBackupOk)
            .putString("laatsteBackupMelding", n.laatsteBackupMelding)
            .putInt("kleurIk", n.kleurIk)
            .putInt("kleurEx", n.kleurEx)
            .apply()
    }
}
