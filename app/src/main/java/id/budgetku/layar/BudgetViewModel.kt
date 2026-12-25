package id.budgetku.layar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.BukuKas
import id.budgetku.data.RataRata
import id.budgetku.data.SetelanBudget
import id.budgetku.inti.GayaRencana
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Jatah
import id.budgetku.inti.Rencana
import id.budgetku.inti.UsulanRencana
import id.budgetku.inti.tolakJika
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class IsiBudget(
    /** true berarti budget belum pernah disimpan. */
    val pertama: Boolean = true,
    /** true berarti budgetnya dihitung dari [rencana], bukan dari [total]. */
    val otomatis: Boolean = true,
    val rencana: Rencana = Rencana(pemasukan = 0),
    val total: Long? = null,
    val tanggalGajian: Int? = null,
    val perKategori: Map<Long, Long> = emptyMap(),
    val pakaiJatahTetap: Boolean = false,
    val jatahTetap: Long? = null,
    val ambangPersen: Int? = 80,
    /** Gaya yang mengusulkan isian ini. null berarti diisi dari awal oleh pengguna. */
    val gaya: GayaRencana? = null,
)

class BudgetViewModel(private val buku: BukuKas, private val utama: UtamaViewModel) : ViewModel() {
    /** null berarti masih memuat. */
    var isi by mutableStateOf<IsiBudget?>(null)
        private set

    /** Jatah hari ini kalau isian sekarang disimpan. null berarti isiannya belum lengkap. */
    var pratinjau by mutableStateOf<Jatah?>(null)
        private set

    /** Kebiasaan 3 bulan terakhir, bahan untuk [isiOtomatis]. */
    var rataRata by mutableStateOf<RataRata?>(null)
        private set

    /** Setoran semua hutang sebulan, supaya persen tabungan tidak diatur di bawahnya. */
    var setoranHutang by mutableStateOf(0L)
        private set

    /** Terisi berarti menunggu persetujuan pengguna sebelum disimpan. */
    var peringatan by mutableStateOf<String?>(null)
        private set

    val tombol = TombolSimpan(viewModelScope)
    private var menghitung: Job? = null

    /** @param usulan mengisi formulirnya. Budgetnya baru berubah setelah disimpan, jadi masih bisa disesuaikan dulu. */
    fun buka(usulan: UsulanRencana? = null) {
        tombol.siapkan()
        isi = null
        pratinjau = null
        utama.buka(Tempat.Budget)
        viewModelScope.launch {
            val bahan = buku.bahanRencana()
            val rata = bahan.rata
            rataRata = rata
            setoranHutang = bahan.hutang.sumOf { it.setoran }
            val lama = bahan.setelan
            val awal = if (lama == null) IsiBudget(rencana = Rencana(rata.pemasukan)) else IsiBudget(
                pertama = false,
                otomatis = lama.rencana != null,
                rencana = lama.rencana ?: Rencana(rata.pemasukan),
                total = lama.total,
                tanggalGajian = lama.tanggalGajian,
                perKategori = lama.perKategori,
                pakaiJatahTetap = lama.jatahTetap > 0,
                jatahTetap = lama.jatahTetap.takeIf { it > 0 },
                ambangPersen = lama.ambangPersen,
                gaya = lama.gaya,
            )
            isi = if (usulan == null) awal
            else awal.copy(otomatis = true, rencana = usulan.rencana, perKategori = usulan.perKategori, gaya = usulan.gaya)
            hitungPratinjau()
        }
    }

    fun ubah(ubah: (IsiBudget) -> IsiBudget) {
        if (tombol.keadaan.value.terkunci) return
        isi = isi?.let(ubah)
        tombol.isianBerubah()
        hitungPratinjau()
    }

    /** Hanya mengisi formulir. Budgetnya baru berubah setelah disimpan. */
    fun isiOtomatis() {
        val biasa = rataRata?.kategori ?: return
        try {
            isi?.rencana?.periksa()
            ubah { it.copy(perKategori = it.perKategori + it.rencana.usulan(biasa)) }
        } catch (galat: InputDitolak) {
            tombol.tolak(galat.message!!)
        }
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
        if (isi.otomatis) isi.rencana.periksa()
        val total = if (isi.otomatis) isi.rencana.belanja else isi.total ?: 0
        tolakJika(total == 0L) { "Isi budget sebulan dulu." }
        tolakJika(isi.tanggalGajian !in 1..31) { "Isi tanggal gajian, 1 sampai 31." }
        tolakJika(isi.pakaiJatahTetap && (isi.jatahTetap ?: 0) == 0L) { "Isi jatah per harinya." }
        tolakJika(isi.ambangPersen !in 1..100) { "Isi batas peringatan, 1 sampai 100 persen." }
        return SetelanBudget(
            total = total,
            rencana = isi.rencana.takeIf { isi.otomatis },
            gaya = isi.gaya.takeIf { isi.otomatis },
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
                    viewModelScope.launch { utama.kabari(utama.denganPeringatan(Kabar("Budget tersimpan."))) }
                }
            },
        )
    }

    fun batalSimpan() {
        peringatan = null
    }
}
