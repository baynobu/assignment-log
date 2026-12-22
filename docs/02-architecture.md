# 02 — Arsitektur Teknis (`assignment-log`)

## 1. Tujuan Arsitektur
- **Cepat & offline-first:** Pembukaan app langsung membaca SQLite/Room lokal tanpa menunggu jaringan.
- **Rust ramping & teruji:** Hanya memegang logika murni yang deterministik, bebas *panic*, dan dapat dites super cepat dengan `cargo test`.
- **Android-native yang bersih:** Kotlin + Jetpack Compose (Material 3) menangani UI, database, sistem file, Share Intent, Keystore, jaringan, dan alarm OS.
- **Open-source friendly & BYOK:** Nol rahasia di repo, tanpa Firebase, mudah diaudit.

---

## 2. Struktur Repositori Target
Mengikuti konvensi `salah-lite`:

```text
assignment-log/
├── AGENTS.md
├── HANDOFF.md
├── README.md
├── LICENSE
├── .gitignore
├── .github/workflows/ci.yml        # cargo fmt, clippy, test, audit + gradle lint/test
├── docs/
│   ├── 01-product-spec.md
│   ├── 02-architecture.md
│   ├── 03-ui-wireflow.md
│   └── 04-roadmap.md
├── rust/
│   ├── Cargo.toml                  # workspace
│   ├── Cargo.lock                  # wajib di-commit!
│   └── assignment-core/
│       ├── Cargo.toml              # crate-type = ["cdylib", "rlib"]
│       └── src/
│           ├── lib.rs              # re-export & konfigurasi crate lints
│           ├── ffi.rs              # satu-satunya modul JNI/FFI (boundary JSON)
│           ├── envelope.rs         # ApiResponse<T> { ok, data / error }
│           ├── week_engine.rs      # Minggu 1..17, milestone UTS/UAS/PBL, urgency score
│           ├── quick_parser.rs     # deteksi (PBL), DL <tgl>, tipe tugas, minggu
│           ├── reminder_engine.rs  # jadwal notifikasi bertingkat & digest
│           ├── html_to_md.rs       # HTML web modul → Markdown bersih
│           └── ai_schema.rs        # prompt builder & parser/validator JSON AI
└── android/
    ├── build.gradle.kts
    ├── settings.gradle.kts
    └── app/
        ├── build.gradle.kts
        ├── proguard-rules.pro
        └── src/main/
            ├── AndroidManifest.xml
            ├── jniLibs/            # hasil cargo-ndk (.so: arm64-v8a, armeabi-v7a, x86_64)
            └── java/io/github/baynobu/assignmentlog/
                ├── core/           # RustCoreBridge.kt + DTO kotlinx.serialization
                ├── data/
                │   ├── db/         # Room Database, Entity, DAO, TypeConverters
                │   ├── prefs/      # DataStore (semester, notif) + Keystore (BYOK API key)
                │   └── repo/       # AssignmentRepository, MaterialRepository
                ├── ai/             # AiProvider interface, GeminiProvider, OllamaProvider
                ├── network/        # OkHttp client (fetch HTML modul + request AI)
                ├── pdf/            # PdfTextExtractor (ekstraksi teks PDF lokal)
                ├── notifications/  # AlarmScheduler, ReminderReceiver, BootReceiver
                ├── share/          # ShareCaptureActivity (ACTION_SEND teks/URL/PDF)
                └── ui/
                    ├── theme/      # Material 3 theme (light/dark)
                    ├── components/ # shared badges, cards, bottom sheets
                    └── screens/    # Today, Timeline, GroupPbl, Detail, Material, Settings
```

---

## 3. Batas Tanggung Jawab: Kotlin vs Rust

| Tanggung Jawab | Layer | Alasan |
| :--- | :--- | :--- |
| UI Compose, navigasi, animasi | Kotlin | Native Material 3, tidak perlu jembatan |
| Room DB (SQLite CRUD, Flow reaktif) | Kotlin | Idiomatis Android, query reaktif ke Compose |
| DataStore & Android Keystore (API key) | Kotlin | API keamanan OS Android |
| `AlarmManager`, `NotificationCompat`, `BootReceiver` | Kotlin | Integrasi OS Android langsung |
| `Intent.ACTION_SEND` & PDF Picker / File I/O | Kotlin | Akses `content://` URI & izin Android |
| OkHttp (fetch HTML & panggil Gemini/Ollama) | Kotlin | TLS OS terpercaya, proxy/timeout mudah, hemat ukuran `.so` |
| Ekstraksi teks PDF lokal | Kotlin | Memanfaatkan library Android/JVM yang matang (hindari bloat Rust PDF di APK) |
| **Kalkulasi Minggu 1–17, milestone, prioritas** | **Rust** | Pure function, deterministik, 100% unit-testable |
| **Quick-input parser (tanpa AI)** | **Rust** | Regex/rule cepat & ketat untuk `(PBL)`, `DL`, tipe, minggu |
| **Engine jadwal notifikasi bertingkat** | **Rust** | Menghasilkan daftar `triggerAtEpochMs` + kategori untuk dijadwalkan Kotlin |
| **Konverter HTML → Markdown bersih** | **Rust** | Strip nav/script/sidebar/footer, pertahankan heading, code block, list, tabel |
| **Prompt builder & validator output JSON AI** | **Rust** | Skema prompt seragam lintas provider + sanitasi anti-hallucination/format rusak |

---

## 4. Kontrak JNI JSON (`assignment-core`)

Semua fungsi JNI memakai pola **JSON-in → JSON-out** agar bebas bug tipe primitif kompleks dan mudah diuji langsung lewat `cargo test`.

### Envelope Respons
```json
{ "ok": true, "data": { ... } }
```
```json
{ "ok": false, "error": { "code": "INVALID_INPUT", "message": "Penjelasan singkat" } }
```

### Daftar Fungsi Inti v1
1. `computeWeekPlan(requestJson)`
   - Input: `semesterStartIso`, `todayIso`, `totalWeeks` (default 17), `milestones[]` (`{ week, label }`).
   - Output: `currentWeek`, `daysUntilNextMilestone`, `nextMilestone`, daftar rentang tanggal per minggu.
2. `parseQuickInput(requestJson)`
   - Input: `rawText`, `todayIso`, `semesterStartIso`, `knownCourses[]` (`{ id, name, shortCode }`).
   - Output: `cleanTitle`, `workMode` (`INDIVIDUAL` | `GROUP_PBL`), `taskType` (`RESUME` | `JOBSHEET` | `JOURNAL` | `CODING` | `PRESENTATION` | `OTHER`), `matchedCourseId?`, `weekNumber?`, `deadlineIso?`, `confidence`.
3. `computeReminders(requestJson)`
   - Input: `tasks[]` (`{ id, title, workMode, deadlineEpochMs?, isDone, weekNumber }`), `nowEpochMs`, `settings` (`digestHour`, `digestMinute`, `weeklyUnscheduledDay`).
   - Output: daftar `ScheduledReminder` (`{ id, taskId?, kind, triggerAtEpochMs, title, body }`) — Kotlin tinggal menjadwalkan ulang lewat `AlarmManager`.
4. `convertHtmlToMarkdown(requestJson)`
   - Input: `html`, `sourceUrl?`, `maxChars` (default `80000`).
   - Output: `title`, `markdown`, `charCount`, `looksLikeEmptyJsPage` (boolean untuk memicu fallback paste manual di UI).
5. `buildAiPrompt(requestJson)`
   - Input: `action` (`EXTRACT_TASK` | `BREAKDOWN_STEPS` | `START_GUIDE`), `taskContext?`, `materialMarkdown?`, `maxContextChars`.
   - Output: `systemPrompt`, `userPrompt`, `truncated` (boolean).
6. `validateAiResponse(requestJson)`
   - Input: `action`, `rawModelOutput`.
   - Output: JSON terstruktur tervalidasi (`AiTaskDraft` / `AiBreakdownDraft` / `AiStartGuideDraft`). Jika LLM membungkus JSON dalam ```` ```json ```` atau menambah teks pengantar, Rust mengekstrak blok JSON secara aman tanpa panic.

> **Standar Kode Rust:** `#![deny(clippy::unwrap_used, clippy::expect_used)]` di seluruh crate, dan `#![forbid(unsafe_code)]` pada semua modul logika (selain adapter JNI minimal di `ffi.rs`).

---

## 5. Skema Database Lokal (Room / SQLite)

### Entitas
1. **`CourseEntity` (`courses`)**
   - `id: Long` (PK, auto)
   - `name: String` (misal `"Pemrograman Mobile"`)
   - `shortCode: String` (misal `"PM"`, `"PCDVK"`, `"BI"`, `"ML"`)
   - `colorHex: String`
   - `isArchived: Boolean`
2. **`TaskEntity` (`tasks`)**
   - `id: Long` (PK, auto)
   - `title: String`
   - `notes: String` (catatan bebas / detail / link pengumpulan)
   - `courseId: Long?` (FK → `courses.id`, `ON DELETE SET NULL`)
   - `weekNumber: Int` (`1..17`)
   - `assignedDate: String` (ISO `YYYY-MM-DD`, dasar tampilan **Log Harian**)
   - `deadlineEpochMs: Long?` (opsional)
   - `workMode: WorkMode` (`INDIVIDUAL`, `GROUP_PBL`)
   - `groupName: String?` (nama proyek/kelompok bila `GROUP_PBL`)
   - `taskType: TaskType` (`RESUME`, `JOBSHEET`, `JOURNAL`, `CODING`, `PRESENTATION`, `OTHER`)
   - `isDone: Boolean`
   - `completedAtEpochMs: Long?`
   - `createdAtEpochMs: Long`
   - `updatedAtEpochMs: Long`
   - *Indexes:* `assignedDate`, `weekNumber`, `workMode`, `deadlineEpochMs`, `courseId`
3. **`TaskChecklistItemEntity` (`task_checklist_items`)**
   - `id: Long` (PK, auto)
   - `taskId: Long` (FK → `tasks.id`, `ON DELETE CASCADE`)
   - `text: String` (syarat wajib atau sub-tugas langkah kerja)
   - `source: ChecklistSource` (`MANUAL`, `AI_CRITERIA`, `AI_STEP`)
   - `isDone: Boolean`
   - `orderIndex: Int`
4. **`MaterialEntity` (`materials`)**
   - `id: Long` (PK, auto)
   - `title: String`
   - `courseId: Long?` (FK → `courses.id`, `ON DELETE SET NULL`)
   - `weekNumber: Int`
   - `kind: MaterialKind` (`PDF`, `WEB_URL`, `LECTURER_INSIGHT`, `RAW_TEXT`)
   - `sourceUrl: String?`
   - `localFilePath: String?` (salinan internal app storage untuk PDF yang di-Share/pick)
   - `markdownContent: String` (hasil konversi URL/ekstraksi PDF/teks insight — dibaca offline & tombol *Copy Markdown*)
   - `createdAtEpochMs: Long`
   - *Indexes:* `weekNumber`, `courseId`, `kind`
5. **`TaskMaterialCrossRef` (`task_material_links`)**
   - Composite PK `(taskId, materialId)` — 1 materi bisa menjadi rujukan banyak tugas, dan 1 tugas bisa punya banyak materi.
6. **`MilestoneEntity` (`milestones`)**
   - `id: Long` (PK, auto)
   - `weekNumber: Int`
   - `label: String` (misal `"UTS"`, `"Presentasi PBL"`, `"UAS"`)
   - `kind: MilestoneKind` (`UTS`, `UAS`, `PBL`, `CUSTOM`)

### DataStore (Preferensi Non-Sensitif)
- `semesterLabel` (misal `"Semester 6"`)
- `semesterStartIso` (misal `"2027-02-08"`)
- `totalWeeks` (default `17`)
- `aiProvider` (`NONE`, `GEMINI`, `OLLAMA`)
- `geminiModel` (default model kelas Flash / Flash-Lite yang aktif di AI Studio)
- `ollamaBaseUrl` (default `http://192.168.1.x:11434`) & `ollamaModel` (misal `gemma3:1b`)
- `digestEnabled`, `digestHour`, `digestMinute`, `unscheduledReminderEnabled`

### Android Keystore / EncryptedSharedPreferences (Data Sensitif)
- `gemini_api_key` — hanya disimpan terenkripsi di perangkat, tidak pernah di-log atau dikirim selain ke endpoint resmi Gemini.

---

## 6. Abstraksi AI Multi-Provider (BYOK)

```kotlin
interface AiProvider {
    val id: AiProviderId
    val maxContextChars: Int
    suspend fun generate(systemPrompt: String, userPrompt: String): Result<String>
}
```
- **`GeminiProvider`**: Memanggil Gemini REST API menggunakan API key milik user. Default disarankan: model kelas *Flash / Flash-Lite* (tersedia di Free Tier Google AI Studio).
- **`OllamaProvider`** *(opsional, Fase 4)*: Memanggil endpoint `/api/chat` pada server Ollama lokal milik user (Wi-Fi LAN atau Tailscale). `maxContextChars` diset lebih konservatif (~6.000–10.000 karakter) agar aman untuk model 1B–3B (`context 2048–4096`).
- **Keamanan hasil AI:** Output AI tidak pernah langsung menulis ke Room DB. UI selalu menampilkan **Preview Draft** untuk ditinjau & dikonfirmasi user.

---

## 7. Pipeline Notifikasi & Share Intent
- **Notifikasi Offline (`AlarmManager`):**
  - Setiap perubahan task (`insert/update/toggleDone/delete`) atau perubahan Settings memicu `AlarmScheduler.rescheduleAll()`.
  - `AlarmScheduler` meminta daftar `ScheduledReminder` dari Rust `computeReminders(...)`.
  - Menggunakan `setExactAndAllowWhileIdle` jika izin `SCHEDULE_EXACT_ALARM` diberikan; fallback otomatis ke `setAndAllowWhileIdle` jika ditolak.
  - `BootReceiver` mendengarkan `ACTION_BOOT_COMPLETED` untuk menjadwalkan ulang semua alarm pasca-restart HP.
- **Share Intent (`ShareCaptureActivity`):**
  - Mendukung `ACTION_SEND` dengan MIME `text/plain` (teks WA & URL modul) dan `application/pdf` (file PDF dari WA/File Manager).
  - PDF disalin ke internal app storage (`filesDir/materials/`) agar tetap bisa dibuka offline meski file asli di WA dibersihkan atau izin URI sementara kedaluwarsa.

---

## 8. Keamanan & Hardening Open Source
- `android:allowBackup="false"` (mencegah data & kredensial lokal ikut tersalin tak sengaja).
- `android:usesCleartextTraffic="false"` secara default.
- Jika user ingin memakai HTTP Ollama lokal di LAN (bukan HTTPS/Tailscale), dokumentasikan penggunaan *Network Security Config* khusus atau arahkan ke HTTPS via Tailscale agar tidak membuka cleartext global.
- ProGuard/R8 minify + shrinkResources aktif di build release (seperti `salah-lite` agar APK tetap sangat kecil).
- Tidak pernah mencetak API key atau isi penuh materi di Logcat pada build release.
