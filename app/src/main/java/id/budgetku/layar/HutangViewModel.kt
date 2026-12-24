package id.budgetku.layar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.ArahHutang
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.HutangBaru
import id.budgetku.inti.Cicilan
import id.budgetku.inti.Rupiah
import id.budgetku.inti.tolakJika
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Tiga tahun cicilan bulanan. */
private const val MAKS_CICILAN = 36

data class IsiHutang(
    /** null berarti hutang baru. */
    val id: Long? = null,
    val arah: ArahHutang = ArahHutang.HUTANG,
    val pihak: String = "",
    val pokok: Long? = null,
    /** null berarti hutang lama, jadi saldo dompet tidak berubah. */
    val dompetId: Long?,
    val dicicil: Boolean = false,
    val kali: Int? = null,
    val tempoPertama: LocalDate,
    val catatan: String = "",
) {
    private val kaliSebenarnya get() = if (dicicil) kali else 1

    /** Kalimat ringkas jadwalnya. null berarti isiannya belum lengkap. */
    val pratinjau: String?
        get() {
            val kali = kaliSebenarnya?.takeIf { it in 2..MAKS_CICILAN } ?: return null
            val jumlah = Cicilan.bagi(pokok?.takeIf { it >= kali } ?: return null, kali)
            val akhir = if (jumlah.last() == jumlah.first()) "" else ", terakhir ${Rupiah.tulis(jumlah.last())}"
            return "$kali kali ${Rupiah.tulis(jumlah.first())}$akhir. Selesai ${tanggalPendek(Cicilan.tempo(tempoPertama, kali).last())}."
        }

    fun jadiHutang(): HutangBaru {
        tolakJika(dicicil && kali !in 2..MAKS_CICILAN) { "Isi berapa kali cicilannya, 2 sampai $MAKS_CICILAN." }
        return HutangBaru(arah, pihak, pokok ?: 0, dompetId, tempoPertama, kaliSebenarnya!!, catatan)
    }
}

/** Formulir hutang baru dan ubah hutang. Daftar, bayar, dan hapus ada di UtamaViewModel. */
class HutangViewModel(
    private val db: BudgetkuDatabase,
    private val buku: BukuKas,
    private val utama: UtamaViewModel,
) : ViewModel() {
    var isi by mutableStateOf<IsiHutang?>(null)
        private set

    val tombol = TombolSimpan(viewModelScope)

    fun mulaiBaru(arah: ArahHutang) {
        viewModelScope.launch {
            buka(IsiHutang(arah = arah, dompetId = utama.dompetTerakhir(), tempoPertama = LocalDate.now().plusMonths(1)))
        }
    }

    /** Hutang yang sudah dibayar tidak bisa diubah, jadi alasannya langsung muncul sebelum formulirnya dibuka. */
    fun mulaiUbah(id: Long) {
        viewModelScope.launch {
            val h = db.hutangDao().ambil(id) ?: return@launch
            if (h.dibayar > 0) return@launch utama.kabari(Kabar("Sudah ada pembayaran. Hapus dulu pembayarannya."))
            val jadwal = db.hutangDao().jadwal(id)
            buka(
                IsiHutang(
                    id = id, arah = h.hutang.arah, pihak = h.hutang.pihak, pokok = h.hutang.pokok,
                    dompetId = db.transaksiDao().milikHutang(id).singleOrNull()?.dompetId,
                    dicicil = jadwal.size > 1, kali = jadwal.size.takeIf { it > 1 },
                    tempoPertama = LocalDate.parse(jadwal.first().jatuhTempo), catatan = h.hutang.catatan,
                )
            )
        }
    }

    private fun buka(baru: IsiHutang) {
        tombol.siapkan()
        isi = baru
        utama.buka(Tempat.FormHutang)
    }

    fun ubah(ubah: (IsiHutang) -> IsiHutang) {
        if (tombol.keadaan.value.terkunci) return
        isi = isi?.let(ubah)
        tombol.isianBerubah()
    }

    /** @param berhasil dipakai untuk meminta izin notifikasi, karena saat itulah pengingatnya mulai berguna. */
    fun simpan(berhasil: () -> Unit) {
        val kini = isi ?: return
        tombol.tekan(
            simpan = {
                val hutang = kini.jadiHutang()
                if (kini.id == null) buku.catatHutang(hutang) else buku.ubahHutang(kini.id, hutang)
                utama.denganPeringatan(Kabar("Hutang tersimpan."), hutang.dompetId)
            },
            berhasil = { kabar ->
                utama.tutup(Tempat.FormHutang)
                utama.kabari(kabar)
                berhasil()
            },
        )
    }
}
