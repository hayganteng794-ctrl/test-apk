
# NGEWED FREE

Aplikasi Android dengan fitur Muse AI Multi Clone dan Multi VPN.

## Fitur

- Muse AI Multi Clone.
- Membuka beberapa sesi clone secara terpisah.
- Multi VPN WireGuard.
- Import konfigurasi VPN `.conf`.
- Menyimpan beberapa profil VPN.
- Memilih profil VPN yang ingin digunakan.
- Menghubungkan dan memutuskan VPN.
- Penyimpanan konfigurasi VPN terenkripsi.

## Persyaratan

- Android 8.0 atau lebih baru.
- Koneksi internet.
- Konfigurasi WireGuard `.conf` milik sendiri untuk menggunakan VPN.

## Build APK melalui GitHub Actions

1. Buka tab **Actions**.
2. Pilih workflow **Build NGEWED FREE APK**.
3. Klik **Run workflow**.
4. Tunggu sampai proses build selesai.
5. Buka hasil workflow yang berhasil.
6. Cari bagian **Artifacts**.
7. Download `NGEWED-FREE-Release`.

## Signing APK

Aplikasi menggunakan signing key permanen yang disimpan secara terenkripsi di repository.

GitHub Secret yang diperlukan:

`SIGNING_PASSWORD`

Jangan menghapus file:

`signing/ngewed-release.jks.enc`

Jangan mengganti password signing setelah key dibuat.

## Catatan

- APK Release ditandatangani untuk instalasi dan pembaruan berikutnya.
- Jangan membuat signing key baru untuk setiap build.
- Simpan salinan konfigurasi VPN `.conf` secara terpisah.
- VPN membutuhkan server WireGuard yang aktif dan konfigurasi yang valid.

## Repository

NGEWED FREE — Android Project
