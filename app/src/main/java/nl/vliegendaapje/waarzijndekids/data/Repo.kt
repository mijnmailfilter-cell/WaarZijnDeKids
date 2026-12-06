package nl.vliegendaapje.waarzijndekids.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File

/** Alle gegevens staan lokaal in de app (data.json + map bewijs/). */
object Repo {
    private var bestand: File? = null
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
    }

    /** Elke wijziging komt automatisch in het logboek. */
    @Synchronized
    fun wijzig(actie: String, details: String, f: (AppData) -> AppData) {
        val nieuw = f(_data.value)
        _data.value = nieuw.copy(log = nieuw.log + LogItem(System.currentTimeMillis(), actie, details))
        bewaar()
    }

    @Synchronized
    fun vervangAlles(nieuw: AppData, details: String) {
        _data.value = nieuw.copy(log = nieuw.log + LogItem(System.currentTimeMillis(), "Backup teruggezet", details))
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

data class Inst(
    val mijnNaam: String = "Ik",
    val exNaam: String = "Ex",
    val email: String = "",
    val backupMap: String? = null,
    val backupWachtwoord: String = "",
    val slot: Boolean = true,
    val agendaAan: Boolean = false,
    val agendaIds: Set<Long> = emptySet(),
    val laatsteBackup: Long = 0,
    val laatsteBackupOk: Boolean = true,
    val laatsteBackupMelding: String = ""
) {
    fun naam(o: Ouder): String = if (o == Ouder.IK) mijnNaam else exNaam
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
            mijnNaam = sp.getString("mijnNaam", "Ik") ?: "Ik",
            exNaam = sp.getString("exNaam", "Ex") ?: "Ex",
            email = sp.getString("email", "") ?: "",
            backupMap = sp.getString("backupMap", null),
            backupWachtwoord = sp.getString("backupWachtwoord", "") ?: "",
            slot = sp.getBoolean("slot", true),
            agendaAan = sp.getBoolean("agendaAan", false),
            agendaIds = sp.getStringSet("agendaIds", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet(),
            laatsteBackup = sp.getLong("laatsteBackup", 0),
            laatsteBackupOk = sp.getBoolean("laatsteBackupOk", true),
            laatsteBackupMelding = sp.getString("laatsteBackupMelding", "") ?: ""
        )
    }

    @Synchronized
    fun wijzig(f: (Inst) -> Inst) {
        val n = f(_s.value)
        _s.value = n
        sp.edit()
            .putString("mijnNaam", n.mijnNaam)
            .putString("exNaam", n.exNaam)
            .putString("email", n.email)
            .putString("backupMap", n.backupMap)
            .putString("backupWachtwoord", n.backupWachtwoord)
            .putBoolean("slot", n.slot)
            .putBoolean("agendaAan", n.agendaAan)
            .putStringSet("agendaIds", n.agendaIds.map { it.toString() }.toSet())
            .putLong("laatsteBackup", n.laatsteBackup)
            .putBoolean("laatsteBackupOk", n.laatsteBackupOk)
            .putString("laatsteBackupMelding", n.laatsteBackupMelding)
            .apply()
    }
}
