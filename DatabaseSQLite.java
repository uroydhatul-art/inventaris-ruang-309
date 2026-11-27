import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public final class DatabaseSQLite {
    private static final String NAMA_DATABASE = "inventaris_ruang309.db";

    private DatabaseSQLite() {
    }

    public static Connection bukaKoneksi() throws SQLException {
        return bukaKoneksi(Paths.get(
            System.getProperty("user.dir"), "data", NAMA_DATABASE)
            .toAbsolutePath().normalize());
    }

    static Connection bukaKoneksi(Path fileDatabase) throws SQLException {
        if (fileDatabase == null) {
            throw new SQLException("Lokasi file SQLite tidak boleh kosong.");
        }
        fileDatabase = fileDatabase.toAbsolutePath().normalize();
        try {
            Files.createDirectories(fileDatabase.getParent());
        } catch (IOException | RuntimeException ex) {
            throw new SQLException(
                "Folder data aplikasi tidak dapat dibuat atau diakses.", ex);
        }

        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException ex) {
            throw new SQLException(
                "SQLite JDBC Driver tidak ditemukan. Pastikan "
                    + "lib/sqlite-jdbc-3.50.3.0.jar ada di classpath.",
                ex);
        }

        String jdbcPath = fileDatabase.toString().replace('\\', '/');
        Connection connection = null;
        try {
            connection = DriverManager.getConnection("jdbc:sqlite:" + jdbcPath);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys=ON");
                statement.execute("PRAGMA busy_timeout=5000");
            }
            inisialisasiSkema(connection);
            return connection;
        } catch (SQLException ex) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException closeError) {
                    ex.addSuppressed(closeError);
                }
            }
            throw new SQLException(
                "Database SQLite tidak dapat dibuka atau diinisialisasi di "
                    + fileDatabase + ".",
                ex);
        }
    }

    private static void inisialisasiSkema(Connection connection)
            throws SQLException {
        String[] ddl = {
            "CREATE TABLE IF NOT EXISTS roles ("
                + "kode_role TEXT PRIMARY KEY "
                + "CHECK(kode_role IN ('ADMIN_TU','DOSEN','MAHASISWA')),"
                + "nama_role TEXT NOT NULL UNIQUE)",
            "INSERT OR IGNORE INTO roles(kode_role,nama_role) VALUES "
                + "('ADMIN_TU','Admin TU'),('DOSEN','Dosen'),('MAHASISWA','Mahasiswa')",
            "CREATE TABLE IF NOT EXISTS users ("
                + "id_user INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "username TEXT NOT NULL UNIQUE,"
                + "nama TEXT NOT NULL,"
                + "password_hash TEXT NOT NULL,"
                + "password_salt TEXT,"
                + "role TEXT NOT NULL CHECK(role IN ('ADMIN_TU','DOSEN','MAHASISWA')),"
                + "dibuat TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)",
            "CREATE TABLE IF NOT EXISTS dosen ("
                + "user_id INTEGER PRIMARY KEY REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE CASCADE,"
                + "nidn TEXT NOT NULL DEFAULT '',"
                + "program_studi TEXT NOT NULL DEFAULT '',"
                + "fakultas TEXT NOT NULL DEFAULT '')",
            "CREATE TABLE IF NOT EXISTS mahasiswa ("
                + "user_id INTEGER PRIMARY KEY REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE CASCADE,"
                + "nrp TEXT NOT NULL DEFAULT '',"
                + "nim TEXT NOT NULL DEFAULT '',"
                + "program_studi TEXT NOT NULL DEFAULT '',"
                + "fakultas TEXT NOT NULL DEFAULT '',"
                + "angkatan TEXT NOT NULL DEFAULT '')",
            "CREATE TRIGGER IF NOT EXISTS trg_users_role_insert "
                + "BEFORE INSERT ON users "
                + "WHEN NOT EXISTS (SELECT 1 FROM roles WHERE kode_role=NEW.role) "
                + "BEGIN SELECT RAISE(ABORT,'Role pengguna tidak terdaftar.'); END",
            "CREATE TRIGGER IF NOT EXISTS trg_users_role_update "
                + "BEFORE UPDATE OF role ON users "
                + "WHEN NOT EXISTS (SELECT 1 FROM roles WHERE kode_role=NEW.role) "
                + "BEGIN SELECT RAISE(ABORT,'Role pengguna tidak terdaftar.'); END",
            "CREATE TRIGGER IF NOT EXISTS trg_users_profile_insert "
                + "AFTER INSERT ON users BEGIN "
                + "INSERT OR IGNORE INTO dosen(user_id) "
                + "SELECT NEW.id_user WHERE NEW.role='DOSEN'; "
                + "INSERT OR IGNORE INTO mahasiswa(user_id) "
                + "SELECT NEW.id_user WHERE NEW.role='MAHASISWA'; END",
            "CREATE TRIGGER IF NOT EXISTS trg_users_profile_update "
                + "AFTER UPDATE OF role ON users BEGIN "
                + "DELETE FROM dosen WHERE user_id=NEW.id_user AND NEW.role<>'DOSEN'; "
                + "DELETE FROM mahasiswa WHERE user_id=NEW.id_user "
                + "AND NEW.role<>'MAHASISWA'; "
                + "INSERT OR IGNORE INTO dosen(user_id) "
                + "SELECT NEW.id_user WHERE NEW.role='DOSEN'; "
                + "INSERT OR IGNORE INTO mahasiswa(user_id) "
                + "SELECT NEW.id_user WHERE NEW.role='MAHASISWA'; END",
            "CREATE TABLE IF NOT EXISTS inventaris ("
                + "id_barang INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "kode_barang TEXT NOT NULL,"
                + "nama_barang TEXT NOT NULL,"
                + "kategori TEXT NOT NULL DEFAULT '',"
                + "jumlah INTEGER NOT NULL DEFAULT 0 CHECK(jumlah>=0),"
                + "kondisi TEXT NOT NULL DEFAULT 'Baik',"
                + "lokasi TEXT NOT NULL DEFAULT '')",
            "CREATE INDEX IF NOT EXISTS idx_inventaris_kode "
                + "ON inventaris(kode_barang)",
            "CREATE INDEX IF NOT EXISTS idx_inventaris_nama "
                + "ON inventaris(nama_barang)",
            "CREATE TABLE IF NOT EXISTS peminjaman ("
                + "id_peminjaman INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "id_barang INTEGER NOT NULL REFERENCES inventaris(id_barang) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "jumlah INTEGER NOT NULL CHECK(jumlah>0),"
                + "tanggal_pengajuan TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + "tanggal_status TEXT,"
                + "status TEXT NOT NULL DEFAULT 'Menunggu' "
                + "CHECK(status IN ('Menunggu','Disetujui','Ditolak','Selesai')),"
                + "catatan TEXT NOT NULL DEFAULT '')",
            "CREATE INDEX IF NOT EXISTS idx_peminjaman_user_status "
                + "ON peminjaman(user_id,status)",
            "CREATE INDEX IF NOT EXISTS idx_peminjaman_barang_status "
                + "ON peminjaman(id_barang,status)",
            "CREATE TABLE IF NOT EXISTS pengembalian ("
                + "id_pengembalian INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "peminjaman_id INTEGER NOT NULL UNIQUE REFERENCES "
                + "peminjaman(id_peminjaman) ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "admin_id INTEGER NOT NULL REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "tanggal_kembali TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + "kondisi TEXT NOT NULL,"
                + "catatan TEXT NOT NULL DEFAULT '')",
            "CREATE TABLE IF NOT EXISTS pengajuan_pengembalian ("
                + "id_pengajuan INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "peminjaman_id INTEGER NOT NULL REFERENCES "
                + "peminjaman(id_peminjaman) ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "user_id INTEGER NOT NULL REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "tanggal_pengajuan TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + "status TEXT NOT NULL DEFAULT 'Menunggu' "
                + "CHECK(status IN ('Menunggu','Ditolak','Selesai')),"
                + "admin_id INTEGER REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "tanggal_status TEXT,"
                + "pending_peminjaman_id INTEGER)",
            "CREATE INDEX IF NOT EXISTS idx_pengajuan_pengembalian_user "
                + "ON pengajuan_pengembalian(user_id,status)",
            "CREATE INDEX IF NOT EXISTS idx_pengajuan_pengembalian_loan "
                + "ON pengajuan_pengembalian(peminjaman_id,id_pengajuan)",
            "CREATE TABLE IF NOT EXISTS barang_masuk ("
                + "id_masuk INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "id_barang INTEGER NOT NULL REFERENCES inventaris(id_barang) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "admin_id INTEGER NOT NULL REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "jumlah INTEGER NOT NULL CHECK(jumlah>0),"
                + "tanggal_masuk TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + "catatan TEXT NOT NULL DEFAULT '')",
            "CREATE INDEX IF NOT EXISTS idx_barang_masuk_barang_tanggal "
                + "ON barang_masuk(id_barang,tanggal_masuk)",
            "CREATE TABLE IF NOT EXISTS barang_keluar ("
                + "id_keluar INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "id_barang INTEGER NOT NULL REFERENCES inventaris(id_barang) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "admin_id INTEGER NOT NULL REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "jumlah INTEGER NOT NULL CHECK(jumlah>0),"
                + "tanggal_keluar TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + "catatan TEXT NOT NULL DEFAULT '')",
            "CREATE INDEX IF NOT EXISTS idx_barang_keluar_barang_tanggal "
                + "ON barang_keluar(id_barang,tanggal_keluar)",
            "CREATE TABLE IF NOT EXISTS laporan_kerusakan ("
                + "id_laporan INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL REFERENCES users(id_user) "
                + "ON UPDATE CASCADE ON DELETE RESTRICT,"
                + "id_barang INTEGER REFERENCES inventaris(id_barang) "
                + "ON UPDATE CASCADE ON DELETE SET NULL,"
                + "deskripsi TEXT NOT NULL,"
                + "tanggal_laporan TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + "status TEXT NOT NULL DEFAULT 'Menunggu' "
                + "CHECK(status IN ('Menunggu','Ditindaklanjuti','Selesai')))",
            "CREATE INDEX IF NOT EXISTS idx_laporan_status "
                + "ON laporan_kerusakan(status)"
        };

        try (Statement statement = connection.createStatement()) {
            for (String sql : ddl) statement.executeUpdate(sql);
        }

        tambahKolomJikaBelumAda(connection, "dosen", "program_studi",
            "TEXT NOT NULL DEFAULT ''");
        tambahKolomJikaBelumAda(connection, "dosen", "fakultas",
            "TEXT NOT NULL DEFAULT ''");
        tambahKolomJikaBelumAda(connection, "mahasiswa", "nim",
            "TEXT NOT NULL DEFAULT ''");
        tambahKolomJikaBelumAda(connection, "mahasiswa", "program_studi",
            "TEXT NOT NULL DEFAULT ''");
        tambahKolomJikaBelumAda(connection, "mahasiswa", "fakultas",
            "TEXT NOT NULL DEFAULT ''");
        tambahKolomJikaBelumAda(connection, "mahasiswa", "angkatan",
            "TEXT NOT NULL DEFAULT ''");
        tambahKolomJikaBelumAda(connection, "peminjaman", "persetujuan_admin_id",
            "INTEGER REFERENCES users(id_user) ON UPDATE CASCADE ON DELETE RESTRICT");
        tambahKolomJikaBelumAda(connection, "pengajuan_pengembalian",
            "pending_peminjaman_id", "INTEGER");

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                "UPDATE pengajuan_pengembalian SET pending_peminjaman_id="
                    + "CASE WHEN status='Menunggu' THEN peminjaman_id ELSE NULL END");
            statement.executeUpdate(
                "DROP INDEX IF EXISTS idx_pengajuan_pengembalian_pending");
            statement.executeUpdate(
                "CREATE UNIQUE INDEX IF NOT EXISTS "
                    + "uq_pengajuan_pengembalian_pending_value "
                    + "ON pengajuan_pengembalian(pending_peminjaman_id)");
            statement.executeUpdate(
                "INSERT OR IGNORE INTO dosen(user_id) "
                    + "SELECT id_user FROM users WHERE role='DOSEN'");
            statement.executeUpdate(
                "INSERT OR IGNORE INTO mahasiswa(user_id) "
                    + "SELECT id_user FROM users WHERE role='MAHASISWA'");
            statement.executeUpdate(
                "UPDATE mahasiswa SET nim=nrp WHERE nim='' AND nrp<>''");
        }

        salinInventarisLama(connection);
    }

    private static void tambahKolomJikaBelumAda(
            Connection connection, String tabel, String kolom, String definisi)
            throws SQLException {
        try (Statement query = connection.createStatement();
             ResultSet result = query.executeQuery("PRAGMA table_info(" + tabel + ")")) {
            while (result.next()) {
                if (kolom.equalsIgnoreCase(result.getString("name"))) return;
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                "ALTER TABLE " + tabel + " ADD COLUMN " + kolom + " " + definisi);
        }
    }

    private static void salinInventarisLama(Connection connection)
            throws SQLException {
        boolean adaTabelBarang;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='barang'")) {
            try (ResultSet result = statement.executeQuery()) {
                adaTabelBarang = result.next();
            }
        }
        if (!adaTabelBarang) return;

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                "INSERT OR IGNORE INTO inventaris "
                    + "(id_barang,kode_barang,nama_barang,kategori,jumlah,kondisi,lokasi) "
                    + "SELECT id_barang,COALESCE(kode_barang,''),COALESCE(nama_barang,''),"
                    + "COALESCE(kategori,''),COALESCE(jumlah,0),COALESCE(kondisi,'Baik'),"
                    + "COALESCE(lokasi,'') FROM barang");
        }
    }
}
