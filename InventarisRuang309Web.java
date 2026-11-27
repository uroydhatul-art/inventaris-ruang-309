import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.mindrot.jbcrypt.BCrypt;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public final class InventarisRuang309Web {
    private static final String ADMIN = "ADMIN_TU";
    private static final String DOSEN = "DOSEN";
    private static final String MAHASISWA = "MAHASISWA";
    private static final long SESSION_TTL_MILLIS = 8L * 60 * 60 * 1000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();

    private InventarisRuang309Web() {
    }

    public static void main(String[] args) throws Exception {
        initializeDatabase();
        String configuredHost = System.getProperty("inventaris.host", "").trim();
        int port = Integer.parseInt(System.getProperty("inventaris.port",
            System.getenv().getOrDefault("PORT", "8080")));
        InetSocketAddress address = configuredHost.isEmpty()
            ? new InetSocketAddress(InetAddress.getLoopbackAddress(), port)
            : new InetSocketAddress(configuredHost, port);
        HttpServer server = HttpServer.create(address, 0);
        server.createContext("/", InventarisRuang309Web::handle);
        server.setExecutor(Executors.newFixedThreadPool(12));
        server.start();
        System.out.println("Inventaris Ruang 3.09 tersedia di http://"
            + server.getAddress().getHostString() + ":" + server.getAddress().getPort());
    }

    private static Connection openDatabase() throws SQLException {
        return DatabaseMySQL.bukaKoneksi();
    }

    private static void initializeDatabase() throws SQLException {
        try (Connection connection = openDatabase()) {
            DatabaseMySQL.verifikasiSkema(connection);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if ("GET".equals(exchange.getRequestMethod()) && !path.startsWith("/api/")) {
                serveAsset(exchange, path);
                return;
            }
            if (!path.startsWith("/api/")) throw new HttpError(404, "Rute tidak ditemukan.");
            routeApi(exchange, path);
        } catch (HttpError ex) {
            sendJson(exchange, ex.status, mapOf("error", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            sendJson(exchange, 400, mapOf("error", ex.getMessage()));
        } catch (SQLException ex) {
            if (isDuplicateUsername(ex)) {
                sendJson(exchange, 409, mapOf("error", "Username sudah digunakan."));
                return;
            }
            System.err.println("Kesalahan database: " + ex.getMessage());
            sendJson(exchange, 500, mapOf("error", "Operasi database gagal."));
        } catch (Exception ex) {
            System.err.println("Kesalahan permintaan: " + ex.getClass().getSimpleName());
            sendJson(exchange, 500, mapOf("error", "Permintaan tidak dapat diproses."));
        } finally {
            exchange.close();
        }
    }

    private static boolean isDuplicateUsername(SQLException exception) {
        for (SQLException current = exception; current != null;
             current = current.getNextException()) {
            String detail = current.getMessage();
            if (current.getErrorCode() == 1062 && detail != null
                    && (detail.contains("uq_users_username")
                        || detail.contains("users.username"))) {
                return true;
            }
        }
        return false;
    }

    private static void serveAsset(HttpExchange exchange, String requestPath) throws IOException {
        String file;
        String type;
        if ("/".equals(requestPath) || "/index.html".equals(requestPath)) {
            file = "index.html";
            type = "text/html; charset=utf-8";
        } else if ("/app.css".equals(requestPath)) {
            file = "app.css";
            type = "text/css; charset=utf-8";
        } else if ("/app.js".equals(requestPath)) {
            file = "app.js";
            type = "text/javascript; charset=utf-8";
        } else if ("/images.png".equals(requestPath)) {
            file = "images.png";
            type = "image/png";
        } else if ("/gedung%20B.jpg".equals(requestPath)
                || "/gedung B.jpg".equals(requestPath)) {
            file = "gedung B.jpg";
            type = "image/jpeg";
        } else {
            throw new HttpError(404, "Halaman tidak ditemukan.");
        }
        Path asset = Paths.get(System.getProperty("user.dir"), "web", file);
        if ("images.png".equals(file) || "gedung B.jpg".equals(file)) {
            asset = Paths.get(System.getProperty("user.dir"), file);
        }
        if (!Files.isRegularFile(asset)) throw new HttpError(404, "Aset web tidak ditemukan.");
        byte[] content = Files.readAllBytes(asset);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("X-Frame-Options", "DENY");
        exchange.getResponseHeaders().set("Referrer-Policy", "same-origin");
        exchange.getResponseHeaders().set("Content-Security-Policy",
            "default-src 'self'; img-src 'self'; style-src 'self'; "
                + "script-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.sendResponseHeaders(200, content.length);
        exchange.getResponseBody().write(content);
    }

    private static void routeApi(HttpExchange exchange, String path) throws Exception {
        String method = exchange.getRequestMethod();
        Map<String, String> form = "GET".equals(method) || "DELETE".equals(method)
            ? query(exchange) : readForm(exchange);

        if ("/api/setup".equals(path) && "GET".equals(method)) {
            requireSameOrigin(exchange);
            try (Connection c = openDatabase()) {
                sendJson(exchange, 200, mapOf("available", !adminExists(c)));
            }
            return;
        }
        if ("/api/setup".equals(path) && "POST".equals(method)) {
            setupAdmin(exchange, form);
            return;
        }
        if ("/api/login".equals(path) && "POST".equals(method)) {
            login(exchange, form);
            return;
        }

        Session session = requireSession(exchange);
        if (isMutation(method)) requireCsrf(exchange, session);
        if ("/api/me".equals(path) && "GET".equals(method)) {
            profile(exchange, session);
        } else if ("/api/me".equals(path) && "PUT".equals(method)) {
            updateOwnProfile(exchange, session, form);
        } else if ("/api/logout".equals(path) && "POST".equals(method)) {
            SESSIONS.remove(session.id);
            setCookie(exchange, "SESSION", "", true, 0);
            setCookie(exchange, "XSRF-TOKEN", "", false, 0);
            sendJson(exchange, 200, mapOf("ok", true));
        } else if ("/api/inventory".equals(path) && "GET".equals(method)) {
            inventory(exchange, form.getOrDefault("q", ""));
        } else if ("/api/inventory".equals(path) && "POST".equals(method)) {
            requireAdmin(session);
            saveInventory(exchange, form, null);
        } else if (path.matches("/api/inventory/\\d+") && "PUT".equals(method)) {
            requireAdmin(session);
            saveInventory(exchange, form, pathId(path));
        } else if (path.matches("/api/inventory/\\d+") && "DELETE".equals(method)) {
            requireAdmin(session);
            deleteInventory(exchange, pathId(path));
        } else if ("/api/loans".equals(path) && "GET".equals(method)) {
            loans(exchange, session);
        } else if ("/api/loans".equals(path) && "POST".equals(method)) {
            createLoan(exchange, session, form);
        } else if (path.matches("/api/loans/\\d+/return-request")
                && "POST".equals(method)) {
            createReturnRequest(exchange, session, pathId(path));
        } else if (path.matches("/api/loans/\\d+/return-request/(approve|reject)")
                && "POST".equals(method)) {
            requireAdmin(session);
            updateReturnRequest(exchange, session, path, form);
        } else if (path.matches("/api/loans/\\d+/(approve|reject|return)")
                && "POST".equals(method)) {
            requireAdmin(session);
            updateLoan(exchange, session, path, form);
        } else if ("/api/damage".equals(path) && "GET".equals(method)) {
            damageReports(exchange, session);
        } else if ("/api/damage".equals(path) && "POST".equals(method)) {
            createDamageReport(exchange, session, form);
        } else if (path.matches("/api/damage/\\d+") && "PUT".equals(method)) {
            requireAdmin(session);
            updateDamageReport(exchange, pathId(path), form);
        } else if ("/api/users".equals(path) && "GET".equals(method)) {
            requireAdmin(session);
            users(exchange);
        } else if ("/api/users".equals(path) && "POST".equals(method)) {
            requireAdmin(session);
            saveUser(exchange, form, null, session);
        } else if (path.matches("/api/users/\\d+") && "PUT".equals(method)) {
            requireAdmin(session);
            saveUser(exchange, form, pathId(path), session);
        } else if (path.matches("/api/users/\\d+") && "DELETE".equals(method)) {
            requireAdmin(session);
            deleteUser(exchange, pathId(path), session);
        } else if ("/api/reports".equals(path) && "GET".equals(method)) {
            requireAdmin(session);
            reports(exchange);
        } else {
            throw new HttpError(404, "Rute tidak ditemukan.");
        }
    }

    private static void setupAdmin(HttpExchange exchange, Map<String, String> form)
            throws SQLException, IOException {
        requireSameOrigin(exchange);
        String username = required(form, "username");
        String name = required(form, "name");
        String password = form.getOrDefault("password", "");
        validateAccount(username, name, password, true);
        try (Connection c = openDatabase()) {
            c.setAutoCommit(false);
            try {
                if (adminExists(c)) throw new HttpError(409, "Akun Admin TU sudah tersedia.");
                insertUser(c, username, name, password, ADMIN);
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof HttpError) throw (HttpError) ex;
                if (ex instanceof SQLException) throw (SQLException) ex;
                throw ex;
            }
        }
        loginWithCredentials(exchange, username, password);
    }

    private static boolean adminExists(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM users WHERE `role`=? LIMIT 1")) {
            ps.setString(1, ADMIN);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void login(HttpExchange exchange, Map<String, String> form)
            throws SQLException, IOException {
        requireSameOrigin(exchange);
        loginWithCredentials(exchange, form.getOrDefault("username", ""),
            form.getOrDefault("password", ""));
    }

    private static void loginWithCredentials(HttpExchange exchange, String username, String password)
            throws SQLException, IOException {
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(
                "SELECT id_user,username,nama,password_hash,password_salt,`role` "
                    + "FROM users WHERE username=?")) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || !verifyPassword(password.toCharArray(),
                        rs.getString("password_salt"), rs.getString("password_hash"))) {
                    throw new HttpError(401, "Username atau password salah.");
                }
                Session session = new Session(randomToken(), randomToken(),
                    rs.getInt("id_user"), rs.getString("username"), rs.getString("nama"),
                    rs.getString("role"));
                long now = System.currentTimeMillis();
                SESSIONS.entrySet().removeIf(entry ->
                    now - entry.getValue().lastSeen > SESSION_TTL_MILLIS);
                SESSIONS.put(session.id, session);
                setCookie(exchange, "SESSION", session.id, true, 8 * 60 * 60);
                setCookie(exchange, "XSRF-TOKEN", session.csrf, false, 8 * 60 * 60);
                sendJson(exchange, 200, publicUser(session));
            }
        }
    }

    private static void profile(HttpExchange exchange, Session session)
            throws SQLException, IOException {
        String sql = "SELECT COALESCE(d.nidn,''),"
            + "COALESCE(NULLIF(m.nim,''),m.nrp,''),"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.program_studi,'') "
            + "ELSE COALESCE(m.program_studi,'') END,"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.fakultas,'') "
            + "ELSE COALESCE(m.fakultas,'') END,COALESCE(m.angkatan,'') "
            + "FROM users u LEFT JOIN dosen d ON d.user_id=u.id_user "
            + "LEFT JOIN mahasiswa m ON m.user_id=u.id_user "
            + "WHERE u.id_user=? AND u.`role`=?";
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, session.userId);
            ps.setString(2, session.role);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new HttpError(401, "Akun tidak lagi tersedia.");
                sendJson(exchange, 200, mapOf("id", session.userId,
                    "username", session.username, "name", session.name,
                    "role", session.role, "csrfToken", session.csrf,
                    "nidn", rs.getString(1), "nim", rs.getString(2),
                    "programStudi", rs.getString(3), "fakultas", rs.getString(4),
                    "angkatan", rs.getString(5)));
            }
        }
    }

    private static void updateOwnProfile(
            HttpExchange exchange, Session session, Map<String, String> form)
            throws SQLException, IOException {
        String username = required(form, "username");
        String name = required(form, "name");
        String password = form.getOrDefault("password", "");
        validateAccount(username, name, password, false);
        String identity = DOSEN.equals(session.role)
            ? form.getOrDefault("nidn", "").trim()
            : form.getOrDefault("nim", "").trim();
        String programStudi = form.getOrDefault("programStudi", "").trim();
        String fakultas = form.getOrDefault("fakultas", "").trim();
        String angkatan = form.getOrDefault("angkatan", "").trim();
        if (!ADMIN.equals(session.role)) {
            if (identity.isEmpty() || programStudi.isEmpty() || fakultas.isEmpty()
                    || (MAHASISWA.equals(session.role) && angkatan.isEmpty())) {
                throw new HttpError(400,
                    "Identitas, program studi, fakultas, dan angkatan wajib diisi.");
            }
            validateLength(identity, DOSEN.equals(session.role) ? "NIDN" : "NIM", 40);
            validateLength(programStudi, "Program studi", 120);
            validateLength(fakultas, "Fakultas", 120);
            validateLength(angkatan, "Angkatan", 10);
        }
        try (Connection c = openDatabase()) {
            c.setAutoCommit(false);
            try {
                String sql = password.isEmpty()
                    ? "UPDATE users SET username=?,nama=? WHERE id_user=? AND `role`=?"
                    : "UPDATE users SET username=?,nama=?,password_hash=?,"
                        + "password_salt=NULL WHERE id_user=? AND `role`=?";
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    ps.setString(1, username.trim());
                    ps.setString(2, name.trim());
                    if (password.isEmpty()) {
                        ps.setInt(3, session.userId);
                        ps.setString(4, session.role);
                    } else {
                        ps.setString(3, BCrypt.hashpw(password, BCrypt.gensalt(12)));
                        ps.setInt(4, session.userId);
                        ps.setString(5, session.role);
                    }
                    if (ps.executeUpdate() != 1) {
                        throw new HttpError(409, "Profil atau role akun telah berubah.");
                    }
                }
                if (!ADMIN.equals(session.role)) {
                    saveRoleProfile(c, session.userId, session.role, identity,
                        programStudi, fakultas, angkatan);
                }
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof HttpError) throw (HttpError) ex;
                if (ex instanceof SQLException) throw (SQLException) ex;
                throw new SQLException("Profil tidak dapat diperbarui.", ex);
            }
        }
        session.username = username.trim();
        session.name = name.trim();
        profile(exchange, session);
    }

    private static void inventory(HttpExchange exchange, String filter)
            throws SQLException, IOException {
        List<Object> rows = new ArrayList<>();
        String sql = "SELECT b.id_barang,b.kode_barang,b.nama_barang,b.kategori,b.jumlah,"
            + "b.kondisi,b.lokasi,CASE WHEN b.jumlah<=COALESCE((SELECT SUM(p.jumlah) "
            + "FROM peminjaman p WHERE p.id_barang=b.id_barang AND p.status='Disetujui'),0) "
            + "THEN 0 ELSE b.jumlah-COALESCE((SELECT SUM(p.jumlah) "
            + "FROM peminjaman p WHERE p.id_barang=b.id_barang AND p.status='Disetujui'),0) END "
            + "AS tersedia FROM inventaris b WHERE (?='' OR b.nama_barang LIKE ? "
            + "OR b.kode_barang LIKE ?) ORDER BY b.id_barang";
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, filter.trim());
            ps.setString(2, "%" + filter.trim() + "%");
            ps.setString(3, "%" + filter.trim() + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(mapOf("id", rs.getInt(1), "code", rs.getString(2),
                    "name", rs.getString(3), "category", rs.getString(4),
                    "quantity", rs.getInt(5), "condition", rs.getString(6),
                    "location", rs.getString(7), "available", rs.getInt(8)));
            }
        }
        sendJson(exchange, 200, rows);
    }

    private static void saveInventory(HttpExchange exchange, Map<String, String> form, Integer id)
            throws SQLException, IOException {
        String code = required(form, "code");
        String name = required(form, "name");
        String category = form.getOrDefault("category", "").trim();
        String condition = form.getOrDefault("condition", "Baik").trim();
        String location = form.getOrDefault("location", "").trim();
        validateLength(code, "Kode barang", 80);
        validateLength(name, "Nama barang", 160);
        validateLength(category, "Kategori", 100);
        validateLength(location, "Lokasi", 120);
        int quantity = positiveOrZero(form, "quantity");
        if (!List.of("Baik", "Rusak Ringan", "Rusak Berat").contains(condition)) {
            throw new HttpError(400, "Kondisi barang tidak valid.");
        }
        try (Connection c = openDatabase()) {
            c.setAutoCommit(false);
            try {
                if (id == null) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO inventaris"
                                + "(kode_barang,nama_barang,kategori,jumlah,kondisi,lokasi) "
                                + "VALUES(?,?,?,?,?,?)")) {
                        isiParameterInventaris(ps, code, name, category, quantity,
                            condition, location);
                        ps.executeUpdate();
                    }
                } else {
                    try (PreparedStatement lock = c.prepareStatement(
                            "SELECT jumlah FROM inventaris WHERE id_barang=? FOR UPDATE")) {
                        lock.setInt(1, id);
                        try (ResultSet result = lock.executeQuery()) {
                            if (!result.next()) throw new HttpError(404, "Barang tidak ditemukan.");
                        }
                    }
                    try (PreparedStatement borrowed = c.prepareStatement(
                            "SELECT jumlah FROM peminjaman "
                                + "WHERE id_barang=? AND status='Disetujui' FOR UPDATE")) {
                        borrowed.setInt(1, id);
                        try (ResultSet result = borrowed.executeQuery()) {
                            int borrowedQuantity = 0;
                            while (result.next()) borrowedQuantity += result.getInt(1);
                            if (quantity < borrowedQuantity) {
                                throw new HttpError(409,
                                    "Jumlah tidak boleh lebih kecil dari barang yang sedang dipinjam.");
                            }
                        }
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE inventaris SET kode_barang=?,nama_barang=?,kategori=?,"
                                + "jumlah=?,kondisi=?,lokasi=? WHERE id_barang=?")) {
                        isiParameterInventaris(ps, code, name, category, quantity,
                            condition, location);
                        ps.setInt(7, id);
                        if (ps.executeUpdate() != 1) {
                            throw new HttpError(404, "Barang tidak ditemukan.");
                        }
                    }
                }
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof HttpError) throw (HttpError) ex;
                if (ex instanceof SQLException) throw (SQLException) ex;
                throw new SQLException("Penyimpanan inventaris gagal.", ex);
            }
        }
        sendJson(exchange, id == null ? 201 : 200, mapOf("ok", true));
    }

    private static void isiParameterInventaris(
            PreparedStatement statement, String code, String name,
            String category, int quantity, String condition, String location)
            throws SQLException {
        statement.setString(1, code);
        statement.setString(2, name);
        statement.setString(3, category);
        statement.setInt(4, quantity);
        statement.setString(5, condition);
        statement.setString(6, location);
    }

    private static void deleteInventory(HttpExchange exchange, int id)
            throws SQLException, IOException {
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(
                "DELETE FROM inventaris WHERE id_barang=?")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() == 0) throw new HttpError(404, "Barang tidak ditemukan.");
        } catch (SQLException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("FOREIGN KEY")) {
                throw new HttpError(409, "Barang yang sudah memiliki transaksi tidak dapat dihapus.");
            }
            throw ex;
        }
        sendJson(exchange, 200, mapOf("ok", true));
    }

    private static void loans(HttpExchange exchange, Session session)
            throws SQLException, IOException {
        List<Object> rows = new ArrayList<>();
        String sql = "SELECT p.id_peminjaman,p.user_id,u.nama,u.`role`,b.nama_barang,p.id_barang,"
            + "p.jumlah,p.tanggal_pengajuan,p.status,p.catatan,p.tanggal_status,"
            + "COALESCE((SELECT pg.status FROM pengajuan_pengembalian pg "
            + "WHERE pg.peminjaman_id=p.id_peminjaman "
            + "ORDER BY pg.id_pengajuan DESC LIMIT 1),'Belum Diajukan'),"
            + "COALESCE(ua.nama,'—'),CASE WHEN p.status='Selesai' THEN u.nama ELSE '—' END "
            + "FROM peminjaman p JOIN users u ON u.id_user=p.user_id "
            + "LEFT JOIN users ua ON ua.id_user=p.persetujuan_admin_id "
            + "LEFT JOIN inventaris b ON b.id_barang=p.id_barang "
            + (ADMIN.equals(session.role) ? "" : "WHERE p.user_id=? ")
            + "ORDER BY p.tanggal_pengajuan DESC";
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (!ADMIN.equals(session.role)) ps.setInt(1, session.userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(mapOf("id", rs.getInt(1), "userId", rs.getInt(2),
                    "applicant", rs.getString(3), "role", rs.getString(4),
                    "item", rs.getString(5), "itemId", rs.getInt(6),
                    "quantity", rs.getInt(7), "submitted", rs.getString(8),
                    "status", rs.getString(9), "notes", rs.getString(10),
                    "updated", rs.getString(11), "returnStatus", rs.getString(12),
                    "approvedBy", rs.getString(13), "returnedBy", rs.getString(14)));
            }
        }
        sendJson(exchange, 200, rows);
    }

    private static void createLoan(HttpExchange exchange, Session session, Map<String, String> form)
            throws SQLException, IOException {
        int itemId = positive(form, "itemId");
        int quantity = positive(form, "quantity");
        String notes = form.getOrDefault("notes", "").trim();
        validateLength(notes, "Keperluan", 300);
        try (Connection c = openDatabase()) {
            c.setAutoCommit(false);
            try {
                int available;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT CASE WHEN b.jumlah<=COALESCE((SELECT SUM(p.jumlah) FROM peminjaman p "
                            + "WHERE p.id_barang=b.id_barang AND p.status='Disetujui'),0) THEN 0 "
                            + "ELSE b.jumlah-COALESCE((SELECT SUM(p.jumlah) FROM peminjaman p "
                            + "WHERE p.id_barang=b.id_barang AND p.status='Disetujui'),0) END "
                            + "FROM inventaris b WHERE b.id_barang=?")) {
                    ps.setInt(1, itemId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || rs.getObject(1) == null) {
                            throw new HttpError(404, "Barang tidak ditemukan.");
                        }
                        available = rs.getInt(1);
                    }
                }
                if (quantity > available) {
                    throw new HttpError(409, "Stok tersedia hanya " + available + ".");
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO peminjaman(user_id,id_barang,jumlah,status,catatan) "
                            + "VALUES(?,?,?,'Menunggu',?)")) {
                    ps.setInt(1, session.userId);
                    ps.setInt(2, itemId);
                    ps.setInt(3, quantity);
                    ps.setString(4, notes);
                    ps.executeUpdate();
                }
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof HttpError) throw (HttpError) ex;
                if (ex instanceof SQLException) throw (SQLException) ex;
                throw ex;
            }
        }
        sendJson(exchange, 201, mapOf("ok", true));
    }

    private static void createReturnRequest(
            HttpExchange exchange, Session session, int loanId)
            throws SQLException, IOException {
        if (ADMIN.equals(session.role)) {
            throw new HttpError(403, "Hanya Dosen atau Mahasiswa yang dapat mengajukan pengembalian.");
        }
        try (Connection c = openDatabase()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement query = c.prepareStatement(
                        "SELECT 1 FROM peminjaman WHERE id_peminjaman=? "
                            + "AND user_id=? AND status='Disetujui' "
                            + "AND NOT EXISTS (SELECT 1 FROM pengajuan_pengembalian "
                            + "WHERE peminjaman_id=? AND status='Menunggu')")) {
                    query.setInt(1, loanId);
                    query.setInt(2, session.userId);
                    query.setInt(3, loanId);
                    try (ResultSet result = query.executeQuery()) {
                        if (!result.next()) {
                            throw new HttpError(409,
                                "Peminjaman tidak tersedia atau sudah memiliki "
                                    + "pengajuan pengembalian yang menunggu.");
                        }
                    }
                }
                try (PreparedStatement insert = c.prepareStatement(
                        "INSERT INTO pengajuan_pengembalian "
                            + "(peminjaman_id,user_id,status,pending_peminjaman_id) "
                            + "VALUES(?,?,'Menunggu',?)")) {
                    insert.setInt(1, loanId);
                    insert.setInt(2, session.userId);
                    insert.setInt(3, loanId);
                    insert.executeUpdate();
                }
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof HttpError) throw (HttpError) ex;
                if (ex instanceof SQLException) {
                    if (DatabaseMySQL.isDuplicateKeyViolation((SQLException) ex)) {
                        throw new HttpError(409,
                            "Pengajuan pengembalian masih menunggu persetujuan.");
                    }
                    throw (SQLException) ex;
                }
                throw new SQLException("Pengajuan pengembalian gagal.", ex);
            }
        }
        sendJson(exchange, 201, mapOf("ok", true));
    }

    private static void updateReturnRequest(
            HttpExchange exchange, Session session, String path,
            Map<String, String> form) throws SQLException, IOException {
        String action = path.substring(path.lastIndexOf('/') + 1);
        int loanId = pathId(path);
        if (!"approve".equals(action) && !"reject".equals(action)) {
            throw new HttpError(400, "Aksi pengajuan pengembalian tidak valid.");
        }
        boolean approve = "approve".equals(action);
        String status = approve ? "Selesai" : "Ditolak";
        String condition = form.getOrDefault("condition", "Baik");
        if (approve && !List.of("Baik", "Rusak Ringan", "Rusak Berat").contains(condition)) {
            throw new HttpError(400, "Kondisi pengembalian tidak valid.");
        }
        try (Connection c = openDatabase()) {
            c.setAutoCommit(false);
            try {
                int requestId;
                try (PreparedStatement query = c.prepareStatement(
                        "SELECT pg.id_pengajuan FROM pengajuan_pengembalian pg "
                            + "JOIN peminjaman p ON p.id_peminjaman=pg.peminjaman_id "
                            + "WHERE pg.peminjaman_id=? AND pg.status='Menunggu' "
                            + "AND p.status='Disetujui' FOR UPDATE")) {
                    query.setInt(1, loanId);
                    try (ResultSet result = query.executeQuery()) {
                        if (!result.next()) {
                            throw new HttpError(409,
                                "Pengajuan pengembalian tidak lagi menunggu.");
                        }
                        requestId = result.getInt(1);
                    }
                }
                if (approve) {
                    try (PreparedStatement insert = c.prepareStatement(
                            "INSERT INTO pengembalian(peminjaman_id,admin_id,kondisi) "
                                + "VALUES(?,?,?)")) {
                        insert.setInt(1, loanId);
                        insert.setInt(2, session.userId);
                        insert.setString(3, condition);
                        insert.executeUpdate();
                    }
                    try (PreparedStatement update = c.prepareStatement(
                            "UPDATE peminjaman SET status='Selesai',"
                                + "tanggal_status=CURRENT_TIMESTAMP "
                                + "WHERE id_peminjaman=? AND status='Disetujui'")) {
                        update.setInt(1, loanId);
                        if (update.executeUpdate() != 1) {
                            throw new HttpError(409, "Status peminjaman telah berubah.");
                        }
                    }
                }
                try (PreparedStatement update = c.prepareStatement(
                        "UPDATE pengajuan_pengembalian SET status=?,"
                            + "pending_peminjaman_id=NULL,admin_id=?,"
                            + "tanggal_status=CURRENT_TIMESTAMP "
                            + "WHERE id_pengajuan=? AND status='Menunggu'")) {
                    update.setString(1, status);
                    update.setInt(2, session.userId);
                    update.setInt(3, requestId);
                    if (update.executeUpdate() != 1) {
                        throw new HttpError(409, "Pengajuan pengembalian telah berubah.");
                    }
                }
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof HttpError) throw (HttpError) ex;
                if (ex instanceof SQLException) throw (SQLException) ex;
                throw new SQLException("Pengajuan pengembalian gagal diproses.", ex);
            }
        }
        sendJson(exchange, 200, mapOf("ok", true));
    }

    private static void updateLoan(HttpExchange exchange, Session session, String path,
                                   Map<String, String> form) throws SQLException, IOException {
        String action = path.substring(path.lastIndexOf('/') + 1);
        int id = pathId(path);
        if ("return".equals(action)) {
            String condition = form.getOrDefault("condition", "Baik");
            if (!List.of("Baik", "Rusak Ringan", "Rusak Berat").contains(condition)) {
                throw new HttpError(400, "Kondisi pengembalian tidak valid.");
            }
            try (Connection c = openDatabase()) {
                c.setAutoCommit(false);
                try {
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO pengembalian(peminjaman_id,admin_id,kondisi) "
                                + "SELECT id_peminjaman,?,? FROM peminjaman "
                                + "WHERE id_peminjaman=? AND status='Disetujui'")) {
                        ps.setInt(1, session.userId);
                        ps.setString(2, condition);
                        ps.setInt(3, id);
                        if (ps.executeUpdate() != 1) {
                            throw new HttpError(409, "Peminjaman bukan berstatus Disetujui.");
                        }
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE peminjaman SET status='Selesai',tanggal_status=CURRENT_TIMESTAMP "
                                + "WHERE id_peminjaman=? AND status='Disetujui'")) {
                        ps.setInt(1, id);
                        if (ps.executeUpdate() != 1) throw new HttpError(409, "Status peminjaman berubah.");
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE pengajuan_pengembalian SET status='Selesai',"
                                + "pending_peminjaman_id=NULL,admin_id=?,"
                                + "tanggal_status=CURRENT_TIMESTAMP WHERE peminjaman_id=? "
                                + "AND status='Menunggu'")) {
                        ps.setInt(1, session.userId);
                        ps.setInt(2, id);
                        ps.executeUpdate();
                    }
                    c.commit();
                } catch (Exception ex) {
                    c.rollback();
                    if (ex instanceof HttpError) throw (HttpError) ex;
                    if (ex instanceof SQLException) throw (SQLException) ex;
                    throw ex;
                }
            }
        } else {
            String status = "approve".equals(action) ? "Disetujui" : "Ditolak";
            try (Connection c = openDatabase()) {
                c.setAutoCommit(false);
                try {
                    if ("Disetujui".equals(status)) {
                        int itemId;
                        int requested;
                        try (PreparedStatement loan = c.prepareStatement(
                                "SELECT id_barang,jumlah FROM peminjaman "
                                    + "WHERE id_peminjaman=? AND status='Menunggu'")) {
                            loan.setInt(1, id);
                            try (ResultSet result = loan.executeQuery()) {
                                if (!result.next()) {
                                    throw new HttpError(409, "Pengajuan tidak lagi menunggu.");
                                }
                                itemId = result.getInt(1);
                                requested = result.getInt(2);
                            }
                        }
                        int total;
                        try (PreparedStatement item = c.prepareStatement(
                                "SELECT jumlah FROM inventaris WHERE id_barang=? FOR UPDATE")) {
                            item.setInt(1, itemId);
                            try (ResultSet result = item.executeQuery()) {
                                if (!result.next()) throw new HttpError(404, "Barang tidak ditemukan.");
                                total = result.getInt(1);
                            }
                        }
                        try (PreparedStatement loan = c.prepareStatement(
                                "SELECT id_barang,jumlah FROM peminjaman "
                                    + "WHERE id_peminjaman=? AND status='Menunggu' FOR UPDATE")) {
                            loan.setInt(1, id);
                            try (ResultSet result = loan.executeQuery()) {
                                if (!result.next() || result.getInt(1) != itemId
                                        || result.getInt(2) != requested) {
                                    throw new HttpError(409,
                                        "Pengajuan tidak lagi berstatus Menunggu.");
                                }
                            }
                        }
                        int borrowed = 0;
                        try (PreparedStatement sum = c.prepareStatement(
                                "SELECT jumlah FROM peminjaman "
                                    + "WHERE id_barang=? AND status='Disetujui' FOR UPDATE")) {
                            sum.setInt(1, itemId);
                            try (ResultSet result = sum.executeQuery()) {
                                while (result.next()) borrowed += result.getInt(1);
                            }
                        }
                        if (requested > total - borrowed) {
                            throw new HttpError(409,
                                "Stok tersedia hanya " + Math.max(0, total - borrowed) + ".");
                        }
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE peminjaman SET status=?,persetujuan_admin_id=?,"
                                + "tanggal_status=CURRENT_TIMESTAMP "
                                + "WHERE id_peminjaman=? AND status='Menunggu'")) {
                        ps.setString(1, status);
                        if ("Disetujui".equals(status)) ps.setInt(2, session.userId);
                        else ps.setNull(2, java.sql.Types.INTEGER);
                        ps.setInt(3, id);
                        if (ps.executeUpdate() != 1) {
                            throw new HttpError(409, "Pengajuan tidak lagi berstatus Menunggu.");
                        }
                    }
                    c.commit();
                } catch (Exception ex) {
                    c.rollback();
                    if (ex instanceof HttpError) throw (HttpError) ex;
                    if (ex instanceof SQLException) throw (SQLException) ex;
                    throw ex;
                }
            }
        }
        sendJson(exchange, 200, mapOf("ok", true));
    }

    private static void damageReports(HttpExchange exchange, Session session)
            throws SQLException, IOException {
        List<Object> rows = new ArrayList<>();
        String sql = "SELECT l.id_laporan,u.nama,b.nama_barang,l.deskripsi,"
            + "l.tanggal_laporan,l.status FROM laporan_kerusakan l "
            + "JOIN users u ON u.id_user=l.user_id "
            + "LEFT JOIN inventaris b ON b.id_barang=l.id_barang "
            + (ADMIN.equals(session.role) ? "" : "WHERE l.user_id=? ")
            + "ORDER BY l.tanggal_laporan DESC";
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (!ADMIN.equals(session.role)) ps.setInt(1, session.userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(mapOf("id", rs.getInt(1), "reporter", rs.getString(2),
                    "item", rs.getString(3), "description", rs.getString(4),
                    "date", rs.getString(5), "status", rs.getString(6)));
            }
        }
        sendJson(exchange, 200, rows);
    }

    private static void createDamageReport(HttpExchange exchange, Session session,
                                           Map<String, String> form)
            throws SQLException, IOException {
        int itemId = positive(form, "itemId");
        String description = required(form, "description");
        if (description.length() > 500) throw new HttpError(400, "Deskripsi maksimal 500 karakter.");
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO laporan_kerusakan(user_id,id_barang,deskripsi) VALUES(?,?,?)")) {
            ps.setInt(1, session.userId);
            ps.setInt(2, itemId);
            ps.setString(3, description);
            ps.executeUpdate();
        }
        sendJson(exchange, 201, mapOf("ok", true));
    }

    private static void updateDamageReport(HttpExchange exchange, int id, Map<String, String> form)
            throws SQLException, IOException {
        String status = form.getOrDefault("status", "");
        if (!List.of("Menunggu", "Ditindaklanjuti", "Selesai").contains(status)) {
            throw new HttpError(400, "Status laporan tidak valid.");
        }
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(
                "UPDATE laporan_kerusakan SET status=? WHERE id_laporan=?")) {
            ps.setString(1, status);
            ps.setInt(2, id);
            if (ps.executeUpdate() == 0) throw new HttpError(404, "Laporan tidak ditemukan.");
        }
        sendJson(exchange, 200, mapOf("ok", true));
    }

    private static void users(HttpExchange exchange) throws SQLException, IOException {
        List<Object> rows = new ArrayList<>();
        try (Connection c = openDatabase(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                 "SELECT u.id_user,u.username,u.nama,u.`role`,u.dibuat,"
                     + "COALESCE(d.nidn,''),COALESCE(NULLIF(m.nim,''),m.nrp,''),"
                     + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.program_studi,'') "
                     + "ELSE COALESCE(m.program_studi,'') END,"
                     + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.fakultas,'') "
                     + "ELSE COALESCE(m.fakultas,'') END,COALESCE(m.angkatan,'') "
                     + "FROM users u LEFT JOIN dosen d ON d.user_id=u.id_user "
                     + "LEFT JOIN mahasiswa m ON m.user_id=u.id_user ORDER BY u.id_user")) {
            while (rs.next()) rows.add(mapOf("id", rs.getInt(1), "username", rs.getString(2),
                "name", rs.getString(3), "role", rs.getString(4), "created", rs.getString(5),
                "nidn", rs.getString(6), "nim", rs.getString(7),
                "programStudi", rs.getString(8), "fakultas", rs.getString(9),
                "angkatan", rs.getString(10)));
        }
        sendJson(exchange, 200, rows);
    }

    private static void saveUser(HttpExchange exchange, Map<String, String> form, Integer id,
                                 Session session) throws SQLException, IOException {
        String username = required(form, "username");
        String name = required(form, "name");
        String password = form.getOrDefault("password", "");
        String role = form.getOrDefault("role", "").trim()
            .toUpperCase(java.util.Locale.ROOT);
        if (!List.of(ADMIN, DOSEN, MAHASISWA).contains(role)) {
            throw new HttpError(400, "Role tidak valid.");
        }
        validateAccount(username, name, password, id == null);
        String identity = DOSEN.equals(role)
            ? form.getOrDefault("nidn", "").trim()
            : form.getOrDefault("nim", "").trim();
        String programStudi = form.getOrDefault("programStudi", "").trim();
        String fakultas = form.getOrDefault("fakultas", "").trim();
        String angkatan = form.getOrDefault("angkatan", "").trim();
        if (!ADMIN.equals(role)) {
            if (identity.isEmpty() || programStudi.isEmpty() || fakultas.isEmpty()
                    || (MAHASISWA.equals(role) && angkatan.isEmpty())) {
                throw new HttpError(400,
                    "NIDN/NIM, program studi, fakultas, dan angkatan Mahasiswa wajib diisi.");
            }
            validateLength(identity, DOSEN.equals(role) ? "NIDN" : "NIM", 40);
            validateLength(programStudi, "Program studi", 120);
            validateLength(fakultas, "Fakultas", 120);
            validateLength(angkatan, "Angkatan", 10);
        }
        if (id != null && id == session.userId && !role.equals(session.role)) {
            throw new HttpError(400, "Role akun yang sedang digunakan tidak dapat diubah.");
        }
        boolean created = id == null;
        try (Connection c = openDatabase()) {
            c.setAutoCommit(false);
            try {
                if (id == null) {
                    insertUser(c, username, name, password, role);
                    try (PreparedStatement query = c.prepareStatement(
                            "SELECT id_user FROM users WHERE username=?")) {
                        query.setString(1, username.trim());
                        try (ResultSet result = query.executeQuery()) {
                            if (!result.next()) {
                                throw new SQLException("Akun yang baru dibuat tidak ditemukan.");
                            }
                            id = result.getInt(1);
                        }
                    }
                } else if (password.isEmpty()) {
                    String sql = "UPDATE users SET username=?,nama=?,`role`=? WHERE id_user=?";
                    try (PreparedStatement ps = c.prepareStatement(sql)) {
                        ps.setString(1, username);
                        ps.setString(2, name);
                        ps.setString(3, role);
                        ps.setInt(4, id);
                        if (ps.executeUpdate() != 1) {
                            throw new HttpError(404, "Pengguna tidak ditemukan.");
                        }
                    }
                } else {
                    String sql = "UPDATE users SET username=?,nama=?,`role`=?,"
                        + "password_hash=?,password_salt=NULL WHERE id_user=?";
                    try (PreparedStatement ps = c.prepareStatement(sql)) {
                        ps.setString(1, username);
                        ps.setString(2, name);
                        ps.setString(3, role);
                        ps.setString(4, BCrypt.hashpw(password, BCrypt.gensalt(12)));
                        ps.setInt(5, id);
                        if (ps.executeUpdate() != 1) {
                            throw new HttpError(404, "Pengguna tidak ditemukan.");
                        }
                    }
                }
                saveRoleProfile(c, id, role, identity, programStudi, fakultas, angkatan);
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof HttpError) throw (HttpError) ex;
                if (ex instanceof SQLException) throw (SQLException) ex;
                throw new SQLException("Penyimpanan akun gagal.", ex);
            }
        }
        if (!created) {
            if (id == session.userId) {
                session.username = username.trim();
                session.name = name.trim();
            } else {
                int changedUserId = id;
                SESSIONS.entrySet().removeIf(
                    entry -> entry.getValue().userId == changedUserId);
            }
        }
        sendJson(exchange, created ? 201 : 200, mapOf("ok", true));
    }

    private static void saveRoleProfile(
            Connection c, int userId, String role, String identity,
            String programStudi, String fakultas, String angkatan)
            throws SQLException {
        if (ADMIN.equals(role)) {
            deleteRoleProfile(c, "dosen", userId);
            deleteRoleProfile(c, "mahasiswa", userId);
        } else if (DOSEN.equals(role)) {
            deleteRoleProfile(c, "mahasiswa", userId);
            String sql = profileExists(c, "dosen", userId)
                ? "UPDATE dosen SET nidn=?,program_studi=?,fakultas=? WHERE user_id=?"
                : "INSERT INTO dosen(nidn,program_studi,fakultas,user_id) VALUES(?,?,?,?)";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, identity);
                ps.setString(2, programStudi);
                ps.setString(3, fakultas);
                ps.setInt(4, userId);
                ps.executeUpdate();
            }
        } else if (MAHASISWA.equals(role)) {
            deleteRoleProfile(c, "dosen", userId);
            String sql = profileExists(c, "mahasiswa", userId)
                ? "UPDATE mahasiswa SET nrp=?,nim=?,program_studi=?,fakultas=?,"
                    + "angkatan=? WHERE user_id=?"
                : "INSERT INTO mahasiswa(nrp,nim,program_studi,fakultas,angkatan,user_id) "
                    + "VALUES(?,?,?,?,?,?)";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, identity);
                ps.setString(2, identity);
                ps.setString(3, programStudi);
                ps.setString(4, fakultas);
                ps.setString(5, angkatan);
                ps.setInt(6, userId);
                ps.executeUpdate();
            }
        } else {
            throw new SQLException("Role profil tidak valid.");
        }
    }

    private static boolean profileExists(Connection c, String table, int userId)
            throws SQLException {
        if (!"dosen".equals(table) && !"mahasiswa".equals(table)) {
            throw new SQLException("Jenis profil tidak valid.");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM " + table + " WHERE user_id=?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void deleteRoleProfile(Connection c, String table, int userId)
            throws SQLException {
        if (!"dosen".equals(table) && !"mahasiswa".equals(table)) {
            throw new SQLException("Jenis profil tidak valid.");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "DELETE FROM " + table + " WHERE user_id=?")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    private static void insertUser(Connection c, String username, String name, String password,
                                   String role) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO users(username,nama,password_hash,password_salt,`role`) "
                    + "VALUES(?,?,?,NULL,?)")) {
            ps.setString(1, username.trim());
            ps.setString(2, name.trim());
            ps.setString(3, BCrypt.hashpw(password, BCrypt.gensalt(12)));
            ps.setString(4, role);
            ps.executeUpdate();
        }
    }

    private static void deleteUser(HttpExchange exchange, int id, Session session)
            throws SQLException, IOException {
        if (id == session.userId) throw new HttpError(400, "Akun yang sedang digunakan tidak dapat dihapus.");
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(
                "DELETE FROM users WHERE id_user=?")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() == 0) throw new HttpError(404, "Pengguna tidak ditemukan.");
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1451 || ex.getErrorCode() == 1452) {
                throw new HttpError(409, "Pengguna dengan riwayat transaksi tidak dapat dihapus.");
            }
            throw ex;
        }
        SESSIONS.entrySet().removeIf(entry -> entry.getValue().userId == id);
        sendJson(exchange, 200, mapOf("ok", true));
    }

    private static void reports(HttpExchange exchange) throws SQLException, IOException {
        List<Object> stock = new ArrayList<>();
        Map<String, Object> summary = new HashMap<>();
        try (Connection c = openDatabase(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                 "SELECT kategori,COUNT(*),COALESCE(SUM(jumlah),0) "
                     + "FROM inventaris GROUP BY kategori ORDER BY kategori")) {
            while (rs.next()) stock.add(mapOf("category", rs.getString(1),
                "types", rs.getInt(2), "quantity", rs.getInt(3)));
        }
        try (Connection c = openDatabase(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                 "SELECT status,COUNT(*) FROM peminjaman GROUP BY status")) {
            while (rs.next()) summary.put(rs.getString(1), rs.getInt(2));
        }
        sendJson(exchange, 200, mapOf("inventory", stock, "loans", summary));
    }

    private static Session requireSession(HttpExchange exchange) throws SQLException {
        String id = cookie(exchange.getRequestHeaders(), "SESSION");
        Session session = id == null ? null : SESSIONS.get(id);
        if (session == null || System.currentTimeMillis() - session.lastSeen > SESSION_TTL_MILLIS) {
            if (id != null) SESSIONS.remove(id);
            throw new HttpError(401, "Sesi berakhir. Silakan login kembali.");
        }
        try (Connection c = openDatabase(); PreparedStatement ps = c.prepareStatement(
                "SELECT username,nama,`role` FROM users WHERE id_user=?")) {
            ps.setInt(1, session.userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    SESSIONS.remove(id);
                    throw new HttpError(401, "Akun tidak lagi tersedia. Silakan login kembali.");
                }
                session.username = rs.getString(1);
                session.name = rs.getString(2);
                session.role = rs.getString(3);
            }
        }
        session.lastSeen = System.currentTimeMillis();
        return session;
    }

    private static void requireAdmin(Session session) {
        if (!ADMIN.equals(session.role)) throw new HttpError(403, "Fitur ini khusus Admin TU.");
    }

    private static void requireCsrf(HttpExchange exchange, Session session) {
        String token = exchange.getRequestHeaders().getFirst("X-CSRF-TOKEN");
        if (token == null || !token.equals(session.csrf)
                || !token.equals(cookie(exchange.getRequestHeaders(), "XSRF-TOKEN"))) {
            throw new HttpError(403, "Token keamanan tidak valid. Muat ulang halaman.");
        }
    }

    private static boolean verifyPassword(char[] password, String salt, String hash) {
        try {
            if (hash == null) return false;
            if (hash.startsWith("$2")) return BCrypt.checkpw(new String(password), hash);
            if (salt == null) return false;
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(
                password, fromHex(salt), 120000, 256);
            try {
                byte[] actual = javax.crypto.SecretKeyFactory
                    .getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
                byte[] expected = fromHex(hash);
                return java.security.MessageDigest.isEqual(actual, expected);
            } finally {
                spec.clearPassword();
            }
        } catch (Exception ex) {
            return false;
        } finally {
            java.util.Arrays.fill(password, '\0');
        }
    }

    private static void requireSameOrigin(HttpExchange exchange) {
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin != null) {
            URI originUri;
            try {
                originUri = URI.create(origin);
            } catch (IllegalArgumentException ex) {
                throw new HttpError(403, "Permintaan lintas situs ditolak.");
            }
            String expectedHost = exchange.getRequestHeaders().getFirst("Host");
            if (expectedHost == null
                    || !expectedHost.equalsIgnoreCase(originUri.getRawAuthority())
                    || !("http".equalsIgnoreCase(originUri.getScheme())
                        || "https".equalsIgnoreCase(originUri.getScheme()))) {
                throw new HttpError(403, "Permintaan lintas situs ditolak.");
            }
        }
    }

    private static byte[] fromHex(String value) {
        if (value == null || value.length() % 2 != 0) throw new IllegalArgumentException();
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }

    private static void validateAccount(String username, String name, String password,
                                        boolean requiredPassword) {
        if (username.trim().isEmpty() || username.length() > 80 || name.trim().isEmpty()
                || name.length() > 160) throw new HttpError(400, "Username dan nama wajib diisi.");
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new HttpError(400, "Password maksimal 72 byte UTF-8.");
        }
        if (requiredPassword && password.length() < 10) {
            throw new HttpError(400, "Password harus minimal 10 karakter.");
        }
        if (!password.isEmpty() && password.length() < 10) {
            throw new HttpError(400, "Password baru harus minimal 10 karakter.");
        }
    }

    private static int positive(Map<String, String> form, String key) {
        int value = positiveOrZero(form, key);
        if (value == 0) throw new HttpError(400, key + " harus lebih dari nol.");
        return value;
    }

    private static int positiveOrZero(Map<String, String> form, String key) {
        try {
            int value = Integer.parseInt(form.getOrDefault(key, ""));
            if (value < 0) throw new HttpError(400, key + " tidak boleh negatif.");
            return value;
        } catch (NumberFormatException ex) {
            throw new HttpError(400, key + " harus berupa angka.");
        }
    }

    private static String required(Map<String, String> form, String key) {
        String value = form.getOrDefault(key, "").trim();
        if (value.isEmpty()) throw new HttpError(400, key + " wajib diisi.");
        return value;
    }

    private static void validateLength(String value, String label, int maxLength) {
        if (value.length() > maxLength) {
            throw new HttpError(400, label + " maksimal " + maxLength + " karakter.");
        }
    }

    private static int pathId(String path) {
        String[] parts = path.split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            try {
                return Integer.parseInt(parts[i]);
            } catch (NumberFormatException ignored) {
                // Continue to the preceding path segment.
            }
        }
        throw new HttpError(400, "ID tidak valid.");
    }

    private static boolean isMutation(String method) {
        return "POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method);
    }

    private static Map<String, String> readForm(HttpExchange exchange) throws IOException {
        int maxBody = 1024 * 1024;
        byte[] body = exchange.getRequestBody().readNBytes(maxBody + 1);
        if (body.length > maxBody) throw new HttpError(413, "Data permintaan terlalu besar.");
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.startsWith("application/x-www-form-urlencoded")) {
            throw new HttpError(415, "Gunakan format form yang didukung.");
        }
        return parseParameters(new String(body, StandardCharsets.UTF_8));
    }

    private static Map<String, String> query(HttpExchange exchange) {
        String raw = exchange.getRequestURI().getRawQuery();
        return raw == null ? Collections.emptyMap() : parseParameters(raw);
    }

    private static Map<String, String> parseParameters(String raw) {
        Map<String, String> values = new HashMap<>();
        if (raw.isEmpty()) return values;
        for (String pair : raw.split("&")) {
            String[] parts = pair.split("=", 2);
            values.put(decode(parts[0]), parts.length == 1 ? "" : decode(parts[1]));
        }
        return values;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String cookie(Headers headers, String name) {
        String cookies = headers.getFirst("Cookie");
        if (cookies == null) return null;
        for (String entry : cookies.split(";")) {
            String[] parts = entry.trim().split("=", 2);
            if (parts.length == 2 && name.equals(parts[0])) return parts[1];
        }
        return null;
    }

    private static void setCookie(HttpExchange exchange, String name, String value,
                                  boolean httpOnly, int maxAge) {
        String cookie = name + "=" + value + "; Path=/; SameSite=Strict; Max-Age=" + maxAge;
        if (httpOnly) cookie += "; HttpOnly";
        exchange.getResponseHeaders().add("Set-Cookie", cookie);
    }

    private static void sendJson(HttpExchange exchange, int status, Object value)
            throws IOException {
        byte[] body = json(value).getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        headers.set("Cache-Control", "no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "same-origin");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private static String json(Object value) {
        if (value == null) return "null";
        if (value instanceof String) {
            String text = (String) value;
            StringBuilder escaped = new StringBuilder(text.length() + 2).append('"');
            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                switch (character) {
                    case '"': escaped.append("\\\""); break;
                    case '\\': escaped.append("\\\\"); break;
                    case '\b': escaped.append("\\b"); break;
                    case '\f': escaped.append("\\f"); break;
                    case '\n': escaped.append("\\n"); break;
                    case '\r': escaped.append("\\r"); break;
                    case '\t': escaped.append("\\t"); break;
                    default:
                        if (character < 0x20) {
                            escaped.append(String.format("\\u%04x", (int) character));
                        } else {
                            escaped.append(character);
                        }
                }
            }
            return escaped.append('"').toString();
        }
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Map<?, ?>) {
            List<String> entries = new ArrayList<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                entries.add(json(String.valueOf(entry.getKey())) + ":" + json(entry.getValue()));
            }
            return "{" + String.join(",", entries) + "}";
        }
        if (value instanceof Iterable<?>) {
            List<String> items = new ArrayList<>();
            for (Object item : (Iterable<?>) value) items.add(json(item));
            return "[" + String.join(",", items) + "]";
        }
        return json(value.toString());
    }

    private static Map<String, Object> mapOf(Object... pairs) {
        Map<String, Object> result = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) result.put(String.valueOf(pairs[i]), pairs[i + 1]);
        return result;
    }

    private static Map<String, Object> publicUser(Session session) {
        return mapOf("id", session.userId, "username", session.username,
            "name", session.name, "role", session.role, "csrfToken", session.csrf);
    }

    private static String randomToken() {
        byte[] token = new byte[32];
        RANDOM.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    private static final class Session {
        final String id;
        final String csrf;
        final int userId;
        volatile String username;
        volatile String name;
        volatile String role;
        volatile long lastSeen = System.currentTimeMillis();

        Session(String id, String csrf, int userId, String username, String name, String role) {
            this.id = id;
            this.csrf = csrf;
            this.userId = userId;
            this.username = username;
            this.name = name;
            this.role = role;
        }
    }

    private static final class HttpError extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final int status;

        HttpError(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}
