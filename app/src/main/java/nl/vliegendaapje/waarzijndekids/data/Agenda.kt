package nl.vliegendaapje.waarzijndekids.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

data class Agenda(val id: Long, val naam: String, val account: String, val kleur: Int)
data class Afspraak(val titel: String, val begin: Long, val eind: Long, val heleDag: Boolean, val kleur: Int)

/** Leest (alleen-lezen) de Google-agenda's die op de telefoon staan. */
object AgendaLezer {
    fun heeftToestemming(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun agendas(ctx: Context): List<Agenda> {
        if (!heeftToestemming(ctx)) return emptyList()
        val res = ArrayList<Agenda>()
        runCatching {
            ctx.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.CALENDAR_COLOR
                ),
                "${CalendarContract.Calendars.ACCOUNT_TYPE} = ?",
                arrayOf("com.google"),
                CalendarContract.Calendars.ACCOUNT_NAME
            )?.use { c ->
                while (c.moveToNext()) {
                    res += Agenda(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getInt(3))
                }
            }
        }
        return res
    }

    /** Afspraken per dag. Lege [ids] = alle Google-agenda's. */
    fun afspraken(ctx: Context, van: LocalDate, tot: LocalDate, ids: Set<Long>): Map<LocalDate, List<Afspraak>> {
        if (!heeftToestemming(ctx)) return emptyMap()
        val toegestaan = if (ids.isEmpty()) agendas(ctx).map { it.id }.toSet() else ids
        if (toegestaan.isEmpty()) return emptyMap()
        val zone = ZoneId.systemDefault()
        val start = van.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val eind = tot.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, start)
            ContentUris.appendId(it, eind)
        }.build()
        val res = HashMap<LocalDate, MutableList<Afspraak>>()
        runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.CALENDAR_ID,
                    CalendarContract.Instances.DISPLAY_COLOR
                ),
                null, null,
                CalendarContract.Instances.BEGIN
            )?.use { c ->
                while (c.moveToNext()) {
                    if (c.getLong(4) !in toegestaan) continue
                    val a = Afspraak(c.getString(0) ?: "(geen titel)", c.getLong(1), c.getLong(2), c.getInt(3) == 1, c.getInt(5))
                    val z = if (a.heleDag) ZoneOffset.UTC else zone
                    val eersteDag = Instant.ofEpochMilli(a.begin).atZone(z).toLocalDate()
                    // eind is exclusief; trek 1 ms af zodat een afspraak tot 00:00 niet op de volgende dag valt
                    var laatsteDag = Instant.ofEpochMilli(maxOf(a.begin, a.eind - 1)).atZone(z).toLocalDate()
                    if (laatsteDag.isBefore(eersteDag)) laatsteDag = eersteDag
                    var d = maxOf(eersteDag, van)
                    while (!d.isAfter(minOf(laatsteDag, tot))) {
                        res.getOrPut(d) { mutableListOf() }.add(a)
                        d = d.plusDays(1)
                    }
                }
            }
        }
        return res.mapValues { (_, l) -> l.sortedWith(compareBy({ !it.heleDag }, { it.begin })) }
    }
}
