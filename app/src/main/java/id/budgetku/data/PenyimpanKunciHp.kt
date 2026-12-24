package id.budgetku.data

import android.content.Context
import id.budgetku.inti.DataKunci
import id.budgetku.inti.GagalMenyimpan
import id.budgetku.inti.PenyimpanKunci

/**
 * Menyimpan hash PIN di ruang privat aplikasi, terpisah dari database.
 * Karena terpisah, data PIN tidak ikut masuk ke file backup.
 */
class PenyimpanKunciHp(context: Context) : PenyimpanKunci {
    private val berkas = context.getSharedPreferences("kunci", Context.MODE_PRIVATE)

    override fun baca(): DataKunci? {
        val hashPin = berkas.getString("hash_pin", null) ?: return null
        val hashKode = berkas.getString("hash_kode", null) ?: return null
        return DataKunci(
            hashPin = hashPin,
            hashKode = hashKode,
            jumlahGagal = berkas.getInt("jumlah_gagal", 0),
            gagalTerakhir = berkas.getLong("gagal_terakhir", 0),
        )
    }

    override fun simpan(data: DataKunci) {
        // commit() menunggu sampai benar-benar tertulis. Kalau memakai apply(), hitungan gagal
        // bisa hilang saat aplikasi ditutup paksa tepat setelah salah PIN.
        val tersimpan = berkas.edit()
            .putString("hash_pin", data.hashPin)
            .putString("hash_kode", data.hashKode)
            .putInt("jumlah_gagal", data.jumlahGagal)
            .putLong("gagal_terakhir", data.gagalTerakhir)
            .commit()
        if (!tersimpan) throw GagalMenyimpan("Data PIN gagal disimpan. Periksa sisa penyimpanan HP.")
    }
}
