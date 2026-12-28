package id.budgetku.layar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.Arus
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.Laporan
import id.budgetku.data.Pantauan
import id.budgetku.data.Pembanding
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Periode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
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
    /** Rentang ini dan beberapa sebelumnya, yang terbaru paling akhir. Kosong kalau tanggalnya dipilih sendiri. */
    val arus: List<Arus> = emptyList(),
    /** Hanya terisi untuk semua dompet, karena budget tidak dibagi per dompet. */
    val jatahRata: Long? = null,
    /** Jatah rata-rata untuk seluruh rentang, dihitung sendiri supaya tidak berkurang karena pembulatan. */
    val jatahTotal: Long? = null,
    /** Minggu atau bulan sebelumnya. null juga kalau catatannya belum penuh. */
    val lalu: Pembanding? = null,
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

    /** Untuk tab Hutang dan Analisis. */
    val pantauan: StateFlow<Pantauan?> = db.invalidationTracker.createFlow(*TABEL_HITUNGAN).conflate()
        .map { buku.pantauan() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun hitung(p: PilihanLaporan): HasilLaporan {
        val (awal, akhir) = rentang(p, p.hari)
        return try {
            val laporan = buku.laporan(awal, akhir, p.dompetId)
            val batas = if (p.rentang == Rentang.BULAN && p.dompetId == null) buku.batasKategori(p.hari) else emptyMap()
            val hari = Periode(awal, akhir).sisaHari(awal)
            val deret = mutableListOf(Periode(awal, akhir))
            if (p.rentang != Rentang.TANGGAL) {
                repeat(if (p.rentang == Rentang.HARI) 6 else 5) { deret.add(0, rentang(p, deret.first().awal.minusDays(1))) }
            }
            HasilLaporan(
                p, awal, akhir, laporan, batas.filterValues { it > 0 },
                arus = if (deret.size > 1) buku.arus(deret, p.dompetId) else emptyList(),
                jatahRata = if (p.dompetId == null) buku.jatahRata(akhir)?.takeIf { it > 0 } else null,
                jatahTotal = if (p.dompetId == null) buku.jatahRata(akhir, hari)?.takeIf { it > 0 } else null,
                // Sehari dibanding kemarin terlalu naik turun untuk disimpulkan.
                lalu = if (p.rentang == Rentang.MINGGU || p.rentang == Rentang.BULAN) {
                    buku.pembanding(Periode(awal, akhir), deret[deret.size - 2], p.dompetId)
                } else null,
            )
        } catch (galat: InputDitolak) {
            HasilLaporan(p, awal, akhir, null, pesan = galat.message)
        }
    }

    private suspend fun rentang(p: PilihanLaporan, hari: LocalDate): Periode = when (p.rentang) {
        Rentang.HARI -> Periode(hari, hari)
        Rentang.MINGGU -> hari.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { Periode(it, it.plusDays(6)) }
        Rentang.BULAN -> buku.periode(hari)
        Rentang.TANGGAL -> Periode(p.awal, p.akhir)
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
