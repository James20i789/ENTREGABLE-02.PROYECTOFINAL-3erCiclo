package controller;

import Dao.IMPL.UsuarioImpl;
import Util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

@WebServlet("/api/login")
public class LoginServlet extends HttpServlet {
    private static final Set<String> ROLES = Set.of("admin", "mozo", "cocina", "delivery", "cliente", "cajero");
    private final UsuarioImpl dao = new UsuarioImpl();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String identificador = req.getParameter("identificador");
        String password = req.getParameter("password");
        if (identificador == null || identificador.isBlank() || identificador.length() > 254
                || password == null || password.isBlank() || password.length() > 128) {
            AuthFilter.error(resp, 400, "Datos de acceso inválidos");
            return;
        }
        var usuario = dao.login(identificador.strip(), password);
        if (usuario == null || !usuario.isEstado() || !ROLES.contains(AuthFilter.rol(usuario))) {
            AuthFilter.error(resp, 401, "Credenciales incorrectas");
            return;
        }

        var sesion = req.getSession(false);
        if (sesion != null) sesion.invalidate();
        req.getSession().setAttribute("usuario", usuario);
        resp.getWriter().write(JsonUtil.toJson(Map.of("ok", true,
                "id", usuario.getIdUsuario(), "nombre", usuario.getNombre(), "rol", AuthFilter.rol(usuario))));
    }
}
