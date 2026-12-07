package nl.vliegendaapje.waarzijndekids.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.roundToInt

val NL: Locale = Locale("nl", "NL")
val fmtDatum: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE dd-MM-yyyy", NL)
val fmtDatumKort: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", NL)
val fmtDatumLang: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", NL)
val fmtTijdstip: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm", NL)

fun tijdstip(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(fmtTijdstip)
fun weeknr(d: LocalDate): Int = d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
fun pct(x: Double): String = "${x.roundToInt()}%"

fun beschrijfWijzigingen(w: Wissel, inst: Inst): String =
    w.wijzigingen.sortedWith(compareBy({ it.datum }, { it.blok })).joinToString("; ") {
        "${it.datum.format(fmtDatum)} ${it.blok.label.lowercase()} → ${inst.naam(it.naar)}"
    }

fun beschrijfWissel(w: Wissel, inst: Inst): String = buildString {
    append(beschrijfWijzigingen(w, inst))
    append(" | status: ${w.status.label} | via: ${w.manier.label} | ${inst.herkomst(w.gevraagdDoor)}")
    if (w.reden.isNotBlank()) append(" | reden: ${w.reden}")
    if (w.bewijs.isNotEmpty()) append(" | ${w.bewijs.size} screenshot(s)")
}

fun laadBitmap(f: File, maxZijde: Int): Bitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.absolutePath, o)
    var sample = 1
    while (o.outWidth / (sample * 2) >= maxZijde || o.outHeight / (sample * 2) >= maxZijde) sample *= 2
    BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

object Export {
    private fun deelMap(ctx: Context) = File(ctx.cacheDir, "deel").apply { mkdirs() }

    fun deel(ctx: Context, f: File, mime: String, onderwerp: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, onderwerp)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Delen of opslaan"))
    }

    private fun wisselsIn(data: AppData, van: LocalDate, tot: LocalDate) =
        data.wissels.filter { w -> w.wijzigingen.any { !it.datum.isBefore(van) && !it.datum.isAfter(tot) } }
            .sortedBy { it.eersteDatum }

    fun csv(ctx: Context, data: AppData, inst: Inst, van: LocalDate, tot: LocalDate): File {
        val p = Planner(data)
        fun cel(s: String) = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""
        val sb = StringBuilder("﻿")
        sb.append("Datum;Week;Ochtend;Middag;Avond & nacht;Gewisseld;Vakantie/bijzondere dag;Opmerking\n")
        var d = van
        while (!d.isAfter(tot)) {
            val blokken = Blok.entries.map { b -> p.actueel(d, b)?.let { inst.naam(it) } ?: "" }
            val gew = Blok.entries.filter { p.gewijzigd(d, it) }.joinToString(", ") { it.kort.lowercase() }
            val per = (data.periodes.filter { it.bevat(d) }.map { "${it.type.label}: ${it.naam}" } +
                p.regelsOp(d).map { "${it.regel.naam} (bij ${inst.naam(it.ouder)})" }).joinToString(", ")
            sb.append(listOf(d.toString(), weeknr(d).toString()).joinToString(";")).append(';')
            sb.append(blokken.joinToString(";") { cel(it) }).append(';')
            sb.append(cel(gew)).append(';').append(cel(per)).append(';').append(cel(data.notities[d] ?: "")).append('\n')
            d = d.plusDays(1)
        }
        sb.append("\nWissels\nAangemaakt;Status;Manier;Gevraagd door;Wijzigingen;Reden;Notitie;Screenshots\n")
        wisselsIn(data, van, tot).forEach { w ->
            sb.append(listOf(
                tijdstip(w.aangemaakt), w.status.label, w.manier.label, w.gevraagdDoor?.let { inst.naam(it) } ?: "In overleg",
                beschrijfWijzigingen(w, inst), w.reden, w.notitie, w.bewijs.size.toString()
            ).joinToString(";") { cel(it) }).append('\n')
        }
        val f = File(deelMap(ctx), "WaarZijnDeKids-${van}-tot-${tot}.csv")
        f.writeText(sb.toString(), Charsets.UTF_8)
        return f
    }

    fun pdf(ctx: Context, data: AppData, inst: Inst, van: LocalDate, tot: LocalDate): File {
        val p = Planner(data)
        val doc = PdfDocument()
        val s = PdfSchrijver(doc)
        val titel = Paint().apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val kop = Paint().apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val tekst = Paint().apply { textSize = 9.5f; isAntiAlias = true }
        val klein = Paint().apply { textSize = 8f; isAntiAlias = true; color = Color.DKGRAY }
        val vet = Paint().apply { textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }

        s.tekst("Overzicht zorgverdeling", titel)
        s.tekst("Periode: ${van.format(fmtDatum)} t/m ${tot.format(fmtDatum)}", tekst)
        s.tekst("Gemaakt op ${tijdstip(System.currentTimeMillis())} met WaarZijnDeKids", klein)
        s.ruimte(8f); s.y += 8f

        // Samenvatting
        val t = p.tel(van, tot)
        val totaal = t.values.reduce { a, b -> a.plus(b) }
        s.tekst("Verdeling", kop)
        Blok.entries.forEach { b ->
            val x = t.getValue(b)
            s.tekst("${b.label}: ${inst.mijnNaam} ${pct(x.pctIk())} (${x.ik}) · ${inst.exNaam} ${pct(x.pctEx())} (${x.ex})", tekst)
        }
        s.tekst("Totaal: ${inst.mijnNaam} ${pct(totaal.pctIk())} · ${inst.exNaam} ${pct(totaal.pctEx())}", vet)
        if (totaal.saldo != 0) {
            val wie = if (totaal.saldo > 0) inst.mijnNaam else inst.exNaam
            s.tekst("Door wissels had $wie de kinderen ${kotlin.math.abs(totaal.saldo)} blok(ken) vaker dan volgens schema.", tekst)
        }
        if (totaal.onbekend > 0) s.tekst("${totaal.onbekend} blok(ken) zonder schema zijn niet meegeteld.", klein)
        s.y += 10f

        // Dagtabel
        s.tekst("Per dag (* = gewisseld t.o.v. de afspraak)", kop)
        val kolX = floatArrayOf(40f, 118f, 142f, 202f, 262f, 322f)
        val kolB = floatArrayOf(78f, 24f, 60f, 60f, 60f, 233f)
        fun kopRij() {
            s.ruimte(16f)
            listOf("Datum", "Wk", "Ochtend", "Middag", "Avond", "Bijzonderheden").forEachIndexed { i, k ->
                s.canvas.drawText(k, kolX[i] + 2f, s.y + 10f, vet)
            }
            s.y += 15f
        }
        kopRij()
        fun licht(c: Int) = Color.rgb(
            (Color.red(c) + 255 * 1) / 2, (Color.green(c) + 255 * 1) / 2, (Color.blue(c) + 255 * 1) / 2
        )
        val kleurIk = licht(inst.kleurIk)
        val kleurEx = licht(inst.kleurEx)
        var d = van
        while (!d.isAfter(tot)) {
            val bijz = (data.periodes.filter { it.bevat(d) }.map { "${it.type.label}: ${it.naam}" } +
                p.regelsOp(d).map { "${it.regel.naam}${if (it.open) " (nog bevestigen)" else ""}" } +
                listOfNotNull(data.notities[d])).joinToString(" · ")
            val regels = if (bijz.isBlank()) listOf("") else wrap(bijz, klein, kolB[5] - 4f)
            val h = maxOf(14f, regels.size * 10f + 4f)
            if (s.ruimte(h)) kopRij()
            if (d.dayOfWeek.value == 1) {
                s.canvas.drawLine(40f, s.y, 555f, s.y, Paint().apply { color = Color.GRAY; strokeWidth = 0.8f })
            }
            s.canvas.drawText(d.format(fmtDatum), kolX[0] + 2f, s.y + 10f, tekst)
            s.canvas.drawText(weeknr(d).toString(), kolX[1] + 2f, s.y + 10f, tekst)
            Blok.entries.forEachIndexed { i, b ->
                val o = p.actueel(d, b)
                val rect = RectF(kolX[2 + i] + 1f, s.y + 1f, kolX[2 + i] + kolB[2 + i] - 1f, s.y + h - 1f)
                if (o != null) s.canvas.drawRect(rect, Paint().apply { color = if (o == Ouder.IK) kleurIk else kleurEx })
                val label = (o?.let { inst.naam(it) } ?: "-") + if (p.gewijzigd(d, b)) " *" else ""
                s.canvas.drawText(ellips(label, tekst, kolB[2 + i] - 4f), kolX[2 + i] + 3f, s.y + 10f, if (p.gewijzigd(d, b)) vet else tekst)
            }
            regels.forEachIndexed { i, r -> s.canvas.drawText(r, kolX[5] + 2f, s.y + 10f + i * 10f, klein) }
            s.y += h
            d = d.plusDays(1)
        }
        s.y += 12f

        // Wissels met bewijs
        val wissels = wisselsIn(data, van, tot)
        s.tekst("Wissels in deze periode (${wissels.size})", kop)
        if (wissels.isEmpty()) s.tekst("Geen wissels.", tekst)
        wissels.forEach { w ->
            s.ruimte(60f)
            s.y += 4f
            s.tekst("${w.status.label} · via ${w.manier.label} · ${inst.herkomst(w.gevraagdDoor)} · vastgelegd ${tijdstip(w.aangemaakt)}", vet)
            s.tekst(beschrijfWijzigingen(w, inst), tekst)
            if (w.reden.isNotBlank()) s.tekst("Reden: ${w.reden}", tekst)
            if (w.notitie.isNotBlank()) s.tekst("Notitie: ${w.notitie}", tekst)
            w.bewijs.forEach { naam ->
                val bmp = laadBitmap(File(Repo.bewijsDir, naam), 1000)
                if (bmp != null) {
                    val maxB = 260f; val maxH = 380f
                    val schaal = minOf(maxB / bmp.width, maxH / bmp.height)
                    val bw = bmp.width * schaal; val bh = bmp.height * schaal
                    s.ruimte(bh + 6f)
                    s.canvas.drawBitmap(bmp, null, RectF(40f, s.y + 3f, 40f + bw, s.y + 3f + bh), Paint(Paint.FILTER_BITMAP_FLAG))
                    s.y += bh + 8f
                    bmp.recycle()
                }
            }
            s.canvas.drawLine(40f, s.y + 2f, 555f, s.y + 2f, Paint().apply { color = Color.LTGRAY })
            s.y += 6f
        }

        s.klaar()
        val f = File(deelMap(ctx), "WaarZijnDeKids-${van}-tot-${tot}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    private fun ellips(s: String, paint: Paint, breedte: Float): String {
        if (paint.measureText(s) <= breedte) return s
        var t = s
        while (t.isNotEmpty() && paint.measureText("$t…") > breedte) t = t.dropLast(1)
        return "$t…"
    }

    fun wrap(s: String, paint: Paint, breedte: Float): List<String> {
        val res = ArrayList<String>()
        s.split("\n").forEach { alinea ->
            var regel = ""
            alinea.split(" ").forEach { woord ->
                val probeer = if (regel.isEmpty()) woord else "$regel $woord"
                if (paint.measureText(probeer) <= breedte || regel.isEmpty()) regel = probeer
                else { res += regel; regel = woord }
            }
            res += regel
        }
        return res
    }

    private class PdfSchrijver(val doc: PdfDocument) {
        val breedte = 595
        val hoogte = 842
        val marge = 40f
        var pagina: PdfDocument.Page? = null
        var nr = 0
        var y = 0f
        val canvas get() = pagina!!.canvas
        private val voet = Paint().apply { textSize = 8f; color = Color.GRAY; isAntiAlias = true }

        fun nieuwePagina() {
            pagina?.let { doc.finishPage(it) }
            nr++
            pagina = doc.startPage(PdfDocument.PageInfo.Builder(breedte, hoogte, nr).create())
            canvas.drawText("WaarZijnDeKids — pagina $nr", marge, hoogte - 20f, voet)
            y = marge
        }

        /** Zorgt voor ruimte; geeft true terug als er een nieuwe pagina is begonnen. */
        fun ruimte(h: Float): Boolean {
            if (pagina == null || y + h > hoogte - marge) {
                nieuwePagina(); return true
            }
            return false
        }

        fun tekst(s: String, paint: Paint) {
            for (r in Export.wrap(s, paint, breedte - 2 * marge)) {
                val lh = paint.textSize * 1.4f
                ruimte(lh)
                canvas.drawText(r, marge, y + paint.textSize, paint)
                y += lh
            }
        }

        fun klaar() {
            if (pagina == null) nieuwePagina()
            pagina?.let { doc.finishPage(it) }
            pagina = null
        }
    }
}
