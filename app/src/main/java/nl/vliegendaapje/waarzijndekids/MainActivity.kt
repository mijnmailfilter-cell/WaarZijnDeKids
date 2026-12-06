package nl.vliegendaapje.waarzijndekids

import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import nl.vliegendaapje.waarzijndekids.data.Backup
import nl.vliegendaapje.waarzijndekids.data.BackupWorker
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.Repo
import nl.vliegendaapje.waarzijndekids.ui.AppRoot
import nl.vliegendaapje.waarzijndekids.ui.SlotScherm
import nl.vliegendaapje.waarzijndekids.ui.Thema

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Instellingen.init(this)
        Backup.maakKanaal(this)
        BackupWorker.ruimOudOp(this)
    }
}

class MainActivity : FragmentActivity() {
    private var vergrendeld by mutableStateOf(false)
    private var naarAchtergrond = 0L
    private val auth = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vergrendeld = Instellingen.huidig.slot && kanVergrendelen()
        setContent {
            Thema {
                if (vergrendeld) SlotScherm { ontgrendel() } else AppRoot()
            }
        }
        if (vergrendeld) window.decorView.post { ontgrendel() }
    }

    override fun onStop() {
        super.onStop()
        naarAchtergrond = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (naarAchtergrond > 0 && !vergrendeld && Instellingen.huidig.slot && kanVergrendelen() &&
            SystemClock.elapsedRealtime() - naarAchtergrond > 5 * 60_000
        ) {
            vergrendeld = true
            window.decorView.post { ontgrendel() }
        }
    }

    private fun kanVergrendelen(): Boolean =
        BiometricManager.from(this).canAuthenticate(auth) == BiometricManager.BIOMETRIC_SUCCESS

    private fun ontgrendel() {
        if (!kanVergrendelen()) {
            vergrendeld = false; return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    vergrendeld = false
                }
            })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("WaarZijnDeKids ontgrendelen")
                .setAllowedAuthenticators(auth)
                .build()
        )
    }
}
