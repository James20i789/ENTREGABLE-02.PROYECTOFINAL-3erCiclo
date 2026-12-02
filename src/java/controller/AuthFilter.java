package controller;

import Dao.IMPL.UsuarioImpl;
import Modelos.Usuario;
import Util.ConexionBD;
import Util.JsonUtil;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@WebFilter(urlPatterns = {"/pages/*", "/api/*"})
public class AuthFilter implements Filter {
    private static final Map<String, Set<String>> PAGINAS = Map.of(
            "/pages/VistaAgregarProducto.html", Set.of("admin"),
            "/pages/VistaMozo.html", Set.of("admin", "mozo"),
            "/pages/VistaCocina.html", Set.of("admin", "cocina"),
            "/pages/VistaDelivery.html", Set.of("admin", "delivery"),
            "/pages/VistaCliente.html", Set.of("cliente", "cajero"));

    private final UsuarioImpl usuarios = new UsuarioImpl();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var req = (HttpServletRequest) request;
        var resp = (HttpServletResponse) response;
        String path = req.getServletPath() + (req.getPathInfo() == null ? "" : req.getPathInfo());
        String metodo = req.getMethod();
        boolean api = path.startsWith("/api/");
        boolean lectura = "GET".equals(metodo) || "HEAD".equals(metodo);
        resp.setHeader("Cache-Control", "no-store");

        if (api) {
            resp.setContentType("application/json;charset=UTF-8");
            req.setCharacterEncoding("UTF-8");
            String origen = req.getHeader("Sec-Fetch-Site");
            if (!lectura && ("cross-site".equals(origen) || "same-site".equals(origen))) {
                error(resp, 403, "Origen no permitido");
                return;
            }
        }

        boolean publica = lectura && Set.of("/pages/FormularioRegistro.html", "/api/health",
                "/api/categorias", "/api/productos").contains(path)
                || "POST".equals(metodo) && Set.of("/api/login", "/api/usuarios/registrar", "/api/logout").contains(path);
        try {
            if (publica) {
                chain.doFilter(request, response);
                return;
            }
            Usuario acceso = usuario(req);
            Usuario usuario = acceso == null ? null : usuarios.buscarPorId(acceso.getIdUsuario());
            if (usuario == null || !usuario.isEstado()) {
                if (api) error(resp, 401, "Inicia sesión para continuar");
                else resp.sendRedirect(req.getContextPath() + "/index.html");
                return;
            }
            req.setAttribute("usuarioActual", usuario);
            if (PAGINAS.containsKey(path) && !PAGINAS.get(path).contains(rol(usuario))) {
                resp.sendError(403);
                return;
            }
            chain.doFilter(request, response);
        } catch (ConexionBD.Fallo e) {
            req.getServletContext().log("Error de base de datos en " + path, e.getCause());
            error(resp, 503, "No se pudo acceder a la base de datos");
        }
    }

    static Usuario usuario(HttpServletRequest req) {
        if (req.getAttribute("usuarioActual") instanceof Usuario actual) return actual;
        var sesion = req.getSession(false);
        return sesion == null ? null : (Usuario) sesion.getAttribute("usuario");
    }

    static String rol(Usuario usuario) {
        return usuario == null || usuario.getNombreRol() == null
                ? "" : usuario.getNombreRol().toLowerCase(Locale.ROOT);
    }

    static boolean esAdmin(HttpServletRequest req) {
        return "admin".equals(rol(usuario(req)));
    }

    static void error(HttpServletResponse resp, int estado, String mensaje) throws IOException {
        resp.setStatus(estado);
        resp.getWriter().write(JsonUtil.error(mensaje));
    }
}
