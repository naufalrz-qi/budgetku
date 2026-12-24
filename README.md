# Budgetku

Aplikasi pencatat uang pribadi untuk Android. Semua data tersimpan di HP, tanpa internet.

Status: **Fase 4, langkah 1**. Yang sudah ada: database lengkap, data contoh, PIN, sidik jari, kode pemulihan, serta layar dompet, kategori, pemasukan, dan pengeluaran (catat, ubah, hapus, pulihkan, cari).

Belum ada: kalkulator di keypad, pindah uang, cocokkan saldo, budget, hutang, laporan, foto nota, sensor nominal, dan backup.

**Belum pernah dicoba di HP asli.** Layarnya baru diuji lewat simulasi di komputer.

## Membuka proyek pertama kali

1. Pasang atau perbarui **Android Studio** ke versi stabil terbaru.
2. Unduh atau `git clone` proyek ini ke lokasi yang pendek dan tanpa spasi, misalnya `C:\proyek\budgetku`.
3. Di Android Studio pilih **Open**, lalu pilih folder `budgetku`.
4. Tunggu "Gradle sync" selesai. Pertama kali butuh internet karena mengunduh semua komponen. Kalau ditawari memasang SDK, terima.

## Menjalankan di HP

1. Di HP: buka **Setelan > Tentang ponsel**, ketuk **Nomor build** 7 kali, lalu aktifkan **USB debugging** di Opsi pengembang.
2. Sambungkan HP dengan kabel dan izinkan komputernya.
3. Pilih HP itu di bagian atas Android Studio, lalu tekan tombol **Run**.

Versi yang terpasang lewat Run adalah versi uji. Isinya data contoh, dan harus menampilkan:

| Dompet | Saldo |
| --- | --- |
| Tunai | Rp775.000 |
| Bank | Rp1.899.000 |
| Dompet digital | Rp150.000 |
| **Total uang** | **Rp2.824.000** |

## Menjalankan test

Buka tab **Terminal** di Android Studio.

```
.\gradlew testDebugUnitTest
.\gradlew connectedDebugAndroidTest
```

Perintah pertama berjalan di komputer dan menguji aturan PIN, kalkulator, periode, jatah, cicilan, kunci tombol simpan, dan teks di layar. Perintah kedua butuh HP tersambung dan menguji database: saldo, mutasi, budget, hutang, dan laporan.

## Menyimpan ke Git

```
git add .
git commit -m "Tulis perubahannya di sini"
git push
```

Folder `app/schemas` juga harus di-commit, karena menjadi acuan setiap kali tabel diubah.

## Memasang versi asli

Versi asli berisi data kosong dan memblokir tangkapan layar. Versi ini butuh tanda tangan digital milikmu.

1. Pilih menu **Build > Generate Signed App Bundle or APK > APK > Create new**.
2. Simpan sebagai `kunci-budgetku.jks` di folder proyek ini, dengan alias `budgetku`.
3. Salin `rahasia.contoh.properties` menjadi `rahasia.properties`, lalu isi password-nya.
4. Buka panel **Build Variants**, ubah `debug` menjadi `release`, lalu tekan **Run**.

**Simpan salinan `kunci-budgetku.jks` dan password-nya di luar komputer ini.** Kalau hilang, aplikasi tidak bisa diperbarui tanpa dihapus dulu, dan data di dalamnya ikut terhapus.

## Isi folder

| Folder | Isi |
| --- | --- |
| `app/src/main/java/id/budgetku/inti` | Aturan yang tidak butuh Android: PIN, hash, format rupiah, kalkulator, periode, jatah, cicilan |
| `app/src/main/java/id/budgetku/data` | Tabel, query, data awal, dan `BukuKas`: satu-satunya pintu untuk mengubah data |
| `app/src/main/java/id/budgetku/layar` | Tampilan dan logika tiap layar |
| `app/src/test` | Test yang berjalan di komputer |
| `app/src/androidTest` | Test yang berjalan di HP |
| `gradle/libs.versions.toml` | Semua nomor versi |

## Fase 3 selesai kalau

- [ ] Kedua perintah test lulus
- [ ] Saldo di versi uji sama dengan tabel di atas
- [ ] PIN salah 5 kali memunculkan "Coba lagi dalam 30 detik."
- [ ] Lupa PIN bisa diatasi dengan kode pemulihan
- [ ] Aplikasi terkunci lagi setelah 1 menit ditinggal
- [ ] Versi asli terpasang di HP dan bisa dibuka
- [ ] Semua file sudah masuk Git, kecuali `rahasia.properties` dan `kunci-budgetku.jks`
