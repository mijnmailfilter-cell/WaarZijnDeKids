package nl.vliegendaapje.waarzijndekids.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

enum class Ouder {
    IK, EX;
    fun ander(): Ouder = if (this == IK) EX else IK
}

enum class Blok(val label: String, val kort: String) {
    OCHTEND("Ochtend", "Ochtend"),
    MIDDAG("Middag", "Middag"),
    AVOND("Avond & nacht", "Avond")
}

enum class Status(val label: String) {
    VOORGESTELD("Voorgesteld"),
    AKKOORD("Akkoord"),
    AFGEWEZEN("Afgewezen"),
    INGETROKKEN("Ingetrokken")
}

enum class Manier(val label: String) {
    APP("App"),
    MAIL("Mail"),
    MONDELING("Mondeling")
}

enum class PeriodeType(val label: String) {
    VAKANTIE("Vakantie"),
    STUDIEDAG("Studiedag"),
    STUDIEMIDDAG("Studiemiddag"),
    FEESTDAG("Feestdag"),
    ANDERS("Anders")
}

fun nieuwId(): String = UUID.randomUUID().toString()

/** Eén dag in het vaste schema. De ochtend volgt altijd uit de avond van de dag ervoor. */
data class SchemaDag(val middag: Ouder, val avond: Ouder)

/**
 * Een versie van het vaste schema, geldig vanaf [ingang]. Gaat uit van even/oneven weeknummers (ISO).
 * [dagen] heeft 14 items: index 0..6 = maandag..zondag EVEN week, 7..13 = maandag..zondag ONEVEN week.
 */
data class SchemaVersie(
    val id: String = nieuwId(),
    val ingang: LocalDate,
    val dagen: List<SchemaDag>
)

enum class Besluit(val label: String) { BEVESTIGD("Zo gelaten"), NIET_TOEPASSEN("Niet toegepast") }
enum class RegelSoort(val label: String) { VERJAARDAG("Verjaardag"), FEESTDAG("Feestdag") }
enum class RegelVerdeling(val label: String) { OM_HET_JAAR("Om het jaar"), ALTIJD("Altijd bij") }

enum class Feestdag(val label: String) {
    NIEUWJAARSDAG("Nieuwjaarsdag"),
    GOEDE_VRIJDAG("Goede Vrijdag"),
    PASEN1("Eerste Paasdag"),
    PASEN2("Tweede Paasdag"),
    KONINGSDAG("Koningsdag"),
    BEVRIJDINGSDAG("Bevrijdingsdag"),
    MOEDERDAG("Moederdag"),
    HEMELVAART("Hemelvaartsdag"),
    PINKSTEREN1("Eerste Pinksterdag"),
    PINKSTEREN2("Tweede Pinksterdag"),
    VADERDAG("Vaderdag"),
    SINTERKLAAS("Sinterklaas (5 december)"),
    KERSTAVOND("Kerstavond (24 december)"),
    KERST1("Eerste Kerstdag"),
    KERST2("Tweede Kerstdag"),
    OUDJAAR("Oudejaarsdag (31 december)");

    fun datum(j: Int): LocalDate = when (this) {
        NIEUWJAARSDAG -> LocalDate.of(j, 1, 1)
        GOEDE_VRIJDAG -> pasen(j).minusDays(2)
        PASEN1 -> pasen(j)
        PASEN2 -> pasen(j).plusDays(1)
        KONINGSDAG -> LocalDate.of(j, 4, 27).let { if (it.dayOfWeek == DayOfWeek.SUNDAY) it.minusDays(1) else it }
        BEVRIJDINGSDAG -> LocalDate.of(j, 5, 5)
        MOEDERDAG -> LocalDate.of(j, 5, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY))
        HEMELVAART -> pasen(j).plusDays(39)
        PINKSTEREN1 -> pasen(j).plusDays(49)
        PINKSTEREN2 -> pasen(j).plusDays(50)
        VADERDAG -> LocalDate.of(j, 6, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.SUNDAY))
        SINTERKLAAS -> LocalDate.of(j, 12, 5)
        KERSTAVOND -> LocalDate.of(j, 12, 24)
        KERST1 -> LocalDate.of(j, 12, 25)
        KERST2 -> LocalDate.of(j, 12, 26)
        OUDJAAR -> LocalDate.of(j, 12, 31)
    }

    companion object {
        /** Paasdatum (algoritme van Meeus/Jones/Butcher). */
        fun pasen(j: Int): LocalDate {
            val a = j % 19; val b = j / 100; val c = j % 100; val d = b / 4; val e = b % 4
            val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
            val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val n = h + l - 7 * m + 114
            return LocalDate.of(j, n / 31, (n % 31) + 1)
        }
    }
}

/**
 * Een vaste verdeelregel voor een bijzondere dag (verjaardag of feestdag).
 * Om het jaar: in even jaren bij [ouder], in oneven jaren bij de ander. Altijd: elk jaar bij [ouder].
 * Welke blokken: [nachtVoor] = avond/nacht vóór de dag, [middag] = de middag van de dag zelf, [nachtNa] = avond/nacht van de dag.
 */
data class Regel(
    val id: String = nieuwId(),
    val soort: RegelSoort,
    val naam: String,
    val feestdag: Feestdag? = null,
    val maand: Int = 1,
    val dag: Int = 1,
    val actief: Boolean = true,
    val verdeling: RegelVerdeling = RegelVerdeling.OM_HET_JAAR,
    val ouder: Ouder = Ouder.IK,
    val nachtVoor: Boolean = true,
    val middag: Boolean = true,
    val nachtNa: Boolean = true
) {
    fun datumIn(j: Int): LocalDate = feestdag?.datum(j)
        ?: runCatching { LocalDate.of(j, maand, dag) }.getOrElse { LocalDate.of(j, maand, 28) }

    fun ouderIn(j: Int): Ouder = if (verdeling == RegelVerdeling.ALTIJD || j % 2 == 0) ouder else ouder.ander()
}

fun besluitSleutel(regelId: String, jaar: Int) = "$regelId:$jaar"
fun week53Sleutel(jaar: Int) = "week53:$jaar"

/** Een gewijzigd moment. Blok is MIDDAG of AVOND (avond bepaalt ook de ochtend erna). */
data class Wijziging(val datum: LocalDate, val blok: Blok, val naar: Ouder)

data class Wissel(
    val id: String = nieuwId(),
    val aangemaakt: Long = System.currentTimeMillis(),
    val gewijzigd: Long = aangemaakt,
    val status: Status = Status.AKKOORD,
    val wijzigingen: List<Wijziging> = emptyList(),
    val reden: String = "",
    val manier: Manier = Manier.APP,
    /** null = in overleg (niet op verzoek van één ouder). */
    val gevraagdDoor: Ouder? = Ouder.EX,
    val bewijs: List<String> = emptyList(),
    val notitie: String = ""
) {
    val eersteDatum: LocalDate? get() = wijzigingen.minOfOrNull { it.datum }
    val laatsteDatum: LocalDate? get() = wijzigingen.maxOfOrNull { it.datum }
}

data class Periode(
    val id: String = nieuwId(),
    val type: PeriodeType,
    val naam: String,
    val van: LocalDate,
    val tot: LocalDate
) {
    fun bevat(d: LocalDate) = !d.isBefore(van) && !d.isAfter(tot)
}

data class LogItem(val tijd: Long, val actie: String, val details: String)

data class AppData(
    val schemas: List<SchemaVersie> = emptyList(),
    val wissels: List<Wissel> = emptyList(),
    val periodes: List<Periode> = emptyList(),
    val notities: Map<LocalDate, String> = emptyMap(),
    val log: List<LogItem> = emptyList(),
    val regels: List<Regel> = emptyList(),
    val besluiten: Map<String, Besluit> = emptyMap()
)

object Json {
    private inline fun <reified E : Enum<E>> enumVan(s: String?, standaard: E): E =
        runCatching { enumValueOf<E>(s ?: "") }.getOrDefault(standaard)

    fun naarJson(d: AppData): JSONObject = JSONObject().apply {
        put("versie", 1)
        put("schemas", JSONArray().apply {
            d.schemas.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("ingang", s.ingang.toString())
                    put("dagen", JSONArray().apply {
                        s.dagen.forEach { dag ->
                            put(JSONObject().put("middag", dag.middag.name).put("avond", dag.avond.name))
                        }
                    })
                })
            }
        })
        put("wissels", JSONArray().apply {
            d.wissels.forEach { w ->
                put(JSONObject().apply {
                    put("id", w.id)
                    put("aangemaakt", w.aangemaakt)
                    put("gewijzigd", w.gewijzigd)
                    put("status", w.status.name)
                    put("reden", w.reden)
                    put("manier", w.manier.name)
                    put("gevraagdDoor", w.gevraagdDoor?.name ?: "OVERLEG")
                    put("notitie", w.notitie)
                    put("bewijs", JSONArray().apply { w.bewijs.forEach { put(it) } })
                    put("wijzigingen", JSONArray().apply {
                        w.wijzigingen.forEach { z ->
                            put(JSONObject().put("datum", z.datum.toString()).put("blok", z.blok.name).put("naar", z.naar.name))
                        }
                    })
                })
            }
        })
        put("periodes", JSONArray().apply {
            d.periodes.forEach { p ->
                put(JSONObject().put("id", p.id).put("type", p.type.name).put("naam", p.naam)
                    .put("van", p.van.toString()).put("tot", p.tot.toString()))
            }
        })
        put("notities", JSONObject().apply { d.notities.forEach { (k, v) -> put(k.toString(), v) } })
        put("regels", JSONArray().apply {
            d.regels.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("soort", r.soort.name); put("naam", r.naam)
                    put("feestdag", r.feestdag?.name ?: ""); put("maand", r.maand); put("dag", r.dag)
                    put("actief", r.actief); put("verdeling", r.verdeling.name); put("ouder", r.ouder.name)
                    put("nachtVoor", r.nachtVoor); put("middag", r.middag); put("nachtNa", r.nachtNa)
                })
            }
        })
        put("besluiten", JSONObject().apply { d.besluiten.forEach { (k, v) -> put(k, v.name) } })
        put("log", JSONArray().apply {
            d.log.forEach { l -> put(JSONObject().put("tijd", l.tijd).put("actie", l.actie).put("details", l.details)) }
        })
    }

    private fun JSONArray?.objecten(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    fun vanJson(o: JSONObject): AppData {
        val schemas = o.optJSONArray("schemas").objecten().map { s ->
            SchemaVersie(
                id = s.optString("id", nieuwId()),
                ingang = LocalDate.parse(s.getString("ingang")),
                dagen = s.optJSONArray("dagen").objecten().map {
                    SchemaDag(enumVan(it.optString("middag"), Ouder.IK), enumVan(it.optString("avond"), Ouder.IK))
                }.let { l -> if (l.size == 14) l else List(14) { i -> l.getOrElse(i) { SchemaDag(Ouder.IK, Ouder.IK) } } }
            )
        }
        val wissels = o.optJSONArray("wissels").objecten().map { w ->
            val bewijsArr = w.optJSONArray("bewijs")
            Wissel(
                id = w.optString("id", nieuwId()),
                aangemaakt = w.optLong("aangemaakt"),
                gewijzigd = w.optLong("gewijzigd", w.optLong("aangemaakt")),
                status = enumVan(w.optString("status"), Status.AKKOORD),
                reden = w.optString("reden"),
                manier = enumVan(w.optString("manier"), Manier.APP),
                gevraagdDoor = w.optString("gevraagdDoor").let { g -> if (g == "OVERLEG") null else enumVan(g, Ouder.EX) },
                notitie = w.optString("notitie"),
                bewijs = if (bewijsArr == null) emptyList() else (0 until bewijsArr.length()).map { bewijsArr.getString(it) },
                wijzigingen = w.optJSONArray("wijzigingen").objecten().map {
                    Wijziging(LocalDate.parse(it.getString("datum")), enumVan(it.optString("blok"), Blok.AVOND), enumVan(it.optString("naar"), Ouder.IK))
                }
            )
        }
        val periodes = o.optJSONArray("periodes").objecten().map { p ->
            Periode(
                id = p.optString("id", nieuwId()),
                type = enumVan(p.optString("type"), PeriodeType.VAKANTIE),
                naam = p.optString("naam"),
                van = LocalDate.parse(p.getString("van")),
                tot = LocalDate.parse(p.getString("tot"))
            )
        }
        val notities = HashMap<LocalDate, String>()
        o.optJSONObject("notities")?.let { n -> n.keys().forEach { k -> notities[LocalDate.parse(k)] = n.getString(k) } }
        val log = o.optJSONArray("log").objecten().map { LogItem(it.optLong("tijd"), it.optString("actie"), it.optString("details")) }
        val regels = o.optJSONArray("regels").objecten().map { r ->
            val fd = r.optString("feestdag")
            Regel(
                id = r.optString("id", nieuwId()),
                soort = enumVan(r.optString("soort"), RegelSoort.VERJAARDAG),
                naam = r.optString("naam"),
                feestdag = if (fd.isNullOrEmpty()) null else runCatching { Feestdag.valueOf(fd) }.getOrNull(),
                maand = r.optInt("maand", 1), dag = r.optInt("dag", 1),
                actief = r.optBoolean("actief", true),
                verdeling = enumVan(r.optString("verdeling"), RegelVerdeling.OM_HET_JAAR),
                ouder = enumVan(r.optString("ouder"), Ouder.IK),
                nachtVoor = r.optBoolean("nachtVoor", true), middag = r.optBoolean("middag", true), nachtNa = r.optBoolean("nachtNa", true)
            )
        }
        val besluiten = HashMap<String, Besluit>()
        o.optJSONObject("besluiten")?.let { b -> b.keys().forEach { k -> runCatching { besluiten[k] = Besluit.valueOf(b.getString(k)) } } }
        return AppData(schemas, wissels, periodes, notities, log, regels, besluiten)
    }
}
