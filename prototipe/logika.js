// Aturan bisnis PRD tanpa tampilan. Saldo, jatah, dan sisa hutang selalu dihitung dari transaksi.
// Uji: node logika.js

const HARI = 86400000;
const keUtc = (iso) => Date.parse(iso + 'T00:00:00Z');
const dariUtc = (ms) => new Date(ms).toISOString().slice(0, 10);
const geser = (iso, n) => dariUtc(keUtc(iso) + n * HARI);
const selisihHari = (a, b) => Math.round((keUtc(b) - keUtc(a)) / HARI);
const akhirBulan = (th, bl) => new Date(Date.UTC(th, bl + 1, 0)).getUTCDate();
const tanggalSah = (iso) => /^\d{4}-\d\d-\d\d$/.test(iso || '') && !Number.isNaN(keUtc(iso)) && dariUtc(keUtc(iso)) === iso;

/** Bulan lain dengan tanggal yang sama. Tanggal 31 memakai hari terakhir di bulan yang lebih pendek. */
function tambahBulan(iso, n, tanggal = +iso.slice(8)) {
  const awal = new Date(Date.UTC(+iso.slice(0, 4), +iso.slice(5, 7) - 1 + n, 1));
  const th = awal.getUTCFullYear(), bl = awal.getUTCMonth();
  return dariUtc(Date.UTC(th, bl, Math.min(tanggal, akhirBulan(th, bl))));
}

function periode(iso, gajian) {
  const bulanIni = tambahBulan(iso, 0, gajian);
  const awal = iso >= bulanIni ? bulanIni : tambahBulan(iso, -1, gajian);
  return { awal, akhir: geser(tambahBulan(awal, 1, gajian), -1) };
}

const angka = (n) => Math.abs(n).toString().replace(/\B(?=(\d{3})+$)/g, '.');
const rupiah = (n) => (n < 0 ? '\u2212' : '') + 'Rp' + angka(n);

/** "25000+12500×2" → { nilai: 50000 } atau { galat: "..." }. Kali dan bagi lebih dulu. */
function hitung(teks) {
  const bagian = teks.replace(/[+\u2212×÷]+$/, '').match(/\d+|[+\u2212×÷]/g) || [];
  if (!bagian.length) return { nilai: 0 };
  const suku = [+bagian[0]];
  for (let i = 1; i < bagian.length; i += 2) {
    const op = bagian[i], n = +bagian[i + 1];
    if (op === '×') suku.push(suku.pop() * n);
    else if (op === '÷') {
      if (n === 0) return { galat: 'Tidak bisa dibagi nol.' };
      suku.push(suku.pop() / n);
    } else suku.push(op === '+' ? n : -n);
  }
  const nilai = Math.round(suku.reduce((a, b) => a + b, 0));
  return nilai > 999999999999 ? { galat: 'Nominal terlalu besar.' } : { nilai };
}

const aktif = (S) => S.transaksi.filter((t) => !t.dihapus);
const kategori = (S, id) => S.kategori.find((k) => k.id === id);
const jumlah = (daftar) => daftar.reduce((a, t) => a + t.nominal, 0);

/** Berapa transaksi ini mengubah saldo satu dompet. */
function pengaruh(t, dompetId) {
  if (t.jenis === 'MUTASI') return (t.tujuan === dompetId ? t.nominal : 0) - (t.dompet === dompetId ? t.nominal : 0);
  if (t.dompet !== dompetId) return 0;
  return ['MASUK', 'HUTANG_MASUK', 'PENYESUAIAN_TAMBAH'].includes(t.jenis) ? t.nominal : -t.nominal;
}
const saldo = (S, id) => S.dompet.find((d) => d.id === id).saldoAwal + aktif(S).reduce((a, t) => a + pengaruh(t, id), 0);
const totalUang = (S) => S.dompet.filter((d) => !d.arsip).reduce((a, d) => a + saldo(S, d.id), 0);

const antara = (S, awal, akhir) => aktif(S).filter((t) => t.tanggal >= awal && t.tanggal <= akhir);
const keluarHarian = (S, awal, akhir) =>
  jumlah(antara(S, awal, akhir).filter((t) => t.jenis === 'KELUAR' && kategori(S, t.kategori).sifat === 'HARIAN'));

/** Budget yang berlaku di suatu periode. Perubahan baru tidak menyentuh periode lama. */
function budget(S, kategoriId, awalPeriode) {
  const cocok = S.budget.filter((b) => b.kategori === kategoriId && b.mulai <= awalPeriode);
  return cocok.length ? cocok.reduce((a, b) => (b.mulai >= a.mulai ? b : a)).nominal : 0;
}
const budgetTetap = (S, awal) =>
  S.kategori.filter((k) => k.sifat === 'TETAP').reduce((a, k) => a + budget(S, k.id, awal), 0);

function jatah(S, iso) {
  const p = periode(iso, S.atur.gajian);
  const total = budget(S, null, p.awal);
  const bulanan = total - budgetTetap(S, p.awal);
  const sebelum = keluarHarian(S, p.awal, geser(iso, -1));
  const hariIni = keluarHarian(S, iso, iso);
  const sisaHari = selisihHari(iso, p.akhir) + 1;
  const sisa = bulanan - sebelum;
  const nominal = S.atur.jatahTetap || Math.floor(Math.max(0, sisa) / sisaHari);
  return {
    ...p, total, bulanan, sebelum, hariIni, sisaHari, nominal,
    hariKe: selisihHari(p.awal, iso) + 1,
    tersisa: nominal - hariIni,
    jebol: Math.max(0, -(sisa - hariIni)),
    persen: nominal > 0 ? (hariIni / nominal) * 100 : hariIni > 0 ? Infinity : 0,
  };
}

/** KUNING mulai dari ambang, MERAH lewat 100%. */
const tingkat = (persen, ambang) => (persen > 100 ? 'MERAH' : persen >= ambang ? 'KUNING' : null);

function daftarAlert(S, iso) {
  const j = jatah(S, iso), hasil = [];
  if (!j.total) return hasil;
  const keluar = antara(S, j.awal, j.akhir).filter((t) => t.jenis === 'KELUAR');
  const tambah = (sumber, periodeAlert, nama, pakai, batas, hanyaMerah) => {
    const persen = batas > 0 ? (pakai / batas) * 100 : pakai > 0 ? Infinity : 0;
    const t = tingkat(persen, S.atur.ambang);
    if (t && !(hanyaMerah && t === 'KUNING')) hasil.push({ sumber, periode: periodeAlert, tingkat: t, nama, pakai, batas, persen });
  };
  tambah('harian', iso, 'Jatah hari ini', j.hariIni, j.nominal);
  tambah('bulanan', j.awal, 'Budget bulanan', jumlah(keluar), j.total);
  for (const k of S.kategori) {
    const batas = budget(S, k.id, j.awal);
    // Sewa yang dibayar pas 100% itu normal, jadi kategori tetap hanya punya alert merah.
    if (batas) tambah('kategori:' + k.id, j.awal, k.nama, jumlah(keluar.filter((t) => t.kategori === k.id)), batas, k.sifat === 'TETAP');
  }
  return hasil;
}

/** Alert yang belum pernah muncul. Tiap tingkat satu kali per budget per periode. */
function alertBaru(S, iso) {
  return daftarAlert(S, iso).filter((a) => {
    const kunci = [a.sumber, a.periode, a.tingkat].join('|');
    if (S.alert.includes(kunci)) return false;
    S.alert.push(kunci);
    if (a.tingkat === 'MERAH') S.alert.push([a.sumber, a.periode, 'KUNING'].join('|'));
    return true;
  });
}

/** Sisa pembagian ditaruh di cicilan terakhir. */
function bagiCicilan(pokok, kali) {
  const satu = Math.floor(pokok / kali);
  return Array.from({ length: kali }, (_, i) => (i < kali - 1 ? satu : pokok - satu * (kali - 1)));
}

function hutang(S, h) {
  const bayar = aktif(S).filter((t) => t.hutang === h.id && t.jenis === (h.arah === 'HUTANG' ? 'HUTANG_KELUAR' : 'HUTANG_MASUK'));
  const dibayar = jumlah(bayar);
  let kantong = dibayar;
  const jadwal = h.jadwal.map((j) => {
    const masuk = Math.min(kantong, j.nominal);
    kantong -= masuk;
    return { ...j, dibayar: masuk, sisa: j.nominal - masuk };
  });
  const berikut = jadwal.find((j) => j.sisa > 0);
  return { ...h, dibayar, sisa: h.pokok - dibayar, jadwal, berikut };
}
const hutangTerdekat = (S) =>
  S.hutang.map((h) => hutang(S, h)).filter((h) => h.arah === 'HUTANG' && h.sisa > 0)
    .sort((a, b) => a.berikut.tempo.localeCompare(b.berikut.tempo))[0];

/** H-3, H-1, hari H, lalu tiap hari sampai telat 7 hari. */
function pengingat(S, iso) {
  return S.hutang.map((h) => hutang(S, h)).filter((h) => h.berikut).map((h) => ({ h, hari: selisihHari(iso, h.berikut.tempo) }))
    .filter(({ hari }) => [3, 1, 0].includes(hari) || (hari < 0 && hari >= -7));
}

function laporan(S, awal, akhir, dompetId) {
  const t = antara(S, awal, akhir).filter((x) => !dompetId || x.dompet === dompetId || x.tujuan === dompetId);
  const per = (jenis) => t.filter((x) => x.jenis === jenis);
  const masuk = jumlah(per('MASUK')), keluar = jumlah(per('KELUAR'));
  const kelompok = (daftar) => Object.values(daftar.reduce((a, x) => {
    (a[x.kategori] ||= { kategori: x.kategori, nominal: 0, kali: 0 }).nominal += x.nominal;
    a[x.kategori].kali++;
    return a;
  }, {})).sort((a, b) => b.nominal - a.nominal);
  return {
    masuk, keluar, selisih: masuk - keluar, mutasi: jumlah(per('MUTASI')),
    penyesuaian: jumlah(per('PENYESUAIAN_TAMBAH')) - jumlah(per('PENYESUAIAN_KURANG')),
    keluarPer: kelompok(per('KELUAR')), masukPer: kelompok(per('MASUK')),
    harian: Array.from({ length: selisihHari(awal, akhir) + 1 }, (_, i) => {
      const tanggal = geser(awal, i);
      return { tanggal, nominal: jumlah(per('KELUAR').filter((x) => x.tanggal === tanggal && kategori(S, x.kategori).sifat === 'HARIAN')) };
    }),
  };
}

// ---------- Data contoh ----------

let urut = 1000;
const idBaru = () => ++urut;
const setelIdMinimal = (S) => {
  for (const d of [S.dompet, S.kategori, S.transaksi, S.hutang]) for (const x of d) urut = Math.max(urut, x.id);
};

function dataKosong(hariIni) {
  const k = (id, nama, arah, sifat) => ({ id, nama, arah, sifat, arsip: false });
  return {
    hariIni, dompet: [], transaksi: [], budget: [], hutang: [], alert: [], log: [],
    kategori: [
      k(1, 'Makan dan minum', 'KELUAR', 'HARIAN'), k(2, 'Transportasi', 'KELUAR', 'HARIAN'),
      k(3, 'Belanja harian', 'KELUAR', 'HARIAN'), k(4, 'Kesehatan', 'KELUAR', 'HARIAN'),
      k(5, 'Hiburan', 'KELUAR', 'HARIAN'), k(6, 'Lain-lain', 'KELUAR', 'HARIAN'),
      k(7, 'Biaya admin', 'KELUAR', 'HARIAN'), k(8, 'Bunga dan denda', 'KELUAR', 'HARIAN'),
      k(9, 'Sewa rumah', 'KELUAR', 'TETAP'), k(10, 'Listrik dan air', 'KELUAR', 'TETAP'),
      k(11, 'Internet dan pulsa', 'KELUAR', 'TETAP'),
      k(12, 'Gaji', 'MASUK'), k(13, 'Bonus', 'MASUK'), k(14, 'Lain-lain', 'MASUK'),
    ],
    atur: { gajian: 25, jatahTetap: 0, ambang: 80, sensor: false, backupTerakhir: null },
  };
}

/** Hari ke-11 dari periode 30 hari, persis contoh di bagian Budget harian. */
function dataContoh() {
  const S = dataKosong('2026-12-05');
  const T = 1, B = 2, D = 3;
  S.dompet = [
    { id: T, nama: 'Tunai', jenis: 'TUNAI', saldoAwal: 0, arsip: false },
    { id: B, nama: 'Bank', jenis: 'BANK', saldoAwal: 0, arsip: false },
    { id: D, nama: 'Dompet digital', jenis: 'DIGITAL', saldoAwal: 0, arsip: false },
  ];
  const x = (jenis, tanggal, dompet, nominal, lain) => S.transaksi.push({ id: idBaru(), jenis, tanggal, dompet, nominal, catatan: '', nota: [], ...lain });
  const keluar = (tanggal, dompet, kat, ribu, lain) => x('KELUAR', tanggal, dompet, ribu * 1000, { kategori: kat, ...lain });

  // Periode lalu: 25 Oktober–24 November
  x('MASUK', '2026-10-25', B, 3400000, { kategori: 12 });
  keluar('2026-10-26', B, 9, 1300); keluar('2026-10-27', B, 10, 372); keluar('2026-10-27', B, 11, 300);
  x('MUTASI', '2026-10-26', B, 800000, { tujuan: T, catatan: 'Tarik tunai' });
  x('MUTASI', '2026-10-28', B, 400000, { tujuan: D, catatan: 'Isi saldo' });
  [[26, 85], [29, 140], [31, 92]].forEach(([h, r]) => keluar(`2026-10-${h}`, T, 1, r));
  [['02', 110], ['06', 135], ['11', 128], ['17', 142], ['22', 96]].forEach(([h, r]) => keluar(`2026-11-${h}`, T, 1, r));
  [['03', 60], ['09', 75], ['16', 65], ['23', 70]].forEach(([h, r]) => keluar(`2026-11-${h}`, D, 2, r));
  [['01', 215], ['12', 198], ['20', 242]].forEach(([h, r]) => keluar(`2026-11-${h}`, B, 3, r));
  keluar('2026-11-14', D, 5, 120, { catatan: 'Bioskop' });

  // Periode ini: 25 November–24 Desember. Harian Rp1.200.000, tetap Rp2.000.000, mutasi Rp1.000.000.
  x('MASUK', '2026-11-25', B, 5000000, { kategori: 12 });
  x('MUTASI', '2026-11-25', B, 800000, { tujuan: T, catatan: 'Tarik tunai' });
  x('MUTASI', '2026-11-25', B, 200000, { tujuan: D, catatan: 'Isi saldo' });
  keluar('2026-11-26', B, 9, 1300); keluar('2026-11-27', B, 10, 400); keluar('2026-11-27', B, 11, 300);
  keluar('2026-11-25', T, 1, 35); keluar('2026-11-25', D, 2, 20);
  keluar('2026-11-26', T, 1, 42); keluar('2026-11-26', B, 3, 128);
  keluar('2026-11-27', T, 1, 38); keluar('2026-11-27', D, 2, 25);
  keluar('2026-11-28', D, 5, 100, { catatan: 'Tiket konser' }); keluar('2026-11-28', T, 1, 65);
  keluar('2026-11-29', B, 3, 146);
  keluar('2026-11-30', T, 1, 33); keluar('2026-11-30', D, 2, 20);
  keluar('2026-12-01', T, 1, 45); keluar('2026-12-01', T, 4, 120, { catatan: 'Obat demam', takTerduga: true });
  keluar('2026-12-02', T, 1, 36); keluar('2026-12-02', D, 2, 25);
  keluar('2026-12-03', T, 1, 40); keluar('2026-12-03', T, 6, 75, { catatan: 'Kado teman' });
  keluar('2026-12-04', T, 1, 52, { catatan: 'Makan siang berdua' }); keluar('2026-12-04', B, 3, 155);

  const pinjam = (id, arah, pihak, pokok, tanggal, dompet, jadwal, catatan) => {
    S.hutang.push({ id, arah, pihak, pokok, catatan, dibuat: tanggal, jadwal });
    x(arah === 'HUTANG' ? 'HUTANG_MASUK' : 'HUTANG_KELUAR', tanggal, dompet, pokok, { hutang: id });
  };
  pinjam(501, 'HUTANG', 'Raka', 500000, '2026-11-10', T, [{ urutan: 1, tempo: '2026-12-08', nominal: 500000 }], 'Servis motor');
  pinjam(502, 'HUTANG', 'Koperasi kantor', 1200000, '2026-10-31', B,
    bagiCicilan(1200000, 3).map((nominal, i) => ({ urutan: i + 1, tempo: tambahBulan('2026-11-30', i, 31), nominal })), 'Cicilan 3 kali');
  x('HUTANG_KELUAR', '2026-11-30', B, 400000, { hutang: 502 });
  pinjam(503, 'PIUTANG', 'Sinta', 150000, '2026-11-20', T, [{ urutan: 1, tempo: '2026-12-12', nominal: 150000 }], '');

  const b = (kat, nominal) => S.budget.push({ kategori: kat, nominal, mulai: '2026-10-25' });
  b(null, 5000000); b(9, 1300000); b(10, 400000); b(11, 300000);
  b(1, 1200000); b(2, 400000); b(3, 900000); b(5, 300000);

  // Saldo awal dihitung mundur supaya saldo hari ini sama dengan contoh PRD.
  [[T, 500000], [B, 2000000], [D, 50000]].forEach(([id, target]) => { S.dompet[id - 1].saldoAwal = target - saldo(S, id); });
  S.atur.backupTerakhir = '2026-11-26';
  S.log = [{ w: '2026-11-26 20:14', aksi: 'Backup', isi: 'Backup dibuat' }, { w: '2026-11-10 09:02', aksi: 'Tambah', isi: 'Hutang baru' }];
  alertBaru(S, S.hariIni);
  setelIdMinimal(S);
  return S;
}

// ---------- Uji: semua contoh angka di PRD ----------

function ujiPRD() {
  const hasil = [];
  const cek = (nama, dapat, harap) => hasil.push({ nama, dapat: String(dapat), harap: String(harap), lulus: dapat === harap });
  const catat = (S, t) => { const b = { id: idBaru(), tanggal: S.hariIni, nota: [], ...t }; S.transaksi.push(b); return b; };

  let S = dataContoh();
  cek('Total uang data contoh', totalUang(S), 2550000);
  cek('Budget harian sebulan', jatah(S, S.hariIni).bulanan, 3000000);
  cek('Jatah hari ke-11', jatah(S, S.hariIni).nominal, 90000);
  const b = catat(S, { jenis: 'KELUAR', dompet: 1, kategori: 3, nominal: 75000 });
  cek('Belanja Rp75.000 = 83%', Math.floor(jatah(S, S.hariIni).persen), 83);
  cek('Alert kuning, satu kali', alertBaru(S, S.hariIni).map((a) => a.sumber + a.tingkat).join() + alertBaru(S, S.hariIni).length, 'harianKUNING0');
  b.nominal = 95000;
  cek('Belanja Rp95.000 lewat', -jatah(S, S.hariIni).tersisa, 5000);
  cek('Alert merah', alertBaru(S, S.hariIni).map((a) => a.sumber + a.tingkat).join(), 'harianMERAH');
  cek('Jatah hari ke-12', jatah(S, '2026-12-06').nominal, 89736);

  S = dataContoh();
  catat(S, { jenis: 'KELUAR', dompet: 1, kategori: 1, nominal: 25000 });
  cek('Makan Rp25.000 dari tunai', saldo(S, 1), 475000);
  cek('Laporan hari ini bertambah', laporan(S, S.hariIni, S.hariIni).keluar, 25000);

  S = dataContoh();
  let l = laporan(S, '2026-11-25', '2026-12-24');
  cek('Laporan: selisih', [l.masuk, l.keluar, l.mutasi, l.selisih].join(), '5000000,3200000,1000000,1800000');
  const m = catat(S, { jenis: 'MUTASI', dompet: 2, tujuan: 3, nominal: 100000 });
  catat(S, { jenis: 'KELUAR', dompet: 2, kategori: 7, nominal: 1000, induk: m.id });
  cek('Mutasi: bank, digital, total', [saldo(S, 2), saldo(S, 3), totalUang(S)].join(), '1899000,150000,2549000');

  S = dataContoh();
  l = laporan(S, S.hariIni, S.hariIni);
  catat(S, { jenis: 'HUTANG_KELUAR', dompet: 1, hutang: 501, nominal: 200000 });
  cek('Sisa hutang', hutang(S, S.hutang[0]).sisa, 300000);
  cek('Bayar pokok bukan pengeluaran', laporan(S, S.hariIni, S.hariIni).keluar, l.keluar);
  cek('Pengingat 3 hari sebelumnya', pengingat(S, S.hariIni).map((p) => p.h.pihak + p.hari).join(), 'Raka3');

  cek('Cicilan Rp1.000.000 × 3', bagiCicilan(1000000, 3).join(), '333333,333333,333334');
  cek('Kalkulator', hitung('25000+12500×2').nilai, 50000);
  cek('Bagi nol', hitung('5000÷0').galat, 'Tidak bisa dibagi nol.');
  const p = periode('2027-02-03', 25);
  cek('Periode gajian 25', p.awal + ' ' + p.akhir + ' ' + (selisihHari(p.awal, p.akhir) + 1), '2027-01-25 2027-02-24 31');
  cek('Gajian 31 di Februari', periode('2027-02-28', 31).awal, '2027-02-28');
  cek('Tempo 31 di bulan pendek', S.hutang[1].jadwal.map((j) => j.tempo).join(), '2026-11-30,2026-12-31,2027-01-31');

  S = dataContoh();
  catat(S, { jenis: 'KELUAR', dompet: 2, kategori: 5, nominal: 1900000, tanggal: '2026-12-04' });
  cek('Budget habis: jatah 0, lebih Rp100.000', [jatah(S, S.hariIni).nominal, jatah(S, S.hariIni).jebol].join(), '0,100000');
  return hasil;
}

if (typeof module !== 'undefined') {
  module.exports = { ujiPRD, dataContoh, saldo };
  if (require.main === module) {
    const h = ujiPRD();
    h.filter((x) => !x.lulus).forEach((x) => console.error(`GAGAL ${x.nama}: dapat ${x.dapat}, harusnya ${x.harap}`));
    console.log(`${h.filter((x) => x.lulus).length} dari ${h.length} lulus`);
    process.exitCode = h.every((x) => x.lulus) ? 0 : 1;
  }
}
