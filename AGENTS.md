# AGENTS.md — Panduan Pengembangan `assignment-log`

Dokumen ini adalah *single source of truth* bagi developer dan AI coding agent saat merancang, membangun, atau memodifikasi repositori `assignment-log`.

> **Wajib di awal sesi baru:** Baca `AGENTS.md` dan `HANDOFF.md` terlebih dahulu sebelum menulis kode atau mengambil keputusan arsitektur.
> **Wajib di akhir sesi / setelah milestone selesai:** Perbarui `HANDOFF.md` agar sesi chat berikutnya bisa melanjutkan tanpa kehilangan konteks.

## 1. Ringkasan Proyek
- **Nama:** `assignment-log`
- **Tujuan:** Aplikasi Android open-source **local-first** untuk mencatat log tugas kuliah harian, memantau deadline & struktur Semester 1–17 minggu, memisahkan tugas **Individu vs Kelompok (PBL)**, mengelola materi kuliah (**PDF / URL modul → Markdown / insight dosen**), serta integrasi **AI kontekstual (BYOK)** untuk ekstraksi syarat tugas & panduan langkah kerja.
- **Target rilis MVP:** Sebelum kuliah aktif awal **Februari 2027**.
- **Stack:**
  - **Android App (`android/`):** Native Android — Kotlin, Jetpack Compose (Material 3), Room (SQLite), Coroutines/Flow, DataStore, `AlarmManager` + `BootReceiver`, `Intent.ACTION_SEND` (Share Sheet). Package: `io.github.baynobu.assignmentlog`.
  - **Rust Core (`rust/assignment-core/`):** Rust crate (`cdylib` + `rlib`) via JNI + `cargo-ndk`. Hanya memegang logika pure & deterministik (bukan CRUD UI).

## 2. Prinsip Arsitektur (Jangan Dilanggar!)
1. **Local-First & Cepat (< 1 detik dibuka):** UI selalu membaca dari **Room DB lokal**. Fitur inti (lihat tugas, tambah tugas, centang selesai, timeline minggu, notifikasi, baca materi tersimpan) **wajib 100% berfungsi offline tanpa AI dan tanpa internet**.
2. **Pembagian Tegas Kotlin vs Rust:**
   - **Rust (`assignment-core`)**: *(a)* Konverter HTML → Markdown bersih untuk modul web (GitBook/Codelabs/GitHub Pages), *(b)* Rule parser quick-input deterministik (ekstrak `(PBL)`, `DL <tanggal>`, tipe tugas, nomor minggu), *(c)* Engine kalkulasi Minggu ke-1..17, milestone UTS/UAS/PBL, prioritas/urgensi, dan jadwal pengingat bertingkat, *(d)* Prompt builder + validator/sanitizer JSON output AI.
   - **Kotlin (`android/`)**: UI Compose, Room DB CRUD, Preferences/DataStore, Android Keystore untuk API key, `OkHttp`/HTTP client (Gemini, Ollama, fetch URL), ekstraksi teks PDF lokal, Share Intent dari WhatsApp/browser, `File Picker`, dan `AlarmManager` + `BootReceiver`.
   - **Dilarang** memindahkan CRUD Room DB atau logika Android OS ke Rust hanya demi tren.
3. **BYOK (Bring Your Own Key) & Privasi Open Source:**
   - **Jangan pernah** menaruh API key hardcoded di source code, Gradle, XML, `.env` ter-commit, atau test fixture.
   - API key disimpan di **Android Keystore / EncryptedSharedPreferences**.
   - Aplikasi memakai abstraksi **`AiProvider`** dengan default **Gemini API (Free Tier)** dan opsi **Ollama lokal** (LAN/Tailscale) di Settings.
   - `allowBackup="false"`, `usesCleartextTraffic="false"` (kecuali konfigurasi eksplisit opt-in untuk HTTP Ollama lokal di jaringan privat — wajib didokumentasikan dan dibatasi dengan hati-hati).
4. **Rust Aman & Panic-Free:**
   - Modul logika Rust memakai `#![forbid(unsafe_code)]` (unsafe hanya boleh terisolasi di lapisan JNI FFI jika diperlukan) dan `#![deny(clippy::unwrap_used, clippy::expect_used)]`.
   - Semua input melewati batas JNI dalam bentuk JSON tervalidasi, dan semua error dikembalikan sebagai envelope JSON terstruktur `{ "ok": false, "error": { "code": "...", "message": "..." } }`.
5. **Minimal Permission & Anti-Bloat:**
   - Izin yang diizinkan: `INTERNET` (khusus fetch URL modul & BYOK AI), `POST_NOTIFICATIONS` (Android 13+), `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM` (dengan fallback `inexact` yang aman).
   - Tanpa Firebase, tanpa SDK iklan, tanpa analytics/tracking, tanpa login cloud di MVP.
6. **Jaga Ruang Lingkup MVP:** Periksa daftar **Not Doing** di `docs/01-product-spec.md` sebelum menambahkan dependency atau fitur baru.

## 3. Referensi Dokumen Source of Truth
- `docs/01-product-spec.md` — Visi produk, persona, MVP scope, kriteria penerimaan, dan daftar *Not Doing*.
- `docs/02-architecture.md` — Skema Room DB, kontrak modul Rust & JNI JSON, abstraksi AI BYOK, pipeline URL → Markdown, keamanan & notifikasi.
- `docs/03-ui-wireflow.md` — Navigasi, diagram alur pengguna, spesifikasi tiap layar Material 3.
- `docs/04-roadmap.md` — Fase pengembangan bertahap menuju rilis sebelum Februari 2027.
- `HANDOFF.md` — Status kerja terakhir & *next action* tepat saat melanjutkan sesi.

## 4. Konvensi Git, Branching & PR (Wajib)
Repositori: `https://github.com/baynobu/assignment-log.git` (mengikuti Git Flow ringan seperti `salah-lite`):
- **Branching standar industri:**
  - `main` — Branch rilis stabil (hanya menerima PR dari `develop` atau `hotfix/*`).
  - `develop` — Branch integrasi harian (semua fitur/docs/fix digabung lewat PR ke sini).
  - Branch kerja: `feat/<scope>`, `fix/<scope>`, `docs/<scope>`, `refactor/<scope>`, `test/<scope>`, `ci/<scope>`, `chore/<scope>`, `security/<scope>` — selalu bercabang dari `develop` (kecuali bootstrap awal repo).
- **Otomatisasi Agent vs Keputusan User:**
  - Agent **wajib melakukan commit & push otomatis** setiap selesai unit perubahan logis (atomic commit).
  - **Jangan pernah commit langsung ke `main`** dan **jangan pernah melakukan merge PR sendiri** (termasuk `git merge` ke `develop` atau `main` tanpa izin eksplisit).
  - Setelah push branch kerja selesai, agent **melaporkan nama branch, ringkasan commit, dan meminta konfirmasi user untuk membuka PR & merge secara manual**.
- **Conventional Commits (atomic):** `feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `ci:`, `chore:`, `security:` — satu perubahan logis per commit.
- **Wajib** commit `Cargo.lock` agar build deterministik dan `cargo audit` berjalan di CI.
- Tambahkan `*.apk`, `*.idsig`, `*.jks`, `*.keystore`, `key.properties`, `.env*`, dan `local.properties` ke `.gitignore`. Keystore rilis selalu disimpan di luar repo.

## 5. Catatan Lingkungan Pengembangan (Windows)
Merujuk pengalaman build `salah-lite` di laptop Windows 10 (i5-4200U, 8 GB RAM):
- **JDK:** AGP 8.7+ membutuhkan JDK 17+. Arahkan `JAVA_HOME` ke JBR Android Studio (`C:\Program Files\Android\Android Studio\jbr`).
- **Rust MSVC host tests:** Memerlukan Visual Studio Build Tools (`VCTools`) agar tidak memanggil `link.exe` milik Git for Windows.
- **Android `.so` build:** Menggunakan `cargo ndk` dengan linker NDK (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- **RAM 8 GB:** Jangan menjalankan emulator berat bersamaan dengan Docker/WSL2 atau Ollama; uji langsung di perangkat Android fisik bila memungkinkan.
- **Signing APK release:** `keytool` (JBR) + `apksigner` (`Sdk\build-tools\<ver>\`).

## 6. Perintah Verifikasi Standar
*(Akan aktif begitu scaffold `rust/` dan `android/` selesai dibuat pada Fase 1.)*
- Rust format: `cd rust && cargo fmt --all -- --check`
- Rust lint: `cd rust && cargo clippy --all-targets -- -D warnings`
- Rust tests: `cd rust && cargo test --all-targets`
- Rust audit: `cd rust && cargo audit`
- Build `.so` Android: `cd rust && cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../android/app/src/main/jniLibs build --release`
- Android verify: `cd android && ./gradlew lintDebug testDebugUnitTest assembleDebug`

## 7. Aturan Pembaruan `HANDOFF.md`
Setiap kali selesai 1 fase, 1 fitur bermakna, atau sebelum mengakhiri chat window:
1. Perbarui tanggal & status saat ini.
2. Pindahkan item yang selesai ke daftar **Selesai** (sertakan file kunci & hasil tes).
3. Catat keputusan arsitektur baru atau gotcha teknis yang muncul.
4. Tulis **1–3 langkah berikutnya yang spesifik** agar chat window berikutnya bisa langsung eksekusi tanpa bertanya ulang.
