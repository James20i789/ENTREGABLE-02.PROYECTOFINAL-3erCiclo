package controller;

import Dao.IMPL.ProductoImpl;
import Modelos.Producto;
import Util.JsonUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;

@WebServlet("/api/productos")
@MultipartConfig(fileSizeThreshold = 1024 * 1024, maxFileSize = 5 * 1024 * 1024,
        maxRequestSize = 6 * 1024 * 1024)
public class ProductoServlet extends HttpServlet {
    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("99999999.99");
    private final ProductoImpl dao = new ProductoImpl();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String categoria = req.getParameter("categoria");
        String nombre = req.getParameter("nombre");
        Integer id = null;
        try {
            if (categoria != null && !categoria.isEmpty() && !"all".equals(categoria)) id = entero(categoria, 1);
        } catch (NumberFormatException e) {
            AuthFilter.error(resp, 400, "Categoría inválida");
            return;
        }
        List<Producto> lista = id == null ? dao.listarTodos() : dao.listarPorCategoria(id);
        if (nombre != null && !nombre.isBlank()) {
            String texto = nombre.strip().toLowerCase(java.util.Locale.ROOT);
            lista = lista.stream().filter(p -> p.getNombre().toLowerCase(java.util.Locale.ROOT).contains(texto)).toList();
        }
        for (Producto producto : lista) {
            String ruta = ImagenProductoServlet.rutaLocal(producto.getImagen());
            if (ruta != null) producto.setImagen(req.getContextPath() + ruta);
        }
        resp.getWriter().write(JsonUtil.toJson(lista));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!AuthFilter.esAdmin(req)) {
            AuthFilter.error(resp, 403, "Acceso denegado");
            return;
        }
        Part archivo = null;
        var tipo = req.getContentType();
        if (tipo != null && tipo.startsWith("multipart/form-data")) {
            try {
                archivo = req.getPart("imagenFile");
            } catch (IllegalStateException e) {
                AuthFilter.error(resp, 413, "La imagen supera el tamaño máximo de 5 MB");
                return;
            } catch (ServletException e) {
                AuthFilter.error(resp, 400, "No se pudo leer el formulario del producto");
                return;
            }
        }

        String nombre = campo(req, "nombre");
        String descripcion = campo(req, "descripcion");
        String imagen = campo(req, "imagen");
        Producto producto;
        Integer stockAnterior;
        try {
            String idParam = req.getParameter("id");
            int id = idParam == null ? 0 : entero(idParam, 1);
            int categoria = entero(campo(req, "idCategoria"), 1);
            int stock = entero(campo(req, "stock"), 0);
            var precio = new BigDecimal(campo(req, "precio"));
            if (nombre.isEmpty() || nombre.length() > 140 || descripcion.length() > 2000
                    || precio.signum() <= 0 || precio.compareTo(PRECIO_MAXIMO) > 0
                    || precio.stripTrailingZeros().scale() > 2) throw new IllegalArgumentException();
            String anterior = req.getParameter("stockAnterior");
            stockAnterior = anterior == null ? null : entero(anterior, 0);
            producto = new Producto(nombre, descripcion, precio.doubleValue(), stock, null, categoria);
            producto.setIdProducto(id);
        } catch (IllegalArgumentException e) {
            AuthFilter.error(resp, 400, "Revisa el nombre, descripción, precio, stock y categoría");
            return;
        }

        boolean editar = producto.getIdProducto() != 0;
        Producto previo = editar ? dao.buscarPorId(producto.getIdProducto()) : null;
        if (editar && previo == null) {
            AuthFilter.error(resp, 404, "Producto no encontrado");
            return;
        }
        String nueva = null;
        if (archivo != null && archivo.getSize() > 0) {
            try {
                nueva = ImagenProductoServlet.guardar(archivo);
            } catch (IllegalArgumentException e) {
                AuthFilter.error(resp, 400, e.getMessage());
                return;
            } catch (IOException e) {
                getServletContext().log("No se pudo almacenar una imagen", e);
                AuthFilter.error(resp, 500, "No se pudo almacenar la imagen");
                return;
            }
            producto.setImagen(nueva);
        } else if (!imagen.isEmpty()) {
            String local = ImagenProductoServlet.rutaLocal(imagen);
            if (local != null && previo != null && local.equals(ImagenProductoServlet.rutaLocal(previo.getImagen()))) {
                producto.setImagen(local);
            } else if (urlImagenValida(imagen)) {
                producto.setImagen(imagen);
            } else {
                AuthFilter.error(resp, 400, "Ingresa una URL HTTP o HTTPS válida para la imagen");
                return;
            }
        }

        boolean ok = false;
        try {
            ok = editar ? dao.actualizar(producto, stockAnterior) : dao.insertar(producto);
        } finally {
            if (!ok && nueva != null) {
                try {
                    ImagenProductoServlet.borrarNueva(nueva);
                } catch (IOException e) {
                    getServletContext().log("No se pudo retirar una imagen sin producto", e);
                }
            }
        }
        if (!ok) {
            AuthFilter.error(resp, 409, "La categoría ya no está disponible o el stock cambió. Actualiza el catálogo.");
            return;
        }
        resp.setStatus(editar ? 200 : 201);
        resp.getWriter().write(JsonUtil.ok(editar ? "Producto actualizado" : "Producto creado"));
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!AuthFilter.esAdmin(req)) {
            AuthFilter.error(resp, 403, "Acceso denegado");
            return;
        }
        try {
            int id = entero(req.getParameter("id"), 1);
            if (dao.buscarPorId(id) == null) {
                AuthFilter.error(resp, 404, "Producto no encontrado");
            } else if (!dao.eliminar(id)) {
                AuthFilter.error(resp, 409, "El producto ya no está disponible");
            } else {
                resp.getWriter().write(JsonUtil.ok("Producto retirado del catálogo"));
            }
        } catch (NumberFormatException e) {
            AuthFilter.error(resp, 400, "ID inválido");
        }
    }

    private static String campo(HttpServletRequest req, String nombre) {
        String valor = req.getParameter(nombre);
        return valor == null ? "" : valor.strip();
    }

    private static int entero(String valor, int minimo) {
        int entero = Integer.parseInt(valor);
        if (entero < minimo) throw new NumberFormatException();
        return entero;
    }

    private static boolean urlImagenValida(String imagen) {
        try {
            URI uri = URI.create(imagen);
            return imagen.length() <= 2048 && uri.getHost() != null && uri.getUserInfo() == null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
