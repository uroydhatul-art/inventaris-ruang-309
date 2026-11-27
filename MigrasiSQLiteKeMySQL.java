import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class MigrasiSQLiteKeMySQL {
    private static final String[][] TABLES = {
        {"users", "id_user", "username", "nama", "password_hash",
            "password_salt", "role", "dibuat"},
        {"dosen", "user_id", "nidn", "program_studi", "fakultas"},
        {"mahasiswa", "user_id", "nrp", "nim", "program_studi",
            "fakultas", "angkatan"},
        {"inventaris", "id_barang", "kode_barang", "nama_barang", "kategori",
            "jumlah", "kondisi", "lokasi"},
        {"peminjaman", "id_peminjaman", "user_id", "id_barang", "jumlah",
            "tanggal_pengajuan", "tanggal_status", "status", "catatan",
            "persetujuan_admin_id"},
        {"pengembalian", "id_pengembalian", "peminjaman_id", "admin_id",
            "tanggal_kembali", "kondisi", "catatan"},
        {"pengajuan_pengembalian", "id_pengajuan", "peminjaman_id", "user_id",
            "tanggal_pengajuan", "status", "admin_id", "tanggal_status"},
        {"barang_masuk", "id_masuk", "id_barang", "admin_id", "jumlah",
            "tanggal_masuk", "catatan"},
        {"barang_keluar", "id_keluar", "id_barang", "admin_id", "jumlah",
            "tanggal_keluar", "catatan"},
        {"laporan_kerusakan", "id_laporan", "user_id", "id_barang",
            "deskripsi", "tanggal_laporan", "status"}
    };

    private MigrasiSQLiteKeMySQL() {
    }

    public static void main(String[] args) throws Exception {
        Path sourceFile = Paths.get(System.getProperty("inventaris.sqlite.path",
            Paths.get("data", "inventaris_ruang309.db").toString()))
            .toAbsolutePath().normalize();
        if (!Files.isRegularFile(sourceFile)) {
            throw new IllegalStateException("Database SQLite lama tidak ditemukan: " + sourceFile);
        }
        try (Connection source = DatabaseSQLite.bukaKoneksi(sourceFile);
             Connection target = DatabaseMySQL.bukaKoneksi()) {
            DatabaseMySQL.verifikasiSkema(target);
            salinData(source, target);
        }
    }

    private static void salinData(Connection source, Connection target)
            throws SQLException {
        for (String[] table : TABLES) {
            if (jumlahBaris(target, table[0]) != 0) {
                throw new SQLException(
                    "Migrasi dibatalkan: tabel MySQL " + table[0]
                        + " sudah berisi data. Data tujuan tidak diubah.");
            }
        }

        boolean autoCommit = target.getAutoCommit();
        target.setAutoCommit(false);
        List<String> summary = new ArrayList<>();
        try {
            for (String[] table : TABLES) {
                int copied = salinTabel(source, target, table);
                summary.add(table[0] + "=" + copied);
            }
            target.commit();
        } catch (SQLException ex) {
            try {
                target.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            throw new SQLException(
                "Migrasi gagal dan seluruh perubahan MySQL dibatalkan.", ex);
        } finally {
            target.setAutoCommit(autoCommit);
        }
        System.out.println("Migrasi selesai. Database SQLite lama tetap dipertahankan.");
        System.out.println(String.join(", ", summary));
    }

    private static int salinTabel(
            Connection source, Connection target, String[] table) throws SQLException {
        String tableName = table[0];
        String columns = joinColumns(table, 1);
        boolean returnRequests = "pengajuan_pengembalian".equals(tableName);
        String insertColumns = returnRequests
            ? columns + ",`pending_peminjaman_id`" : columns;
        int insertColumnCount = table.length - 1 + (returnRequests ? 1 : 0);
        String placeholders = String.join(",",
            java.util.Collections.nCopies(insertColumnCount, "?"));
        String selectSql = "SELECT " + columns + " FROM " + tableName;
        String insertSql = "INSERT INTO " + tableName
            + "(" + insertColumns + ") VALUES(" + placeholders + ")";
        int copied = 0;
        try (Statement query = source.createStatement();
             ResultSet rows = query.executeQuery(selectSql);
             PreparedStatement insert = target.prepareStatement(insertSql)) {
            while (rows.next()) {
                for (int i = 1; i < table.length; i++) {
                    insert.setObject(i, rows.getObject(i));
                }
                if (returnRequests) {
                    Object pendingId = "Menunggu".equals(rows.getString(5))
                        ? rows.getObject(2) : null;
                    insert.setObject(table.length, pendingId);
                }
                insert.executeUpdate();
                copied++;
            }
        }
        return copied;
    }

    private static int jumlahBaris(Connection connection, String table) throws SQLException {
        if (!table.matches("[a-z_]+")) throw new SQLException("Nama tabel migrasi tidak valid.");
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                 "SELECT COUNT(*) FROM " + table)) {
            if (!result.next()) throw new SQLException("Gagal menghitung tabel " + table + ".");
            return result.getInt(1);
        }
    }

    private static String joinColumns(String[] table, int start) {
        StringBuilder columns = new StringBuilder();
        for (int i = start; i < table.length; i++) {
            if (columns.length() > 0) columns.append(',');
            columns.append('`').append(table[i]).append('`');
        }
        return columns.toString();
    }
}
