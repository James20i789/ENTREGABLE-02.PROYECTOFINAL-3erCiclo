package controller;

import Dao.IMPL.UsuarioImpl;
import Modelos.Usuario;
import Util.CrearUsuario;
import Util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;

@WebServlet(urlPatterns = {"/api/usuarios", "/api/usuarios/registrar"})
public class UsuarioServlet extends HttpServlet {
    private final UsuarioImpl dao = new UsuarioImpl();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!"/api/usuarios".equals(req.getServletPath())) {
            AuthFilter.error(resp, 405, "Método no permitido");
            return;
        }
        if (!AuthFilter.esAdmin(req)) {
            AuthFilter.error(resp, 403, "Acceso denegado");
            return;
        }
        String rol = req.getParameter("rol");
        resp.getWriter().write(JsonUtil.toJson(rol == null || rol.isBlank() ? dao.listarTodos() : dao.listarPorRol(rol)));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!"/api/usuarios/registrar".equals(req.getServletPath())) {
            AuthFilter.error(resp, 405, "Método no permitido");
            return;
        }
        String nombre = campo(req, "nombre");
        String correo = campo(req, "correo").toLowerCase(Locale.ROOT);
        String password = req.getParameter("password");
        String direccion = campo(req, "direccion");
        if (nombre.length() < 3 || nombre.length() > 120 || !CrearUsuario.correoValido(correo)
                || password == null || password.isBlank() || password.length() < 8 || password.length() > 128
                || direccion.length() < 10 || direccion.length() > 255) {
            AuthFilter.error(resp, 400, "Revisa el nombre, correo, contraseña (8 a 128 caracteres) y dirección");
            return;
        }

        Usuario usuario = new Usuario();
        usuario.setNombre(nombre);
        usuario.setCorreo(correo);
        usuario.setPassword(password);
        usuario.setDireccion(direccion);
        if (!dao.registrar(usuario)) {
            AuthFilter.error(resp, 409, "El correo ya está registrado");
            return;
        }
        resp.setStatus(201);
        resp.getWriter().write(JsonUtil.ok("Registro exitoso"));
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!"/api/usuarios".equals(req.getServletPath())) {
            AuthFilter.error(resp, 405, "Método no permitido");
            return;
        }
        if (!AuthFilter.esAdmin(req)) {
            AuthFilter.error(resp, 403, "Acceso denegado");
            return;
        }
        try {
            int id = Integer.parseInt(req.getParameter("id"));
            if (id <= 0) throw new NumberFormatException();
            if (!dao.eliminar(id)) {
                AuthFilter.error(resp, 404, "Cuenta no encontrada o protegida");
                return;
            }
            resp.getWriter().write(JsonUtil.ok("Usuario eliminado"));
        } catch (NumberFormatException e) {
            AuthFilter.error(resp, 400, "ID inválido");
        }
    }

    private static String campo(HttpServletRequest req, String nombre) {
        String valor = req.getParameter(nombre);
        return valor == null ? "" : valor.strip();
    }
}
