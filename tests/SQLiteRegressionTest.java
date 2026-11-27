import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalTime;

public final class SQLiteRegressionTest {
    private SQLiteRegressionTest() {
    }

    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("inventaris-ruang309-test-");
        Path file = folder.resolve("test.db");
        Path legacyFile = folder.resolve("legacy.db");
        try {
            testTimeBasedGreeting();
            run(file);
            testLegacyProfileMigration(legacyFile);
            System.out.println("SQLite regression checks passed.");
        } finally {
            Files.deleteIfExists(folder.resolve("test.db-wal"));
            Files.deleteIfExists(folder.resolve("test.db-shm"));
            Files.deleteIfExists(file);
            Files.deleteIfExists(folder.resolve("legacy.db-wal"));
            Files.deleteIfExists(folder.resolve("legacy.db-shm"));
            Files.deleteIfExists(legacyFile);
            Files.deleteIfExists(folder);
        }
    }

    private static void testTimeBasedGreeting() throws Exception {
        Method greeting = method("sapaanWaktu", LocalTime.class);
        assertEquals("Selamat Pagi \u2600\uFE0F",
            greeting.invoke(null, LocalTime.of(4, 0)), "morning boundary");
        assertEquals("Selamat Pagi \u2600\uFE0F",
            greeting.invoke(null, LocalTime.of(10, 59)), "morning end");
        assertEquals("Selamat Siang \uD83C\uDF24\uFE0F",
            greeting.invoke(null, LocalTime.of(11, 0)), "afternoon boundary");
        assertEquals("Selamat Siang \uD83C\uDF24\uFE0F",
            greeting.invoke(null, LocalTime.of(14, 59)), "afternoon end");
        assertEquals("Selamat Sore \uD83C\uDF07\uFE0F",
            greeting.invoke(null, LocalTime.of(15, 0)), "evening boundary");
        assertEquals("Selamat Sore \uD83C\uDF07\uFE0F",
            greeting.invoke(null, LocalTime.of(17, 59)), "evening end");
        assertEquals("Selamat Malam \uD83C\uDF19\uFE0F",
            greeting.invoke(null, LocalTime.of(18, 0)), "night boundary");
        assertEquals("Selamat Malam \uD83C\uDF19\uFE0F",
            greeting.invoke(null, LocalTime.MIDNIGHT), "midnight greeting");
        assertEquals("Selamat Malam \uD83C\uDF19\uFE0F",
            greeting.invoke(null, LocalTime.of(3, 59)), "night end");
    }

    private static void run(Path file) throws Exception {
        Method setupAdmin = method("buatAdminPertama",
            Connection.class, String.class, char[].class);
        Method addAccount = method("buatAkun",
            Connection.class, int.class, String.class, String.class,
            char[].class, String.class, String.class);
        Method saveRoleData = method("simpanDataRole",
            Connection.class, int.class, Integer.class, String.class,
            String.class, String.class, String.class, String.class,
            String.class, String.class, char[].class);
        Method verifyPassword = method("verifikasiPassword",
            char[].class, String.class, String.class);
        Method normalizeRole = method("normalizeRole", String.class);
        Method requireAdmin = method("pastikanAdminDatabase",
            Connection.class, int.class);
        Method submitLoan = method("simpanPengajuanPeminjaman",
            Connection.class, int.class, int.class, int.class, String.class);
        Method approveLoan = method("setujuiPeminjaman",
            Connection.class, int.class, int.class);
        Method saveInventory = method("simpanPerubahanInventaris",
            Connection.class, int.class, int.class, String.class, String.class,
            String.class, int.class, String.class, String.class);
        Method submitReturn = method("simpanPengajuanPengembalian",
            Connection.class, int.class, int.class);
        Method rejectReturn = method("tolakPengajuanPengembalian",
            Connection.class, int.class, int.class);
        Method completeReturn = method("simpanPengembalian",
            Connection.class, int.class, int.class, String.class, boolean.class);
        Method stockMutation = method("simpanMutasiStok",
            Connection.class, int.class, int.class, int.class, String.class, boolean.class);

        int adminId;
        int lecturerId;
        int studentId;
        int itemId;
        int loanId;

        try (Connection connection = DatabaseSQLite.bukaKoneksi(file)) {
            assertEquals(1, scalar(connection, "PRAGMA foreign_keys"),
                "foreign keys enabled");
            assertEquals(3, scalar(connection, "SELECT COUNT(*) FROM roles"),
                "three roles initialized");

            Object admin = setupAdmin.invoke(null, connection, "test-admin",
                "admin-password".toCharArray());
            adminId = intField(admin, "id");
            addAccount.invoke(null, connection, adminId, "test-lecturer",
                "Dosen Uji", "lecturer-password".toCharArray(), "DOSEN", "NIDN-TEST");
            addAccount.invoke(null, connection, adminId, "test-student",
                "Mahasiswa Uji", "student-password".toCharArray(), "MAHASISWA", "NRP-TEST");
            lecturerId = userId(connection, "test-lecturer");
            studentId = userId(connection, "test-student");
            saveRoleData.invoke(null, connection, adminId, lecturerId, "DOSEN",
                "test-lecturer", "Dosen Uji", "NIDN-TEST", "Informatika",
                "Fakultas Teknik", "", new char[0]);
            saveRoleData.invoke(null, connection, adminId, studentId, "MAHASISWA",
                "test-student", "Mahasiswa Uji", "NIM-TEST", "Sistem Informasi",
                "Fakultas Teknik", "2024", new char[0]);

            assertEquals("ADMIN_TU", normalizeRole.invoke(null, "ADMIN_TU"),
                "admin role recognized");
            assertEquals("DOSEN", normalizeRole.invoke(null, "DOSEN"),
                "lecturer role recognized");
            assertEquals("MAHASISWA", normalizeRole.invoke(null, "MAHASISWA"),
                "student role recognized");
            assertEquals(1, scalar(connection,
                "SELECT COUNT(*) FROM dosen WHERE user_id=" + lecturerId
                    + " AND nidn='NIDN-TEST'"), "dosen profile saved");
            assertEquals(1, scalar(connection,
                "SELECT COUNT(*) FROM mahasiswa WHERE user_id=" + studentId
                    + " AND nrp='NIM-TEST' AND nim='NIM-TEST' "
                    + "AND program_studi='Sistem Informasi' AND angkatan='2024'"),
                "mahasiswa profile saved");
            assertEquals(1, scalar(connection,
                "SELECT COUNT(*) FROM dosen WHERE user_id=" + lecturerId
                    + " AND program_studi='Informatika' "
                    + "AND fakultas='Fakultas Teknik'"),
                "dosen academic profile saved");

            assertLogin(connection, verifyPassword, "test-admin",
                "admin-password", "ADMIN_TU");
            assertLogin(connection, verifyPassword, "test-lecturer",
                "lecturer-password", "DOSEN");
            assertLogin(connection, verifyPassword, "test-student",
                "student-password", "MAHASISWA");
            assertEquals(false, verifyPassword.invoke(null,
                "wrong-password".toCharArray(), null, hashFor(connection, adminId)),
                "invalid password rejected");

            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO inventaris"
                        + "(kode_barang,nama_barang,kategori,jumlah,kondisi,lokasi) "
                        + "VALUES (?,?,?,?,?,?)")) {
                insert.setString(1, "TEST-001");
                insert.setString(2, "Barang Uji");
                insert.setString(3, "Perangkat");
                insert.setInt(4, 5);
                insert.setString(5, "Baik");
                insert.setString(6, "Ruang Uji");
                insert.executeUpdate();
            }
            itemId = (int) scalar(connection, "SELECT last_insert_rowid()");
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE inventaris SET jumlah=6 WHERE id_barang=?")) {
                update.setInt(1, itemId);
                assertEquals(1, update.executeUpdate(), "inventory update");
            }
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE inventaris SET jumlah=5 WHERE id_barang=?")) {
                update.setInt(1, itemId);
                update.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO inventaris(kode_barang,nama_barang,jumlah) VALUES(?,?,?)")) {
                insert.setString(1, "TEST-DELETE");
                insert.setString(2, "Barang Hapus");
                insert.setInt(3, 1);
                insert.executeUpdate();
            }
            int deleteId = (int) scalar(connection, "SELECT last_insert_rowid()");
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM inventaris WHERE id_barang=?")) {
                delete.setInt(1, deleteId);
                assertEquals(1, delete.executeUpdate(), "inventory delete");
            }

            expectSqlFailure(requireAdmin, connection, lecturerId);
            expectSqlFailure(submitLoan, connection, adminId, itemId, 1, "invalid role");
            submitLoan.invoke(null, connection, lecturerId, itemId, 2, "loan test");
            loanId = (int) scalar(connection, "SELECT last_insert_rowid()");
            submitLoan.invoke(null, connection, studentId, itemId, 4, "overstock test");
            int excessiveLoanId = (int) scalar(connection, "SELECT last_insert_rowid()");
            approveLoan.invoke(null, connection, adminId, loanId);
            assertEquals("Disetujui", text(connection,
                "SELECT status FROM peminjaman WHERE id_peminjaman=" + loanId),
                "admin approves loan");
            assertEquals(adminId, scalar(connection,
                "SELECT persetujuan_admin_id FROM peminjaman WHERE id_peminjaman=" + loanId),
                "loan approval records approving admin");
            expectSqlFailure(saveInventory, connection, adminId, itemId,
                "TEST-001", "Barang Uji", "Perangkat", 1, "Baik", "Ruang Uji");
            assertEquals(5, scalar(connection,
                "SELECT jumlah FROM inventaris WHERE id_barang=" + itemId),
                "inventory quantity is not reduced below active loans");

            expectSqlFailure(approveLoan, connection, adminId, excessiveLoanId);
            assertEquals("Menunggu", text(connection,
                "SELECT status FROM peminjaman WHERE id_peminjaman=" + excessiveLoanId),
                "oversized loan remains pending");

            expectSqlFailure(stockMutation, connection, lecturerId, itemId, 1,
                "unauthorized stock mutation", true);
            stockMutation.invoke(null, connection, adminId, itemId, 1,
                "stock out test", false);
            stockMutation.invoke(null, connection, adminId, itemId, 1,
                "stock in test", true);

            assertEquals(true, submitReturn.invoke(null, connection, lecturerId, loanId),
                "member submits return request");
            assertEquals(loanId, scalar(connection,
                "SELECT pending_peminjaman_id FROM pengajuan_pengembalian "
                    + "WHERE peminjaman_id=" + loanId + " AND status='Menunggu'"),
                "pending return request stores loan id");
            assertEquals(false, submitReturn.invoke(null, connection, lecturerId, loanId),
                "duplicate pending return request rejected");
            try (PreparedStatement duplicate = connection.prepareStatement(
                    "INSERT INTO pengajuan_pengembalian"
                        + "(peminjaman_id,user_id,status,pending_peminjaman_id) "
                        + "VALUES(?,?,'Menunggu',?)")) {
                duplicate.setInt(1, loanId);
                duplicate.setInt(2, lecturerId);
                duplicate.setInt(3, loanId);
                try {
                    duplicate.executeUpdate();
                    throw new AssertionError("Expected pending unique index violation");
                } catch (SQLException ex) {
                    assertEquals(true, DatabaseMySQL.isDuplicateKeyViolation(ex),
                        "pending unique violation recognized");
                }
            }
            assertEquals(true, rejectReturn.invoke(null, connection, adminId, loanId),
                "admin rejects return request");
            assertEquals("Ditolak", text(connection,
                "SELECT status FROM pengajuan_pengembalian WHERE peminjaman_id=" + loanId),
                "return request rejected");
            assertEquals(0, scalar(connection,
                "SELECT COUNT(*) FROM pengajuan_pengembalian "
                    + "WHERE peminjaman_id=" + loanId
                    + " AND pending_peminjaman_id IS NOT NULL"),
                "reject clears pending loan id");
            assertEquals(true, submitReturn.invoke(null, connection, lecturerId, loanId),
                "member can resubmit after rejection");
            completeReturn.invoke(null, connection, adminId, loanId,
                "Baik", true);
            assertEquals("Selesai", text(connection,
                "SELECT status FROM peminjaman WHERE id_peminjaman=" + loanId),
                "admin completes return");
            assertEquals(1, scalar(connection,
                "SELECT COUNT(*) FROM pengembalian WHERE peminjaman_id=" + loanId),
                "return transaction recorded");
            assertEquals(0, scalar(connection,
                "SELECT COUNT(*) FROM pengajuan_pengembalian "
                    + "WHERE peminjaman_id=" + loanId
                    + " AND pending_peminjaman_id IS NOT NULL"),
                "completion clears pending loan id");

        }

        try (Connection reopened = DatabaseSQLite.bukaKoneksi(file)) {
            assertEquals(3, scalar(reopened, "SELECT COUNT(*) FROM users"),
                "users persist after reopen");
            assertEquals(1, scalar(reopened,
                "SELECT COUNT(*) FROM peminjaman WHERE status='Selesai'"),
                "loan state persists after reopen");
            assertEquals(1, scalar(reopened,
                "SELECT COUNT(*) FROM pengembalian"), "return persists after reopen");
            assertEquals(1, scalar(reopened,
                "SELECT COUNT(*) FROM inventaris WHERE kode_barang='TEST-001'"),
                "inventory record persists");
            assertEquals(0, scalar(reopened,
                "SELECT COUNT(*) FROM inventaris WHERE kode_barang='TEST-DELETE'"),
                "inventory deletion persists");
        }
    }

    private static void testLegacyProfileMigration(Path file) throws Exception {
        Class.forName("org.sqlite.JDBC");
        try (Connection connection = DriverManager.getConnection(
                "jdbc:sqlite:" + file.toAbsolutePath().toString().replace('\\', '/'));
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE roles (kode_role TEXT PRIMARY KEY,"
                + "nama_role TEXT NOT NULL UNIQUE)");
            statement.execute("INSERT INTO roles VALUES "
                + "('DOSEN','Dosen'),('MAHASISWA','Mahasiswa'),('ADMIN_TU','Admin TU')");
            statement.execute("CREATE TABLE users (id_user INTEGER PRIMARY KEY,"
                + "username TEXT NOT NULL UNIQUE,nama TEXT NOT NULL,"
                + "password_hash TEXT NOT NULL,password_salt TEXT,"
                + "role TEXT NOT NULL,dibuat TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("INSERT INTO users(id_user,username,nama,password_hash,role) "
                + "VALUES(1,'legacy-dosen','Dosen Lama','hash','DOSEN'),"
                + "(2,'legacy-mahasiswa','Mahasiswa Lama','hash','MAHASISWA')");
            statement.execute("CREATE TABLE dosen (user_id INTEGER PRIMARY KEY,"
                + "nidn TEXT NOT NULL DEFAULT '')");
            statement.execute("CREATE TABLE mahasiswa (user_id INTEGER PRIMARY KEY,"
                + "nrp TEXT NOT NULL DEFAULT '')");
            statement.execute("INSERT INTO dosen VALUES(1,'NIDN-LAMA')");
            statement.execute("INSERT INTO mahasiswa VALUES(2,'NIM-LAMA')");
            statement.execute("CREATE TABLE inventaris (id_barang INTEGER PRIMARY KEY,"
                + "kode_barang TEXT NOT NULL,nama_barang TEXT NOT NULL,"
                + "kategori TEXT NOT NULL DEFAULT '',jumlah INTEGER NOT NULL DEFAULT 0,"
                + "kondisi TEXT NOT NULL DEFAULT 'Baik',lokasi TEXT NOT NULL DEFAULT '')");
            statement.execute("INSERT INTO inventaris VALUES "
                + "(7,'LAMA-001','Barang Tetap','Perangkat',4,'Baik','Ruang 309')");
        }

        try (Connection migrated = DatabaseSQLite.bukaKoneksi(file)) {
            assertEquals("NIDN-LAMA", text(migrated,
                "SELECT nidn FROM dosen WHERE user_id=1"),
                "legacy dosen identity preserved");
            assertEquals("NIM-LAMA", text(migrated,
                "SELECT nim FROM mahasiswa WHERE user_id=2"),
                "legacy NRP copied to NIM");
            assertEquals(1, scalar(migrated,
                "SELECT COUNT(*) FROM inventaris WHERE id_barang=7 "
                    + "AND nama_barang='Barang Tetap' AND jumlah=4"),
                "legacy inventory preserved");
        }
    }

    private static void assertLogin(
            Connection connection, Method verifier, String username,
            String password, String role) throws Exception {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT password_hash,password_salt,role FROM users WHERE username=?")) {
            query.setString(1, username);
            try (ResultSet result = query.executeQuery()) {
                if (!result.next()) throw new AssertionError("account missing: " + username);
                assertEquals(role, result.getString(3), "login role for " + username);
                assertEquals(true, verifier.invoke(null, password.toCharArray(),
                    result.getString(2), result.getString(1)),
                    "login password for " + username);
            }
        }
    }

    private static String hashFor(Connection connection, int userId)
            throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT password_hash FROM users WHERE id_user=?")) {
            query.setInt(1, userId);
            try (ResultSet result = query.executeQuery()) {
                if (!result.next()) throw new AssertionError("account missing");
                return result.getString(1);
            }
        }
    }

    private static Method method(String name, Class<?>... parameters)
            throws ReflectiveOperationException {
        Method method = InventarisRuang309.class.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static int userId(Connection connection, String username)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id_user FROM users WHERE username=?")) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new AssertionError("account not found");
                return result.getInt(1);
            }
        }
    }

    private static int intField(Object object, String fieldName)
            throws ReflectiveOperationException {
        java.lang.reflect.Field field = object.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getInt(object);
    }

    private static int scalar(Connection connection, String sql)
            throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            if (!result.next()) throw new AssertionError("query returned no rows");
            return result.getInt(1);
        }
    }

    private static String text(Connection connection, String sql)
            throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            if (!result.next()) throw new AssertionError("query returned no rows");
            return result.getString(1);
        }
    }

    private static void expectSqlFailure(Method method, Object... arguments)
            throws Exception {
        try {
            method.invoke(null, arguments);
            throw new AssertionError("Expected SQLException from " + method.getName());
        } catch (InvocationTargetException ex) {
            if (!(ex.getCause() instanceof SQLException)) throw ex;
        }
    }

    private static void assertEquals(
            Object expected, Object actual, String description) {
        if (!expected.equals(actual)) {
            throw new AssertionError(description + ": expected " + expected
                + ", received " + actual);
        }
    }
}
