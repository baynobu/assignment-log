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

## Fase 6 — Buffer & Field Test (Aktif: Des 2026 – Awal Feb 2027) 🔄
- [ ] Pemakaian nyata minggu pertama kuliah; kumpulkan bug/friksi kecil di `HANDOFF.md` atau GitHub Issues.
- [ ] Perencanaan fitur v0.2 (export Markdown Obsidian, backup/restore lokal, OCR foto slide, widget).
