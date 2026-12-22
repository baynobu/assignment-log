# HANDOFF.md — Log Serah Terima Konteks

> Dokumen ini berfungsi sebagai memori kerja terakhir `assignment-log` untuk mengantisipasi batas *context window* saat berganti sesi/chat window.
> **Cara pakai di sesi chat baru:** Cukup kirim pesan: *"Baca `AGENTS.md` dan `HANDOFF.md`, lalu lanjutkan langkah berikutnya."*

---

## Status Snapshot
- **Tanggal Update:** 2026-12-22
- **Fase Aktif:** Fase 2 — Android Scaffold, JNI Bridge & Room DB (**SELESAI**)
- **Target Rilis MVP:** Awal Februari 2027 (sebelum semester aktif)
- **Repositori Lokal:** `C:\Users\HAMI\Downloads\baynobu\Project\assignment-log`
- **Remote GitHub:** `https://github.com/baynobu/assignment-log.git`
- **Status Git:** PR Fase 1 (`feat/phase1-rust-core`) sudah di-merge ke `develop` (`c4ac374`). Branch kerja **`feat/phase2-android-mvp-core`** berisi 5 commit atomic dan sudah di-push ke `origin` (menunggu PR & merge manual ke `develop`).
- **Branch Aktif:** `feat/phase2-android-mvp-core`

---

## Yang Sudah Selesai
- **Brainstorming & validasi konsep** (mengganti Notion Semester 5 yang lambat & pasif):
  - Stack final dikunci: **Opsi A — Native Android (Kotlin + Jetpack Compose Material 3 + Room + AlarmManager) + Rust Core tipis (`assignment-core` via JNI `cargo-ndk`)**.
  - Nama proyek dikunci: **`assignment-log`**, package `io.github.baynobu.assignmentlog`, target **open-source GitHub portfolio**.
  - Pendekatan AI: **BYOK (Bring Your Own Key)** dengan default **Gemini API (Free Tier)** dan abstraksi `AiProvider` agar **Ollama lokal** (LAN/Tailscale) bisa ditambahkan di Settings.
- **Paket dokumentasi Source of Truth dibuat:**
  - `AGENTS.md` — Aturan kerja developer & AI agent.
  - `HANDOFF.md` — Dokumen ini.
  - `README.md` — Draft README open-source.
  - `docs/01-product-spec.md` — One-pager produk, MVP scope, acceptance criteria, & *Not Doing*.
  - `docs/02-architecture.md` — Pembagian Kotlin vs Rust, skema Room DB, kontrak JNI JSON, BYOK AI, pipeline URL → Markdown, keamanan & notifikasi.
  - `docs/03-ui-wireflow.md` — Navigasi, Mermaid wireflow, spesifikasi layar Material 3.
  - `docs/04-roadmap.md` — Checklist eksekusi 6 fase menuju rilis Februari 2027.
- **Catatan Obsidian dibuat:** `Personal Vault/01-Projects/assignment-log - Architecture & Status.md`.
- **Fase 1 — Rust Core (`rust/assignment-core`) selesai & terverifikasi:**
  - Workspace `rust/Cargo.toml` (release profile `lto`, `opt-level = "s"`, `strip`, `panic = "abort"`), `rust/Cargo.lock` ter-commit, dan crate `rust/assignment-core` (`cdylib` + `rlib`, hanya dependensi `serde` & `serde_json`).
  - Lints aman & *panic-free* aktif di seluruh crate dan modul logika: `#![forbid(unsafe_code)]` dan `#![deny(clippy::unwrap_used, clippy::expect_used)]`.
  - `rust/assignment-core/src/envelope.rs` — Kontrak JSON `ApiEnvelope<T>` (`ok`/`data`/`error`), `ErrorCode`, `CoreError`, `decode_request`, `encode_result`.
  - `rust/assignment-core/src/models.rs` — Enum domain bersama (`WorkMode`, `TaskType`, `MilestoneKind`, `UrgencyLevel`, `ReminderKind`) berformat `SCREAMING_SNAKE_CASE`.
  - `rust/assignment-core/src/date_utils.rs` — Kalender Gregorian murni (`CivilDate`, algoritma Howard Hinnant, validasi kabisat, ISO weekday, konversi epoch-ms ↔ waktu lokal dengan `tz_offset_minutes` eksplisit).
  - `rust/assignment-core/src/week_engine.rs` — `compute_week_plan` / `compute_week_plan_json` (Minggu 1–17, status semester, hitung mundur milestone UTS/PBL/UAS) dan `compute_tasks_urgency` / `compute_tasks_urgency_json` (7 level urgensi + bonus prioritas PBL).
  - `rust/assignment-core/src/quick_parser.rs` — `parse_quick_input` / `parse_quick_input_json` (deteksi `(PBL)`/kelompok, `DL <tanggal>` relatif/numerik/bulan ID-EN + rollover tahun, `minggu ke-N` + fallback `semesterStartIso`, pencocokan `shortCode`/nama matkul, klasifikasi `TaskType`, dan `confidence`).
  - `rust/assignment-core/src/reminder_engine.rs` — `compute_reminders` / `compute_reminders_json` (pengingat bertingkat H-3/H-1/H-0 dengan prefix `[PBL]`, daily morning digest, pengingat mingguan tugas tanpa deadline, terurut deterministik).
  - **Hasil Verifikasi:** `cargo fmt --all -- --check` (0 diff), `cargo clippy --all-targets -- -D warnings` (0 warnings), `cargo test --all-targets` (**23/23 tests passed**).
- **Fase 2 — Android Scaffold, JNI Bridge & Room DB selesai & terverifikasi:**
  - **Rust JNI FFI (`rust/assignment-core/src/ffi.rs`):** 4 entrypoint statis *panic-safe* (`catch_unwind`) untuk `RustCoreBridge` (`nativeComputeWeekPlan`, `nativeComputeTasksUrgency`, `nativeParseQuickInput`, `nativeComputeReminders`), tetap menjaga `#![forbid(unsafe_code)]` di seluruh 6 modul logika murni.
  - **Build Native `.so` (3 ABI via `cargo ndk`, gitignored):** `arm64-v8a` (484.5 KB), `armeabi-v7a` (331.2 KB), `x86_64` (533.1 KB).
  - **Android Scaffold (`android/`):** Gradle `9.3.1` wrapper (`gradlew`/`gradlew.bat`), AGP `8.13.1`, Kotlin `2.3.0`, KSP `2.3.16`, Compose BOM `2024.12.01`, Room `2.7.2`, DataStore `1.1.1`, `kotlinx-serialization-json` `1.7.3`, `allowBackup="false"`, `usesCleartextTraffic="false"`, `data_extraction_rules.xml`, dan ProGuard keep rules untuk JNI + serialization.
  - **JNI Bridge & DTOs (`core/CoreModels.kt`, `core/RustCoreBridge.kt`):** Kontrak JSON 1:1 dengan Rust + `JvmCoreFallback` untuk unit test/Preview JVM + unit test `RustCoreDtoTest.kt`.
  - **Room DB & DataStore (`data/`):** 6 entitas lengkap (`CourseEntity`, `TaskEntity`, `TaskChecklistItemEntity`, `MaterialEntity`, `TaskMaterialCrossRef`, `MilestoneEntity`), relasi `TaskWithDetails`, seed otomatis milestone default (Minggu 8 `UTS`, Minggu 16 `Presentasi PBL`, Minggu 17 `UAS`), `SemesterPreferencesRepository`, `AssignmentRepository`, dan `AppTypeConvertersTest.kt`.
  - **UI Material 3 Offline (`ui/`):** 4-tab NavigationBar (`LogScreen` + Strip Prioritas + Filter + grouping `assignedDate`, `WeekTimelineScreen` Minggu 1–17 + Insight Dosen, `GroupPblScreen`, `MaterialsScreen`), `QuickAddSheet` dengan live preview `quick_parser` Rust, `TaskDetailScreen` dengan checklist manual, dan `SettingsScreen` (Semester, Milestone, Matkul).
  - **Hasil Verifikasi:**
    - Rust: `cargo fmt --all -- --check` OK, `cargo clippy --all-targets -- -D warnings` 0 warning, `cargo test --all-targets` **25/25 passed**.
    - Android: `./gradlew.bat lintDebug testDebugUnitTest assembleDebug --no-daemon` **BUILD SUCCESSFUL** (`app-debug.apk` = **18.34 MB**).

---

## Keputusan Kunci (Sudah Terkunci — Jangan Diubah Tanpa Diskusi)
1. **Rust dipakai secara tipis & bernilai nyata** (HTML→Markdown, quick-input rule parser, engine minggu 1–17 / prioritas / jadwal pengingat, prompt builder & validator JSON AI). CRUD Room DB, UI, Keystore, Share Intent, dan `AlarmManager` tetap di Kotlin.
2. **Offline-first & gratis dijalankan tanpa AI:** Tidak ada API key di dalam repo; user bisa memakai 100% fitur pencatatan, minggu 1–17, individu vs kelompok, dan notifikasi offline tanpa mengisi API key.
3. **Log Harian = riwayat tugas masuk hari itu (`assignedDate`)**, bukan jurnal progres harian terpisah (catatan progres tetap bisa ditulis di field catatan tugas).
4. **Dukungan materi MVP:** PDF lokal, URL web modul (GitBook/Codelabs/GitHub Pages → Markdown bersih), foto/teks cepat, dan catatan/insight dosen per minggu. Parsing `.pptx` mentah **ditunda** (di luar MVP).
5. **Kolaborasi PBL:** Tanpa multi-user/login/cloud sync; cukup mode filter `Kelompok / PBL` + field metadata kelompok + checklist sub-tugas sendiri.
6. **Hardware note:** Laptop dev (i5-4200U, 8 GB RAM) → hindari emulator berat bersamaan dengan Docker/Ollama; build dengan `JAVA_HOME` ke JBR Android Studio.
7. **Zero-bloat Rust date/parser core (Fase 1):** Kalender Gregorian (`date_utils.rs`) dan `quick_parser.rs` ditulis murni dengan Rust `std` (tanpa crate `chrono`/`regex`), menghasilkan hanya 11 paket di `Cargo.lock` dan kompilasi < 4 detik. `ReminderSettings` & `UrgencyRequest` menerima `timezoneOffsetMinutes` eksplisit (default `+420` WIB) agar hasil deterministik lintas laptop WIB dan runner CI UTC.
8. **Toolchain Android 2026 di Windows 10 8 GB RAM (Fase 2):** Android Studio JBR (`OpenJDK 25.0.2`) + Gradle `9.3.1` + AGP `8.13.1` + Kotlin `2.3.0` + KSP `2.3.16` + Room `2.7.2` terverifikasi stabil dengan `org.gradle.daemon=false` dan `--no-daemon`. `RustCoreBridge` memakai `@JvmStatic external fun` agar JNI signature cocok `JClass<'_>`, dengan `JvmCoreFallback` saat unit test JVM host (di mana `.so` Android tidak dimuat).

---

## Gotcha / Risiko yang Perlu Diingat
- **Google AI Pro vs AI Studio:** Langganan consumer Google AI Pro terpisah dari kuota API Google AI Studio. Free Tier AI Studio (model Flash / Flash-Lite) sudah cukup untuk penggunaan pribadi 1 orang.
- **Web scraping modul berbasis JS:** Sebagian halaman GitBook/Codelabs merender konten lewat JavaScript; siapkan fallback *paste teks/Markdown manual* jika fetch HTML statis kosong atau terlalu pendek.
- **HTTP Ollama lokal vs `usesCleartextTraffic`:** Default tetap `false`; jika fitur Ollama HTTP LAN ditambahkan di Fase 4, pastikan ditangani aman lewat Network Security Config khusus jaringan privat atau HTTPS/Tailscale, bukan membuka cleartext global.
- **GitHub `main` / `develop` workflow:** Agent melakukan commit & push otomatis secara atomic di branch kerja (`feat/*`, `docs/*`, dll.); **PR dan merge dilakukan manual oleh user**. Jangan merge sendiri ke `develop`/`main`.

---

## Next Action (Tepat untuk Sesi Berikutnya)
1. *(Manual oleh user)* Buka PR `feat/phase2-android-mvp-core` → `develop` di GitHub dan merge.
2. Setelah `develop` ter-update, masuk ke **Fase 3 — Notifikasi Offline, Materi & Share Sheet WA (`docs/04-roadmap.md`)**:
   - `git checkout develop` lalu `git pull origin develop`
   - Buat branch `feat/phase3-notifications-materials-share` dari `develop`.
   - Implementasikan notifikasi offline (`AlarmScheduler`, `ReminderReceiver`, `BootReceiver`) yang memanggil `RustCoreBridge.computeReminders(...)` dengan fallback aman untuk `SCHEDULE_EXACT_ALARM` Android 12+.
   - Implementasikan `rust/assignment-core/src/html_to_md.rs` + binding JNI di `ffi.rs` & `RustCoreBridge.kt` + rebuild 3 ABI `.so` via `cargo ndk`.
   - Implementasikan fetch URL modul (`OkHttp`) + fallback *paste Markdown manual*, lampiran **PDF lokal** (salin ke `filesDir/materials/` + ekstraksi teks), upgrade **Tab `Materi`** lengkap dengan Viewer Markdown & tombol **`Copy Markdown`**, serta **`ShareCaptureActivity`** (`ACTION_SEND` teks/URL/PDF dari WhatsApp & browser).
   - Verifikasi Rust (`fmt`/`clippy`/`test`) + Android (`lintDebug testDebugUnitTest assembleDebug`), commit atomic + push ke `origin/feat/phase3-notifications-materials-share`, perbarui `HANDOFF.md`, lalu konfirmasi PR manual ke user.

---

## Log Sesi
| Tanggal | Ringkasan | Hasil Verifikasi |
| :--- | :--- | :--- |
| 2026-12-22 | Brainstorming, penguncian stack A & nama `assignment-log`, pembuatan paket docs *Source of Truth* + catatan Obsidian | Docs-only (belum ada kode) |
| 2026-12-22 | Fase 1 (`feat/phase1-rust-core`): bootstrap Rust workspace `assignment-core` + implementasi `envelope`, `models`, `date_utils`, `week_engine`, `quick_parser`, `reminder_engine` + update docs | `cargo fmt` OK, `cargo clippy --all-targets -- -D warnings` 0 warning, `cargo test --all-targets` 23/23 passed |
| 2026-12-22 | Fase 2 (`feat/phase2-android-mvp-core`): Rust `ffi.rs` + 3-ABI `cargo ndk` `.so`, Android Gradle 9.3.1/Compose/Room/DataStore scaffold, `RustCoreBridge.kt`, 6-entitas Room DB + seed milestone, layar inti MVP offline (`Log`, `Minggu`, `Kelompok`, `Materi`, `QuickAdd`, `Detail`, `Settings`) | Rust: `fmt`/`clippy` OK, 25/25 tests passed; Android: `lintDebug`, `testDebugUnitTest`, `assembleDebug` (`18.34 MB` APK) BUILD SUCCESSFUL |
