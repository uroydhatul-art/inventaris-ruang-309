import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

public final class TesKoneksiMySQL {
    private TesKoneksiMySQL() {
    }

    public static void main(String[] args) {
        int exitCode = 0;
        try (Connection connection = DatabaseMySQL.bukaKoneksi()) {
            DatabaseMetaData metadata = connection.getMetaData();
            System.out.println(
                "Koneksi JDBC berhasil ke " + metadata.getDatabaseProductName()
                    + " / database " + connection.getCatalog() + ".");
            try {
                DatabaseMySQL.verifikasiSkema(connection);
                System.out.println("Skema database Inventaris 309 lengkap.");
            } catch (SQLException ex) {
                System.err.println(
                    "Koneksi berhasil, tetapi skema database belum siap: "
                        + ex.getMessage());
                exitCode = 2;
            }
        } catch (SQLException ex) {
            System.err.println("Koneksi JDBC ke MySQL/MariaDB gagal.");
            System.err.println("Detail: " + ex.getMessage());
            Throwable cause = ex.getCause();
            while (cause != null) {
                if (cause instanceof SQLException) {
                    SQLException sqlCause = (SQLException) cause;
                    System.err.println(
                        "Driver: " + sqlCause.getMessage()
                            + " (SQLState=" + sqlCause.getSQLState()
                            + ", kode=" + sqlCause.getErrorCode() + ")");
                }
                cause = cause.getCause();
            }
            exitCode = 1;
        }
        if (exitCode != 0) System.exit(exitCode);
    }
}
