package id.budgetku.layar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.Laporan
import id.budgetku.inti.InputDitolak
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

enum class Rentang(val teks: String) { HARI("Hari"), MINGGU("Minggu"), BULAN("Bulan"), TANGGAL("Tanggal") }

data class PilihanLaporan(
    val rentang: Rentang = Rentang.BULAN,
    /** Laporan memuat hari ini. Digeser mundur atau maju satu rentang. */
    val hari: LocalDate = LocalDate.now(),
    /** Hanya untuk [Rentang.TANGGAL]. */
    val awal: LocalDate = LocalDate.now().withDayOfMonth(1),
    val akhir: LocalDate = LocalDate.now(),
    /** null berarti semua dompet. */
    val dompetId: Long? = null,
)

data class HasilLaporan(
    val pilihan: PilihanLaporan,
    val awal: LocalDate,
    val akhir: LocalDate,
    /** null berarti rentangnya ditolak, alasannya ada di [pesan]. */
    val laporan: Laporan?,
    /** Batas budget per kategori. Hanya terisi di laporan bulanan untuk semua dompet. */
    val batas: Map<Long, Long> = emptyMap(),
    val pesan: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class LaporanViewModel(db: BudgetkuDatabase, private val buku: BukuKas) : ViewModel() {
    private val _pilihan = MutableStateFlow(PilihanLaporan())
    val pilihan: StateFlow<PilihanLaporan> = _pilihan.asStateFlow()

    /** null berarti masih memuat pertama kali. */
    val hasil: StateFlow<HasilLaporan?> = combine(
        _pilihan, db.invalidationTracker.createFlow("transaksi", "kategori", "dompet", "budget", "pengaturan"),
    ) { pilihan, _ -> pilihan }
        .mapLatest(::hitung)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun hitung(p: PilihanLaporan): HasilLaporan {
        val (awal, akhir) = when (p.rentang) {
            Rentang.HARI -> p.hari to p.hari
            Rentang.MINGGU -> p.hari.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
            Rentang.BULAN -> buku.periode(p.hari).let { it.awal to it.akhir }
            Rentang.TANGGAL -> p.awal to p.akhir
        }
        return try {
            val laporan = buku.laporan(awal, akhir, p.dompetId)
            val batas = if (p.rentang == Rentang.BULAN && p.dompetId == null) buku.batasKategori(p.hari) else emptyMap()
            HasilLaporan(p, awal, akhir, laporan, batas.filterValues { it > 0 })
        } catch (galat: InputDitolak) {
            HasilLaporan(p, awal, akhir, null, pesan = galat.message)
        }
    }

    /** Selalu kembali ke hari ini saat ganti rentang, supaya tidak tersesat di periode lama. */
    fun pilihRentang(rentang: Rentang) = ubah { it.copy(rentang = rentang, hari = LocalDate.now()) }

    fun pilihDompet(id: Long?) = ubah { it.copy(dompetId = id) }

    fun pilihAwal(tanggal: LocalDate) = ubah { it.copy(awal = tanggal) }

    fun pilihAkhir(tanggal: LocalDate) = ubah { it.copy(akhir = tanggal) }

    fun mundur() = hasil.value?.let { h -> ubah { it.copy(hari = h.awal.minusDays(1)) } }

    fun maju() = hasil.value?.let { h -> ubah { it.copy(hari = h.akhir.plusDays(1)) } }

    private fun ubah(ubah: (PilihanLaporan) -> PilihanLaporan) {
        _pilihan.value = ubah(_pilihan.value)
    }
}
