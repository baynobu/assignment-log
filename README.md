# assignment-log

Aplikasi Android **open-source, ringan, dan *local-first*** untuk mencatat log tugas kuliah harian, memantau deadline dalam struktur semester 1–17 minggu, memisahkan tugas **Individu vs Kelompok (PBL)**, mengelola materi kuliah (**PDF & web modul → Markdown**), dan memanfaatkan **AI kontekstual (BYOK)** untuk memecah tugas menjadi langkah kerja yang jelas.

Dibangun dengan **Kotlin + Jetpack Compose (Material 3) + Room** dan **Rust Core tipis (`assignment-core`) via JNI**.

> **Status:** Perencanaan / pra-implementasi (`v0.0.1-docs`). Target MVP siap pakai sebelum semester aktif awal Februari 2027.

---

## Kenapa Dibuat?
Mencatat tugas kuliah di aplikasi catatan serba-bisa sering terasa berat saat dibuka di HP, tidak punya notifikasi deadline proaktif, membuat slide/link modul tercecer di grup WhatsApp, dan menyulitkan pemisahan antara tugas individu dengan proyek kelompok (PBL).

`assignment-log` menyelesaikan itu dengan prinsip:
- **Instan & Offline-First:** Semua tugas dan materi tersimpan di database lokal (Room/SQLite). Tanpa akun, tanpa login, tanpa cloud wajib.
- **Struktur Semester 1–17 Minggu:** Mengikuti ritme perkuliahan nyata lengkap dengan milestone **UTS**, **Presentasi PBL**, dan **UAS**.
- **Individu vs Kelompok (PBL):** Filter dan penandaan jelas agar beban koordinasi kelompok tidak tenggelam di antara tugas harian.
- **Share Langsung dari WhatsApp / Browser:** Kirim link modul praktikum, teks pengumuman, atau file PDF langsung ke log tugas hari ini.
- **Web Modul → Markdown:** Ubah halaman web praktikum (GitBook, GitHub Pages, Codelabs) menjadi Markdown bersih yang tersimpan offline—dan bisa langsung disalin (*Copy Markdown*) ke workflow belajar atau *coding agent* kamu.
- **BYOK AI Kontekstual (Opsional):** Masukkan Gemini API Key milikmu sendiri (atau endpoint Ollama lokal) di menu Settings. AI membantu mengekstrak syarat tugas dari materi dan menyarankan langkah pengerjaan—bukan sekadar tab chatbot kosong. **100% fitur inti tetap jalan meski tanpa AI.**

---

## Fitur MVP (Rencana v0.1.0)
- [ ] **Log Tugas Harian** — Riwayat tugas yang masuk per hari (*assigned date*) + quick-add cepat.
- [ ] **Timeline Semester (Minggu 1–17)** — Termasuk penanda milestone UTS, Presentasi PBL, dan UAS.
- [ ] **Pemisahan Individu vs Kelompok / PBL** — Tab/filter cepat, nama proyek/kelompok, dan checklist syarat/sub-tugas.
- [ ] **Catatan / Insight Dosen** — Simpan poin penting perkuliahan langsung menempel di minggu & mata kuliah terkait.
- [ ] **Input Materi** — Lampirkan PDF lokal, paste/Share URL web modul (→ Markdown offline), atau teks/catatan cepat.
- [ ] **Notifikasi Lokal Offline** — Pengingat bertingkat berbasis `AlarmManager` + `BootReceiver` (aman pasca-restart) dan digest harian.
- [ ] **Asisten AI (BYOK)** — Ekstrak judul/syarat tugas dari materi, pecah tugas jadi checklist, dan rekomendasi *"mulai dari mana"* (Gemini Free Tier default; Ollama lokal opsional).

---

## Arsitektur Singkat

```text
┌──────────────────────────────────────────────────────────┐
│ Android App (Kotlin + Jetpack Compose Material 3)        │
│ - UI Screens & Navigation   - Room DB (SQLite local)     │
│ - Android Keystore (BYOK)   - OkHttp (AI & fetch URL)    │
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
Aplikasi pencatat tugas tidak butuh Rust untuk CRUD database—Room/Kotlin sudah sangat cepat. Rust dipilih khusus untuk logika pemrosesan murni yang deterministik, bebas *panic* (`#![deny(clippy::unwrap_used)]`), mudah diuji cepat lewat `cargo test`, dan berpotensi *reusable* di luar Android.

---

## Privasi & Keamanan (BYOK)
- **Nol API key di repositori:** Pengguna memasukkan API key sendiri lewat menu Settings.
- **Penyimpanan aman:** API key disimpan lokal dengan enkripsi **Android Keystore / EncryptedSharedPreferences**.
- **Tanpa telemetry / iklan / Firebase:** Data tugas hanya hidup di perangkatmu. Data hanya keluar jika kamu sendiri menekan aksi fetch URL modul atau aksi AI.

---

## Struktur Repositori
```text
assignment-log/
├── AGENTS.md                 # Panduan kerja developer & AI agent
├── HANDOFF.md                # Log konteks terakhir antar sesi
├── README.md
├── docs/
│   ├── 01-product-spec.md    # Spec produk, MVP, dan daftar Not Doing
│   ├── 02-architecture.md    # Skema DB, kontrak JNI Rust, AI BYOK
│   ├── 03-ui-wireflow.md     # Alur layar & spesifikasi Material 3
│   └── 04-roadmap.md         # Roadmap 6 fase menuju rilis v0.1.0
├── rust/                     # (Fase 1) Cargo workspace & assignment-core
└── android/                  # (Fase 2) Proyek Android Kotlin + Compose
```

---

## Build & Verifikasi *(tersedia setelah Fase 1–2)*
Prasyarat: JDK 17+, Android SDK & NDK, Rust toolchain (`rustup`), `cargo-ndk`, dan Visual Studio C++ Build Tools (khusus host test di Windows).

```powershell
# Rust core tests & lint
cd rust
cargo fmt --all -- --check
cargo clippy --all-targets -- -D warnings
cargo test --all-targets

# Build native .so untuk Android
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../android/app/src/main/jniLibs build --release

# Build & test Android
cd ../android
./gradlew lintDebug testDebugUnitTest assembleDebug
```

---

## Lisensi
Dirilis secara open-source di bawah lisensi [MIT](LICENSE).
