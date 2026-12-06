package nl.vliegendaapje.waarzijndekids.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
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
 * Een versie van het vaste 2-weekse schema, geldig vanaf [ingang].
 * [dagen] heeft 14 items: index 0 = maandag week 1 ... index 13 = zondag week 2.
 * [startWeek] = 0 als de week van de ingangsdatum week 1 is, 1 als het week 2 is.
 */
data class SchemaVersie(
    val id: String = nieuwId(),
    val ingang: LocalDate,
    val startWeek: Int = 0,
    val dagen: List<SchemaDag>
)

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
    val gevraagdDoor: Ouder = Ouder.EX,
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
    val log: List<LogItem> = emptyList()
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
                    put("startWeek", s.startWeek)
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
                    put("gevraagdDoor", w.gevraagdDoor.name)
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
                startWeek = s.optInt("startWeek", 0),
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
                gevraagdDoor = enumVan(w.optString("gevraagdDoor"), Ouder.EX),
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
        return AppData(schemas, wissels, periodes, notities, log)
    }
}
