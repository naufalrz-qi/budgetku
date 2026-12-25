package id.budgetku.layar

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import java.util.UUID

/** Yang menunggu hasil dari aplikasi lain. Disimpan di ViewModel supaya tidak hilang saat HP diputar. */
class MenungguHasil : ViewModel() {
    private var hasil: ((Uri) -> Unit)? = null
    var fotoKamera: Uri? = null

    fun tunggu(hasil: (Uri) -> Unit) {
        this.hasil = hasil
    }

    fun terima(uri: Uri?) {
        if (uri != null) hasil?.invoke(uri)
        hasil = null
    }
}

/** Membuka aplikasi lain di HP. Semuanya bernilai false kalau HP ini tidak punya aplikasinya. */
class Pemilih(
    val potret: (hasil: (Uri) -> Unit) -> Boolean,
    val pilihFoto: (hasil: (Uri) -> Unit) -> Boolean,
    /** Nama berakhiran .txt membuat file teks biasa. */
    val buatFile: (nama: String, hasil: (Uri) -> Unit) -> Boolean,
    val bukaFile: (hasil: (Uri) -> Unit) -> Boolean,
    val mintaNotifikasi: () -> Unit,
)

/**
 * Dipasang di luar layar yang terkunci. Memotret nota bisa lebih dari 1 menit, jadi aplikasi sudah terkunci
 * lagi saat fotonya datang. Hasilnya tetap diterima, dan baru terlihat setelah PIN lolos.
 */
@Composable
fun ingatPemilih(): Pemilih {
    val context = LocalContext.current
    val menunggu = viewModel { MenungguHasil() }
    val kamera = rememberLauncherForActivityResult(TakePicture()) { menunggu.terima(if (it) menunggu.fotoKamera else null) }
    val galeri = rememberLauncherForActivityResult(PickVisualMedia(), menunggu::terima)
    val buat = rememberLauncherForActivityResult(CreateDocument("application/octet-stream"), menunggu::terima)
    val buatTeks = rememberLauncherForActivityResult(CreateDocument("text/plain"), menunggu::terima)
    val buka = rememberLauncherForActivityResult(OpenDocument(), menunggu::terima)
    val izin = rememberLauncherForActivityResult(RequestPermission()) {}

    fun coba(hasil: (Uri) -> Unit, jalankan: () -> Unit): Boolean = try {
        menunggu.tunggu(hasil)
        jalankan()
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
    return Pemilih(
        potret = { hasil ->
            val tujuan = berkasKamera(context)
            menunggu.fotoKamera = tujuan
            coba(hasil) { kamera.launch(tujuan) }
        },
        pilihFoto = { hasil -> coba(hasil) { galeri.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) } },
        buatFile = { nama, hasil -> coba(hasil) { (if (nama.endsWith(".txt")) buatTeks else buat).launch(nama) } },
        bukaFile = { hasil -> coba(hasil) { buka.launch(arrayOf("*/*")) } },
        mintaNotifikasi = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) izin.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
    )
}

/** Tempat sementara untuk hasil kamera. Dibersihkan saat aplikasi dibuka berikutnya. */
private fun berkasKamera(context: Context): Uri {
    val berkas = File(File(context.cacheDir, "sementara").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.berkas", berkas)
}
