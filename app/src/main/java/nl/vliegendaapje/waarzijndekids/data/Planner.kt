package nl.vliegendaapje.waarzijndekids.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields

fun maandagVan(d: LocalDate): LocalDate = d.with(DayOfWeek.MONDAY)
fun isEvenWeek(d: LocalDate): Boolean = d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % 2 == 0
fun heeft53Weken(jaar: Int): Boolean = LocalDate.of(jaar, 12, 28).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) == 53

class BlokTelling {
    var ik = 0
    var ex = 0
    var onbekend = 0
    // alleen dagen waarop zowel afspraak (schema + regels) als werkelijkheid bekend zijn (voor het saldo)
    var schemaIk = 0
    var schemaEx = 0
    var werkelijkIkVergelijk = 0

    val totaal get() = ik + ex
    fun pctIk(): Double = if (totaal == 0) 0.0 else ik * 100.0 / totaal
    fun pctEx(): Double = if (totaal == 0) 0.0 else ex * 100.0 / totaal
    /** Positief: de kinderen waren vaker bij mij dan volgens de afspraak. */
    val saldo get() = werkelijkIkVergelijk - schemaIk

    fun plus(o: BlokTelling): BlokTelling = BlokTelling().also {
        it.ik = ik + o.ik; it.ex = ex + o.ex; it.onbekend = onbekend + o.onbekend
        it.schemaIk = schemaIk + o.schemaIk; it.schemaEx = schemaEx + o.schemaEx
        it.werkelijkIkVergelijk = werkelijkIkVergelijk + o.werkelijkIkVergelijk
    }
}

/** Eén keer dat een verdeelregel van toepassing is (bijv. Eerste Kerstdag 2027). */
data class RegelHit(val regel: Regel, val jaar: Int, val datum: LocalDate, val ouder: Ouder, val besluit: Besluit?) {
    val sleutel: String get() = besluitSleutel(regel.id, jaar)
    val open: Boolean get() = besluit == null
    val toegepast: Boolean get() = besluit != Besluit.NIET_TOEPASSEN
}

/**
 * Rekent uit wie wanneer verantwoordelijk is.
 * Volgorde: vast schema → verdeelregels (verjaardagen/feestdagen) → akkoord gegeven wissels.
 * De ochtend volgt uit de avond ervoor, tenzij een wissel de ochtend apart wijzigt.
 */
class Planner(data: AppData) {
    private val schemas = data.schemas.sortedBy { it.ingang }
    private val akkoord = HashMap<Pair<LocalDate, Blok>, Ouder>()
    private val voorstel = HashMap<Pair<LocalDate, Blok>, Ouder>()
    private val afgewezenEigen = HashSet<Pair<LocalDate, Blok>>()
    private val overleg = HashMap<Pair<LocalDate, Blok>, Ouder>()
    private val regelHits = HashMap<Pair<LocalDate, Blok>, RegelHit>()
    val voorkomens: List<RegelHit>

    init {
        data.wissels.sortedBy { it.aangemaakt }.forEach { w ->
            val doel = when (w.status) {
                Status.AKKOORD -> akkoord
                Status.VOORGESTELD -> voorstel
                else -> null
            }
            if (doel != null) pasToe(doel, w)
            if (w.status == Status.AKKOORD && w.gevraagdDoor == null) pasToe(overleg, w)
            if (w.status == Status.AFGEWEZEN && w.gevraagdDoor == Ouder.IK) {
                w.wijzigingen.forEach { afgewezenEigen += it.datum to it.blok }
            }
        }
        val lijst = ArrayList<RegelHit>()
        val nu = LocalDate.now().year
        for (j in (nu - 6)..(nu + 6)) {
            for (r in data.regels) {
                if (!r.actief) continue
                val d = r.datumIn(j)
                val hit = RegelHit(r, j, d, r.ouderIn(j), data.besluiten[besluitSleutel(r.id, j)])
                lijst += hit
                if (r.nachtVoor) regelHits[d.minusDays(1) to Blok.AVOND] = hit
                if (r.middag) regelHits[d to Blok.MIDDAG] = hit
                if (r.nachtNa) regelHits[d to Blok.AVOND] = hit
            }
        }
        voorkomens = lijst.sortedBy { it.datum }
    }

    /**
     * Zet de wijzigingen van een wissel in de kaart. Een gewijzigde avond laat de ochtend erna weer
     * meelopen: een eerder vastgelegde ochtend voor die dag vervalt, tenzij deze wissel hem zelf vastlegt.
     */
    private fun pasToe(kaart: HashMap<Pair<LocalDate, Blok>, Ouder>, w: Wissel) {
        val expliciet = w.wijzigingen.map { it.datum to it.blok }.toSet()
        w.wijzigingen.forEach { z ->
            kaart[z.datum to z.blok] = z.naar
            val ochtend = z.datum.plusDays(1) to Blok.OCHTEND
            if (z.blok == Blok.AVOND && ochtend !in expliciet) kaart.remove(ochtend)
        }
    }

    val eersteIngang: LocalDate? get() = schemas.firstOrNull()?.ingang

    /** Valt dit blok onder een afspraak 'in overleg'? */
    fun inOverleg(d: LocalDate, blok: Blok): Boolean =
        (d to blok) in overleg || (blok == Blok.OCHTEND && (d.minusDays(1) to Blok.AVOND) in overleg)

    fun schemaVoor(d: LocalDate): SchemaVersie? = schemas.lastOrNull { !it.ingang.isAfter(d) }

    /** Alleen het vaste schema. */
    fun schema(d: LocalDate, blok: Blok): Ouder? {
        if (blok == Blok.OCHTEND) return schema(d.minusDays(1), Blok.AVOND)
        val s = schemaVoor(d) ?: return null
        val dag = s.dagen[cyclusIndex(d)]
        return if (blok == Blok.MIDDAG) dag.middag else dag.avond
    }

    /** De regel (verjaardag/feestdag) die dit blok raakt, ook als die niet wordt toegepast. */
    fun regelHit(d: LocalDate, blok: Blok): RegelHit? =
        if (blok == Blok.OCHTEND) regelHits[d.minusDays(1) to Blok.AVOND] else regelHits[d to blok]

    /** De afspraak: vast schema + verdeelregels + afspraken in overleg (zonder wissels op verzoek). */
    fun basis(d: LocalDate, blok: Blok): Ouder? {
        overleg[d to blok]?.let { return it }
        if (blok == Blok.OCHTEND) return basis(d.minusDays(1), Blok.AVOND)
        val h = regelHits[d to blok]
        if (h != null && h.toegepast) return h.ouder
        return schema(d, blok)
    }

    /** De afspraak inclusief afspraken 'in overleg' (voor het saldo: alleen verzoeken tellen). */
    fun afspraak(d: LocalDate, blok: Blok): Ouder? = basis(d, blok)

    /** Werkelijk, inclusief akkoord gegeven wissels. */
    fun actueel(d: LocalDate, blok: Blok): Ouder? {
        akkoord[d to blok]?.let { return it }
        if (blok == Blok.OCHTEND) return actueel(d.minusDays(1), Blok.AVOND)
        return basis(d, blok)
    }

    /** Openstaand voorstel voor dit blok (nog niet akkoord). */
    fun voorgesteld(d: LocalDate, blok: Blok): Ouder? =
        voorstel[d to blok] ?: if (blok == Blok.OCHTEND) voorstel[d.minusDays(1) to Blok.AVOND] else null

    /** Een door mij aangevraagde wissel voor dit blok is afgewezen. */
    fun afgewezen(d: LocalDate, blok: Blok): Boolean =
        (d to blok) in afgewezenEigen || (blok == Blok.OCHTEND && (d.minusDays(1) to Blok.AVOND) in afgewezenEigen)

    fun gewijzigd(d: LocalDate, blok: Blok): Boolean {
        val a = actueel(d, blok)
        return a != null && a != basis(d, blok)
    }

    fun regelsOp(d: LocalDate): List<RegelHit> =
        Blok.entries.mapNotNull { regelHit(d, it) }.filter { it.toegepast }.distinctBy { it.sleutel }

    fun tel(van: LocalDate, tot: LocalDate): Map<Blok, BlokTelling> {
        val res = Blok.entries.associateWith { BlokTelling() }
        if (tot.isBefore(van)) return res
        var d = van
        while (!d.isAfter(tot)) {
            for (b in Blok.entries) {
                val t = res.getValue(b)
                val a = actueel(d, b)
                when (a) {
                    Ouder.IK -> t.ik++
                    Ouder.EX -> t.ex++
                    null -> t.onbekend++
                }
                val s = afspraak(d, b)
                if (a != null && s != null) {
                    if (s == Ouder.IK) t.schemaIk++ else t.schemaEx++
                    if (a == Ouder.IK) t.werkelijkIkVergelijk++
                }
            }
            d = d.plusDays(1)
        }
        return res
    }

    companion object {
        /** Index in het schema: 0..6 = even week, 7..13 = oneven week (ISO-weeknummer). */
        fun cyclusIndex(d: LocalDate): Int = (if (isEvenWeek(d)) 0 else 7) + (d.dayOfWeek.value - 1)
    }
}
