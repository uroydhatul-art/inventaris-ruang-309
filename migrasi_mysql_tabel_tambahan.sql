-- Migrasi aditif untuk tabel yang belum ada di inventaris_309.
-- Buat backup database sebelum menjalankan. Tidak menghapus atau mengubah
-- baris pada tabel yang sudah ada.
USE inventaris_309;

CREATE TABLE IF NOT EXISTS pengajuan_pengembalian (
    id_pengajuan BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    peminjaman_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    tanggal_pengajuan TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'Menunggu',
    admin_id BIGINT UNSIGNED NULL,
    tanggal_status TIMESTAMP NULL,
    pending_peminjaman_id BIGINT UNSIGNED NULL,
    PRIMARY KEY (id_pengajuan),
    UNIQUE KEY uq_pengajuan_pengembalian_pending (pending_peminjaman_id),
    KEY idx_pengajuan_pengembalian_user (user_id, status),
    KEY idx_pengajuan_pengembalian_loan (peminjaman_id, id_pengajuan),
    CONSTRAINT chk_pengajuan_pengembalian_status
        CHECK (status IN ('Menunggu', 'Ditolak', 'Selesai')),
    CONSTRAINT fk_pengajuan_pengembalian_peminjaman FOREIGN KEY (peminjaman_id)
        REFERENCES peminjaman(id_peminjaman)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_pengajuan_pengembalian_user FOREIGN KEY (user_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_pengajuan_pengembalian_admin FOREIGN KEY (admin_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS barang_masuk (
    id_masuk BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    id_barang BIGINT UNSIGNED NOT NULL,
    admin_id BIGINT UNSIGNED NOT NULL,
    jumlah INT NOT NULL,
    tanggal_masuk TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    catatan VARCHAR(500) NOT NULL DEFAULT '',
    PRIMARY KEY (id_masuk),
    KEY idx_barang_masuk_barang_tanggal (id_barang, tanggal_masuk),
    CONSTRAINT chk_barang_masuk_jumlah CHECK (jumlah > 0),
    CONSTRAINT fk_barang_masuk_barang FOREIGN KEY (id_barang)
        REFERENCES inventaris(id_barang)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_barang_masuk_admin FOREIGN KEY (admin_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS barang_keluar (
    id_keluar BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    id_barang BIGINT UNSIGNED NOT NULL,
    admin_id BIGINT UNSIGNED NOT NULL,
    jumlah INT NOT NULL,
    tanggal_keluar TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    catatan VARCHAR(500) NOT NULL DEFAULT '',
    PRIMARY KEY (id_keluar),
    KEY idx_barang_keluar_barang_tanggal (id_barang, tanggal_keluar),
    CONSTRAINT chk_barang_keluar_jumlah CHECK (jumlah > 0),
    CONSTRAINT fk_barang_keluar_barang FOREIGN KEY (id_barang)
        REFERENCES inventaris(id_barang)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_barang_keluar_admin FOREIGN KEY (admin_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS laporan_kerusakan (
    id_laporan BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    id_barang BIGINT UNSIGNED NULL,
    deskripsi VARCHAR(500) NOT NULL,
    tanggal_laporan TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(24) NOT NULL DEFAULT 'Menunggu',
    PRIMARY KEY (id_laporan),
    KEY idx_laporan_status (status),
    KEY idx_laporan_user_date (user_id, tanggal_laporan),
    CONSTRAINT chk_laporan_kerusakan_status
        CHECK (status IN ('Menunggu', 'Ditindaklanjuti', 'Selesai')),
    CONSTRAINT fk_laporan_kerusakan_user FOREIGN KEY (user_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_laporan_kerusakan_barang FOREIGN KEY (id_barang)
        REFERENCES inventaris(id_barang)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE=InnoDB;
