# HANDOFF.md — Log Serah Terima Konteks

> Dokumen ini berfungsi sebagai memori kerja terakhir `assignment-log` untuk mengantisipasi batas *context window* saat berganti sesi/chat window.
> **Cara pakai di sesi chat baru:** Cukup kirim pesan: *"Baca `AGENTS.md` dan `HANDOFF.md`, lalu lanjutkan langkah berikutnya."*

---

## Status Snapshot
- **Tanggal Update:** 2026-12-22
- **Fase Aktif:** Fase 1 — Bootstrap Rust Core (**SELESAI**)
- **Target Rilis MVP:** Awal Februari 2027 (sebelum semester aktif)
- **Repositori Lokal:** `C:\Users\HAMI\Downloads\baynobu\Project\assignment-log`
- **Remote GitHub:** `https://github.com/baynobu/assignment-log.git`
- **Status Git:** PR Fase 0 (`docs/phase0-source-of-truth`) sudah di-merge ke `develop` (`6682095`). Branch kerja **`feat/phase1-rust-core`** berisi 5 commit atomic dan sudah di-push ke `origin` (menunggu PR & merge manual ke `develop`).
- **Branch Aktif:** `feat/phase1-rust-core`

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

---

## Keputusan Kunci (Sudah Terkunci — Jangan Diubah Tanpa Diskusi)
1. **Rust dipakai secara tipis & bernilai nyata** (HTML→Markdown, quick-input rule parser, engine minggu 1–17 / prioritas / jadwal pengingat, prompt builder & validator JSON AI). CRUD Room DB, UI, Keystore, Share Intent, dan `AlarmManager` tetap di Kotlin.
2. **Offline-first & gratis dijalankan tanpa AI:** Tidak ada API key di dalam repo; user bisa memakai 100% fitur pencatatan, minggu 1–17, individu vs kelompok, dan notifikasi offline tanpa mengisi API key.
3. **Log Harian = riwayat tugas masuk hari itu (`assignedDate`)**, bukan jurnal progres harian terpisah (catatan progres tetap bisa ditulis di field catatan tugas).
4. **Dukungan materi MVP:** PDF lokal, URL web modul (GitBook/Codelabs/GitHub Pages → Markdown bersih), foto/teks cepat, dan catatan/insight dosen per minggu. Parsing `.pptx` mentah **ditunda** (di luar MVP).
5. **Kolaborasi PBL:** Tanpa multi-user/login/cloud sync; cukup mode filter `Kelompok / PBL` + field metadata kelompok + checklist sub-tugas sendiri.
6. **Hardware note:** Laptop dev (i5-4200U, 8 GB RAM) → hindari emulator berat bersamaan dengan Docker/Ollama; build dengan `JAVA_HOME` ke JBR Android Studio.
7. **Zero-bloat Rust date/parser core (Fase 1):** Kalender Gregorian (`date_utils.rs`) dan `quick_parser.rs` ditulis murni dengan Rust `std` (tanpa crate `chrono`/`regex`), menghasilkan hanya 11 paket di `Cargo.lock` dan kompilasi < 4 detik. `ReminderSettings` & `UrgencyRequest` menerima `timezoneOffsetMinutes` eksplisit (default `+420` WIB) agar hasil deterministik lintas laptop WIB dan runner CI UTC.

---

## Gotcha / Risiko yang Perlu Diingat
- **Google AI Pro vs AI Studio:** Langganan consumer Google AI Pro terpisah dari kuota API Google AI Studio. Free Tier AI Studio (model Flash / Flash-Lite) sudah cukup untuk penggunaan pribadi 1 orang.
- **Web scraping modul berbasis JS:** Sebagian halaman GitBook/Codelabs merender konten lewat JavaScript; siapkan fallback *paste teks/Markdown manual* jika fetch HTML statis kosong atau terlalu pendek.
- **HTTP Ollama lokal vs `usesCleartextTraffic`:** Default tetap `false`; jika fitur Ollama HTTP LAN ditambahkan di Fase 4, pastikan ditangani aman lewat Network Security Config khusus jaringan privat atau HTTPS/Tailscale, bukan membuka cleartext global.
- **GitHub `main` / `develop` workflow:** Agent melakukan commit & push otomatis secara atomic di branch kerja (`feat/*`, `docs/*`, dll.); **PR dan merge dilakukan manual oleh user**. Jangan merge sendiri ke `develop`/`main`.

---

## Next Action (Tepat untuk Sesi Berikutnya)
1. *(Manual oleh user)* Buka PR `feat/phase1-rust-core` → `develop` di GitHub dan merge.
2. Setelah `develop` ter-update, masuk ke **Fase 2 — Android Scaffold, JNI Bridge & Room DB (`docs/04-roadmap.md`)**:
   - `git checkout develop` lalu `git pull origin develop`
   - Buat branch `feat/phase2-android-mvp-core` dari `develop`.
   - Tambahkan `jni` + modul terisolasi `rust/assignment-core/src/ffi.rs` (pindahkan `#![forbid(unsafe_code)]` tetap di semua modul logika, hanya lapisan JNI di `ffi.rs` yang mengekspos fungsi `Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_*`) lalu build 3 ABI `.so` via `cargo ndk`.
   - Scaffold proyek Android di `android/` (Kotlin + Jetpack Compose Material 3 + Room + DataStore + `kotlinx.serialization`) + `RustCoreBridge.kt` + skema Room DB (`Course`, `Task`, `TaskChecklistItem`, `Material`, `TaskMaterialCrossRef`, `Milestone`) & layar inti MVP offline (`Log`, `Quick Add`, `Minggu 1–17`, `Kelompok`, `Detail Tugas`, `Settings`).
   - Pastikan `./gradlew lintDebug testDebugUnitTest assembleDebug` hijau, commit atomic + push ke `origin/feat/phase2-android-mvp-core`, perbarui `HANDOFF.md`, lalu konfirmasi PR manual ke user.

---

## Log Sesi
| Tanggal | Ringkasan | Hasil Verifikasi |
| :--- | :--- | :--- |
| 2026-12-22 | Brainstorming, penguncian stack A & nama `assignment-log`, pembuatan paket docs *Source of Truth* + catatan Obsidian | Docs-only (belum ada kode) |
| 2026-12-22 | Fase 1 (`feat/phase1-rust-core`): bootstrap Rust workspace `assignment-core` + implementasi `envelope`, `models`, `date_utils`, `week_engine`, `quick_parser`, `reminder_engine` + update docs | `cargo fmt` OK, `cargo clippy --all-targets -- -D warnings` 0 warning, `cargo test --all-targets` 23/23 passed |
