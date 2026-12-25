package id.budgetku.layar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.budgetku.inti.KodePemulihan
import id.budgetku.inti.PANJANG_PIN

/** @param onTutup hanya terisi saat ganti PIN dari Pengaturan, karena layar kunci sendiri tidak bisa ditutup. */
@Composable
fun LayarKunci(
    keadaan: KeadaanKunci,
    bisaSidikJari: Boolean,
    onKetik: (Char) -> Unit,
    onHapus: () -> Unit,
    onSidikJari: () -> Unit,
    onLupaPin: () -> Unit,
    onUbahKode: (String) -> Unit,
    onKirimKode: () -> Unit,
    onSalinKode: () -> Unit,
    onSimpanKode: () -> Unit,
    onBagikanKode: () -> Unit,
    onKodeTersimpan: () -> Unit,
    onKembali: () -> Unit,
    onTutup: (() -> Unit)? = null,
) {
    Scaffold(topBar = { if (onTutup != null) BarJudul("Ganti PIN", onTutup) }) { batas ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(batas)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = if (onTutup == null) 48.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (keadaan.langkah) {
                // Hanya sekejap, jadi sengaja kosong supaya layarnya tidak berkedip.
                Langkah.MEMUAT -> Unit
                Langkah.PIN_BARU -> IsianPin(
                    judul = if (onTutup == null) "Buat PIN" else "Buat PIN baru",
                    penjelasan = "$PANJANG_PIN angka, diminta setiap kali aplikasi dibuka.",
                    keadaan = keadaan, onKetik = onKetik, onHapus = onHapus,
                )
                Langkah.ULANGI_PIN -> IsianPin(
                    judul = "Ulangi PIN",
                    penjelasan = "Ketik PIN yang sama sekali lagi.",
                    keadaan = keadaan, onKetik = onKetik, onHapus = onHapus,
                )
                Langkah.CATAT_KODE -> CatatKode(keadaan, onSalinKode, onSimpanKode, onBagikanKode, onKodeTersimpan)
                Langkah.MASUK_PIN -> {
                    // Sidik jari langsung diminta satu kali saat layar ini muncul.
                    LaunchedEffect(Unit) { if (bisaSidikJari) onSidikJari() }
                    IsianPin(
                        judul = if (onTutup == null) "Masukkan PIN" else "Masukkan PIN lama",
                        penjelasan = null,
                        keadaan = keadaan, onKetik = onKetik, onHapus = onHapus,
                    )
                    Spacer(Modifier.height(16.dp))
                    if (bisaSidikJari) {
                        TextButton(onClick = onSidikJari, enabled = !keadaan.sibuk) { Text("Pakai sidik jari") }
                    }
                    TextButton(onClick = onLupaPin, enabled = !keadaan.sibuk) { Text("Lupa PIN") }
                }
                Langkah.MASUK_KODE -> MasukKode(keadaan, onUbahKode, onKirimKode, onKembali)
            }
        }
    }
}

@Composable
private fun Judul(judul: String, penjelasan: String?) {
    Text(judul, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    if (penjelasan != null) {
        Spacer(Modifier.height(8.dp))
        Text(
            penjelasan,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
    }
}

/** Tingginya tetap, supaya tombol angka tidak bergeser saat pesan muncul. */
@Composable
private fun Pesan(keadaan: KeadaanKunci) {
    val teks = if (keadaan.tungguDetik > 0) "Coba lagi dalam ${keadaan.tungguDetik} detik." else keadaan.pesan
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        if (teks != null) {
            Text(
                teks,
                style = MaterialTheme.typography.bodyMedium,
                color = if (keadaan.baik) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun IsianPin(
    judul: String,
    penjelasan: String?,
    keadaan: KeadaanKunci,
    onKetik: (Char) -> Unit,
    onHapus: () -> Unit,
) {
    Judul(judul, penjelasan)
    Spacer(Modifier.height(32.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.semantics {
            contentDescription = "${keadaan.isi.length} dari $PANJANG_PIN angka terisi"
        },
    ) {
        repeat(PANJANG_PIN) { ke ->
            val warna = if (ke < keadaan.isi.length) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainerHighest
            Box(Modifier.size(14.dp).background(warna, CircleShape))
        }
    }
    Spacer(Modifier.height(16.dp))
    Pesan(keadaan)
    Spacer(Modifier.height(8.dp))

    val aktif = !keadaan.sibuk && keadaan.tungguDetik == 0L
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("123", "456", "789").forEach { baris ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                baris.forEach { TombolAngka(it, aktif, onKetik) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Spacer(Modifier.size(76.dp))
            TombolAngka('0', aktif, onKetik)
            IconButton(onHapus, Modifier.size(76.dp), enabled = aktif && keadaan.isi.isNotEmpty()) {
                Icon(Ikon.HapusAngka, contentDescription = "Hapus")
            }
        }
    }
}

@Composable
private fun TombolAngka(angka: Char, aktif: Boolean, onKetik: (Char) -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(aktif, role = Role.Button) { onKetik(angka) },
    ) {
        Text(
            angka.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = if (aktif) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun CatatKode(
    keadaan: KeadaanKunci, onSalin: () -> Unit, onSimpan: () -> Unit, onBagikan: () -> Unit, onKodeTersimpan: () -> Unit,
) {
    var sudahDicatat by rememberSaveable { mutableStateOf(false) }

    Judul(
        judul = "Simpan kode pemulihan",
        penjelasan = "Dipakai kalau kamu lupa PIN. Kodenya cuma muncul sekali, jadi simpan di tempat yang hanya bisa kamu buka.",
    )
    Spacer(Modifier.height(24.dp))
    Kartu {
        Text(
            KodePemulihan.tampil(keadaan.kodeBaru),
            Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TombolKedua("Salin", Modifier.weight(1f), aktif = !keadaan.sibuk, onKlik = onSalin)
        TombolKedua("File .txt", Modifier.weight(1f), aktif = !keadaan.sibuk, onKlik = onSimpan)
        TombolKedua("Bagikan", Modifier.weight(1f), aktif = !keadaan.sibuk, onKlik = onBagikan)
    }
    Pesan(keadaan)
    Row(
        modifier = Modifier.clip(MaterialTheme.shapes.medium)
            .toggleable(sudahDicatat, enabled = !keadaan.sibuk, role = Role.Checkbox) { sudahDicatat = it }
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = sudahDicatat, onCheckedChange = null, enabled = !keadaan.sibuk)
        Text("Kode sudah aku simpan")
    }
    Spacer(Modifier.height(12.dp))
    TombolUtama(if (keadaan.sibuk) "Menyimpan..." else "Simpan PIN", aktif = sudahDicatat && !keadaan.sibuk, onKlik = onKodeTersimpan)
}

@Composable
private fun MasukKode(
    keadaan: KeadaanKunci,
    onUbahKode: (String) -> Unit,
    onKirimKode: () -> Unit,
    onKembali: () -> Unit,
) {
    Judul(
        judul = "Masukkan kode pemulihan",
        penjelasan = "Kode ${KodePemulihan.PANJANG} karakter yang kamu catat saat membuat PIN.",
    )
    Spacer(Modifier.height(24.dp))
    IsianTeks("Kode pemulihan", keadaan.isi, panjangMaksimal = 40, onUbahKode)
    Pesan(keadaan)
    TombolUtama("Periksa kode", aktif = !keadaan.sibuk && keadaan.tungguDetik == 0L, onKlik = onKirimKode)
    TextButton(onClick = onKembali, enabled = !keadaan.sibuk) { Text("Kembali ke PIN") }
}
