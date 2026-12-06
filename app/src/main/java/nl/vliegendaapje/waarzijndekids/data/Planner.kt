package nl.vliegendaapje.waarzijndekids.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun maandagVan(d: LocalDate): LocalDate = d.with(DayOfWeek.MONDAY)

class BlokTelling {
    var ik = 0
    var ex = 0
    var onbekend = 0
    // alleen dagen waarop zowel schema als werkelijkheid bekend zijn (voor het saldo)
    var schemaIk = 0
    var schemaEx = 0
    var werkelijkIkVergelijk = 0

    val totaal get() = ik + ex
    fun pctIk(): Double = if (totaal == 0) 0.0 else ik * 100.0 / totaal
    fun pctEx(): Double = if (totaal == 0) 0.0 else ex * 100.0 / totaal
    /** Positief: de kinderen waren vaker bij mij dan volgens schema. */
    val saldo get() = werkelijkIkVergelijk - schemaIk

    fun plus(o: BlokTelling): BlokTelling = BlokTelling().also {
        it.ik = ik + o.ik; it.ex = ex + o.ex; it.onbekend = onbekend + o.onbekend
        it.schemaIk = schemaIk + o.schemaIk; it.schemaEx = schemaEx + o.schemaEx
        it.werkelijkIkVergelijk = werkelijkIkVergelijk + o.werkelijkIkVergelijk
    }
}

/** Rekent uit wie wanneer verantwoordelijk is: vast schema + akkoord gegeven wissels. */
class Planner(data: AppData) {
    private val schemas = data.schemas.sortedBy { it.ingang }
    private val akkoord = HashMap<Pair<LocalDate, Blok>, Ouder>()
    private val voorstel = HashMap<Pair<LocalDate, Blok>, Ouder>()

    init {
        data.wissels.sortedBy { it.aangemaakt }.forEach { w ->
            val doel = when (w.status) {
                Status.AKKOORD -> akkoord
                Status.VOORGESTELD -> voorstel
                else -> null
            }
            if (doel != null) w.wijzigingen.forEach { doel[it.datum to it.blok] = it.naar }
        }
    }

    val eersteIngang: LocalDate? get() = schemas.firstOrNull()?.ingang

    fun schemaVoor(d: LocalDate): SchemaVersie? = schemas.lastOrNull { !it.ingang.isAfter(d) }

    /** Volgens het vaste schema (zonder wissels). */
    fun basis(d: LocalDate, blok: Blok): Ouder? {
        if (blok == Blok.OCHTEND) return basis(d.minusDays(1), Blok.AVOND)
        val s = schemaVoor(d) ?: return null
        val dag = s.dagen[cyclusIndex(s, d)]
        return if (blok == Blok.MIDDAG) dag.middag else dag.avond
    }

    /** Werkelijk, inclusief akkoord gegeven wissels. */
    fun actueel(d: LocalDate, blok: Blok): Ouder? {
        if (blok == Blok.OCHTEND) return actueel(d.minusDays(1), Blok.AVOND)
        return akkoord[d to blok] ?: basis(d, blok)
    }

    /** Openstaand voorstel voor dit blok (nog niet akkoord). */
    fun voorgesteld(d: LocalDate, blok: Blok): Ouder? =
        if (blok == Blok.OCHTEND) voorstel[d.minusDays(1) to Blok.AVOND] else voorstel[d to blok]

    fun gewijzigd(d: LocalDate, blok: Blok): Boolean {
        val a = actueel(d, blok)
        return a != null && a != basis(d, blok)
    }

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
                val s = basis(d, b)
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
        fun cyclusIndex(s: SchemaVersie, d: LocalDate): Int {
            val dagen = ChronoUnit.DAYS.between(maandagVan(s.ingang), d)
            val week = Math.floorMod(Math.floorDiv(dagen, 7L) + s.startWeek, 2L).toInt()
            return week * 7 + (d.dayOfWeek.value - 1)
        }
    }
}
