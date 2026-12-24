package id.budgetku.inti

const val PANJANG_PIN = 6

data class DataKunci(
    val hashPin: String,
    val hashKode: String,
    val jumlahGagal: Int = 0,
    val gagalTerakhir: Long = 0,
)

/** Dilempar saat HP gagal menulis data kunci, misalnya karena penyimpanan penuh. */
class GagalMenyimpan(pesan: String) : Exception(pesan)

/** Tempat menyimpan data kunci. Dipisah supaya aturan di bawah bisa dites tanpa HP. */
interface PenyimpanKunci {
    fun baca(): DataKunci?
    fun simpan(data: DataKunci)
}

sealed interface HasilCoba {
    data object Benar : HasilCoba
    data class Salah(val sisaPercobaan: Int) : HasilCoba
    data class Tunggu(val milidetik: Long) : HasilCoba
}

/**
 * Aturan PIN: salah 5 kali harus menunggu 30 detik, lalu waktu tunggunya berlipat dua
 * setiap kali salah lagi, paling lama 1 jam.
 *
 * [jam] harus menghitung waktu sejak HP dinyalakan, bukan jam dinding. Jam dinding
 * bisa dimajukan lewat pengaturan HP untuk melewati waktu tunggu.
 */
class KunciAplikasi(
    private val penyimpan: PenyimpanKunci,
    private val jam: () -> Long,
) {
    fun sudahDipasang(): Boolean = penyimpan.baca() != null

    @Synchronized
    fun pasang(pin: String, kode: String) {
        require(pin.length == PANJANG_PIN && pin.all { it in '0'..'9' }) { "PIN harus $PANJANG_PIN angka." }
        require(KodePemulihan.rapikan(kode).length == KodePemulihan.PANJANG) { "Kode pemulihan tidak lengkap." }
        penyimpan.simpan(
            DataKunci(
                hashPin = HashRahasia.buat(pin),
                hashKode = HashRahasia.buat(KodePemulihan.rapikan(kode)),
            )
        )
    }

    fun cobaPin(pin: String): HasilCoba = coba(pin) { it.hashPin }

    fun cobaKode(kode: String): HasilCoba = coba(KodePemulihan.rapikan(kode)) { it.hashKode }

    /** Dipanggil setelah sidik jari berhasil, supaya hitungan gagal kembali ke nol. */
    @Synchronized
    fun catatBerhasil() {
        val data = penyimpan.baca() ?: return
        if (data.jumlahGagal > 0) penyimpan.simpan(data.copy(jumlahGagal = 0, gagalTerakhir = 0))
    }

    fun sisaTunggu(): Long = penyimpan.baca()?.let(::sisaTunggu) ?: 0

    @Synchronized
    private fun coba(rahasia: String, ambilHash: (DataKunci) -> String): HasilCoba {
        val data = penyimpan.baca() ?: error("PIN belum dibuat.")
        val sisa = sisaTunggu(data)
        if (sisa > 0) return HasilCoba.Tunggu(sisa)

        if (HashRahasia.cocok(rahasia, ambilHash(data))) {
            catatBerhasil()
            return HasilCoba.Benar
        }

        val gagal = data.jumlahGagal + 1
        penyimpan.simpan(data.copy(jumlahGagal = gagal, gagalTerakhir = jam()))
        val tunggu = lamaTunggu(gagal)
        return if (tunggu > 0) HasilCoba.Tunggu(tunggu) else HasilCoba.Salah(BATAS_GAGAL - gagal)
    }

    private fun sisaTunggu(data: DataKunci): Long {
        val kini = jam()
        // Kalau HP dinyalakan ulang, penghitung mulai lagi dari nol. Waktu tunggu ikut diulang.
        val berlalu = if (kini >= data.gagalTerakhir) kini - data.gagalTerakhir else kini
        return (lamaTunggu(data.jumlahGagal) - berlalu).coerceAtLeast(0)
    }

    companion object {
        const val BATAS_GAGAL = 5
        private const val TUNGGU_AWAL = 30_000L
        private const val TUNGGU_MAKS = 3_600_000L

        fun lamaTunggu(jumlahGagal: Int): Long {
            if (jumlahGagal < BATAS_GAGAL) return 0
            val kaliDua = (jumlahGagal - BATAS_GAGAL).coerceAtMost(10)
            return (TUNGGU_AWAL shl kaliDua).coerceAtMost(TUNGGU_MAKS)
        }
    }
}
