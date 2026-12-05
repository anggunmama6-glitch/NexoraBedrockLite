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
