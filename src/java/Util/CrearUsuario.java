package Util;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

public final class CrearUsuario {
    private CrearUsuario() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !Set.of("admin", "mozo", "cocina", "delivery").contains(args[0])
                || !correoValido(args[1]) || args[2].isBlank() || args[2].strip().length() > 120) {
            System.err.println("Uso: crear-usuario <admin|mozo|cocina|delivery> <correo> <nombre>");
            System.exit(1);
        }

        String password;
        if (System.console() != null) {
            char[] entrada = System.console().readPassword("Contraseña (mínimo 12 caracteres): ");
            password = entrada == null ? null : new String(entrada);
            if (entrada != null) Arrays.fill(entrada, '\0');
        } else {
            password = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();
        }
        if (password == null || password.isBlank() || password.length() < 12 || password.length() > 128) {
            System.err.println("La contraseña debe tener entre 12 y 128 caracteres.");
            System.exit(1);
        }

        try (var con = ConexionBD.abrir();
             var ps = con.prepareStatement("""
                     INSERT INTO usuario (nombre, correo, password, id_rol, es_sistema)
                     SELECT ?, ?, ?, id_rol, TRUE FROM rol WHERE nombre_rol = ?
                     """)) {
            ps.setString(1, args[2].strip());
            ps.setString(2, args[1].toLowerCase(Locale.ROOT));
            ps.setString(3, PasswordUtil.generar(password));
            ps.setString(4, args[0]);
            if (ps.executeUpdate() != 1) {
                System.err.println("El rol no está disponible en la base de datos.");
                System.exit(1);
            }
            System.out.println("Cuenta creada. Inicia sesión con su correo.");
        } catch (SQLException e) {
            System.err.println(e.getErrorCode() == 1062 ? "El correo ya está registrado."
                    : "No se pudo crear la cuenta. Comprueba la conexión y el esquema.");
            System.exit(1);
        }
    }

    public static boolean correoValido(String correo) {
        return correo != null && correo.length() <= 254 && correo.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    }
}
