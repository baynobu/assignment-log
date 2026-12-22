# 03 — UI & Wireflow (`assignment-log`)

## 1. Prinsip Desain UI
- **Instan & Tenang (Material 3):** Minim dekorasi berlebihan, kontras tinggi, nyaman dipakai mode gelap (sesuai kebiasaan pengguna) maupun terang.
- **Satu jempol, < 10 detik catat tugas:** Tombol tambah cepat (`+`) selalu terjangkau dari semua tab utama.
- **Pembeda visual tegas:** Badge jelas untuk **`Individu`** vs **`PBL / Kelompok`**, status **`Terlambat` / `Hari Ini` / `Minggu Ini`**, dan **`Tanpa DL`**.

---

## 2. Navigasi Utama (Bottom Navigation Bar — 4 Tab)

1. **`Log` (Hari Ini & Riwayat Masuk)** — Layar awal.
2. **`Minggu` (Timeline 1–17)** — Struktur persis pengganti Notion + milestone.
3. **`Kelompok` (PBL / Proyek)** — Ruang khusus tugas berbasis kelompok.
4. **`Materi` (PDF, Modul & Insight)** — Koleksi materi per minggu/matkul + tombol *Copy Markdown*.

*(Akses **Settings** lewat ikon gear di top bar; akses **Quick Add** lewat FAB `+`.)*

---

## 3. Diagram Alur Pengguna Utama (Mermaid)

```mermaid
flowchart TD
    WA["WhatsApp / Browser"] -->|Share teks, URL, PDF| SC["Share Capture Sheet"]
    SC -->|Pilih jenis| TYPE{"Tugas / Materi / Insight"}
    TYPE -->|Tugas| RP["Rust quick_parser (deteksi PBL, DL, tipe)"]
    RP --> DB[("Room DB Lokal")]
    TYPE -->|URL Modul| MD["Rust html_to_md (konversi offline)"]
    MD --> DB
    TYPE -->|PDF / Insight| DB

    HOME["Tab Log Harian"] --> FAB["FAB Quick Add"]
    FAB --> RP
    HOME --> DET["Detail Tugas"]
    WEEK["Tab Minggu 1-17"] --> DET
    GRP["Tab Kelompok / PBL"] --> DET

    DET --> MAT["Lihat / Lampirkan Materi"]
    MAT --> COPY["Copy Markdown (untuk coding agent)"]
    DET --> AI{"Aksi AI (BYOK)"}
    AI -->|Ekstrak syarat / Breakdown / Mulai dari mana| PREV["Preview Draft AI"]
    PREV -->|Setujui & Simpan| DB

    DB --> ALM["AlarmManager (Notifikasi Offline)"]
```

---

## 4. Spesifikasi Layar per Layar

### A. Tab `Log` (Layar Beranda — Log Tugas Masuk)
- **Header ringkas:** Nama semester aktif, indikator **`Minggu ke-X`**, hitungan mundur milestone terdekat (misal *"UTS · 28 hari lagi"*), dan ikon **Settings**.
- **Strip Prioritas / Segera (horizontal ringkas):** Tugas ber-deadline terdekat (`Hari Ini` / `H-3` / `Terlambat`). Bisa disembunyikan bila kosong.
- **Daftar Log Harian (dikelompokkan per `assignedDate`):** *Hari Ini*, *Kemarin*, dan tanggal sebelumnya.
  - Setiap kartu menampilkan: checkbox selesai, judul singkat, chip **Matkul**, badge **`PBL`/`Kelompok`** (bila relevan), deadline (atau chip abu `Tanpa DL`), progres checklist (`2/4`), dan indikator lampiran materi/AI.
- **Filter cepat (chip bar):** `Semua` | `Belum Selesai` | `Individu` | `Kelompok`.
- **FAB `+`:** Membuka *Quick Add Bottom Sheet*.

### B. Tab `Minggu` (Timeline Semester 1–17)
- **Selector minggu horizontal (1..17)** di bagian atas — otomatis fokus pada minggu aktif hari ini; minggu yang punya milestone ditandai ikon bintang/bendera (`UTS`, `PBL`, `UAS`).
- **Ringkasan minggu terpilih:** Rentang tanggal (misal *"22–28 Feb"*), progres tugas (`3/5 selesai`), dan badge milestone bila ada.
- **3 seksi collapsible di dalam minggu:**
  1. **Daftar Tugas Minggu Ini** (urut deadline terdekat → tanpa deadline → selesai).
  2. **Catatan / Insight Dosen** minggu ini (ringkasan poin penting dari kelas/WA).
  3. **Materi Minggu Ini** (PDF, URL Markdown, dan link cepat ke *Copy Markdown*).

### C. Tab `Kelompok` (Hub Tugas Kelompok / PBL)
- Fokus penuh memisahkan tugas kolaboratif dari tugas individu.
- Dikelompokkan berdasarkan **`groupName`** (misal *"PBL Prediksi Harga Rumah"*, atau `"Proyek Kelompok Lainnya"`).
- Menampilkan: matkul terkait, minggu, deadline, progres checklist tugas/peranmu, dan lampiran materi/jurnal.
- Tombol cepat **"+ Tambah Tugas Kelompok"** (otomatis mengisi `workMode = GROUP_PBL`).

### D. Tab `Materi` (PDF, Web Modul → Markdown, Insight Dosen)
- Filter berdasarkan **Matkul** atau **Minggu** atau **Jenis** (`Semua`, `Web Modul`, `PDF`, `Insight`).
- Tombol **"+ Tambah Materi"** dengan 3 pilihan: *Tempel URL Modul*, *Pilih File PDF*, *Catat Insight / Teks*.
- **Layar Viewer Materi:**
  - Render Markdown bersih (heading, list, code block, tabel dasar) untuk web modul & insight, atau tombol buka PDF / tampilkan teks hasil ekstraksi.
  - Aksi utama di top/bottom bar:
    - **`Copy Markdown`** (salin ke clipboard agar langsung siap ditempel ke coding agent di laptop!).
    - **`Ekstrak Tugas dengan AI`** (buka *Preview Draft* tugas + syarat dari materi ini).
    - **`Kaitkan ke Tugas`**.

### E. Layar `Detail Tugas`
- Edit judul, matkul, minggu, `assignedDate`, deadline (dengan tombol *Hapus DL*), toggle **`Individu` ↔ `Kelompok/PBL`** + `groupName`, tipe tugas (`Resume`, `Jobsheet`, `Jurnal`, `Coding`, `Presentasi`, `Lainnya`).
- **Checklist Kriteria & Sub-Tugas** (bisa centang, tambah manual, hapus, dan bedakan ikon kecil sumber AI vs manual).
- **Materi Terkait** (preview + tombol *Copy Markdown* + *Tambah/Lampirkan*).
- **Panel Asisten AI Kontekstual (3 Tombol Aksi — bukan chatbot kosong):**
  1. **`Pecah Jadi Langkah`** → menghasilkan checklist sub-tugas (`AI_STEP`).
  2. **`Ekstrak Syarat`** (aktif jika ada catatan panjang/materi terlampir) → menghasilkan checklist syarat wajib (`AI_CRITERIA`).
  3. **`Mulai dari Mana?`** → ringkasan singkat strategi pengerjaan berdasarkan materi minggu ini + tipe tugas.
- Semua output AI muncul di **Modal Preview Draft** agar bisa dicentang/diedit sebelum disimpan ke tugas.

### F. `Quick Add Bottom Sheet` & `Share Capture Sheet`
- **Quick Add:** 1 input teks bebas di paling atas (dengan *live preview* hasil parse Rust saat mengetik — misal mengetik `"(PBL) Review 2 jurnal ML DL 2 Sep minggu 1"` langsung menyalakan chip `PBL`, `ML`, `Minggu 1`, `DL 2 Sep`). Field tambahan tersembunyi rapi di bawah tombol *Detail lainnya*.
- **Share Capture Activity (dari WhatsApp/Browser):**
  - Deteksi otomatis isi share (URL → tawarkan *Fetch jadi Modul Markdown*; teks → tawarkan *Tugas* atau *Insight Dosen*; PDF → simpan lokal & tawarkan *Materi* atau *Tugas baru*).
  - Pengguna cukup pilih Matkul & Minggu → klik **Simpan** (< 10 detik, langsung kembali ke WhatsApp).

### G. Layar `Settings`
- **Semester:** Nama semester, tanggal mulai Minggu ke-1, jumlah minggu (default 17), edit milestone (`UTS`, `Presentasi PBL`, `UAS`).
- **Mata Kuliah:** Kelola daftar matkul (nama, kode singkat, warna).
- **Notifikasi Offline:** Status izin notifikasi & exact alarm, pengaturan jam *Daily Digest*, pengingat akhir minggu untuk tugas tanpa deadline, tips *Battery Optimization* untuk vendor HP Android.
- **AI Provider (BYOK):**
  - Pilihan: `Nonaktif (Offline Penuh)` | `Gemini API (Free Tier)` | `Ollama Lokal`.
  - Input **Gemini API Key** (tersimpan di Keystore, masked) + pilihan model Flash/Flash-Lite + tombol **Tes Koneksi**.
  - Catatan privasi singkat (perbedaan Free Tier vs berbayar & konfirmasi tidak ada API key yang keluar selain ke provider pilihan).
  - Konfigurasi **Ollama Lokal**: Base URL & nama model + tombol **Tes Koneksi**.
- **Tentang & Open Source:** Versi aplikasi, link repositori GitHub, lisensi.
