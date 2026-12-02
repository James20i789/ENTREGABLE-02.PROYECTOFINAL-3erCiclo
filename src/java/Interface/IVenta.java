package Interface;

import Modelos.Venta;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface IVenta {
    record Pedido(int idVenta, BigDecimal total, boolean repetido) {}

    Pedido registrarVenta(Venta venta, String clave, BigDecimal totalEsperado);

    boolean actualizarEstado(Venta venta, String nuevoEstado);

    boolean asignarRepartidor(int idVenta, int idRepartidor);

    List<Venta> listar(Integer id, String estado, String tipo, String rol, int usuario);

    BigDecimal obtenerTotalIngresos();

    List<Map<String, Object>> reporteVentasPorDia();

    List<Map<String, Object>> reporteProductosMasVendidos(int limite);

    List<Map<String, Object>> reporteIngresosPorCategoria();
}
