package id.budgetku.layar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.BukuKas
import id.budgetku.data.SetelanBudget
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Jatah
import id.budgetku.inti.tolakJika
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class IsiBudget(
    /** true berarti budget belum pernah disimpan. */
    val pertama: Boolean = true,
    val total: Long? = null,
    val tanggalGajian: Int? = null,
    val perKategori: Map<Long, Long> = emptyMap(),
    val pakaiJatahTetap: Boolean = false,
    val jatahTetap: Long? = null,
    val ambangPersen: Int? = 80,
)

class BudgetViewModel(private val buku: BukuKas, private val utama: UtamaViewModel) : ViewModel() {
    /** null berarti masih memuat. */
    var isi by mutableStateOf<IsiBudget?>(null)
        private set

    /** Jatah hari ini kalau isian sekarang disimpan. null berarti isiannya belum lengkap. */
    var pratinjau by mutableStateOf<Jatah?>(null)
        private set

    /** Terisi berarti menunggu persetujuan pengguna sebelum disimpan. */
    var peringatan by mutableStateOf<String?>(null)
        private set

    val tombol = TombolSimpan(viewModelScope)
    private var menghitung: Job? = null

    fun buka() {
        tombol.siapkan()
        isi = null
        pratinjau = null
        utama.buka(Tempat.Budget)
        viewModelScope.launch {
            val lama = buku.setelanBudget()
            isi = if (lama == null) IsiBudget() else IsiBudget(
                pertama = false,
                total = lama.total,
                tanggalGajian = lama.tanggalGajian,
                perKategori = lama.perKategori,
                pakaiJatahTetap = lama.jatahTetap > 0,
                jatahTetap = lama.jatahTetap.takeIf { it > 0 },
                ambangPersen = lama.ambangPersen,
            )
            hitungPratinjau()
        }
    }

    fun ubah(ubah: (IsiBudget) -> IsiBudget) {
        if (tombol.keadaan.value.terkunci) return
        isi = isi?.let(ubah)
        tombol.isianBerubah()
        hitungPratinjau()
    }

    private fun hitungPratinjau() {
        menghitung?.cancel()
        menghitung = viewModelScope.launch {
            pratinjau = try {
                isi?.let { buku.pratinjauJatah(periksa(it)) }
            } catch (_: InputDitolak) {
                null
            }
        }
    }

    private fun periksa(isi: IsiBudget): SetelanBudget {
        tolakJika(isi.total == null || isi.total == 0L) { "Isi budget sebulan dulu." }
        tolakJika(isi.tanggalGajian !in 1..31) { "Isi tanggal gajian, 1 sampai 31." }
        tolakJika(isi.pakaiJatahTetap && (isi.jatahTetap ?: 0) == 0L) { "Isi jatah per harinya." }
        tolakJika(isi.ambangPersen !in 1..100) { "Isi batas peringatan, 1 sampai 100 persen." }
        return SetelanBudget(
            total = isi.total!!,
            tanggalGajian = isi.tanggalGajian!!,
            ambangPersen = isi.ambangPersen!!,
            jatahTetap = if (isi.pakaiJatahTetap) isi.jatahTetap!! else 0,
            perKategori = isi.perKategori.filterValues { it > 0 },
        )
    }

    /** @param disetujui true setelah pengguna membaca peringatan soal tanggal gajian. */
    fun simpan(disetujui: Boolean = false) {
        val kini = isi ?: return
        peringatan = null
        tombol.tekan(
            simpan = {
                val setelan = periksa(kini)
                val tanya = if (disetujui) null else buku.peringatanGajian(setelan.tanggalGajian)
                if (tanya == null) buku.simpanBudget(setelan)
                tanya
            },
            berhasil = { tanya ->
                if (tanya != null) {
                    tombol.siapkan()
                    peringatan = tanya
                } else {
                    utama.tutup(Tempat.Budget)
                    viewModelScope.launch { utama.kabari(Kabar(utama.denganPeringatan("Budget tersimpan."))) }
                }
            },
        )
    }

    fun batalSimpan() {
        peringatan = null
    }
}
