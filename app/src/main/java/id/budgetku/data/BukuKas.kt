package id.budgetku.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import id.budgetku.inti.Cicilan
import id.budgetku.inti.GayaRencana
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Jatah
import id.budgetku.inti.Kebiasaan
import id.budgetku.inti.Kesiapan
import id.budgetku.inti.Periode
import id.budgetku.inti.Rencana
import id.budgetku.inti.Rupiah
import id.budgetku.inti.Tanggungan
import id.budgetku.inti.tingkatAlert
import id.budgetku.inti.tolakJika
import id.budgetku.inti.wajibLebihDariNol
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Isi formulir catat. [jenis] hanya boleh MASUK, KELUAR, atau MUTASI. */
data class Catatan(
    val jenis: JenisTransaksi,
    val nominal: Long,
    val dompetId: Long,
    val tanggal: LocalDate,
    val kategoriId: Long? = null,
    val dompetTujuanId: Long? = null,
    val biayaAdmin: Long = 0,
    val catatan: String = "",
    val takTerduga: Boolean = false,
    /** Foto nota yang berkasnya sudah ada di PenyimpanNota. */
    val foto: List<Foto> = emptyList(),
)

data class Foto(val nama: String, val ukuran: Long)

data class SetelanBudget(
    val total: Long,
    val tanggalGajian: Int,
    val ambangPersen: Int = 80,
    /** 0 berarti jatah dibagi rata ke sisa hari. */
    val jatahTetap: Long = 0,
    /** Id kategori ke nominal. Kategori yang tidak disebut berarti tanpa budget. */
    val perKategori: Map<Long, Long> = emptyMap(),
    /** null berarti [total] diisi sendiri, bukan dari persentase. */
    val rencana: Rencana? = null,
    /** Gaya yang mengusulkan [rencana], supaya layar rencana dibuka lagi di gaya yang sama. */
    val gaya: GayaRencana? = null,
)

/** Rata-rata sebulan dari [bulan] periode terakhir yang tercatat penuh. [bulan] 0 berarti belum ada. */
data class RataRata(val bulan: Int, val pemasukan: Long, val kategori: List<Kebiasaan>, val takTerduga: Long = 0)

/** Semua yang dibutuhkan untuk menganalisis keuangan dan mengusulkan rencana. */
data class BahanRencana(
    val rata: RataRata,
    /** Kebiasaan di [rata], ditambah tagihan tetap di budget yang belum pernah tercatat dibayar. */
    val biasa: List<Kebiasaan>,
    /** null berarti budget belum pernah diisi. */
    val setelan: SetelanBudget?,
    val kesiapan: Kesiapan,
    /** Piutang tidak ikut, karena uangnya belum tentu datang. */
    val hutang: List<Tanggungan>,
) {
    val pemasukan get() = setelan?.rencana?.pemasukan ?: rata.pemasukan
    val danaAda get() = maxOf(0, kesiapan.sisa)

    /** Bulan yang bisa dijadikan kebiasaan. 0 kalau sebulan lewat tanpa satu pun pengeluaran dicatat. */
    val bulan get() = if (rata.kategori.isEmpty()) 0 else rata.bulan
}

/** Satu bagian dari rencana persentase dan yang sudah terpakai di periode ini. */
data class PorsiRencana(val kelompok: KelompokKategori, val batas: Long, val terpakai: Long)

/** Kategori buatan sendiri yang belum dipilih kelompoknya ditebak dari sifatnya. */
val Kategori.kelompokPasti: KelompokKategori
    get() = kelompok ?: if (sifat == SifatKategori.TETAP) KelompokKategori.KEBUTUHAN else KelompokKategori.KEINGINAN

data class HutangBaru(
    val arah: ArahHutang,
    val pihak: String,
    val pokok: Long,
    /** null berarti hutang lama yang uangnya sudah diterima sebelum memakai aplikasi. Saldo tidak berubah. */
    val dompetId: Long?,
    val tempoPertama: LocalDate,
    val kali: Int = 1,
    val catatan: String = "",
)

data class AlertBudget(
    /** Kunci tetap, contoh "jatah_harian" atau "budget_kategori:5". */
    val sumber: String,
    val periode: String,
    val nama: String,
    val tingkat: TingkatAlert,
    val terpakai: Long,
    val batas: Long,
)

/** Jadwal tertua yang belum lunas dari satu hutang. */
data class JadwalBerikut(val hutang: Hutang, val tempo: LocalDate, val sisa: Long)

/** Semua angka di layar utama selain saldo. */
data class Ringkasan(
    /** null berarti budget belum pernah diisi. */
    val jatah: Jatah?,
    val tingkatJatah: TingkatAlert?,
    /** Selain jatah hari ini, karena itu sudah punya tempat sendiri di layar utama. */
    val alert: List<AlertBudget>,
    val hutangTerdekat: JadwalBerikut?,
    /** Hutang lain yang juga sudah waktunya diingatkan. */
    val pengingatLain: List<JadwalBerikut>,
    val backupTerakhir: LocalDate?,
    val perluBackup: Boolean,
    /** Periode sekarang, untuk semua dompet. */
    val arus: Arus,
    /** Kosong berarti budgetnya tidak memakai rencana persentase. */
    val rencana: List<PorsiRencana>,
    val kesiapan: Kesiapan,
)

/** Uang masuk dan keluar di satu rentang. Pindah uang dan hutang tidak ikut, sama seperti di laporan. */
data class Arus(val rentang: Periode, val masuk: Long, val keluar: Long) {
    val selisih get() = masuk - keluar
}

data class Laporan(
    val masuk: Long,
    val keluar: Long,
    /** Mutasi dan penyesuaian hanya informasi, tidak ikut di [selisih]. */
    val mutasi: Long,
    val penyesuaian: Long,
    /** Uang hutang yang diterima dan dibayarkan. Juga hanya informasi. */
    val hutangMasuk: Long,
    val hutangKeluar: Long,
    val masukPerKategori: List<TotalKategori>,
    val keluarPerKategori: List<TotalKategori>,
    val keluarPerHari: List<TotalHari>,
    val perDompet: List<TotalDompet>,
) {
    val selisih get() = masuk - keluar
}

/** Rentang sebelumnya, untuk dibandingkan dengan yang sedang dilihat. */
data class Pembanding(
    /** Kalau yang dilihat belum selesai, ini hanya sampai hari yang sama, supaya perbandingannya adil. */
    val rentang: Periode,
    /** Isi [rentang]. */
    val laporan: Laporan,
    /** Rentang sebelumnya sampai akhir, karena garisnya di grafik digambar sampai ujung. */
    val penuh: Periode,
    /** Isi [penuh]. */
    val keluarPerHari: List<TotalHari>,
)

/** Satu hutang atau piutang yang belum lunas dan sisa jadwalnya. */
data class HutangBerjalan(val ringkas: HutangRingkas, val jadwal: Tanggungan)

/** Yang sudah terjadi di periode sekarang, untuk semua dompet. */
data class PeriodeKini(
    val periode: Periode,
    /** Hari pertama yang dihitung, lihat [Periode.sejak]. */
    val sejak: LocalDate,
    val hariIni: LocalDate,
    val laporan: Laporan,
    val lalu: Pembanding?,
    /** Belanja harian di akhir periode kalau polanya tetap sama, lihat [Periode.perkiraan]. */
    val perkiraan: Long?,
    // Keduanya null kalau budget belum pernah diisi.
    val budgetHarian: Long?,
    val jatahRata: Long?,
)

/** Isi tab Hutang dan Analisis di Laporan. Selalu tentang hari ini, jadi tidak ikut rentang yang dipilih di tab Uang. */
data class Pantauan(
    val kini: PeriodeKini,
    val bahan: BahanRencana,
    /** Beberapa periode terakhir, yang sekarang paling akhir. */
    val arus: List<Arus>,
    val hutang: Map<ArahHutang, List<HutangBerjalan>>,
    /** Dari periode sekarang sampai jatuh tempo yang paling jauh. Urutannya sama dengan nomor bulan di [Tanggungan.jatuh]. */
    val mendatang: List<Periode>,
)

/**
 * Satu-satunya pintu untuk mengubah data. Tiap fungsi dibungkus satu database transaction:
 * semua bagiannya tersimpan, atau tidak sama sekali. Input yang salah melempar InputDitolak.
 *
 * @param sekarang dipanggil setiap kali, supaya perpindahan zona waktu langsung terasa.
 */
class BukuKas(
    private val db: BudgetkuDatabase,
    private val sekarang: () -> ZonedDateTime = ZonedDateTime::now,
) {
    private val hariIni: LocalDate get() = sekarang().toLocalDate()
    private val kiniUtc: Long get() = sekarang().toInstant().toEpochMilli()

    // ---------- Transaksi ----------

    suspend fun catat(isi: Catatan): Long = db.withWriteTransaction {
        periksa(isi)
        val id = db.transaksiDao().tambah(isi.jadiTransaksi())
        if (isi.biayaAdmin > 0) db.transaksiDao().tambah(biayaAdmin(isi, id))
        simpanFoto(id, isi.foto)
        log("Tambah", "transaksi", id)
        id
    }

    suspend fun ubah(id: Long, isi: Catatan) = db.withWriteTransaction {
        periksa(isi)
        val dao = db.transaksiDao()
        val lama = checkNotNull(dao.ambil(id))
        check(lama.jenis in BISA_DICATAT && lama.indukId == null && lama.dihapusUtc == null)
        dao.ubah(isi.jadiTransaksi().copy(id = id, waktuUtc = lama.waktuUtc, sumber = lama.sumber))

        val adminLama = dao.biayaAdmin(id)
        when {
            isi.biayaAdmin > 0 && adminLama != null -> dao.ubah(biayaAdmin(isi, id).copy(id = adminLama.id, waktuUtc = adminLama.waktuUtc))
            isi.biayaAdmin > 0 -> dao.tambah(biayaAdmin(isi, id))
            adminLama != null -> dao.tandaiDihapus(adminLama.id, kiniUtc)
        }
        simpanFoto(id, isi.foto)
        log("Ubah", "transaksi", id)
    }

    suspend fun hapus(id: Long) = db.withWriteTransaction {
        val t = checkNotNull(db.transaksiDao().ambil(id))
        tolakJika(t.indukId != null) { "Biaya admin ikut dengan pindah uangnya. Hapus dari sana." }
        tolakJika(t.hutangId != null && !iniPembayaran(t)) { "Uang awal ikut dengan hutangnya. Hapus dari sana." }
        db.transaksiDao().tandaiDihapus(id, kiniUtc)
        log("Hapus", "transaksi", id)
    }

    suspend fun pulihkan(id: Long) = db.withWriteTransaction {
        val t = checkNotNull(db.transaksiDao().ambil(id))
        val dihapusUtc = t.dihapusUtc ?: return@withWriteTransaction
        // Selama terhapus, hutangnya bisa saja sudah dihapus, diubah, atau dibayar lagi.
        if (t.hutangId != null) {
            val h = db.hutangDao().ambil(t.hutangId) ?: throw InputDitolak("Hutangnya sudah dihapus. Pulihkan hutangnya dulu.")
            tolakJika(t.jenis != jenisBayar(h.hutang.arah)) { "Hutangnya sudah diubah, jadi pembayaran ini tidak bisa dipulihkan." }
            tolakJikaBerlebih(h, t.nominal)
        }
        db.transaksiDao().pulihkan(id, dihapusUtc)
        log("Pulihkan", "transaksi", id)
    }

    /** Transaksi dan hutang yang dihapus lebih dari 30 hari lalu dibuang permanen. Hasilnya jumlah transaksi yang dibuang. */
    suspend fun bersihkanSampah(): Int = db.withWriteTransaction {
        val batas = sekarang().minusDays(30).toInstant().toEpochMilli()
        val jumlah = db.transaksiDao().buangPermanen(batas)
        db.hutangDao().buangPermanen(batas)
        jumlah
    }

    /** Mencatat selisih saldo asli dan saldo di aplikasi. Hasilnya selisih itu, 0 berarti sudah cocok. */
    suspend fun cocokkanSaldo(dompetId: Long, saldoAsli: Long): Long = db.withWriteTransaction {
        val selisih = saldoAsli - checkNotNull(db.dompetDao().saldo(dompetId)).saldo
        if (selisih != 0L) {
            val jenis = if (selisih > 0) JenisTransaksi.PENYESUAIAN_TAMBAH else JenisTransaksi.PENYESUAIAN_KURANG
            log("Tambah", "transaksi", db.transaksiDao().tambah(transaksi(jenis, kotlin.math.abs(selisih), dompetId)))
        }
        selisih
    }

    /** Berkas foto yang tidak dipakai lagi dibersihkan PenyimpanNota saat aplikasi dibuka berikutnya. */
    private suspend fun simpanFoto(transaksiId: Long, foto: List<Foto>) {
        val lama = db.notaDao().milik(transaksiId)
        db.notaDao().hapus(lama.filter { n -> foto.none { it.nama == n.namaFile } })
        db.notaDao().tambah(
            foto.filter { f -> lama.none { it.namaFile == f.nama } }
                .map { Nota(transaksiId = transaksiId, namaFile = it.nama, ukuran = it.ukuran) }
        )
    }

    private suspend fun periksa(isi: Catatan) {
        require(isi.jenis in BISA_DICATAT)
        tolakJika(isi.foto.size > MAKS_FOTO) { "Paling banyak $MAKS_FOTO foto." }
        wajibLebihDariNol(isi.nominal)
        if (isi.jenis == JenisTransaksi.MUTASI) {
            tolakJika(isi.dompetTujuanId == null) { "Pilih dompet tujuan." }
            tolakJika(isi.dompetTujuanId == isi.dompetId) { "Pilih dompet tujuan yang berbeda." }
            require(isi.kategoriId == null && isi.biayaAdmin >= 0)
        } else {
            tolakJika(isi.kategoriId == null) { "Pilih kategori dulu." }
            require(isi.dompetTujuanId == null && isi.biayaAdmin == 0L)
            check(db.kategoriDao().ambil(isi.kategoriId!!)?.arah?.name == isi.jenis.name)
        }
        tolakJika(isi.tanggal > hariIni) { "Tanggal tidak boleh lebih dari hari ini." }
    }

    private fun Catatan.jadiTransaksi() = Transaksi(
        jenis = jenis, nominal = nominal, dompetId = dompetId, dompetTujuanId = dompetTujuanId, kategoriId = kategoriId,
        waktuUtc = kiniUtc, tanggalLokal = tanggal.toString(), catatan = catatan.trim(),
        takTerduga = takTerduga && jenis == JenisTransaksi.KELUAR,
    )

    private suspend fun biayaAdmin(isi: Catatan, indukId: Long) = Transaksi(
        jenis = JenisTransaksi.KELUAR, nominal = isi.biayaAdmin, dompetId = isi.dompetId, indukId = indukId,
        kategoriId = kategoriSistem(KunciAtur.KATEGORI_BIAYA_ADMIN),
        waktuUtc = kiniUtc, tanggalLokal = isi.tanggal.toString(),
    )

    private fun transaksi(jenis: JenisTransaksi, nominal: Long, dompetId: Long, hutangId: Long? = null) = Transaksi(
        jenis = jenis, nominal = nominal, dompetId = dompetId, hutangId = hutangId,
        waktuUtc = kiniUtc, tanggalLokal = hariIni.toString(),
    )

    // ---------- Dompet dan kategori ----------

    suspend fun tambahDompet(nama: String, jenis: JenisDompet, saldoAwal: Long): Long = db.withWriteTransaction {
        val rapi = namaDompet(nama)
        val id = db.dompetDao().tambah(Dompet(nama = rapi, jenis = jenis, saldoAwal = saldoAwal, dibuatUtc = kiniUtc))
        log("Tambah", "dompet", id)
        id
    }

    suspend fun ubahDompet(id: Long, nama: String, jenis: JenisDompet, saldoAwal: Long) = db.withWriteTransaction {
        val lama = checkNotNull(db.dompetDao().ambil(id))
        db.dompetDao().ubah(lama.copy(nama = namaDompet(nama, id), jenis = jenis, saldoAwal = saldoAwal))
        log("Ubah", "dompet", id)
    }

    suspend fun arsipkanDompet(id: Long, arsip: Boolean) = db.withWriteTransaction {
        val saldo = checkNotNull(db.dompetDao().saldo(id)).saldo
        tolakJika(arsip && saldo != 0L) { "Saldonya masih ${Rupiah.tulis(saldo)}. Pindahkan dulu ke dompet lain." }
        db.dompetDao().ubah(checkNotNull(db.dompetDao().ambil(id)).copy(diarsipkan = arsip))
        log(if (arsip) "Arsipkan" else "Aktifkan", "dompet", id)
    }

    suspend fun hapusDompet(id: Long) = db.withWriteTransaction {
        tolakJika(db.dompetDao().jumlahTransaksi(id) > 0) { "Dompet yang sudah punya transaksi hanya bisa diarsipkan." }
        db.dompetDao().hapus(checkNotNull(db.dompetDao().ambil(id)))
        log("Hapus", "dompet", id)
    }

    private suspend fun namaDompet(nama: String, id: Long = 0): String {
        val rapi = nama.trim()
        tolakJika(rapi.isEmpty()) { "Isi nama dompetnya." }
        tolakJika(db.dompetDao().jumlahBernama(rapi, kecualiId = id) > 0) { "Dompet $rapi sudah ada." }
        return rapi
    }

    /** @param sifat wajib untuk kategori keluar, dan diabaikan untuk kategori masuk. */
    suspend fun tambahKategori(
        nama: String, arah: ArahKategori, sifat: SifatKategori?, kelompok: KelompokKategori? = null,
    ): Long = db.withWriteTransaction {
        val baru = Kategori(
            nama = namaKategori(nama, arah), arah = arah, sifat = sifatUntuk(arah, sifat),
            kelompok = kelompok.takeIf { arah == ArahKategori.KELUAR },
        )
        val id = db.kategoriDao().tambah(baru)
        log("Tambah", "kategori", id)
        id
    }

    /** @param kelompok null berarti tidak diganti. */
    suspend fun ubahKategori(
        id: Long, nama: String, sifat: SifatKategori?, kelompok: KelompokKategori? = null,
    ) = db.withWriteTransaction {
        val lama = checkNotNull(db.kategoriDao().ambil(id))
        db.kategoriDao().ubah(
            lama.copy(
                nama = namaKategori(nama, lama.arah, id), sifat = sifatUntuk(lama.arah, sifat),
                kelompok = if (lama.arah == ArahKategori.KELUAR) kelompok ?: lama.kelompok else null,
            )
        )
        log("Ubah", "kategori", id)
    }

    suspend fun arsipkanKategori(id: Long, arsip: Boolean) = db.withWriteTransaction {
        val sistem = listOf(KunciAtur.KATEGORI_BIAYA_ADMIN, KunciAtur.KATEGORI_BUNGA_DENDA).map { kategoriSistem(it) }
        tolakJika(arsip && id in sistem) { "Kategori ini dipakai otomatis, jadi tidak bisa diarsipkan." }
        db.kategoriDao().ubah(checkNotNull(db.kategoriDao().ambil(id)).copy(diarsipkan = arsip))
        log(if (arsip) "Arsipkan" else "Aktifkan", "kategori", id)
    }

    private fun sifatUntuk(arah: ArahKategori, sifat: SifatKategori?) =
        if (arah == ArahKategori.KELUAR) requireNotNull(sifat) else null

    private suspend fun namaKategori(nama: String, arah: ArahKategori, id: Long? = null): String {
        val rapi = nama.trim()
        tolakJika(rapi.isEmpty()) { "Isi nama kategorinya." }
        val kembar = db.kategoriDao().cariId(rapi, arah)
        if (kembar != null && kembar != id) tolakJika(true) { "Kategori $rapi sudah ada." }
        return rapi
    }

    private suspend fun kategoriSistem(kunci: String): Long =
        checkNotNull(db.pengaturanDao().ambil(kunci)) { "DataAwal belum dijalankan" }.toLong()

    // ---------- Budget dan alert ----------

    /** Tampilkan ini dan minta persetujuan sebelum [simpanBudget]. null berarti tanggal gajiannya tidak berubah. */
    suspend fun peringatanGajian(tanggalBaru: Int): String? {
        val lama = db.pengaturanDao().ambil(KunciAtur.TANGGAL_GAJIAN)?.toInt()
        if (lama == null || lama == tanggalBaru) return null
        return "Batas periode di laporan lama ikut bergeser. Transaksinya tidak berubah."
    }

    /** Berlaku mulai periode sekarang. Budget periode sebelumnya tidak disentuh. */
    suspend fun simpanBudget(isi: SetelanBudget) = db.withWriteTransaction {
        isi.rencana?.periksa()
        val jumlahKategori = isi.perKategori.values.sum()
        tolakJika(isi.total <= 0) { "Isi budget sebulan dulu." }
        tolakJika(jumlahKategori > isi.total) {
            "Budget kategori ${Rupiah.tulis(jumlahKategori)} melebihi budget bulanan ${Rupiah.tulis(isi.total)}."
        }
        require(isi.tanggalGajian in 1..31 && isi.ambangPersen in 1..100 && isi.jatahTetap >= 0)
        require(isi.perKategori.values.all { it >= 0 })
        require(isi.rencana == null || isi.rencana.belanja == isi.total)

        val mulai = Periode.yangMemuat(hariIni, isi.tanggalGajian).awal.toString()
        fun baris(kategoriId: Long?, periode: PeriodeBudget, nominal: Long) = Budget(
            kategoriId = kategoriId, periode = periode, nominal = nominal, ambangPersen = isi.ambangPersen, berlakuMulai = mulai,
        )
        // Yang dikosongkan disimpan sebagai 0, supaya nilai dari periode lama tidak terpakai lagi.
        val kategori = db.kategoriDao().semua().filter { it.arah == ArahKategori.KELUAR }
        db.budgetDao().hapusSejak(mulai)
        db.budgetDao().tambahSemua(
            listOf(baris(null, PeriodeBudget.BULANAN, isi.total), baris(null, PeriodeBudget.HARIAN, isi.jatahTetap)) +
                kategori.map { baris(it.id, PeriodeBudget.BULANAN, isi.perKategori[it.id] ?: 0) }
        )
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.TANGGAL_GAJIAN, isi.tanggalGajian.toString()))
        val rencana = isi.rencana?.run { listOf(pemasukan, kebutuhan, keinginan, tabungan).joinToString(",") }.orEmpty()
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.RENCANA, rencana))
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.GAYA_RENCANA, isi.gaya?.name.orEmpty()))
        log("Ubah", "budget")
    }

    /** null berarti budget belum pernah diisi. */
    suspend fun setelanBudget(): SetelanBudget? = db.withReadTransaction {
        val gaya = db.pengaturanDao().ambil(KunciAtur.GAYA_RENCANA)
        bacaBudget()?.second?.copy(rencana = bacaRencana(), gaya = GayaRencana.entries.find { it.name == gaya })
    }

    private suspend fun bacaRencana(): Rencana? {
        val isi = db.pengaturanDao().ambil(KunciAtur.RENCANA).orEmpty().split(',').mapNotNull(String::toLongOrNull)
        return if (isi.size == 4) Rencana(isi[0], isi[1].toInt(), isi[2].toInt(), isi[3].toInt()) else null
    }

    /**
     * Bahan usulan otomatis: rata-rata dari paling banyak 3 periode terakhir. Periode berjalan dan periode
     * saat aplikasi baru dipasang tidak ikut, karena catatannya belum penuh dan rata-ratanya jadi terlalu kecil.
     */
    suspend fun rataRata(): RataRata = db.withReadTransaction {
        val mulaiPakai = db.pengaturanDao().ambil(KunciAtur.MULAI_PAKAI)?.let(LocalDate::parse) ?: hariIni
        val gajian = db.pengaturanDao().ambil(KunciAtur.TANGGAL_GAJIAN)?.toInt() ?: 1
        val penuh = generateSequence(Periode.yangMemuat(hariIni, gajian)) { Periode.yangMemuat(it.awal.minusDays(1), gajian) }
            .drop(1).take(PERIODE_RATA).takeWhile { it.awal >= mulaiPakai }.toList()
        if (penuh.isEmpty()) return@withReadTransaction RataRata(0, 0, emptyList())

        val (awal, akhir) = penuh.last().awal.toString() to penuh.first().akhir.toString()
        val kategori = db.kategoriDao().semua().filter { !it.diarsipkan }.associateBy { it.id }
        RataRata(
            bulan = penuh.size,
            pemasukan = db.transaksiDao().totalPerKategori(JenisTransaksi.MASUK, awal, akhir).sumOf { it.total } / penuh.size,
            kategori = db.transaksiDao().totalPerKategori(JenisTransaksi.KELUAR, awal, akhir).mapNotNull { total ->
                kategori[total.id]?.let {
                    Kebiasaan(it.id, it.kelompokPasti, tetap = it.sifat == SifatKategori.TETAP, rata = total.total / penuh.size)
                }
            },
            takTerduga = db.transaksiDao().totalTakTerduga(awal, akhir) / penuh.size,
        )
    }

    suspend fun bahanRencana(): BahanRencana = db.withReadTransaction {
        val rata = rataRata()
        val setelan = setelanBudget()
        val tetap = db.kategoriDao().semua().filter { it.sifat == SifatKategori.TETAP }.associateBy { it.id }
        val belumTercatat = setelan?.perKategori.orEmpty().filterKeys { id -> rata.kategori.none { it.kategoriId == id } }
            .mapNotNull { (id, nominal) ->
                tetap[id]?.takeIf { !it.diarsipkan }?.let { Kebiasaan(id, it.kelompokPasti, tetap = true, rata = nominal) }
            }
        val biasa = rata.kategori + belumTercatat
        val periode = periode(hariIni)
        val hutang = hitungTanggungan(periode)
        BahanRencana(rata, biasa, setelan, hitungKesiapan(periode, setelan, biasa, tetap.keys, hutang), hutang)
    }

    /** Hutang di periode ini, tagihan tetap yang belum dibayar, dan sisa budget harian. Tanpa budget, dipakai kebiasaannya. */
    private suspend fun hitungKesiapan(
        periode: Periode, setelan: SetelanBudget?, biasa: List<Kebiasaan>, tetap: Set<Long>, hutang: List<Tanggungan>,
    ): Kesiapan {
        val batas = setelan?.perKategori ?: biasa.associate { it.kategoriId to it.rata }
        val harian = setelan?.let { hitungJatah(periode, it).budgetHarian } ?: biasa.filter { !it.tetap }.sumOf { it.rata }
        val terpakai = db.transaksiDao()
            .totalPerKategori(JenisTransaksi.KELUAR, mulaiHitung(periode).toString(), periode.akhir.toString()).associate { it.id to it.total }
        return Kesiapan(
            sampai = periode.akhir,
            hutang = hutang.sumOf { it.periodeIni },
            tagihan = batas.filterKeys { it in tetap }.entries.sumOf { (id, nominal) -> maxOf(0, nominal - (terpakai[id] ?: 0)) },
            belanja = maxOf(0, harian - terpakai.filterKeys { it !in tetap }.values.sum()),
            uang = db.dompetDao().totalUang(),
        )
    }

    /** Kosong kalau budgetnya diisi sendiri. Tabungan tidak punya angka terpakai, karena bukan pengeluaran. */
    private suspend fun porsiRencana(periode: Periode): List<PorsiRencana> {
        val rencana = bacaRencana() ?: return emptyList()
        val kelompok = db.kategoriDao().semua().associate { it.id to it.kelompokPasti }
        val terpakai = db.transaksiDao().totalPerKategori(JenisTransaksi.KELUAR, periode.awal.toString(), periode.akhir.toString())
            .groupingBy { kelompok[it.id] }.fold(0L) { jumlah, k -> jumlah + k.total }
        return KelompokKategori.entries.map { PorsiRencana(it, rencana.nominal(it), terpakai[it] ?: 0) }
    }

    /** null berarti budget belum pernah diisi. */
    suspend fun jatahHariIni(): Jatah? = db.withReadTransaction { bacaBudget()?.let { (p, b) -> hitungJatah(p, b) } }

    /** Jatah hari ini seandainya [isi] disimpan. Tidak mengubah apa pun. */
    suspend fun pratinjauJatah(isi: SetelanBudget): Jatah =
        db.withReadTransaction { hitungJatah(Periode.yangMemuat(hariIni, isi.tanggalGajian), isi) }

    /** Periode budget yang memuat [hari]. Sebelum budget diisi, periodenya bulan kalender biasa. */
    suspend fun periode(hari: LocalDate): Periode =
        Periode.yangMemuat(hari, db.pengaturanDao().ambil(KunciAtur.TANGGAL_GAJIAN)?.toInt() ?: 1)

    /** Batas tiap kategori di periode yang memuat [hari], sama dengan yang dipakai alert. */
    suspend fun batasKategori(hari: LocalDate): Map<Long, Long> = db.withReadTransaction {
        bacaBudget(hari)?.let { (periode, b) -> batasKategori(periode, b) }.orEmpty()
    }

    /** Semua budget yang sedang kuning atau merah, untuk ditampilkan di layar utama. */
    suspend fun alertSekarang(): List<AlertBudget> = db.withReadTransaction { hitungAlert() }

    /** Alert yang belum pernah muncul. Tiap tingkat hanya keluar satu kali per budget per periode. */
    suspend fun alertBaru(): List<AlertBudget> = db.withWriteTransaction {
        hitungAlert().filter { a ->
            suspend fun tandai(tingkat: TingkatAlert) = db.alertDao().tandai(
                AlertTerkirim(sumber = a.sumber, periode = a.periode, tingkat = tingkat, dikirimUtc = kiniUtc)
            ) != -1L
            // Sekali merah, kuningnya dianggap sudah lewat.
            if (a.tingkat == TingkatAlert.MERAH) tandai(TingkatAlert.KUNING)
            tandai(a.tingkat)
        }
    }

    private suspend fun bacaBudget(hari: LocalDate = hariIni): Pair<Periode, SetelanBudget>? {
        val gajian = db.pengaturanDao().ambil(KunciAtur.TANGGAL_GAJIAN)?.toInt() ?: return null
        val periode = Periode.yangMemuat(hari, gajian)
        val baris = db.budgetDao().berlaku(periode.awal.toString())
        val total = baris.find { it.kategoriId == null && it.periode == PeriodeBudget.BULANAN } ?: return null
        return periode to SetelanBudget(
            total = total.nominal,
            tanggalGajian = gajian,
            ambangPersen = total.ambangPersen,
            jatahTetap = baris.find { it.kategoriId == null && it.periode == PeriodeBudget.HARIAN }?.nominal ?: 0,
            perKategori = baris.filter { it.kategoriId != null && it.nominal > 0 }.associate { it.kategoriId!! to it.nominal },
        )
    }

    private suspend fun mulaiHitung(periode: Periode): LocalDate =
        periode.sejak(db.pengaturanDao().ambil(KunciAtur.MULAI_PAKAI)?.let(LocalDate::parse))

    private suspend fun budgetTetap(b: SetelanBudget): Long =
        db.kategoriDao().semua().filter { it.sifat == SifatKategori.TETAP }.sumOf { b.perKategori[it.id] ?: 0 }

    private suspend fun hitungJatah(periode: Periode, b: SetelanBudget): Jatah {
        val sejak = mulaiHitung(periode)
        val hari = hariIni
        return Jatah.hitung(
            hari = hari, periode = periode, budgetTotal = b.total, budgetTetap = budgetTetap(b), jatahTetap = b.jatahTetap, sejak = sejak,
            terpakaiSebelumnya = db.transaksiDao().keluarHarian(sejak.toString(), hari.minusDays(1).toString()),
            terpakaiHariIni = db.transaksiDao().keluarHarian(hari.toString(), hari.toString()),
        )
    }

    /** Kategori tetap tidak dipotong di periode pertama, karena sewa tetap dibayar penuh. */
    private suspend fun batasKategori(periode: Periode, b: SetelanBudget): Map<Long, Long> {
        val sejak = mulaiHitung(periode)
        val tetap = db.kategoriDao().semua().filter { it.sifat == SifatKategori.TETAP }.map { it.id }.toSet()
        return b.perKategori.mapValues { (id, nominal) -> if (id in tetap) nominal else periode.porsi(nominal, sejak) }
    }

    private suspend fun hitungAlert(): List<AlertBudget> {
        val (periode, b) = bacaBudget() ?: return emptyList()
        val awal = periode.awal.toString()
        val sejak = mulaiHitung(periode)
        val jatah = hitungJatah(periode, b)
        val batasKategori = batasKategori(periode, b)
        val keluar = db.transaksiDao().totalPerKategori(JenisTransaksi.KELUAR, sejak.toString(), periode.akhir.toString())

        fun alert(sumber: String, kapan: String, nama: String, terpakai: Long, batas: Long, tetap: Boolean = false) =
            tingkatAlert(terpakai, batas, b.ambangPersen, tetap)?.let { AlertBudget(sumber, kapan, nama, it, terpakai, batas) }

        return listOfNotNull(
            alert(JATAH_HARIAN, hariIni.toString(), "Jatah hari ini", jatah.terpakaiHariIni, jatah.jatahHariIni),
            alert("budget_total", awal, "Budget bulanan", keluar.sumOf { it.total }, budgetTetap(b) + jatah.budgetHarian),
        ) + keluar.mapNotNull { k ->
            batasKategori[k.id]?.let {
                alert("budget_kategori:${k.id}", awal, k.nama, k.total, it, tetap = k.sifat == SifatKategori.TETAP)
            }
        }
    }

    // ---------- Hutang ----------

    suspend fun catatHutang(isi: HutangBaru): Long = db.withWriteTransaction {
        periksa(isi)
        val id = db.hutangDao().tambah(
            Hutang(arah = isi.arah, pihak = isi.pihak.trim(), pokok = isi.pokok, catatan = isi.catatan.trim(), dibuatUtc = kiniUtc)
        )
        simpanJadwal(id, isi)
        if (isi.dompetId != null) db.transaksiDao().tambah(transaksi(jenisUangAwal(isi.arah), isi.pokok, isi.dompetId, id))
        log("Tambah", "hutang", id)
        id
    }

    /** Hanya bisa selama belum ada pembayaran. Jadwalnya dibuat ulang, tanggal uang awalnya tidak berubah. */
    suspend fun ubahHutang(id: Long, isi: HutangBaru) = db.withWriteTransaction {
        periksa(isi)
        val lama = hutangBelumDibayar(id)
        db.hutangDao().ubah(lama.copy(arah = isi.arah, pihak = isi.pihak.trim(), pokok = isi.pokok, catatan = isi.catatan.trim()))
        db.hutangDao().buangJadwal(id)
        simpanJadwal(id, isi)

        val dao = db.transaksiDao()
        val uangAwal = dao.milikHutang(id).singleOrNull()
        val baru = isi.dompetId?.let { transaksi(jenisUangAwal(isi.arah), isi.pokok, it, id) }
        when {
            baru != null && uangAwal != null ->
                dao.ubah(baru.copy(id = uangAwal.id, waktuUtc = uangAwal.waktuUtc, tanggalLokal = uangAwal.tanggalLokal))
            baru != null -> dao.tambah(baru)
            uangAwal != null -> dao.buang(uangAwal)
        }
        log("Ubah", "hutang", id)
    }

    /** Hanya bisa selama belum ada pembayaran. Uang awalnya ikut terhapus, jadi saldo kembali seperti semula. */
    suspend fun hapusHutang(id: Long) = db.withWriteTransaction {
        val kini = kiniUtc
        db.hutangDao().ubah(hutangBelumDibayar(id).copy(dihapusUtc = kini))
        db.transaksiDao().milikHutang(id).forEach { db.transaksiDao().tandaiDihapus(it.id, kini) }
        log("Hapus", "hutang", id)
    }

    suspend fun pulihkanHutang(id: Long) = db.withWriteTransaction {
        val h = db.hutangDao().ambilDihapus(id) ?: return@withWriteTransaction
        db.hutangDao().ubah(h.copy(dihapusUtc = null))
        db.transaksiDao().pulihkanUangAwal(id, jenisUangAwal(h.arah), h.dihapusUtc!!)
        log("Pulihkan", "hutang", id)
    }

    private fun periksa(isi: HutangBaru) {
        tolakJika(isi.pihak.isBlank()) { "Isi dulu nama orang atau tempatnya." }
        wajibLebihDariNol(isi.pokok)
        require(isi.kali >= 1)
        tolakJika(isi.pokok < isi.kali) { "Jumlahnya terlalu kecil untuk dibagi sebanyak itu." }
    }

    private suspend fun simpanJadwal(hutangId: Long, isi: HutangBaru) {
        val tempo = Cicilan.tempo(isi.tempoPertama, isi.kali)
        db.hutangDao().tambahJadwal(Cicilan.bagi(isi.pokok, isi.kali).mapIndexed { ke, nominal ->
            JadwalHutang(hutangId = hutangId, urutan = ke + 1, jatuhTempo = tempo[ke].toString(), nominal = nominal)
        })
    }

    private suspend fun hutangBelumDibayar(id: Long): Hutang {
        val h = checkNotNull(db.hutangDao().ambil(id))
        tolakJika(h.dibayar > 0) { "Sudah ada pembayaran. Hapus dulu pembayarannya." }
        return h.hutang
    }

    /** Untuk piutang, ini berarti menerima pembayaran. [bungaDanDenda] dicatat terpisah sebagai pengeluaran. */
    suspend fun bayarHutang(hutangId: Long, nominal: Long, dompetId: Long, bungaDanDenda: Long = 0) = db.withWriteTransaction {
        wajibLebihDariNol(nominal)
        val h = checkNotNull(db.hutangDao().ambil(hutangId))
        require(bungaDanDenda == 0L || (bungaDanDenda > 0 && h.hutang.arah == ArahHutang.HUTANG))
        tolakJikaBerlebih(h, nominal)
        val id = db.transaksiDao().tambah(transaksi(jenisBayar(h.hutang.arah), nominal, dompetId, hutangId))
        if (bungaDanDenda > 0) {
            db.transaksiDao().tambah(
                transaksi(JenisTransaksi.KELUAR, bungaDanDenda, dompetId)
                    .copy(kategoriId = kategoriSistem(KunciAtur.KATEGORI_BUNGA_DENDA), catatan = h.hutang.pihak)
            )
        }
        log("Tambah", "transaksi", id)
    }

    /** Semua hutang dan piutang yang belum lunas, jatuh tempo terdekat lebih dulu. */
    suspend fun jadwalBerikut(): List<JadwalBerikut> = db.withReadTransaction { hitungJadwalBerikut() }

    private suspend fun hitungJadwalBerikut(): List<JadwalBerikut> =
        db.hutangDao().semua().filter { it.sisa > 0 }.map { h ->
            val jadwal = db.hutangDao().jadwal(h.hutang.id)
            val sisa = Cicilan.sisaTiapJadwal(jadwal.map { it.nominal }, h.dibayar)
            val ke = sisa.indexOfFirst { it > 0 }
            JadwalBerikut(h.hutang, LocalDate.parse(jadwal[ke].jatuhTempo), sisa[ke])
        }.sortedBy { it.tempo }

    /** Yang belum lunas, jatuh tempo terdekat lebih dulu. */
    private suspend fun hitungTanggungan(periode: Periode, arah: ArahHutang = ArahHutang.HUTANG): List<Tanggungan> {
        val gajian = db.pengaturanDao().ambil(KunciAtur.TANGGAL_GAJIAN)?.toInt() ?: 1
        return db.hutangDao().semua().filter { it.hutang.arah == arah && it.sisa > 0 }.map { h ->
            val jadwal = db.hutangDao().jadwal(h.hutang.id)
            val sisa = Cicilan.sisaTiapJadwal(jadwal.map { it.nominal }, h.dibayar)
            Tanggungan(
                hutangId = h.hutang.id,
                jatuh = jadwal.mapIndexed { ke, j -> periode.bulanKe(LocalDate.parse(j.jatuhTempo), gajian) to sisa[ke] }
                    .filter { it.second > 0 },
                sudahSetor = db.transaksiDao().milikHutang(h.hutang.id)
                    .any { it.jenis == jenisBayar(arah) && it.tanggalLokal >= periode.awal.toString() },
            )
        }.sortedBy { it.jatuh.first().first }
    }

    suspend fun pengingatHariIni(): List<JadwalBerikut> = jadwalBerikut().filter { Cicilan.perluDiingatkan(hariIni, it.tempo) }

    private fun jenisUangAwal(arah: ArahHutang) =
        if (arah == ArahHutang.HUTANG) JenisTransaksi.HUTANG_MASUK else JenisTransaksi.HUTANG_KELUAR

    private fun jenisBayar(arah: ArahHutang) =
        if (arah == ArahHutang.HUTANG) JenisTransaksi.HUTANG_KELUAR else JenisTransaksi.HUTANG_MASUK

    /** false berarti [t] adalah uang awal hutangnya, bukan pembayaran. */
    private suspend fun iniPembayaran(t: Transaksi): Boolean =
        t.jenis == jenisBayar(checkNotNull(db.hutangDao().ambil(t.hutangId!!)).hutang.arah)

    private fun tolakJikaBerlebih(h: HutangRingkas, nominal: Long) = tolakJika(nominal > h.sisa) {
        "Pembayaran ${Rupiah.tulis(nominal)} melebihi sisa ${h.hutang.arah.name.lowercase()} ${Rupiah.tulis(h.sisa)}."
    }

    // ---------- Layar utama, sensor, dan backup ----------

    suspend fun ringkasan(): Ringkasan = db.withReadTransaction {
        val jadwal = hitungJadwalBerikut()
        val backup = db.pengaturanDao().ambil(KunciAtur.BACKUP_TERAKHIR)?.let(LocalDate::parse)
        // Yang belum pernah backup dihitung sejak mulai memakai aplikasi, supaya hari pertama tidak langsung ditegur.
        val sejak = backup ?: db.pengaturanDao().ambil(KunciAtur.MULAI_PAKAI)?.let(LocalDate::parse)
        val alert = hitungAlert()
        val budget = bacaBudget()
        Ringkasan(
            jatah = budget?.let { (p, b) -> hitungJatah(p, b) },
            tingkatJatah = alert.find { it.sumber == JATAH_HARIAN }?.tingkat,
            alert = alert.filter { it.sumber != JATAH_HARIAN }.sortedByDescending { it.tingkat },
            hutangTerdekat = jadwal.firstOrNull(),
            pengingatLain = jadwal.drop(1).filter { Cicilan.perluDiingatkan(hariIni, it.tempo) },
            backupTerakhir = backup,
            perluBackup = sejak != null && sejak.plusDays(JARAK_BACKUP) < hariIni,
            arus = arus(listOf(periode(hariIni))).single(),
            rencana = budget?.let { (p, _) -> porsiRencana(p) }.orEmpty(),
            kesiapan = bahanRencana().kesiapan,
        )
    }

    suspend fun aturSensor(nyala: Boolean) = db.withWriteTransaction {
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.SENSOR, if (nyala) "1" else "0"))
    }

    suspend fun catatBackup() = db.withWriteTransaction {
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.BACKUP_TERAKHIR, hariIni.toString()))
        log("Backup")
    }

    suspend fun catatRestore() = db.withWriteTransaction { log("Restore") }

    // ---------- Laporan ----------

    /** Satu [Arus] untuk tiap [rentang], urutannya sama. Dipakai grafik yang membandingkan beberapa bulan. */
    suspend fun arus(rentang: List<Periode>, dompetId: Long? = null): List<Arus> = db.withReadTransaction {
        rentang.map { r ->
            val total = db.transaksiDao().totalPerJenis(r.awal.toString(), r.akhir.toString(), dompetId).associate { it.jenis to it.total }
            Arus(r, total[JenisTransaksi.MASUK] ?: 0, total[JenisTransaksi.KELUAR] ?: 0)
        }
    }

    /** Jatah belanja untuk [kali] hari kalau dibagi rata sebulan penuh. null berarti budgetnya belum diisi. */
    suspend fun jatahRata(hari: LocalDate, kali: Int = 1): Long? = db.withReadTransaction {
        bacaBudget(hari)?.let { (periode, b) ->
            if (b.jatahTetap > 0) b.jatahTetap * kali else (b.total - budgetTetap(b)) * kali / periode.sisaHari(periode.awal)
        }
    }

    suspend fun laporan(awal: LocalDate, akhir: LocalDate, dompetId: Long? = null): Laporan {
        tolakJika(akhir < awal) { "Tanggal akhir harus setelah tanggal awal." }
        val a = awal.toString()
        val z = akhir.toString()
        return db.withReadTransaction {
            val dao = db.transaksiDao()
            val total = dao.totalPerJenis(a, z, dompetId).associate { it.jenis to it.total }
            fun jumlah(jenis: JenisTransaksi) = total[jenis] ?: 0
            Laporan(
                masuk = jumlah(JenisTransaksi.MASUK),
                keluar = jumlah(JenisTransaksi.KELUAR),
                mutasi = jumlah(JenisTransaksi.MUTASI),
                penyesuaian = jumlah(JenisTransaksi.PENYESUAIAN_TAMBAH) - jumlah(JenisTransaksi.PENYESUAIAN_KURANG),
                hutangMasuk = jumlah(JenisTransaksi.HUTANG_MASUK),
                hutangKeluar = jumlah(JenisTransaksi.HUTANG_KELUAR),
                masukPerKategori = dao.totalPerKategori(JenisTransaksi.MASUK, a, z, dompetId),
                keluarPerKategori = dao.totalPerKategori(JenisTransaksi.KELUAR, a, z, dompetId),
                keluarPerHari = dao.totalPerHari(a, z, dompetId),
                perDompet = dao.totalPerDompet(a, z),
            )
        }
    }

    /** null kalau aplikasi belum dipakai sejak awal [lalu], karena catatannya tidak penuh dan perbandingannya jadi menyesatkan. */
    suspend fun pembanding(kini: Periode, lalu: Periode, dompetId: Long? = null): Pembanding? = db.withReadTransaction {
        val mulaiPakai = db.pengaturanDao().ambil(KunciAtur.MULAI_PAKAI)?.let(LocalDate::parse) ?: hariIni
        if (lalu.awal < mulaiPakai) return@withReadTransaction null
        val hariYangSama = lalu.awal.plusDays(ChronoUnit.DAYS.between(kini.awal, hariIni))
        val sampai = if (hariIni < kini.akhir) minOf(lalu.akhir, hariYangSama) else lalu.akhir
        Pembanding(
            rentang = Periode(lalu.awal, sampai),
            laporan = laporan(lalu.awal, sampai, dompetId),
            penuh = lalu,
            keluarPerHari = db.transaksiDao().totalPerHari(lalu.awal.toString(), lalu.akhir.toString(), dompetId),
        ).takeIf { it.laporan.keluar > 0 || it.keluarPerHari.isNotEmpty() }
    }

    suspend fun pantauan(): Pantauan = db.withReadTransaction {
        val gajian = db.pengaturanDao().ambil(KunciAtur.TANGGAL_GAJIAN)?.toInt() ?: 1
        val periode = Periode.yangMemuat(hariIni, gajian)
        val terakhir = generateSequence(periode) { Periode.yangMemuat(it.awal.minusDays(1), gajian) }.take(PERIODE_ARUS).toList().asReversed()
        val ringkas = db.hutangDao().semua().associateBy { it.hutang.id }
        val hutang = ArahHutang.entries.associateWith { arah ->
            hitungTanggungan(periode, arah).map { HutangBerjalan(ringkas.getValue(it.hutangId), it) }
        }
        val terjauh = hutang.values.flatten().maxOfOrNull { it.jadwal.jatuh.last().first } ?: 0
        val sejak = mulaiHitung(periode)
        Pantauan(
            kini = PeriodeKini(
                periode, sejak, hariIni,
                laporan = laporan(periode.awal, periode.akhir),
                lalu = pembanding(periode, terakhir[terakhir.size - 2]),
                perkiraan = periode.perkiraan(db.transaksiDao().keluarHarian(sejak.toString(), hariIni.toString()), sejak, hariIni),
                budgetHarian = bacaBudget()?.let { (p, b) -> hitungJatah(p, b).budgetHarian },
                jatahRata = jatahRata(hariIni),
            ),
            bahan = bahanRencana(),
            arus = arus(terakhir),
            hutang = hutang,
            mendatang = generateSequence(periode) { Periode.yangMemuat(it.akhir.plusDays(1), gajian) }.take(terjauh + 1).toList(),
        )
    }

    private suspend fun log(aksi: String, tabel: String? = null, id: Long? = null) =
        db.logDao().tambah(LogAktivitas(waktuUtc = kiniUtc, aksi = aksi, tabel = tabel, dataId = id))

    companion object {
        const val MAKS_FOTO = 3
        private const val JATAH_HARIAN = "jatah_harian"

        /** Pengingat muncul kalau backup terakhir lebih dari sekian hari. */
        private const val JARAK_BACKUP = 7L

        private const val PERIODE_RATA = 3
        private const val PERIODE_ARUS = 6
        private val BISA_DICATAT = setOf(JenisTransaksi.MASUK, JenisTransaksi.KELUAR, JenisTransaksi.MUTASI)
    }
}
