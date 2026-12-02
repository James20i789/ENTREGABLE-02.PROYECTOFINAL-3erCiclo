package controller;

import Util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;

@WebServlet("/api/sesion")
public class SesionServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        var usuario = AuthFilter.usuario(req);
        resp.getWriter().write(JsonUtil.toJson(Map.of("ok", true, "id", usuario.getIdUsuario(),
                "nombre", usuario.getNombre(), "correo", usuario.getCorreo(), "rol", AuthFilter.rol(usuario),
                "esSistema", usuario.isEsSistema())));
    }
}
