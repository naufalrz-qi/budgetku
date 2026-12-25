package id.budgetku.layar

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.Cadangan
import id.budgetku.inti.BerkasTerkunci
import id.budgetku.inti.InputDitolak
import java.io.FileNotFoundException
import java.time.LocalDate

data class IsiBackup(
    val memulihkan: Boolean = false,
    val password: String = "",
    val ulangi: String = "",
    val sumber: Uri? = null,
    val namaSumber: String = "",
    /** true berarti pengguna sedang ditanya sekali lagi sebelum data di HP diganti. */
    val yakin: Boolean = false,
)

/** Password backup hanya ada di memori selama halamannya terbuka, dan tidak pernah disimpan. */
class BackupViewModel(
    private val context: Application,
    private val cadangan: Cadangan,
    private val utama: UtamaViewModel,
) : ViewModel() {
    var isi by mutableStateOf(IsiBackup())
        private set

    val tombol = TombolSimpan(viewModelScope)

    fun buka(memulihkan: Boolean = false) {
        // Backup yang masih berjalan tidak boleh diulang dari awal hanya karena halamannya dibuka lagi.
        if (!tombol.keadaan.value.terkunci) {
            tombol.siapkan()
            isi = IsiBackup(memulihkan)
        }
        utama.buka(Tempat.Backup)
    }

    fun ubah(ubah: (IsiBackup) -> IsiBackup) {
        if (tombol.keadaan.value.terkunci) return
        isi = ubah(isi)
        tombol.isianBerubah()
    }

    /** Password diperiksa sebelum memilih lokasi, supaya tidak ada file kosong yang tertinggal. */
    fun mintaLokasi(buatFile: (nama: String, hasil: (Uri) -> Unit) -> Boolean) {
        val kini = isi
        val pesan = when {
            kini.password.length < BerkasTerkunci.PANJANG_PASSWORD -> "Password minimal ${BerkasTerkunci.PANJANG_PASSWORD} karakter."
            kini.password != kini.ulangi -> "Kedua password tidak sama."
            buatFile("arunika-budget-${LocalDate.now()}.budgetku", ::buat) -> return
            else -> "HP ini tidak punya aplikasi pemilih file."
        }
        tombol.tolak(pesan)
    }

    private fun buat(tujuan: Uri) {
        val password = isi.password
        tombol.tekan(
            simpan = {
                try {
                    // "wt" mengosongkan isi lama kalau pengguna memilih file yang sudah ada.
                    cadangan.buat(password) { context.contentResolver.openOutputStream(tujuan, "wt") ?: throw FileNotFoundException() }
                } catch (galat: InputDitolak) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, tujuan) }
                    throw galat
                }
            },
            berhasil = {
                selesai()
                utama.tutup(Tempat.Backup)
                utama.kabari(Kabar("Backup selesai. Simpan juga di luar HP ini."))
            },
        )
    }

    fun pilihSumber(bukaFile: (hasil: (Uri) -> Unit) -> Boolean) {
        val terbuka = bukaFile { uri -> ubah { it.copy(sumber = uri, namaSumber = namaFile(uri)) } }
        if (!terbuka) tombol.tolak("HP ini tidak punya aplikasi pemilih file.")
    }

    private fun namaFile(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "file yang dipilih"

    fun tanyaYakin() {
        when {
            isi.sumber == null -> tombol.tolak("Pilih file backup dulu.")
            isi.password.isEmpty() -> tombol.tolak("Isi password backup dulu.")
            else -> ubah { it.copy(yakin = true) }
        }
    }

    fun pulihkan() {
        val sumber = isi.sumber ?: return
        val password = isi.password
        ubah { it.copy(yakin = false) }
        tombol.tekan(
            simpan = {
                cadangan.pulihkan(password) { context.contentResolver.openInputStream(sumber) ?: throw FileNotFoundException() }
            },
            berhasil = {
                selesai()
                utama.mulaiLagi()
                utama.kabari(Kabar("Data sudah dipulihkan."))
            },
        )
    }

    private fun selesai() {
        isi = IsiBackup()
        tombol.siapkan()
    }
}
