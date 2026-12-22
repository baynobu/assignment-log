# HANDOFF.md — Log Serah Terima Konteks

> Dokumen ini berfungsi sebagai memori kerja terakhir `assignment-log` untuk mengantisipasi batas *context window* saat berganti sesi/chat window.
> **Cara pakai di sesi chat baru:** Cukup kirim pesan: *"Baca `AGENTS.md` dan `HANDOFF.md`, lalu lanjutkan langkah berikutnya."*

---

## Status Snapshot
- **Tanggal Update:** 2026-12-22
- **Fase Aktif:** Fase 0 — Perencanaan & Dokumentasi *Source of Truth* (**SELESAI**)
- **Target Rilis MVP:** Awal Februari 2027 (sebelum semester aktif)
- **Repositori Lokal:** `C:\Users\HAMI\Downloads\baynobu\Project\assignment-log`
- **Remote GitHub:** `https://github.com/baynobu/assignment-log.git`
- **Status Git:** Diinisialisasi — `main` (bootstrap `.gitignore`, `LICENSE`, `README.md`), `develop` (sinkron dengan `main`), dan branch kerja **`docs/phase0-source-of-truth`** sudah di-push ke `origin` (menunggu PR & merge manual ke `develop`).
- **Branch Aktif:** `docs/phase0-source-of-truth`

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

---

## Keputusan Kunci (Sudah Terkunci — Jangan Diubah Tanpa Diskusi)
1. **Rust dipakai secara tipis & bernilai nyata** (HTML→Markdown, quick-input rule parser, engine minggu 1–17 / prioritas / jadwal pengingat, prompt builder & validator JSON AI). CRUD Room DB, UI, Keystore, Share Intent, dan `AlarmManager` tetap di Kotlin.
2. **Offline-first & gratis dijalankan tanpa AI:** Tidak ada API key di dalam repo; user bisa memakai 100% fitur pencatatan, minggu 1–17, individu vs kelompok, dan notifikasi offline tanpa mengisi API key.
3. **Log Harian = riwayat tugas masuk hari itu (`assignedDate`)**, bukan jurnal progres harian terpisah (catatan progres tetap bisa ditulis di field catatan tugas).
4. **Dukungan materi MVP:** PDF lokal, URL web modul (GitBook/Codelabs/GitHub Pages → Markdown bersih), foto/teks cepat, dan catatan/insight dosen per minggu. Parsing `.pptx` mentah **ditunda** (di luar MVP).
5. **Kolaborasi PBL:** Tanpa multi-user/login/cloud sync; cukup mode filter `Kelompok / PBL` + field metadata kelompok + checklist sub-tugas sendiri.
6. **Hardware note:** Laptop dev (i5-4200U, 8 GB RAM) → hindari emulator berat bersamaan dengan Docker/Ollama; build dengan `JAVA_HOME` ke JBR Android Studio.

---

## Gotcha / Risiko yang Perlu Diingat
- **Google AI Pro vs AI Studio:** Langganan consumer Google AI Pro terpisah dari kuota API Google AI Studio. Free Tier AI Studio (model Flash / Flash-Lite) sudah cukup untuk penggunaan pribadi 1 orang.
- **Web scraping modul berbasis JS:** Sebagian halaman GitBook/Codelabs merender konten lewat JavaScript; siapkan fallback *paste teks/Markdown manual* jika fetch HTML statis kosong atau terlalu pendek.
- **HTTP Ollama lokal vs `usesCleartextTraffic`:** Default tetap `false`; jika fitur Ollama HTTP LAN ditambahkan di Fase 4, pastikan ditangani aman lewat Network Security Config khusus jaringan privat atau HTTPS/Tailscale, bukan membuka cleartext global.
- **GitHub `main` / `develop` workflow:** Agent melakukan commit & push otomatis secara atomic di branch kerja (`feat/*`, `docs/*`, dll.); **PR dan merge dilakukan manual oleh user**. Jangan merge sendiri ke `develop`/`main`.

---

## Next Action (Tepat untuk Sesi Berikutnya)
1. *(Manual oleh user)* Buka PR `docs/phase0-source-of-truth` → `develop` di GitHub dan merge.
2. Setelah `develop` ter-update, masuk ke **Fase 1 — Bootstrap Rust Core (`docs/04-roadmap.md`)**:
   - `git checkout develop && git pull origin develop`
   - Buat branch `feat/phase1-rust-core` dari `develop`.
   - Scaffold `rust/Cargo.toml` (workspace) + `rust/assignment-core/` dengan `#![forbid(unsafe_code)]` (di modul logika) & `#![deny(clippy::unwrap_used, clippy::expect_used)]`.
   - Implementasikan & unit test modul murni pertama di `assignment-core`:
     - `envelope.rs` (format JSON `ok`/`error`)
     - `week_engine.rs` (kalkulasi Minggu ke-1..17 & milestone UTS/UAS/Presentasi PBL)
     - `quick_parser.rs` (ekstrak `(PBL)`, `DL <tanggal>`, tipe tugas, minggu)
     - `reminder_engine.rs` (aturan notifikasi bertingkat & digest)
   - Commit atomic + push otomatis ke `origin/feat/phase1-rust-core`, perbarui `HANDOFF.md`, lalu konfirmasi ke user untuk PR & merge manual.

---

## Log Sesi
| Tanggal | Ringkasan | Hasil Verifikasi |
| :--- | :--- | :--- |
| 2026-12-22 | Brainstorming, penguncian stack A & nama `assignment-log`, pembuatan paket docs *Source of Truth* + catatan Obsidian | Docs-only (belum ada kode) |
