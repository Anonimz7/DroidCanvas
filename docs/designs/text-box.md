# Text box — label teks di kanvas (langkah 7)

> **Status:** dirancang 2026-12-17 (keputusan K1–K8 disetujui user);
> X1 (data) + X2 (ViewModel) + X3 (UI tambah) + X4 (Board) + X5 (Map) +
> X6 (Save/Open) selesai 2026-12-17 — X7 uji perangkat oleh user.
> ADR-028.

## 1. Konsep dalam satu paragraf

Text box adalah **objek kanvas berisi teks saja** — satu blok teks tanpa
judul dan tanpa baris, bentuknya seperti label Mermaid / button: container
membulat berlatar, teks di tengah, ukuran container menyesuaikan teks, dan
Enter membuat baris baru ke bawah (bukan lurus horizontal terus). Ia
ditambah dari seksi baru **TEXT BOX** di tab Paint, **di bawah TODO**,
dengan pola yang sama seperti todo: demo statis + Blank Text Box, ketuk →
konfirmasi → muncul di tengah tampilan → dialog isi teks. Di Board ia bisa
digeser dari mana saja, diketuk untuk mengubah teks, long-press untuk menu
Ubah teks / Hapus. Di Map ia tampil sebagai node dengan kotak yang **sama
seperti Board** (lebar mengikuti teks, port di tepi kotak) dan bisa
dihubungkan garis dot-to-dot seperti todo dan gambar. Ia ikut Save/Open
seperti todo, termasuk edge-nya.

## 2. Fakta kode yang dipakai

- **Sidebar Paint** (`DroidCanvasScreen.kt`): seksi DRAWING TOOLS
  (`SidebarSectionHeader` ~5615, state `isDrawingExpanded` ~4736) lalu seksi
  TODO (~5925, `isTodoExpanded` ~4740) di Column yang sama — seksi TEXT BOX
  tinggal ditambah di bawah TODO dengan pola collapse yang sama.
- **Pola data todo** (`DroidCanvasDatabase.kt`): entitas per papan (FK
  `boardId` CASCADE + indeks), DAO Flow `ORDER BY createdAt ASC`, insert
  `REPLACE` mengembalikan `Long`, migrasi CREATE TABLE tanpa klausa default
  (idiom `todos`/`todo_items`). DB sekarang **versi 13**;
  `fallbackToDestructiveMigration()` aktif — migrasi harus tepat.
- **Edge tiga jenis ujung** (T5, ADR-020): `EdgeEndpointKind` (`ITEM`,
  `TODO`), FK ke `canvas_items` sudah dibuang, hapus berantai di repository
  dalam transaksi dan dibatasi kind (`deleteEdgesForItem`/
  `deleteEdgesForTodo`). Menambah kind `TEXTBOX` tidak butuh perubahan
  skema `edges` — kind adalah kolom TEXT.
- **Posisi tengah** (Todo T2): `addTodoAtCenter` mengisi posisi Board DAN
  Map sekaligus dari kamera aktif; posisi tersimpan = **titik tengah**
  kartu. Text box meniru persis (`addTextBoxAtCenter`).
- **Geometri Map lebar tetap**: node gambar/todo lebar 180dp konstan
  (`cardWidthPx`), port dari `portCenters(nodePos, cardWidthPx,
  portYOffsetPx)`, grid dari lebar sel tetap. Text box lebarnya mengikuti
  teks (K5) — geometri Map butuh **lebar per node** (§4.3).
- **Save/Open todo** (T6): manifest `todos[]` + `fromKind`/`toKind`,
  validasi sadar-kind di Saver/Opener, sisip dalam satu transaksi Room,
  `formatVersion` tetap 1, arsip lama tanpa `todos[]` tetap terbuka. Text
  box meniru pola ini (`textBoxes[]`).
- **Geser kartu Board** (ADR-026): loop `TodoCardView` tidak lagi mundur
  saat sentuhan dikonsumsi anak (`childHandled`) — geser bisa mulai dari
  mana saja, ketuk dibiarkan ke anak/aksi ketuk, long-press area kosong =
  menu. Kartu text box meniru loop ini.

## 3. Keputusan (disetujui user 2026-12-17)

| # | Topik | Keputusan |
|---|---|---|
| K1 | Bentuk alat | **Objek kanvas** seperti todo/gambar/goresan — bukan mode, bukan tool, bukan tampilan. Seksi **TEXT BOX** di tab Paint, **di bawah TODO**, bisa di-collapse seperti DRAWING TOOLS/TODO. |
| K2 | Isi | **Teks saja, satu blok** — tanpa judul, tanpa baris, tanpa centang. **Enter = baris baru** ke bawah. |
| K3 | Bentuk visual | Seperti **label Mermaid / button**: container membulat berlatar, teks di tengah, ukuran menyesuaikan teks. **Batas lebar maksimum ±280dp** — teks lebih panjang melipat otomatis (Enter manual tetap bekerja). |
| K4 | Cara tambah | Ketuk, bukan seret: demo statis + **Blank Text Box**; **konfirmasi** sebelum muncul; posisi awal **tengah tampilan**; dialog isi teks langsung terbuka. (Cermin todo K3–K6.) |
| K5 | Board + Map | Tampil di **keduanya**; di Map node yang bisa **dihubungkan dot-to-dot** seperti todo/gambar (kind `TEXTBOX`). Kotak di Map **sama seperti Board** (lebar mengikuti teks, port di tepi kotak) — bukan lebar tetap 180dp. |
| K6 | Interaksi | Board: geser dari mana saja; ketuk → ubah teks; long-press → menu Ubah teks / Hapus (hapus dikonfirmasi). Map: seret node; seret dari port → buat edge; ketuk → ubah teks. Hapus hanya dari menu Board (konsisten todo). |
| K7 | Lingkup | **Per papan** — satu workspace = satu set text box (seperti todo). |
| K8 | Draw mode | **Tanpa switch** draw mode (cermin todo K9): seksi TEXT BOX saudara DRAWING TOOLS/TODO, di luar gerbang draw mode; saat draw mode menyala overlay gambar tetap menangkap sentuhan, jadi text box (seperti gambar/todo) tidak bisa diketuk/digeser sampai draw mode mati. |

## 4. Rancangan

### 4.1 Data — entitas `TextBox` + kind `TEXTBOX`

- Entitas `TextBox` (tabel `text_boxes`, FK `boardId → boards.id` CASCADE,
  indeks `boardId`): `id` (Int, PK autoGenerate), `boardId`, `text = ""`,
  `posX`/`posY` (Board, titik tengah kotak), `mapX`/`mapY` (Map, titik
  tengah node), `createdAt`. Cermin `Todo` tanpa judul/baris.
- `TextBoxDao`: `getTextBoxesForBoard` (Flow, `ORDER BY createdAt ASC`),
  `insertTextBox` (`REPLACE` → `Long`), `updateTextBox`, `deleteTextBox`,
  `deleteTextBoxesForBoard`.
- `@Database` versi **14**, entitas += `TextBox`; **migrasi 13→14**: CREATE
  TABLE `text_boxes` (tanpa klausa default, idiom `todos`) + indeks
  `index_text_boxes_boardId`; terdaftar di `addMigrations`.
- `EdgeEndpointKind.TEXTBOX = "TEXTBOX"`; `EdgeDao.deleteEdgesForTextBox`
  dibatasi kind (cermin `deleteEdgesForTodo`) — id text box punya urutan
  autoGenerate sendiri dan bisa sama angkanya dengan id gambar/todo.
- Repository: parameter kelima `textBoxDao` + pass-through +
  `deleteTextBox` transaksional (`deleteEdgesForTextBox` lalu hapus baris —
  tidak ada garis yatim). Satu-satunya tempat konstruksi:
  `MainActivity.kt:52`.

### 4.2 UI tambah — seksi TEXT BOX di tab Paint

- Seksi di bawah TODO: `SidebarSectionHeader("TEXT BOX", isTextBoxExpanded,
  …)` + `AnimatedVisibility`; state `isTextBoxExpanded` (default true) di
  `SidebarContent`, sejajar `isTodoExpanded`.
- Isi: **demo statis** (label contoh, mis. "Contoh teks" dalam container
  membulat) + kartu **Blank Text Box** (`primaryContainer`, ikon `Add`,
  "Text box kosong — isi manual"), pola kartu Blank Todo.
- Ketuk Blank → dialog konfirmasi "Tambah text box?" → ya →
  `addTextBoxAtCenter("", viewportWidth, viewportHeight)` → dialog isi
  teks terbuka untuk id baru (pola dialog judul todo; `OutlinedTextField`
  multi-baris, Enter = baris baru).
- Dialog-dialog tinggal di komposisi cabang DRAW (hanya terkomposisi saat
  tab Paint terpilih — diterima, sama seperti todo).

### 4.3 UI tampil — Board & Map

- **Board:** kartu container membulat berlatar `primaryContainer` (teks
  `onPrimaryContainer` — diputuskan di X3, demo sidebar memakai warna yang
  sama; beda dari kartu todo supaya terbaca sebagai label), lebar
  mengikuti teks dengan batas `widthIn(max = 280.dp)`, teks di tengah
  (`bodyMedium`), kosong → "Teks kosong" pudar. Jangkar tengah
  (`graphicsLayer` translasi −setengah ukuran, pola `TodoCardView`) —
  kotak tumbuh simetris saat teks berubah. Loop gesture meniru
  `TodoCardView` pasca-ADR-026: geser dari mana saja (satu tulis DB saat
  lepas), ketuk → dialog ubah teks, long-press → menu Ubah teks / Hapus,
  hapus dikonfirmasi (text box belum ikut undo — §6).
- **Map:** node `TextBoxNodeCard` — container yang sama seperti Board +
  port 12dp di tepi kiri/kanan, di tengah vertikal kotak. Geometri:
  `MapNode` mendapat `widthPx` per node; ukuran kotak diukur dengan
  `TextMeasurer` memakai gaya teks + konstanta padding/batas yang sama
  dengan render, supaya port/hit-test/grid cocok dengan kotak yang
  tergambar. `portCenters`/`edgeCurve`/hit-test menerima lebar per node.
  Karena `addTextBoxAtCenter` selalu mengisi posisi Map, sentinel grid
  (0,0) hanya muncul dari arsip lama tanpa `mapX`/`mapY` — kotak lebar di
  grid bisa tumpang tindih tetangga (diterima, dicatat).
- Dialog ubah teks yang sama di Board dan Map (testTag terpisah, pola
  dialog todo).

### 4.4 Save/Open — manifest ikut text box

- Manifest bertambah **`textBoxes[]`** opsional: `uuid`, `text`, `posX`,
  `posY`, `mapX`, `mapY`, `createdAt`. Edge boleh berujung `TEXTBOX`
  (`fromKind`/`toKind`).
- Saver: UUID segar per text box; validasi fail-fast sadar-kind diperluas
  (`TEXTBOX` dikenal, ujung harus ada di himpunan kind-nya).
- Opener: parse `textBoxes[]` (uuid unik, field opsional berdefault),
  sisip text box + edge terpetakan dalam **satu transaksi** yang sama;
  aturan validasi skema bertambah satu (text box), pesan gagal menyebut
  penyebabnya (K6 Save/Open).
- `formatVersion` **tetap 1** (aditif, seperti todo). Arsip lama tanpa
  `textBoxes[]` tetap terbuka; aplikasi lama membuka arsip baru ber-edge
  `TEXTBOX` akan menolaknya (kind tak dikenal) — sama seperti saat todo
  ditambahkan.
- `manifest-schema.md` + `manifest-example.json` diperbarui di X6.

## 5. To-do (X1–X7)

Satu fase per persetujuan user; kabari saat fase selesai dan sebelum fase
berikutnya (pola Todo). Tiap fase: commit → push → build Actions →
laporan jujur (kompilasi terbukti ≠ perilaku terbukti; uji perangkat di X7).

| # | Fase | Isi | Status |
|---|---|---|---|
| X1 | Data | Entitas `TextBox` + `TextBoxDao` + migrasi 13→14 + kind `TEXTBOX` + cascade repository + wiring `MainActivity` (§4.1) | **Selesai 2026-12-17** (kode; kompilasi via build Actions, migrasi di data nyata = X7) |
| X2 | ViewModel | Aliran `textBoxes` (db + override posisi Map, pola todo) + CRUD + `addTextBoxAtCenter` + posisi Board/Map; tanpa snapshot undo (§6) | **Selesai 2026-12-17** (kode; kompilasi via build Actions) |
| X3 | UI tambah | Seksi TEXT BOX di bawah TODO + demo + Blank + konfirmasi + dialog teks (§4.2) | **Selesai 2026-12-17** (kode; kompilasi via build Actions; kotak di kanvas = X4) |
| X4 | Board | Kartu container mengikuti teks + geser/ketuk/long-press + dialog ubah + hapus konfirmasi (§4.3) | **Selesai 2026-12-17** (kode; kompilasi via build Actions; perilaku = uji perangkat X7) |
| X5 | Map | Node + port + lebar per node di geometri + edge ke/dari text box + ketuk ubah teks (§4.3) | **Selesai 2026-12-17** (kode; kompilasi via build Actions; perilaku = uji perangkat X7) |
| X6 | Save/Open | `textBoxes[]` + kind `TEXTBOX` di Saver/Opener + skema/contoh manifest + unit test round-trip & penolakan (§4.4) | **Selesai 2026-12-17** (kode + 5 unit test baru, belum dieksekusi — pola test T6; kompilasi via build Actions) |
| X7 | Uji perangkat | Instal menimpa (migrasi 13→14 di data nyata); tambah/isi/Enter, geser, ketuk ubah, long-press hapus di Board; node + edge gambar↔text box & text box↔todo di Map; Save → Open utuh | Belum |

## 6. Di luar lingkup (v1)

- **Undo:** text box tidak ikut snapshot undo — bergabung ke item terbuka
  T7 todo (P4). Karena itu hapus wajib konfirmasi.
- Warna/bentuk/ukuran font per text box; rotasi/skala kotak.
- Hapus text box dari Map (hanya menu Board, K6).
- Rich text (tebal/miring/link) — teks polos saja.
