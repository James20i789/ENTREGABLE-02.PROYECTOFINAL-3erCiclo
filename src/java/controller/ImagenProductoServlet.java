package controller;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

@WebServlet("/img/productos/*")
public class ImagenProductoServlet extends HttpServlet {
    private static final String PREFIJO = "/img/productos/";
    private static final Pattern ARCHIVO = Pattern.compile("[0-9a-fA-F-]{36}\\.(?:png|jpe?g|gif|webp)");

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        String archivo = path == null ? "" : path.substring(1);
        if (!ARCHIVO.matcher(archivo).matches() || !Files.isRegularFile(directorio().resolve(archivo))) {
            resp.sendError(404);
            return;
        }
        Path imagen = directorio().resolve(archivo);
        String extension = archivo.substring(archivo.lastIndexOf('.') + 1);
        resp.setContentType("image/" + ("jpg".equals(extension) ? "jpeg" : extension));
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Cache-Control", "public, max-age=86400");
        resp.setContentLengthLong(Files.size(imagen));
        Files.copy(imagen, resp.getOutputStream());
    }

    static String rutaLocal(String imagen) {
        if (imagen == null || !imagen.startsWith("/")) return null;
        int inicio = imagen.indexOf(PREFIJO);
        if (inicio < 0) return null;
        String archivo = imagen.substring(inicio + PREFIJO.length());
        return ARCHIVO.matcher(archivo).matches() ? PREFIJO + archivo : null;
    }

    static String guardar(Part parte) throws IOException {
        try (var entrada = parte.getInputStream();
             var archivo = ImageIO.createImageInputStream(entrada)) {
            if (archivo == null) throw new IllegalArgumentException("Archivo de imagen inválido");
            var lectores = ImageIO.getImageReaders(archivo);
            if (!lectores.hasNext()) throw new IllegalArgumentException("Selecciona una imagen PNG o JPEG");
            var lector = lectores.next();
            try {
                String formato = lector.getFormatName().toLowerCase(Locale.ROOT);
                if (!"png".equals(formato) && !"jpeg".equals(formato)) {
                    throw new IllegalArgumentException("Selecciona una imagen PNG o JPEG");
                }
                lector.setInput(archivo, true, true);
                java.awt.image.BufferedImage imagen;
                try {
                    if ((long) lector.getWidth(0) * lector.getHeight(0) > 12_000_000) {
                        throw new IllegalArgumentException("La imagen supera los 12 megapíxeles");
                    }
                    imagen = lector.read(0);
                } catch (IOException e) {
                    throw new IllegalArgumentException("La imagen está dañada", e);
                }
                Path dir = Files.createDirectories(directorio());
                Path destino = dir.resolve(UUID.randomUUID() + ("png".equals(formato) ? ".png" : ".jpg"));
                try {
                    if (!ImageIO.write(imagen, formato, destino.toFile())) {
                        throw new IOException("No se pudo codificar la imagen");
                    }
                    return PREFIJO + destino.getFileName();
                } catch (IOException | RuntimeException e) {
                    try {
                        Files.deleteIfExists(destino);
                    } catch (IOException limpieza) {
                        e.addSuppressed(limpieza);
                    }
                    throw e;
                }
            } finally {
                lector.dispose();
            }
        }
    }

    static void borrarNueva(String ruta) throws IOException {
        Files.deleteIfExists(directorio().resolve(ruta.substring(PREFIJO.length())));
    }

    private static Path directorio() {
        return Path.of(System.getenv().getOrDefault("UPLOAD_DIR", "imagenes"));
    }
}
