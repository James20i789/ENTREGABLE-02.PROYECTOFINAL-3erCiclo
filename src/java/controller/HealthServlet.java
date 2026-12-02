package controller;

import Util.ConexionBD;
import Util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/api/health")
public class HealthServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        try (var con = ConexionBD.abrir();
             var ps = con.prepareStatement("""
                     SELECT (SELECT COUNT(*) FROM rol WHERE nombre_rol IN
                            ('admin', 'mozo', 'cocina', 'delivery', 'cliente')) AS roles,
                            EXISTS(SELECT 1 FROM usuario), EXISTS(SELECT 1 FROM categoria),
                            EXISTS(SELECT 1 FROM producto), EXISTS(SELECT 1 FROM venta),
                            EXISTS(SELECT 1 FROM detalle_venta), EXISTS(SELECT 1 FROM solicitud_venta)
                     """);
             var rs = ps.executeQuery()) {
            if (rs.next() && rs.getInt("roles") == 5) {
                resp.getWriter().write(JsonUtil.ok("Servicio disponible"));
                return;
            }
        } catch (SQLException e) {
            getServletContext().log("Base de datos no disponible para la comprobación de salud");
        }
        resp.setStatus(503);
        resp.getWriter().write(JsonUtil.error("Servicio no disponible"));
    }
}
