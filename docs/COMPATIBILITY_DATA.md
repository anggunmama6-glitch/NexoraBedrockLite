# Data kompatibilitas (compat_db.json)

Berkas `app/src/main/assets/compat_db.json` sengaja **kosong** pada rilis sumber ini. Tidak ada klaim kompatibilitas yang
bisa diverifikasi dari lingkungan pengembangan (tanpa akses internet), dan Nexora tidak boleh mengarang data rilis Minecraft.

Akibatnya: Vibrant Visuals per versi selalu berstatus "belum terverifikasi" sampai entri bersumber ditambahkan atau pengguna
mengonfirmasi sendiri di halaman Kompatibel.

## Menambah entri (skema 2)
```json
{
  "schemaVersion": 2,
  "updatedOn": "YYYY-MM-DD",
  "entries": [
    {
      "versionPrefix": "1.21",
      "vibrantVisualsAvailable": true,
      "source": "https://... (catatan rilis resmi Mojang/Minecraft)",
      "verifiedOn": "YYYY-MM-DD",
      "note": "opsional"
    }
  ]
}
```
Aturan yang ditegakkan parser:
- `versionPrefix` hanya angka dan titik; cocok pada batas titik (`1.21` cocok `1.21.80`, bukan `1.210`); prefix terpanjang menang; tidak boleh duplikat.
- `vibrantVisualsAvailable` boleh `null`/dihilangkan (belum terverifikasi). Bila `true`/`false`, `source` (https) dan `verifiedOn` wajib; kalau tidak, seluruh berkas ditolak dan Nexora kembali ke "belum terverifikasi" untuk semua versi.
- Skema 1 lama dimigrasikan dengan membuang semua klaim (tanpa sumber), lalu jumlahnya dilaporkan.

## Skema 3 (0.5.0)
Skema 3 menambah `evidence` (ringkasan bukti, wajib untuk setiap klaim) dan `verifiedGameVersion` (versi persis yang diperiksa; harus berawalan `versionPrefix`).
Skema 1 dan 2 tetap terbaca; klaim skema 2 tanpa `evidence` menghasilkan INSUFFICIENT_EVIDENCE. Klaim negatif tidak diperluas ke versi lebih baru
dari `verifiedGameVersion`; klaim positif pada versi lebih baru ditandai "perlu diperiksa ulang". Bukti lebih tua dari 365 hari (dapat diatur) ditandai usang.
Sumber yang saling bertentangan menjatuhkan klaim ke UNKNOWN.

## Petunjuk belum terverifikasi
Halaman bantuan Mojang mencantumkan dukungan Vibrant Visuals per **keluarga GPU**, tanpa nomor versi game. Karena itu tidak ada entri per-versi yang bisa
diverifikasi, dan database tetap kosong. Ini hanya petunjuk untuk penelitian, bukan data.
