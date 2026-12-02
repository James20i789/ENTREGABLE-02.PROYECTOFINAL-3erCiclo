package controller;

import Dao.IMPL.VentaImpl;
import Modelos.DetalleVenta;
import Modelos.Venta;
import Util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@WebServlet("/api/ventas")
public class VentaServlet extends HttpServlet {
    private static final Set<String> ESTADOS = Set.of("nuevo", "pendiente", "preparando", "listo",
            "en_camino", "entregado", "rechazado");
    private static final Set<String> SERVICIOS = Set.of("Mesa", "Para Llevar", "Delivery");
    private static final Set<String> PAGOS = Set.of("Efectivo", "Yape", "Plin", "Tarjeta");
    private final VentaImpl dao = new VentaImpl();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        var usuario = AuthFilter.usuario(req);
        String rol = AuthFilter.rol(usuario);
        String reporte = req.getParameter("reporte");
        if (reporte != null) {
            if (!"admin".equals(rol)) {
                AuthFilter.error(resp, 403, "Acceso denegado");
            } else if ("ingresos".equals(reporte)) {
                resp.getWriter().write(JsonUtil.toJson(Map.of("total", dao.obtenerTotalIngresos())));
            } else {
                AuthFilter.error(resp, 400, "Reporte inválido");
            }
            return;
        }

        String idParam = req.getParameter("id");
        String estado = req.getParameter("estado");
        String tipo = req.getParameter("tipo");
        Integer id;
        try {
            id = idParam == null ? null : idPositivo(idParam);
        } catch (NumberFormatException e) {
            AuthFilter.error(resp, 400, "ID inválido");
            return;
        }
        if ((estado != null && !ESTADOS.contains(estado)) || (tipo != null && !SERVICIOS.contains(tipo))) {
            AuthFilter.error(resp, 400, "Filtro inválido");
            return;
        }
        var ventas = dao.listar(id, estado, tipo, rol, usuario.getIdUsuario());
        if (id != null) {
            if (ventas.isEmpty()) AuthFilter.error(resp, 404, "Pedido no encontrado");
            else resp.getWriter().write(JsonUtil.toJson(serializar(ventas.getFirst())));
            return;
        }
        resp.getWriter().write(JsonUtil.toJson(ventas.stream().map(this::serializar).toList()));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        var usuario = AuthFilter.usuario(req);
        String rol = AuthFilter.rol(usuario);
        boolean cliente = "cliente".equals(rol) || "cajero".equals(rol);
        if (!cliente && !Set.of("admin", "mozo").contains(rol)) {
            AuthFilter.error(resp, 403, "Tu rol no puede registrar pedidos");
            return;
        }

        String[] productos = req.getParameterValues("idProducto");
        String[] cantidades = req.getParameterValues("cantidad");
        if (productos == null || cantidades == null || productos.length == 0
                || productos.length != cantidades.length || productos.length > 50) {
            AuthFilter.error(resp, 400, "Selecciona de 1 a 50 productos");
            return;
        }

        Map<Integer, Integer> unidades = new LinkedHashMap<>();
        try {
            for (int i = 0; i < productos.length; i++) {
                int cantidad = unidades.merge(idPositivo(productos[i]), idPositivo(cantidades[i]), Math::addExact);
                if (cantidad > 999) throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException | ArithmeticException e) {
            AuthFilter.error(resp, 400, "La cantidad por producto debe estar entre 1 y 999");
            return;
        }

        String nombre = texto(req, "nombreCliente", cliente ? usuario.getNombre() : "");
        String mesa = texto(req, "mesa", "");
        String tipo = texto(req, "tipoServicio", "Mesa");
        String pago = texto(req, "metodoPago", "Efectivo");
        String notas = texto(req, "notas", "");
        if (!SERVICIOS.contains(tipo) || !PAGOS.contains(pago) || nombre.length() > 120
                || mesa.length() > 200 || notas.length() > 1000
                || (cliente && (!"Mesa".equals(tipo) || !"Efectivo".equals(pago)))
                || (!cliente && mesa.isEmpty())) {
            AuthFilter.error(resp, 400, "Revisa el servicio, pago, referencia y datos del pedido");
            return;
        }

        String clave = req.getParameter("claveSolicitud");
        if (clave != null) {
            try {
                if (!UUID.fromString(clave).toString().equals(clave)) throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                AuthFilter.error(resp, 400, "Clave de solicitud inválida");
                return;
            }
        }

        BigDecimal totalEsperado = null;
        String importe = req.getParameter("totalEsperado");
        if (importe != null) {
            try {
                totalEsperado = new BigDecimal(importe);
                if (totalEsperado.signum() < 0 || totalEsperado.scale() < 0 || totalEsperado.scale() > 2
                        || totalEsperado.precision() > 14) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                AuthFilter.error(resp, 400, "Importe inválido");
                return;
            }
        }

        Venta venta = new Venta();
        venta.setIdUsuario(usuario.getIdUsuario());
        venta.setNombreCliente(nombre.isEmpty() ? null : nombre);
        venta.setMesa(mesa.isEmpty() ? null : mesa);
        venta.setTipoServicio(tipo);
        venta.setMetodoPago(pago);
        venta.setNotas(notas.isEmpty() ? null : notas);
        venta.setEstado(cliente ? "nuevo" : "pendiente");
        var detalles = new ArrayList<DetalleVenta>();
        unidades.forEach((id, cantidad) -> detalles.add(new DetalleVenta(id, cantidad, 0)));
        venta.setDetalles(detalles);

        var pedido = dao.registrarVenta(venta, clave, totalEsperado);
        if (pedido == null) {
            AuthFilter.error(resp, 409, "Verifica el stock, la disponibilidad y el importe del pedido");
            return;
        }
        resp.setStatus(pedido.repetido() ? 200 : 201);
        resp.getWriter().write(JsonUtil.toJson(Map.of("ok", true, "mensaje", "Pedido registrado",
                "idVenta", pedido.idVenta(), "total", pedido.total())));
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        var usuario = AuthFilter.usuario(req);
        String rol = AuthFilter.rol(usuario);
        if (!Set.of("admin", "mozo", "cocina", "delivery").contains(rol)) {
            AuthFilter.error(resp, 403, "Tu rol no puede cambiar pedidos");
            return;
        }

        int id;
        Integer repartidor;
        String rep = req.getParameter("repartidor");
        String destino = req.getParameter("estado");
        try {
            id = idPositivo(req.getParameter("id"));
            repartidor = rep == null ? null : idPositivo(rep);
            if (destino == null && repartidor != null) destino = "en_camino";
            if (destino == null || !ESTADOS.contains(destino)
                    || (repartidor != null && !"en_camino".equals(destino))) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            AuthFilter.error(resp, 400, "ID, repartidor o estado inválido");
            return;
        }

        var ventas = dao.listar(id, null, null, rol, usuario.getIdUsuario());
        if (ventas.isEmpty()) {
            AuthFilter.error(resp, 404, "Pedido no encontrado");
            return;
        }
        Venta venta = ventas.getFirst();
        String actual = venta.getEstado();
        boolean delivery = "Delivery".equals(venta.getTipoServicio());
        if (!rolPermite(rol, destino, delivery)) {
            AuthFilter.error(resp, 403, "Tu rol no puede realizar ese cambio");
            return;
        }
        if (actual.equals(destino)) {
            if (repartidor != null && !repartidor.equals(venta.getIdRepartidor())) {
                AuthFilter.error(resp, 409, "El pedido ya tiene asignado a otro repartidor");
            } else {
                resp.getWriter().write(JsonUtil.ok("El pedido ya tiene ese estado"));
            }
            return;
        }
        String desde = req.getParameter("desde");
        if ((desde != null && !desde.equals(actual)) || !transicionValida(actual, destino, delivery)) {
            AuthFilter.error(resp, 409, "El pedido ya cambió o no puede pasar a ese estado");
            return;
        }

        boolean ok;
        if ("en_camino".equals(destino)) {
            int asignado = repartidor == null ? usuario.getIdUsuario() : repartidor;
            if (!"admin".equals(rol) && asignado != usuario.getIdUsuario()) {
                AuthFilter.error(resp, 403, "Solo puedes tomar el pedido con tu cuenta");
                return;
            }
            ok = dao.asignarRepartidor(id, asignado);
        } else {
            ok = dao.actualizarEstado(venta, destino);
        }
        if (!ok) {
            AuthFilter.error(resp, 409, "El pedido cambió o el repartidor no está disponible");
            return;
        }
        resp.getWriter().write(JsonUtil.ok("Estado actualizado"));
    }

    private static boolean rolPermite(String rol, String destino, boolean delivery) {
        return switch (rol) {
            case "admin" -> true;
            case "mozo" -> !delivery && Set.of("pendiente", "rechazado", "entregado").contains(destino);
            case "cocina" -> Set.of("pendiente", "preparando", "listo").contains(destino);
            case "delivery" -> delivery && Set.of("pendiente", "rechazado", "en_camino", "entregado").contains(destino);
            default -> false;
        };
    }

    private static boolean transicionValida(String actual, String destino, boolean delivery) {
        return switch (actual) {
            case "nuevo" -> Set.of("pendiente", "rechazado").contains(destino);
            case "pendiente" -> "preparando".equals(destino);
            case "preparando" -> Set.of("pendiente", "listo").contains(destino);
            case "listo" -> "preparando".equals(destino) || (delivery ? "en_camino" : "entregado").equals(destino);
            case "en_camino" -> delivery && "entregado".equals(destino);
            default -> false;
        };
    }

    private Map<String, Object> serializar(Venta venta) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("idVenta", venta.getIdVenta());
        datos.put("nombreCliente", venta.getNombreCliente());
        datos.put("mesa", venta.getMesa());
        datos.put("tipoServicio", venta.getTipoServicio());
        datos.put("metodoPago", venta.getMetodoPago());
        datos.put("estado", venta.getEstado());
        datos.put("notas", venta.getNotas());
        datos.put("total", venta.getTotal());
        datos.put("fechaVenta", venta.getFechaVenta() == null ? null : venta.getFechaVenta().toInstant().toString());
        datos.put("detalleTexto", venta.getDetalleTexto());
        return datos;
    }

    private static int idPositivo(String valor) {
        int id = Integer.parseInt(valor);
        if (id <= 0) throw new NumberFormatException();
        return id;
    }

    private static String texto(HttpServletRequest req, String campo, String defecto) {
        String valor = req.getParameter(campo);
        return valor == null || valor.isBlank() ? defecto : valor.strip();
    }
}
