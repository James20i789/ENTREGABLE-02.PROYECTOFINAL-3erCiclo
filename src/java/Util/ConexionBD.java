package Util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class ConexionBD {
    private ConexionBD() {}

    public static final class Fallo extends RuntimeException {
        public Fallo(SQLException cause) {
            super(cause);
        }
    }

    public static Connection abrir() throws SQLException {
        String url = System.getenv().getOrDefault("DB_URL", "jdbc:mysql://localhost:3306/el_batan");
        String usuario = System.getenv().getOrDefault("DB_USER", "el_batan");
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isBlank()) {
            throw new SQLException("Falta configurar DB_PASSWORD");
        }
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("No se encontró el controlador JDBC de MySQL", e);
        }
        return DriverManager.getConnection(url, usuario, password);
    }
}
