package controller;

import Dao.IMPL.CategoriaImpl;
import Modelos.Categoria;
import Util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@WebServlet("/api/categorias")
public class CategoriaServlet extends HttpServlet {
    private final CategoriaImpl dao = new CategoriaImpl();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.getWriter().write(JsonUtil.toJson(dao.listarTodas()));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        guardar(req, resp, false);
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        guardar(req, resp, true);
    }

    private void guardar(HttpServletRequest req, HttpServletResponse resp, boolean actualizar) throws IOException {
        if (!AuthFilter.esAdmin(req)) {
            AuthFilter.error(resp, 403, "Acceso denegado");
            return;
        }
        Map<String, String> formulario;
        try {
            formulario = actualizar ? leerFormulario(req) : Map.of();
        } catch (IllegalArgumentException e) {
            AuthFilter.error(resp, 400, "Formulario inválido");
            return;
        }
        String nombre = formulario.getOrDefault("nombre", req.getParameter("nombre"));
        String color = formulario.getOrDefault("color", req.getParameter("color"));
        if (nombre == null || nombre.isBlank() || nombre.strip().length() > 100
                || (color != null && !color.matches("#[0-9a-fA-F]{6}"))) {
            AuthFilter.error(resp, 400, "Revisa el nombre y el color de la categoría");
            return;
        }
        Categoria categoria = new Categoria(nombre.strip(), color == null ? "#e67e22" : color.toLowerCase(Locale.ROOT));
        try {
            if (actualizar) categoria.setIdCategoria(id(req));
        } catch (NumberFormatException e) {
            AuthFilter.error(resp, 400, "ID inválido");
            return;
        }
        if (!(actualizar ? dao.actualizar(categoria) : dao.insertar(categoria))) {
            AuthFilter.error(resp, 409, "La categoría no existe o el nombre ya está registrado");
            return;
        }
        resp.setStatus(actualizar ? 200 : 201);
        resp.getWriter().write(JsonUtil.ok(actualizar ? "Categoría actualizada" : "Categoría creada"));
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!AuthFilter.esAdmin(req)) {
            AuthFilter.error(resp, 403, "Acceso denegado");
            return;
        }
        try {
            if (dao.eliminar(id(req))) resp.getWriter().write(JsonUtil.ok("Categoría eliminada"));
            else AuthFilter.error(resp, 404, "Categoría no encontrada");
        } catch (NumberFormatException e) {
            AuthFilter.error(resp, 400, "ID inválido");
        }
    }

    private static Map<String, String> leerFormulario(HttpServletRequest req) throws IOException {
        String tipo = req.getContentType();
        if (tipo == null || !tipo.startsWith("application/x-www-form-urlencoded")) return Map.of();
        byte[] bytes = req.getInputStream().readNBytes(4097);
        if (bytes.length > 4096) throw new IllegalArgumentException();
        Map<String, String> datos = new HashMap<>();
        for (String campo : new String(bytes, StandardCharsets.UTF_8).split("&")) {
            String[] par = campo.split("=", 2);
            if (par.length == 2) {
                datos.put(URLDecoder.decode(par[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(par[1], StandardCharsets.UTF_8));
            }
        }
        return datos;
    }

    private static int id(HttpServletRequest req) {
        int id = Integer.parseInt(req.getParameter("id"));
        if (id <= 0) throw new NumberFormatException();
        return id;
    }
}
