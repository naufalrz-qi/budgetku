package id.budgetku.data

import androidx.room3.withWriteTransaction

/** Mengisi database yang masih kosong. Aman dipanggil setiap kali aplikasi dibuka. */
object DataAwal {
    const val BIAYA_ADMIN = "Biaya admin"
    private const val BUNGA_DENDA = "Bunga dan denda"
    private const val MAKAN = "Makan dan minum"

    fun kategoriBawaan(): List<Kategori> = listOf(
        keluar(MAKAN, SifatKategori.HARIAN, KelompokKategori.KEBUTUHAN),
        keluar("Transportasi", SifatKategori.HARIAN, KelompokKategori.KEBUTUHAN),
        keluar("Belanja harian", SifatKategori.HARIAN, KelompokKategori.KEBUTUHAN),
        keluar("Kesehatan", SifatKategori.HARIAN, KelompokKategori.KEBUTUHAN),
        keluar("Hiburan", SifatKategori.HARIAN, KelompokKategori.KEINGINAN),
        keluar("Lain-lain", SifatKategori.HARIAN, KelompokKategori.KEINGINAN),
        keluar(BIAYA_ADMIN, SifatKategori.HARIAN, KelompokKategori.KEBUTUHAN),
        keluar(BUNGA_DENDA, SifatKategori.HARIAN, KelompokKategori.KEBUTUHAN),
        keluar("Sewa rumah", SifatKategori.TETAP, KelompokKategori.KEBUTUHAN),
        keluar("Listrik dan air", SifatKategori.TETAP, KelompokKategori.KEBUTUHAN),
        keluar("Internet dan pulsa", SifatKategori.TETAP, KelompokKategori.KEBUTUHAN),
        Kategori(nama = "Gaji", arah = ArahKategori.MASUK),
        Kategori(nama = "Bonus", arah = ArahKategori.MASUK),
        Kategori(nama = "Lain-lain", arah = ArahKategori.MASUK),
    )

    private fun keluar(nama: String, sifat: SifatKategori, kelompok: KelompokKategori) =
        Kategori(nama = nama, arah = ArahKategori.KELUAR, sifat = sifat, kelompok = kelompok)

    /** Satu database transaction: semua data masuk, atau tidak ada yang masuk sama sekali. */
    suspend fun isi(db: BudgetkuDatabase, denganContoh: Boolean, kini: Long, hariIni: String) {
        db.withWriteTransaction {
            if (db.kategoriDao().jumlah() == 0) {
                db.kategoriDao().tambahSemua(kategoriBawaan())
                db.pengaturanDao().simpan(Pengaturan(KunciAtur.MULAI_PAKAI, hariIni))
                if (denganContoh) isiContoh(db, kini, hariIni)
            }
            ingatKategori(db, KunciAtur.KATEGORI_BIAYA_ADMIN, BIAYA_ADMIN)
            ingatKategori(db, KunciAtur.KATEGORI_BUNGA_DENDA, BUNGA_DENDA)
        }
    }

    /** Di luar pengecekan database kosong, supaya HP yang datanya sudah terisi versi lama ikut dilengkapi. */
    private suspend fun ingatKategori(db: BudgetkuDatabase, kunci: String, nama: String) {
        if (db.pengaturanDao().ambil(kunci) != null) return
        val id = checkNotNull(db.kategoriDao().cariId(nama, ArahKategori.KELUAR))
        db.pengaturanDao().simpan(Pengaturan(kunci, id.toString()))
    }

    /** Angkanya sama dengan contoh di PRD, supaya mudah dicek dengan mata. */
    private suspend fun isiContoh(db: BudgetkuDatabase, kini: Long, hariIni: String) {
        val tunai = db.dompetDao().tambah(
            Dompet(nama = "Tunai", jenis = JenisDompet.TUNAI, saldoAwal = 500_000, dibuatUtc = kini)
        )
        val bank = db.dompetDao().tambah(
            Dompet(nama = "Bank", jenis = JenisDompet.BANK, saldoAwal = 2_000_000, dibuatUtc = kini)
        )
        val digital = db.dompetDao().tambah(
            Dompet(nama = "Dompet digital", jenis = JenisDompet.DIGITAL, saldoAwal = 50_000, dibuatUtc = kini)
        )
        val makan = db.kategoriDao().cariId(MAKAN, ArahKategori.KELUAR)
        val admin = db.kategoriDao().cariId(BIAYA_ADMIN, ArahKategori.KELUAR)

        // Makan Rp25.000 dari tunai.
        db.transaksiDao().tambah(
            Transaksi(
                jenis = JenisTransaksi.KELUAR, nominal = 25_000, dompetId = tunai, kategoriId = makan,
                waktuUtc = kini, tanggalLokal = hariIni,
            )
        )

        // Mutasi Rp100.000 dari bank ke dompet digital, biaya admin Rp1.000.
        val mutasi = db.transaksiDao().tambah(
            Transaksi(
                jenis = JenisTransaksi.MUTASI, nominal = 100_000, dompetId = bank, dompetTujuanId = digital,
                waktuUtc = kini, tanggalLokal = hariIni,
            )
        )
        db.transaksiDao().tambah(
            Transaksi(
                jenis = JenisTransaksi.KELUAR, nominal = 1_000, dompetId = bank, kategoriId = admin,
                indukId = mutasi, waktuUtc = kini, tanggalLokal = hariIni,
            )
        )

        // Hutang Rp500.000 diterima tunai, lalu dibayar Rp200.000.
        val hutang = db.hutangDao().tambah(
            Hutang(arah = ArahHutang.HUTANG, pihak = "Contoh", pokok = 500_000, dibuatUtc = kini)
        )
        db.hutangDao().tambahJadwal(
            listOf(JadwalHutang(hutangId = hutang, urutan = 1, jatuhTempo = hariIni, nominal = 500_000))
        )
        db.transaksiDao().tambah(
            Transaksi(
                jenis = JenisTransaksi.HUTANG_MASUK, nominal = 500_000, dompetId = tunai, hutangId = hutang,
                waktuUtc = kini, tanggalLokal = hariIni,
            )
        )
        db.transaksiDao().tambah(
            Transaksi(
                jenis = JenisTransaksi.HUTANG_KELUAR, nominal = 200_000, dompetId = tunai, hutangId = hutang,
                waktuUtc = kini, tanggalLokal = hariIni,
            )
        )
    }
}
