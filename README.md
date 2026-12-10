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
v2 bisa disambung ke backend / LLM dengan mengganti isi
`app/src/main/java/com/kantorvirtual/app/engine/AgentEngine.kt` saja,
layar dan databasenya tidak perlu diubah.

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
keluar agent, refresh, chat antar agent, penugasan.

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
  MainActivity.kt        # Dashboard, Agent, Chat (Jetpack Compose)
  ui/AppViewModel.kt     # tambah / edit / hapus / keluar / refresh / perintah
  data/Database.kt       # Room: Agent, Task, Message
  engine/AgentEngine.kt  # aturan balasan antar agent (v1: lokal)
.github/workflows/build-apk.yml   # build APK otomatis di GitHub
web/                     # versi browser untuk PC (index.html, app.js, style.css)
```

## Yang masih perlu keputusan Bos

1. Nama repo GitHub-nya apa, dan repo-nya publik atau privat?
2. Agent awalnya mau tetap Rani (Admin), Budi (Riset), Sinta (Desain),
   atau diganti nama/peran sesuai tim Bos?
3. Mau lanjut ke v2 (agent AI sungguhan pakai API) atau v1 ini dulu?
