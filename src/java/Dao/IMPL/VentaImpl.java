package Dao.IMPL;

import Interface.IVenta;
import Modelos.DetalleVenta;
import Modelos.Venta;
import Util.ConexionBD;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class VentaImpl implements IVenta {
    private static final BigDecimal TOTAL_MAXIMO = new BigDecimal("999999999999.99");
    private static final String SELECCION = """
            SELECT v.*, COALESCE(v.nombre_cliente, u.nombre) AS cliente_display,
                   (SELECT GROUP_CONCAT(CONCAT(d.cantidad, 'x ', p.nombre) ORDER BY d.id_detalle SEPARATOR ', ')
                    FROM detalle_venta d JOIN producto p ON p.id_producto = d.id_producto
                    WHERE d.id_venta = v.id_venta) AS detalle_txt
            FROM venta v LEFT JOIN usuario u ON u.id_usuario = v.id_usuario
            """;


    @Override
    public Pedido registrarVenta(Venta venta, String clave, BigDecimal totalEsperado) {
        String actualizarStock = """
                UPDATE producto SET stock = stock - ?
                WHERE id_producto = ? AND estado = TRUE AND stock >= ?
                """;
        String insertarVenta = """
                INSERT INTO venta (id_usuario, nombre_cliente, mesa, tipo_servicio, metodo_pago, estado, notas, total)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String insertarDetalle = """
                INSERT INTO detalle_venta (id_venta, id_producto, cantidad, precio_unitario, subtotal)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (Connection con = ConexionBD.abrir()) {
            con.setAutoCommit(false);
            try {
                if (clave != null) {
                    Pedido previo = reservarSolicitud(con, venta.getIdUsuario(), clave);
                    if (previo != null) {
                        con.commit();
                        return previo;
                    }
                }

                List<DetalleVenta> detalles = new ArrayList<>(venta.getDetalles());
                detalles.sort(Comparator.comparingInt(DetalleVenta::getIdProducto));
                Map<DetalleVenta, BigDecimal> precios = new LinkedHashMap<>();
                BigDecimal total = BigDecimal.ZERO;
                try (var stock = con.prepareStatement(actualizarStock);
                     var precio = con.prepareStatement("SELECT precio FROM producto WHERE id_producto = ? FOR UPDATE")) {
                    for (DetalleVenta detalle : detalles) {
                        stock.setInt(1, detalle.getCantidad());
                        stock.setInt(2, detalle.getIdProducto());
                        stock.setInt(3, detalle.getCantidad());
                        if (stock.executeUpdate() != 1) {
                            con.rollback();
                            return null;
                        }

                        precio.setInt(1, detalle.getIdProducto());
                        try (var rs = precio.executeQuery()) {
                            if (!rs.next()) throw new SQLException("Producto ausente durante la venta");
                            BigDecimal importe = rs.getBigDecimal(1);
                            precios.put(detalle, importe);
                            total = total.add(importe.multiply(BigDecimal.valueOf(detalle.getCantidad())));
                        }
                    }
                }
                if (total.compareTo(TOTAL_MAXIMO) > 0 || (totalEsperado != null && total.compareTo(totalEsperado) != 0)) {
                    con.rollback();
                    return null;
                }

                int idVenta;
                try (var ps = con.prepareStatement(insertarVenta, Statement.RETURN_GENERATED_KEYS)) {
                    if (venta.getIdUsuario() == null) ps.setNull(1, Types.INTEGER);
                    else ps.setInt(1, venta.getIdUsuario());
                    ps.setString(2, venta.getNombreCliente());
                    ps.setString(3, venta.getMesa());
                    ps.setString(4, venta.getTipoServicio());
                    ps.setString(5, venta.getMetodoPago());
                    ps.setString(6, venta.getEstado());
                    ps.setString(7, venta.getNotas());
                    ps.setBigDecimal(8, total);
                    ps.executeUpdate();
                    try (ResultSet claves = ps.getGeneratedKeys()) {
                        if (!claves.next()) throw new SQLException("No se obtuvo el ID de la venta");
                        idVenta = claves.getInt(1);
                    }
                }

                try (var ps = con.prepareStatement(insertarDetalle)) {
                    for (var linea : precios.entrySet()) {
                        DetalleVenta detalle = linea.getKey();
                        BigDecimal precio = linea.getValue();
                        ps.setInt(1, idVenta);
                        ps.setInt(2, detalle.getIdProducto());
                        ps.setInt(3, detalle.getCantidad());
                        ps.setBigDecimal(4, precio);
                        ps.setBigDecimal(5, precio.multiply(BigDecimal.valueOf(detalle.getCantidad())));
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                if (clave != null) {
                    try (var ps = con.prepareStatement(
                            "UPDATE solicitud_venta SET id_venta = ? WHERE id_usuario = ? AND clave = ?")) {
                        ps.setInt(1, idVenta);
                        ps.setInt(2, venta.getIdUsuario());
                        ps.setString(3, clave);
                        ps.executeUpdate();
                    }
                }
                con.commit();
                return new Pedido(idVenta, total, false);
            } catch (SQLException | RuntimeException e) {
                try {
                    con.rollback();
                } catch (SQLException errorRollback) {
                    e.addSuppressed(errorRollback);
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
    }

    private Pedido reservarSolicitud(Connection con, int usuario, String clave) throws SQLException {
        try (var ps = con.prepareStatement("""
                INSERT INTO solicitud_venta (id_usuario, clave) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE clave = solicitud_venta.clave
                """)) {
            ps.setInt(1, usuario);
            ps.setString(2, clave);
            ps.executeUpdate();
        }
        try (var ps = con.prepareStatement("""
                SELECT v.id_venta, v.total FROM solicitud_venta s
                JOIN venta v ON v.id_venta = s.id_venta WHERE s.id_usuario = ? AND s.clave = ?
                """)) {
            ps.setInt(1, usuario);
            ps.setString(2, clave);
            try (var rs = ps.executeQuery()) {
                return rs.next() ? new Pedido(rs.getInt(1), rs.getBigDecimal(2), true) : null;
            }
        }
    }

    @Override
    public boolean actualizarEstado(Venta venta, String nuevoEstado) {
        try (var con = ConexionBD.abrir()) {
            con.setAutoCommit(false);
            try (var ps = con.prepareStatement("UPDATE venta SET estado = ? WHERE id_venta = ? AND estado = ?")) {
                ps.setString(1, nuevoEstado);
                ps.setInt(2, venta.getIdVenta());
                ps.setString(3, venta.getEstado());
                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return false;
                }
                if ("rechazado".equals(nuevoEstado)) {
                    try (var devolver = con.prepareStatement("""
                            UPDATE producto p JOIN (
                                SELECT id_producto, SUM(cantidad) AS cantidad FROM detalle_venta
                                WHERE id_venta = ? GROUP BY id_producto
                            ) d ON d.id_producto = p.id_producto
                            SET p.stock = p.stock + d.cantidad
                            """)) {
                        devolver.setInt(1, venta.getIdVenta());
                        devolver.executeUpdate();
                    }
                }
                con.commit();
                return true;
            } catch (SQLException e) {
                try {
                    con.rollback();
                } catch (SQLException errorRollback) {
                    e.addSuppressed(errorRollback);
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
    }

    @Override
    public boolean asignarRepartidor(int idVenta, int idRepartidor) {
        String sql = """
                UPDATE venta v JOIN usuario u ON u.id_usuario = ?
                JOIN rol r ON r.id_rol = u.id_rol AND r.nombre_rol = 'delivery'
                SET v.id_repartidor = u.id_usuario, v.estado = 'en_camino'
                WHERE v.id_venta = ? AND v.tipo_servicio = 'Delivery' AND v.estado = 'listo'
                      AND u.estado = TRUE
                """;
        try (var con = ConexionBD.abrir(); var ps = con.prepareStatement(sql)) {
            ps.setInt(1, idRepartidor);
            ps.setInt(2, idVenta);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
    }

    @Override
    public List<Venta> listar(Integer id, String estado, String tipo, String rol, int usuario) {
        List<Venta> ventas = new ArrayList<>();
        StringBuilder sql = new StringBuilder(SELECCION).append(" WHERE 1=1");
        List<Object> parametros = new ArrayList<>();
        if (id != null) {
            sql.append(" AND v.id_venta = ?");
            parametros.add(id);
        }
        if (estado != null) {
            sql.append(" AND v.estado = ?");
            parametros.add(estado);
        }
        if (tipo != null) {
            sql.append(" AND v.tipo_servicio = ?");
            parametros.add(tipo);
        }
        switch (rol) {
            case "admin", "mozo" -> {}
            case "cocina" -> sql.append(" AND v.estado IN ('pendiente', 'preparando', 'listo')");
            case "delivery" -> {
                sql.append(" AND v.tipo_servicio = 'Delivery' AND (v.estado IN ('nuevo', 'listo')"
                        + " OR (v.estado IN ('en_camino', 'entregado') AND v.id_repartidor = ?))");
                parametros.add(usuario);
            }
            default -> {
                sql.append(" AND v.id_usuario = ?");
                parametros.add(usuario);
            }
        }
        sql.append(" ORDER BY v.fecha_venta DESC, v.id_venta DESC");
        try (var con = ConexionBD.abrir(); var ps = con.prepareStatement(sql.toString())) {
            // El límite de detalle debe cubrir el nombre y la cantidad de hasta 50 productos.
            try (var config = con.createStatement()) {
                config.execute("SET SESSION group_concat_max_len = 32768");
            }
            for (int i = 0; i < parametros.size(); i++) {
                ps.setObject(i + 1, parametros.get(i));
            }
            try (var rs = ps.executeQuery()) {
                while (rs.next()) ventas.add(mapearVenta(rs));
            }
            return ventas;
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
    }

    @Override
    public BigDecimal obtenerTotalIngresos() {
        String sql = "SELECT COALESCE(SUM(total), 0) FROM venta WHERE estado = 'entregado'";
        try (var con = ConexionBD.abrir(); var ps = con.prepareStatement(sql); var rs = ps.executeQuery()) {
            rs.next();
            return rs.getBigDecimal(1);
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
    }

    /* ================================================================
     *  REPORTE: VENTAS POR DÍA (GROUP BY + SUM + ORDER BY)
     * ================================================================ */
    @Override
    public List<Map<String, Object>> reporteVentasPorDia() {
        List<Map<String, Object>> lista = new ArrayList<>();
        String sql = "SELECT DATE(fecha_venta) AS dia, "
                + "COUNT(*) AS cantidad_pedidos, "
                + "SUM(total) AS ingresos_totales, "
                + "AVG(total) AS ticket_promedio "
                + "FROM venta "
                + "WHERE estado = 'entregado' "
                + "GROUP BY DATE(fecha_venta) "
                + "ORDER BY dia DESC "
                + "LIMIT 30";
        try (Connection con = ConexionBD.abrir();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> fila = new LinkedHashMap<>();
                fila.put("dia", rs.getString("dia"));
                fila.put("cantidad_pedidos", rs.getInt("cantidad_pedidos"));
                fila.put("ingresos_totales", rs.getDouble("ingresos_totales"));
                fila.put("ticket_promedio", rs.getDouble("ticket_promedio"));
                lista.add(fila);
            }
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
        return lista;
    }

    /* ================================================================
     *  REPORTE: PRODUCTOS MÁS VENDIDOS (JOIN + GROUP BY + SUM + ORDER BY + LIMIT)
     * ================================================================ */
    @Override
    public List<Map<String, Object>> reporteProductosMasVendidos(int limite) {
        List<Map<String, Object>> lista = new ArrayList<>();
        String sql = "SELECT p.nombre AS producto, "
                + "c.nombre AS categoria, "
                + "SUM(dv.cantidad) AS total_vendido, "
                + "SUM(dv.subtotal) AS total_ingresos "
                + "FROM detalle_venta dv "
                + "JOIN venta v ON v.id_venta = dv.id_venta AND v.estado = 'entregado' "
                + "JOIN producto p ON dv.id_producto = p.id_producto "
                + "LEFT JOIN categoria c ON p.id_categoria = c.id_categoria "
                + "GROUP BY p.id_producto, p.nombre, c.nombre "
                + "ORDER BY total_vendido DESC "
                + "LIMIT ?";
        try (Connection con = ConexionBD.abrir();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, limite);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> fila = new LinkedHashMap<>();
                    fila.put("producto", rs.getString("producto"));
                    fila.put("categoria", rs.getString("categoria"));
                    fila.put("total_vendido", rs.getInt("total_vendido"));
                    fila.put("total_ingresos", rs.getDouble("total_ingresos"));
                    lista.add(fila);
                }
            }
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
        return lista;
    }

    /* ================================================================
     *  REPORTE: INGRESOS POR CATEGORÍA (JOIN + GROUP BY + SUM)
     * ================================================================ */
    @Override
    public List<Map<String, Object>> reporteIngresosPorCategoria() {
        List<Map<String, Object>> lista = new ArrayList<>();
        String sql = "SELECT c.nombre AS categoria, c.color, "
                + "COUNT(DISTINCT p.id_producto) AS cantidad_productos, "
                + "COALESCE(SUM(CASE WHEN v.estado = 'entregado' THEN dv.subtotal END), 0) AS ingresos_generados "
                + "FROM categoria c "
                + "LEFT JOIN producto p ON p.id_categoria = c.id_categoria "
                + "LEFT JOIN detalle_venta dv ON dv.id_producto = p.id_producto "
                + "LEFT JOIN venta v ON v.id_venta = dv.id_venta "
                + "GROUP BY c.id_categoria, c.nombre, c.color "
                + "ORDER BY ingresos_generados DESC";
        try (Connection con = ConexionBD.abrir();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> fila = new LinkedHashMap<>();
                fila.put("categoria", rs.getString("categoria"));
                fila.put("color", rs.getString("color"));
                fila.put("cantidad_productos", rs.getInt("cantidad_productos"));
                fila.put("ingresos_generados", rs.getDouble("ingresos_generados"));
                lista.add(fila);
            }
        } catch (SQLException e) {
            throw new ConexionBD.Fallo(e);
        }
        return lista;
    }

    private Venta mapearVenta(ResultSet rs) throws SQLException {
        Venta venta = new Venta();
        venta.setIdVenta(rs.getInt("id_venta"));
        venta.setIdUsuario(rs.getObject("id_usuario", Integer.class));
        venta.setIdRepartidor(rs.getObject("id_repartidor", Integer.class));
        venta.setNombreCliente(rs.getString("cliente_display"));
        venta.setMesa(rs.getString("mesa"));
        venta.setTipoServicio(rs.getString("tipo_servicio"));
        venta.setMetodoPago(rs.getString("metodo_pago"));
        venta.setEstado(rs.getString("estado"));
        venta.setNotas(rs.getString("notas"));
        venta.setTotal(rs.getDouble("total"));
        venta.setFechaVenta(rs.getTimestamp("fecha_venta"));
        venta.setDetalleTexto(rs.getString("detalle_txt"));
        return venta;
    }
}
