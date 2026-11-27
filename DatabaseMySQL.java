import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public final class DatabaseMySQL {
    private static final String DEFAULT_HOST = "localhost";
    private static final String DEFAULT_PORT = "3306";
    private static final String DEFAULT_DATABASE = "inventaris_309";
    private static final String JDBC_OPTIONS =
        "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC"
            + "&allowPublicKeyRetrieval=true&sslMode=PREFERRED";
    private static final String[] REQUIRED_TABLES = {
        "roles", "users", "dosen", "mahasiswa", "inventaris", "peminjaman",
        "pengembalian", "pengajuan_pengembalian", "barang_masuk",
        "barang_keluar", "laporan_kerusakan"
    };
    private static final Map<String, List<String>> REQUIRED_COLUMNS = requiredColumns();
    private static final Map<String, List<String>> REQUIRED_RELATIONS = requiredRelations();

    private DatabaseMySQL() {
    }

    public static Connection bukaKoneksi() throws SQLException {
        Map<String, String> local = bacaKonfigurasiLokal();
        String url = konfigurasi("INVENTARIS_DB_URL", null, local);
        String host = konfigurasi("INVENTARIS_DB_HOST", DEFAULT_HOST, local).trim();
        String portValue = konfigurasi("INVENTARIS_DB_PORT", DEFAULT_PORT, local).trim();
        String database = konfigurasi("INVENTARIS_DB_NAME", DEFAULT_DATABASE, local).trim();
        String username = konfigurasi("INVENTARIS_DB_USER", null, local);
        String password = konfigurasi("INVENTARIS_DB_PASSWORD", "", local);
        if (username == null || username.trim().isEmpty()
                || "your_mysql_user".equalsIgnoreCase(username.trim())) {
            throw new SQLException(
                "Konfigurasi database Inventaris Ruang 309 belum lengkap: isi "
                    + "INVENTARIS_DB_USER pada %LOCALAPPDATA%\\Inventaris309\\.env "
                    + "atau environment Windows.");
        }
        int port;
        try {
            port = Integer.parseInt(portValue);
        } catch (NumberFormatException ex) {
            throw new SQLException("INVENTARIS_DB_PORT harus berupa angka.", ex);
        }
        if (port < 1 || port > 65535) {
            throw new SQLException("INVENTARIS_DB_PORT harus berada pada rentang 1-65535.");
        }
        if (host.isEmpty() || !database.matches("[A-Za-z0-9_$-]+")) {
            throw new SQLException(
                "INVENTARIS_DB_HOST tidak boleh kosong dan INVENTARIS_DB_NAME "
                    + "hanya boleh berisi huruf, angka, _, $, atau -.");
        }
        if (url == null || url.trim().isEmpty()) {
            String jdbcHost = host.indexOf(':') >= 0 && !host.startsWith("[")
                ? "[" + host + "]" : host;
            url = "jdbc:mysql://" + jdbcHost + ":" + port + "/" + database + JDBC_OPTIONS;
        } else {
            url = url.trim();
        }
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ex) {
            throw new SQLException(
                "MySQL Connector/J tidak ditemukan. Pastikan "
                    + "lib/mysql-connector-j-9.5.0.jar ada di classpath.",
                ex);
        }
        Properties properties = new Properties();
        properties.setProperty("user", username.trim());
        properties.setProperty("password", password);
        try {
            return DriverManager.getConnection(url, properties);
        } catch (SQLException ex) {
            throw new SQLException(
                "Koneksi ke MySQL/MariaDB gagal. Periksa server, host, port, "
                    + "nama database, username, dan password pada konfigurasi lokal.",
                ex);
        }
    }

    public static boolean isDuplicateKeyViolation(SQLException exception) {
        for (SQLException current = exception; current != null;
             current = current.getNextException()) {
            String state = current.getSQLState();
            String message = current.getMessage();
            if (current.getErrorCode() == 1062 || "23505".equals(state)) return true;
            if ((current.getErrorCode() == 19 || current.getErrorCode() == 2067
                    || current.getErrorCode() == 1555)
                    && message != null
                    && message.toLowerCase(java.util.Locale.ROOT)
                        .contains("unique constraint failed")) {
                return true;
            }
        }
        return false;
    }

    public static void verifikasiSkema(Connection connection) throws SQLException {
        if (connection == null || connection.isClosed()) {
            throw new SQLException("Koneksi MySQL/MariaDB tidak tersedia.");
        }
        DatabaseMetaData metadata = connection.getMetaData();
        List<String> missing = new ArrayList<>();
        List<String> missingColumns = new ArrayList<>();
        List<String> missingRelations = new ArrayList<>();
        List<String> invalidColumnTypes = new ArrayList<>();
        List<String> missingIndexes = new ArrayList<>();
        for (String required : REQUIRED_TABLES) {
            boolean found = false;
            try (ResultSet tables = metadata.getTables(
                    connection.getCatalog(), null, required, new String[]{"TABLE"})) {
                while (tables.next()) {
                    if (required.equalsIgnoreCase(tables.getString("TABLE_NAME"))) {
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                missing.add(required);
                continue;
            }

            List<String> columns = new ArrayList<>();
            try (ResultSet result = metadata.getColumns(
                    connection.getCatalog(), null, required, null)) {
                while (result.next()) {
                    if (required.equalsIgnoreCase(result.getString("TABLE_NAME"))) {
                        String column = result.getString("COLUMN_NAME").toLowerCase(
                            java.util.Locale.ROOT);
                        columns.add(column);
                        if ("pengajuan_pengembalian".equals(required)
                                && "pending_peminjaman_id".equals(column)) {
                            String type = result.getString("TYPE_NAME");
                            if (type == null
                                    || !type.toUpperCase(java.util.Locale.ROOT)
                                        .contains("BIGINT")
                                    || !type.toUpperCase(java.util.Locale.ROOT)
                                        .contains("UNSIGNED")
                                    || "NO".equalsIgnoreCase(
                                        result.getString("IS_NULLABLE"))
                                    || "YES".equalsIgnoreCase(
                                        result.getString("IS_GENERATEDCOLUMN"))) {
                                invalidColumnTypes.add(required + "." + column
                                    + " harus kolom biasa BIGINT UNSIGNED NULL");
                            }
                        }
                        if ("pengajuan_pengembalian".equals(required)
                                && "status".equals(column)
                                && (!"VARCHAR".equalsIgnoreCase(
                                        result.getString("TYPE_NAME"))
                                    || result.getInt("COLUMN_SIZE") != 20)) {
                            invalidColumnTypes.add(required + "." + column
                                + " harus VARCHAR(20)");
                        }
                    }
                }
            }
            for (String column : REQUIRED_COLUMNS.get(required)) {
                if (!columns.contains(column)) {
                    missingColumns.add(required + "." + column);
                }
            }

            List<String> relations = new ArrayList<>();
            try (ResultSet result = metadata.getImportedKeys(
                    connection.getCatalog(), null, required)) {
                while (result.next()) {
                    if (!required.equalsIgnoreCase(result.getString("FKTABLE_NAME"))) {
                        continue;
                    }
                    relations.add(result.getString("FKCOLUMN_NAME").toLowerCase(
                            java.util.Locale.ROOT)
                        + "=" + result.getString("PKTABLE_NAME").toLowerCase(
                            java.util.Locale.ROOT)
                        + "." + result.getString("PKCOLUMN_NAME").toLowerCase(
                            java.util.Locale.ROOT));
                }
            }
            for (String relation : REQUIRED_RELATIONS.get(required)) {
                if (!relations.contains(relation)) {
                    missingRelations.add(required + "." + relation);
                }
            }
            if ("pengajuan_pengembalian".equals(required)) {
                boolean uniquePendingIndex = false;
                Map<String, int[]> uniqueIndexes = new HashMap<>();
                try (ResultSet indexes = metadata.getIndexInfo(
                        connection.getCatalog(), null, required, true, false)) {
                    while (indexes.next()) {
                        String indexName = indexes.getString("INDEX_NAME");
                        if (!required.equalsIgnoreCase(indexes.getString("TABLE_NAME"))
                                || indexes.getBoolean("NON_UNIQUE")
                                || indexName == null) continue;
                        int[] index = uniqueIndexes.get(indexName);
                        if (index == null) {
                            index = new int[2];
                            uniqueIndexes.put(indexName, index);
                        }
                        index[0]++;
                        if ("pending_peminjaman_id".equalsIgnoreCase(
                                indexes.getString("COLUMN_NAME"))) {
                            index[1] = 1;
                        }
                    }
                }
                for (int[] index : uniqueIndexes.values()) {
                    if (index[0] == 1 && index[1] == 1) {
                        uniquePendingIndex = true;
                        break;
                    }
                }
                if (!uniquePendingIndex) {
                    missingIndexes.add(required + ".pending_peminjaman_id UNIQUE");
                }
            }
        }
        List<String> nonTransactional = new ArrayList<>();
        String engineSql = "SELECT ENGINE FROM information_schema.TABLES "
            + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=?";
        try (java.sql.PreparedStatement statement =
                connection.prepareStatement(engineSql)) {
            for (String table : REQUIRED_TABLES) {
                if (missing.contains(table)) continue;
                statement.setString(1, table);
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next() || !"INNODB".equalsIgnoreCase(result.getString(1))) {
                        nonTransactional.add(table);
                    }
                }
            }
        }
        if (!missing.isEmpty() || !missingColumns.isEmpty()
                || !missingRelations.isEmpty() || !invalidColumnTypes.isEmpty()
                || !missingIndexes.isEmpty() || !nonTransactional.isEmpty()) {
            List<String> details = new ArrayList<>();
            if (!missing.isEmpty()) details.add("tabel: " + String.join(", ", missing));
            if (!missingColumns.isEmpty()) {
                details.add("kolom: " + String.join(", ", missingColumns));
            }
            if (!missingRelations.isEmpty()) {
                details.add("foreign key: " + String.join(", ", missingRelations));
            }
            if (!invalidColumnTypes.isEmpty()) {
                details.add("tipe kolom: " + String.join(", ", invalidColumnTypes));
            }
            if (!missingIndexes.isEmpty()) {
                details.add("indeks: " + String.join(", ", missingIndexes));
            }
            if (!nonTransactional.isEmpty()) {
                details.add("engine harus InnoDB: " + String.join(", ", nonTransactional));
            }
            throw new SQLException(
                "Skema database belum sesuai (" + String.join("; ", details)
                    + "). Backup database, lalu jalankan SQL skema/migrasi "
                    + "MySQL yang sesuai.");
        }
    }

    private static Map<String, List<String>> requiredColumns() {
        Map<String, List<String>> columns = new LinkedHashMap<>();
        columns.put("roles", Arrays.asList("kode_role", "nama_role"));
        columns.put("users", Arrays.asList("id_user", "username", "nama",
            "password_hash", "password_salt", "role", "dibuat"));
        columns.put("dosen", Arrays.asList("user_id", "nidn",
            "program_studi", "fakultas"));
        columns.put("mahasiswa", Arrays.asList("user_id", "nrp", "nim",
            "program_studi", "fakultas", "angkatan"));
        columns.put("inventaris", Arrays.asList("id_barang", "kode_barang",
            "nama_barang", "kategori", "jumlah", "kondisi", "lokasi"));
        columns.put("peminjaman", Arrays.asList("id_peminjaman", "user_id",
            "id_barang", "jumlah", "tanggal_pengajuan", "tanggal_status",
            "status", "catatan", "persetujuan_admin_id"));
        columns.put("pengembalian", Arrays.asList("id_pengembalian",
            "peminjaman_id", "admin_id", "tanggal_kembali", "kondisi", "catatan"));
        columns.put("pengajuan_pengembalian", Arrays.asList("id_pengajuan",
            "peminjaman_id", "user_id", "tanggal_pengajuan", "status",
            "admin_id", "tanggal_status", "pending_peminjaman_id"));
        columns.put("barang_masuk", Arrays.asList("id_masuk", "id_barang",
            "admin_id", "jumlah", "tanggal_masuk", "catatan"));
        columns.put("barang_keluar", Arrays.asList("id_keluar", "id_barang",
            "admin_id", "jumlah", "tanggal_keluar", "catatan"));
        columns.put("laporan_kerusakan", Arrays.asList("id_laporan", "user_id",
            "id_barang", "deskripsi", "tanggal_laporan", "status"));
        return columns;
    }

    private static Map<String, List<String>> requiredRelations() {
        Map<String, List<String>> relations = new LinkedHashMap<>();
        relations.put("roles", Arrays.asList());
        relations.put("users", Arrays.asList("role=roles.kode_role"));
        relations.put("dosen", Arrays.asList("user_id=users.id_user"));
        relations.put("mahasiswa", Arrays.asList("user_id=users.id_user"));
        relations.put("inventaris", Arrays.asList());
        relations.put("peminjaman", Arrays.asList(
            "user_id=users.id_user", "id_barang=inventaris.id_barang",
            "persetujuan_admin_id=users.id_user"));
        relations.put("pengembalian", Arrays.asList(
            "peminjaman_id=peminjaman.id_peminjaman", "admin_id=users.id_user"));
        relations.put("pengajuan_pengembalian", Arrays.asList(
            "peminjaman_id=peminjaman.id_peminjaman", "user_id=users.id_user",
            "admin_id=users.id_user"));
        relations.put("barang_masuk", Arrays.asList(
            "id_barang=inventaris.id_barang", "admin_id=users.id_user"));
        relations.put("barang_keluar", Arrays.asList(
            "id_barang=inventaris.id_barang", "admin_id=users.id_user"));
        relations.put("laporan_kerusakan", Arrays.asList(
            "user_id=users.id_user", "id_barang=inventaris.id_barang"));
        return relations;
    }

    private static String konfigurasi(
            String name, String fallback, Map<String, String> local) {
        String value = System.getenv(name);
        if (value != null
                && (!value.trim().isEmpty() || "INVENTARIS_DB_PASSWORD".equals(name))) {
            return value;
        }
        return local.containsKey(name) ? local.get(name) : fallback;
    }

    private static Map<String, String> bacaKonfigurasiLokal() throws SQLException {
        String override = System.getenv("INVENTARIS_ENV_FILE");
        String localAppData = System.getenv("LOCALAPPDATA");
        Path file;
        if (override != null && !override.trim().isEmpty()) {
            file = Paths.get(override.trim());
        } else if (localAppData != null && !localAppData.trim().isEmpty()) {
            file = Paths.get(localAppData, "Inventaris309", ".env");
            Path projectConfig = Paths.get(System.getProperty("user.dir"), ".env");
            if (!Files.exists(file) && Files.isRegularFile(projectConfig)) {
                file = projectConfig;
            }
        } else {
            file = Paths.get(System.getProperty("user.home"), ".inventaris309.env");
            Path projectConfig = Paths.get(System.getProperty("user.dir"), ".env");
            if (!Files.exists(file) && Files.isRegularFile(projectConfig)) {
                file = projectConfig;
            }
        }
        file = file.toAbsolutePath().normalize();
        if (override != null && !override.trim().isEmpty() && !Files.exists(file)) {
            throw new SQLException("File konfigurasi yang ditentukan tidak ditemukan: " + file);
        }
        if (!Files.exists(file)) return new HashMap<>();
        if (!Files.isRegularFile(file)) {
            throw new SQLException("File konfigurasi .env bukan file biasa: " + file);
        }
        Map<String, String> values = new HashMap<>();
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (i == 0 && line.startsWith("\uFEFF")) {
                    line = line.substring(1).trim();
                }
                if (line.isEmpty() || line.startsWith("#")) continue;
                int separator = line.indexOf('=');
                if (separator <= 0) {
                    throw new SQLException(
                        "Format .env tidak valid pada baris " + (i + 1) + ".");
                }
                String name = line.substring(0, separator).trim();
                if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                    throw new SQLException(
                        "Nama konfigurasi .env tidak valid pada baris " + (i + 1) + ".");
                }
                String value = line.substring(separator + 1).trim();
                if (value.length() >= 2
                        && ((value.startsWith("\"") && value.endsWith("\""))
                            || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1);
                }
                values.put(name, value);
            }
        } catch (IOException ex) {
            throw new SQLException("File konfigurasi .env tidak dapat dibaca.", ex);
        }
        return values;
    }
}
