package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.budgetku.data.BahanRencana
import id.budgetku.data.KelompokKategori
import id.budgetku.data.TingkatAlert
import id.budgetku.inti.GayaRencana
import id.budgetku.inti.Kesiapan
import id.budgetku.inti.Perencana
import id.budgetku.inti.Temuan
import id.budgetku.inti.UsulanRencana

/**
 * Berapa yang harus disiapkan, kondisi sekarang, lalu usulan budget menurut gayanya.
 * Tidak menyimpan apa pun: [onPakai] membuka formulir budget yang sudah terisi, dan di sana masih bisa disesuaikan.
 */
@Composable
fun LayarRencana(
    bahan: BahanRencana,
    nama: Nama,
    onHutang: (Long) -> Unit,
    onPakai: (UsulanRencana) -> Unit,
    onKembali: () -> Unit,
) {
    // Diisi ulang kalau budget baru diterapkan dengan pemasukan atau gaya yang berbeda.
    var pemasukan by rememberSaveable(bahan.pemasukan) { mutableStateOf(bahan.pemasukan.takeIf { it > 0 }) }
    var gaya by rememberSaveable(bahan.setelan?.gaya) { mutableStateOf(bahan.setelan?.gaya ?: GayaRencana.MODERAT) }
    val adaCatatan = bahan.bulan > 0
    val usulan = remember(bahan, pemasukan, gaya) {
        pemasukan?.takeIf { it > 0 }?.let { Perencana.usulkan(gaya, it, bahan.biasa, adaCatatan, bahan.hutang, bahan.danaAda) }
    }
    val temuan = remember(bahan, pemasukan) {
        Perencana.analisis(
            pemasukan ?: 0, bahan.biasa, bahan.bulan, bahan.rata.takTerduga, bahan.hutang, bahan.danaAda, bahan.setelan?.total,
        )
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BarJudul("Rencana", onKembali)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            // Tanpa hutang, budget, dan catatan belanja, belum ada yang bisa dihitung.
            val lengkap = bahan.setelan != null || adaCatatan
            if (lengkap || bahan.kesiapan.total > 0) HarusDisiapkan(bahan.kesiapan, lengkap)
            SubJudul("Analisis")
            IsianUang("Pemasukan sebulan", pemasukan) { pemasukan = it }
            if (usulan == null) TeksRedup("Isi dulu, nanti analisis dan rencananya dihitung dari sini.", Modifier.padding(top = 8.dp))
            temuan.forEach { SatuTemuan(it) }
            if (usulan != null) {
                SubJudul("Pilih gaya rencana")
                Segmen(GayaRencana.entries.map { it to it.teks }, gaya, { gaya = it })
                TeksRedup(gaya.keterangan(adaHutang = bahan.hutang.isNotEmpty()), Modifier.padding(top = 8.dp, bottom = 12.dp))
                PembagianUang(usulan, bahan.danaAda)
                if (bahan.hutang.isNotEmpty()) PelunasanHutang(usulan, bahan, nama, onHutang)
                PenyesuaianBelanja(usulan, bahan, nama)
            }
        }
        if (usulan != null) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
                TombolUtama("Pakai rencana ini") { onPakai(usulan) }
            }
        }
    }
}

@Composable
private fun HarusDisiapkan(k: Kesiapan, lengkap: Boolean) {
    AngkaBesar("Harus siap sampai ${tanggalPendek(k.sampai)}", k.total, genting = k.sisa < 0 && k.total > 0)
    Column(Modifier.padding(top = 8.dp)) {
        RincianUang("Hutang jatuh tempo", k.hutang)
        if (lengkap) {
            RincianUang("Tagihan tetap yang belum dibayar", k.tagihan)
            RincianUang("Belanja harian", k.belanja)
        }
        RincianUang("Uangmu sekarang", k.uang)
    }
    when {
        k.total > 0 && k.sisa < 0 -> Peringatan("Masih kurang ${uang(-k.sisa)}.", genting = true)
        !lengkap -> TeksRedup("Tagihan dan belanja ikut dihitung setelah kamu memakai satu rencana.", Modifier.padding(top = 4.dp))
        else -> TeksRedup("Cukup, dan masih sisa ${uang(k.sisa)}.", Modifier.padding(top = 4.dp))
    }
}

@Composable
fun SatuTemuan(t: Temuan) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            t.tingkat != null -> IkonPeringatan(genting = t.tingkat == TingkatAlert.MERAH)
            t.info -> IkonBulat(Ikon.Riwayat, ukuran = 30.dp)
            else -> IkonBulat(Ikon.Centang, LocalWarna.current.masuk, 30.dp)
        }
        Column(Modifier.weight(1f)) {
            TeksNominal(t.judul)
            TeksRedup(sensor(t.isi))
            t.ukuran?.let { MeteranBatas(it, t.tingkat, Modifier.padding(top = 8.dp)) }
        }
    }
}

/** Seluruh pemasukan sebulan dibagi habis, jadi jumlah semua barisnya sama dengan pemasukan. */
@Composable
private fun PembagianUang(usulan: UsulanRencana, danaAda: Long) {
    val warna = LocalWarna.current
    val bagian = listOf(
        Triple("Kebutuhan", usulan.rencana.nominal(KelompokKategori.KEBUTUHAN), KelompokKategori.KEBUTUHAN.warna),
        Triple("Keinginan", usulan.rencana.nominal(KelompokKategori.KEINGINAN), KelompokKategori.KEINGINAN.warna),
        Triple("Bayar hutang", usulan.hutang, warna[Corak.UNGU]),
        Triple("Percepat hutang", usulan.percepat, warna[Corak.MERAH_MUDA]),
        Triple("Dana darurat", usulan.darurat, KelompokKategori.TABUNGAN.warna),
        Triple("Tabungan bebas", usulan.bebas, warna[Corak.KUNING]),
    ).filter { it.second > 0 }
    Kartu {
        BatangBagian(bagian.map { it.second.toFloat() to it.third })
        bagian.forEach { (nama, nominal, warnanya) ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { KunciWarna(warnanya, "$nama ${persen(nominal, usulan.rencana.pemasukan)}") }
                TeksNominal(uang(nominal))
            }
        }
    }
    if (usulan.kurang > 0) {
        Peringatan(
            "Pemasukan kurang ${uang(usulan.kurang)} sebulan untuk kebutuhan dan hutang. " +
                "Coba minta jadwal hutang yang lebih panjang, atau kurangi tagihan tetap.",
            genting = true,
        )
        return
    }
    val target = uang(usulan.targetDarurat)
    TeksRedup(
        when (val bulan = usulan.daruratPenuh) {
            0 -> "Dana darurat $target sudah tercukupi."
            null -> "Dana darurat $target belum bisa tercapai dengan rencana ini."
            else -> "Dana darurat $target tercapai dalam ${lamaBulan(bulan)}. Sekarang baru ada ${uang(danaAda)}."
        },
        Modifier.padding(top = 10.dp),
    )
}

/** Yang lunas lebih dulu ada di atas. */
@Composable
private fun PelunasanHutang(usulan: UsulanRencana, bahan: BahanRencana, nama: Nama, onHutang: (Long) -> Unit) {
    SubJudul("Pelunasan hutang")
    bahan.hutang.sortedBy { usulan.lunas[it.hutangId] ?: Int.MAX_VALUE }.forEach { h ->
        val keterangan = sensor(rincianLunas(usulan.setoranPertama[h.hutangId] ?: 0, h.bulan, usulan.lunas[h.hutangId]))
        Baris(nama.hutang[h.hutangId]?.pihak.orEmpty(), keterangan, { onHutang(h.hutangId) }) { TeksNominal(uang(h.sisa)) }
    }
    if (usulan.percepat > 0 && bahan.hutang.size > 1) {
        TeksRedup("Hutang dengan sisa paling kecil dilunasi dulu, lalu cicilannya dipakai untuk hutang berikutnya.")
    }
}

@Composable
private fun PenyesuaianBelanja(usulan: UsulanRencana, bahan: BahanRencana, nama: Nama) {
    SubJudul("Penyesuaian belanja")
    bahan.setelan?.takeIf { it.total != usulan.rencana.belanja }?.let {
        TeksRedup("Budget sebulan dari ${uang(it.total)} menjadi ${uang(usulan.rencana.belanja)}.", Modifier.padding(bottom = 4.dp))
    }
    if (bahan.bulan == 0) {
        TeksRedup("Belum ada catatan sebulan penuh, jadi pembagiannya memakai pola umum. Nanti menyesuaikan dengan kebiasaanmu.")
        return
    }
    // Selisih di bawah seribu hanya pembulatan.
    val turun = bahan.biasa.map { it to (usulan.perKategori[it.kategoriId] ?: 0) }
        .filter { (k, jadi) -> k.rata - jadi >= 1_000 }.sortedByDescending { (k, jadi) -> k.rata - jadi }
    if (turun.isEmpty()) TeksRedup("Belanjamu sudah muat, tidak ada yang perlu dikurangi.")
    turun.forEach { (k, jadi) ->
        val namanya = nama.kategori[k.kategoriId]?.nama.orEmpty()
        Baris(namanya, "Biasanya ${uang(k.rata)}, kurangi ${uang(k.rata - jadi)}", gaya = gayaKategori(namanya, k.kategoriId)) {
            TeksNominal(uang(jadi))
        }
    }
}

/** Untuk kalimat yang nominalnya sudah terlanjur ditulis di luar layar. */
@Composable
fun sensor(teks: String): String = if (LocalSensor.current) tutupNominal(teks) else teks
