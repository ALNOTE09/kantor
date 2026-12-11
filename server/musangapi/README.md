# Gateway MusangAPI / GemuseAPI — komponen koneksi v3

Folder ini berisi **dokumentasi dan rujukan saja** — kode gateway tidak
disalin ke repo ini. Pasang gateway langsung dari repo resminya supaya
selalu versi terbaru dan tidak ada kode pihak ketiga yang terselip di
repo kantor.

- Repo resmi: **https://github.com/Gebang-Studio/MusangAPI**
- Pembuat: Gebang Studio (fork dari muse2api)
- Lisensi: **MIT** (lihat file LICENSE di repo resmi — atribusi
  dipertahankan ke Gebang Studio dan muse2api)
- Versi yang dicek untuk v3: commit `eb894bdaa2217857d5625eeee08dd04327d6815f`
  (2026-12-11)

## Apa itu

MusangAPI (nama produk di README-nya: GemuseAPI) mengubah akun web
muse.ai menjadi API yang kompatibel OpenAI. Aplikasi Kantor Virtual v3
memanggil gateway ini lewat endpoint `/v1/chat/completions` dengan
model `muse-spark` — itu yang dilakukan tipe koneksi **MUSANG** di
aplikasi (per agent, di Edit Agent).

Cara kerjanya: gateway menjalankan Chrome headless, masuk dengan cookie
akun muse, lalu mengendalikan halaman web muse.ai lewat Chrome DevTools
Protocol (CDP). Tiap akun berjalan di konteks browser terpisah, jadi
beberapa akun bisa dipakai bersamaan. Yang diurus gateway: **pool akun
(banyak akun sekaligus), rotasi otomatis, failover** (akun yang ditolak /
jatah habis → tugas pindah ke akun lain), dan **batch template**
(maksimal 3 berjalan bersamaan).

Ada UI chat siap pakai di `/chat` dan konsol admin di `/admin` (akun,
impor cookie, tugas, media, uji API).

## Cara pasang (jalur gratis)

Baca panduan lengkap di README repo resmi. Tiga jalur gratis:

1. **Docker Compose** di server/VM — clone repo resmi, isi file `.env`,
   jalankan compose, buka `http://<server>:18610/chat`.
2. **Tanpa Docker** (macOS/Linux) — butuh Python 3.10+, Chrome/Chromium,
   ffmpeg, lalu jalankan server uvicorn di port 18610.
3. **HP Android (Termux), tanpa extension** — installer di folder
   `deploy/termux/` repo resmi memandu pairing debug nirkabel, lalu
   server nyala di `http://127.0.0.1:18610/chat`. Ini jalur tanpa VPS
   dan tanpa kartu — gateway-nya jalan di HP Bos sendiri.

(VPS dengan systemd + Nginx juga ada contohnya di folder `deploy/`
repo resmi — itu jalur berbayar, bukan yang utama.)

## Login satu per satu (cara tambah akun ke pool)

Tiap akun ditambahkan sendiri-sendiri, tidak sekaligus dan tidak pakai
satu kredensial bersama:

**Di komputer/server (lewat /admin):**

1. Pemilik akun login ke muse.ai di browser biasa (login resmi, itu
   sendiri persetujuannya — tanpa API key, tanpa invite).
2. Impor cookie sesi ke gateway: extension Chrome/Edge (disarankan),
   userscript Tampermonkey, atau tempel manual di Admin tab Akun.
3. Klik **Tes** di Admin untuk memastikan sesi akun itu aktif.
4. Ulangi langkah 1–3 untuk akun berikutnya. Tiap akun berjalan di
   konteks browser terpisah, jadi tidak saling mengganggu.

**Di HP (Termux, tanpa extension):**

1. Setelah akun pertama tersimpan, **jangan tekan "Log out"** di
   muse.ai.
2. Hapus data login muse.ai di Chrome HP saja (Setelan situs →
   muse.ai → Hapus data). Akun pertama yang sudah tersimpan di
   gateway tidak ikut terhapus.
3. Login akun kedua di Chrome HP.
4. Di Termux: `gemuse login akun-2` (nama bebas diganti).
5. Cek di `/admin` tab akun: sekarang ada 2 akun. Ulangi untuk akun
   ke-3, ke-4, sampai 20.

Setiap akun yang masuk pool langsung muncul sebagai satu slot di Kelola
Grup (anggota grup), dengan status dari hasil Tes (Aktif / sesi mati).
Pool merotasi otomatis antar akun saat ada tugas.

## Cara aplikasi v3 memakai gateway ini

1. Di aplikasi Android: Edit Agent → cara koneksi **MUSANG**.
2. Isi **URL gateway** (default `http://127.0.0.1:18610` — ubah kalau
   gateway jalan di alamat lain) dan **API key gateway** (awalan
   `m2a_...`, dibuat di gateway — ini key gateway, BUKAN password
   akun Muse).
3. Tekan **Tes Koneksi** (ikon centang di kartu agent). Kalau
   TERHUBUNG, perintah yang ditugaskan ke agent itu dijawab lewat
   gateway (akun Muse di pool).
4. Kalau gateway mati, sesi habis, atau semua akun di pool jatahnya
   habis, agent menampilkan error gateway apa adanya (mis. HTTP 402 =
   jatah habis) — bukan pura-pura berhasil.

## Batasan jujur — baca dulu, Bos

- **Tidak resmi.** Proyek ini tidak berafiliasi dengan Meta atau
  muse.ai. CDP mengendalikan halaman web muse — kalau Meta mengubah
  tampilan halaman atau memblokir otomasi, gateway bisa rusak dan
  perlu diperbaiki.
- **Cookie = akses penuh ke akun.** Siapa pun yang memegang cookie
  sesi bisa memakai akun itu. Server gateway harus privat (bind
  127.0.0.1, jangan dibuka ke internet tanpa pengaman), API key
  `m2a_` jangan disebar, dan folder `data/` gateway (cookie, tugas,
  riwayat, media) jangan di-commit ke GitHub.
- **Butuh mesin yang selalu nyala.** Gateway hanya jalan selama
  server/HP-nya nyala. Di HP, debug nirkabel kadang mati sendiri saat
  Wi-Fi berganti — nyalakan lagi lalu `gemuse start`. Kalau gateway
  mati, agent MUSANG di v3 tampil GAGAL (sesuai prinsip ledger:
  status tidak dikarang).
- **Tidak ada function calling.** Muse tidak mengembalikan `tool_calls`
  terstruktur.
- **Kecepatan.** Kata pertama dari Muse biasanya muncul setelah 7–15
  detik; gambar sekitar 30 detik; video 1–3 menit.
- **Kuota tetap kepakai per akun.** Setiap chat, gambar, dan video
  memakai kuota akun muse. Rotasi pool menyebar beban, tapi tidak
  menambah kuota total.
- **Video tergantung akun.** Meta menentukan izin membuat video per
  akun (error `video_not_available`). VPN tidak membantu — failover
  ke akun lain yang bisa.
