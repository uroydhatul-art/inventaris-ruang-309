import org.mindrot.jbcrypt.BCrypt;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.print.PrinterException;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.security.MessageDigest;
import java.sql.*;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class InventarisRuang309 extends JFrame {

    private static final Color BIRU_TUA = new Color(20, 45, 80);
    private static final Color BIRU_AKSI = new Color(32, 73, 125);
    private static final String ADMIN = "ADMIN_TU";
    private static final String DOSEN = "DOSEN";
    private static final String MAHASISWA = "MAHASISWA";
    private static final int ITERASI_HASH = 120000;

    private Connection conn;
    private String tabelInventaris = "inventaris";
    private User pengguna;
    private JLabel statusKoneksi;
    private JLabel labelSapaanWaktu, labelSapaanIdentitas;
    private Timer timerSapaan;
    private String kesalahanDatabaseAwal;
    private boolean adminSudahAda;

    private JTable tabelBarang;
    private DefaultTableModel modelBarang;
    private JTextField txtKode, txtNama, txtKategori, txtJumlah, txtLokasi, txtCari;
    private JComboBox<String> cmbKondisi;

    private JTable tabelAkun;
    private DefaultTableModel modelAkun;
    private JTextField txtUsername, txtNamaAkun, txtIdentitasAkun;
    private JTextField txtProgramStudiAkun, txtFakultasAkun, txtAngkatanAkun;
    private JPasswordField txtPasswordAkun;
    private JComboBox<String> cmbRoleAkun;
    private DefaultTableModel modelDataDosen, modelDataMahasiswa;

    private JTextField txtProfilUsername, txtProfilNama, txtProfilIdentitas;
    private JTextField txtProfilProgramStudi, txtProfilFakultas, txtProfilAngkatan;
    private JPasswordField txtProfilPassword;
    private JLabel labelIdentitasProfil, labelPenggunaAktif;

    private JTable tabelPengembalian;
    private DefaultTableModel modelPengembalian;

    private JComboBox<ItemOption> cmbBarangMasuk, cmbBarangKeluar;
    private JSpinner spJumlahMasuk, spJumlahKeluar;
    private JTextField txtCatatanMasuk, txtCatatanKeluar;
    private JTable tabelMutasi;
    private DefaultTableModel modelMutasi;
    private DefaultTableModel modelMutasiMasuk, modelMutasiKeluar;

    private JTable tabelPeminjaman;
    private DefaultTableModel modelPeminjaman;
    private JComboBox<ItemOption> cmbBarangPinjam;
    private JSpinner spJumlahPinjam;
    private JTextField txtCatatanPinjam;

    private JTable tabelKerusakan;
    private DefaultTableModel modelKerusakan;
    private JComboBox<ItemOption> cmbBarangRusak;
    private JTextField txtDeskripsiRusak;
    private JComboBox<String> cmbStatusKerusakan;

    private DefaultTableModel modelLaporan;

    public InventarisRuang309() {
        setTitle("Sistem Informasi Inventaris Ruang 3.09");
        setSize(1120, 750);
        setMinimumSize(new Dimension(900, 620));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        try (Connection koneksi = bukaKoneksi()) {
            DatabaseMySQL.verifikasiSkema(koneksi);
            kesalahanDatabaseAwal = null;
            adminSudahAda = adminTersedia(koneksi);
        } catch (SQLException ex) {
            kesalahanDatabaseAwal = pesanKesalahan(ex);
        }

        tampilkanLogin();
    }

    private static String klausaKunciBaris(Connection koneksi) throws SQLException {
        return koneksi.getMetaData().getDatabaseProductName()
                .toLowerCase(java.util.Locale.ROOT).contains("mysql")
            ? " FOR UPDATE" : "";
    }

    private static int jumlahStokDipinjam(Connection koneksi, long barangId)
            throws SQLException {
        int jumlah = 0;
        try (PreparedStatement ps = koneksi.prepareStatement(
                "SELECT jumlah FROM peminjaman "
                    + "WHERE id_barang=? AND status='Disetujui'"
                    + klausaKunciBaris(koneksi))) {
            ps.setLong(1, barangId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) jumlah += rs.getInt(1);
            }
        }
        return jumlah;
    }

    private static Connection bukaKoneksi() throws SQLException {
        return DatabaseMySQL.bukaKoneksi();
    }

    private static boolean adminTersedia(Connection koneksi) throws SQLException {
        try (PreparedStatement ps = koneksi.prepareStatement(
                "SELECT 1 FROM users WHERE `role`=? LIMIT 1")) {
            ps.setString(1, ADMIN);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void tampilkanLogin() {
        pengguna = null;
        BackgroundPanel latar = new BackgroundPanel();
        latar.setLayout(new GridBagLayout());

        JPanel kartu = new TranslucentPanel(new BorderLayout(12, 14), 180, 20);
        kartu.setBorder(BorderFactory.createEmptyBorder(24, 36, 22, 36));

        JPanel identitas = new JPanel(new BorderLayout(12, 0));
        identitas.setOpaque(false);
        ImageIcon logo = new ImageIcon("images.png");
        if (logo.getIconWidth() > 0) {
            identitas.add(new JLabel(new ImageIcon(logo.getImage()
                .getScaledInstance(52, 52, Image.SCALE_SMOOTH))), BorderLayout.WEST);
        }
        JPanel judulPanel = new JPanel(new GridLayout(2, 1));
        judulPanel.setOpaque(false);
        JLabel judul = new JLabel("INVENTARIS RUANG 3.09");
        judul.setFont(new Font("Segoe UI", Font.BOLD, 18));
        judul.setForeground(BIRU_TUA);
        JLabel kampus = new JLabel("Universitas Hasyim Asy'ari");
        kampus.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        kampus.setForeground(BIRU_TUA);
        judulPanel.add(judul);
        judulPanel.add(kampus);
        identitas.add(judulPanel, BorderLayout.CENTER);
        kartu.add(identitas, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridLayout(5, 1, 0, 7));
        form.setOpaque(false);
        JTextField username = new JTextField();
        JPasswordField password = new JPasswordField();
        tambahInput(form, "Username", username);
        tambahInput(form, "Password", password);
        JLabel pesan = new JLabel(kesalahanDatabaseAwal == null
            ? "Masuk dengan akun terdaftar."
            : "Database gagal diinisialisasi: " + kesalahanDatabaseAwal);
        pesan.setForeground(BIRU_TUA);
        form.add(pesan);

        JPanel aksi = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        aksi.setOpaque(false);
        JButton masuk = new RoundedButton("Login", ActionIcon.Type.LOGIN,
            new Color(20, 45, 80), new Color(38, 72, 119));
        JButton keluar = new RoundedButton("Keluar", ActionIcon.Type.LOGOUT,
            new Color(97, 114, 137), new Color(119, 137, 160));
        JButton buatAdmin = new RoundedButton("Setup Admin", ActionIcon.Type.SHIELD,
            new Color(154, 111, 25), new Color(181, 135, 36));
        masuk.setPreferredSize(new Dimension(125, 40));
        keluar.setPreferredSize(new Dimension(125, 40));
        buatAdmin.setPreferredSize(new Dimension(125, 40));
        buatAdmin.setVisible(!adminSudahAda);
        aksi.add(masuk);
        aksi.add(keluar);
        aksi.add(buatAdmin);

        JPanel bawah = new JPanel(new BorderLayout(0, 8));
        bawah.setOpaque(false);
        JLabel bantuan = new JLabel(adminSudahAda
            ? "Akun Admin TU sudah tersedia."
            : "Setup Admin hanya aktif jika belum ada akun.", JLabel.CENTER);
        bantuan.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        bantuan.setForeground(BIRU_TUA);
        bawah.add(aksi, BorderLayout.CENTER);
        bawah.add(bantuan, BorderLayout.SOUTH);
        kartu.add(form, BorderLayout.CENTER);
        kartu.add(bawah, BorderLayout.SOUTH);
        Dimension ukuranKartu = kartu.getPreferredSize();
        kartu.setPreferredSize(new Dimension(500, ukuranKartu.height));
        latar.add(kartu);
        setContentPane(latar);
        getRootPane().setDefaultButton(masuk);

        masuk.addActionListener(e -> prosesLogin(username, password, masuk, buatAdmin, pesan));
        password.addActionListener(e -> masuk.doClick());
        keluar.addActionListener(e -> dispose());
        buatAdmin.addActionListener(e -> setupAdmin(buatAdmin, pesan));
        revalidate();
        repaint();
    }

    private void prosesLogin(JTextField username, JPasswordField password,
                             JButton tombolLogin, JButton tombolSetup, JLabel pesan) {
        String nama = username.getText().trim();
        char[] kataSandi = password.getPassword();
        if (nama.isEmpty() || kataSandi.length == 0) {
            pesan.setText("Username dan password wajib diisi.");
            return;
        }
        tombolLogin.setEnabled(false);
        tombolSetup.setEnabled(false);
        pesan.setText("Memeriksa akun...");
        SwingWorker<AuthResult, Void> worker = new SwingWorker<AuthResult, Void>() {
            @Override
            protected AuthResult doInBackground() throws Exception {
                Connection koneksi = bukaKoneksi();
                try {
                    String sql = "SELECT id_user, username, nama, password_hash, "
                        + "password_salt, `role` FROM users WHERE username=?";
                    try (PreparedStatement ps = koneksi.prepareStatement(sql)) {
                        ps.setString(1, nama);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                return new AuthResult(
                                    koneksi, null, "Username atau password salah.");
                            }
                            boolean benar = verifikasiPassword(
                                kataSandi, rs.getString("password_salt"),
                                rs.getString("password_hash")
                            );
                            if (!benar) {
                                return new AuthResult(
                                    koneksi, null, "Username atau password salah.");
                            }
                            String role = normalizeRole(rs.getString("role"));
                            if (!ADMIN.equals(role) && !DOSEN.equals(role)
                                    && !MAHASISWA.equals(role)) {
                                return new AuthResult(
                                    koneksi, null, "Role akun tidak dikenali.");
                            }
                            User user = new User(rs.getLong("id_user"),
                                rs.getString("username"), rs.getString("nama"),
                                role);
                            return new AuthResult(koneksi, user, null);
                        }
                    }
                } catch (Exception ex) {
                    koneksi.close();
                    throw ex;
                }
            }

            @Override
            protected void done() {
                tombolLogin.setEnabled(true);
                tombolSetup.setEnabled(true);
                java.util.Arrays.fill(kataSandi, '\0');
                try {
                    AuthResult result = get();
                    if (result.user == null) {
                        if (result.connection != null) {
                            result.connection.close();
                        }
                        pesan.setText(result.message);
                        return;
                    }
                    conn = result.connection;
                    pengguna = result.user;
                    if (isAdmin()) adminSudahAda = true;
                    kesalahanDatabaseAwal = null;
                    pilihTabelInventaris();
                    tampilkanDashboard();
                } catch (Exception ex) {
                    if (conn != null) {
                        try {
                            conn.close();
                        } catch (SQLException closeError) {
                            ex.addSuppressed(closeError);
                        }
                    }
                    conn = null;
                    pengguna = null;
                    pesan.setText("Login gagal: " + pesanKesalahan(ex));
                }
            }
        };
        worker.execute();
    }

    private void setupAdmin(JButton tombolSetup, JLabel pesan) {
        if (adminSudahAda) {
            pesan.setText("Akun Admin TU sudah tersedia.");
            return;
        }
        JDialog dialog = new JDialog(this, "Setup Admin TU", true);
        GlassPanel kartu = new GlassPanel(new BorderLayout(0, 18), 22);
        kartu.setBorder(BorderFactory.createEmptyBorder(26, 32, 24, 32));

        JLabel judul = new JLabel("Setup Admin TU");
        judul.setFont(new Font("Segoe UI", Font.BOLD, 20));
        judul.setForeground(BIRU_TUA);
        JLabel petunjuk = new JLabel("Buat akun administrator pertama.");
        petunjuk.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        petunjuk.setForeground(new Color(95, 110, 128));
        JPanel heading = new JPanel(new GridLayout(2, 1, 0, 4));
        heading.setOpaque(false);
        heading.add(judul);
        heading.add(petunjuk);

        RoundedTextField username = new RoundedTextField("Masukkan username admin");
        username.setLeadingIcon(new ActionIcon(ActionIcon.Type.USER, new Color(111, 137, 168)));
        RoundedPasswordField password = new RoundedPasswordField();
        RoundedPasswordField konfirmasi = new RoundedPasswordField();
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(7, 0, 7, 14);
        tambahLabelSetup(form, "Username Admin TU", gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(7, 0, 7, 0);
        form.add(username, gbc);
        gbc.gridx = 0;
        gbc.gridy++;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(7, 0, 7, 14);
        tambahLabelSetup(form, "Password (min. 10 karakter)", gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(7, 0, 7, 0);
        form.add(password, gbc);
        gbc.gridx = 0;
        gbc.gridy++;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(7, 0, 7, 14);
        tambahLabelSetup(form, "Konfirmasi Password", gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(7, 0, 7, 0);
        form.add(konfirmasi, gbc);

        JTextArea status = new JTextArea(2, 60);
        status.setEditable(false);
        status.setFocusable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        status.setOpaque(false);
        status.setBorder(null);
        status.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        status.setForeground(new Color(183, 57, 57));

        JButton simpan = new RoundedButton("Simpan", ActionIcon.Type.SHIELD,
            new Color(20, 45, 80), new Color(38, 72, 119));
        JButton batal = new RoundedButton("Batal", null,
            new Color(97, 114, 137), new Color(119, 137, 160));
        simpan.setPreferredSize(new Dimension(112, 38));
        batal.setPreferredSize(new Dimension(100, 38));
        JPanel aksi = new JPanel(new FlowLayout(FlowLayout.RIGHT, 9, 0));
        aksi.setOpaque(false);
        aksi.add(batal);
        aksi.add(simpan);
        JPanel footer = new JPanel(new BorderLayout(0, 10));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.NORTH);
        footer.add(aksi, BorderLayout.SOUTH);

        kartu.add(heading, BorderLayout.NORTH);
        kartu.add(form, BorderLayout.CENTER);
        kartu.add(footer, BorderLayout.SOUTH);
        GlassBackdropPanel latarKaca = new GlassBackdropPanel();
        latarKaca.setLayout(new BorderLayout());
        latarKaca.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        latarKaca.add(kartu, BorderLayout.CENTER);
        dialog.setContentPane(latarKaca);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.getRootPane().setDefaultButton(simpan);
        dialog.pack();
        Dimension ukuranMinimum = new Dimension(
            Math.max(540, dialog.getWidth()), Math.max(430, dialog.getHeight()));
        dialog.setMinimumSize(ukuranMinimum);
        dialog.setSize(ukuranMinimum);
        dialog.setResizable(true);
        dialog.setLocationRelativeTo(this);
        dialog.validate();
        latarKaca.setBackdropImage(buatBackdropDialog(dialog, latarKaca));
        batal.addActionListener(e -> {
            password.setText("");
            konfirmasi.setText("");
            dialog.dispose();
        });
        simpan.addActionListener(e -> {
            String namaPengguna = username.getText().trim();
            char[] sandi = password.getPassword();
            char[] sandiKonfirmasi = konfirmasi.getPassword();
            if (namaPengguna.isEmpty()) {
                status.setText("Username tidak boleh kosong.");
                username.requestFocusInWindow();
                java.util.Arrays.fill(sandi, '\0');
                java.util.Arrays.fill(sandiKonfirmasi, '\0');
                return;
            }
            if (sandi.length < 10) {
                status.setText("Password harus minimal 10 karakter.");
                password.requestFocusInWindow();
                java.util.Arrays.fill(sandi, '\0');
                java.util.Arrays.fill(sandiKonfirmasi, '\0');
                return;
            }
            if (!java.util.Arrays.equals(sandi, sandiKonfirmasi)) {
                status.setText("Konfirmasi password tidak sama.");
                konfirmasi.requestFocusInWindow();
                java.util.Arrays.fill(sandi, '\0');
                java.util.Arrays.fill(sandiKonfirmasi, '\0');
                return;
            }

            simpan.setEnabled(false);
            batal.setEnabled(false);
            status.setForeground(BIRU_TUA);
            status.setText("Menyimpan akun Admin TU...");
            SwingWorker<AuthResult, Void> worker = new SwingWorker<AuthResult, Void>() {
                @Override
                protected AuthResult doInBackground() throws Exception {
                    Connection koneksi = bukaKoneksi();
                    try {
                        User admin = buatAdminPertama(koneksi, namaPengguna, sandi);
                        return new AuthResult(koneksi, admin, null);
                    } catch (Exception ex) {
                        try {
                            koneksi.close();
                        } catch (SQLException closeError) {
                            ex.addSuppressed(closeError);
                        }
                        throw ex;
                    }
                }

                @Override
                protected void done() {
                    java.util.Arrays.fill(sandi, '\0');
                    java.util.Arrays.fill(sandiKonfirmasi, '\0');
                    simpan.setEnabled(true);
                    batal.setEnabled(true);
                    try {
                        AuthResult result = get();
                        conn = result.connection;
                        pengguna = result.user;
                        password.setText("");
                        konfirmasi.setText("");
                        kesalahanDatabaseAwal = null;
                        adminSudahAda = true;
                        pesan.setText("Akun Admin TU berhasil dibuat. Silakan login.");
                        pilihTabelInventaris();
                        dialog.dispose();
                        tampilkanDashboard();
                        statusKoneksi.setText("Akun Admin TU berhasil dibuat.");
                        tampilkanPesan(InventarisRuang309.this,
                            "Akun Admin TU berhasil dibuat. Anda telah masuk ke dashboard.",
                            "Setup Berhasil", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        status.setForeground(new Color(183, 57, 57));
                        status.setText("Setup gagal: " + pesanKesalahan(ex));
                    }
                }
            };
            worker.execute();
        });
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowOpened(java.awt.event.WindowEvent e) {
                username.requestFocusInWindow();
            }
        });
        dialog.setVisible(true);
    }

    private BufferedImage buatBackdropDialog(JDialog dialog, GlassBackdropPanel target) {
        if (!(getContentPane() instanceof BackgroundPanel)) return null;
        BackgroundPanel latar = (BackgroundPanel) getContentPane();
        if (!latar.isShowing()) return null;
        Point posisiLatar = latar.getLocationOnScreen();
        Point posisiDialog = dialog.getLocation();
        Insets insets = dialog.getInsets();
        int x = posisiDialog.x + insets.left - posisiLatar.x;
        int y = posisiDialog.y + insets.top - posisiLatar.y;
        return latar.buatCropBlur(x, y, target.getWidth(), target.getHeight());
    }

    private void tambahLabelSetup(JPanel form, String teks, GridBagConstraints gbc) {
        JLabel label = new JLabel(teks);
        label.setFont(new Font("Segoe UI", Font.BOLD, 12));
        label.setForeground(BIRU_TUA);
        form.add(label, gbc);
    }

    private static User buatAdminPertama(Connection koneksi, String username, char[] password)
            throws SQLException {
        koneksi.setAutoCommit(false);
        try {
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT id_user FROM users WHERE username=?")) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) throw new SQLException("Username sudah terdaftar.");
                }
            }
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT id_user FROM users WHERE `role`=? LIMIT 1")) {
                ps.setString(1, ADMIN);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) throw new SQLException("Akun Admin TU sudah tersedia.");
                }
            }
            buatAkun(koneksi, username, username, password, ADMIN);
            User admin;
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT id_user,username,nama,`role` FROM users WHERE username=?")) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new SQLException("Akun Admin TU gagal dimuat.");
                    admin = new User(rs.getLong("id_user"), rs.getString("username"),
                        rs.getString("nama"), normalizeRole(rs.getString("role")));
                }
            }
            koneksi.commit();
            koneksi.setAutoCommit(true);
            return admin;
        } catch (SQLException ex) {
            try {
                koneksi.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            String detail = ex.getMessage() == null ? "" : ex.getMessage();
            if (ex.getErrorCode() == 1062
                    && detail.toLowerCase(java.util.Locale.ROOT)
                        .contains("uq_users_username")) {
                throw new SQLException("Username sudah terdaftar.", ex);
            }
            throw ex;
        }
    }

    private void tampilkanDashboard() {
        if (pengguna == null) {
            tampilkanLogin();
            return;
        }
        switch (pengguna.role) {
            case ADMIN:
                tampilkanDashboardAdmin();
                break;
            case DOSEN:
                tampilkanDashboardDosen();
                break;
            case MAHASISWA:
                tampilkanDashboardMahasiswa();
                break;
            default:
                logout();
                tampilkanPesan(this, "Role akun tidak dikenali.");
        }
    }

    private void tampilkanDashboardAdmin() {
        BackgroundPanel latar = new BackgroundPanel();
        latar.setLayout(new BorderLayout(0, 12));
        latar.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

        JPanel header = new TranslucentPanel(new BorderLayout(12, 0), 190, 16);
        header.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 12));
        header.setPreferredSize(new Dimension(0, 68));
        ImageIcon logo = new ImageIcon("images.png");
        if (logo.getIconWidth() > 0) {
            header.add(new JLabel(new ImageIcon(logo.getImage()
                .getScaledInstance(48, 48, Image.SCALE_SMOOTH))), BorderLayout.WEST);
        }
        JLabel judul = new JLabel("SISTEM INFORMASI INVENTARIS RUANG 3.09");
        judul.setFont(new Font("Arial", Font.BOLD, 20));
        judul.setForeground(BIRU_TUA);
        header.add(judul, BorderLayout.CENTER);
        JPanel penggunaPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        penggunaPanel.setOpaque(false);
        labelPenggunaAktif = new JLabel(
            pengguna.nama + " (" + labelRole(pengguna.role) + ")");
        labelPenggunaAktif.setForeground(BIRU_TUA);
        labelPenggunaAktif.setFont(new Font("Arial", Font.BOLD, 12));
        JButton logout = new RoundedButton("Keluar", ActionIcon.Type.LOGOUT,
            new Color(97, 114, 137), new Color(119, 137, 160));
        penggunaPanel.add(labelPenggunaAktif);
        penggunaPanel.add(logout);
        header.add(penggunaPanel, BorderLayout.EAST);
        latar.add(header, BorderLayout.NORTH);

        CardLayout kartuLayout = new CardLayout();
        JPanel kontenKartu = new JPanel(kartuLayout);
        kontenKartu.setOpaque(false);
        kontenKartu.add(buatPanelDashboardAdmin(), "dashboard");
        kontenKartu.add(buatPanelInventaris(), "inventaris");
        kontenKartu.add(buatPanelMutasiMasuk(), "barang-masuk");
        kontenKartu.add(buatPanelMutasiKeluar(), "barang-keluar");
        kontenKartu.add(buatPanelAkun(), "pengguna");
        kontenKartu.add(buatPanelDataRole(DOSEN), "dosen");
        kontenKartu.add(buatPanelDataRole(MAHASISWA), "mahasiswa");
        kontenKartu.add(buatPanelPeminjaman(), "peminjaman");
        kontenKartu.add(buatPanelPengembalianAdmin(), "pengembalian");
        kontenKartu.add(buatPanelKerusakan(), "kerusakan");
        kontenKartu.add(buatPanelLaporan(), "laporan");
        kontenKartu.add(buatPanelProfil(), "profil");

        JPanel areaKonten = new JPanel(new BorderLayout(0, 8));
        areaKonten.setOpaque(false);
        JLabel judulHalaman = new JLabel("Dashboard");
        judulHalaman.setFont(new Font("Segoe UI", Font.BOLD, 18));
        judulHalaman.setForeground(BIRU_TUA);
        areaKonten.add(judulHalaman, BorderLayout.NORTH);
        areaKonten.add(kontenKartu, BorderLayout.CENTER);

        JPanel navigasi = panelTransparan("MENU ADMIN TU");
        navigasi.setLayout(new BoxLayout(navigasi, BoxLayout.Y_AXIS));
        navigasi.setPreferredSize(new Dimension(230, 0));
        navigasi.setBorder(BorderFactory.createCompoundBorder(
            navigasi.getBorder(), BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        tambahTombolNavigasiAdmin(navigasi, "Dashboard",
            kartuLayout, kontenKartu, judulHalaman, "dashboard", logout);
        tambahTombolNavigasiAdmin(navigasi, "Data Inventaris",
            kartuLayout, kontenKartu, judulHalaman, "inventaris", null);
        tambahTombolNavigasiAdmin(navigasi, "Barang Masuk",
            kartuLayout, kontenKartu, judulHalaman, "barang-masuk", null);
        tambahTombolNavigasiAdmin(navigasi, "Barang Keluar",
            kartuLayout, kontenKartu, judulHalaman, "barang-keluar", null);
        tambahTombolNavigasiAdmin(navigasi, "Kelola Pengguna",
            kartuLayout, kontenKartu, judulHalaman, "pengguna", null);
        tambahTombolNavigasiAdmin(navigasi, "Data Dosen",
            kartuLayout, kontenKartu, judulHalaman, "dosen", null);
        tambahTombolNavigasiAdmin(navigasi, "Data Mahasiswa",
            kartuLayout, kontenKartu, judulHalaman, "mahasiswa", null);
        tambahTombolNavigasiAdmin(navigasi, "Persetujuan Peminjaman",
            kartuLayout, kontenKartu, judulHalaman, "peminjaman", null);
        tambahTombolNavigasiAdmin(navigasi, "Pengembalian",
            kartuLayout, kontenKartu, judulHalaman, "pengembalian", null);
        tambahTombolNavigasiAdmin(navigasi, "Laporan Kerusakan",
            kartuLayout, kontenKartu, judulHalaman, "kerusakan", null);
        tambahTombolNavigasiAdmin(navigasi, "Laporan",
            kartuLayout, kontenKartu, judulHalaman, "laporan", null);
        tambahTombolNavigasiAdmin(navigasi, "Profil Saya",
            kartuLayout, kontenKartu, judulHalaman, "profil", null);
        tambahTombolNavigasiAdmin(navigasi, "Logout",
            kartuLayout, kontenKartu, judulHalaman, "", logout);

        JPanel isi = new JPanel(new BorderLayout(12, 0));
        isi.setOpaque(false);
        JScrollPane navigasiScroll = new JScrollPane(navigasi,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        navigasiScroll.setOpaque(false);
        navigasiScroll.getViewport().setOpaque(false);
        navigasiScroll.setBorder(BorderFactory.createEmptyBorder());
        navigasiScroll.getVerticalScrollBar().setUnitIncrement(16);
        isi.add(navigasiScroll, BorderLayout.WEST);
        isi.add(areaKonten, BorderLayout.CENTER);
        latar.add(isi, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        statusKoneksi = new JLabel("Status koneksi: terhubung");
        statusKoneksi.setForeground(BIRU_TUA);
        footer.add(statusKoneksi, BorderLayout.WEST);
        latar.add(footer, BorderLayout.SOUTH);
        setContentPane(latar);
        logout.addActionListener(e -> logout());
        revalidate();
        repaint();
        refreshInventaris();
        refreshPeminjaman();
        refreshDaftarPengembalian();
        refreshKerusakan();
        refreshAkun();
        refreshMutasiMasuk();
        refreshMutasiKeluar();
        refreshLaporan();
        refreshProfilSaya();
    }

    private JPanel buatPanelDashboardAdmin() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(18, 12, 12, 12));
        panel.add(buatPanelUcapan(), BorderLayout.NORTH);

        JPanel ringkasan = new JPanel(new GridLayout(0, 2, 12, 12));
        ringkasan.setOpaque(false);
        ringkasan.setPreferredSize(new Dimension(500, 270));
        try {
            ringkasan.add(buatKartuRingkasan("Jenis Barang",
                String.valueOf(hitungDashboard("SELECT COUNT(*) FROM inventaris"))));
            ringkasan.add(buatKartuRingkasan("Total Stok",
                String.valueOf(hitungDashboard(
                    "SELECT COALESCE(SUM(jumlah),0) FROM inventaris"))));
            ringkasan.add(buatKartuRingkasan("Pengajuan Menunggu",
                String.valueOf(hitungDashboard(
                    "SELECT COUNT(*) FROM peminjaman WHERE status='Menunggu'"))));
            ringkasan.add(buatKartuRingkasan("Total Pengguna",
                String.valueOf(hitungDashboard("SELECT COUNT(*) FROM users"))));
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat ringkasan Dashboard Admin TU", ex);
        }
        JPanel kontenRingkasan = new JPanel(new BorderLayout());
        kontenRingkasan.setOpaque(false);
        kontenRingkasan.add(ringkasan, BorderLayout.NORTH);
        panel.add(kontenRingkasan, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buatPanelUcapan() {
        JPanel kartu = new GlassPanel(new BorderLayout(10, 0), 18);
        kartu.setBorder(BorderFactory.createEmptyBorder(11, 16, 11, 16));
        kartu.setPreferredSize(new Dimension(0, 105));

        JPanel isi = new JPanel();
        isi.setOpaque(false);
        isi.setLayout(new BoxLayout(isi, BoxLayout.Y_AXIS));
        labelSapaanWaktu = new JLabel();
        labelSapaanWaktu.setFont(new Font("Segoe UI", Font.BOLD, 18));
        labelSapaanWaktu.setForeground(BIRU_TUA);
        labelSapaanIdentitas = new JLabel();
        labelSapaanIdentitas.setFont(new Font("Segoe UI", Font.BOLD, 12));
        labelSapaanIdentitas.setForeground(BIRU_AKSI);
        JTextArea keterangan = new JTextArea(
            "Selamat datang kembali di Sistem Informasi Inventaris Ruang 309. "
                + "Semoga aktivitas hari ini berjalan lancar dan menyenangkan.");
        keterangan.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        keterangan.setForeground(new Color(65, 81, 101));
        keterangan.setLineWrap(true);
        keterangan.setWrapStyleWord(true);
        keterangan.setEditable(false);
        keterangan.setFocusable(false);
        keterangan.setOpaque(false);
        keterangan.setBorder(null);
        isi.add(labelSapaanWaktu);
        isi.add(Box.createVerticalStrut(2));
        isi.add(labelSapaanIdentitas);
        isi.add(Box.createVerticalStrut(3));
        isi.add(keterangan);
        kartu.add(isi, BorderLayout.CENTER);

        perbaruiSapaan();
        if (timerSapaan != null) timerSapaan.stop();
        timerSapaan = new Timer(30000, event -> perbaruiSapaan());
        timerSapaan.start();
        return kartu;
    }

    private void perbaruiSapaan() {
        if (pengguna == null || labelSapaanWaktu == null
                || labelSapaanIdentitas == null) return;
        labelSapaanWaktu.setText(sapaanWaktu(LocalTime.now()));
        labelSapaanIdentitas.setText(
            pengguna.nama + " · " + labelRole(pengguna.role));
    }

    private static String sapaanWaktu(LocalTime waktu) {
        int jam = waktu.getHour();
        if (jam >= 4 && jam < 11) return "Selamat Pagi \u2600\uFE0F";
        if (jam >= 11 && jam < 15) return "Selamat Siang \uD83C\uDF24\uFE0F";
        if (jam >= 15 && jam < 18) return "Selamat Sore \uD83C\uDF07\uFE0F";
        return "Selamat Malam \uD83C\uDF19\uFE0F";
    }

    private void tambahTombolNavigasiAdmin(JPanel navigasi, String teks,
            CardLayout kartuLayout, JPanel kontenKartu, JLabel judulHalaman,
            String namaKartu, JButton logout) {
        JButton tombol = buatTombol(teks);
        tombol.setHorizontalAlignment(SwingConstants.LEFT);
        tombol.setAlignmentX(Component.LEFT_ALIGNMENT);
        tombol.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        if ("Logout".equals(teks) && logout != null) {
            tombol.setForeground(Color.WHITE);
        }
        navigasi.add(tombol);
        navigasi.add(Box.createVerticalStrut(5));
        if ("Logout".equals(teks)) {
            tombol.addActionListener(e -> {
                if (logout != null) logout.doClick();
            });
            return;
        }
        tombol.addActionListener(e -> {
            kartuLayout.show(kontenKartu, namaKartu);
            judulHalaman.setText(teks);
        });
    }

    private void tampilkanDashboardDosen() {
        tampilkanDashboardPengguna(DOSEN);
    }

    private void tampilkanDashboardMahasiswa() {
        tampilkanDashboardPengguna(MAHASISWA);
    }

    private void tampilkanDashboardPengguna(String role) {
        BackgroundPanel latar = new BackgroundPanel();
        latar.setLayout(new BorderLayout(12, 12));
        latar.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

        JPanel header = new TranslucentPanel(new BorderLayout(12, 0), 190, 16);
        header.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 12));
        header.setPreferredSize(new Dimension(0, 68));
        ImageIcon logo = new ImageIcon("images.png");
        if (logo.getIconWidth() > 0) {
            header.add(new JLabel(new ImageIcon(logo.getImage()
                .getScaledInstance(48, 48, Image.SCALE_SMOOTH))), BorderLayout.WEST);
        }
        JLabel judul = new JLabel("SISTEM INFORMASI INVENTARIS RUANG 3.09");
        judul.setFont(new Font("Arial", Font.BOLD, 20));
        judul.setForeground(BIRU_TUA);
        header.add(judul, BorderLayout.CENTER);
        JPanel penggunaPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        penggunaPanel.setOpaque(false);
        labelPenggunaAktif = new JLabel(
            pengguna.nama + " (" + labelRole(role) + ")");
        labelPenggunaAktif.setForeground(BIRU_TUA);
        labelPenggunaAktif.setFont(new Font("Arial", Font.BOLD, 12));
        JButton logout = new RoundedButton("Keluar", ActionIcon.Type.LOGOUT,
            new Color(97, 114, 137), new Color(119, 137, 160));
        penggunaPanel.add(labelPenggunaAktif);
        penggunaPanel.add(logout);
        header.add(penggunaPanel, BorderLayout.EAST);
        latar.add(header, BorderLayout.NORTH);

        CardLayout kartuLayout = new CardLayout();
        JPanel kontenKartu = new JPanel(kartuLayout);
        kontenKartu.setOpaque(false);
        kontenKartu.add(buatPanelDashboardPengguna(role), "dashboard");
        kontenKartu.add(buatPanelInventaris(), "inventaris");
        kontenKartu.add(buatPanelPeminjaman(), "peminjaman");
        kontenKartu.add(buatPanelKerusakan(), "kerusakan");
        kontenKartu.add(buatPanelProfil(), "profil");

        JPanel areaKonten = new JPanel(new BorderLayout(0, 8));
        areaKonten.setOpaque(false);
        JLabel judulHalaman = new JLabel("Dashboard " + labelRole(role));
        judulHalaman.setFont(new Font("Segoe UI", Font.BOLD, 18));
        judulHalaman.setForeground(BIRU_TUA);
        areaKonten.add(judulHalaman, BorderLayout.NORTH);
        areaKonten.add(kontenKartu, BorderLayout.CENTER);

        JPanel navigasi = panelTransparan("MENU " + labelRole(role).toUpperCase());
        navigasi.setLayout(new BoxLayout(navigasi, BoxLayout.Y_AXIS));
        navigasi.setPreferredSize(new Dimension(255, 0));
        navigasi.setBorder(BorderFactory.createCompoundBorder(
            navigasi.getBorder(), BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        tambahTombolNavigasi(navigasi, "Dashboard " + labelRole(role),
            kartuLayout, kontenKartu, judulHalaman, "dashboard", "");
        tambahTombolNavigasi(navigasi, "Lihat Data Inventaris",
            kartuLayout, kontenKartu, judulHalaman, "inventaris", "");
        tambahTombolNavigasi(navigasi, "Cari Barang",
            kartuLayout, kontenKartu, judulHalaman, "inventaris", "cari");
        tambahTombolNavigasi(navigasi, "Informasi Ketersediaan Barang",
            kartuLayout, kontenKartu, judulHalaman, "inventaris", "inventaris");
        tambahTombolNavigasi(navigasi, "Pengajuan Peminjaman",
            kartuLayout, kontenKartu, judulHalaman, "peminjaman", "pengajuan");
        tambahTombolNavigasi(navigasi, "Status Peminjaman",
            kartuLayout, kontenKartu, judulHalaman, "peminjaman", "status");
        tambahTombolNavigasi(navigasi, "Riwayat Peminjaman",
            kartuLayout, kontenKartu, judulHalaman, "peminjaman", "riwayat");
        tambahTombolNavigasi(navigasi, "Pengajuan Pengembalian",
            kartuLayout, kontenKartu, judulHalaman, "peminjaman", "pengembalian");
        tambahTombolNavigasi(navigasi, "Laporan Kerusakan",
            kartuLayout, kontenKartu, judulHalaman, "kerusakan", "");
        tambahTombolNavigasi(navigasi, "Profil Saya",
            kartuLayout, kontenKartu, judulHalaman, "profil", "");

        JPanel isi = new JPanel(new BorderLayout(12, 0));
        isi.setOpaque(false);
        JScrollPane navigasiScroll = new JScrollPane(navigasi,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        navigasiScroll.setOpaque(false);
        navigasiScroll.getViewport().setOpaque(false);
        navigasiScroll.setBorder(BorderFactory.createEmptyBorder());
        navigasiScroll.getVerticalScrollBar().setUnitIncrement(16);
        isi.add(navigasiScroll, BorderLayout.WEST);
        isi.add(areaKonten, BorderLayout.CENTER);
        latar.add(isi, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        statusKoneksi = new JLabel("Status koneksi: terhubung");
        statusKoneksi.setForeground(BIRU_TUA);
        footer.add(statusKoneksi, BorderLayout.WEST);
        latar.add(footer, BorderLayout.SOUTH);

        setContentPane(latar);
        logout.addActionListener(e -> logout());
        kartuLayout.show(kontenKartu, "dashboard");
        revalidate();
        repaint();
        refreshInventaris();
        refreshPeminjaman();
        refreshKerusakan();
        refreshProfilSaya();
    }

    private void tambahTombolNavigasi(JPanel navigasi, String teks,
            CardLayout kartuLayout, JPanel kontenKartu, JLabel judulHalaman,
            String namaKartu, String fokus) {
        JButton tombol = buatTombol(teks);
        tombol.setHorizontalAlignment(SwingConstants.LEFT);
        tombol.setAlignmentX(Component.LEFT_ALIGNMENT);
        tombol.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        navigasi.add(tombol);
        navigasi.add(Box.createVerticalStrut(6));
        tombol.addActionListener(e -> {
            kartuLayout.show(kontenKartu, namaKartu);
            judulHalaman.setText(teks);
            if ("cari".equals(fokus) && txtCari != null) {
                txtCari.requestFocusInWindow();
            } else if ("pengajuan".equals(fokus) && cmbBarangPinjam != null) {
                cmbBarangPinjam.requestFocusInWindow();
            } else if (("status".equals(fokus) || "riwayat".equals(fokus)
                    || "pengembalian".equals(fokus)) && tabelPeminjaman != null) {
                tabelPeminjaman.requestFocusInWindow();
            } else if ("inventaris".equals(fokus) && tabelBarang != null) {
                tabelBarang.requestFocusInWindow();
            }
        });
    }

    private JPanel buatPanelDashboardPengguna(String role) {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(18, 12, 12, 12));
        panel.add(buatPanelUcapan(), BorderLayout.NORTH);

        JPanel ringkasan = new JPanel(new GridLayout(0, 2, 12, 12));
        ringkasan.setOpaque(false);
        ringkasan.setPreferredSize(new Dimension(500, 270));
        try {
            ringkasan.add(buatKartuRingkasan("Jenis Barang",
                String.valueOf(hitungDashboard("SELECT COUNT(*) FROM inventaris"))));
            ringkasan.add(buatKartuRingkasan("Stok Tersedia",
                String.valueOf(hitungDashboard(
                    "SELECT COALESCE(SUM(CASE WHEN b.jumlah<=COALESCE(("
                        + "SELECT SUM(p.jumlah) FROM peminjaman p "
                        + "WHERE p.id_barang=b.id_barang AND p.status='Disetujui'),0) "
                        + "THEN 0 ELSE b.jumlah-COALESCE((SELECT SUM(p.jumlah) "
                        + "FROM peminjaman p WHERE p.id_barang=b.id_barang "
                        + "AND p.status='Disetujui'),0) END),0) "
                        + "FROM inventaris b"))));
            ringkasan.add(buatKartuRingkasan("Peminjaman Saya",
                String.valueOf(hitungDashboard(
                    "SELECT COUNT(*) FROM peminjaman WHERE user_id=?", pengguna.id))));
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat ringkasan dashboard", ex);
        }
        JPanel kontenRingkasan = new JPanel(new BorderLayout());
        kontenRingkasan.setOpaque(false);
        kontenRingkasan.add(ringkasan, BorderLayout.NORTH);
        panel.add(kontenRingkasan, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buatKartuRingkasan(String judul, String nilai) {
        JPanel kartu = panelTransparan(judul);
        kartu.setPreferredSize(new Dimension(220, 125));
        JLabel isi = new JLabel(nilai, SwingConstants.CENTER);
        isi.setFont(new Font("Segoe UI", Font.BOLD, 24));
        isi.setForeground(BIRU_TUA);
        kartu.add(isi, BorderLayout.CENTER);
        return kartu;
    }

    private long hitungDashboard(String sql) throws SQLException {
        return hitungDashboard(sql, null);
    }

    private long hitungDashboard(String sql, Long parameter)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (parameter != null) ps.setLong(1, parameter);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Ringkasan dashboard tidak tersedia.");
                return rs.getLong(1);
            }
        }
    }

    private JPanel buatPanelInventaris() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));

        JPanel atas = new JPanel(new BorderLayout(6, 8));
        atas.setOpaque(false);
        if (isAdmin()) {
            txtKode = new JTextField();
            txtNama = new JTextField();
            txtKategori = new JTextField();
            txtJumlah = new JTextField();
            txtLokasi = new JTextField();
            cmbKondisi = new JComboBox<>(new String[]{"Baik", "Rusak Ringan", "Rusak Berat"});
            JPanel grid = new JPanel(new GridLayout(3, 2, 14, 10));
            grid.setOpaque(false);
            grid.setPreferredSize(new Dimension(720, 190));
            grid.setBorder(BorderFactory.createEmptyBorder(4, 4, 8, 4));
            grid.add(buatKolomInventaris("Kode Barang", txtKode));
            grid.add(buatKolomInventaris("Nama Barang", txtNama));
            grid.add(buatKolomInventaris("Kategori", txtKategori));
            grid.add(buatKolomInventaris("Jumlah", txtJumlah));
            grid.add(buatKolomInventaris("Kondisi", cmbKondisi));
            grid.add(buatKolomInventaris("Lokasi", txtLokasi));
            JPanel gridWrap = new JPanel(new GridBagLayout());
            gridWrap.setOpaque(false);
            gridWrap.add(grid);
            JPanel form = panelTransparan("Form Data Inventaris");
            form.add(gridWrap, BorderLayout.CENTER);
            JPanel tombol = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
            tombol.setOpaque(false);
            JButton tambah = new RoundedButton("Tambah", null,
                new Color(39, 84, 139), new Color(53, 105, 166));
            JButton ubah = new RoundedButton("Ubah", null,
                new Color(115, 174, 218, 222), new Color(137, 192, 230, 242),
                BIRU_TUA);
            JButton hapus = new RoundedButton("Hapus", null,
                new Color(205, 111, 119, 232), new Color(222, 127, 134, 248));
            JButton bersih = new RoundedButton("Bersihkan", null,
                new Color(224, 235, 247, 232), new Color(239, 246, 253, 250),
                BIRU_TUA);
            Dimension ukuranTombolAksi = new Dimension(98, 36);
            tambah.setPreferredSize(ukuranTombolAksi);
            ubah.setPreferredSize(ukuranTombolAksi);
            hapus.setPreferredSize(ukuranTombolAksi);
            bersih.setPreferredSize(ukuranTombolAksi);
            tombol.add(tambah);
            tombol.add(ubah);
            tombol.add(hapus);
            tombol.add(bersih);
            form.add(tombol, BorderLayout.SOUTH);
            tambah.addActionListener(e -> tambahBarang());
            ubah.addActionListener(e -> ubahBarang());
            hapus.addActionListener(e -> hapusBarang());
            bersih.addActionListener(e -> bersihkanFormBarang());
            atas.add(form, BorderLayout.CENTER);
        }

        JPanel cari = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 4));
        cari.setOpaque(false);
        txtCari = new JTextField(22);
        JComponent inputCari = buatInputSurface(txtCari, new Dimension(220, 36));
        JButton cariButton = buatTombol("Cari");
        JButton refreshButton = buatTombol("Refresh");
        cari.add(new JLabel("Cari barang:"));
        cari.add(inputCari);
        cari.add(cariButton);
        cari.add(refreshButton);
        atas.add(cari, BorderLayout.SOUTH);
        cariButton.addActionListener(e -> refreshInventaris(txtCari.getText().trim()));
        txtCari.addActionListener(e -> cariButton.doClick());
        refreshButton.addActionListener(e -> refreshInventaris());
        panel.add(atas, BorderLayout.NORTH);

        String[] kolom = {"ID", "Kode Barang", "Nama Barang", "Kategori",
            "Jumlah", "Kondisi", "Lokasi", "Tersedia"};
        modelBarang = modelTidakEdit(kolom);
        tabelBarang = buatTabel(modelBarang);
        JPanel area = panelTransparan("Data Inventaris Ruang 3.09");
        aturLebarKolomInventaris(tabelBarang);
        area.add(buatScrollPane(tabelBarang), BorderLayout.CENTER);
        panel.add(area, BorderLayout.CENTER);
        tabelBarang.getSelectionModel().addListSelectionListener(e -> {
            if (isAdmin() && !e.getValueIsAdjusting() && tabelBarang.getSelectedRow() >= 0) {
                int row = tabelBarang.convertRowIndexToModel(tabelBarang.getSelectedRow());
                txtKode.setText(String.valueOf(modelBarang.getValueAt(row, 1)));
                txtNama.setText(String.valueOf(modelBarang.getValueAt(row, 2)));
                txtKategori.setText(String.valueOf(modelBarang.getValueAt(row, 3)));
                txtJumlah.setText(String.valueOf(modelBarang.getValueAt(row, 4)));
                cmbKondisi.setSelectedItem(modelBarang.getValueAt(row, 5));
                txtLokasi.setText(String.valueOf(modelBarang.getValueAt(row, 6)));
            }
        });
        return panel;
    }

    private JPanel buatPanelPeminjaman() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));
        JPanel bagianAksi = panelTransparan(isAdmin()
            ? "Kelola Pengajuan dan Pengembalian" : "Ajukan Peminjaman Barang");
        JPanel formulir = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        formulir.setOpaque(false);
        cmbBarangPinjam = new JComboBox<>();
        spJumlahPinjam = new JSpinner(new SpinnerNumberModel(1, 1, 100000, 1));
        txtCatatanPinjam = new JTextField(22);
        formulir.add(new JLabel("Barang:"));
        formulir.add(buatInputSurface(cmbBarangPinjam, new Dimension(250, 36)));
        formulir.add(new JLabel("Jumlah:"));
        formulir.add(buatInputSurface(spJumlahPinjam, new Dimension(90, 36)));
        formulir.add(new JLabel("Keperluan:"));
        formulir.add(buatInputSurface(txtCatatanPinjam, new Dimension(220, 36)));
        JButton ajukan = buatTombol("Ajukan");
        formulir.add(ajukan);
        bagianAksi.add(formulir, BorderLayout.CENTER);
        JPanel tombolAksi = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        tombolAksi.setOpaque(false);
        if (isAdmin()) {
            JButton setujui = buatTombol("Setujui");
            JButton tolak = buatTombol("Tolak");
            JButton kembalikan = buatTombol("Catat Pengembalian");
            JButton setujuiKembali = buatTombol("Setujui Pengembalian");
            JButton tolakKembali = buatTombol("Tolak Pengembalian");
            tombolAksi.add(setujui);
            tombolAksi.add(tolak);
            tombolAksi.add(setujuiKembali);
            tombolAksi.add(tolakKembali);
            tombolAksi.add(kembalikan);
            setujui.addActionListener(e -> ubahStatusPeminjaman("Disetujui"));
            tolak.addActionListener(e -> ubahStatusPeminjaman("Ditolak"));
            setujuiKembali.addActionListener(e -> ubahStatusPengembalian(true));
            tolakKembali.addActionListener(e -> ubahStatusPengembalian(false));
            kembalikan.addActionListener(e -> catatPengembalian());
        } else {
            JButton ajukanKembali = buatTombol("Ajukan Pengembalian");
            tombolAksi.add(ajukanKembali);
            ajukanKembali.addActionListener(e -> ajukanPengembalian());
        }
        JButton refresh = buatTombol("Refresh");
        tombolAksi.add(refresh);
        bagianAksi.add(tombolAksi, BorderLayout.SOUTH);
        panel.add(bagianAksi, BorderLayout.NORTH);
        String[] kolom = {"ID", "Pemohon", "Role", "Barang", "Jumlah",
            "Tanggal Pengajuan", "Status", "Keperluan", "Status Pengembalian",
            "Disetujui Oleh", "Pengembali"};
        modelPeminjaman = modelTidakEdit(kolom);
        tabelPeminjaman = buatTabel(modelPeminjaman);
        aturLebarKolom(tabelPeminjaman,
            50, 120, 80, 130, 60, 130, 90, 155, 115, 110, 110);
        JPanel area = panelTransparan("Riwayat Peminjaman");
        area.add(buatScrollPane(tabelPeminjaman), BorderLayout.CENTER);
        panel.add(area, BorderLayout.CENTER);
        ajukan.addActionListener(e -> ajukanPeminjaman());
        refresh.addActionListener(e -> {
            refreshPeminjaman();
            refreshInventaris();
        });
        return panel;
    }

    private JPanel buatPanelKerusakan() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));
        JPanel form = panelTransparan(isAdmin()
            ? "Laporan Kerusakan Barang" : "Laporkan Barang Rusak");
        JPanel input = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        input.setOpaque(false);
        cmbBarangRusak = new JComboBox<>();
        txtDeskripsiRusak = new JTextField(28);
        input.add(new JLabel("Barang:"));
        input.add(buatInputSurface(cmbBarangRusak, new Dimension(250, 36)));
        input.add(new JLabel("Deskripsi:"));
        input.add(buatInputSurface(txtDeskripsiRusak, new Dimension(260, 36)));
        JButton kirim = buatTombol(isAdmin() ? "Kirim Laporan" : "Laporkan");
        input.add(kirim);
        if (isAdmin()) {
            cmbStatusKerusakan = new JComboBox<>(new String[]{
                "Menunggu", "Ditindaklanjuti", "Selesai"
            });
            JButton ubahStatus = buatTombol("Ubah Status");
            input.add(buatInputSurface(cmbStatusKerusakan, new Dimension(165, 36)));
            input.add(ubahStatus);
            ubahStatus.addActionListener(e -> ubahStatusKerusakan());
        }
        form.add(input, BorderLayout.CENTER);
        panel.add(form, BorderLayout.NORTH);
        String[] kolom = {"ID", "Pelapor", "Barang", "Deskripsi", "Tanggal", "Status"};
        modelKerusakan = modelTidakEdit(kolom);
        tabelKerusakan = buatTabel(modelKerusakan);
        aturLebarKolom(tabelKerusakan, 55, 145, 150, 260, 145, 120);
        JPanel area = panelTransparan("Daftar Laporan Kerusakan");
        area.add(buatScrollPane(tabelKerusakan), BorderLayout.CENTER);
        panel.add(area, BorderLayout.CENTER);
        kirim.addActionListener(e -> laporkanKerusakan());
        return panel;
    }

    private JPanel buatPanelAkun() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));
        JPanel form = panelTransparan("Tambah Akun Pengguna");
        JPanel input = new JPanel(new GridLayout(0, 2, 12, 8));
        input.setOpaque(false);
        txtUsername = new JTextField();
        txtNamaAkun = new JTextField();
        txtIdentitasAkun = new JTextField();
        txtProgramStudiAkun = new JTextField();
        txtFakultasAkun = new JTextField();
        txtAngkatanAkun = new JTextField();
        txtPasswordAkun = new JPasswordField();
        cmbRoleAkun = new JComboBox<>(new String[]{DOSEN, MAHASISWA, ADMIN});
        tambahInput(input, "Username", txtUsername);
        tambahInput(input, "Nama", txtNamaAkun);
        tambahInput(input, "NIDN / NIM", txtIdentitasAkun);
        tambahInput(input, "Program studi", txtProgramStudiAkun);
        tambahInput(input, "Fakultas", txtFakultasAkun);
        tambahInput(input, "Angkatan (Mahasiswa)", txtAngkatanAkun);
        tambahInput(input, "Password (min. 10)", txtPasswordAkun);
        tambahInput(input, "Role", cmbRoleAkun);
        form.add(input, BorderLayout.CENTER);
        JPanel tombol = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        tombol.setOpaque(false);
        JButton buat = buatTombol("Buat Akun");
        JButton simpan = buatTombol("Simpan Perubahan");
        JButton hapus = buatTombol("Hapus Akun Terpilih");
        tombol.add(buat);
        tombol.add(simpan);
        tombol.add(hapus);
        form.add(tombol, BorderLayout.SOUTH);
        panel.add(form, BorderLayout.NORTH);
        modelAkun = modelTidakEdit("ID", "Username", "Nama", "Role",
            "NIDN / NIM", "Program Studi", "Fakultas", "Angkatan", "Dibuat");
        tabelAkun = buatTabel(modelAkun);
        aturLebarKolom(tabelAkun, 55, 130, 160, 105, 125, 145, 120, 90, 145);
        JPanel area = panelTransparan("Manajemen Pengguna");
        area.add(buatScrollPane(tabelAkun), BorderLayout.CENTER);
        panel.add(area, BorderLayout.CENTER);
        buat.addActionListener(e -> tambahAkun());
        simpan.addActionListener(e -> perbaruiAkun());
        hapus.addActionListener(e -> hapusAkun());
        tabelAkun.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) muatAkunTerpilih();
        });
        cmbRoleAkun.addActionListener(e -> {
            if (txtIdentitasAkun != null) {
                txtIdentitasAkun.setToolTipText(
                    DOSEN.equals(cmbRoleAkun.getSelectedItem()) ? "NIDN" : "NIM");
            }
        });
        return panel;
    }

    private JPanel buatPanelDataRole(String role) {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));
        boolean dosen = DOSEN.equals(role);
        DefaultTableModel model = modelTidakEdit(
            "ID", dosen ? "NIDN" : "NIM", "Nama Lengkap", "Program Studi",
            "Fakultas", "Angkatan", "Username");
        JTable tabel = buatTabel(model);
        aturLebarKolomDataRole(tabel);
        if (DOSEN.equals(role)) {
            modelDataDosen = model;
        } else {
            modelDataMahasiswa = model;
        }
        JPanel formulir = panelTransparan(
            dosen ? "Data Dosen dan Akun Login" : "Data Mahasiswa dan Akun Login");
        JPanel input = new JPanel(new GridLayout(0, 2, 10, 7));
        input.setOpaque(false);
        JTextField identitas = new JTextField();
        JTextField nama = new JTextField();
        JTextField programStudi = new JTextField();
        JTextField fakultas = new JTextField();
        JTextField angkatan = new JTextField();
        JTextField username = new JTextField();
        JPasswordField password = new JPasswordField();
        tambahInput(input, dosen ? "NIDN" : "NIM", identitas);
        tambahInput(input, "Nama lengkap", nama);
        tambahInput(input, "Program studi", programStudi);
        tambahInput(input, "Fakultas", fakultas);
        if (!dosen) tambahInput(input, "Angkatan", angkatan);
        tambahInput(input, "Username", username);
        tambahInput(input, "Password (min. 10; kosongkan saat edit)", password);
        formulir.add(input, BorderLayout.CENTER);

        JPanel tombolForm = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        tombolForm.setOpaque(false);
        JButton simpan = buatTombol("Simpan Data dan Akun");
        JButton hapus = buatTombol("Hapus");
        JButton bersihkan = buatTombol("Bersihkan");
        tombolForm.add(simpan);
        tombolForm.add(hapus);
        tombolForm.add(bersihkan);
        formulir.add(tombolForm, BorderLayout.SOUTH);
        panel.add(formulir, BorderLayout.NORTH);

        JPanel data = panelTransparan(dosen ? "Daftar Dosen" : "Daftar Mahasiswa");
        JPanel toolbar = new JPanel(new BorderLayout(8, 0));
        toolbar.setOpaque(false);
        JTextField cari = new JTextField();
        cari.setColumns(24);
        JButton cariButton = buatTombol("Cari");
        JButton refresh = buatTombol("Refresh");
        JPanel toolbarActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        toolbarActions.setOpaque(false);
        toolbarActions.add(cariButton);
        toolbarActions.add(refresh);
        toolbar.add(cari, BorderLayout.CENTER);
        toolbar.add(toolbarActions, BorderLayout.EAST);
        data.add(toolbar, BorderLayout.NORTH);
        data.add(buatScrollPane(tabel), BorderLayout.CENTER);
        panel.add(data, BorderLayout.CENTER);

        long[] selectedUserId = {-1L};
        Runnable clearForm = () -> {
            selectedUserId[0] = -1;
            identitas.setText("");
            nama.setText("");
            programStudi.setText("");
            fakultas.setText("");
            angkatan.setText("");
            username.setText("");
            password.setText("");
            tabel.clearSelection();
        };
        Runnable loadRows = () -> muatDataRole(role, cari.getText(), model);
        tabel.getSelectionModel().addListSelectionListener(event -> {
            if (event.getValueIsAdjusting()) return;
            int row = barisTerpilih(tabel, model);
            if (row < 0) {
                selectedUserId[0] = -1;
                return;
            }
            selectedUserId[0] = Long.parseLong(String.valueOf(model.getValueAt(row, 0)));
            identitas.setText(String.valueOf(model.getValueAt(row, 1)));
            nama.setText(String.valueOf(model.getValueAt(row, 2)));
            programStudi.setText(String.valueOf(model.getValueAt(row, 3)));
            fakultas.setText(String.valueOf(model.getValueAt(row, 4)));
            angkatan.setText(String.valueOf(model.getValueAt(row, 5)));
            username.setText(String.valueOf(model.getValueAt(row, 6)));
            password.setText("");
        });
        simpan.addActionListener(event -> {
            char[] kataSandi = password.getPassword();
            try {
                simpanDataRole(conn, pengguna.id, selectedUserId[0] < 0
                        ? null : selectedUserId[0], role, username.getText(),
                    nama.getText(), identitas.getText(), programStudi.getText(),
                    fakultas.getText(), angkatan.getText(), kataSandi);
                clearForm.run();
                loadRows.run();
                refreshAkun();
            } catch (SQLException ex) {
                tampilkanKesalahan("Gagal menyimpan data " + labelRole(role)
                    + " dan akun login", ex);
            } finally {
                java.util.Arrays.fill(kataSandi, '\0');
            }
        });
        hapus.addActionListener(event -> {
            if (selectedUserId[0] < 0) {
                tampilkanPesan(this, "Pilih data yang akan dihapus.");
                return;
            }
            if (selectedUserId[0] == pengguna.id) {
                tampilkanPesan(this, "Akun yang sedang digunakan tidak dapat dihapus.");
                return;
            }
            if (!konfirmasiYa(this, "Konfirmasi Penghapusan",
                    "Hapus data " + labelRole(role) + " beserta akun login?")) return;
            try {
                pastikanAdminDatabase(conn, pengguna.id);
                try (PreparedStatement statement = conn.prepareStatement(
                        "DELETE FROM users WHERE id_user=? AND `role`=?")) {
                    statement.setLong(1, selectedUserId[0]);
                    statement.setString(2, role);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("Data tidak ditemukan atau role sudah berubah.");
                    }
                }
                clearForm.run();
                loadRows.run();
                refreshAkun();
            } catch (SQLException ex) {
                tampilkanKesalahan("Gagal menghapus data " + labelRole(role)
                    + ". Akun dengan riwayat transaksi tidak dapat dihapus.", ex);
            }
        });
        bersihkan.addActionListener(event -> clearForm.run());
        cariButton.addActionListener(event -> loadRows.run());
        cari.addActionListener(event -> loadRows.run());
        refresh.addActionListener(event -> loadRows.run());
        loadRows.run();
        return panel;
    }

    private JPanel buatPanelPengembalianAdmin() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));
        modelPengembalian = modelTidakEdit(
            "ID Peminjaman", "Pengembali (Peminjam)", "Barang", "Jumlah",
            "Status Peminjaman", "Status Pengembalian", "Tanggal Pengajuan",
            "Diproses Oleh");
        tabelPengembalian = buatTabel(modelPengembalian);
        aturLebarKolom(tabelPengembalian, 105, 185, 165, 75, 145, 145, 155, 145);
        JPanel area = panelTransparan("Permintaan Pengembalian");
        area.add(buatScrollPane(tabelPengembalian), BorderLayout.CENTER);

        JPanel aksi = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        aksi.setOpaque(false);
        JButton refresh = buatTombol("Refresh");
        JButton setujui = buatTombol("Setujui Pengembalian");
        JButton tolak = buatTombol("Tolak Pengembalian");
        aksi.add(refresh);
        aksi.add(setujui);
        aksi.add(tolak);
        area.add(aksi, BorderLayout.SOUTH);
        panel.add(area, BorderLayout.CENTER);
        refresh.addActionListener(e -> refreshDaftarPengembalian());
        setujui.addActionListener(e -> prosesPengembalianAdmin(true));
        tolak.addActionListener(e -> prosesPengembalianAdmin(false));
        return panel;
    }

    private JPanel buatPanelProfil() {
        txtProfilIdentitas = null;
        labelIdentitasProfil = null;
        txtProfilProgramStudi = null;
        txtProfilFakultas = null;
        txtProfilAngkatan = null;
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));

        JPanel form = panelTransparan("Profil Pengguna");
        JPanel input = new JPanel(new GridLayout(0, 2, 12, 8));
        input.setOpaque(false);
        txtProfilUsername = new JTextField();
        txtProfilNama = new JTextField();
        txtProfilPassword = new JPasswordField();
        tambahInput(input, "Username", txtProfilUsername);
        tambahInput(input, "Nama lengkap", txtProfilNama);
        if (!isAdmin()) {
            txtProfilIdentitas = new JTextField();
            labelIdentitasProfil = new JLabel(
                DOSEN.equals(pengguna.role) ? "NIDN" : "NIM");
            labelIdentitasProfil.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            labelIdentitasProfil.setForeground(BIRU_TUA);
            input.add(labelIdentitasProfil);
            input.add(buatInputSurface(txtProfilIdentitas, new Dimension(170, 36)));
            txtProfilProgramStudi = new JTextField();
            txtProfilFakultas = new JTextField();
            tambahInput(input, "Program studi", txtProfilProgramStudi);
            tambahInput(input, "Fakultas", txtProfilFakultas);
            if (MAHASISWA.equals(pengguna.role)) {
                txtProfilAngkatan = new JTextField();
                tambahInput(input, "Angkatan", txtProfilAngkatan);
            }
        }
        tambahInput(input, "Password baru (opsional, min. 10)", txtProfilPassword);
        form.add(input, BorderLayout.CENTER);

        JPanel bawah = new JPanel(new BorderLayout(8, 4));
        bawah.setOpaque(false);
        JLabel role = new JLabel("Role: " + labelRole(pengguna.role));
        role.setFont(new Font("Segoe UI", Font.BOLD, 12));
        role.setForeground(BIRU_TUA);
        JButton simpan = buatTombol("Simpan Profil");
        bawah.add(role, BorderLayout.WEST);
        bawah.add(simpan, BorderLayout.EAST);
        form.add(bawah, BorderLayout.SOUTH);
        panel.add(form, BorderLayout.NORTH);
        simpan.addActionListener(e -> simpanProfilSaya());
        return panel;
    }

    private JPanel buatPanelMutasiStok() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));

        JTabbedPane formulir = new JTabbedPane();
        formulir.setUI(new DashboardTabbedPaneUI());
        formulir.setOpaque(false);

        JPanel masuk = panelTransparan("Barang Masuk");
        JPanel inputMasuk = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        inputMasuk.setOpaque(false);
        cmbBarangMasuk = new JComboBox<>();
        spJumlahMasuk = new JSpinner(new SpinnerNumberModel(1, 1, 100000, 1));
        txtCatatanMasuk = new JTextField(22);
        tambahKontrolMutasi(inputMasuk, cmbBarangMasuk, spJumlahMasuk,
            txtCatatanMasuk, "Catat Masuk", true);
        masuk.add(inputMasuk, BorderLayout.CENTER);
        formulir.addTab("Barang Masuk", masuk);

        JPanel keluar = panelTransparan("Barang Keluar");
        JPanel inputKeluar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        inputKeluar.setOpaque(false);
        cmbBarangKeluar = new JComboBox<>();
        spJumlahKeluar = new JSpinner(new SpinnerNumberModel(1, 1, 100000, 1));
        txtCatatanKeluar = new JTextField(22);
        tambahKontrolMutasi(inputKeluar, cmbBarangKeluar, spJumlahKeluar,
            txtCatatanKeluar, "Catat Keluar", false);
        keluar.add(inputKeluar, BorderLayout.CENTER);
        formulir.addTab("Barang Keluar", keluar);

        panel.add(formulir, BorderLayout.NORTH);
        modelMutasi = modelTidakEdit(
            "Jenis", "Kode Barang", "Nama Barang", "Jumlah",
            "Tanggal", "Admin", "Catatan"
        );
        tabelMutasi = buatTabel(modelMutasi);
        JPanel area = panelTransparan("Riwayat Mutasi Stok");
        area.add(buatScrollPane(tabelMutasi), BorderLayout.CENTER);
        panel.add(area, BorderLayout.CENTER);

        JButton refresh = buatTombol("Refresh Mutasi");
        JPanel bawah = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bawah.setOpaque(false);
        bawah.add(refresh);
        panel.add(bawah, BorderLayout.SOUTH);
        refresh.addActionListener(e -> refreshMutasiStok());
        return panel;
    }

    private JPanel buatPanelMutasiMasuk() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));

        JPanel form = panelTransparan("Pencatatan Barang Masuk");
        JPanel grid = new JPanel(new GridLayout(2, 2, 12, 10));
        grid.setOpaque(false);
        cmbBarangMasuk = new JComboBox<>();
        spJumlahMasuk = new JSpinner(new SpinnerNumberModel(1, 1, 100000, 1));
        txtCatatanMasuk = new JTextField();
        JPanel barang = buatKolomInventaris("Barang", cmbBarangMasuk);
        JPanel jumlah = buatKolomInventaris("Jumlah", spJumlahMasuk);
        JPanel catatan = buatKolomInventaris("Catatan", txtCatatanMasuk);
        grid.add(barang);
        grid.add(jumlah);
        grid.add(catatan);
        JPanel kosong = new JPanel();
        kosong.setOpaque(false);
        grid.add(kosong);
        form.add(grid, BorderLayout.CENTER);

        JPanel aksi = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        aksi.setOpaque(false);
        JButton catat = buatTombol("Catat Barang Masuk");
        JButton refresh = buatTombol("Refresh");
        aksi.add(refresh);
        aksi.add(catat);
        form.add(aksi, BorderLayout.SOUTH);
        panel.add(form, BorderLayout.NORTH);

        modelMutasiMasuk = modelTidakEdit(
            "Jenis", "Kode Barang", "Nama Barang", "Jumlah",
            "Tanggal", "Admin", "Catatan");
        tabelMutasi = buatTabel(modelMutasiMasuk);
        JPanel riwayat = panelTransparan("Riwayat Barang Masuk");
        riwayat.add(buatScrollPane(tabelMutasi), BorderLayout.CENTER);
        panel.add(riwayat, BorderLayout.CENTER);

        refresh.addActionListener(e -> refreshMutasiMasuk());
        catat.addActionListener(e -> {
            catatBarangMasuk();
            refreshMutasiMasuk();
        });
        return panel;
    }

    private JPanel buatPanelMutasiKeluar() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));

        JPanel form = panelTransparan("Pencatatan Barang Keluar");
        JPanel grid = new JPanel(new GridLayout(2, 2, 12, 10));
        grid.setOpaque(false);
        cmbBarangKeluar = new JComboBox<>();
        spJumlahKeluar = new JSpinner(new SpinnerNumberModel(1, 1, 100000, 1));
        txtCatatanKeluar = new JTextField();
        grid.add(buatKolomInventaris("Barang", cmbBarangKeluar));
        grid.add(buatKolomInventaris("Jumlah", spJumlahKeluar));
        grid.add(buatKolomInventaris("Catatan", txtCatatanKeluar));
        JPanel kosong = new JPanel();
        kosong.setOpaque(false);
        grid.add(kosong);
        form.add(grid, BorderLayout.CENTER);

        JPanel aksi = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        aksi.setOpaque(false);
        JButton catat = buatTombol("Catat Barang Keluar");
        JButton refresh = buatTombol("Refresh");
        aksi.add(refresh);
        aksi.add(catat);
        form.add(aksi, BorderLayout.SOUTH);
        panel.add(form, BorderLayout.NORTH);

        modelMutasiKeluar = modelTidakEdit(
            "Jenis", "Kode Barang", "Nama Barang", "Jumlah",
            "Tanggal", "Admin", "Catatan");
        tabelMutasi = buatTabel(modelMutasiKeluar);
        JPanel riwayat = panelTransparan("Riwayat Barang Keluar");
        riwayat.add(buatScrollPane(tabelMutasi), BorderLayout.CENTER);
        panel.add(riwayat, BorderLayout.CENTER);

        refresh.addActionListener(e -> refreshMutasiKeluar());
        catat.addActionListener(e -> {
            catatBarangKeluar();
            refreshMutasiKeluar();
        });
        return panel;
    }

    private void tambahKontrolMutasi(
            JPanel panel, JComboBox<ItemOption> pilihanBarang, JSpinner jumlah,
            JTextField catatan, String teksTombol, boolean barangMasuk) {
        panel.add(new JLabel("Barang:"));
        panel.add(buatInputSurface(pilihanBarang, new Dimension(240, 36)));
        panel.add(new JLabel("Jumlah:"));
        panel.add(buatInputSurface(jumlah, new Dimension(90, 36)));
        panel.add(new JLabel("Catatan:"));
        panel.add(buatInputSurface(catatan, new Dimension(230, 36)));
        JButton simpan = buatTombol(teksTombol);
        panel.add(simpan);
        simpan.addActionListener(e -> {
            if (barangMasuk) catatBarangMasuk();
            else catatBarangKeluar();
        });
    }

    private JPanel buatPanelLaporan() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 8, 8, 8));
        JPanel ringkasan = panelTransparan("Laporan Inventaris dan Peminjaman");
        modelLaporan = modelTidakEdit("Jenis Laporan", "Ringkasan", "Total");
        JTable tabel = buatTabel(modelLaporan);
        ringkasan.add(buatScrollPane(tabel), BorderLayout.CENTER);
        JPanel tombol = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        tombol.setOpaque(false);
        JButton refresh = buatTombol("Perbarui Laporan");
        JButton cetak = buatTombol("Cetak Laporan");
        tombol.add(refresh);
        tombol.add(cetak);
        ringkasan.add(tombol, BorderLayout.SOUTH);
        panel.add(ringkasan, BorderLayout.CENTER);
        refresh.addActionListener(e -> refreshLaporan());
        cetak.addActionListener(e -> cetakLaporan(tabel));
        return panel;
    }

    private JPanel panelTransparan(String judul) {
        JPanel panel = new TranslucentPanel(new BorderLayout(10, 10), 180, 16);
        panel.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(new Color(220, 232, 245, 205)),
            judul, TitledBorder.LEADING, TitledBorder.TOP,
            new Font("Arial", Font.BOLD, 13), BIRU_TUA
        ));
        return panel;
    }

    private JPanel buatKolomInventaris(String teks, JComponent input) {
        JPanel kolom = new JPanel(new BorderLayout(0, 6));
        kolom.setOpaque(false);
        JLabel label = new JLabel(teks);
        label.setFont(new Font("Segoe UI", Font.BOLD, 12));
        label.setForeground(BIRU_TUA);
        kolom.add(label, BorderLayout.NORTH);
        kolom.add(buatInputSurface(input, new Dimension(200, 36)), BorderLayout.CENTER);
        return kolom;
    }

    private JComponent buatInputSurface(JComponent input, Dimension ukuran) {
        input.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(2, 10, 2, 10));
        if (input instanceof JTextField) {
            ((JTextField) input).setCaretColor(BIRU_AKSI);
        }
        if (input instanceof JComboBox<?>) {
            aturComboBox((JComboBox<?>) input);
        } else if (input instanceof JSpinner) {
            JSpinner spinner = (JSpinner) input;
            spinner.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
            if (spinner.getEditor() instanceof JSpinner.DefaultEditor) {
                JFormattedTextField editor =
                    ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
                editor.setOpaque(false);
                editor.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
                editor.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            }
        }

        RoundedInputSurface surface = new RoundedInputSurface(ukuran);
        surface.add(input, BorderLayout.CENTER);
        FocusAdapter fokus = new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                surface.setFocused(true);
            }

            @Override
            public void focusLost(FocusEvent e) {
                surface.setFocused(false);
            }
        };
        input.addFocusListener(fokus);
        if (input instanceof JSpinner
                && ((JSpinner) input).getEditor() instanceof JSpinner.DefaultEditor) {
            ((JSpinner.DefaultEditor) ((JSpinner) input).getEditor())
                .getTextField().addFocusListener(fokus);
        }
        return surface;
    }

    private void aturComboBox(JComboBox<?> combo) {
        combo.setUI(new RoundedComboBoxUI());
        combo.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        combo.setOpaque(false);
        combo.setBorder(BorderFactory.createEmptyBorder(0, 7, 0, 5));
        combo.setMaximumRowCount(8);
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focused) {
                JLabel cell = (JLabel) super.getListCellRendererComponent(
                    list, value, index, selected, focused);
                cell.setFont(new Font("Segoe UI", Font.PLAIN, 13));
                cell.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
                cell.setOpaque(true);
                cell.setBackground(selected
                    ? new Color(218, 235, 251) : Color.WHITE);
                cell.setForeground(selected ? BIRU_AKSI : new Color(38, 53, 72));
                return cell;
            }
        });
    }

    private void aturLebarKolomInventaris(JTable tabel) {
        aturLebarKolom(tabel, 55, 125, 220, 130, 80, 140, 130, 100);
    }

    private void aturLebarKolomDataRole(JTable tabel) {
        aturLebarKolom(tabel, 55, 90, 150, 125, 120, 75, 115);
        tabel.getTableHeader().setReorderingAllowed(false);
    }

    private void aturLebarKolom(JTable tabel, int... lebar) {
        tabel.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 0; i < Math.min(lebar.length, tabel.getColumnCount()); i++) {
            tabel.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        }
    }

    private JScrollPane buatScrollPane(JTable tabel) {
        JScrollPane scroll = new JScrollPane(tabel);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getViewport().setBackground(new Color(255, 255, 255, 130));
        scroll.setBorder(BorderFactory.createLineBorder(new Color(225, 235, 246, 190)));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    private void tambahInput(JPanel panel, String teks, JComponent input) {
        JLabel label = new JLabel(teks);
        label.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        label.setForeground(BIRU_TUA);
        panel.add(label);
        panel.add(buatInputSurface(input, new Dimension(170, 36)));
    }

    private JButton buatTombol(String teks) {
        return new RoundedButton(teks, null, BIRU_AKSI, new Color(58, 106, 158));
    }

    private JTable buatTabel(DefaultTableModel model) {
        JTable tabel = new JTable(model);
        tabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tabel.setRowHeight(31);
        tabel.setOpaque(false);
        tabel.setShowGrid(false);
        tabel.setIntercellSpacing(new Dimension(0, 1));
        tabel.setFillsViewportHeight(true);
        tabel.setSelectionBackground(new Color(34, 84, 137, 220));
        tabel.setSelectionForeground(BIRU_TUA);
        final int[] barisHover = {-1};
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean selected, boolean focused, int row, int column) {
                JLabel cell = (JLabel) super.getTableCellRendererComponent(
                    table, value, selected, focused, row, column);
                cell.setBorder(BorderFactory.createEmptyBorder(0, 9, 0, 9));
                cell.setOpaque(true);
                boolean tabelInventaris = table.getColumnCount() == 8
                    && "Kode Barang".equals(table.getColumnName(1));
                cell.setHorizontalAlignment(tabelInventaris
                        && (column == 0 || column == 3 || column == 5)
                    ? SwingConstants.CENTER : SwingConstants.LEADING);
                if (selected) {
                    cell.setBackground(new Color(34, 84, 137, 224));
                    cell.setForeground(Color.WHITE);
                } else if (row == barisHover[0]) {
                    cell.setBackground(new Color(207, 227, 246, 226));
                    cell.setForeground(BIRU_TUA);
                } else {
                    cell.setBackground(row % 2 == 0
                        ? new Color(255, 255, 255, 196)
                        : new Color(231, 240, 249, 205));
                    cell.setForeground(new Color(34, 48, 66));
                }
                return cell;
            }
        };
        tabel.setDefaultRenderer(Object.class, renderer);
        tabel.setDefaultRenderer(Number.class, renderer);
        tabel.setDefaultRenderer(java.util.Date.class, renderer);
        tabel.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override
            public void mouseMoved(java.awt.event.MouseEvent e) {
                int row = tabel.rowAtPoint(e.getPoint());
                if (barisHover[0] != row) {
                    barisHover[0] = row;
                    tabel.repaint();
                }
            }
        });
        tabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseExited(java.awt.event.MouseEvent e) {
                barisHover[0] = -1;
                tabel.repaint();
            }
        });
        tabel.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabel.getTableHeader().setBackground(BIRU_TUA);
        tabel.getTableHeader().setForeground(Color.WHITE);
        tabel.getTableHeader().setOpaque(true);
        tabel.getTableHeader().setPreferredSize(new Dimension(0, 36));
        tabel.getTableHeader().setReorderingAllowed(false);
        return tabel;
    }

    private DefaultTableModel modelTidakEdit(String... kolom) {
        return new DefaultTableModel(kolom, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private void pilihTabelInventaris() throws SQLException {
        tabelInventaris = "inventaris";
    }

    private boolean pastikanKoneksi() {
        if (conn != null) return true;
        tampilkanPesan(this,
            "Koneksi database tidak tersedia. Silakan login kembali.",
            "Database", JOptionPane.WARNING_MESSAGE);
        return false;
    }

    private boolean perluAdmin() {
        if (!isAdmin()) {
            tampilkanPesan(this,
                "Fitur ini hanya dapat digunakan Admin TU.",
                "Akses Ditolak", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        if (!pastikanKoneksi()) return false;
        try {
            pastikanAdminDatabase(conn, pengguna.id);
            return true;
        } catch (SQLException ex) {
            tampilkanKesalahan("Verifikasi hak akses Admin TU gagal", ex);
            return false;
        }
    }

    private boolean isAdmin() {
        return pengguna != null && isAdminRole(pengguna.role);
    }

    private static boolean isAdminRole(String role) {
        return ADMIN.equals(normalizeRole(role));
    }

    private void refreshInventaris() {
        refreshInventaris("");
    }

    private void refreshInventaris(String filter) {
        if (conn == null || modelBarang == null) return;
        modelBarang.setRowCount(0);
        String sql = "SELECT b.id_barang,b.kode_barang,b.nama_barang,b.kategori,b.jumlah,"
            + "b.kondisi,b.lokasi,CASE WHEN b.jumlah<=COALESCE(("
            + "SELECT SUM(p.jumlah) FROM peminjaman p WHERE p.id_barang=b.id_barang "
            + "AND p.status='Disetujui'),0) THEN 0 ELSE b.jumlah-COALESCE(("
            + "SELECT SUM(p.jumlah) FROM peminjaman p WHERE p.id_barang=b.id_barang "
            + "AND p.status='Disetujui'),0) END AS tersedia FROM " + tabelInventaris + " b "
            + "WHERE (?='' OR b.nama_barang LIKE ? OR b.kode_barang LIKE ?) "
            + "ORDER BY b.id_barang";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, filter);
            ps.setString(2, "%" + filter + "%");
            ps.setString(3, "%" + filter + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    modelBarang.addRow(new Object[]{rs.getLong("id_barang"),
                        rs.getString("kode_barang"), rs.getString("nama_barang"),
                        rs.getString("kategori"), rs.getInt("jumlah"),
                        rs.getString("kondisi"), rs.getString("lokasi"),
                        rs.getInt("tersedia")});
                }
            }
            refreshPilihanBarang();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat inventaris", ex);
        }
    }

    private boolean validasiBarang() {
        if (txtKode.getText().trim().isEmpty() || txtNama.getText().trim().isEmpty()
                || txtJumlah.getText().trim().isEmpty()) {
            tampilkanPesan(this,
                "Kode, nama, dan jumlah barang wajib diisi.");
            return false;
        }
        if (txtKode.getText().trim().length() > 80
                || txtNama.getText().trim().length() > 160
                || txtKategori.getText().trim().length() > 100
                || txtLokasi.getText().trim().length() > 120) {
            tampilkanPesan(this,
                "Panjang kode, nama, kategori, atau lokasi melebihi batas.");
            return false;
        }
        try {
            if (Integer.parseInt(txtJumlah.getText().trim()) < 0) {
                tampilkanPesan(this, "Jumlah tidak boleh negatif.");
                return false;
            }
        } catch (NumberFormatException ex) {
            tampilkanPesan(this, "Jumlah harus berupa angka.");
            return false;
        }
        return true;
    }

    private void tambahBarang() {
        if (!perluAdmin() || !validasiBarang()) return;
        String sql = "INSERT INTO " + tabelInventaris
            + " (kode_barang,nama_barang,kategori,jumlah,kondisi,lokasi) "
            + "VALUES (?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            isiParameterBarang(ps);
            ps.executeUpdate();
            refreshInventaris();
            bersihkanFormBarang();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal menambah barang", ex);
        }
    }

    private void ubahBarang() {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelBarang, modelBarang);
        if (row < 0) {
            tampilkanPesan(this, "Pilih barang yang akan diubah.");
            return;
        }
        if (!validasiBarang()) return;
        long barangId = Long.parseLong(
            String.valueOf(modelBarang.getValueAt(row, 0))
        );
        int jumlahBaru = Integer.parseInt(txtJumlah.getText().trim());
        try {
            simpanPerubahanInventaris(conn, pengguna.id, barangId,
                txtKode.getText().trim(), txtNama.getText().trim(),
                txtKategori.getText().trim(), jumlahBaru,
                String.valueOf(cmbKondisi.getSelectedItem()),
                txtLokasi.getText().trim());
            refreshInventaris();
            bersihkanFormBarang();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mengubah barang", ex);
        }
    }

    private static void simpanPerubahanInventaris(
            Connection koneksi, long adminId, long barangId, String kode,
            String nama, String kategori, int jumlah, String kondisi,
            String lokasi) throws SQLException {
        boolean autoCommit = koneksi.getAutoCommit();
        try {
            koneksi.setAutoCommit(false);
            pastikanAdminDatabase(koneksi, adminId);
            try (PreparedStatement lock = koneksi.prepareStatement(
                    "SELECT jumlah FROM inventaris WHERE id_barang=?"
                        + klausaKunciBaris(koneksi))) {
                lock.setLong(1, barangId);
                try (ResultSet result = lock.executeQuery()) {
                    if (!result.next()) throw new SQLException("Barang tidak ditemukan.");
                }
            }
            if (jumlah < jumlahStokDipinjam(koneksi, barangId)) {
                throw new SQLException(
                    "Jumlah tidak boleh lebih kecil dari barang yang sedang dipinjam.");
            }
            try (PreparedStatement update = koneksi.prepareStatement(
                    "UPDATE inventaris SET kode_barang=?,nama_barang=?,kategori=?,"
                        + "jumlah=?,kondisi=?,lokasi=? WHERE id_barang=?")) {
                update.setString(1, kode);
                update.setString(2, nama);
                update.setString(3, kategori);
                update.setInt(4, jumlah);
                update.setString(5, kondisi);
                update.setString(6, lokasi);
                update.setLong(7, barangId);
                if (update.executeUpdate() != 1) {
                    throw new SQLException("Barang tidak ditemukan.");
                }
            }
            koneksi.commit();
        } catch (SQLException ex) {
            try {
                koneksi.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            throw ex;
        } finally {
            koneksi.setAutoCommit(autoCommit);
        }
    }

    private void hapusBarang() {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelBarang, modelBarang);
        if (row < 0) {
            tampilkanPesan(this, "Pilih barang yang akan dihapus.");
            return;
        }
        if (!konfirmasiYa(this, "Konfirmasi Penghapusan",
                "Hapus barang yang dipilih?")) return;
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM " + tabelInventaris + " WHERE id_barang=?")) {
            ps.setLong(1, Long.parseLong(String.valueOf(modelBarang.getValueAt(row, 0))));
            ps.executeUpdate();
            refreshInventaris();
            bersihkanFormBarang();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal menghapus barang. Barang yang memiliki transaksi tidak dapat dihapus.", ex);
        }
    }

    private void isiParameterBarang(PreparedStatement ps) throws SQLException {
        ps.setString(1, txtKode.getText().trim());
        ps.setString(2, txtNama.getText().trim());
        ps.setString(3, txtKategori.getText().trim());
        ps.setInt(4, Integer.parseInt(txtJumlah.getText().trim()));
        ps.setString(5, String.valueOf(cmbKondisi.getSelectedItem()));
        ps.setString(6, txtLokasi.getText().trim());
    }

    private void bersihkanFormBarang() {
        if (txtKode == null) return;
        txtKode.setText("");
        txtNama.setText("");
        txtKategori.setText("");
        txtJumlah.setText("");
        cmbKondisi.setSelectedIndex(0);
        txtLokasi.setText("");
        tabelBarang.clearSelection();
    }

    private void refreshPilihanBarang() {
        if (modelBarang == null) return;
        List<ItemOption> pilihan = new ArrayList<>();
        for (int i = 0; i < modelBarang.getRowCount(); i++) {
            pilihan.add(new ItemOption(
                Long.parseLong(String.valueOf(modelBarang.getValueAt(i, 0))),
                String.valueOf(modelBarang.getValueAt(i, 2)),
                Integer.parseInt(String.valueOf(modelBarang.getValueAt(i, 7)))
            ));
        }
        setPilihan(cmbBarangPinjam, pilihan);
        setPilihan(cmbBarangRusak, pilihan);
        setPilihan(cmbBarangMasuk, pilihan);
        setPilihan(cmbBarangKeluar, pilihan);
    }

    private void setPilihan(JComboBox<ItemOption> combo, List<ItemOption> pilihan) {
        if (combo == null) return;
        ItemOption selected = (ItemOption) combo.getSelectedItem();
        combo.removeAllItems();
        for (ItemOption item : pilihan) combo.addItem(item);
        if (selected != null) {
            for (int i = 0; i < combo.getItemCount(); i++) {
                if (combo.getItemAt(i).id == selected.id) {
                    combo.setSelectedIndex(i);
                    break;
                }
            }
        }
    }

    private void catatBarangMasuk() {
        if (!perluAdmin()) return;
        ItemOption item = (ItemOption) cmbBarangMasuk.getSelectedItem();
        if (item == null) {
            tampilkanPesan(this, "Pilih barang yang akan dicatat masuk.");
            return;
        }
        try {
            simpanMutasiStok(conn, pengguna.id, item.id,
                ((Number) spJumlahMasuk.getValue()).intValue(),
                txtCatatanMasuk.getText().trim(), true);
            txtCatatanMasuk.setText("");
            refreshInventaris();
            refreshMutasiStok();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mencatat barang masuk", ex);
        }
    }

    private void catatBarangKeluar() {
        if (!perluAdmin()) return;
        ItemOption item = (ItemOption) cmbBarangKeluar.getSelectedItem();
        if (item == null) {
            tampilkanPesan(this, "Pilih barang yang akan dicatat keluar.");
            return;
        }
        try {
            simpanMutasiStok(conn, pengguna.id, item.id,
                ((Number) spJumlahKeluar.getValue()).intValue(),
                txtCatatanKeluar.getText().trim(), false);
            txtCatatanKeluar.setText("");
            refreshInventaris();
            refreshMutasiStok();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mencatat barang keluar", ex);
        }
    }

    private static void simpanMutasiStok(
            Connection koneksi, long adminId, long barangId, int jumlah,
            String catatan, boolean masuk) throws SQLException {
        if (jumlah <= 0) throw new SQLException("Jumlah mutasi harus lebih dari nol.");
        boolean autoCommit = koneksi.getAutoCommit();
        try {
            koneksi.setAutoCommit(false);
            pastikanAdminDatabase(koneksi, adminId);
            String ubahStok = masuk
                ? "UPDATE inventaris SET jumlah=jumlah+? WHERE id_barang=?"
                : "UPDATE inventaris SET jumlah=jumlah-? WHERE id_barang=? "
                    + "AND jumlah-?>=COALESCE((SELECT SUM(jumlah) FROM peminjaman "
                    + "WHERE id_barang=? AND status='Disetujui'),0)";
            try (PreparedStatement ps = koneksi.prepareStatement(ubahStok)) {
                ps.setInt(1, jumlah);
                ps.setLong(2, barangId);
                if (!masuk) {
                    ps.setInt(3, jumlah);
                    ps.setLong(4, barangId);
                }
                if (ps.executeUpdate() != 1) {
                    throw new SQLException(masuk
                        ? "Barang tidak ditemukan."
                        : "Stok keluar melebihi stok tersedia setelah memperhitungkan peminjaman.");
                }
            }

            String namaTabel = masuk ? "barang_masuk" : "barang_keluar";
            String namaKolomTanggal = masuk ? "tanggal_masuk" : "tanggal_keluar";
            String sql = "INSERT INTO " + namaTabel
                + " (id_barang,admin_id,jumlah," + namaKolomTanggal + ",catatan) "
                + "VALUES (?,?,?,CURRENT_TIMESTAMP,?)";
            try (PreparedStatement ps = koneksi.prepareStatement(sql)) {
                ps.setLong(1, barangId);
                ps.setLong(2, adminId);
                ps.setInt(3, jumlah);
                ps.setString(4, catatan);
                ps.executeUpdate();
            }
            koneksi.commit();
        } catch (SQLException ex) {
            try {
                koneksi.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            throw ex;
        } finally {
            koneksi.setAutoCommit(autoCommit);
        }
    }

    private static void pastikanAdminDatabase(Connection koneksi, long userId)
            throws SQLException {
        try (PreparedStatement ps = koneksi.prepareStatement(
                "SELECT `role` FROM users WHERE id_user=?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || !isAdminRole(rs.getString(1))) {
                    throw new SQLException("Operasi ini hanya dapat dilakukan Admin TU.");
                }
            }
        }
    }

    private void refreshMutasiStok() {
        if (!isAdmin() || conn == null || modelMutasi == null) return;
        modelMutasi.setRowCount(0);
        String sql = "SELECT jenis,kode_barang,nama_barang,jumlah,tanggal,nama_admin,catatan "
            + "FROM ("
            + "SELECT 'Masuk' AS jenis,b.kode_barang,b.nama_barang,m.jumlah,"
            + "m.tanggal_masuk AS tanggal,u.nama AS nama_admin,m.catatan "
            + "FROM barang_masuk m JOIN inventaris b ON b.id_barang=m.id_barang "
            + "JOIN users u ON u.id_user=m.admin_id "
            + "UNION ALL "
            + "SELECT 'Keluar',b.kode_barang,b.nama_barang,k.jumlah,"
            + "k.tanggal_keluar,u.nama,k.catatan "
            + "FROM barang_keluar k JOIN inventaris b ON b.id_barang=k.id_barang "
            + "JOIN users u ON u.id_user=k.admin_id"
            + ") mutasi ORDER BY tanggal DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                modelMutasi.addRow(new Object[]{rs.getString(1), rs.getString(2),
                    rs.getString(3), rs.getInt(4), rs.getTimestamp(5),
                    rs.getString(6), rs.getString(7)});
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat riwayat mutasi stok", ex);
        }
    }

    private void refreshMutasiMasuk() {
        if (!isAdmin() || conn == null || modelMutasiMasuk == null) return;
        modelMutasiMasuk.setRowCount(0);
        String sql = "SELECT 'Masuk',b.kode_barang,b.nama_barang,m.jumlah,"
            + "m.tanggal_masuk,u.nama,m.catatan "
            + "FROM barang_masuk m "
            + "JOIN inventaris b ON b.id_barang=m.id_barang "
            + "JOIN users u ON u.id_user=m.admin_id "
            + "ORDER BY m.tanggal_masuk DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                modelMutasiMasuk.addRow(new Object[]{rs.getString(1),
                    rs.getString(2), rs.getString(3), rs.getInt(4),
                    rs.getTimestamp(5), rs.getString(6), rs.getString(7)});
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat riwayat barang masuk", ex);
        }
    }

    private void refreshMutasiKeluar() {
        if (!isAdmin() || conn == null || modelMutasiKeluar == null) return;
        modelMutasiKeluar.setRowCount(0);
        String sql = "SELECT 'Keluar',b.kode_barang,b.nama_barang,k.jumlah,"
            + "k.tanggal_keluar,u.nama,k.catatan "
            + "FROM barang_keluar k "
            + "JOIN inventaris b ON b.id_barang=k.id_barang "
            + "JOIN users u ON u.id_user=k.admin_id "
            + "ORDER BY k.tanggal_keluar DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                modelMutasiKeluar.addRow(new Object[]{rs.getString(1),
                    rs.getString(2), rs.getString(3), rs.getInt(4),
                    rs.getTimestamp(5), rs.getString(6), rs.getString(7)});
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat riwayat barang keluar", ex);
        }
    }

    private void cetakLaporan(JTable tabel) {
        if (!perluAdmin()) return;
        try {
            tabel.print(JTable.PrintMode.FIT_WIDTH,
                new java.text.MessageFormat("Laporan Inventaris Ruang 3.09"),
                new java.text.MessageFormat("Halaman {0}"));
        } catch (PrinterException ex) {
            tampilkanKesalahan("Gagal mencetak laporan", ex);
        }
    }

    private void ajukanPeminjaman() {
        if (!pastikanKoneksi()) return;
        if (isAdmin() || pengguna == null) {
            tampilkanPesan(this,
                "Peminjaman hanya dapat diajukan Dosen atau Mahasiswa.",
                "Akses Ditolak", JOptionPane.WARNING_MESSAGE);
            return;
        }
        ItemOption item = (ItemOption) cmbBarangPinjam.getSelectedItem();
        int jumlah = ((Number) spJumlahPinjam.getValue()).intValue();
        if (item == null) {
            tampilkanPesan(this, "Pilih barang yang tersedia.");
            return;
        }
        if (jumlah > item.tersedia) {
            tampilkanPesan(this, "Jumlah melebihi ketersediaan (" + item.tersedia + ").");
            return;
        }
        try {
            simpanPengajuanPeminjaman(
                conn, pengguna.id, item.id, jumlah, txtCatatanPinjam.getText().trim()
            );
            txtCatatanPinjam.setText("");
            refreshPeminjaman();
            refreshInventaris();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mengajukan peminjaman", ex);
        }
    }

    private static void simpanPengajuanPeminjaman(
            Connection koneksi, long userId, long barangId, int jumlah, String catatan)
            throws SQLException {
        if (jumlah <= 0) throw new SQLException("Jumlah peminjaman harus lebih dari nol.");
        String sql = "INSERT INTO peminjaman (user_id,id_barang,jumlah,status,catatan) "
            + "SELECT ?,b.id_barang,?,'Menunggu',? FROM inventaris b "
            + "WHERE b.id_barang=? AND ?<=CASE WHEN b.jumlah<=COALESCE(("
            + "SELECT SUM(p.jumlah) FROM peminjaman p "
            + "WHERE p.id_barang=b.id_barang AND p.status='Disetujui'),0) THEN 0 "
            + "ELSE b.jumlah-COALESCE((SELECT SUM(p.jumlah) FROM peminjaman p "
            + "WHERE p.id_barang=b.id_barang AND p.status='Disetujui'),0) END "
            + "AND EXISTS (SELECT 1 FROM users u WHERE u.id_user=? "
            + "AND u.`role` IN ('DOSEN','MAHASISWA'))";
        try (PreparedStatement ps = koneksi.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setInt(2, jumlah);
            ps.setString(3, catatan);
            ps.setLong(4, barangId);
            ps.setInt(5, jumlah);
            ps.setLong(6, userId);
            if (ps.executeUpdate() != 1) {
                throw new SQLException(
                    "Barang tidak tersedia atau akun tidak berhak mengajukan peminjaman."
                );
            }
        }
    }

    private void refreshPeminjaman() {
        if (conn == null || modelPeminjaman == null) return;
        modelPeminjaman.setRowCount(0);
        String sql = "SELECT p.id_peminjaman,u.nama,u.`role`,b.nama_barang,p.jumlah,"
            + "p.tanggal_pengajuan,p.status,p.catatan,COALESCE(("
            + "SELECT pg.status FROM pengajuan_pengembalian pg "
            + "WHERE pg.peminjaman_id=p.id_peminjaman "
            + "ORDER BY pg.id_pengajuan DESC LIMIT 1),'Belum Diajukan'),"
            + "COALESCE(ua.nama,'—'),"
            + "CASE WHEN p.status='Selesai' THEN u.nama ELSE '—' END "
            + "AS status_pengembalian FROM peminjaman p "
            + "JOIN users u ON u.id_user=p.user_id "
            + "LEFT JOIN users ua ON ua.id_user=p.persetujuan_admin_id "
            + "LEFT JOIN " + tabelInventaris + " b ON b.id_barang=p.id_barang "
            + (isAdmin() ? "" : "WHERE p.user_id=? ")
            + "ORDER BY p.tanggal_pengajuan DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (!isAdmin()) ps.setLong(1, pengguna.id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    modelPeminjaman.addRow(new Object[]{rs.getLong(1), rs.getString(2),
                        labelRole(normalizeRole(rs.getString(3))), rs.getString(4),
                        rs.getInt(5), rs.getTimestamp(6), rs.getString(7),
                        rs.getString(8), rs.getString(9), rs.getString(10),
                        rs.getString(11)});
                }
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat data peminjaman", ex);
        }
        if (isAdmin()) refreshDaftarPengembalian();
    }

    private void ajukanPengembalian() {
        if (!pastikanKoneksi()) return;
        if (isAdmin() || pengguna == null) {
            tampilkanPesan(this,
                "Pengajuan pengembalian hanya dapat dilakukan Dosen atau Mahasiswa.",
                "Akses Ditolak", JOptionPane.WARNING_MESSAGE);
            return;
        }

        int row = barisTerpilih(tabelPeminjaman, modelPeminjaman);
        if (row < 0) {
            tampilkanPesan(this, "Pilih peminjaman yang akan dikembalikan.");
            return;
        }
        if (!"Disetujui".equals(modelPeminjaman.getValueAt(row, 6))) {
            tampilkanPesan(this,
                "Pengembalian hanya dapat diajukan untuk peminjaman yang disetujui.");
            return;
        }
        String statusPengembalian =
            String.valueOf(modelPeminjaman.getValueAt(row, 8));
        if ("Menunggu".equals(statusPengembalian)
                || "Selesai".equals(statusPengembalian)) {
            tampilkanPesan(this, "Pengajuan pengembalian sudah tercatat.");
            return;
        }

        long idPeminjaman = Long.parseLong(
            String.valueOf(modelPeminjaman.getValueAt(row, 0))
        );
        try {
            if (!simpanPengajuanPengembalian(conn, pengguna.id, idPeminjaman)) {
                tampilkanPesan(this,
                    "Peminjaman tidak lagi memenuhi syarat untuk pengembalian.");
                refreshPeminjaman();
                return;
            }
            refreshPeminjaman();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mengajukan pengembalian", ex);
        }
    }

    private void ubahStatusPengembalian(boolean setujui) {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelPeminjaman, modelPeminjaman);
        if (row < 0
                || !"Menunggu".equals(modelPeminjaman.getValueAt(row, 8))) {
            tampilkanPesan(this, "Pilih pengajuan pengembalian yang berstatus Menunggu.");
            return;
        }

        long idPeminjaman = Long.parseLong(
            String.valueOf(modelPeminjaman.getValueAt(row, 0))
        );
        if (!setujui) {
            try {
                if (!tolakPengajuanPengembalian(conn, pengguna.id, idPeminjaman)) {
                    tampilkanPesan(this,
                        "Pengajuan pengembalian sudah diproses oleh pengguna lain.");
                }
                refreshPeminjaman();
            } catch (SQLException ex) {
                tampilkanKesalahan("Gagal menolak pengajuan pengembalian", ex);
            }
            return;
        }

        String kondisi = pilihKondisiPengembalian();
        if (kondisi == null) return;
        selesaikanPengembalian(idPeminjaman, kondisi, true);
    }

    private static boolean simpanPengajuanPengembalian(
            Connection koneksi, long userId, long idPeminjaman) throws SQLException {
        boolean autoCommit = koneksi.getAutoCommit();
        try {
            koneksi.setAutoCommit(false);
            String sql = "INSERT INTO pengajuan_pengembalian "
                + "(peminjaman_id,user_id,status,pending_peminjaman_id) "
                + "SELECT p.id_peminjaman,p.user_id,'Menunggu',p.id_peminjaman "
                + "FROM peminjaman p "
                + "WHERE p.id_peminjaman=? AND p.user_id=? AND p.status='Disetujui' "
                + "AND EXISTS (SELECT 1 FROM users u WHERE u.id_user=p.user_id "
                + "AND u.`role` IN ('DOSEN','MAHASISWA')) "
                + "AND NOT EXISTS (SELECT 1 FROM pengajuan_pengembalian pg "
                + "WHERE pg.peminjaman_id=p.id_peminjaman AND pg.status='Menunggu') "
                + "AND NOT EXISTS (SELECT 1 FROM pengembalian k "
                + "WHERE k.peminjaman_id=p.id_peminjaman)";
            try (PreparedStatement ps = koneksi.prepareStatement(sql)) {
                ps.setLong(1, idPeminjaman);
                ps.setLong(2, userId);
                boolean inserted = ps.executeUpdate() == 1;
                koneksi.commit();
                return inserted;
            }
        } catch (SQLException ex) {
            try {
                koneksi.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            if (DatabaseMySQL.isDuplicateKeyViolation(ex)) return false;
            throw ex;
        } finally {
            koneksi.setAutoCommit(autoCommit);
        }
    }

    private static boolean tolakPengajuanPengembalian(
            Connection koneksi, long adminId, long idPeminjaman) throws SQLException {
        boolean autoCommit = koneksi.getAutoCommit();
        try {
            koneksi.setAutoCommit(false);
            pastikanAdminDatabase(koneksi, adminId);
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "UPDATE pengajuan_pengembalian SET status='Ditolak',"
                        + "pending_peminjaman_id=NULL,admin_id=?,"
                        + "tanggal_status=CURRENT_TIMESTAMP "
                        + "WHERE peminjaman_id=? AND status='Menunggu'")) {
                ps.setLong(1, adminId);
                ps.setLong(2, idPeminjaman);
                boolean updated = ps.executeUpdate() == 1;
                koneksi.commit();
                return updated;
            }
        } catch (SQLException ex) {
            try {
                koneksi.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            throw ex;
        } finally {
            koneksi.setAutoCommit(autoCommit);
        }
    }

    private void ubahStatusPeminjaman(String status) {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelPeminjaman, modelPeminjaman);
        if (row < 0) {
            tampilkanPesan(this, "Pilih pengajuan peminjaman.");
            return;
        }
        long id = Long.parseLong(String.valueOf(modelPeminjaman.getValueAt(row, 0)));
        if ("Disetujui".equals(status)) {
            setujuiPeminjaman(id);
            return;
        }
        try {
            pastikanAdminDatabase(conn, pengguna.id);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE peminjaman SET status='Ditolak',"
                        + "tanggal_status=CURRENT_TIMESTAMP "
                        + "WHERE id_peminjaman=? AND status='Menunggu'")) {
                ps.setLong(1, id);
                if (ps.executeUpdate() == 0) {
                    tampilkanPesan(this,
                        "Hanya pengajuan berstatus Menunggu yang dapat ditolak.");
                }
            }
            refreshPeminjaman();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal menolak peminjaman", ex);
        }
    }

    private void setujuiPeminjaman(int idPeminjaman) {
        if (!perluAdmin()) return;
        try {
            setujuiPeminjaman(conn, pengguna.id, idPeminjaman);
            refreshPeminjaman();
            refreshInventaris();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal menyetujui peminjaman", ex);
        }
    }

    private static void setujuiPeminjaman(
            Connection koneksi, long adminId, long idPeminjaman) throws SQLException {
        boolean autoCommit = koneksi.getAutoCommit();
        try {
            koneksi.setAutoCommit(false);
            pastikanAdminDatabase(koneksi, adminId);
            long barangId;
            int jumlahDiminta;
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT id_barang,jumlah FROM peminjaman "
                        + "WHERE id_peminjaman=? AND status='Menunggu'")) {
                ps.setLong(1, idPeminjaman);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("Pengajuan tidak lagi berstatus Menunggu.");
                    }
                    barangId = rs.getLong(1);
                    jumlahDiminta = rs.getInt(2);
                }
            }
            int total;
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT jumlah FROM inventaris WHERE id_barang=?"
                        + klausaKunciBaris(koneksi))) {
                ps.setLong(1, barangId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new SQLException("Barang tidak ditemukan.");
                    total = rs.getInt(1);
                }

            }
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT id_barang,jumlah FROM peminjaman "
                        + "WHERE id_peminjaman=? AND status='Menunggu'"
                        + klausaKunciBaris(koneksi))) {
                ps.setLong(1, idPeminjaman);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next() || rs.getLong(1) != barangId
                            || rs.getInt(2) != jumlahDiminta) {
                        throw new SQLException("Pengajuan tidak lagi berstatus Menunggu.");
                    }
                }
            }
            int terpakai;
            terpakai = jumlahStokDipinjam(koneksi, barangId);
            if (jumlahDiminta > total - terpakai) {
                throw new SQLException(
                    "Stok tersedia hanya " + Math.max(0, total - terpakai) + "."
                );
            }
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "UPDATE peminjaman SET status='Disetujui',persetujuan_admin_id=?,"
                        + "tanggal_status=CURRENT_TIMESTAMP "
                        + "WHERE id_peminjaman=? AND status='Menunggu'")) {
                ps.setLong(1, adminId);
                ps.setLong(2, idPeminjaman);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Status pengajuan berubah.");
                }
            }
            koneksi.commit();
        } catch (SQLException ex) {
            try {
                koneksi.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            throw ex;
        } finally {
            koneksi.setAutoCommit(autoCommit);
        }
    }

    private void catatPengembalian() {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelPeminjaman, modelPeminjaman);
        if (row < 0 || !"Disetujui".equals(modelPeminjaman.getValueAt(row, 6))) {
            tampilkanPesan(this, "Pilih peminjaman yang sudah disetujui dan belum dikembalikan.");
            return;
        }
        String kondisi = pilihKondisiPengembalian();
        if (kondisi == null) return;
        long id = Long.parseLong(String.valueOf(modelPeminjaman.getValueAt(row, 0)));
        try {
            simpanPengembalian(conn, pengguna.id, id, kondisi, false);
            refreshPeminjaman();
            refreshInventaris();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mencatat pengembalian", ex);
        }
    }

    private void selesaikanPengembalian(
            long idPeminjaman, String kondisi, boolean perluPengajuan) {
        if (!perluAdmin()) return;
        try {
            simpanPengembalian(
                conn, pengguna.id, idPeminjaman, kondisi, perluPengajuan
            );
            refreshPeminjaman();
            refreshInventaris();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memproses pengembalian", ex);
        }
    }

    private static void simpanPengembalian(
            Connection koneksi, long adminId, long idPeminjaman,
            String kondisi, boolean perluPengajuan) throws SQLException {
        boolean autoCommit = koneksi.getAutoCommit();
        try {
            koneksi.setAutoCommit(false);
            pastikanAdminDatabase(koneksi, adminId);
            long userId;
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT user_id FROM peminjaman "
                        + "WHERE id_peminjaman=? AND status='Disetujui'")) {
                ps.setLong(1, idPeminjaman);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException(
                            "Peminjaman tidak ditemukan atau belum berstatus Disetujui."
                        );
                    }
                    userId = rs.getLong(1);
                }
            }
            if (perluPengajuan) {
                try (PreparedStatement ps = koneksi.prepareStatement(
                        "SELECT 1 FROM pengajuan_pengembalian "
                            + "WHERE peminjaman_id=? AND user_id=? AND status='Menunggu'")) {
                    ps.setLong(1, idPeminjaman);
                    ps.setLong(2, userId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new SQLException(
                                "Tidak ada permintaan pengembalian yang menunggu."
                            );
                        }
                    }
                }
            }
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "INSERT INTO pengembalian (peminjaman_id,admin_id,kondisi) "
                        + "VALUES (?,?,?)")) {
                ps.setLong(1, idPeminjaman);
                ps.setLong(2, adminId);
                ps.setString(3, kondisi);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "UPDATE peminjaman SET status='Selesai',"
                        + "tanggal_status=CURRENT_TIMESTAMP "
                        + "WHERE id_peminjaman=? AND status='Disetujui'")) {
                ps.setLong(1, idPeminjaman);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Status peminjaman berubah.");
                }
            }
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "UPDATE pengajuan_pengembalian "
                        + "SET status='Selesai',pending_peminjaman_id=NULL,"
                        + "admin_id=?,tanggal_status=CURRENT_TIMESTAMP "
                        + "WHERE peminjaman_id=? AND status='Menunggu'")) {
                ps.setLong(1, adminId);
                ps.setLong(2, idPeminjaman);
                int updated = ps.executeUpdate();
                if (perluPengajuan && updated != 1) {
                    throw new SQLException("Status permintaan pengembalian berubah.");
                }
            }
            koneksi.commit();
        } catch (SQLException ex) {
            try {
                koneksi.rollback();
            } catch (SQLException rollbackError) {
                ex.addSuppressed(rollbackError);
            }
            throw ex;
        } finally {
            koneksi.setAutoCommit(autoCommit);
        }
    }

    private void laporkanKerusakan() {
        if (!pastikanKoneksi()) return;
        ItemOption item = (ItemOption) cmbBarangRusak.getSelectedItem();
        String deskripsi = txtDeskripsiRusak.getText().trim();
        if (item == null || deskripsi.isEmpty()) {
            tampilkanPesan(this, "Pilih barang dan isi deskripsi kerusakan.");
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO laporan_kerusakan (user_id,id_barang,deskripsi) VALUES (?,?,?)")) {
            ps.setLong(1, pengguna.id);
            ps.setLong(2, item.id);
            ps.setString(3, deskripsi);
            ps.executeUpdate();
            txtDeskripsiRusak.setText("");
            refreshKerusakan();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mengirim laporan kerusakan", ex);
        }
    }

    private void refreshKerusakan() {
        if (conn == null || modelKerusakan == null) return;
        modelKerusakan.setRowCount(0);
        String sql = "SELECT l.id_laporan,u.nama,b.nama_barang,l.deskripsi,"
            + "l.tanggal_laporan,l.status FROM laporan_kerusakan l "
            + "JOIN users u ON u.id_user=l.user_id "
            + "LEFT JOIN " + tabelInventaris + " b ON b.id_barang=l.id_barang "
            + (isAdmin() ? "" : "WHERE l.user_id=? ")
            + "ORDER BY l.tanggal_laporan DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (!isAdmin()) ps.setLong(1, pengguna.id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    modelKerusakan.addRow(new Object[]{rs.getLong(1), rs.getString(2),
                        rs.getString(3), rs.getString(4), rs.getTimestamp(5), rs.getString(6)});
                }
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat laporan kerusakan", ex);
        }
    }

    private void ubahStatusKerusakan() {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelKerusakan, modelKerusakan);
        if (row < 0) {
            tampilkanPesan(this, "Pilih laporan kerusakan.");
            return;
        }
        long id = Long.parseLong(String.valueOf(modelKerusakan.getValueAt(row, 0)));
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE laporan_kerusakan SET status=? WHERE id_laporan=?")) {
            ps.setString(1, String.valueOf(cmbStatusKerusakan.getSelectedItem()));
            ps.setLong(2, id);
            ps.executeUpdate();
            refreshKerusakan();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal mengubah status laporan", ex);
        }
    }

    private void tambahAkun() {
        if (!perluAdmin()) return;
        String username = txtUsername.getText().trim();
        String nama = txtNamaAkun.getText().trim();
        String identitas = txtIdentitasAkun.getText().trim();
        char[] password = txtPasswordAkun.getPassword();
        if (username.isEmpty() || nama.isEmpty() || password.length < 10) {
            tampilkanPesan(this,
                "Username, nama wajib diisi dan password minimal 10 karakter.");
            java.util.Arrays.fill(password, '\0');
            return;
        }
        try {
            String role = normalizeRole(String.valueOf(cmbRoleAkun.getSelectedItem()));
            if (ADMIN.equals(role)) {
                buatAkun(conn, pengguna.id, username, nama, password, role, identitas);
            } else {
                simpanDataRole(conn, pengguna.id, null, role, username, nama,
                    identitas, txtProgramStudiAkun.getText(),
                    txtFakultasAkun.getText(), txtAngkatanAkun.getText(), password);
            }
            txtUsername.setText("");
            txtNamaAkun.setText("");
            txtIdentitasAkun.setText("");
            txtProgramStudiAkun.setText("");
            txtFakultasAkun.setText("");
            txtAngkatanAkun.setText("");
            txtPasswordAkun.setText("");
            refreshAkun();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal membuat akun. Pastikan username belum digunakan.", ex);
        } finally {
            java.util.Arrays.fill(password, '\0');
        }
    }

    private void hapusAkun() {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelAkun, modelAkun);
        if (row < 0) {
            tampilkanPesan(this, "Pilih akun yang akan dihapus.");
            return;
        }
        long id = Long.parseLong(String.valueOf(modelAkun.getValueAt(row, 0)));
        if (id == pengguna.id) {
            tampilkanPesan(this, "Akun yang sedang digunakan tidak dapat dihapus.");
            return;
        }
        if (!konfirmasiYa(this, "Konfirmasi Penghapusan",
                "Hapus akun terpilih?")) return;
        try {
            pastikanAdminDatabase(conn, pengguna.id);
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM users WHERE id_user=?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            refreshAkun();
        } catch (SQLException ex) {
            tampilkanKesalahan("Akun tidak dapat dihapus karena masih memiliki riwayat transaksi.", ex);
        }
    }

    private void muatAkunTerpilih() {
        int row = barisTerpilih(tabelAkun, modelAkun);
        if (row < 0) return;
        txtUsername.setText(String.valueOf(modelAkun.getValueAt(row, 1)));
        txtNamaAkun.setText(String.valueOf(modelAkun.getValueAt(row, 2)));
        String role = normalizeRole(String.valueOf(modelAkun.getValueAt(row, 3)));
        cmbRoleAkun.setSelectedItem(role);
        txtIdentitasAkun.setText(
            String.valueOf(modelAkun.getValueAt(row, 4))
        );
        txtProgramStudiAkun.setText(String.valueOf(modelAkun.getValueAt(row, 5)));
        txtFakultasAkun.setText(String.valueOf(modelAkun.getValueAt(row, 6)));
        txtAngkatanAkun.setText(String.valueOf(modelAkun.getValueAt(row, 7)));
        txtPasswordAkun.setText("");
    }

    private void perbaruiAkun() {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelAkun, modelAkun);
        if (row < 0) {
            tampilkanPesan(this, "Pilih akun yang akan diperbarui.");
            return;
        }
        String username = txtUsername.getText().trim();
        String nama = txtNamaAkun.getText().trim();
        String identitas = txtIdentitasAkun.getText().trim();
        String role = normalizeRole(String.valueOf(cmbRoleAkun.getSelectedItem()));
        char[] password = txtPasswordAkun.getPassword();
        long id = Long.parseLong(String.valueOf(modelAkun.getValueAt(row, 0)));
        if (username.isEmpty() || nama.isEmpty()
                || (password.length > 0 && password.length < 10)) {
            tampilkanPesan(this,
                "Username dan nama wajib diisi; password baru minimal 10 karakter.");
            java.util.Arrays.fill(password, '\0');
            return;
        }
        if (id == pengguna.id && !role.equals(pengguna.role)) {
            tampilkanPesan(this,
                "Role akun Admin TU yang sedang digunakan tidak dapat diubah.");
            java.util.Arrays.fill(password, '\0');
            return;
        }
        try {
            if (ADMIN.equals(role)) {
                perbaruiAkun(conn, pengguna.id, id, username, nama, role,
                    identitas, password);
            } else {
                simpanDataRole(conn, pengguna.id, id, role, username, nama,
                    identitas, txtProgramStudiAkun.getText(),
                    txtFakultasAkun.getText(), txtAngkatanAkun.getText(), password);
            }
            if (id == pengguna.id) {
                pengguna.username = username;
                pengguna.nama = nama;
                labelPenggunaAktif.setText(nama + " (" + labelRole(pengguna.role) + ")");
                perbaruiSapaan();
            }
            txtIdentitasAkun.setText("");
            txtProgramStudiAkun.setText("");
            txtFakultasAkun.setText("");
            txtAngkatanAkun.setText("");
            txtPasswordAkun.setText("");
            refreshAkun();
        } catch (Exception ex) {
            tampilkanKesalahan("Gagal memperbarui akun. Pastikan username belum digunakan.", ex);
        } finally {
            java.util.Arrays.fill(password, '\0');
        }
    }

    private void refreshAkun() {
        if (!isAdmin() || conn == null || modelAkun == null) return;
        modelAkun.setRowCount(0);
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                 "SELECT u.id_user,u.username,u.nama,u.`role`,"
                     + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.nidn,'') "
                     + "WHEN 'MAHASISWA' THEN COALESCE(NULLIF(m.nim,''),m.nrp,'') "
                     + "ELSE '' END AS identitas,"
                     + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.program_studi,'') "
                     + "ELSE COALESCE(m.program_studi,'') END,"
                     + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.fakultas,'') "
                     + "ELSE COALESCE(m.fakultas,'') END,COALESCE(m.angkatan,''),"
                     + "u.dibuat FROM users u "
                     + "LEFT JOIN dosen d ON d.user_id=u.id_user "
                     + "LEFT JOIN mahasiswa m ON m.user_id=u.id_user "
                     + "ORDER BY u.id_user")) {
            while (rs.next()) {
                modelAkun.addRow(new Object[]{rs.getLong(1), rs.getString(2),
                    rs.getString(3), labelRole(normalizeRole(rs.getString(4))),
                    rs.getString(5), rs.getString(6), rs.getString(7),
                    rs.getString(8), rs.getTimestamp(9)});
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat akun pengguna", ex);
        }
        refreshDataRole(DOSEN, modelDataDosen);
        refreshDataRole(MAHASISWA, modelDataMahasiswa);
    }

    private void refreshDataRole(String role, DefaultTableModel model) {
        if (!isAdmin() || conn == null || model == null) return;
        muatDataRole(role, "", model);
    }

    private void muatDataRole(
            String role, String filter, DefaultTableModel model) {
        if (!isAdmin() || conn == null || model == null) return;
        model.setRowCount(0);
        String sql = "SELECT u.id_user,"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.nidn,'') "
            + "WHEN 'MAHASISWA' THEN COALESCE(NULLIF(m.nim,''),m.nrp,'') ELSE '' END,"
            + "u.nama,"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.program_studi,'') "
            + "ELSE COALESCE(m.program_studi,'') END,"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.fakultas,'') "
            + "ELSE COALESCE(m.fakultas,'') END,"
            + "COALESCE(m.angkatan,''),u.username FROM users u "
            + "LEFT JOIN dosen d ON d.user_id=u.id_user "
            + "LEFT JOIN mahasiswa m ON m.user_id=u.id_user "
            + "WHERE u.`role`=? AND (?='' OR u.username LIKE ? OR u.nama LIKE ? "
            + "OR d.nidn LIKE ? OR m.nim LIKE ? OR m.nrp LIKE ? "
            + "OR d.program_studi LIKE ? OR m.program_studi LIKE ? "
            + "OR d.fakultas LIKE ? OR m.fakultas LIKE ? OR m.angkatan LIKE ?) "
            + "ORDER BY u.nama";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, role);
            String query = filter == null ? "" : filter.trim();
            ps.setString(2, query);
            for (int parameter = 3; parameter <= 12; parameter++) {
                ps.setString(parameter, "%" + query + "%");
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    model.addRow(new Object[]{rs.getLong(1), rs.getString(2),
                        rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), rs.getString(7)});
                }
            }
        } catch (SQLException ex) {
            tampilkanKesalahan(
                "Gagal memuat data " + labelRole(role), ex);
        }
    }

    private void refreshDaftarPengembalian() {
        if (!isAdmin() || conn == null || modelPengembalian == null) return;
        modelPengembalian.setRowCount(0);
        String sql = "SELECT p.id_peminjaman,u.nama,b.nama_barang,p.jumlah,p.status,"
            + "pg.status,pg.tanggal_pengajuan,COALESCE(a.nama,'—') "
            + "FROM pengajuan_pengembalian pg "
            + "JOIN peminjaman p ON p.id_peminjaman=pg.peminjaman_id "
            + "JOIN users u ON u.id_user=p.user_id "
            + "JOIN inventaris b ON b.id_barang=p.id_barang "
            + "LEFT JOIN users a ON a.id_user=pg.admin_id "
            + "ORDER BY pg.id_pengajuan DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                modelPengembalian.addRow(new Object[]{rs.getLong(1), rs.getString(2),
                    rs.getString(3), rs.getInt(4), rs.getString(5), rs.getString(6),
                    rs.getTimestamp(7), rs.getString(8)});
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat permintaan pengembalian", ex);
        }
    }

    private void prosesPengembalianAdmin(boolean setujui) {
        if (!perluAdmin()) return;
        int row = barisTerpilih(tabelPengembalian, modelPengembalian);
        if (row < 0
                || !"Menunggu".equals(modelPengembalian.getValueAt(row, 5))) {
            tampilkanPesan(this,
                "Pilih pengajuan pengembalian yang berstatus Menunggu.");
            return;
        }
        long id = Long.parseLong(
            String.valueOf(modelPengembalian.getValueAt(row, 0)));
        if (setujui) {
            String kondisi = pilihKondisiPengembalian();
            if (kondisi == null) return;
            selesaikanPengembalian(id, kondisi, true);
        } else {
            try {
                if (!tolakPengajuanPengembalian(conn, pengguna.id, id)) {
                    tampilkanPesan(this,
                        "Pengajuan pengembalian sudah diproses oleh pengguna lain.");
                }
                refreshPeminjaman();
            } catch (SQLException ex) {
                tampilkanKesalahan("Gagal menolak pengajuan pengembalian", ex);
            }
        }
    }

    private void refreshProfilSaya() {
        if (conn == null || pengguna == null || txtProfilUsername == null) return;
        String sql = "SELECT u.username,u.nama,u.`role`,"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.nidn,'') "
            + "WHEN 'MAHASISWA' THEN COALESCE(NULLIF(m.nim,''),m.nrp,'') ELSE '' END,"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.program_studi,'') "
            + "ELSE COALESCE(m.program_studi,'') END,"
            + "CASE u.`role` WHEN 'DOSEN' THEN COALESCE(d.fakultas,'') "
            + "ELSE COALESCE(m.fakultas,'') END,COALESCE(m.angkatan,'') "
            + "FROM users u LEFT JOIN dosen d ON d.user_id=u.id_user "
            + "LEFT JOIN mahasiswa m ON m.user_id=u.id_user WHERE u.id_user=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, pengguna.id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()
                        || !pengguna.role.equals(normalizeRole(rs.getString(3)))) {
                    throw new SQLException(
                        "Role akun berubah atau akun tidak ditemukan. Silakan login kembali.");
                }
                txtProfilUsername.setText(rs.getString(1));
                txtProfilNama.setText(rs.getString(2));
                if (txtProfilIdentitas != null) {
                    txtProfilIdentitas.setText(rs.getString(4));
                    txtProfilProgramStudi.setText(rs.getString(5));
                    txtProfilFakultas.setText(rs.getString(6));
                    if (txtProfilAngkatan != null) {
                        txtProfilAngkatan.setText(rs.getString(7));
                    }
                    labelIdentitasProfil.setText(
                        DOSEN.equals(pengguna.role) ? "NIDN" : "NIM");
                }
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal memuat profil pengguna", ex);
        }
    }

    private void simpanProfilSaya() {
        if (!pastikanKoneksi()) return;
        String username = txtProfilUsername.getText().trim();
        String nama = txtProfilNama.getText().trim();
        String identitas = txtProfilIdentitas == null
            ? "" : txtProfilIdentitas.getText().trim();
        String programStudi = txtProfilProgramStudi == null
            ? "" : txtProfilProgramStudi.getText().trim();
        String fakultas = txtProfilFakultas == null
            ? "" : txtProfilFakultas.getText().trim();
        String angkatan = txtProfilAngkatan == null
            ? "" : txtProfilAngkatan.getText().trim();
        char[] password = txtProfilPassword.getPassword();
        if (username.isEmpty() || nama.isEmpty()
                || (!isAdmin() && (identitas.isEmpty() || programStudi.isEmpty()
                    || fakultas.isEmpty()
                    || (MAHASISWA.equals(pengguna.role) && angkatan.isEmpty())))
                || (password.length > 0 && password.length < 10)) {
            java.util.Arrays.fill(password, '\0');
            tampilkanPesan(this,
                "Username dan nama wajib diisi; password baru minimal 10 karakter.");
            return;
        }
        try {
            perbaruiProfil(conn, pengguna, username, nama, identitas,
                programStudi, fakultas, angkatan, password);
            pengguna.username = username;
            pengguna.nama = nama;
            labelPenggunaAktif.setText(nama + " (" + labelRole(pengguna.role) + ")");
            perbaruiSapaan();
            refreshProfilSaya();
            tampilkanPesan(this, "Profil berhasil diperbarui.");
        } catch (SQLException ex) {
            tampilkanKesalahan(
                "Gagal menyimpan profil. Pastikan username belum digunakan.", ex);
        } finally {
            java.util.Arrays.fill(password, '\0');
        }
    }

    private void refreshLaporan() {
        if (!isAdmin() || conn == null || modelLaporan == null) return;
        modelLaporan.setRowCount(0);
        String[] queries = {
            "SELECT kategori,COUNT(*),COALESCE(SUM(jumlah),0) FROM " + tabelInventaris + " GROUP BY kategori ORDER BY kategori",
            "SELECT kondisi,COUNT(*),COALESCE(SUM(jumlah),0) FROM " + tabelInventaris + " GROUP BY kondisi ORDER BY kondisi",
            "SELECT status,COUNT(*),COALESCE(SUM(jumlah),0) FROM peminjaman GROUP BY status ORDER BY status",
            "SELECT u.`role`,COUNT(*),COALESCE(SUM(p.jumlah),0) "
                + "FROM peminjaman p JOIN users u ON u.id_user=p.user_id "
                + "GROUP BY u.`role` ORDER BY u.`role`",
            "SELECT 'Barang Masuk',COUNT(*),COALESCE(SUM(jumlah),0) FROM barang_masuk",
            "SELECT 'Barang Keluar',COUNT(*),COALESCE(SUM(jumlah),0) FROM barang_keluar"
        };
        String[] labels = {
            "Kategori", "Kondisi", "Peminjaman per Status", "Peminjaman per Role",
            "Mutasi Stok", "Mutasi Stok"
        };
        try {
            for (int i = 0; i < queries.length; i++) {
                try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(queries[i])) {
                    while (rs.next()) {
                        modelLaporan.addRow(new Object[]{labels[i] + " - " + rs.getString(1),
                            (i < 2 ? "Jenis barang: "
                                : i < 4 ? "Transaksi peminjaman: "
                                : "Transaksi mutasi: ") + rs.getInt(2),
                            rs.getInt(3)});
                    }
                }
            }
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal membuat laporan inventaris dan peminjaman", ex);
        }
    }

    private int barisTerpilih(JTable tabel, DefaultTableModel model) {
        if (tabel == null || model == null || tabel.getSelectedRow() < 0) return -1;
        return tabel.convertRowIndexToModel(tabel.getSelectedRow());
    }

    private static void buatAkun(Connection koneksi, String username, String nama,
                                 char[] password, String role) throws SQLException {
        buatAkunInternal(koneksi, null, username, nama, password, role, "");
    }

    private static void buatAkun(Connection koneksi, long adminId, String username,
                                 String nama, char[] password, String role,
                                 String identitas)
            throws SQLException {
        buatAkunInternal(
            koneksi, adminId, username, nama, password, role, identitas);
    }

    private static void buatAkunInternal(
            Connection koneksi, Long adminId, String username, String nama,
            char[] password, String role, String identitas) throws SQLException {
        String hash;
        try {
            hash = hashPassword(password);
        } catch (Exception ex) {
            throw new SQLException("Tidak dapat mengamankan password.", ex);
        }
        String roleNormal = normalizeRole(role);
        boolean kelolaTransaksi = koneksi.getAutoCommit();
        try {
            if (kelolaTransaksi) koneksi.setAutoCommit(false);
            if (adminId == null) {
                if (!ADMIN.equals(roleNormal)) {
                    throw new SQLException(
                        "Setup awal hanya boleh membuat akun Admin TU.");
                }
                if (adminTersedia(koneksi)) {
                    throw new SQLException("Akun Admin TU sudah tersedia.");
                }
            } else {
                pastikanAdminDatabase(koneksi, adminId);
            }
            long userId;
            String sql = "INSERT INTO users (username,nama,password_hash,password_salt,`role`) "
                + "VALUES (?,?,?,?,?)";
            try (PreparedStatement ps = koneksi.prepareStatement(sql)) {
                ps.setString(1, username);
                ps.setString(2, nama);
                ps.setString(3, hash);
                ps.setNull(4, Types.VARCHAR);
                ps.setString(5, roleNormal);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Penyimpanan akun tidak berhasil.");
                }
            }
            try (PreparedStatement ps = koneksi.prepareStatement(
                    "SELECT id_user FROM users WHERE username=?")) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new SQLException("Akun yang baru dibuat tidak ditemukan.");
                    userId = rs.getLong(1);
                }
            }
            simpanIdentitasAkun(koneksi, userId, roleNormal, identitas);
            if (kelolaTransaksi) koneksi.commit();
        } catch (SQLException ex) {
            if (kelolaTransaksi) {
                try {
                    koneksi.rollback();
                } catch (SQLException rollbackError) {
                    ex.addSuppressed(rollbackError);
                }
            }
            throw ex;
        } finally {
            if (kelolaTransaksi) koneksi.setAutoCommit(true);
        }
    }

    private static void perbaruiAkun(
            Connection koneksi, long adminId, long targetId, String username,
            String nama, String role, String identitas, char[] password)
            throws SQLException {
        String roleNormal = normalizeRole(role);
        if (adminId == targetId && !ADMIN.equals(roleNormal)) {
            throw new SQLException("Role akun Admin TU yang sedang digunakan tidak dapat diubah.");
        }
        String hash = password.length == 0 ? null : hashPassword(password);
        boolean kelolaTransaksi = koneksi.getAutoCommit();
        try {
            if (kelolaTransaksi) koneksi.setAutoCommit(false);
            pastikanAdminDatabase(koneksi, adminId);
            String sql = password.length == 0
                ? "UPDATE users SET username=?,nama=?,`role`=? WHERE id_user=?"
                : "UPDATE users SET username=?,nama=?,`role`=?,password_hash=?,"
                    + "password_salt=NULL WHERE id_user=?";
            try (PreparedStatement ps = koneksi.prepareStatement(sql)) {
                ps.setString(1, username);
                ps.setString(2, nama);
                ps.setString(3, roleNormal);
                if (password.length == 0) {
                    ps.setLong(4, targetId);
                } else {
                    ps.setString(4, hash);
                    ps.setLong(5, targetId);
                }
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Akun yang akan diperbarui tidak ditemukan.");
                }
            }
            simpanIdentitasAkun(koneksi, targetId, roleNormal, identitas);
            if (kelolaTransaksi) koneksi.commit();
        } catch (SQLException ex) {
            if (kelolaTransaksi) {
                try {
                    koneksi.rollback();
                } catch (SQLException rollbackError) {
                    ex.addSuppressed(rollbackError);
                }
            }
            throw ex;
        } finally {
            if (kelolaTransaksi) koneksi.setAutoCommit(true);
        }
    }

    private static void simpanDataRole(
            Connection koneksi, long adminId, Long targetId, String role,
            String username, String nama, String identitas, String programStudi,
            String fakultas, String angkatan, char[] password) throws SQLException {
        String roleNormal = normalizeRole(role);
        String user = username == null ? "" : username.trim();
        String namaLengkap = nama == null ? "" : nama.trim();
        String nomorIdentitas = identitas == null ? "" : identitas.trim();
        String prodi = programStudi == null ? "" : programStudi.trim();
        String namaFakultas = fakultas == null ? "" : fakultas.trim();
        String tahunAngkatan = angkatan == null ? "" : angkatan.trim();
        if (!(DOSEN.equals(roleNormal) || MAHASISWA.equals(roleNormal))) {
            throw new SQLException("Data hanya dapat disimpan untuk role Dosen atau Mahasiswa.");
        }
        if (user.isEmpty() || namaLengkap.isEmpty() || nomorIdentitas.isEmpty()
                || prodi.isEmpty() || namaFakultas.isEmpty()
                || (MAHASISWA.equals(roleNormal) && tahunAngkatan.isEmpty())
                || password == null || (targetId == null && password.length < 10)
                || (password.length > 0 && password.length < 10)) {
            throw new SQLException(
                "Identitas, nama, program studi, fakultas, angkatan Mahasiswa, "
                    + "username, dan password baru wajib valid.");
        }

        boolean kelolaTransaksi = koneksi.getAutoCommit();
        try {
            if (kelolaTransaksi) koneksi.setAutoCommit(false);
            pastikanAdminDatabase(koneksi, adminId);
            long userId;
            if (targetId == null) {
                buatAkunInternal(koneksi, adminId, user, namaLengkap, password,
                    roleNormal, nomorIdentitas);
                try (PreparedStatement query = koneksi.prepareStatement(
                        "SELECT id_user FROM users WHERE username=?")) {
                    query.setString(1, user);
                    try (ResultSet result = query.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("Akun yang baru dibuat tidak ditemukan.");
                        }
                        userId = result.getLong(1);
                    }
                }
            } else {
                userId = targetId;
                perbaruiAkun(koneksi, adminId, userId, user, namaLengkap,
                    roleNormal, nomorIdentitas, password);
            }
            simpanDetailRole(koneksi, userId, roleNormal, nomorIdentitas,
                prodi, namaFakultas, tahunAngkatan);
            if (kelolaTransaksi) koneksi.commit();
        } catch (SQLException ex) {
            if (kelolaTransaksi) {
                try {
                    koneksi.rollback();
                } catch (SQLException rollbackError) {
                    ex.addSuppressed(rollbackError);
                }
            }
            throw ex;
        } finally {
            if (kelolaTransaksi) koneksi.setAutoCommit(true);
        }
    }

    private static void simpanDetailRole(
            Connection koneksi, long userId, String role, String identitas,
            String programStudi, String fakultas, String angkatan)
            throws SQLException {
        if (DOSEN.equals(role)) {
            String sql = adaProfil(koneksi, "dosen", userId)
                ? "UPDATE dosen SET nidn=?,program_studi=?,fakultas=? WHERE user_id=?"
                : "INSERT INTO dosen(nidn,program_studi,fakultas,user_id) VALUES(?,?,?,?)";
            try (PreparedStatement statement = koneksi.prepareStatement(sql)) {
                statement.setString(1, identitas);
                statement.setString(2, programStudi);
                statement.setString(3, fakultas);
                statement.setLong(4, userId);
                statement.executeUpdate();
            }
        } else if (MAHASISWA.equals(role)) {
            String sql = adaProfil(koneksi, "mahasiswa", userId)
                ? "UPDATE mahasiswa SET nrp=?,nim=?,program_studi=?,fakultas=?,"
                    + "angkatan=? WHERE user_id=?"
                : "INSERT INTO mahasiswa(nrp,nim,program_studi,fakultas,angkatan,user_id) "
                    + "VALUES(?,?,?,?,?,?)";
            try (PreparedStatement statement = koneksi.prepareStatement(sql)) {
                statement.setString(1, identitas);
                statement.setString(2, identitas);
                statement.setString(3, programStudi);
                statement.setString(4, fakultas);
                statement.setString(5, angkatan);
                statement.setLong(6, userId);
                statement.executeUpdate();
            }
        } else {
            throw new SQLException("Role profil tidak valid.");
        }
    }

    private static boolean adaProfil(
            Connection koneksi, String tabel, long userId) throws SQLException {
        if (!"dosen".equals(tabel) && !"mahasiswa".equals(tabel)) {
            throw new SQLException("Jenis profil tidak valid.");
        }
        try (PreparedStatement statement = koneksi.prepareStatement(
                "SELECT 1 FROM " + tabel + " WHERE user_id=?")) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static void perbaruiProfil(
            Connection koneksi, User sesi, String username, String nama,
            String identitas, String programStudi, String fakultas,
            String angkatan, char[] password) throws SQLException {
        if (sesi == null || username == null || username.trim().isEmpty()
                || nama == null || nama.trim().isEmpty()
                || (!(ADMIN.equals(sesi.role))
                    && (identitas == null || identitas.trim().isEmpty()
                        || programStudi == null || programStudi.trim().isEmpty()
                        || fakultas == null || fakultas.trim().isEmpty()
                        || (MAHASISWA.equals(sesi.role)
                            && (angkatan == null || angkatan.trim().isEmpty()))))
                || password == null || (password.length > 0 && password.length < 10)) {
            throw new SQLException("Data profil tidak lengkap atau tidak valid.");
        }

        String roleDatabase;
        try (PreparedStatement ps = koneksi.prepareStatement(
                "SELECT `role` FROM users WHERE id_user=?")) {
            ps.setLong(1, sesi.id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Akun pengguna tidak ditemukan.");
                roleDatabase = normalizeRole(rs.getString(1));
            }
        }
        if (!roleDatabase.equals(sesi.role)
                || !(ADMIN.equals(roleDatabase) || DOSEN.equals(roleDatabase)
                    || MAHASISWA.equals(roleDatabase))) {
            throw new SQLException(
                "Pengguna hanya dapat mengubah profil akunnya sendiri.");
        }

        String hash = null;
        if (password.length > 0) {
            try {
                hash = hashPassword(password);
            } catch (RuntimeException ex) {
                throw new SQLException("Password baru tidak dapat diamankan.", ex);
            }
        }

        boolean kelolaTransaksi = koneksi.getAutoCommit();
        try {
            if (kelolaTransaksi) koneksi.setAutoCommit(false);
            String sql = hash == null
                ? "UPDATE users SET username=?,nama=? WHERE id_user=? AND `role`=?"
                : "UPDATE users SET username=?,nama=?,password_hash=?,"
                    + "password_salt=NULL WHERE id_user=? AND `role`=?";
            try (PreparedStatement ps = koneksi.prepareStatement(sql)) {
                ps.setString(1, username.trim());
                ps.setString(2, nama.trim());
                if (hash == null) {
                    ps.setLong(3, sesi.id);
                    ps.setString(4, roleDatabase);
                } else {
                    ps.setString(3, hash);
                    ps.setLong(4, sesi.id);
                    ps.setString(5, roleDatabase);
                }
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Profil tidak dapat diperbarui.");
                }
            }
            simpanIdentitasAkun(koneksi, sesi.id, roleDatabase, identitas);
            if (!ADMIN.equals(roleDatabase)) {
                simpanDetailRole(koneksi, sesi.id, roleDatabase, identitas.trim(),
                    programStudi.trim(), fakultas.trim(),
                    angkatan == null ? "" : angkatan.trim());
            }
            if (kelolaTransaksi) koneksi.commit();
        } catch (SQLException ex) {
            if (kelolaTransaksi) {
                try {
                    koneksi.rollback();
                } catch (SQLException rollbackError) {
                    ex.addSuppressed(rollbackError);
                }
            }
            throw ex;
        } finally {
            if (kelolaTransaksi) koneksi.setAutoCommit(true);
        }
    }

    private static void simpanIdentitasAkun(
            Connection koneksi, long userId, String role, String identitas)
            throws SQLException {
        String nilai = identitas == null ? "" : identitas.trim();
        if (DOSEN.equals(role)) {
            try (PreparedStatement hapus = koneksi.prepareStatement(
                    "DELETE FROM mahasiswa WHERE user_id=?")) {
                hapus.setLong(1, userId);
                hapus.executeUpdate();
            }
            String sql = adaProfil(koneksi, "dosen", userId)
                ? "UPDATE dosen SET nidn=? WHERE user_id=?"
                : "INSERT INTO dosen(nidn,user_id) VALUES (?,?)";
            try (PreparedStatement simpan = koneksi.prepareStatement(sql)) {
                simpan.setString(1, nilai);
                simpan.setLong(2, userId);
                simpan.executeUpdate();
            }
        } else if (MAHASISWA.equals(role)) {
            try (PreparedStatement hapus = koneksi.prepareStatement(
                    "DELETE FROM dosen WHERE user_id=?")) {
                hapus.setLong(1, userId);
                hapus.executeUpdate();
            }
            String sql = adaProfil(koneksi, "mahasiswa", userId)
                ? "UPDATE mahasiswa SET nrp=?,nim=? WHERE user_id=?"
                : "INSERT INTO mahasiswa(nrp,nim,user_id) VALUES (?,?,?)";
            try (PreparedStatement simpan = koneksi.prepareStatement(sql)) {
                simpan.setString(1, nilai);
                simpan.setString(2, nilai);
                simpan.setLong(3, userId);
                simpan.executeUpdate();
            }
        } else {
            try (PreparedStatement hapus = koneksi.prepareStatement(
                    "DELETE FROM dosen WHERE user_id=?")) {
                hapus.setLong(1, userId);
                hapus.executeUpdate();
            }
            try (PreparedStatement hapus = koneksi.prepareStatement(
                    "DELETE FROM mahasiswa WHERE user_id=?")) {
                hapus.setLong(1, userId);
                hapus.executeUpdate();
            }
        }
    }

    private static String hashPassword(char[] password) {
        return BCrypt.hashpw(new String(password), BCrypt.gensalt(12));
    }

    private static String hashPasswordLama(char[] password, String saltHex) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, fromHex(saltHex), ITERASI_HASH, 256);
        try {
            return toHex(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).getEncoded());
        } finally {
            spec.clearPassword();
        }
    }

    private static boolean verifikasiPassword(char[] password, String salt, String hash)
            throws Exception {
        if (hash == null) return false;
        if (hash.startsWith("$2")) {
            return BCrypt.checkpw(new String(password), hash);
        }
        if (salt == null) return false;
        byte[] aktual = fromHex(hashPasswordLama(password, salt));
        byte[] tersimpan = fromHex(hash);
        return MessageDigest.isEqual(aktual, tersimpan);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder hasil = new StringBuilder(bytes.length * 2);
        for (byte nilai : bytes) hasil.append(String.format("%02x", nilai & 0xff));
        return hasil.toString();
    }

    private static byte[] fromHex(String teks) {
        if (teks == null || teks.length() % 2 != 0) throw new IllegalArgumentException("Data hash tidak valid.");
        byte[] hasil = new byte[teks.length() / 2];
        for (int i = 0; i < hasil.length; i++) {
            hasil[i] = (byte) Integer.parseInt(teks.substring(i * 2, i * 2 + 2), 16);
        }
        return hasil;
    }

    private static String normalizeRole(String role) {
        if (role == null) return "";
        String nilai = role.trim().toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
        if ("ADMIN".equals(nilai) || "ADMIN_TU".equals(nilai)) return ADMIN;
        if ("DOSEN".equals(nilai)) return DOSEN;
        if ("MAHASISWA".equals(nilai)) return MAHASISWA;
        return nilai;
    }

    private static String labelRole(String role) {
        if (ADMIN.equals(normalizeRole(role))) return "Admin TU";
        if (DOSEN.equals(normalizeRole(role))) return "Dosen";
        if (MAHASISWA.equals(normalizeRole(role))) return "Mahasiswa";
        return role;
    }

    private void logout() {
        if (timerSapaan != null) {
            timerSapaan.stop();
            timerSapaan = null;
        }
        labelSapaanWaktu = null;
        labelSapaanIdentitas = null;
        try {
            if (conn != null) conn.close();
        } catch (SQLException ex) {
            tampilkanKesalahan("Gagal menutup koneksi database", ex);
        } finally {
            conn = null;
            tampilkanLogin();
        }
    }

    private String pesanKesalahan(Throwable error) {
        StringBuilder rincian = new StringBuilder();
        for (Throwable sebab = error; sebab != null; sebab = sebab.getCause()) {
            if (sebab.getMessage() != null) {
                if (rincian.length() > 0) rincian.append(" ");
                rincian.append(sebab.getMessage());
            }
        }

        String teks = rincian.toString();
        String teksKecil = teks.toLowerCase(java.util.Locale.ROOT);
        if (teksKecil.contains("sqlite jdbc driver tidak ditemukan")) return teks;
        if (teksKecil.contains("unable to open database file")
                || teksKecil.contains("readonly database")
                || teksKecil.contains("read-only")) {
            return "Folder data aplikasi tidak dapat ditulis. Periksa izin akses dan ruang disk. "
                + teks;
        }
        if (teksKecil.contains("database is locked")
                || teksKecil.contains("sqlite_busy")) {
            return "Database sedang digunakan proses lain. Tunggu sebentar lalu coba kembali. "
                + teks;
        }
        if (teksKecil.contains("no such table")) {
            return "Tabel database belum tersedia dan inisialisasi otomatis gagal. " + teks;
        }
        if (teksKecil.contains("not a database")
                || teksKecil.contains("database disk image is malformed")) {
            return "File SQLite tidak valid atau rusak. File tidak dihapus otomatis: " + teks;
        }
        if (teksKecil.contains("unique constraint failed")) {
            return "Data dengan username atau akun Admin TU tersebut sudah tersedia.";
        }
        return teks.isEmpty() ? error.getClass().getSimpleName() : teks;
    }

    private void tampilkanKesalahan(String konteks, Exception ex) {
        if (statusKoneksi != null) statusKoneksi.setText("Status koneksi: terjadi kesalahan");
        tampilkanPesan(this, konteks + ":\n" + pesanKesalahan(ex),
            "Kesalahan", JOptionPane.ERROR_MESSAGE);
    }

    private void tampilkanPesan(Component parent, Object pesan) {
        tampilkanDialogModern(parent, "Perhatian", String.valueOf(pesan),
            AlertStyle.WARNING, new String[]{"OK"}, null);
    }

    private void tampilkanPesan(Component parent, Object pesan, String judul,
                                int tipePesan) {
        AlertStyle style;
        String judulKecil = judul == null ? "" : judul.toLowerCase(java.util.Locale.ROOT);
        if (judulKecil.contains("berhasil") || judulKecil.contains("sukses")) {
            style = AlertStyle.SUCCESS;
        } else if (tipePesan == JOptionPane.ERROR_MESSAGE) {
            style = AlertStyle.ERROR;
        } else if (tipePesan == JOptionPane.WARNING_MESSAGE) {
            style = AlertStyle.WARNING;
        } else {
            style = AlertStyle.INFO;
        }
        tampilkanDialogModern(parent, judul, String.valueOf(pesan), style,
            new String[]{"OK"}, null);
    }

    private boolean konfirmasiYa(Component parent, String judul, String pesan) {
        return tampilkanDialogModern(parent, judul, pesan, AlertStyle.WARNING,
            new String[]{"Batal", "Ya"}, null) == 1;
    }

    private String pilihKondisiPengembalian() {
        JComboBox<String> pilihan = new JComboBox<>(
            new String[]{"Baik", "Rusak Ringan", "Rusak Berat"});
        JComponent input = buatInputSurface(pilihan, new Dimension(260, 38));
        JPanel tambahan = new JPanel(new BorderLayout());
        tambahan.setOpaque(false);
        tambahan.add(input, BorderLayout.CENTER);
        int hasil = tampilkanDialogModern(this, "Pengembalian",
            "Pilih kondisi barang saat dikembalikan:", AlertStyle.INFO,
            new String[]{"Batal", "Simpan"}, tambahan);
        return hasil == 1 ? String.valueOf(pilihan.getSelectedItem()) : null;
    }

    private int tampilkanDialogModern(Component parent, String judul, String pesan,
                                      AlertStyle style, String[] labelTombol,
                                      JComponent tambahan) {
        Window owner = parent instanceof Window ? (Window) parent
            : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, judul, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        boolean mendukungTransparansi = dialog.getGraphicsConfiguration()
            .getDevice().isWindowTranslucencySupported(
                GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
        dialog.setBackground(mendukungTransparansi
            ? new Color(0, 0, 0, 0) : new Color(17, 29, 46));
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.getRootPane().setOpaque(false);
        dialog.getLayeredPane().setOpaque(false);

        ModernDialogOverlay overlay = new ModernDialogOverlay();
        JPanel kartu = new GlassNoticeCard(style);
        kartu.setLayout(new BorderLayout(0, 16));
        kartu.setBorder(BorderFactory.createEmptyBorder(24, 26, 22, 26));

        JPanel heading = new JPanel(new BorderLayout(14, 0));
        heading.setOpaque(false);
        heading.add(new JLabel(new AlertIcon(style)), BorderLayout.WEST);
        JLabel judulLabel = new JLabel(judul == null ? "Informasi" : judul);
        judulLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        judulLabel.setForeground(style.accent);
        heading.add(judulLabel, BorderLayout.CENTER);
        kartu.add(heading, BorderLayout.NORTH);

        String teksPesan = pesan == null ? "" : pesan;
        JTextArea isi = new JTextArea(teksPesan);
        isi.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        isi.setForeground(new Color(47, 60, 76));
        isi.setEditable(false);
        isi.setFocusable(false);
        isi.setOpaque(false);
        isi.setLineWrap(true);
        isi.setWrapStyleWord(true);
        int baris = Math.max(1, Math.min(7, (teksPesan.length() + 51) / 52));
        isi.setRows(baris);
        isi.setColumns(38);

        JPanel isiPanel = new JPanel(new BorderLayout(0, 12));
        isiPanel.setOpaque(false);
        isiPanel.add(isi, BorderLayout.CENTER);
        if (tambahan != null) isiPanel.add(tambahan, BorderLayout.SOUTH);
        kartu.add(isiPanel, BorderLayout.CENTER);

        int[] hasil = {-1};
        boolean[] sedangMenutup = {false};
        JPanel aksi = new JPanel(new FlowLayout(FlowLayout.RIGHT, 9, 0));
        aksi.setOpaque(false);
        JButton[] tombolDialog = new JButton[labelTombol.length];
        for (int i = 0; i < labelTombol.length; i++) {
            boolean utama = labelTombol.length == 1 || i == labelTombol.length - 1;
            JButton tombol = utama
                ? new RoundedButton(labelTombol[i], null, style.accent,
                    style.accentHover, Color.WHITE)
                : new RoundedButton(labelTombol[i], null,
                    new Color(226, 235, 245, 232),
                    new Color(240, 246, 252, 248), BIRU_TUA);
            tombol.setPreferredSize(new Dimension(96, 36));
            final int index = i;
            tombol.addActionListener(e -> {
                hasil[0] = index;
                if (!sedangMenutup[0]) {
                    sedangMenutup[0] = true;
                    overlay.fadeTo(0f, dialog::dispose);
                }
            });
            tombolDialog[i] = tombol;
            aksi.add(tombol);
        }
        kartu.add(aksi, BorderLayout.SOUTH);

        int jumlahBaris = baris + (tambahan == null ? 0 : 2);
        kartu.setPreferredSize(new Dimension(500,
            Math.max(184, 142 + jumlahBaris * 22)));
        overlay.setLayout(new GridBagLayout());
        overlay.add(kartu);
        dialog.setContentPane(overlay);
        int tombolDefault = tombolDialog.length > 1 ? 0 : tombolDialog.length - 1;
        dialog.getRootPane().setDefaultButton(tombolDialog[tombolDefault]);
        dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
            .put(KeyStroke.getKeyStroke("ESCAPE"), "tutupDialog");
        dialog.getRootPane().getActionMap().put("tutupDialog",
            new AbstractAction() {
                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    if (!sedangMenutup[0]) {
                        sedangMenutup[0] = true;
                        overlay.fadeTo(0f, dialog::dispose);
                    }
                }
            });

        Dimension ukuranPemilik = owner == null ? new Dimension(900, 620) : owner.getSize();
        if (ukuranPemilik.width <= 0 || ukuranPemilik.height <= 0) {
            ukuranPemilik = new Dimension(900, 620);
        }
        dialog.setSize(ukuranPemilik);
        if (owner == null) dialog.setLocationRelativeTo(null);
        else dialog.setLocation(owner.getLocation());
        overlay.fadeTo(1f, null);
        dialog.setVisible(true);
        return hasil[0];
    }

    private enum AlertStyle {
        INFO(new Color(231, 242, 253), new Color(55, 116, 179),
            new Color(68, 137, 201)),
        SUCCESS(new Color(232, 246, 237), new Color(48, 129, 83),
            new Color(60, 148, 97)),
        WARNING(new Color(255, 247, 225), new Color(171, 120, 35),
            new Color(191, 142, 52)),
        ERROR(new Color(253, 235, 236), new Color(178, 70, 77),
            new Color(198, 88, 94));

        final Color surface;
        final Color accent;
        final Color accentHover;

        AlertStyle(Color surface, Color accent, Color accentHover) {
            this.surface = surface;
            this.accent = accent;
            this.accentHover = accentHover;
        }
    }

    private static class ModernDialogOverlay extends JPanel {
        private float opacity;
        private Timer animation;

        ModernDialogOverlay() {
            setOpaque(false);
        }

        void fadeTo(float target, Runnable finished) {
            if (animation != null) animation.stop();
            animation = new Timer(15, e -> {
                float step = 0.12f;
                opacity = target > opacity
                    ? Math.min(target, opacity + step)
                    : Math.max(target, opacity - step);
                repaint();
                if (Math.abs(opacity - target) < 0.001f) {
                    ((Timer) e.getSource()).stop();
                    animation = null;
                    if (finished != null) finished.run();
                }
            });
            animation.start();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setColor(new Color(12, 24, 40,
                    Math.round(116 * opacity)));
                g2.fillRect(0, 0, getWidth(), getHeight());
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);
        }

        @Override
        protected void paintChildren(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setComposite(AlphaComposite.SrcOver.derive(opacity));
                super.paintChildren(g2);
            } finally {
                g2.dispose();
            }
        }
    }

    private static class GlassNoticeCard extends JPanel {
        private final AlertStyle style;

        GlassNoticeCard(AlertStyle style) {
            this.style = style;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                for (int i = 5; i > 0; i--) {
                    g2.setColor(new Color(9, 24, 42, 8 + (5 - i) * 3));
                    g2.fillRoundRect(3, i + 3, getWidth() - 7,
                        getHeight() - 10, 18, 18);
                }
                g2.setPaint(new GradientPaint(0, 0,
                    new Color(255, 255, 255, 238), 0, getHeight(),
                    new Color(style.surface.getRed(), style.surface.getGreen(),
                        style.surface.getBlue(), 226)));
                g2.fillRoundRect(0, 0, getWidth() - 2,
                    getHeight() - 8, 18, 18);
                g2.setColor(new Color(255, 255, 255, 225));
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(0, 0, getWidth() - 3,
                    getHeight() - 9, 18, 18);
                g2.setColor(new Color(style.accent.getRed(),
                    style.accent.getGreen(), style.accent.getBlue(), 42));
                g2.drawRoundRect(2, 2, getWidth() - 7,
                    getHeight() - 13, 15, 15);
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    private static class AlertIcon implements Icon {
        private final AlertStyle style;

        AlertIcon(AlertStyle style) {
            this.style = style;
        }

        @Override
        public int getIconWidth() {
            return 38;
        }

        @Override
        public int getIconHeight() {
            return 38;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.translate(x, y);
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(style.accent.getRed(),
                    style.accent.getGreen(), style.accent.getBlue(), 32));
                g2.fillOval(1, 1, 36, 36);
                g2.setColor(style.accent);
                g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
                if (style == AlertStyle.SUCCESS) {
                    g2.drawLine(10, 19, 16, 25);
                    g2.drawLine(16, 25, 28, 12);
                } else if (style == AlertStyle.ERROR) {
                    g2.drawLine(13, 13, 25, 25);
                    g2.drawLine(25, 13, 13, 25);
                } else if (style == AlertStyle.WARNING) {
                    Path2D triangle = new Path2D.Double();
                    triangle.moveTo(19, 9);
                    triangle.lineTo(29, 27);
                    triangle.lineTo(9, 27);
                    triangle.closePath();
                    g2.draw(triangle);
                    g2.drawLine(19, 15, 19, 21);
                    g2.fillOval(18, 24, 2, 2);
                } else {
                    g2.drawOval(10, 10, 18, 18);
                    g2.setFont(new Font("Segoe UI", Font.BOLD, 14));
                    g2.drawString("i", 17, 24);
                }
            } finally {
                g2.dispose();
            }
        }
    }

    private static class User {
        final long id;
        String username;
        String nama;
        final String role;

        User(long id, String username, String nama, String role) {
            this.id = id;
            this.username = username;
            this.nama = nama;
            this.role = role;
        }
    }

    private static class AuthResult {
        final Connection connection;
        final User user;
        final String message;

        AuthResult(Connection connection, User user, String message) {
            this.connection = connection;
            this.user = user;
            this.message = message;
        }
    }

    private static class ItemOption {
        final long id;
        final String nama;
        final int tersedia;

        ItemOption(long id, String nama, int tersedia) {
            this.id = id;
            this.nama = nama;
            this.tersedia = tersedia;
        }

        @Override
        public String toString() {
            return nama + " (tersedia: " + tersedia + ")";
        }
    }

    private static class BackgroundPanel extends JPanel {
        private final Image backgroundImage;

        BackgroundPanel() {
            ImageIcon background = new ImageIcon("gedung B.jpg");
            backgroundImage = background.getIconWidth() > 0 ? background.getImage() : null;
            if (backgroundImage == null) {
                System.err.println("Background tidak ditemukan: gedung B.jpg");
            }
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                paintBackground(g2);
            } finally {
                g2.dispose();
            }
        }

        private void paintBackground(Graphics2D graphics) {
            graphics.setColor(new Color(224, 232, 241));
            graphics.fillRect(0, 0, getWidth(), getHeight());
            if (backgroundImage == null || getWidth() <= 0 || getHeight() <= 0) return;
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int width = backgroundImage.getWidth(this);
            int height = backgroundImage.getHeight(this);
            if (width <= 0 || height <= 0) return;
            double scale = Math.min((double) getWidth() / width, (double) getHeight() / height);
            int scaledWidth = Math.max(1, (int) Math.round(width * scale));
            int scaledHeight = Math.max(1, (int) Math.round(height * scale));
            int x = (getWidth() - scaledWidth) / 2;
            int y = (getHeight() - scaledHeight) / 2;
            graphics.drawImage(backgroundImage, x, y, scaledWidth, scaledHeight, this);
        }

        private BufferedImage buatCropBlur(int x, int y, int width, int height) {
            if (width <= 0 || height <= 0) return null;
            BufferedImage crop = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = crop.createGraphics();
            try {
                graphics.translate(-x, -y);
                paintBackground(graphics);
            } finally {
                graphics.dispose();
            }
            float[] blur = {
                1f / 16, 2f / 16, 1f / 16,
                2f / 16, 4f / 16, 2f / 16,
                1f / 16, 2f / 16, 1f / 16
            };
            return new ConvolveOp(new Kernel(3, 3, blur), ConvolveOp.EDGE_NO_OP, null)
                .filter(crop, null);
        }
    }

    private static class TranslucentPanel extends JPanel {
        private final int alpha;
        private final int radius;

        TranslucentPanel(LayoutManager layout, int alpha, int radius) {
            super(layout);
            this.alpha = alpha;
            this.radius = radius;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(255, 255, 255, alpha));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    private static class GlassBackdropPanel extends JPanel {
        private BufferedImage background;

        GlassBackdropPanel() {
            setOpaque(true);
            setBackground(new Color(224, 232, 241));
        }

        void setBackdropImage(BufferedImage image) {
            background = image;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                if (background != null) {
                    g2.drawImage(background, 0, 0, getWidth(), getHeight(), this);
                }
                g2.setColor(new Color(20, 45, 80, 34));
                g2.fillRect(0, 0, getWidth(), getHeight());
            } finally {
                g2.dispose();
            }
        }
    }

    private static class RoundedInputSurface extends JPanel {
        private boolean focused;

        RoundedInputSurface(Dimension preferredSize) {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, 7, 0, 7));
            setPreferredSize(new Dimension(preferredSize));
        }

        void setFocused(boolean focused) {
            if (this.focused != focused) {
                this.focused = focused;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(255, 255, 255, 243));
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                g2.setColor(focused
                    ? new Color(55, 119, 187, 235)
                    : new Color(151, 174, 201, 220));
                g2.setStroke(new BasicStroke(focused ? 1.7f : 1f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    private static class RoundedComboBoxUI extends BasicComboBoxUI {
        @Override
        protected JButton createArrowButton() {
            JButton arrow = new JButton() {
                @Override
                protected void paintComponent(Graphics graphics) {
                    Graphics2D g2 = (Graphics2D) graphics.create();
                    try {
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
                        int centerX = getWidth() / 2;
                        int centerY = getHeight() / 2;
                        g2.setColor(new Color(78, 98, 122));
                        g2.setStroke(new BasicStroke(1.7f,
                            BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g2.drawLine(centerX - 4, centerY - 1,
                            centerX, centerY + 3);
                        g2.drawLine(centerX, centerY + 3,
                            centerX + 4, centerY - 1);
                    } finally {
                        g2.dispose();
                    }
                }
            };
            arrow.setPreferredSize(new Dimension(30, 0));
            arrow.setBorder(BorderFactory.createEmptyBorder());
            arrow.setContentAreaFilled(false);
            arrow.setFocusPainted(false);
            arrow.setOpaque(false);
            arrow.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            return arrow;
        }

        @Override
        public void paintCurrentValueBackground(Graphics graphics, Rectangle bounds,
                                                boolean hasFocus) {
        }
    }

    private static class DashboardTabbedPaneUI extends BasicTabbedPaneUI {
        @Override
        protected void paintContentBorder(Graphics graphics, int tabPlacement,
                                          int selectedIndex) {
        }

        @Override
        protected void paintTabBorder(Graphics graphics, int tabPlacement, int tabIndex,
                                      int x, int y, int width, int height,
                                      boolean selected) {
        }

        @Override
        protected void paintTabBackground(Graphics graphics, int tabPlacement, int tabIndex,
                                          int x, int y, int width, int height,
                                          boolean selected) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(selected
                    ? new Color(255, 255, 255, 222)
                    : new Color(255, 255, 255, 125));
                g2.fillRoundRect(x + 3, y + 2, width - 6, height - 4, 12, 12);
                if (selected) {
                    g2.setColor(new Color(181, 135, 36, 235));
                    g2.fillRoundRect(x + 15, y + height - 5, width - 30, 3, 3, 3);
                }
            } finally {
                g2.dispose();
            }
        }

        @Override
        protected Insets getContentBorderInsets(int tabPlacement) {
            return new Insets(3, 0, 0, 0);
        }
    }

    private static class GlassPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private final int radius;

        GlassPanel(LayoutManager layout, int radius) {
            super(layout);
            this.radius = radius;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                for (int i = 5; i > 0; i--) {
                    g2.setColor(new Color(12, 35, 62, 10 + (5 - i) * 3));
                    g2.fillRoundRect(2, i + 2, getWidth() - 5, getHeight() - 10,
                        radius, radius);
                }
                g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 202),
                    0, getHeight(), new Color(236, 244, 253, 185)));
                g2.fillRoundRect(0, 0, getWidth() - 2, getHeight() - 8,
                    radius, radius);
                g2.setColor(new Color(255, 255, 255, 220));
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(0, 0, getWidth() - 3, getHeight() - 9,
                    radius, radius);
                g2.setColor(new Color(48, 83, 125, 45));
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(2, 2, getWidth() - 7, getHeight() - 13,
                    radius - 4, radius - 4);
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    private static class RoundedTextField extends JTextField {
        private static final long serialVersionUID = 1L;
        private final String placeholder;
        private transient Icon leadingIcon;

        RoundedTextField(String placeholder) {
            this.placeholder = placeholder;
            setFont(new Font("Segoe UI", Font.PLAIN, 14));
            setForeground(new Color(38, 53, 72));
            setCaretColor(BIRU_AKSI);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, 42, 0, 14));
            setPreferredSize(new Dimension(320, 44));
        }

        void setLeadingIcon(Icon icon) {
            leadingIcon = icon;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(255, 255, 255, 244));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);

            Graphics2D overlay = (Graphics2D) graphics.create();
            try {
                overlay.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                if (getText().isEmpty() && !isFocusOwner()) {
                    overlay.setFont(getFont());
                    overlay.setColor(new Color(151, 163, 179));
                    FontMetrics metrics = overlay.getFontMetrics();
                    overlay.drawString(placeholder, 42,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
                }
                if (leadingIcon != null) {
                    int y = (getHeight() - leadingIcon.getIconHeight()) / 2;
                    leadingIcon.paintIcon(this, overlay, 14, y);
                }
                overlay.setStroke(new BasicStroke(isFocusOwner() ? 1.7f : 1f));
                overlay.setColor(isFocusOwner()
                    ? new Color(65, 132, 205) : new Color(190, 211, 235));
                overlay.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            } finally {
                overlay.dispose();
            }
        }
    }

    private static class RoundedPasswordField extends JPasswordField {
        private static final long serialVersionUID = 1L;

        RoundedPasswordField() {
            setFont(new Font("Segoe UI", Font.PLAIN, 14));
            setForeground(new Color(38, 53, 72));
            setCaretColor(BIRU_AKSI);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, 13, 0, 13));
            setPreferredSize(new Dimension(320, 44));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(255, 255, 255, 244));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);

            Graphics2D overlay = (Graphics2D) graphics.create();
            try {
                overlay.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                overlay.setStroke(new BasicStroke(isFocusOwner() ? 1.7f : 1f));
                overlay.setColor(isFocusOwner()
                    ? new Color(65, 132, 205) : new Color(190, 211, 235));
                overlay.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            } finally {
                overlay.dispose();
            }
        }
    }

    private static class RoundedButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final Color warnaNormal;
        private final Color warnaHover;
        private final Color warnaTeks;
        private Color warnaAktif;
        private Color warnaTujuan;
        private final Timer animasi;
        private final int radius = 11;

        RoundedButton(String teks, ActionIcon.Type ikon, Color normal, Color hover) {
            this(teks, ikon, normal, hover, Color.WHITE);
        }

        RoundedButton(String teks, ActionIcon.Type ikon, Color normal, Color hover,
                      Color warnaTeks) {
            super(teks);
            warnaNormal = normal;
            warnaHover = hover;
            this.warnaTeks = warnaTeks;
            warnaAktif = normal;
            warnaTujuan = normal;
            setFont(new Font("Segoe UI", Font.BOLD, 13));
            setForeground(warnaTeks);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setHorizontalAlignment(SwingConstants.CENTER);
            setIconTextGap(7);
            if (ikon != null) setIcon(new ActionIcon(ikon, Color.WHITE));
            animasi = new Timer(15, e -> {
                int langkah = 30;
                warnaAktif = new Color(
                    mendekat(warnaAktif.getRed(), warnaTujuan.getRed(), langkah),
                    mendekat(warnaAktif.getGreen(), warnaTujuan.getGreen(), langkah),
                    mendekat(warnaAktif.getBlue(), warnaTujuan.getBlue(), langkah),
                    mendekat(warnaAktif.getAlpha(), warnaTujuan.getAlpha(), langkah));
                repaint();
                if (warnaAktif.equals(warnaTujuan)) {
                    ((Timer) e.getSource()).stop();
                }
            });
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    warnaTujuan = warnaHover;
                    animasi.restart();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    warnaTujuan = warnaNormal;
                    animasi.restart();
                }
            });
        }

        private int mendekat(int nilai, int tujuan, int langkah) {
            if (nilai == tujuan) return nilai;
            int selisih = tujuan - nilai;
            return nilai + (Math.abs(selisih) <= langkah ? selisih
                : (selisih > 0 ? langkah : -langkah));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(13, 30, 50, 30));
                g2.fillRoundRect(2, 3, getWidth() - 4, getHeight() - 4,
                    radius, radius);
                g2.setColor(isEnabled() ? warnaAktif : new Color(174, 183, 194));
                g2.fillRoundRect(0, 0, getWidth() - 2, getHeight() - 4,
                    radius, radius);
                g2.setColor(new Color(255, 255, 255, 58));
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, getWidth() - 3, getHeight() - 5,
                    radius, radius);
            } finally {
                g2.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    private static class ActionIcon implements Icon {
        enum Type {
            LOGIN, LOGOUT, SHIELD, USER
        }

        private final Type type;
        private final Color color;

        ActionIcon(Type type, Color color) {
            this.type = type;
            this.color = color;
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.translate(x, y);
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
                if (type == Type.LOGIN) {
                    g2.drawRoundRect(2, 2, 7, 12, 2, 2);
                    g2.drawLine(7, 8, 15, 8);
                    g2.drawLine(12, 5, 15, 8);
                    g2.drawLine(12, 11, 15, 8);
                } else if (type == Type.LOGOUT) {
                    g2.drawRoundRect(7, 2, 7, 12, 2, 2);
                    g2.drawLine(1, 8, 9, 8);
                    g2.drawLine(4, 5, 1, 8);
                    g2.drawLine(4, 11, 1, 8);
                } else if (type == Type.SHIELD) {
                    Path2D shield = new Path2D.Double();
                    shield.moveTo(8, 1);
                    shield.lineTo(14, 4);
                    shield.lineTo(13, 10);
                    shield.lineTo(8, 15);
                    shield.lineTo(3, 10);
                    shield.lineTo(2, 4);
                    shield.closePath();
                    g2.draw(shield);
                    g2.drawLine(5, 8, 7, 10);
                    g2.drawLine(7, 10, 11, 6);
                } else {
                    g2.drawOval(5, 1, 6, 6);
                    g2.drawArc(2, 8, 12, 9, 0, 180);
                }
            } finally {
                g2.dispose();
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new InventarisRuang309().setVisible(true));
    }
}
