CREATE DATABASE IF NOT EXISTS inventaris_309
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
USE inventaris_309;

CREATE TABLE IF NOT EXISTS roles (
    kode_role VARCHAR(20) NOT NULL,
    nama_role VARCHAR(40) NOT NULL,
    PRIMARY KEY (kode_role),
    UNIQUE KEY uq_roles_nama (nama_role)
) ENGINE=InnoDB;

INSERT INTO roles(kode_role, nama_role) VALUES
    ('ADMIN_TU', 'Admin TU'),
    ('DOSEN', 'Dosen'),
    ('MAHASISWA', 'Mahasiswa')
ON DUPLICATE KEY UPDATE nama_role=VALUES(nama_role);

CREATE TABLE IF NOT EXISTS users (
    id_user BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username VARCHAR(80) NOT NULL,
    nama VARCHAR(160) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    password_salt VARCHAR(255) NULL,
    `role` VARCHAR(20) NOT NULL,
    dibuat TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id_user),
    UNIQUE KEY uq_users_username (username),
    KEY idx_users_role (`role`),
    CONSTRAINT fk_users_role FOREIGN KEY (`role`)
        REFERENCES roles(kode_role)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS dosen (
    user_id BIGINT UNSIGNED NOT NULL,
    nidn VARCHAR(40) NOT NULL DEFAULT '',
    program_studi VARCHAR(120) NOT NULL DEFAULT '',
    fakultas VARCHAR(120) NOT NULL DEFAULT '',
    PRIMARY KEY (user_id),
    CONSTRAINT fk_dosen_user FOREIGN KEY (user_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS mahasiswa (
    user_id BIGINT UNSIGNED NOT NULL,
    nrp VARCHAR(40) NOT NULL DEFAULT '',
    nim VARCHAR(40) NOT NULL DEFAULT '',
    program_studi VARCHAR(120) NOT NULL DEFAULT '',
    fakultas VARCHAR(120) NOT NULL DEFAULT '',
    angkatan VARCHAR(10) NOT NULL DEFAULT '',
    PRIMARY KEY (user_id),
    CONSTRAINT fk_mahasiswa_user FOREIGN KEY (user_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS inventaris (
    id_barang BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    kode_barang VARCHAR(80) NOT NULL,
    nama_barang VARCHAR(160) NOT NULL,
    kategori VARCHAR(100) NOT NULL DEFAULT '',
    jumlah INT NOT NULL DEFAULT 0,
    kondisi VARCHAR(40) NOT NULL DEFAULT 'Baik',
    lokasi VARCHAR(120) NOT NULL DEFAULT '',
    PRIMARY KEY (id_barang),
    KEY idx_inventaris_kode (kode_barang),
    KEY idx_inventaris_nama (nama_barang),
    CONSTRAINT chk_inventaris_jumlah CHECK (jumlah >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS peminjaman (
    id_peminjaman BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    id_barang BIGINT UNSIGNED NOT NULL,
    jumlah INT NOT NULL,
    tanggal_pengajuan TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    tanggal_status TIMESTAMP NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'Menunggu',
    catatan VARCHAR(300) NOT NULL DEFAULT '',
    persetujuan_admin_id BIGINT UNSIGNED NULL,
    PRIMARY KEY (id_peminjaman),
    KEY idx_peminjaman_user_status (user_id, status),
    KEY idx_peminjaman_barang_status (id_barang, status),
    CONSTRAINT chk_peminjaman_jumlah CHECK (jumlah > 0),
    CONSTRAINT chk_peminjaman_status
        CHECK (status IN ('Menunggu', 'Disetujui', 'Ditolak', 'Selesai')),
    CONSTRAINT fk_peminjaman_user FOREIGN KEY (user_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_peminjaman_barang FOREIGN KEY (id_barang)
        REFERENCES inventaris(id_barang)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_peminjaman_admin FOREIGN KEY (persetujuan_admin_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS pengembalian (
    id_pengembalian BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    peminjaman_id BIGINT UNSIGNED NOT NULL,
    admin_id BIGINT UNSIGNED NOT NULL,
    tanggal_kembali TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    kondisi VARCHAR(40) NOT NULL,
    catatan VARCHAR(500) NOT NULL DEFAULT '',
    PRIMARY KEY (id_pengembalian),
    UNIQUE KEY uq_pengembalian_peminjaman (peminjaman_id),
    CONSTRAINT fk_pengembalian_peminjaman FOREIGN KEY (peminjaman_id)
        REFERENCES peminjaman(id_peminjaman)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_pengembalian_admin FOREIGN KEY (admin_id)
        REFERENCES users(id_user)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE=InnoDB;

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
