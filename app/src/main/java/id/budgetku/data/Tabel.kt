package id.budgetku.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

// Satu class @Entity = satu tabel, seperti Model di Django.
// Enum disimpan sebagai teks namanya, jadi nama enum yang sudah dipakai JANGAN diganti.

enum class JenisDompet { TUNAI, BANK, DIGITAL }
enum class ArahKategori { MASUK, KELUAR }
enum class SifatKategori { HARIAN, TETAP }
enum class KelompokKategori { KEBUTUHAN, KEINGINAN, TABUNGAN }
enum class JenisTransaksi {
    MASUK, KELUAR, MUTASI, HUTANG_MASUK, HUTANG_KELUAR, PENYESUAIAN_TAMBAH, PENYESUAIAN_KURANG
}
enum class SumberTransaksi { MANUAL, NOTIFIKASI }
enum class PeriodeBudget { HARIAN, BULANAN }
enum class ArahHutang { HUTANG, PIUTANG }
enum class TingkatAlert { KUNING, MERAH }

@Entity(tableName = "dompet")
data class Dompet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nama: String,
    val jenis: JenisDompet,
    @ColumnInfo(name = "saldo_awal") val saldoAwal: Long,
    val diarsipkan: Boolean = false,
    @ColumnInfo(name = "dibuat_utc") val dibuatUtc: Long,
)

@Entity(
    tableName = "kategori",
    indices = [Index("nama", "arah", unique = true)],
)
data class Kategori(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // NOCASE: "Makan" dan "makan" dianggap nama yang sama.
    @ColumnInfo(collate = ColumnInfo.NOCASE) val nama: String,
    val arah: ArahKategori,
    /** Hanya untuk kategori keluar. */
    val sifat: SifatKategori? = null,
    /** Hanya untuk kategori keluar; dipakai auto plan di versi 1.1. */
    val kelompok: KelompokKategori? = null,
    val diarsipkan: Boolean = false,
)

@Entity(
    tableName = "hutang",
)
data class Hutang(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val arah: ArahHutang,
    val pihak: String,
    val pokok: Long,
    val catatan: String = "",
    @ColumnInfo(name = "dibuat_utc") val dibuatUtc: Long,
    /** Terisi berarti sudah dihapus, tetapi masih bisa dipulihkan. */
    @ColumnInfo(name = "dihapus_utc") val dihapusUtc: Long? = null,
)

@Entity(
    tableName = "jadwal_hutang",
    foreignKeys = [
        ForeignKey(Hutang::class, parentColumns = ["id"], childColumns = ["hutang_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("hutang_id", "urutan", unique = true), Index("jatuh_tempo")],
)
data class JadwalHutang(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "hutang_id") val hutangId: Long,
    val urutan: Int,
    /** Tanggal lokal, format 2027-01-25. */
    @ColumnInfo(name = "jatuh_tempo") val jatuhTempo: String,
    val nominal: Long,
)

@Entity(
    tableName = "transaksi",
    foreignKeys = [
        ForeignKey(Dompet::class, parentColumns = ["id"], childColumns = ["dompet_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(Dompet::class, parentColumns = ["id"], childColumns = ["dompet_tujuan_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(Kategori::class, parentColumns = ["id"], childColumns = ["kategori_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(Hutang::class, parentColumns = ["id"], childColumns = ["hutang_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(Transaksi::class, parentColumns = ["id"], childColumns = ["induk_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [
        Index("dompet_id"), Index("dompet_tujuan_id"), Index("kategori_id"),
        Index("hutang_id"), Index("induk_id"), Index("tanggal_lokal"),
    ],
)
data class Transaksi(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jenis: JenisTransaksi,
    /** Rupiah utuh, selalu lebih dari 0. Arah uang ditentukan [jenis]. */
    val nominal: Long,
    @ColumnInfo(name = "dompet_id") val dompetId: Long,
    /** Hanya untuk MUTASI. */
    @ColumnInfo(name = "dompet_tujuan_id") val dompetTujuanId: Long? = null,
    @ColumnInfo(name = "kategori_id") val kategoriId: Long? = null,
    @ColumnInfo(name = "hutang_id") val hutangId: Long? = null,
    /** Biaya admin menunjuk ke mutasinya. */
    @ColumnInfo(name = "induk_id") val indukId: Long? = null,
    @ColumnInfo(name = "waktu_utc") val waktuUtc: Long,
    /** Tanggal lokal saat mencatat, format 2027-01-25. Tidak berubah walau pindah zona waktu. */
    @ColumnInfo(name = "tanggal_lokal") val tanggalLokal: String,
    val catatan: String = "",
    @ColumnInfo(name = "tak_terduga") val takTerduga: Boolean = false,
    val sumber: SumberTransaksi = SumberTransaksi.MANUAL,
    /** Terisi berarti sudah dihapus, tetapi masih bisa dipulihkan. */
    @ColumnInfo(name = "dihapus_utc") val dihapusUtc: Long? = null,
)

@Entity(
    tableName = "nota",
    foreignKeys = [
        ForeignKey(Transaksi::class, parentColumns = ["id"], childColumns = ["transaksi_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("transaksi_id")],
)
data class Nota(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "transaksi_id") val transaksiId: Long,
    @ColumnInfo(name = "nama_file") val namaFile: String,
    val ukuran: Long,
)

@Entity(
    tableName = "budget",
    foreignKeys = [
        ForeignKey(Kategori::class, parentColumns = ["id"], childColumns = ["kategori_id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("kategori_id")],
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Kosong berarti budget total. */
    @ColumnInfo(name = "kategori_id") val kategoriId: Long? = null,
    val periode: PeriodeBudget,
    val nominal: Long,
    @ColumnInfo(name = "ambang_persen") val ambangPersen: Int = 80,
    @ColumnInfo(name = "berlaku_mulai") val berlakuMulai: String,
)

@Entity(
    tableName = "alert_terkirim",
    indices = [Index("sumber", "periode", "tingkat", unique = true)],
)
data class AlertTerkirim(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Contoh: "jatah_harian" atau "budget_kategori:5". */
    val sumber: String,
    val periode: String,
    val tingkat: TingkatAlert,
    @ColumnInfo(name = "dikirim_utc") val dikirimUtc: Long,
)

@Entity(tableName = "log_aktivitas")
data class LogAktivitas(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "waktu_utc") val waktuUtc: Long,
    val aksi: String,
    val tabel: String? = null,
    @ColumnInfo(name = "data_id") val dataId: Long? = null,
    val ringkasan: String = "",
)

/** Kunci yang dipakai di tabel pengaturan. Jangan diganti, karena sudah tersimpan di HP dan file backup. */
object KunciAtur {
    const val TANGGAL_GAJIAN = "tanggal_gajian"

    /** Pemasukan sebulan dan persen kebutuhan, keinginan, tabungan, misalnya "5000000,50,30,20". Kosong berarti budget diisi sendiri. */
    const val RENCANA = "rencana"

    /** Nama GayaRencana yang terakhir diterapkan. Kosong berarti belum pernah. */
    const val GAYA_RENCANA = "gaya_rencana"

    /** Tanggal lokal saat aplikasi pertama kali dibuka. Dipakai untuk memotong budget periode pertama. */
    const val MULAI_PAKAI = "mulai_pakai"

    /** Tanggal lokal backup terakhir yang berhasil. */
    const val BACKUP_TERAKHIR = "backup_terakhir"

    /** "1" berarti semua nominal disembunyikan. */
    const val SENSOR = "sensor"

    // Id kategori yang diisi otomatis. Disimpan sebagai id, karena namanya boleh diganti pengguna.
    const val KATEGORI_BIAYA_ADMIN = "kategori_biaya_admin"
    const val KATEGORI_BUNGA_DENDA = "kategori_bunga_denda"
}

@Entity(tableName = "pengaturan")
data class Pengaturan(
    @PrimaryKey val kunci: String,
    val nilai: String,
)
