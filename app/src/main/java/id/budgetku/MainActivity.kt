package id.budgetku

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import id.budgetku.layar.AplikasiBudgetku
import id.budgetku.layar.TemaBudgetku

/** Satu-satunya Activity. FragmentActivity dibutuhkan oleh dialog sidik jari. */
class MainActivity : FragmentActivity() {
    private val aplikasi get() = application as BudgetkuApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Memblokir tangkapan layar. Dimatikan di versi debug supaya kamu bisa mengirim screenshot error.
        if (!BuildConfig.DEBUG) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) bacaTujuan(intent)
        setContent {
            TemaBudgetku {
                AplikasiBudgetku(
                    aplikasi = aplikasi,
                    bisaSidikJari = bisaSidikJari(),
                    mintaSidikJari = ::mintaSidikJari,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        bacaTujuan(intent)
    }

    private fun bacaTujuan(intent: Intent) {
        intent.getLongExtra(Pengingat.HUTANG, 0).takeIf { it > 0 }?.let { aplikasi.hutangDibuka.value = it }
    }

    override fun onStart() {
        super.onStart()
        aplikasi.sesi.kembali(SystemClock.elapsedRealtime())
    }

    override fun onStop() {
        super.onStop()
        aplikasi.sesi.pergi(SystemClock.elapsedRealtime())
    }

    private fun bisaSidikJari(): Boolean =
        BiometricManager.from(this).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    private fun mintaSidikJari(berhasil: () -> Unit) {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    berhasil()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Buka Arunika Budget")
            .setNegativeButtonText("Pakai PIN")
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info)
    }
}
