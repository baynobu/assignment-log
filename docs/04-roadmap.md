# 04 — Roadmap Pengembangan (`assignment-log`)

Target: **MVP `v0.1.0` selesai dan siap dipakai harian sebelum kuliah aktif awal Februari 2027** (~6 minggu dari 22 Desember 2026).

> Setiap fase berakhir dengan commit *atomic* di branch fitur, verifikasi hijau, PR/merge ke `develop`, dan pembaruan **`HANDOFF.md`**.

---

## Fase 0 — Brainstorming & Dokumentasi *Source of Truth* (22 Des 2026) ✅
- [x] Finalisasi stack (Kotlin + Compose + Room + Rust core tipis), nama (`assignment-log`), dan model BYOK.
- [x] Bootstrap repo GitHub (`main` + `develop` + `.gitignore` + `LICENSE` MIT + `README.md`).
- [x] Tulis `AGENTS.md`, `HANDOFF.md`, `docs/01–04` di branch `docs/phase0-source-of-truth` (menunggu PR & merge manual ke `develop`).
- [x] Catat ringkasan proyek di Obsidian (`01-Projects/assignment-log - Architecture & Status.md`).

---

## Fase 1 — Bootstrap Rust Core (22 Des 2026) ✅
- [x] Buat branch `feat/phase1-rust-core` dari `develop` (setelah PR Fase 0 di-merge).
- [x] Setup workspace `rust/Cargo.toml` + crate `rust/assignment-core` (`cdylib` + `rlib`).
- [x] Aktifkan `#![forbid(unsafe_code)]` (modul logika) & `#![deny(clippy::unwrap_used, clippy::expect_used)]`.
- [x] Implementasi & unit test:
  - [x] `envelope.rs` (format JSON `ok`/`error`)
  - [x] `week_engine.rs` (Minggu 1–17, milestone, urgency score)
  - [x] `quick_parser.rs` (ekstrak `(PBL)`, `DL <tanggal>`, tipe tugas, minggu, match kode matkul)
  - [x] `reminder_engine.rs` (H-3, H-1, H-0, digest harian, tugas tanpa DL)
- [x] **Done Criteria:** `cargo fmt`, `cargo clippy -- -D warnings`, dan `cargo test` hijau 100%. Commit `Cargo.lock`.

---

## Fase 2 — Android Scaffold, JNI Bridge & Room DB (22 Des 2026) ✅
- [x] Scaffold proyek Android di `android/` (Kotlin + Jetpack Compose Material 3 + Room + DataStore + kotlinx.serialization).
- [x] Implementasi `ffi.rs` di Rust + build 3 ABI `.so` via `cargo ndk`.
- [x] Implementasi `RustCoreBridge.kt` + unit test DTO serialization.
- [x] Implementasi Room DB lengkap (`Course`, `Task`, `TaskChecklistItem`, `Material`, `TaskMaterialCrossRef`, `Milestone`) + seed default milestone (Minggu 8 UTS, Minggu 16 Presentasi PBL, Minggu 17 UAS).
- [x] Implementasi layar inti MVP pertama: **Settings Semester & Matkul**, **Tab `Log` (Hari Ini)**, **Quick Add Sheet** (live preview `quick_parser` Rust), **Tab `Minggu` (1–17)**, **Tab `Kelompok` (PBL)**, dan **Detail Tugas** (checklist manual).
- [x] **Done Criteria:** `./gradlew lintDebug testDebugUnitTest assembleDebug` hijau dan bisa dipakai menggantikan Notion secara dasar (100% offline!).

---

## Fase 3 — Notifikasi Offline, Materi & Share Sheet WA (22 Des 2026) ✅
- [x] Implementasi `AlarmScheduler`, `ReminderReceiver`, dan `BootReceiver` (aman untuk Android 12+ Exact Alarm fallback).
- [x] Implementasi `html_to_md.rs` di Rust + unit test sampel HTML ala GitBook/Codelabs.
- [x] Implementasi fetch URL modul di Kotlin (`OkHttp`) + fallback *paste teks/Markdown manual* jika halaman JS kosong.
- [x] Implementasi lampiran **PDF lokal** (salin ke app storage + ekstraksi teks dasar bila PDF berisi teks).
- [x] Implementasi **Tab `Materi`**, **Viewer Markdown**, **Catatan/Insight Dosen**, dan tombol **`Copy Markdown`**.
- [x] Implementasi `ShareCaptureActivity` (`ACTION_SEND` teks/URL/PDF dari WhatsApp & browser).
- [x] **Done Criteria:** Verifikasi otomatis hijau (`cargo fmt`/`clippy`/`test` 31/31 + `./gradlew lintDebug testDebugUnitTest assembleDebug` 16/16); `app-debug.apk` siap uji lapangan di HP Android fisik (Share WA link/PDF, buka offline, salin Markdown, dan notifikasi pasca-restart).

---

## Fase 4 — Integrasi AI BYOK Kontekstual (23 Des 2026) ✅
- [x] Implementasi `ai_schema.rs` di Rust (`buildAiPrompt` + `validateAiResponse` toleran terhadap blok ```` ```json ````).
- [x] Implementasi penyimpanan aman API key (Android Keystore AES-256-GCM via `SecureKeyStore`).
- [x] Implementasi `AiProvider` interface + **`GeminiProvider`** (default Flash/Flash-Lite Free Tier) + tombol **Tes Koneksi** di Settings.
- [x] Integrasikan 3 aksi AI di UI dengan **Modal Preview Draft**:
  - [x] *Ekstrak Tugas & Syarat dari Materi*
  - [x] *Pecah Jadi Langkah Kerja* (`AI_STEP`)
  - [x] *Mulai dari Mana?*
- [x] Tambahkan **`OllamaProvider`** (dengan `network_security_config.xml` loopback-only + dokumentasi keamanan HTTPS/Tailscale).
- [x] **Done Criteria:** Verifikasi Rust + Android hijau (`38/38` Rust tests, `22/22` Android unit tests, `lintDebug` bersih); degradasi aman saat API key kosong/offline/gagal teruji. *(Tinggal uji manual end-to-end dengan API key pribadi di HP fisik).*

---

## Fase 5 — Polish, Hardening & Rilis Open Source `v0.1.0` (23 Des 2026) ✅
- [x] Audit keamanan: nol API key/file sensitif di git history & working tree, `allowBackup="false"`, `usesCleartextTraffic="false"`, `network_security_config.xml` loopback-only, nol `android.util.Log` di source main, seluruh modul logika Rust `#![forbid(unsafe_code)]`, dan `cargo audit` aktif di CI.
- [x] Tambahkan CI GitHub Actions (`.github/workflows/ci.yml`): Rust `fmt`/`clippy`/`test`/`audit`, Android `lintDebug`/`testDebugUnitTest`, dan `security-hygiene`.
- [x] Aktifkan & verifikasi R8 minify + resource shrink (`proguard-rules.pro` + `-dontwarn com.gemalto.jp2.JP2Decoder`) + Rust release profile (`lto`, `opt-level = "s"`, `strip`, `panic = "abort"`): APK release **`9.03 MB`** (turun ~68,6% dari debug `28.74 MB`).
- [x] Dukungan signing release APK opsional lewat `android/key.properties` / env vars (di luar repo) + panduan `keytool` & `apksigner`, serta penandatanganan APK rilis pribadi (`assignment-log-v0.1.0-release.apk`, `9.06 MB`).
- [x] Polish kartu **Tentang & Open Source** di `SettingsScreen` (`BuildConfig.VERSION_NAME`, lisensi MIT, link GitHub), lengkapi `README.md`, serta atur deskripsi, homepage & topics repositori GitHub.
- [x] Merge PR #6 (`ci/phase5-hardening-release` → `develop`) & PR #7 (`develop` → `main`), CI GitHub Actions hijau di kedua branch, dan publish GitHub Release **`v0.1.0`** dengan APK signed.
- [x] **Done Criteria (Rilis Final):** Aplikasi `v0.1.0` terverifikasi di HP Android fisik dan siap dipakai harian sebelum kuliah Semester baru dimulai (Februari 2027). *(Opsional: tambahkan screenshot/GIF asli HP ke `docs/assets/` kapan saja.)*

---

## Fase 6 — Evolusi `v0.2.0` & Field Test (Aktif: Des 2026 – Awal Feb 2027) 🔄

Spesifikasi lengkap & arsitektur `v0.2.0` terdokumentasi di `docs/05-v0.2-spec.md`.

### 6.0 — Perencanaan Spesifikasi & Arsitektur `v0.2.0` (23 Des 2026) ✅
- [x] Kunci cakupan `v0.2.0`: **Redesign UI "Vibrant Calm" + Dark/Light Mode + Onboarding 1×**, **Multi-Semester Aktif & Arsip**, dan **Widget Layar Utama Android (*Hari Ini & Deadline Terdekat*)**.
- [x] Susun `docs/05-v0.2-spec.md` (palet Indigo–Violet & 4 gradien Bento/Hero Light+Dark, gaya kartu Opsi A, Onboarding 1× dengan upgrade guard, skema Room `v1 → v2` zero-data-loss + DataStore sync, mode arsip read-only, ADR native `AppWidgetProvider` + `RemoteViews` Material 3, keamanan `exported="false"` `WidgetActionReceiver`, dan matriks verifikasi).

### 6A — Redesign UI "Vibrant Calm", Dark/Light Mode & Onboarding 1× (23 Des 2026) ✅
- [x] Tambah `ThemeMode` (`SYSTEM` | `LIGHT` | `DARK`), `onboardingCompleted` (dengan upgrade guard otomatis bagi user `v0.1.0`), dan `bentoExpanded` ke DataStore & `MainViewModel`.
- [x] Perbarui `Theme.kt` dengan palet Indigo–Violet + `LocalExtendedColors` (4 gradien Mint/Amber/Coral/Sky untuk Light & Dark Mode) + sinkronisasi `enableEdgeToEdge` di `MainActivity` & `ShareCaptureActivity`.
- [x] Buat `OnboardingScreen.kt` (adaptasi Artboard 1 dengan vektor Compose ringan, 2 langkah cepat + live preview tema).
- [x] Redesign `LogScreen` (header bersih + toggle cepat tema, Hero Card gradien, Bento Grid 2×2 collapsible & interaktif filter, kartu tugas gaya Opsi A), `WeekTimelineScreen` (kapsul minggu vertikal Artboard 3 + auto-scroll), `AppBottomNavBar` kustom, kartu **Tampilan & Tema** di `SettingsScreen`, dan selaraskan layar lain.
- [x] **Done Criteria:** `lintDebug`, `testDebugUnitTest` (26/26 passed), `assembleDebug` (`28.74 MB`), `assembleRelease` (**`9.07 MB`**, +0.04 MB) hijau; 0 dependensi baru.

### 6B — Multi-Semester Aktif & Arsip (`feat/phase6b-multi-semester`) (23 Des 2026) ✅
- [x] Tambah `SemesterEntity` (`semesters`), `SemesterSummaryRow`, `SemesterDao`, dan kolom `semesterId` + FK/index pada `courses`, `tasks`, `materials`, `milestones` (Room DB `version = 2`, `exportSchema = true`).
- [x] Implementasi `MIGRATION_1_2` (table-rebuild zero-data-loss via TEMP snapshots & safe FK drop order) + `SeedInitialSemesterCallback` + sinkronisasi satu kali DataStore legacy → Room `semesters.id = 1`.
- [x] Scope seluruh DAO, `AssignmentRepository`, `AlarmScheduler`, `ShareCaptureActivity`, dan `MainViewModel` (`activeSemesterId` vs `viewedSemesterId` + deep-link safety + write guard arsip).
- [x] Tambah UI `SemesterSwitcherSheet`, **Banner Mode Arsip (hanya-baca)**, dan kartu **Kelola Semester** di `SettingsScreen` (selaras desain Vibrant Calm).
- [x] **Done Criteria:** Unit test `MultiSemesterAndMigrationTest` (`MIGRATION_1_2` tervalidasi 1:1 terhadap `2.json` & isolasi multi-semester) hijau; `lintDebug`, `lintVitalRelease`, `testDebugUnitTest` (31/31 passed), `assembleDebug` (`28.74 MB`), `assembleRelease` (**`9.11 MB`**) hijau.

### 6C — Widget Layar Utama Android (`feat/phase6c-home-widget`) (23 Des 2026) ✅
- [x] Tambah `WidgetSnapshotBuilder` (re-use Rust `compute_week_plan` + `compute_tasks_urgency`) + unit test `WidgetSnapshotBuilderTest`.
- [x] Buat layout Material 3 `RemoteViews` serasi palet Indigo–Violet (4×2 resizable 4–6 baris, Light/Dark + Android 12+ rounded corners) & `today_deadline_widget_info.xml` (+ `xml-v31`).
- [x] Implementasi `TodayDeadlineWidgetProvider`, `WidgetActionReceiver` (`android:exported="false"`), dan `TodayDeadlineWidgetUpdater`.
- [x] Hubungkan trigger pembaruan ke `AssignmentLogApp`/`AssignmentRepository`, `BootReceiver`, `ReminderReceiver`, serta tambah `EXTRA_OPEN_QUICK_ADD` di `MainActivity`.
- [x] **Done Criteria:** 0 izin baru & 0 dependensi baru; `WidgetSnapshotBuilderTest` (5/5), `testDebugUnitTest` (36/36), `lintDebug` (0 error & 0 warning di file widget), `lintVitalRelease`, `assembleDebug` (`28.75 MB`), dan `assembleRelease` (**`9.13 MB`**, +20 KB dari 6B) hijau.

### 6D — Field Test & Rilis `v0.2.0` (`chore/phase6d-v0.2-release`) 🔄
- [x] Audit kode Fase 6A–6C & jalur upgrade `v0.1.0 → v0.2.0`: serialisasi `Mutex` pada `ensureSemestersInitialized()`, reset modal penuh saat deep-link widget/notifikasi & inisialisasi preview onboarding dari Semester Aktif, serta penambahan guard CI (`WidgetActionReceiver`/`ReminderReceiver` `exported="false"` & larangan `fallbackToDestructiveMigration`).
- [x] Naikkan `versionCode = 2` / `versionName = "0.2.0"` (`android/app/build.gradle.kts` & `rust/assignment-core/Cargo.toml` + `Cargo.lock`), perbarui `README.md`, dan verifikasi penuh (`38/38` Rust tests, `36/36` Android tests, `lintDebug`/`lintVitalRelease` 0 errors, `app-release-unsigned.apk` = `9.13 MB`).
- [ ] *(Manual di HP fisik)* Tandatangani APK `v0.2.0` dengan keystore luar repo & uji upgrade langsung di atas `v0.1.0` (pastikan data & PDF Semester 6 utuh pasca migrasi `v1 → v2`, onboarding tidak mengganggu user lama, serta fitur tema/Bento/kapsul minggu/multi-semester arsip/widget berjalan mulus).
- [ ] *(Manual)* Merge PR `chore/phase6d-v0.2-release` → `develop` → `main` & publikasikan GitHub Release **`v0.2.0`**.

---

## Backlog `v0.3.0+`
- [ ] Export seluruh semester ke Markdown (kompatibel Obsidian).
- [ ] Backup & restore lokal terenkripsi (JSON/ZIP via Android SAF).
- [ ] OCR foto slide / papan tulis (ML Kit on-device atau multimodal Gemini).
- [ ] Ekstraksi teks file `.pptx` dasar.
