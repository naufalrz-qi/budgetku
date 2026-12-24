package id.budgetku.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import id.budgetku.inti.InputDitolak
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Berkas foto nota di ruang privat aplikasi. Daftar pemakaiannya ada di tabel nota. */
class PenyimpanNota(private val context: Context) {
    private val folder get() = File(context.filesDir, "nota").apply { mkdirs() }

    fun berkas(nama: String) = File(folder, nama)

    /**
     * Menyimpan salinan kecil dari [sumber]. Foto digambar ulang, jadi lokasi dan data lain
     * yang menempel di foto aslinya tidak ikut tersimpan.
     */
    suspend fun simpan(sumber: Uri): Foto = withContext(Dispatchers.IO) {
        try {
            val isi = kecilkan(baca(sumber))
            val nama = "${UUID.randomUUID()}.jpg"
            berkas(nama).writeBytes(isi)
            Foto(nama, isi.size.toLong())
        } catch (_: IOException) {
            throw InputDitolak(GAGAL)
        } catch (_: SecurityException) {
            throw InputDitolak(GAGAL)
        }
    }

    /**
     * Membuang berkas yang tidak ada di [dipakai]. Yang umurnya di bawah satu jam dilewati,
     * karena bisa jadi fotonya baru diambil dan transaksinya belum disimpan.
     */
    fun bersihkan(dipakai: Set<String>) {
        val batas = System.currentTimeMillis() - 3_600_000
        folder.listFiles().orEmpty().filter { it.name !in dipakai && it.lastModified() < batas }.forEach(File::delete)
    }

    private fun baca(sumber: Uri): Bitmap {
        // ImageDecoder memutar foto sesuai posisi HP saat memotret. Di Android 8 harus diputar sendiri.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, sumber)) { pembaca, info, _ ->
                pembaca.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val skala = SISI_MAKS.toFloat() / max(info.size.width, info.size.height)
                if (skala < 1) {
                    pembaca.setTargetSize(
                        (info.size.width * skala).roundToInt().coerceAtLeast(1),
                        (info.size.height * skala).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        }
        fun aliran() = context.contentResolver.openInputStream(sumber) ?: throw IOException("Foto tidak bisa dibuka")
        val ukuran = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        aliran().use { BitmapFactory.decodeStream(it, null, ukuran) }
        val pilihan = BitmapFactory.Options().apply {
            inSampleSize = Integer.highestOneBit((max(ukuran.outWidth, ukuran.outHeight) / SISI_MAKS).coerceAtLeast(1))
        }
        val gambar = aliran().use { BitmapFactory.decodeStream(it, null, pilihan) } ?: throw IOException("Bukan foto")
        val derajat = when (aliran().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return gambar
        }
        return Bitmap.createBitmap(gambar, 0, 0, gambar.width, gambar.height, Matrix().apply { postRotate(derajat) }, true)
    }

    /** Mutunya diturunkan dulu, baru ukurannya, karena angka di nota lebih cepat kabur kalau fotonya mengecil. */
    private fun kecilkan(asli: Bitmap): ByteArray {
        var gambar = asli
        while (true) {
            for (mutu in 80 downTo 50 step 10) {
                val hasil = ByteArrayOutputStream().also { gambar.compress(Bitmap.CompressFormat.JPEG, mutu, it) }
                if (hasil.size() in 1..UKURAN_MAKS) return hasil.toByteArray()
            }
            if (max(gambar.width, gambar.height) < 100) throw IOException("Foto tidak bisa dikecilkan")
            gambar = gambar.scale((gambar.width * 4 / 5).coerceAtLeast(1), (gambar.height * 4 / 5).coerceAtLeast(1))
        }
    }

    private companion object {
        const val SISI_MAKS = 1600
        const val UKURAN_MAKS = 300 * 1024
        const val GAGAL = "Foto gagal disimpan. Transaksinya tetap bisa dicatat."
    }
}
