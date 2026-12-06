package nl.vliegendaapje.waarzijndekids.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import net.lingala.zip4j.io.inputstream.ZipInputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import nl.vliegendaapje.waarzijndekids.R
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit

object Backup {
    private const val PREFIX = "WaarZijnDeKids-backup-"
    private const val BEWAAR_AANTAL = 14
    const val KANAAL = "backup"

    /** Schrijft een zip met data.json en alle screenshots; met wachtwoord AES-256 versleuteld. */
    fun maakZip(out: OutputStream, wachtwoord: String) {
        val metWw = wachtwoord.isNotEmpty()
        val zos = if (metWw) ZipOutputStream(out, wachtwoord.toCharArray()) else ZipOutputStream(out)
        fun params(naam: String) = ZipParameters().apply {
            setFileNameInZip(naam)
            setCompressionMethod(CompressionMethod.DEFLATE)
            if (metWw) {
                setEncryptFiles(true)
                setEncryptionMethod(EncryptionMethod.AES)
                setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256)
            }
        }
        zos.use { z ->
            val inst = Instellingen.huidig
            val json = Json.naarJson(Repo.data.value).put(
                "instellingen",
                JSONObject().put("mijnNaam", inst.mijnNaam).put("exNaam", inst.exNaam).put("email", inst.email)
            )
            z.putNextEntry(params("data.json"))
            z.write(json.toString(2).toByteArray(Charsets.UTF_8))
            z.closeEntry()
            Repo.bewijsDir.listFiles()?.forEach { f ->
                z.putNextEntry(params("bewijs/" + f.name))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    /** Zet een backup terug. Gooit een fout bij verkeerd wachtwoord of ongeldig bestand. */
    fun herstel(input: InputStream, wachtwoord: String) {
        val zis = if (wachtwoord.isNotEmpty()) ZipInputStream(input, wachtwoord.toCharArray()) else ZipInputStream(input)
        var json: JSONObject? = null
        val bestanden = HashMap<String, ByteArray>()
        zis.use { z ->
            var e = z.nextEntry
            while (e != null) {
                val naam = e.fileName
                val bytes = z.readBytes()
                if (naam == "data.json") json = JSONObject(String(bytes, Charsets.UTF_8))
                else if (naam.startsWith("bewijs/") && !naam.contains("..")) bestanden[naam.removePrefix("bewijs/")] = bytes
                e = z.nextEntry
            }
        }
        val j = json ?: throw IllegalStateException("Geen data.json gevonden in deze backup")
        val nieuw = Json.vanJson(j)
        bestanden.forEach { (naam, bytes) -> if (naam.isNotBlank()) File(Repo.bewijsDir, naam).writeBytes(bytes) }
        j.optJSONObject("instellingen")?.let { s ->
            Instellingen.wijzig {
                it.copy(
                    mijnNaam = s.optString("mijnNaam", it.mijnNaam),
                    exNaam = s.optString("exNaam", it.exNaam),
                    email = s.optString("email", it.email)
                )
            }
        }
        Repo.vervangAlles(nieuw, "${nieuw.wissels.size} wissels, ${nieuw.schemas.size} schemaversies, ${bestanden.size} screenshots")
    }

    /** Optie A: backup naar de gekozen map. Bewaart de laatste 14. */
    fun naarMap(ctx: Context): Result<String> = runCatching {
        val inst = Instellingen.huidig
        val uriTekst = inst.backupMap ?: throw IllegalStateException("Geen backupmap gekozen")
        val map = DocumentFile.fromTreeUri(ctx, Uri.parse(uriTekst))
            ?: throw IllegalStateException("Backupmap niet gevonden")
        if (!map.canWrite()) throw IllegalStateException("Geen schrijftoegang tot de backupmap")
        val naam = "$PREFIX${LocalDate.now()}.zip"
        map.findFile(naam)?.delete()
        val doc = map.createFile("application/zip", naam) ?: throw IllegalStateException("Kon backupbestand niet aanmaken")
        val out = ctx.contentResolver.openOutputStream(doc.uri) ?: throw IllegalStateException("Kon backupbestand niet openen")
        out.use { maakZip(it, inst.backupWachtwoord) }
        map.listFiles()
            .filter { it.name?.startsWith(PREFIX) == true }
            .sortedByDescending { it.name }
            .drop(BEWAAR_AANTAL)
            .forEach { it.delete() }
        naam
    }

    /** Voert de backup uit en werkt de status bij. Bij mislukken: melding om te mailen (optie B). */
    fun voerUit(ctx: Context, meldBijFout: Boolean): Result<String> {
        val r = naarMap(ctx)
        Instellingen.wijzig {
            it.copy(
                laatsteBackup = System.currentTimeMillis(),
                laatsteBackupOk = r.isSuccess,
                laatsteBackupMelding = r.fold({ n -> "Opgeslagen als $n" }, { e -> e.message ?: "Onbekende fout" })
            )
        }
        if (r.isFailure && meldBijFout) meldMislukt(ctx, r.exceptionOrNull()?.message ?: "Onbekende fout")
        return r
    }

    /** Maakt een backupbestand in de cache en geeft een deel-intent naar de mail-app terug. */
    fun mailIntent(ctx: Context): Intent {
        val dir = File(ctx.cacheDir, "deel").apply { mkdirs() }
        val f = File(dir, "$PREFIX${LocalDate.now()}.zip")
        f.outputStream().use { maakZip(it, Instellingen.huidig.backupWachtwoord) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val email = Instellingen.huidig.email
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            if (email.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, "WaarZijnDeKids backup ${LocalDate.now()}")
            putExtra(Intent.EXTRA_TEXT, "Automatische backup van WaarZijnDeKids.")
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("backup", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Backup mailen").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun maakKanaal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(KANAAL, "Backup", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun meldMislukt(ctx: Context, reden: String) {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return
        val pi = runCatching {
            PendingIntent.getActivity(ctx, 1, mailIntent(ctx), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }.getOrNull()
        val n = NotificationCompat.Builder(ctx, KANAAL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Backup naar map mislukt")
            .setContentText("Tik om de backup naar jezelf te mailen. ($reden)")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Tik om de backup naar jezelf te mailen.\nReden: $reden"))
            .setAutoCancel(true)
            .apply { if (pi != null) setContentIntent(pi) }
            .build()
        try {
            nmc.notify(1, n)
        } catch (_: SecurityException) {
        }
    }
}

class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Repo.init(applicationContext)
        Instellingen.init(applicationContext)
        Backup.voerUit(applicationContext, meldBijFout = true)
        return Result.success()
    }

    companion object {
        fun plan(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("dagelijkse-backup", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
