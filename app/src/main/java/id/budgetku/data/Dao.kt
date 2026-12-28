package id.budgetku.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.MapColumn
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

// DAO = kumpulan query untuk satu tabel. Room memeriksa SQL ini saat build,
// jadi salah ketik nama kolom langsung ketahuan sebelum aplikasi jalan.
//
// Layar tidak memanggil fungsi tambah/ubah di sini langsung. Semua perubahan lewat BukuKas,
// supaya aturan PRD dan catatan aktivitas tidak pernah terlewat.

data class SaldoDompet(
    val id: Long,
    val nama: String,
    val jenis: JenisDompet,
    val saldo: Long,
)

/**
 * Saldo tidak pernah disimpan, selalu dihitung: saldo awal + masuk - keluar.
 * Dompet arsip ikut muncul lagi kalau saldonya tidak nol, supaya total uang selalu benar.
 */
private const val SALDO = """
    SELECT id, nama, jenis, saldo FROM (
        SELECT d.id, d.nama, d.jenis, d.diarsipkan,
            d.saldo_awal
            + COALESCE((
                SELECT SUM(CASE
                    WHEN t.jenis IN ('MASUK', 'HUTANG_MASUK', 'PENYESUAIAN_TAMBAH') THEN t.nominal
                    ELSE -t.nominal
                END)
                FROM transaksi t
                WHERE t.dompet_id = d.id AND t.dihapus_utc IS NULL
            ), 0)
            + COALESCE((
                SELECT SUM(t.nominal)
                FROM transaksi t
                WHERE t.dompet_tujuan_id = d.id AND t.jenis = 'MUTASI' AND t.dihapus_utc IS NULL
            ), 0) AS saldo
        FROM dompet d
    )
"""

@Dao
interface DompetDao {
    @Insert
    suspend fun tambah(dompet: Dompet): Long

    @Update
    suspend fun ubah(dompet: Dompet)

    @Delete
    suspend fun hapus(dompet: Dompet)

    @Query("SELECT * FROM dompet WHERE id = :id")
    suspend fun ambil(id: Long): Dompet?

    @Query("SELECT COUNT(*) FROM dompet WHERE nama = :nama COLLATE NOCASE AND id != :kecualiId")
    suspend fun jumlahBernama(nama: String, kecualiId: Long): Int

    /** Termasuk transaksi yang sudah dihapus, karena masih bisa dipulihkan. */
    @Query("SELECT COUNT(*) FROM transaksi WHERE dompet_id = :id OR dompet_tujuan_id = :id")
    suspend fun jumlahTransaksi(id: Long): Int

    /** Flow membuat tampilan otomatis berubah saat ada transaksi baru. */
    @Query("$SALDO WHERE diarsipkan = 0 OR saldo != 0 ORDER BY id")
    fun pantauSaldo(): Flow<List<SaldoDompet>>

    @Query("SELECT COALESCE(SUM(saldo), 0) FROM ($SALDO)")
    suspend fun totalUang(): Long

    @Query("$SALDO WHERE id = :id")
    suspend fun saldo(id: Long): SaldoDompet?

    /** Termasuk yang diarsipkan, untuk pilihan dompet, nama di transaksi lama, dan daftar arsip. */
    @Query("SELECT * FROM dompet ORDER BY id")
    fun pantauSemua(): Flow<List<Dompet>>
}

@Dao
interface KategoriDao {
    @Insert
    suspend fun tambahSemua(kategori: List<Kategori>)

    @Insert
    suspend fun tambah(kategori: Kategori): Long

    @Update
    suspend fun ubah(kategori: Kategori)

    @Query("SELECT COUNT(*) FROM kategori")
    suspend fun jumlah(): Int

    @Query("SELECT * FROM kategori WHERE id = :id")
    suspend fun ambil(id: Long): Kategori?

    @Query("SELECT id FROM kategori WHERE nama = :nama AND arah = :arah")
    suspend fun cariId(nama: String, arah: ArahKategori): Long?

    @Query("SELECT * FROM kategori ORDER BY id")
    suspend fun semua(): List<Kategori>

    @Query("SELECT * FROM kategori WHERE diarsipkan = 0 ORDER BY id")
    fun pantauAktif(): Flow<List<Kategori>>

    /** Termasuk yang diarsipkan, karena transaksi lama tetap menampilkan namanya. */
    @Query("SELECT * FROM kategori ORDER BY id")
    fun pantauSemua(): Flow<List<Kategori>>
}

/** Satu baris di daftar transaksi, sudah lengkap dengan nama-namanya. */
data class BarisTransaksi(
    @Embedded val transaksi: Transaksi,
    @ColumnInfo(name = "nama_dompet") val namaDompet: String,
    @ColumnInfo(name = "nama_tujuan") val namaTujuan: String?,
    @ColumnInfo(name = "nama_kategori") val namaKategori: String?,
    val pihak: String?,
)

data class TotalJenis(val jenis: JenisTransaksi, val total: Long)
data class TotalKategori(val id: Long, val nama: String, val sifat: SifatKategori?, val total: Long, val kali: Int)
data class TotalHari(val tanggal: String, val total: Long)
data class TotalDompet(val id: Long, val nama: String, val masuk: Long, val keluar: Long)

@Dao
interface TransaksiDao {
    @Insert
    suspend fun tambah(transaksi: Transaksi): Long

    @Update
    suspend fun ubah(transaksi: Transaksi)

    @Query("SELECT * FROM transaksi WHERE id = :id")
    suspend fun ambil(id: Long): Transaksi?

    @Query("SELECT * FROM transaksi WHERE induk_id = :id AND dihapus_utc IS NULL")
    suspend fun biayaAdmin(id: Long): Transaksi?

    /** Selama belum ada pembayaran, satu-satunya transaksi milik hutang adalah uang awalnya. */
    @Query("SELECT * FROM transaksi WHERE hutang_id = :hutangId AND dihapus_utc IS NULL")
    suspend fun milikHutang(hutangId: Long): List<Transaksi>

    /** Uang awal dan semua pembayaran satu hutang, terbaru di atas. */
    @Query("SELECT * FROM transaksi WHERE hutang_id = :hutangId AND dihapus_utc IS NULL ORDER BY tanggal_lokal DESC, id DESC")
    fun pantauMilikHutang(hutangId: Long): Flow<List<Transaksi>>

    @Delete
    suspend fun buang(transaksi: Transaksi)

    /** Biaya admin ikut terhapus bersama mutasinya. */
    @Query("UPDATE transaksi SET dihapus_utc = :kini WHERE (id = :id OR induk_id = :id) AND dihapus_utc IS NULL")
    suspend fun tandaiDihapus(id: Long, kini: Long)

    /** Hanya memulihkan yang terhapus di saat yang sama, jadi biaya admin yang dibuang lebih dulu tidak ikut kembali. */
    @Query("UPDATE transaksi SET dihapus_utc = NULL WHERE (id = :id OR induk_id = :id) AND dihapus_utc = :dihapusUtc")
    suspend fun pulihkan(id: Long, dihapusUtc: Long)

    /** Hanya yang terhapus bersama hutangnya. Pembayaran yang dibuang lebih dulu tidak ikut kembali. */
    @Query("UPDATE transaksi SET dihapus_utc = NULL WHERE hutang_id = :hutangId AND jenis = :jenis AND dihapus_utc = :dihapusUtc")
    suspend fun pulihkanUangAwal(hutangId: Long, jenis: JenisTransaksi, dihapusUtc: Long)

    @Query("DELETE FROM transaksi WHERE dihapus_utc < :batasUtc")
    suspend fun buangPermanen(batasUtc: Long): Int

    /**
     * @param cari kosong berarti semua. Mencocokkan kategori, catatan, dompet, nama orang, dan nominal.
     * @param awal bawaannya, bersama [akhir], memuat semua tanggal.
     */
    @Query(
        """
        SELECT t.*, d.nama AS nama_dompet, tujuan.nama AS nama_tujuan, k.nama AS nama_kategori, h.pihak AS pihak
        FROM transaksi t
        JOIN dompet d ON d.id = t.dompet_id
        LEFT JOIN dompet tujuan ON tujuan.id = t.dompet_tujuan_id
        LEFT JOIN kategori k ON k.id = t.kategori_id
        LEFT JOIN hutang h ON h.id = t.hutang_id
        WHERE t.dihapus_utc IS NULL
            AND t.jenis IN (:jenis)
            AND (:dompetId IS NULL OR t.dompet_id = :dompetId OR t.dompet_tujuan_id = :dompetId)
            AND (:kategoriId IS NULL OR t.kategori_id = :kategoriId)
            AND t.tanggal_lokal BETWEEN :awal AND :akhir
            AND (:cari = ''
                OR instr(lower(d.nama || ' ' || COALESCE(tujuan.nama, '') || ' ' || COALESCE(k.nama, '') || ' '
                    || COALESCE(h.pihak, '') || ' ' || t.catatan), lower(:cari)) > 0
                OR instr(CAST(t.nominal AS TEXT), replace(:cari, '.', '')) > 0)
        ORDER BY t.tanggal_lokal DESC, t.id DESC
        LIMIT :batas
        """
    )
    fun pantau(
        cari: String = "",
        jenis: List<JenisTransaksi> = JenisTransaksi.entries,
        dompetId: Long? = null,
        batas: Int = 200,
        kategoriId: Long? = null,
        awal: String = "0000-01-01",
        akhir: String = "9999-12-31",
    ): Flow<List<BarisTransaksi>>

    /** Transaksi milik hutang yang ikut terhapus tidak muncul di sini, karena dipulihkan lewat hutangnya. */
    @Query(
        """
        SELECT * FROM transaksi
        WHERE dihapus_utc IS NOT NULL AND induk_id IS NULL
            AND (hutang_id IS NULL OR hutang_id IN (SELECT id FROM hutang WHERE dihapus_utc IS NULL))
        ORDER BY dihapus_utc DESC
        """
    )
    fun pantauDihapus(): Flow<List<Transaksi>>

    /** Pemakaian kategori harian. Kategori tetap punya budget sendiri, jadi tidak dihitung di sini. */
    @Query(
        """
        SELECT COALESCE(SUM(t.nominal), 0) FROM transaksi t JOIN kategori k ON k.id = t.kategori_id
        WHERE t.jenis = 'KELUAR' AND k.sifat = 'HARIAN' AND t.dihapus_utc IS NULL
            AND t.tanggal_lokal BETWEEN :awal AND :akhir
        """
    )
    suspend fun keluarHarian(awal: String, akhir: String): Long

    @Query(
        """
        SELECT jenis, SUM(nominal) AS total FROM transaksi
        WHERE dihapus_utc IS NULL AND tanggal_lokal BETWEEN :awal AND :akhir
            AND (:dompetId IS NULL OR dompet_id = :dompetId OR dompet_tujuan_id = :dompetId)
        GROUP BY jenis
        """
    )
    suspend fun totalPerJenis(awal: String, akhir: String, dompetId: Long? = null): List<TotalJenis>

    @Query(
        """
        SELECT COALESCE(SUM(nominal), 0) FROM transaksi
        WHERE jenis = 'KELUAR' AND tak_terduga = 1 AND dihapus_utc IS NULL AND tanggal_lokal BETWEEN :awal AND :akhir
        """
    )
    suspend fun totalTakTerduga(awal: String, akhir: String): Long

    /** Biaya admin dan bunga yang dicatat otomatis tidak dihitung, karena bukan pengguna yang memilihnya. */
    @Query(
        """
        SELECT kategori_id, COUNT(*) AS kali FROM transaksi
        WHERE kategori_id IS NOT NULL AND induk_id IS NULL AND dihapus_utc IS NULL GROUP BY kategori_id
        """
    )
    suspend fun seringDipakai(): Map<@MapColumn("kategori_id") Long, @MapColumn("kali") Int>

    @Query(
        """
        SELECT k.id, k.nama, k.sifat, SUM(t.nominal) AS total, COUNT(*) AS kali
        FROM transaksi t JOIN kategori k ON k.id = t.kategori_id
        WHERE t.jenis = :jenis AND t.dihapus_utc IS NULL AND t.tanggal_lokal BETWEEN :awal AND :akhir
            AND (:dompetId IS NULL OR t.dompet_id = :dompetId)
        GROUP BY k.id ORDER BY total DESC, k.id
        """
    )
    suspend fun totalPerKategori(jenis: JenisTransaksi, awal: String, akhir: String, dompetId: Long? = null): List<TotalKategori>

    /** Hanya kategori harian. Hari tanpa pengeluaran tidak muncul di hasil. */
    @Query(
        """
        SELECT t.tanggal_lokal AS tanggal, SUM(t.nominal) AS total
        FROM transaksi t JOIN kategori k ON k.id = t.kategori_id
        WHERE t.jenis = 'KELUAR' AND k.sifat = 'HARIAN' AND t.dihapus_utc IS NULL
            AND t.tanggal_lokal BETWEEN :awal AND :akhir AND (:dompetId IS NULL OR t.dompet_id = :dompetId)
        GROUP BY t.tanggal_lokal ORDER BY t.tanggal_lokal
        """
    )
    suspend fun totalPerHari(awal: String, akhir: String, dompetId: Long? = null): List<TotalHari>

    @Query(
        """
        SELECT d.id, d.nama,
            SUM(CASE WHEN t.jenis = 'MASUK' THEN t.nominal ELSE 0 END) AS masuk,
            SUM(CASE WHEN t.jenis = 'KELUAR' THEN t.nominal ELSE 0 END) AS keluar
        FROM transaksi t JOIN dompet d ON d.id = t.dompet_id
        WHERE t.dihapus_utc IS NULL AND t.jenis IN ('MASUK', 'KELUAR') AND t.tanggal_lokal BETWEEN :awal AND :akhir
        GROUP BY d.id ORDER BY d.id
        """
    )
    suspend fun totalPerDompet(awal: String, akhir: String): List<TotalDompet>
}

@Dao
interface BudgetDao {
    @Insert
    suspend fun tambahSemua(budget: List<Budget>)

    @Query("DELETE FROM budget WHERE berlaku_mulai >= :mulai")
    suspend fun hapusSejak(mulai: String)

    /** Budget terbaru yang sudah berlaku di awal periode itu, satu baris per kategori dan jenis periode. */
    @Query(
        """
        SELECT * FROM budget b
        WHERE b.berlaku_mulai = (
            SELECT MAX(x.berlaku_mulai) FROM budget x
            WHERE x.kategori_id IS b.kategori_id AND x.periode = b.periode AND x.berlaku_mulai <= :awalPeriode
        )
        """
    )
    suspend fun berlaku(awalPeriode: String): List<Budget>
}

@Dao
interface AlertDao {
    /** Hasilnya -1 kalau alert yang sama sudah pernah muncul di periode itu. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun tandai(alert: AlertTerkirim): Long
}

data class HutangRingkas(@Embedded val hutang: Hutang, val dibayar: Long) {
    val sisa get() = hutang.pokok - dibayar
}

private const val HUTANG_RINGKAS = """
    SELECT h.*, COALESCE((
        SELECT SUM(t.nominal) FROM transaksi t
        WHERE t.hutang_id = h.id AND t.dihapus_utc IS NULL
            AND t.jenis = CASE h.arah WHEN 'HUTANG' THEN 'HUTANG_KELUAR' ELSE 'HUTANG_MASUK' END
    ), 0) AS dibayar
    FROM hutang h
    WHERE h.dihapus_utc IS NULL
"""

@Dao
interface HutangDao {
    @Insert
    suspend fun tambah(hutang: Hutang): Long

    @Insert
    suspend fun tambahJadwal(jadwal: List<JadwalHutang>)

    @Update
    suspend fun ubah(hutang: Hutang)

    @Query("DELETE FROM jadwal_hutang WHERE hutang_id = :hutangId")
    suspend fun buangJadwal(hutangId: Long)

    @Query("$HUTANG_RINGKAS ORDER BY h.id")
    fun pantau(): Flow<List<HutangRingkas>>

    @Query("$HUTANG_RINGKAS ORDER BY h.id")
    suspend fun semua(): List<HutangRingkas>

    /** null kalau hutangnya sudah dihapus. */
    @Query("$HUTANG_RINGKAS AND h.id = :id")
    suspend fun ambil(id: Long): HutangRingkas?

    @Query("SELECT * FROM hutang WHERE id = :id AND dihapus_utc IS NOT NULL")
    suspend fun ambilDihapus(id: Long): Hutang?

    @Query("SELECT * FROM hutang WHERE dihapus_utc IS NOT NULL ORDER BY dihapus_utc DESC")
    fun pantauDihapus(): Flow<List<Hutang>>

    /** Jalankan setelah TransaksiDao.buangPermanen, karena transaksi masih menunjuk ke hutangnya. */
    @Query("DELETE FROM hutang WHERE dihapus_utc < :batasUtc")
    suspend fun buangPermanen(batasUtc: Long)

    @Query("SELECT * FROM jadwal_hutang WHERE hutang_id = :hutangId ORDER BY urutan")
    suspend fun jadwal(hutangId: Long): List<JadwalHutang>

    @Query("SELECT * FROM jadwal_hutang WHERE hutang_id = :hutangId ORDER BY urutan")
    fun pantauJadwal(hutangId: Long): Flow<List<JadwalHutang>>
}

@Dao
interface NotaDao {
    @Insert
    suspend fun tambah(nota: List<Nota>)

    @Delete
    suspend fun hapus(nota: List<Nota>)

    @Query("SELECT * FROM nota WHERE transaksi_id = :transaksiId ORDER BY id")
    suspend fun milik(transaksiId: Long): List<Nota>

    /** Termasuk milik transaksi yang dihapus, karena masih bisa dipulihkan. */
    @Query("SELECT nama_file FROM nota")
    suspend fun semuaNama(): List<String>
}

@Dao
interface LogDao {
    // Sengaja tidak ada fungsi ubah atau hapus: catatan aktivitas hanya bisa ditambah.
    @Insert
    suspend fun tambah(log: LogAktivitas)

    @Query("SELECT * FROM log_aktivitas ORDER BY id DESC LIMIT :batas")
    fun pantau(batas: Int = 200): Flow<List<LogAktivitas>>
}

@Dao
interface PengaturanDao {
    @Upsert
    suspend fun simpan(pengaturan: Pengaturan)

    @Query("SELECT nilai FROM pengaturan WHERE kunci = :kunci")
    suspend fun ambil(kunci: String): String?

    @Query("SELECT nilai FROM pengaturan WHERE kunci = :kunci")
    fun pantau(kunci: String): Flow<String?>
}
