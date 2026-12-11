# Kantor Virtual — Aplikasi Multi-Agent

Aplikasi kantor virtual yang Bos minta: Kotlin, Gradle, Jetpack Compose,
dibangun (build) di GitHub, hasilnya file APK untuk HP Android, plus versi
browser untuk PC.

## Yang ada di v1 ini

- **Dashboard** — menu ke Agent dan ke Chat, ringkasan agent online, daftar penugasan.
- **Menu Agent** — tambah akun agent, refresh, dan di tiap agent ada:
  **Buka** (masuk ke chat), **Edit** (nama & peran), **Hapus**, **Keluar**
  (agent jadi offline, tidak ikut membalas sampai masuk lagi).
- **Menu Chat** — kolom chat di bawah. Bos ketik perintah di situ, agent
  membalas bergiliran. Kalau perintah menyebut `@nama agent` atau kata
  peran (mis. "desain", "riset"), perintah itu langsung jadi **penugasan**
  untuk agent tersebut dan muncul di Dashboard.
- **Ringan & simpel** — data tersimpan lokal (Room di Android,
  localStorage di web), tanpa server, tanpa akun, tanpa iklan.

## Batas v1 — jujur

Agent di v1 ini **simulasi lokal**, bukan AI sungguhan: balasannya dari
aturan peran, bukan dari model bahasa. Jadi cocok buat kantor virtual,
penugasan, dan latihan alur kerja — belum buat jawab pertanyaan bebas.
Lihat v2 di bawah: agent sudah bisa dihubungkan ke AI eksternal.

## v2 — Hubungkan Agent ke AI

Di v2, tiap agent bisa dihubungkan ke AI eksternal kayak Muse, dan cara
koneksinya bisa dipilih **per agent** — ada dua opsi:

### Opsi 1 — Email (penautan akun)

1. Di menu Agent, buka **Edit** agent, pilih cara koneksi **Email**.
2. Isi **Email akun AI**-nya, mis. akun Google `agrotech092@gmail.com`
   untuk Gemini, lalu pilih providernya (Gemini / OpenAI / Claude / Custom).
3. Buat API key pakai email itu di situs provider — untuk Gemini, buka
   **Google AI Studio** (aistudio.google.com), login pakai email itu,
   lalu **Get API key** → **Create API key**.
4. Tempel API key itu di kolom **API key** di Edit Agent, simpan, lalu
   tekan tombol **Tes Koneksi** (ikon centang) di kartu agent.
5. Kalau statusnya jadi **TERHUBUNG**, perintah yang ditugaskan ke agent
   itu akan dijawab pakai AI, bukan simulasi lokal lagi.

### Opsi 2 — API (API key langsung)

1. Di Edit Agent, pilih cara koneksi **API**, lalu pilih providernya.
2. Tempel API key provider itu (Gemini / Groq / OpenRouter / OpenAI /
   Claude / server OpenAI-compatible sendiri), isi Model kalau mau model
   tertentu (kosong = default: Gemini `gemini-3.8-flash`, Groq
   `openai/gpt-oss-120b`, OpenRouter `google/gemma-4-31b-it:free`,
   OpenAI `gpt-4o-mini`, Claude `claude-3-5-sonnet-20241022`).
3. Simpan, lalu tekan **Tes Koneksi**. Tombol **Refresh** di atas juga
   mengetes ulang semua agent ONLINE yang punya API key.

Kalau satu cara gagal, ganti ke cara satunya di Edit Agent — agent-nya
tidak perlu dihapus. Kalau koneksi AI gagal saat chat, agent membalas
"Koneksi AI gagal: ..." dan tugasnya tetap tercatat; agent tanpa API key
tetap menjawab pakai simulasi lokal v1.

### AI gratis — tanpa kartu (Des 2026)

Provider default agent baru adalah **Gemini**. Tiga provider di bawah
ini gratis dan tidak butuh kartu kredit — cukup daftar pakai email:

| Provider | Cara dapat key gratis | Model default | Limit kasar* |
|---|---|---|---|
| Gemini (default) | Google AI Studio (aistudio.google.com) → login akun Google → Get API key | `gemini-3.8-flash` | Free tier AI Studio |
| Groq | groq.com → daftar pakai email → API Keys → buat key | `openai/gpt-oss-120b` | ~30 req/menit, 1.000 req/hari |
| OpenRouter | openrouter.ai → daftar pakai email → Keys → buat key | `google/gemma-4-31b-it:free` | ~20 req/menit, 50 req/hari |

\* Limit di atas perkiraan Des 2026 dan **bisa berubah sewaktu-waktu** —
cek halaman provider sebelum mengandalkan. Kalau model OpenRouter di
atas sudah tidak ada, isi kolom Model agent dengan model lain yang
berakhiran `:free` dari daftar model gratis OpenRouter. Provider
berbayar (OpenAI, Claude) dan Custom (server sendiri) tetap tersedia
di pilihan provider, tapi butuh key berbayar / server sendiri.

Cara pakainya sama untuk ketiganya: pilih provider di Edit Agent, tempel
API key gratis itu di kolom API key, simpan, lalu tekan **Tes Koneksi**.

### Catatan jujur v2 — baca dulu, Bos

- **Muse tidak punya API publik**, jadi tidak ada provider "Muse" di
  aplikasi ini. Agent yang "kayak Muse" memakai Gemini / OpenAI /
  Claude / Custom di atas.
- **Mode Email bukan login email-password.** Tidak ada provider AI yang
  menyediakan login email-password langsung untuk aplikasi pihak ketiga,
  dan aplikasi ini tidak pernah meminta password email. Email hanya
  disimpan sebagai identitas akun, dan API key-lah yang dibuat dengan
  email itu di situs provider, lalu dipakai untuk memanggil API.
- **API key hanya tersimpan di database lokal HP** (Room) dan hanya
  dikirim ke API provider yang dipilih agent itu. Key tidak dikirim ke
  server lain, tidak diarsip ke mana pun, dan tidak ditulis di repo.
- **Password email TIDAK pernah diminta/disimpan** oleh aplikasi ini.
- **Versi web (PC) tetap simulasi lokal** di v2 — chat web tidak
  memanggil API AI. Koneksi AI hanya jalan di aplikasi Android.

## v3 — Grup Chat Paralel + Majelis + Ruangan + Gateway MusangAPI

v3 (versionCode 4, versionName "3.0"). Konsep lengkap di
`konsep-kantor-virtual-v3.md` (diarsip ke Telegram).

### Yang baru di v3

- **Grup Chat Paralel** (menu Grup): grup multi-akun, mode
  Paralel / Tinjauan / Estafet A2A, mention @nama, batch (maks 3 agent
  per batch) + laporan per batch, cek status "aman?" — dijawab CEO dari
  data terakhir (agent online, tugas, batch terakhir, koneksi GAGAL),
  bukan karangan.
- **Dashboard Majelis** (menu Majelis): bar Pemilik + antrean keputusan
  (Setuju/Tolak), kartu CEO, pohon agent dengan counter tugas, seksi AI
  eksternal dengan status jatah, statistik (anggota aktif, sidang hari
  ini, total pesan), feed aktivitas, mode Malam.
- **Ruangan** (menu Ruangan): denah 2.5D (Meja Kerja, Meeting Kaca,
  Lounge, Game, Pantry Galon) — geser/zoom, ketuk nama agent untuk
  profil + POV; sidang tampil saat 2+ agent mengerjakan satu tugas
  yang sama.
- **Koneksi MUSANG** (per agent, di Edit Agent): agent memanggil akun
  Muse lewat gateway MusangAPI/GemuseAPI — pool akun, rotasi otomatis,
  failover. Bukan pengganti provider v2 — opsi tambahan.

### Perhatian upgrade v2 → v3 — baca dulu, Bos

Room naik v2 → v3 (tambah kolom URL gateway). Proyek memakai
`fallbackToDestructiveMigration()`, jadi **upgrade dari v2/v2.1 ke v3
MENGHAPUS data lokal lama di HP** (agent, tugas, pesan lama) dan membuat
ulang agent awal Rani/Budi/Sinta. Sama seperti upgrade v1 → v2 dulu.
Kalau data lama penting, catat dulu sebelum update.

### Gateway MusangAPI — cara pakai (ringkas)

1. Gateway TIDAK disertakan sebagai kode di repo ini — pasang dari repo
   resmi MusangAPI (Gebang Studio, lisensi MIT): lihat
   `server/musangapi/README.md` untuk langkah dan atribusi. Jalur
   gratis: Docker di server/VM, atau Termux di HP Bos sendiri (tanpa
   VPS, tanpa kartu).
2. Login satu per satu: pemilik akun login di muse.ai → impor sesi ke
   gateway (extension / `gemuse login <nama>` / tempel di /admin) →
   klik Tes di /admin. Ulangi untuk akun berikutnya, sampai 20. Tidak
   ada yang menyerahkan password.
3. Di aplikasi: Edit Agent → cara koneksi MUSANG → isi URL gateway
   (default http://127.0.0.1:18610) + API key gateway (awalan m2a_...)
   → Tes Koneksi.
4. Kalau gateway mati / sesi habis, agent tampil GAGAL dengan pesan
   errornya — bukan pura-pura berhasil. Failover antar akun diurus
   gateway.

### Catatan jujur v3

- Gateway MusangAPI tidak resmi (bukan dari Meta): memakai Chrome
  headless + CDP + cookie sesi. Kalau Meta mengubah halaman muse.ai,
  gateway bisa rusak. Cookie = akses penuh ke akun — server gateway
  harus privat (127.0.0.1), jangan dibuka ke internet, key m2a_ jangan
  disebar.
- Gateway butuh mesin yang selalu nyala (server/HP). Tanpa gateway,
  agent MUSANG tidak bisa menjawab — agent lain (Lokal/API/Email)
  tetap jalan.
- Jawaban pertama dari gateway biasanya 7–15 detik; gambar ~30 detik;
  video 1–3 menit. Kuota tetap kepakai per akun Muse.
- Versi web (PC) tetap simulasi lokal — grup/Majelis/ruangan di web
  memakai data localStorage, tidak memanggil gateway.

## Cara dapat APK-nya (build di GitHub)

1. Buat repo baru di GitHub (mis. `kantor-virtual`), kosong saja.
2. Upload semua file di folder ini ke repo itu (atau `git push`).
3. Buka tab **Actions** di repo → jalankan / tunggu workflow **Build APK**.
4. Kalau hijau, buka run-nya → **Artifacts** → unduh
   `kantor-virtual-debug-apk` → di dalamnya ada `app-debug.apk`.
5. Install APK itu di HP Android (izinkan "install dari sumber tak dikenal"
   untuk file itu saja).

Tidak perlu install Android Studio / JDK di laptop untuk cara ini — semua
build jalan di GitHub.

## Cara buka versi PC (browser)

Buka file `web/index.html` di browser PC, atau hosting folder `web/` di
GitHub Pages / hosting statis apa pun. Fiturnya sama: tambah/edit/hapus/
keluar agent, refresh, chat antar agent, penugasan. Di web, jenis koneksi
agent (Lokal / Email / API) tampil di daftar agent dan tersimpan di
localStorage — tapi chat web di v2 tetap simulasi lokal, tidak memanggil
API AI (lihat catatan v2 di atas).

## Cara build di laptop sendiri (opsional)

Butuh JDK 17 + Android SDK (API 34). Lalu:

```bash
./gradlew assembleDebug
# APK ada di app/build/outputs/apk/debug/app-debug.apk
```

Catatan: file `gradle/wrapper/gradle-wrapper.jar` sengaja tidak disertakan
di sini; jalankan `gradle wrapper` sekali di laptop, atau pakai workflow
GitHub di atas yang tidak butuh wrapper.

## Struktur

```
app/src/main/java/com/kantorvirtual/app/
  MainActivity.kt        # Dashboard, Agent, Chat + v3: Grup, Majelis, Ruangan (Jetpack Compose)
  ui/AppViewModel.kt     # tambah / edit / hapus / keluar / refresh / perintah / tes koneksi
                         # + v3: mode kerja, batch, antrean keputusan, mode Malam, "aman?"
  data/Database.kt       # Room v3: Agent + connectionType/provider/email/apiKey/model/status
                         # + gatewayUrl (MUSANG)
  engine/AgentEngine.kt  # penugasan + balasan (v2: AI kalau terhubung, lokal kalau belum)
                         # + v3: mode Paralel / Tinjauan / Estafet A2A
  engine/LlmClient.kt    # v2: panggil API Gemini / OpenAI / Claude / Custom (HttpURLConnection)
                         # + v3: MUSANG (gateway MusangAPI, model muse-spark)
.github/workflows/build-apk.yml   # build APK otomatis di GitHub
server/musangapi/README.md  # v3: dokumentasi gateway MusangAPI (kode gateway dipasang dari repo resmi)
web/                     # versi browser untuk PC (index.html, app.js, style.css)
                         # v3: Grup Chat + Majelis + Ruangan (simulasi lokal)
```

## Yang masih perlu keputusan Bos

1. Agent awalnya mau tetap Rani (Admin), Budi (Riset), Sinta (Desain),
   atau diganti nama/peran sesuai tim Bos?
2. Untuk v2, tiap agent mau pakai AI apa, dan lewat Email atau API?
   API key-nya dibuat sendiri di situs provider (lihat cara di atas),
   jangan dikirim lewat chat.
