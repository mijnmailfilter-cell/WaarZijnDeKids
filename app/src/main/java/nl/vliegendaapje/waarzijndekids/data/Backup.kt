package nl.vliegendaapje.waarzijndekids.data

import android.accounts.Account
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import net.lingala.zip4j.io.inputstream.ZipInputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import nl.vliegendaapje.waarzijndekids.R
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class InloggenNodig : Exception("Google Drive moet opnieuw gekoppeld worden (Instellingen)")
class NetwerkFout(msg: String) : IOException(msg)

data class DriveBestand(val id: String, val naam: String, val tijd: String, val grootte: Long)

/** Google Drive: verborgen app-map (appDataFolder). Alleen deze app kan daar bij. */
object Drive {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    fun verzoek(account: String?): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE)))
            .apply { if (!account.isNullOrBlank()) setAccount(Account(account, "com.google")) }
            .build()

    /** Haalt zonder scherm een toegangstoken op (achtergrond). */
    fun tokenStil(ctx: Context): String {
        val r = Tasks.await(
            Identity.getAuthorizationClient(ctx).authorize(verzoek(Instellingen.huidig.googleAccount)),
            60, TimeUnit.SECONDS
        )
        if (r.hasResolution()) throw InloggenNodig()
        return r.accessToken ?: throw InloggenNodig()
    }

    private fun verbinding(url: String, token: String, methode: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = methode
            connectTimeout = 30_000
            readTimeout = 120_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun controleer(c: HttpURLConnection): String {
        val code = try { c.responseCode } catch (e: IOException) { throw NetwerkFout("Geen verbinding met Google Drive") }
        if (code == 401) throw InloggenNodig()
        val tekst = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
        if (code !in 200..299) {
            if (code >= 500 || code == 429) throw NetwerkFout("Google Drive tijdelijk niet bereikbaar ($code)")
            throw IllegalStateException("Google Drive fout $code: ${tekst.take(200)}")
        }
        return tekst
    }

    fun upload(token: String, naam: String, f: File) {
        val grens = "wzdk${System.currentTimeMillis()}"
        val meta = JSONObject().put("name", naam).put("parents", org.json.JSONArray().put("appDataFolder")).toString()
        val c = verbinding("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart", token, "POST")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "multipart/related; boundary=$grens")
        try {
            c.outputStream.use { out ->
                out.write("--$grens\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$grens\r\nContent-Type: application/zip\r\n\r\n".toByteArray())
                f.inputStream().use { it.copyTo(out) }
                out.write("\r\n--$grens--\r\n".toByteArray())
            }
        } catch (e: IOException) {
            throw NetwerkFout("Uploaden mislukt: ${e.message}")
        }
        controleer(c)
    }

    fun lijst(token: String): List<DriveBestand> {
        val q = URLEncoder.encode("files(id,name,createdTime,size)", "UTF-8")
        val c = verbinding(
            "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&orderBy=createdTime%20desc&pageSize=200&fields=$q",
            token, "GET"
        )
        val arr = JSONObject(controleer(c)).optJSONArray("files") ?: return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            DriveBestand(o.getString("id"), o.optString("name"), o.optString("createdTime"), o.optString("size", "0").toLongOrNull() ?: 0)
        }
    }

    fun verwijder(token: String, id: String) {
        val c = verbinding("https://www.googleapis.com/drive/v3/files/$id", token, "DELETE")
        runCatching { controleer(c) }
    }

    fun download(token: String, id: String, doel: File) {
        val c = verbinding("https://www.googleapis.com/drive/v3/files/$id?alt=media", token, "GET")
        val code = c.responseCode
        if (code == 401) throw InloggenNodig()
        if (code !in 200..299) throw IllegalStateException("Downloaden mislukt ($code)")
        c.inputStream.use { inp -> doel.outputStream().use { inp.copyTo(it) } }
    }
}

object Backup {
    private const val PREFIX = "WaarZijnDeKids-backup-"
    private const val BEWAAR_AANTAL = 30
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

    private fun bestandsnaam() = PREFIX + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")) + ".zip"

    /** Backup naar Google Drive (altijd versleuteld). Bewaart de laatste 30. */
    fun naarDrive(ctx: Context): Result<String> = runCatching {
        val inst = Instellingen.huidig
        if (!inst.driveGekoppeld) throw IllegalStateException("Google Drive is nog niet gekoppeld")
        if (inst.backupWachtwoord.isEmpty()) throw IllegalStateException("Stel eerst een backupwachtwoord in")
        val token = Drive.tokenStil(ctx)
        val naam = bestandsnaam()
        val f = File(File(ctx.cacheDir, "deel").apply { mkdirs() }, naam)
        try {
            f.outputStream().use { maakZip(it, inst.backupWachtwoord) }
            Drive.upload(token, naam, f)
        } finally {
            f.delete()
        }
        runCatching {
            Drive.lijst(token).filter { it.naam.startsWith(PREFIX) }.drop(BEWAAR_AANTAL).forEach { Drive.verwijder(token, it.id) }
        }
        naam
    }

    fun voerUit(ctx: Context): Result<String> {
        val r = naarDrive(ctx)
        Instellingen.wijzig {
            it.copy(
                laatsteBackup = System.currentTimeMillis(),
                laatsteBackupOk = r.isSuccess,
                laatsteBackupMelding = r.fold({ n -> "Opgeslagen in Google Drive als $n" }, { e -> e.message ?: "Onbekende fout" })
            )
        }
        return r
    }

    /** Maakt een backupbestand in de cache en geeft een deel-intent naar de mail-app terug. */
    fun mailIntent(ctx: Context): Intent {
        val dir = File(ctx.cacheDir, "deel").apply { mkdirs() }
        dir.listFiles()?.filter { it.name.startsWith(PREFIX) }?.forEach { it.delete() }
        val f = File(dir, bestandsnaam())
        f.outputStream().use { maakZip(it, Instellingen.huidig.backupWachtwoord) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val email = Instellingen.huidig.email
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            if (email.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, "WaarZijnDeKids backup ${LocalDate.now()}")
            putExtra(Intent.EXTRA_TEXT, "Backup van WaarZijnDeKids.")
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

    fun meldMislukt(ctx: Context, reden: String) {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return
        val pi = runCatching {
            PendingIntent.getActivity(ctx, 1, mailIntent(ctx), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }.getOrNull()
        val n = NotificationCompat.Builder(ctx, KANAAL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Backup naar Google Drive mislukt")
            .setContentText("Tik om de backup naar jezelf te mailen.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Tik om de backup naar jezelf te mailen.\nReden: $reden"))
            .setAutoCancel(true)
            .apply { if (pi != null) setContentIntent(pi) }
            .build()
        try {
            nmc.notify(1, n)
        } catch (_: SecurityException) {
        }
    }

    /** SHA-1 van de ondertekeningssleutel, nodig voor de koppeling in Google Cloud Console. */
    @Suppress("DEPRECATION")
    fun sha1(ctx: Context): String = runCatching {
        val pm = ctx.packageManager
        val handtekening = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        } ?: return@runCatching "onbekend"
        MessageDigest.getInstance("SHA-1").digest(handtekening.toByteArray()).joinToString(":") { "%02X".format(it) }
    }.getOrDefault("onbekend")
}

class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Repo.init(applicationContext)
        Instellingen.init(applicationContext)
        val r = Backup.voerUit(applicationContext)
        if (r.isSuccess) return Result.success()
        val fout = r.exceptionOrNull()
        if (fout is NetwerkFout && runAttemptCount < 3) return Result.retry()
        Backup.meldMislukt(applicationContext, fout?.message ?: "Onbekende fout")
        return Result.success()
    }

    companion object {
        /** Backup een half uur na de laatste wijziging (een nieuwe wijziging zet de klok opnieuw). */
        fun planNaWijziging(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<BackupWorker>()
                .setInitialDelay(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("backup-na-wijziging", ExistingWorkPolicy.REPLACE, req)
        }

        fun ruimOudOp(ctx: Context) {
            WorkManager.getInstance(ctx).cancelUniqueWork("dagelijkse-backup")
        }
    }
}
