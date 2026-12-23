# assignment-log

[![CI](https://github.com/baynobu/assignment-log/actions/workflows/ci.yml/badge.svg)](https://github.com/baynobu/assignment-log/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

Aplikasi Android **open-source, ringan, dan *local-first*** untuk mencatat log tugas kuliah harian, memantau deadline dalam struktur semester 1–17 minggu, memisahkan tugas **Individu vs Kelompok (PBL)**, mengelola materi kuliah (**PDF & web modul → Markdown**), dan memanfaatkan **AI kontekstual (BYOK)** untuk memecah tugas menjadi langkah kerja yang jelas.

Dibangun dengan **Kotlin + Jetpack Compose (Material 3) + Room** dan **Rust Core tipis (`assignment-core`) via JNI**.

> **Status:** **`v0.2.0`** — Redesign UI **"Vibrant Calm"** (Light/Dark Mode + Onboarding 1×), **Multi-Semester Aktif & Arsip** (migrasi Room `v1 → v2` zero-data-loss), dan **Widget Layar Utama Android** (*Hari Ini & Deadline Terdekat*) selesai & terverifikasi.

---

## Kenapa Dibuat?
Mencatat tugas kuliah di aplikasi catatan serba-bisa sering terasa berat saat dibuka di HP, tidak punya notifikasi deadline proaktif, membuat slide/link modul tercecer di grup WhatsApp, dan menyulitkan pemisahan antara tugas individu dengan proyek kelompok (PBL).

`assignment-log` menyelesaikan itu dengan prinsip:
- **Instan & Offline-First:** Semua tugas dan materi tersimpan di database lokal (Room/SQLite). Tanpa akun, tanpa login, tanpa cloud wajib.
- **Struktur Semester 1–17 Minggu:** Mengikuti ritme perkuliahan nyata lengkap dengan milestone **UTS**, **Presentasi PBL**, dan **UAS**.
- **Individu vs Kelompok (PBL):** Tab khusus dan badge visual tegas agar beban koordinasi proyek kelompok tidak tenggelam di antara tugas harian.
- **Share Langsung dari WhatsApp / Browser:** Kirim link modul praktikum, teks pengumuman, atau file PDF langsung ke log tugas atau materi dalam hitungan detik.
- **Web Modul → Markdown:** Ubah halaman web praktikum (GitBook, GitHub Pages, Codelabs) menjadi Markdown bersih yang tersimpan offline—dan bisa langsung disalin (**Copy Markdown**) ke workflow belajar atau *coding agent*.
- **BYOK AI Kontekstual (Opsional):** Masukkan Gemini API Key milikmu sendiri (atau endpoint Ollama lokal) di menu Settings. AI membantu mengekstrak syarat tugas dari materi, memecah checklist langkah kerja, dan memberi panduan *"mulai dari mana"* lewat **Modal Preview Draft**. **100% fitur inti tetap jalan tanpa AI dan tanpa internet.**

---

## Fitur Utama (`v0.2.0`)
- [x] **Desain "Vibrant Calm", Dark/Light Mode & Onboarding 1×** *(baru di `v0.2.0`)* — Palet Indigo–Violet dengan Hero Card prioritas, Bento Grid 2×2 bergradasi yang bisa dilipat & diketuk sebagai filter cepat, kapsul minggu vertikal, Bottom Navigation Bar kustom, kontrol tema eksplisit (`Ikuti Sistem` / `Terang` / `Gelap`) + toggle cepat di beranda, serta Onboarding 1× dengan upgrade guard otomatis bagi pengguna `v0.1.0`.
- [x] **Multi-Semester Aktif & Arsip (`Semester 6, 7, 8, ...`)** *(baru di `v0.2.0`)* — Pemisahan penuh mata kuliah, tugas, materi, dan milestone per semester (Room DB `v2`, migrasi `MIGRATION_1_2` zero-data-loss), *Semester Switcher* di beranda, **Mode Arsip (hanya-baca)** yang tetap mengizinkan buka PDF & `Copy Markdown`, pembersihan otomatis PDF lokal saat hapus semester, serta isolasi penuh Notifikasi, Share Sheet, dan Widget khusus ke Semester Aktif.
- [x] **Widget Layar Utama Android (*Hari Ini & Deadline Terdekat*)** *(baru di `v0.2.0`)* — Native `AppWidgetProvider` + Material 3 `RemoteViews` (0 izin baru, 0 dependensi baru), resizable 4–6 baris serasi palet Indigo–Violet Light/Dark + Android 12+ rounded corners, urutan prioritas dari Rust `week_engine`, centang selesai 1 ketuk lewat receiver internal `exported="false"`, tombol `+` langsung ke Quick Add, dan sinkronisasi otomatis.
- [x] **Log Tugas Harian** — Riwayat tugas yang masuk per hari (`assignedDate`), Hero Card prioritas deadline terdekat, filter cepat, dan Quick Add dengan live preview parser deterministik Rust (`(PBL)`, `DL <tanggal>`, tipe tugas, minggu, kode matkul).
- [x] **Timeline Semester (Minggu 1–17)** — Kapsul minggu vertikal berfokus otomatis ke minggu aktif hari ini, hitung mundur milestone **UTS**, **Presentasi PBL**, dan **UAS**, lengkap dengan tugas, catatan dosen, dan materi per minggu.
- [x] **Pemisahan Individu vs Kelompok / PBL** — Tab khusus `Kelompok`, pengelompokan berdasarkan `groupName`, badge `PBL`, dan checklist syarat/sub-tugas.
- [x] **Catatan / Insight Dosen** — Simpan poin penting perkuliahan langsung menempel di minggu & mata kuliah terkait (termasuk dari Share teks WhatsApp).
- [x] **Hub Materi (PDF & URL → Markdown)** — Fetch URL HTTPS → Markdown bersih offline di Rust (`html_to_md`) dengan fallback paste manual untuk halaman heavy-JS, salin PDF lokal ke app storage + ekstraksi teks + buka PDF via `FileProvider`, penautan ke tugas, dan tombol **`Copy Markdown`**.
- [x] **Share Sheet Android (`ACTION_SEND`)** — Terima teks tugas, URL modul web, atau file PDF langsung dari WhatsApp & browser lalu kembali otomatis ke aplikasi asal (otomatis masuk ke Semester Aktif).
- [x] **Notifikasi Lokal Offline** — Pengingat bertingkat H-3/H-1/H-0, daily morning digest, dan pengingat mingguan tugas tanpa deadline via `AlarmManager` (fallback aman Android 12+ `SCHEDULE_EXACT_ALARM`) + `BootReceiver` tahan restart.
- [x] **Asisten AI Kontekstual (BYOK)** — Abstraksi `AiProvider` (`GeminiProvider` Free Tier default + `OllamaProvider` lokal), enkripsi key di **AndroidKeyStore AES-256-GCM**, 3 aksi kontekstual (*Ekstrak Tugas & Syarat*, *Pecah Jadi Langkah Kerja*, *Mulai dari Mana?*) yang selalu melewati **Modal Preview Draft** sebelum disimpan ke Room DB.

---

## Cuplikan Layar & Alur Demo
*(Tambahkan tangkapan layar asli dari HP Android fisik di folder `docs/assets/` untuk dokumentasi rilis GitHub.)*

| Layar | Fokus yang Ditampilkan | Lokasi Aset (Opsional) |
| :--- | :--- | :--- |
| **Tab `Log` ("Vibrant Calm")** | Hero Card, Bento Grid 2×2 filter, Semester Switcher, & Dark/Light Mode | `docs/assets/01-log-quickadd.png` |
| **Tab `Minggu` (1–17)** | Kapsul minggu vertikal, milestone UTS/PBL/UAS, & Insight Dosen | `docs/assets/02-week-timeline.png` |
| **Tab `Kelompok` (PBL)** | Pengelompokan proyek PBL & progres checklist | `docs/assets/03-group-pbl.png` |
| **Viewer Materi & Markdown** | Render Markdown offline, tombol `Copy Markdown`, & ekstrak AI | `docs/assets/04-material-viewer.png` |
| **Widget Layar Utama & Share** | Widget 4×2 Indigo–Violet (centang 1 ketuk / `+`) & alur Share WA | `docs/assets/05-widget-share-flow.png` |

---

## Arsitektur Singkat

```text
┌──────────────────────────────────────────────────────────┐
│ Android App (Kotlin + Jetpack Compose Material 3)        │
│ - UI Screens & Navigation   - Room DB (SQLite local)     │
│ - AndroidKeyStore (BYOK)    - OkHttp (AI & fetch URL)    │
│ - Share Intent & PDF Picker - AlarmManager + BootReceiver│
└──────────────────────────┬───────────────────────────────┘
                           │ JNI (JSON contract)
┌──────────────────────────▼───────────────────────────────┐
│ Rust Core (rust/assignment-core)                         │
│ - html_to_md: konversi HTML modul web → Markdown bersih  │
│ - quick_parser: ekstrak (PBL), DL, tipe, minggu (no-AI)  │
│ - week_engine: kalkulasi Minggu 1–17 & prioritas tugas   │
│ - reminder_engine: jadwal notifikasi bertingkat          │
│ - ai_schema: prompt builder & validator JSON output AI   │
└──────────────────────────────────────────────────────────┘
```

**Kenapa pakai Rust hanya di bagian ini?**  
CRUD database lokal di Room/Kotlin sudah sangat cepat dan idiomatis. Rust dipilih khusus untuk logika pemrosesan murni yang deterministik, bebas *panic* (`#![deny(clippy::unwrap_used, clippy::expect_used)]`), `#![forbid(unsafe_code)]` di seluruh modul logika, dan teruji instan via `cargo test`.

### Profil Ukuran Build (`v0.2.0`)
- **Debug APK (unminified):** `28.27 MB`
- **Release APK (R8 minify + resource shrink + 3 ABI Rust `lto`/`opt-level="s"`/`strip`):** **`9.13 MB`** *(0 dependensi baru & 0 izin baru sejak `v0.1.0`)*
- **Rust `.so` per ABI:** `arm64-v8a` `577.7 KB` · `armeabi-v7a` `390.1 KB` · `x86_64` `639.2 KB`

---

## Setup AI BYOK (Opsional)

Aplikasi berjalan **100% offline tanpa AI** secara default (`Settings → AI Provider (BYOK) → Nonaktif`). Jika ingin mengaktifkan bantuan AI kontekstual:

### Opsi 1: Gemini API (Free Tier — Disarankan)
1. Buat API key pribadi di [Google AI Studio](https://aistudio.google.com/).
2. Buka **Settings → AI Provider (BYOK)** di aplikasi, pilih **Gemini API (Free Tier)**.
3. Tempel API key → tekan **Simpan API Key** (key langsung dienkripsi via **AndroidKeyStore AES-256-GCM** dan hanya ditampilkan termask `AIza••••1234`).
4. Pilih model default `gemini-2.5-flash-lite` (atau `gemini-2.5-flash`) lalu tekan **Tes Koneksi**.
5. **Catatan Privasi:** Kuota Free Tier Google AI Studio terpisah dari langganan consumer Google AI Pro dan dapat digunakan penyedia untuk evaluasi produk—hindari mengirim data pribadi sensitif.

### Opsi 2: Ollama Lokal (Privasi Penuh di Perangkat Sendiri)
Karena `usesCleartextTraffic="false"` aktif secara global demi keamanan, koneksi Ollama mendukung dua cara aman:
1. **HTTPS via Tailscale Serve / Reverse Proxy (direkomendasikan untuk Wi-Fi/seluler):**
   - Ekspos Ollama di laptop lewat HTTPS Tailscale (`https://<nama-host>.<tailnet>.ts.net`), masukkan ke kolom **Base URL Ollama**, pilih model (mis. `gemma3:1b`), lalu tekan **Tes Koneksi**.
2. **USB Loopback (`adb reverse`):**
   - Sambungkan HP ke laptop via USB debugging lalu jalankan:
     ```powershell
     adb reverse tcp:11434 tcp:11434
     ```
   - Gunakan `http://127.0.0.1:11434` di kolom **Base URL Ollama** (`network_security_config.xml` hanya mengizinkan cleartext pada host loopback `localhost`, `127.0.0.1`, dan `10.0.2.2`).
   - Konteks materi otomatis dipotong ke ~8.000 karakter oleh Rust `ai_schema` agar aman untuk model ringan 1B–3B.

---

## Privasi & Keamanan
- **Nol API key & rahasia di repositori:** Tidak ada key, keystore, atau `.env` yang di-commit.
- **Enkripsi lokal:** `gemini_api_key` dienkripsi memakai **AndroidKeyStore AES-256-GCM** dan dikirim lewat header `x-goog-api-key` (bukan query string URL).
- **Backup & jaringan ketat:** `android:allowBackup="false"`, `data_extraction_rules.xml` & `backup_rules.xml` mengecualikan seluruh domain data, `android:usesCleartextTraffic="false"`, serta `WebModuleFetcher` memblokir `http://`.
- **Tanpa telemetry / iklan / Firebase:** Data hanya hidup di SQLite lokal perangkat. Data hanya keluar jika pengguna sendiri menekan tombol fetch URL modul atau aksi AI.
- **Isolasi broadcast & migrasi aman:** `WidgetActionReceiver` & `ReminderReceiver` berstatus `android:exported="false"` (anti-spoofing), serta migrasi Room `v1 → v2` dilakukan secara eksplisit tanpa `fallbackToDestructiveMigration`.
- **Konfirmasi eksplisit untuk output AI:** AI tidak pernah menimpa Room DB secara diam-diam; seluruh saran selalu melewati **Modal Preview Draft**.

---

## Struktur Repositori
```text
assignment-log/
├── .github/workflows/ci.yml  # CI: Rust (fmt/clippy/test/audit) + Android (lint/test) + security checks
├── AGENTS.md                 # Panduan kerja developer & AI agent
├── HANDOFF.md                # Log konteks terakhir antar sesi
├── README.md
├── LICENSE                   # MIT
├── docs/
│   ├── 01-product-spec.md    # Spec produk, MVP, dan daftar Not Doing
│   ├── 02-architecture.md    # Skema DB, kontrak JNI Rust, AI BYOK
│   ├── 03-ui-wireflow.md     # Alur layar & spesifikasi Material 3
│   ├── 04-roadmap.md         # Roadmap 6 fase menuju rilis v0.1.0 & v0.2.0
│   └── 05-v0.2-spec.md       # Spesifikasi UI Vibrant Calm, Multi-Semester, & Widget v0.2.0
├── rust/                     # Cargo workspace, Cargo.lock & crate assignment-core
└── android/                  # Proyek Android Kotlin + Compose + Room
```

---

## Build, Verifikasi & Release Signing

### Prasyarat
- **JDK 17+** (di Windows, arahkan `JAVA_HOME` ke JBR Android Studio: `C:\Program Files\Android\Android Studio\jbr`)
- **Android SDK & NDK** (Target SDK 35, Compile SDK 36, Min SDK 26)
- **Rust toolchain (`rustup`)** dengan target Android (`aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`) dan **`cargo-ndk`**
- **Visual Studio C++ Build Tools** (khusus menjalankan `cargo test` host di Windows)

### 1. Verifikasi Rust Core & Build Native `.so`
```powershell
cd rust
cargo fmt --all -- --check
cargo clippy --all-targets -- -D warnings
cargo test --all-targets --locked
cargo audit # jika cargo-audit terpasang secara lokal (otomatis jalan di CI)

# Build 3 ABI .so untuk Android (gitignored)
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../android/app/src/main/jniLibs build --release
```

### 2. Verifikasi & Build Android (Debug & Release)
```powershell
# Di Windows PowerShell:
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

cd android
.\gradlew.bat lintDebug testDebugUnitTest assembleDebug assembleRelease --no-daemon
```
*(Di Linux/macOS, gunakan `./gradlew lintDebug testDebugUnitTest assembleDebug assembleRelease --no-daemon`.)*

### 3. Signing Release APK (Keystore di Luar Repositori)
**Jangan pernah menaruh file `.jks`/`.keystore` atau `key.properties` ke dalam git.**

1. **Buat keystore pribadi di luar repo** (sekali saja):
   ```powershell
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v `
     -keystore "$env:USERPROFILE\.android-keys\assignment-log-release.jks" `
     -keyalg RSA -keysize 4096 -validity 10000 -alias assignment-log
   ```
2. **Opsi A — Otomatis lewat `android/key.properties` (gitignored):**
   Buat file `android/key.properties` (jangan di-commit):
   ```properties
   storeFile=C:/Users/<USER>/.android-keys/assignment-log-release.jks
   storePassword=<PASSWORD_KEYSTORE>
   keyAlias=assignment-log
   keyPassword=<PASSWORD_KEY>
   ```
   Lalu jalankan `.\gradlew.bat assembleRelease --no-daemon` untuk menghasilkan `android/app/build/outputs/apk/release/app-release.apk` yang sudah ditandatangani.
   *(Sebagai alternatif, kamu juga bisa mengisi environment variable `ASSIGNMENT_LOG_KEYSTORE_FILE`, `ASSIGNMENT_LOG_KEYSTORE_PASSWORD`, `ASSIGNMENT_LOG_KEY_ALIAS`, dan `ASSIGNMENT_LOG_KEY_PASSWORD`.)*
3. **Opsi B — Signing manual lewat `apksigner`:**
   ```powershell
   $bt = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"
   & "$bt\apksigner.bat" sign `
     --ks "$env:USERPROFILE\.android-keys\assignment-log-release.jks" `
     --ks-key-alias assignment-log `
     --out "$env:USERPROFILE\Downloads\assignment-log-v0.2.0-release.apk" `
     "android\app\build\outputs\apk\release\app-release-unsigned.apk"

   & "$bt\apksigner.bat" verify --verbose "$env:USERPROFILE\Downloads\assignment-log-v0.2.0-release.apk"
   ```

---

## Lisensi
Dirilis secara open-source di bawah lisensi [MIT](LICENSE).
