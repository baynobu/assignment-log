# 01 — Product Spec (`assignment-log`)

## 1. Problem Statement
> *How Might We* membangun pendamping tugas kuliah di Android yang secepat checklist lokal untuk mencatat log tugas harian, memisahkan beban individu vs kelompok (PBL), aktif mengingatkan deadline secara offline, dan mengubah materi kuliah (PDF / web praktikum) menjadi langkah kerja yang jelas—tanpa kerumitan dan lambatnya aplikasi catatan berbasis cloud?

## 2. Target Pengguna & Konteks
- **Pengguna utama:** Mahasiswa IT (penggunaan pribadi + open-source bagi mahasiswa lain dengan ritme kuliah berbasis minggu & praktikum).
- **Kebiasaan lama yang digantikan:**
  - Daftar tugas mingguan di Notion (*Minggu ke 1–17*, marker UTS / Presentasi PBL / UAS) — lambat dibuka di HP dan pasif (tanpa pengingat).
  - Slide materi, link modul web (GitBook / GitHub Pages / Codelabs), dan catatan/insight dosen tercecer di chat WhatsApp.
  - Alur manual menggunakan ekstensi browser *web-to-markdown* setiap kali ingin membawa modul praktikum ke AI / coding agent.
- **Definisi sukses (MVP v0.1.0):**
  1. Buka aplikasi → daftar tugas hari ini & minggu aktif muncul **< 1 detik** (offline).
  2. Bisa mencatat tugas baru (manual atau via *Share* dari WA) dalam **< 10 detik**.
  3. Tidak ada lagi tugas terlewat karena deadline atau tugas tanpa deadline lupa dicek.
  4. Tugas **Individu** dan **Kelompok (PBL)** terpisah dengan jelas.
  5. Dari 1 URL modul web atau PDF, pengguna bisa menyimpan materi ringkas (Markdown) dan meminta AI mengekstrak syarat + langkah pengerjaan.

---

## 3. Cakupan MVP (v0.1.0)

| Modul | Fitur MVP | Kriteria Penerimaan Ringkas |
| :--- | :--- | :--- |
| **Log Harian** | Riwayat tugas yang masuk per hari (`assignedDate`) + Quick Input | Tugas baru otomatis tercatat di tanggal hari ini; parser lokal mendeteksi tag `(PBL)`, `DL <tanggal>`, tipe tugas, dan minggu bila ada |
| **Timeline Semester** | Struktur 1 Semester = **Minggu 1–17** (bisa dikonfigurasi tanggal mulai) + Milestone (`UTS`, `Presentasi PBL`, `UAS`) | Otomatis menandai minggu aktif hari ini; bisa lompat cepat ke minggu mana pun; hitung mundur ke milestone |
| **Mata Kuliah** | Master daftar matkul (nama, kode singkat seperti `PCDVK`, `BI`, `ML`, warna label) | Bisa tambah/edit/arsipkan matkul; setiap tugas & materi bisa dikaitkan ke matkul (opsional agar quick capture tetap cepat) |
| **Individu vs Kelompok (PBL)** | Klasifikasi `INDIVIDUAL` vs `GROUP_PBL` + nama proyek/kelompok opsional | Filter/tab tegas memisahkan Individu dan Kelompok/PBL; detail tugas punya checklist **kriteria/sub-tugas** |
| **Deadline (Opsional) & Notifikasi Offline** | Deadline tanggal & jam (boleh kosong untuk tugas seperti jobsheet yang belum diberi DL) + notifikasi lokal `AlarmManager` + `BootReceiver` | Pengingat bertingkat (misal H-3, H-1, H-0) untuk tugas ber-deadline; *digest* harian opsional; pengingat akhir minggu untuk tugas tanpa deadline; tahan reboot HP |
| **Catatan / Insight Dosen** | Catatan teks singkat terikat ke `(minggu, matkul)` atau langsung ke 1 tugas | Bisa ditambah lewat quick input / Share teks dari WA tanpa membuat tugas baru |
| **Materi (PDF & URL → Markdown)** | Lampirkan PDF lokal, input/Share URL web modul (auto-convert HTML → Markdown bersih tersimpan offline), atau paste teks/Markdown | Materi tampil rapi di dalam app, bisa dibaca offline, dan punya tombol **Copy Markdown** untuk dipakai di laptop / coding agent |
| **AI Asisten Kontekstual (BYOK)** | Multi-provider (`AiProvider`): **Gemini API (Free Tier)** default + **Ollama lokal** opsional. Aksi di dalam layar tugas/materi: *(1)* Ekstrak judul, syarat, deadline dari materi; *(2)* Pecah tugas jadi checklist sub-tugas; *(3)* Rekomendasi *"Mulai dari Mana"* | Selalu menampilkan hasil sebagai **draft preview** yang bisa diedit & disetujui user (AI tidak boleh diam-diam menghapus/menimpa data). Jika API key kosong atau offline, app memberi pesan ramah dan fitur inti tetap jalan normal |
| **Share Sheet Android** | Terima `ACTION_SEND` teks/URL dan PDF dari WhatsApp/browser | Membuka *Quick Capture Bottom Sheet* ringan untuk memilih: jadikan **Tugas**, **Materi**, atau **Insight Dosen** |

---

## 4. Asumsi Utama & Risiko (Perlu Divalidasi Saat Implementasi)
1. **Halaman modul berbasis JavaScript (SPA/GitBook):** Fetch HTML mentah di Android mungkin tidak selalu memuat teks penuh pada situs yang heavy-JS.
   - *Mitigasi:* Deteksi output Markdown yang terlalu pendek/kosong → tampilkan opsi *fallback* **paste teks/Markdown manual** atau buka link di browser.
2. **Ekstraksi teks PDF lokal di HP:** PDF hasil scan gambar tidak punya lapisan teks.
   - *Mitigasi:* Deteksi jika teks ekstraksi kosong → beri tahu user untuk paste ringkasan/foto (OCR penuh masuk backlog v0.2+).
3. **Batas Free Tier Gemini API & privasi:** Kuota Free Tier cukup untuk 1 orang, tetapi data pada Free Tier bisa digunakan penyedia untuk evaluasi produk.
   - *Mitigasi:* Beri catatan privasi jelas di layar Settings BYOK; rekomendasikan tidak mengirim data pribadi sensitif.
4. **Ketahanan alarm di HP Android (Doze / Battery Optimization):** Sebagian vendor HP (Xiaomi/Oppo/Vivo/Samsung) membatasi alarm latar belakang.
   - *Mitigasi:* Gunakan `AlarmManager` dengan fallback aman untuk Android 12+ (`SCHEDULE_EXACT_ALARM`) + tips singkat pengaturan baterai di menu Notifikasi.
5. **Batas konteks Ollama lokal di hardware ringan:** Pada laptop RAM 8 GB (model 1B–3B, context 2k–4k), materi panjang bisa terpotong.
   - *Mitigasi:* Rust `ai_schema` memotong/merangkum chunk konteks sesuai batas provider.

---

## 5. Daftar *Not Doing* (Sengaja Tidak Dibuat di MVP v0.1.0)
Fokus adalah kunci agar selesai sebelum Februari 2027 dan tetap ringan:
- ❌ **Kolaborasi multi-user / chat tim / pembagian task anggota PBL** — Tanpa auth, server, atau database realtime.
- ❌ **Parsing file `.pptx` / `.docx` mentah** — Fokus ke PDF, URL web modul, dan teks/Markdown dulu (PPT bisa di-export ke PDF).
- ❌ **Sinkronisasi cloud / akun login / Firebase** — Semua data hidup lokal di perangkat.
- ❌ **Tab chatbot AI generik kosong** — AI hanya muncul sebagai aksi kontekstual di dalam tugas dan materi.
- ❌ **On-device LLM di dalam HP** — Terlalu berat (1–3 GB storage, boros baterai, akurasi rendah untuk ekstraksi materi).
- ❌ **OCR foto papan tulis / slide gambar otomatis di MVP** — Masuk backlog v0.2+ setelah alur inti stabil.
- ❌ **iOS / Desktop multiplatform** — Fokus Android native yang rapi dan teruji dulu.

---

## 6. Backlog v0.2+ (Setelah Rilis MVP)
- Backup & restore manual file JSON/ZIP terenkripsi ke penyimpanan lokal / Drive pribadi.
- Export seluruh semester ke Markdown (kompatibel Obsidian!).
- Widget layar utama Android (*Hari Ini & Deadline Terdekat*).
- OCR slide foto (ML Kit on-device atau multimodal Gemini).
- Dukungan beberapa semester aktif/arsip (Semester 6, 7, 8) dengan ringkasan riwayat.
- Dukungan ekstraksi file `.pptx` dasar.
