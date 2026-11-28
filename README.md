## How to Build & Run

### 1. use Docker Compose (Direkomendasikan)
Make sure Docker is running, then run the following command from the project's root directory:
```bash
docker compose up --build -d
```

logs:

```bash
docker compose ps
docker compose logs -f parkease-api
```

* API `http://localhost:8080`
* PostgreSQL port `5432` (database `parkease`)
* Data /seeder (`LOT-JKT01` dan `RateCard`)

Stop Service:

```bash
docker compose down
```

## Run Test

terminal:

```bash
mvn clean test
```



test with container:

```bash
docker compose run --rm parkease-api mvn test
```

---

## Asumassumptions made about business rules

### 1. Perhitungan Batas Tengah Malam (23:59)
* Perhitungan biaya parkir menerapkan grace period (bawaan 15 menit)
* Pada **Case B** (2024-03-15 07:00 hingga 2024-03-16 09:00, jenis kendaraan TRUCK, tarif Rp 15.000/jam atau Rp 7.500 per blok 30 menit, daily cap Rp 120.000, grace period 15 menit, overnight surcharge Rp 30.000):
  * Batas akhir hari kalender pertama ditetapkan pada 23:59 sebelum memasuki 00:00 pada hari berikutnya (2024-03-16).
  * Biaya harian pada masing-masing hari dibatasi oleh dailyCap sebesar Rp 120.000.
  * Satu kali pergantian hari kalender (15 Maret ke 16 Maret) memicu overnightSurcharge sebesar Rp 30.000.
  * Total biaya yang dihasilkan adalah Rp 120.000 (Hari ke-1) + Rp 120.000 (Hari ke-2) + Rp 30.000 (Overnight Surcharge) = Rp 270.000,00.

### 2. Aturan Waktu Pembatalan lateCancellation dan Keterlambatan Check-in NO_SHOW
* **Pembatalan cancelReservation :** Pembatalan yang dilakukan dalam kurun waktu 30 menit sebelum plannedStartTime (berdasarkan Clock yang digunakan) menetapkan lateCancellation = true. Pembatalan yang dilakukan lebih dari 30 menit sebelum waktu mulai menetapkan lateCancellation = false. Status reservasi diubah menjadi CANCELLED dan slot dikembalikan menjadi AVAILABLE.
* **Keterlambatan Check-in (checkIn):** Apabila proses checkIn dilakukan lebih dari 30 menit setelah plannedStartTime, status reservasi berubah menjadi NO_SHOW dan slot dilepaskan kembali menjadi AVAILABLE.

### 3. Perilaku Status Slot (SlotStatus)
* AVAILABLE: Slot kosong dan tersedia untuk dipesan maupun digunakan.
* RESERVED: Slot dialokasikan untuk reservasi pada rentang waktu tertentu.
* OCCUPIED: Slot sedang digunakan setelah kendaraan melakukan checkIn (ACTIVE).
* MAINTENANCE: Slot berada dalam masa perawatan dan tidak tersedia untuk reservasi baru.
* Pada proses pembuatan reservasi, pemilihan slot memprioritaskan floorLevel terendah diikuti slotId terkecil secara leksikografis (seperti A-01 lalu A-02 pada lantai 0, kemudian B-01 pada lantai 1), dengan memastikan tidak terjadi tumpang tindih (overlap) rentang waktu dengan reservasi lain.

---

## Keterbatasan dan Trade-off Desain

* **Locking Konkurensi per Lot di Memori (LotLockManager):** Menggunakan ConcurrentHashMap<String, ReentrantLock> di dalam memori aplikasi untuk menyerialisasi operasi berdasarkan lotId. Pendekatan ini memberikan eksekusi yang cepat dan self-contained tanpa ketergantungan pada layanan eksternal seperti Redis
* **Basis Data In-Memory H2 untuk Pengujian:** @DataJpaTest menggunakan H2 in-memory agar pengujian berjalan cepat dan terisolasi tanpa memerlukan basis data eksternal aktif, sedangkan lingkungan aplikasi utama maupun Docker menggunakan PostgreSQL.