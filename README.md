<img src="logo.svg" alt="Logo Arunika Budget" width="96">

# Arunika Budget

Aplikasi pencatat uang pribadi untuk Android, oleh Arunika Solutions. Semua data tersimpan di HP, tanpa internet.

Dulu bernama Budgetku. Nama itu masih dipakai di dalam kode dan di akhiran file backup, supaya data dan backup lama tetap terbaca.

Status: **semua fitur versi 1.2 sudah ada**, tinggal diuji di HP.

- **Catat** pengeluaran, pemasukan, dan pindah uang dengan keypad kalkulator, catatan, dan foto nota. Butuh hitungan panjang? Buka kalkulator lengkapnya: kurung, persen, koma, dan riwayat
- **Dompet** dengan saldo otomatis, dan cocokkan saldo kalau angkanya beda dengan uang aslinya
- **Budget** sebulan yang dibagi jadi jatah per hari, dengan peringatan sebelum lewat
- **Rencana keuangan** konservatif, moderat, atau agresif: berapa uang yang harus siap sampai gajian, analisis kondisi keuangan, kapan tiap hutang lunas, target dana darurat, dan belanja mana yang perlu dikurangi. Usulannya masih bisa diatur sebelum diterapkan jadi budget
- **Hutang dan pinjaman**, sekali bayar atau dicicil, dengan pengingat sekitar pukul 09.00
- **Laporan** dalam tiga tab. Uang: per hari, minggu, bulan, atau rentang tanggal, dengan grafik masuk dan keluar, belanja harian dibanding jatah, kalender belanja, garis belanja yang menumpuk dibanding sebelumnya, porsi tiap kategori yang bisa diketuk untuk melihat transaksinya, dan kategori yang naik turun. Hutang: seberapa banyak yang sudah dibayar, setoran tiap bulan, dan kapan sisanya habis. Analisis: sorotan bulan ini, ke mana uangnya pergi, sisa uang tiap bulan, dan kesehatan keuangan
- **Backup** jadi satu file terkunci password, dan pulihkan di HP baru
- **Kunci** PIN dan sidik jari, kode pemulihan yang bisa disalin, disimpan jadi file `.txt`, atau dibagikan, serta tombol untuk menyembunyikan semua nominal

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

Perintah pertama berjalan di komputer dan menguji aturan PIN, kalkulator, periode, jatah, rencana keuangan, cicilan, kunci file backup, kunci tombol simpan, dan teks di layar. Perintah kedua butuh HP tersambung dan menguji database: saldo, mutasi, budget, hutang, laporan, serta backup dan pulihkan. Di dalamnya ada simulasi empat bulan pemakaian acak yang tiap harinya dicocokkan dengan hitungan terpisah.

## Menyimpan ke Git

```
git add .
git commit -m "Tulis perubahannya di sini"
git push
```

Folder `app/schemas` juga harus di-commit, karena menjadi acuan setiap kali tabel diubah.

## Memasang versi asli

Versi asli berisi data kosong dan memblokir tangkapan layar. Versi ini butuh tanda tangan digital milikmu.

1. Buka tab **Terminal** di Android Studio, lalu buat kuncinya. Kamu diminta membuat password dua kali, dan hurufnya memang tidak terlihat saat diketik. Pakai huruf dan angka saja, tanpa `\`.

   ```
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -keystore kunci-budgetku.jks -alias budgetku -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Budgetku"
   ```

2. Salin `rahasia.contoh.properties` menjadi `rahasia.properties`. Isi `storePassword` dan `keyPassword` dengan password yang sama seperti tadi.
3. Buat file pemasangnya. Hasilnya `app/build/outputs/apk/release/app-release.apk`.

   ```
   .\gradlew assembleRelease
   ```

4. Untuk memasang lewat kabel, buka panel **Build Variants**, ubah `debug` menjadi `release`, lalu tekan **Run**.

**Simpan salinan `kunci-budgetku.jks` dan password-nya di luar komputer ini.** Kalau hilang, aplikasi tidak bisa diperbarui tanpa dihapus dulu, dan data di dalamnya ikut terhapus.

### Pindah dari versi uji

Versi uji dan versi asli terpisah, jadi datanya tidak ikut pindah sendiri. Buat backup di versi uji, lalu pilih **Pulihkan dari backup** saat versi asli pertama kali dibuka. Data contoh di versi uji ikut terbawa. Kalau belum ada catatan sungguhan di sana, lebih baik mulai dari kosong.

## Isi folder

| Folder | Isi |
| --- | --- |
| `app/src/main/java/id/budgetku/inti` | Aturan yang tidak butuh Android: PIN, hash, format rupiah, kalkulator, periode, jatah, rencana keuangan, cicilan, kunci file backup |
| `app/src/main/java/id/budgetku/data` | Tabel, query, data awal, foto nota, backup, dan `BukuKas`: satu-satunya pintu untuk mengubah data |
| `app/src/main/java/id/budgetku/layar` | Tampilan dan logika tiap layar |
| `app/src/test` | Test yang berjalan di komputer |
| `app/src/androidTest` | Test yang berjalan di HP |
| `gradle/libs.versions.toml` | Semua nomor versi |

## Yang harus dicek di HP

- [ ] Kedua perintah test lulus
- [ ] Saldo di versi uji sama dengan tabel di atas
- [ ] PIN salah 5 kali memunculkan "Coba lagi dalam 30 detik."
- [ ] Kode pemulihan bisa disalin, disimpan jadi file `.txt`, dan dibagikan
- [ ] Lupa PIN bisa diatasi dengan kode pemulihan
- [ ] Aplikasi terkunci lagi setelah 1 menit ditinggal
- [ ] Mencatat satu pengeluaran selesai dalam 10 detik
- [ ] Foto nota dari kamera dan galeri tersimpan, dan tulisannya terbaca
- [ ] Rencana keuangan menampilkan angka yang masuk akal, dan setelah diterapkan budget di Beranda ikut berubah
- [ ] Pengingat hutang muncul sekitar pukul 09.00, dan membuka hutangnya saat diketuk
- [ ] Backup ke Google Drive atau laptop bisa dipulihkan lagi
- [ ] Versi asli terpasang di HP, bisa dibuka, dan dimulai dari kosong
- [ ] Di versi asli, tangkapan layar ditolak dan isinya tidak terlihat di daftar aplikasi terbuka
- [ ] Semua file sudah masuk Git, kecuali `rahasia.properties` dan `kunci-budgetku.jks`
