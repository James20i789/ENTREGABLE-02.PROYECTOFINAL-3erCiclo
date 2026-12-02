package Util;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordUtil {
    private static final String PREFIJO = "pbkdf2-sha256";
    private static final int ITERACIONES = 600_000;
    private static final HexFormat HEX = HexFormat.of();
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private PasswordUtil() {}

    public static String generar(String password) {
        byte[] sal = new byte[16];
        ALEATORIO.nextBytes(sal);
        return PREFIJO + "$" + ITERACIONES + "$" + HEX.formatHex(sal)
                + "$" + HEX.formatHex(derivar(password, sal, ITERACIONES));
    }

    public static boolean esLegado(String hash) {
        return hash != null && hash.matches("[0-9a-fA-F]{64}");
    }

    public static boolean verificar(String password, String hash) {
        if (hash == null) return false;
        try {
            if (esLegado(hash)) {
                byte[] legado = MessageDigest.getInstance("SHA-256")
                        .digest(password.getBytes(StandardCharsets.UTF_8));
                return MessageDigest.isEqual(legado, HEX.parseHex(hash));
            }
            String[] partes = hash.split("\\$", -1);
            if (partes.length != 4 || !PREFIJO.equals(partes[0])) return false;
            int iteraciones = Integer.parseInt(partes[1]);
            if (iteraciones <= 0 || iteraciones > 2_000_000) return false;
            return MessageDigest.isEqual(derivar(password, HEX.parseHex(partes[2]), iteraciones),
                    HEX.parseHex(partes[3]));
        } catch (IllegalArgumentException e) {
            return false;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo verificar la contraseña", e);
        }
    }

    private static byte[] derivar(String password, byte[] sal, int iteraciones) {
        PBEKeySpec clave = new PBEKeySpec(password.toCharArray(), sal, iteraciones, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(clave).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo proteger la contraseña", e);
        } finally {
            clave.clearPassword();
        }
    }
}
