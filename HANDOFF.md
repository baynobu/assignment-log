# HANDOFF.md — Log Serah Terima Konteks

> Dokumen ini berfungsi sebagai memori kerja terakhir `assignment-log` untuk mengantisipasi batas *context window* saat berganti sesi/chat window.
> **Cara pakai di sesi chat baru:** Cukup kirim pesan: *"Baca `AGENTS.md` dan `HANDOFF.md`, lalu lanjutkan langkah berikutnya."*

---

## Status Snapshot
- **Tanggal Update:** 2026-12-23
- **Fase Aktif:** Fase 6 — Evolusi `v0.2.0` & Field Test (**Spesifikasi `v0.2.0` Selesai — Siap Masuk Sub-Fase 6A**)
- **Target Rilis MVP:** Awal Februari 2027 *(tercapai lebih awal: **`v0.1.0` rilis 23 Des 2026**)*
- **Repositori Lokal:** `C:\Users\HAMI\Downloads\baynobu\Project\assignment-log`
- **Remote GitHub:** `https://github.com/baynobu/assignment-log.git`
- **Status Git:** PR #8 (`docs/phase5-released` → `develop`, `a0679f1`) sudah di-merge. Branch kerja **`docs/phase6-v0.2-plan`** bercabang dari `develop` berisi `docs/05-v0.2-spec.md` serta pembaruan `docs/04-roadmap.md` & `HANDOFF.md` (menunggu PR & merge manual ke `develop`).
- **Branch Aktif:** `docs/phase6-v0.2-plan`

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
  - `docs/04-roadmap.md` — Checklist eksekusi 6 fase menuju rilis Februari 2027 & evolusi `v0.2.0`.
  - `docs/05-v0.2-spec.md` — Spesifikasi produk & arsitektur teknis `v0.2.0` (Multi-Semester Aktif/Arsip + Home Screen Widget).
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
- **Fase 3 — Notifikasi Offline, Materi & Share Sheet WA selesai & terverifikasi:**
  - **Rust HTML → Markdown (`rust/assignment-core/src/html_to_md.rs` + `ffi.rs`):** Konverter murni Rust `std` (`#![forbid(unsafe_code)]`, tanpa crate eksternal) yang memilih `<main>`/`<article>`, membuang nav/sidebar/script/style/footer, mempertahankan heading, code block berfencing, list bersarang, blockquote, link relatif, dan tabel GFM, serta mendeteksi `looksLikeEmptyJsPage` untuk memicu fallback paste manual. Binding JNI `nativeConvertHtmlToMarkdown` + DTO `HtmlToMarkdownRequestDto`/`HtmlToMarkdownResponseDto` di `RustCoreBridge.kt`.
  - **Build Native `.so` terbaru (3 ABI via `cargo ndk`, gitignored):** `arm64-v8a` (525.2 KB), `armeabi-v7a` (358.6 KB), `x86_64` (579.9 KB).
  - **Notifikasi Offline (`notifications/`):** `NotificationHelper` (channel `assignment_deadlines` & `assignment_digest`, deep-link `EXTRA_OPEN_TASK_ID` ke `MainActivity`), `AlarmScheduler` (memanggil `RustCoreBridge.computeReminders`, pelacakan request code deterministik FNV-1a, `setExactAndAllowWhileIdle` dengan fallback aman `setAndAllowWhileIdle` untuk Android 12+), `ReminderReceiver`, `BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`), penjadwalan ulang otomatis di `AssignmentRepository`/`AssignmentLogApp`, serta kartu pengaturan **Notifikasi Offline** di `SettingsScreen`.
  - **Pipeline Materi Web & PDF (`network/WebModuleFetcher.kt`, `pdf/PdfStorageAndExtractor.kt`, `FileProvider`):** Fetch URL HTTPS via `OkHttp 4.12.0` (batas body 2 MB, menolak cleartext HTTP sesuai `usesCleartextTraffic="false"`) → Rust `html_to_md` + fallback paste Markdown manual; salin PDF lokal ke `filesDir/materials/` + ekstraksi teks via `pdfbox-android 2.0.27.0` + `FileProvider` untuk membuka PDF offline.
  - **UI Materi, Viewer Markdown & Task Linking (`ui/`):** Upgrade `MaterialsScreen` (3 tombol tambah: URL Modul / Pilih PDF / Insight & Teks, filter jenis & matkul, tombol cepat `Copy MD`), `MaterialViewerScreen` + `MarkdownContentView` (render heading/code/list/quote/tabel, toggle Raw Markdown, **`Copy Markdown`**, **Buka PDF**, **Edit/Tempel Markdown**, **Kaitkan ke Tugas**), serta seksi **Materi Terkait** di `TaskDetailScreen` dan **Materi Minggu Ini** di `WeekTimelineScreen`.
  - **Share Sheet WA & Browser (`share/ShareCaptureActivity.kt`):** Mendukung `ACTION_SEND` `text/plain` (teks tugas WA via `quick_parser`, URL modul → konversi Markdown, atau Insight Dosen) dan `application/pdf` (salin offline + opsi langsung buat & kaitkan tugas), langsung kembali ke aplikasi asal setelah simpan.
  - **Hasil Verifikasi:**
    - Rust: `cargo fmt --all -- --check` OK, `cargo clippy --all-targets -- -D warnings` 0 warning, `cargo test --all-targets` **31/31 passed**.
    - Android: `./gradlew.bat lintDebug testDebugUnitTest assembleDebug --no-daemon` **BUILD SUCCESSFUL** (0 lint errors, 0 Kotlin compiler warnings, **16/16 unit tests passed**, `app-debug.apk` = **28.05 MB** debug unminified).
- **Fase 4 — Integrasi AI BYOK Kontekstual selesai & terverifikasi:**
  - **Rust AI Schema (`rust/assignment-core/src/ai_schema.rs` + `ffi.rs`):** Implementasi `#![forbid(unsafe_code)]` untuk `build_ai_prompt` (`EXTRACT_TASK`, `BREAKDOWN_STEPS`, `START_GUIDE` dengan pemotongan UTF-8 aman sesuai `maxContextChars` provider) dan `validate_ai_response` (ekstraksi JSON toleran terhadap ```` ```json ```` / teks pengantar / snake_case / array objek, sanitasi tanggal `deadlineIso` via `CivilDate::parse_iso`, serta deduplikasi daftar syarat/langkah). Binding JNI `nativeBuildAiPrompt` & `nativeValidateAiResponse` + DTO & fallback JVM di `CoreModels.kt`/`RustCoreBridge.kt`.
  - **Build Native `.so` terbaru (3 ABI via `cargo ndk`, gitignored):** `arm64-v8a` (577.7 KB), `armeabi-v7a` (390.1 KB), `x86_64` (639.2 KB).
  - **Keamanan Keystore & Multi-Provider BYOK (`data/prefs/SecureKeyStore.kt`, `ai/`, `res/xml/network_security_config.xml`):**
    - `SecureKeyStore` mengenkripsi `gemini_api_key` menggunakan **AndroidKeyStore AES-256-GCM** langsung tanpa dependensi `security-crypto` yang deprecated; hanya menampilkan key termask (`AIza••••1234`) di UI dan tidak pernah mencatat key ke log.
    - `GeminiProvider` memakai endpoint resmi `generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` dengan header `x-goog-api-key` (bukan query string), default `gemini-2.5-flash-lite` (opsi `gemini-2.5-flash`), batas konteks 28.000 karakter, dan `testConnection()`.
    - `OllamaProvider` memakai `/api/chat` (`stream=false`, `format="json"`, batas konteks 8.000 karakter untuk model 1B–3B) & `/api/tags` untuk tes koneksi; mewajibkan HTTPS (Tailscale Serve/reverse proxy) kecuali loopback (`localhost`/`127.0.0.1`/`10.0.2.2` via `adb reverse tcp:11434 tcp:11434`) yang diizinkan secara ketat di `network_security_config.xml` sementara cleartext global tetap `false`.
    - `AiAssistantService` mengorkestrasi `RustCoreBridge.buildAiPrompt` → `AiProvider.generate` → `RustCoreBridge.validateAiResponse` tanpa pernah menulis langsung ke Room DB, serta degradasi aman dengan pesan jelas bila offline/key kosong/gagal.
  - **UI Settings BYOK & Modal Preview Draft (`ui/`):**
    - Kartu **AI Provider (BYOK)** di `SettingsScreen` (`Nonaktif (Offline)` | `Gemini API (Free Tier)` | `Ollama Lokal`), input API key terenkripsi + tombol simpan/hapus, preset model, tombol **Tes Koneksi**, dan catatan privasi Free Tier vs keamanan jaringan Ollama.
    - Komponen **Modal Preview Draft (`ui/components/AiDraftDialogs.kt`)** untuk meninjau, mengedit, dan memilih item sebelum disimpan ke Room DB.
    - Integrasi aksi **Ekstrak Tugas (AI)** di `MaterialViewerScreen` (membuat tugas + menautkan materi + menyimpan syarat `AI_CRITERIA`) serta panel **Asisten AI Kontekstual** 3 tombol (**Pecah Jadi Langkah** `AI_STEP`, **Ekstrak Syarat** `AI_CRITERIA`, **Mulai dari Mana?**) dan badge sumber AI pada checklist di `TaskDetailScreen`.
  - **Hasil Verifikasi:**
    - Rust: `cargo fmt --all -- --check` OK, `cargo clippy --all-targets -- -D warnings` 0 warning, `cargo test --all-targets` **38/38 passed**.
    - Android: `./gradlew.bat lintDebug testDebugUnitTest assembleDebug --no-daemon` **BUILD SUCCESSFUL** (0 lint errors, 0 Kotlin compiler warnings, **22/22 unit tests passed**, `app-debug.apk` = **28.74 MB** debug unminified).
- **Fase 5 — Polish, Hardening & Rilis Open Source `v0.1.0` selesai & terverifikasi:**
  - **Audit Keamanan Penuh:** Zero API key / secret di seluruh git history & working tree, zero tracked `.jks`/`.keystore`/`.apk`/`.env`/`key.properties`, zero `android.util.Log`/`println` di `android/app/src/main`, `allowBackup="false"`, `usesCleartextTraffic="false"`, `network_security_config.xml` loopback-only, `backup_rules.xml` & `data_extraction_rules.xml` menutup semua domain, seluruh 7 modul logika Rust `#![forbid(unsafe_code)]`, dan `lib.rs` `#![deny(clippy::unwrap_used, clippy::expect_used)]`.
  - **CI GitHub Actions (`.github/workflows/ci.yml`):** 3 job (`rust-core`: `Cargo.lock` check, `fmt`, `clippy -D warnings`, `test --locked`, `cargo audit` via `taiki-e/install-action@cargo-audit`; `android-check`: JDK 21 + Gradle 9.3.1 `lintDebug testDebugUnitTest`; `security-hygiene`: guard file sensitif, manifest hardening, dan `#![forbid(unsafe_code)]`).
  - **R8 Release Hardening & Signing Config (`android/app/proguard-rules.pro`, `android/app/build.gradle.kts`):** Menambahkan `-dontwarn com.gemalto.jp2.JP2Decoder` untuk kelas opsional `pdfbox-android` yang terdeteksi R8, memperkuat keep rules `io.github.baynobu.assignmentlog.core.**` (JNI + `@Serializable` DTO/enums), mengaktifkan `buildConfig = true`, serta menambahkan dukungan `signingConfig` release opsional via `android/key.properties` (gitignored) atau env vars `ASSIGNMENT_LOG_KEYSTORE_*` agar keystore pribadi tetap di luar repo.
  - **UI Polish & Dokumentasi Open Source (`SettingsScreen.kt`, `README.md`, `rust/assignment-core/Cargo.toml`):** Menambahkan kartu **Tentang & Open Source** di `SettingsScreen` (`BuildConfig.VERSION_NAME`, status Rust JNI, lisensi MIT, tombol buka repositori GitHub) dan melengkapi `README.md` untuk `v0.1.0` (fitur, profil ukuran APK, setup BYOK Gemini/Ollama, keamanan, build, release signing, dan slot screenshot/GIF HP asli).
  - **Hasil Verifikasi & Rilis `v0.1.0`:**
    - Rust: `cargo fmt --all -- --check` OK, `cargo clippy --all-targets -- -D warnings` 0 warning, `cargo test --all-targets --locked` **38/38 passed**.
    - Android: `./gradlew.bat lintDebug testDebugUnitTest assembleDebug assembleRelease --no-daemon` **BUILD SUCCESSFUL** (0 lint errors pada `lintDebug` & `lintVitalRelease`, `app-debug.apk` = **28.74 MB**, `app-release-unsigned.apk` = **9.03 MB** — turun ~68,6% dengan R8 minify + resource shrink + 3 ABI Rust release `.so`).
    - Signing & Uji HP Fisik: APK release ditandatangani dengan keystore pribadi di luar repo (`%USERPROFILE%\.android-keys\assignment-log-release.jks`) → `assignment-log-v0.1.0-release.apk` (**`9.06 MB`**), lolos `apksigner verify` dan pengujian langsung di HP Android fisik.
    - Rilis Open Source: PR #6 (`develop`) & PR #7 (`main`, `395f3c6`) hijau di GitHub Actions CI (`rust-core`, `android-check`, `security-hygiene`), metadata & 12 topics repositori dilengkapi, dan GitHub Release **`v0.1.0`** resmi dipublikasikan dengan asset `assignment-log-v0.1.0-release.apk`.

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
9. **Keamanan & Dependensi Fase 3:** `WebModuleFetcher` memblokir `http://` secara eksplisit sesuai `usesCleartextTraffic="false"` (mengarahkan ke HTTPS atau paste manual) dengan batas baca respons 2 MB; `PdfStorageAndExtractor` memakai `com.tom-roush:pdfbox-android:2.0.27.0` untuk ekstraksi teks PDF lokal (tetap menyimpan PDF offline dan menyediakan tombol *Buka PDF* via `FileProvider` bila PDF berupa hasil scan/gambar).
10. **Keamanan Keystore & Ollama Fase 4:** Penyimpanan `gemini_api_key` memakai **AndroidKeyStore AES-256-GCM** native (`minSdk 26`, tanpa dependensi `androidx.security:security-crypto` yang deprecated dan tanpa bloat Tink). Header `x-goog-api-key` digunakan alih-alih query string URL. Untuk Ollama lokal, `network_security_config.xml` mempertahankan `<base-config cleartextTrafficPermitted="false">` secara global dan hanya mengizinkan loopback (`localhost`/`127.0.0.1`/`10.0.2.2`, mis. lewat `adb reverse tcp:11434 tcp:11434`); host jarak jauh/LAN wajib HTTPS (mis. Tailscale Serve).
11. **R8 Release & Signing Luar Repo (Fase 5):** `pdfbox-android` mereferensikan decoder JPEG2000 opsional (`com.gemalto.jp2.JP2Decoder`) yang tidak dipakai untuk ekstraksi teks; `-dontwarn com.gemalto.jp2.JP2Decoder` ditambahkan ke `proguard-rules.pro` bersama keep rules penuh paket `core.**` agar aman dari warning metadata Kotlin 2.3.0 di R8 AGP 8.13.1. Signing rilis dikendalikan secara opsional melalui `android/key.properties` (gitignored) atau env vars `ASSIGNMENT_LOG_KEYSTORE_*` — keystore selalu disimpan di luar repo.
12. **Arsitektur Multi-Semester `v0.2.0` (Fase 6.0):** Metadata semester dipindahkan dari scalar DataStore ke entitas Room `SemesterEntity` (`semesters`, DB `version = 2`, `exportSchema = true`) dengan kolom `semesterId` + FK `ON DELETE CASCADE` pada `courses`, `tasks`, `materials`, dan `milestones`. Migrasi wajib zero-data-loss via `MIGRATION_1_2` (table-rebuild) + sinkronisasi satu kali DataStore legacy → `semesters.id = 1` pada startup pertama. Hanya ada tepat 1 Semester Aktif (`isActive = true`) yang menjadi target tunggal `AlarmScheduler`, `ShareCaptureActivity`, dan Widget; semester arsip dibuka dalam mode baca-saja yang aman (PDF & `Copy Markdown` tetap aktif).
13. **Arsitektur Widget Layar Utama `v0.2.0` (Fase 6.0):** Menggunakan native Android `AppWidgetProvider` + Material 3 XML `RemoteViews` (0 dependensi baru, tanpa Jetpack Glance) agar APK release tetap ~9 MB dan stabil pada Kotlin 2.3.0 / AGP 8.13.1 / R8. Urutan tugas memakai ulang Rust `compute_week_plan` + `compute_tasks_urgency` lewat pure Kotlin `WidgetSnapshotBuilder` (unit-testable). Aksi mutasi (`ACTION_TOGGLE_TASK_DONE`, `ACTION_REFRESH_WIDGET`) diisolasi ke `WidgetActionReceiver` dengan `android:exported="false"` (anti-spoofing) dan 0 izin baru di manifest.

---

## Gotcha / Risiko yang Perlu Diingat
- **Google AI Pro vs AI Studio:** Langganan consumer Google AI Pro terpisah dari kuota API Google AI Studio. Free Tier AI Studio (model Flash / Flash-Lite) sudah cukup untuk penggunaan pribadi 1 orang.
- **Web scraping modul berbasis JS:** Sebagian halaman GitBook/Codelabs merender konten lewat JavaScript; siapkan fallback *paste teks/Markdown manual* jika fetch HTML statis kosong atau terlalu pendek.
- **HTTP Ollama lokal vs `usesCleartextTraffic`:** Default tetap `false`; jika fitur Ollama HTTP LAN ditambahkan di Fase 4, pastikan ditangani aman lewat Network Security Config khusus jaringan privat atau HTTPS/Tailscale, bukan membuka cleartext global.
- **GitHub `main` / `develop` workflow:** Agent melakukan commit & push otomatis secara atomic di branch kerja (`feat/*`, `docs/*`, dll.); **PR dan merge dilakukan manual oleh user**. Jangan merge sendiri ke `develop`/`main`.

---

## Next Action (Tepat untuk Sesi Berikutnya)
1. *(Manual oleh user)* Review & buka PR `docs/phase6-v0.2-plan` → `develop` di GitHub, lalu merge ke `develop`.
2. **Mulai Sub-Fase 6A (`feat/phase6a-multi-semester` dari `develop`):**
   - Implementasi `SemesterEntity`, `SemesterSummaryRow`, `SemesterDao`, `MIGRATION_1_2` (`exportSchema = true`), dan sinkronisasi satu kali DataStore legacy → Room `semesters.id = 1`.
   - Scope DAO, `AssignmentRepository`, `AlarmScheduler`, `ShareCaptureActivity`, dan `MainViewModel` (`activeSemesterId` vs `viewedSemesterId` + deep-link safety).
   - Tambahkan UI `SemesterSwitcherSheet`, **Banner Mode Arsip**, dan kartu **Kelola Semester** di `SettingsScreen`, lengkap dengan unit test migrasi & isolasi multi-semester.
3. **Lanjutkan Sub-Fase 6B (`feat/phase6b-home-widget`):**
   - Implementasi `WidgetSnapshotBuilder` + `WidgetSnapshotBuilderTest`, layout Material 3 `RemoteViews`, `TodayDeadlineWidgetProvider`, `WidgetActionReceiver` (`exported="false"`), `TodayDeadlineWidgetUpdater`, serta `EXTRA_OPEN_QUICK_ADD` di `MainActivity`.

---

## Log Sesi
| Tanggal | Ringkasan | Hasil Verifikasi |
| :--- | :--- | :--- |
| 2026-12-22 | Brainstorming, penguncian stack A & nama `assignment-log`, pembuatan paket docs *Source of Truth* + catatan Obsidian | Docs-only (belum ada kode) |
| 2026-12-22 | Fase 1 (`feat/phase1-rust-core`): bootstrap Rust workspace `assignment-core` + implementasi `envelope`, `models`, `date_utils`, `week_engine`, `quick_parser`, `reminder_engine` + update docs | `cargo fmt` OK, `cargo clippy --all-targets -- -D warnings` 0 warning, `cargo test --all-targets` 23/23 passed |
| 2026-12-22 | Fase 2 (`feat/phase2-android-mvp-core`): Rust `ffi.rs` + 3-ABI `cargo ndk` `.so`, Android Gradle 9.3.1/Compose/Room/DataStore scaffold, `RustCoreBridge.kt`, 6-entitas Room DB + seed milestone, layar inti MVP offline (`Log`, `Minggu`, `Kelompok`, `Materi`, `QuickAdd`, `Detail`, `Settings`) | Rust: `fmt`/`clippy` OK, 25/25 tests passed; Android: `lintDebug`, `testDebugUnitTest`, `assembleDebug` (`18.34 MB` APK) BUILD SUCCESSFUL |
| 2026-12-22 | Fase 3 (`feat/phase3-notifications-materials-share`): Rust `html_to_md.rs` + JNI + 3-ABI `.so`, notifikasi offline (`AlarmScheduler`/`ReminderReceiver`/`BootReceiver` + Settings), `WebModuleFetcher` (`OkHttp`) + `PdfStorageAndExtractor` (`pdfbox-android` + `FileProvider`), upgrade Tab `Materi` + `MaterialViewerScreen` + `MarkdownContentView` + `Copy Markdown` + task-material linking, serta `ShareCaptureActivity` (WA & browser) | Rust: `fmt`/`clippy` OK, 31/31 tests passed; Android: `lintDebug` 0 errors, `testDebugUnitTest` 16/16 passed, `assembleDebug` (`28.05 MB` APK) BUILD SUCCESSFUL |
| 2026-12-23 | Fase 4 (`feat/phase4-ai-byok`): Rust `ai_schema.rs` (`buildAiPrompt` & `validateAiResponse`) + JNI + 3-ABI `.so`, `SecureKeyStore` (AndroidKeyStore AES-256-GCM), `GeminiProvider` & `OllamaProvider` (`network_security_config.xml` loopback-only), `AiAssistantService`, kartu AI Provider (BYOK) + Tes Koneksi di `SettingsScreen`, serta Modal Preview Draft (`AiDraftDialogs`) untuk 3 aksi AI di `MaterialViewerScreen` & `TaskDetailScreen` | Rust: `fmt`/`clippy` OK, 38/38 tests passed; Android: `lintDebug` 0 errors, `testDebugUnitTest` 22/22 passed, `assembleDebug` (`28.74 MB` APK) BUILD SUCCESSFUL |
| 2026-12-23 | Fase 5 (`ci/phase5-hardening-release`): audit keamanan penuh, GitHub Actions CI (`.github/workflows/ci.yml`: Rust `fmt`/`clippy`/`test`/`audit` + Android `lintDebug`/`testDebugUnitTest` + `security-hygiene`), hardening R8 `proguard-rules.pro` (`pdfbox-android` + `core.**`) & dukungan signing opsional `key.properties`/env di `build.gradle.kts`, kartu **Tentang & Open Source** di `SettingsScreen`, serta finalisasi `README.md` `v0.1.0`, `docs/04-roadmap.md`, dan `HANDOFF.md` | Rust: `fmt`/`clippy` OK, 38/38 tests passed (`--locked`); Android: `lintDebug` & `lintVitalRelease` 0 errors, `testDebugUnitTest` passed, `assembleDebug` (`28.74 MB`), `assembleRelease` (**`9.03 MB`** APK — hemat 68,6%) BUILD SUCCESSFUL |
| 2026-12-23 | Rilis **`v0.1.0`** (`main` `395f3c6` via PR #6 & PR #7) + update `HANDOFF.md` & `docs/04-roadmap.md` (`docs/phase5-released`): signing APK release lokal (`9.06 MB`), uji langsung di HP fisik, pengisian metadata/topics repo, dan publikasi GitHub Release `v0.1.0` | CI GitHub Actions hijau di `develop` & `main`; GitHub Release `v0.1.0` published (`assignment-log-v0.1.0-release.apk`, `9.06 MB`) |
| 2026-12-23 | Fase 6.0 (`docs/phase6-v0.2-plan`): penyusunan spesifikasi & arsitektur **`v0.2.0`** (`docs/05-v0.2-spec.md`) untuk **Multi-Semester Aktif & Arsip** (Room `v1 → v2` zero-data-loss + DataStore sync + mode arsip read-only) dan **Widget Layar Utama Android** (native `AppWidgetProvider` + Material 3 `RemoteViews` + `exported="false"` `WidgetActionReceiver`), serta pembaruan `docs/04-roadmap.md` & `HANDOFF.md` | Docs-only (siap review PR & eksekusi Sub-Fase 6A) |
