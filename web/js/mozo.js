let productos  = [];
let categorias = [];
let comanda    = [];
let ultimaSolicitud = null;

/* ================================================================
   INIT
   ================================================================ */
document.addEventListener("DOMContentLoaded", async () => {
  await verificarSesionMozo();
  await cargarCategorias();
  await cargarProductos();

  document.getElementById("buscarProducto")
    ?.addEventListener("input",  mostrarProductos);
  document.getElementById("filtroCategoria")
    ?.addEventListener("change", mostrarProductos);
  document.getElementById("filtroServicio")
    ?.addEventListener("change", () => verPedidos());
});

/* ================================================================
   SESIÓN
   ================================================================ */
async function verificarSesionMozo() {
  try {
    const res  = await fetch(BASE + "/api/sesion");
    const data = await res.json();
    if (!res.ok || !data.ok) {
      window.location.href = BASE + "/index.html"; return;
    }
    const rolesPermitidos = ["admin", "mozo"];
    if (!rolesPermitidos.includes(data.rol?.toLowerCase())) {
      window.location.href = BASE + "/index.html"; return;
    }
  } catch {
    window.location.href = BASE + "/index.html";
  }
}

/* ================================================================
   CARGAR DATOS
   ================================================================ */
async function cargarCategorias() {
  try {
    const res  = await fetch(BASE + "/api/categorias");
    categorias = await res.json();

    const select = document.getElementById("filtroCategoria");
    if (!select) return;
    select.innerHTML = `<option value="all">Todas</option>`;
    categorias.forEach(c => {
      select.innerHTML +=
        `<option value="${c.idCategoria}">${textoHTML(c.nombre)}</option>`;
    });
  } catch (e) { console.error("Error categorías:", e); }
}

async function cargarProductos() {
  try {
    const res  = await fetch(BASE + "/api/productos");
    productos  = await res.json();
    mostrarProductos();
  } catch (e) { console.error("Error productos:", e); }
}

/* ================================================================
   RENDER PRODUCTOS
   ================================================================ */
function mostrarProductos() {
  const cont   = document.getElementById("listaProductos");
  const filtro = document.getElementById("filtroCategoria")?.value || "all";
  const texto  = document.getElementById("buscarProducto")
    ?.value.toLowerCase() || "";
  if (!cont) return;

  let lista = productos.filter(p => {
    const catOK  = filtro === "all" || String(p.idCategoria) === String(filtro);
    const textOK = (p.nombre || "").toLowerCase().includes(texto);
    return catOK && textOK;
  });

  cont.innerHTML = "";

  if (lista.length === 0) {
    cont.innerHTML = `<div class="col-12 text-center text-muted py-4">
      No se encontraron productos</div>`;
    return;
  }

  lista.forEach(p => {
    const cat     = categorias.find(c => String(c.idCategoria) === String(p.idCategoria));
    const sinStock = p.stock <= 0;

    cont.innerHTML += `
      <div class="col-6 col-md-4 col-lg-3">
        <div class="card h-100 shadow-sm ${sinStock ? "opacity-50" : ""}"
             style="cursor:${sinStock ? "default" : "pointer"}"
             onclick="${sinStock ? "" : `agregar(${p.idProducto})`}">
          <span class="badge position-absolute top-0 end-0 m-2"
                style="background:${colorCategoria(cat?.color)}">
            ${textoHTML(cat?.nombre || "General")}
          </span>
          <img src="${textoHTML(urlImagen(p.imagen))}"
               class="card-img-top"
               style="height:120px;object-fit:cover"
               onerror="this.onerror=null;this.src=IMG_PH">
          <div class="card-body p-2 text-center">
            <h6 class="small mb-1">${textoHTML(p.nombre)}</h6>
            <p class="fw-bold text-primary mb-0">
              S/ ${Number(p.precio).toFixed(2)}
            </p>
            <small class="${sinStock ? "text-danger fw-bold" : "text-muted"}">
              ${sinStock ? "AGOTADO" : "Stock: " + p.stock}
            </small>
          </div>
        </div>
      </div>`;
  });
}

/* ================================================================
   COMANDA (carrito del mozo)
   ================================================================ */
function agregar(id) {
  const prod = productos.find(p => p.idProducto == id);
  if (!prod) return;

  const item = comanda.find(i => i.idProducto == id);
  const cantActual = item ? item.cantidad : 0;

  if (cantActual >= prod.stock) {
    Swal.fire("Sin stock", "No hay más unidades disponibles.", "warning");
    return;
  }

  if (item) item.cantidad++;
  else comanda.push({ ...prod, cantidad: 1 });

  actualizarComanda();
}

function actualizarComanda() {
  const cont   = document.getElementById("listaComanda");
  const total  = document.getElementById("totalPedido");
  const count  = document.getElementById("itemCount");
  if (!cont) return;

  cont.innerHTML = "";
  let totalVal = 0;
  let items    = 0;

  comanda.forEach(i => {
    const subtotal = i.precio * i.cantidad;
    totalVal += subtotal;
    items    += i.cantidad;

    cont.innerHTML += `
      <tr>
        <td>
          <strong>${textoHTML(i.nombre)}</strong><br>
          <small class="text-muted">${i.cantidad} × S/ ${Number(i.precio).toFixed(2)}</small>
        </td>
        <td class="text-end">
          S/ ${subtotal.toFixed(2)}<br>
          <button class="btn btn-sm btn-outline-danger mt-1"
                  onclick="eliminarDeComanda(${i.idProducto})">
            <i class="bi bi-trash"></i>
          </button>
        </td>
      </tr>`;
  });

  if (total) total.textContent  = "S/ " + totalVal.toFixed(2);
  if (count) count.textContent  = items + " items";
}

function eliminarDeComanda(id) {
  comanda = comanda.filter(i => i.idProducto !== id);
  actualizarComanda();
}

/* ================================================================
   FINALIZAR PEDIDO  →  POST /api/ventas
   ================================================================ */
async function finalizarPedido() {
  const mesa  = document.getElementById("mesa")?.value.trim();
  const tipo  = document.getElementById("tipoPedido")?.value || "Mesa";
  const notas = document.getElementById("notas")?.value || "";
  const pago  = document.querySelector('input[name="pago"]:checked')?.value || "Efectivo";

  if (comanda.length === 0) {
    return Swal.fire("Comanda vacía", "Agrega productos", "warning");
  }
  if (!mesa) {
    return Swal.fire("Falta dato", "Ingresa la mesa o referencia de entrega", "warning");
  }

  const boton = document.getElementById("confirmarComanda");
  if (boton.disabled) return;
  boton.disabled = true;
  try {
    const total = comanda.reduce((suma, item) => suma + item.precio * item.cantidad, 0);
    const params = new URLSearchParams({
      mesa, tipoServicio: tipo, metodoPago: pago, notas, totalEsperado: total.toFixed(2)
    });
    comanda.forEach(i => {
      params.append("idProducto", i.idProducto);
      params.append("cantidad", i.cantidad);
    });
    const contenido = params.toString();
    if (ultimaSolicitud?.contenido !== contenido) ultimaSolicitud = {contenido, clave: clavePedido()};
    params.set("claveSolicitud", ultimaSolicitud.clave);
    const res = await fetch(BASE + "/api/ventas", {method: "POST", body: params});
    const data = await res.json();

    if (!res.ok || !data.ok) {
      if (res.status === 409) {
        await cargarProductos();
        comanda = comanda.flatMap(item => {
          const disponible = productos.find(p => p.idProducto === item.idProducto);
          return disponible?.stock > 0
            ? [{...disponible, cantidad: Math.min(item.cantidad, disponible.stock)}] : [];
        });
        actualizarComanda();
      }
      await Swal.fire("Error", data.mensaje || "No se pudo registrar el pedido.", "error");
      return;
    }
    comanda = [];
    ultimaSolicitud = null;
    actualizarComanda();
    document.getElementById("mesa").value = "";
    document.getElementById("notas").value = "";
    await cargarProductos();
    await Swal.fire("Pedido enviado a cocina", `Pedido #${data.idVenta}`, "success");
  } catch {
    await Swal.fire("Error de conexión", "Vuelve a intentar para confirmar el estado de tu pedido.", "error");
  } finally {
    boton.disabled = false;
  }
}

/* ================================================================
   VER PEDIDOS ACTIVOS (modal o sección de historial)
   ================================================================ */
async function verPedidos() {
  const filtroServicio =
    document.getElementById("filtroServicio")?.value || "all";

  try {
    let url = BASE + "/api/ventas";
    /* Filtrar por tipo de servicio si no es "all" */
    if (filtroServicio !== "all") {
      url += "?tipo=" + encodeURIComponent(filtroServicio);
    }

    const res   = await fetch(url);
    if (!res.ok) throw new Error();
    const ventas = await res.json();

    if (!Array.isArray(ventas) || ventas.length === 0) {
      return Swal.fire("Sin pedidos",
        "No hay pedidos registrados aún.", "info");
    }

    /* Construir tabla en un SweetAlert2 */
    let html = `
      <div class="table-responsive" style="max-height:400px;overflow-y:auto">
        <table class="table table-sm table-hover align-middle">
          <thead class="table-light">
            <tr>
              <th>#</th><th>Mesa</th><th>Tipo</th>
              <th>Detalle</th><th>Estado</th><th>Total</th><th>Acciones</th>
            </tr>
          </thead><tbody>`;

    ventas.forEach(v => {
      const badge = badgeEstado(v.estado);
      html += `
        <tr>
          <td>${v.idVenta}</td>
          <td>${textoHTML(v.mesa || v.nombreCliente || "—")}</td>
          <td>${textoHTML(v.tipoServicio || "—")}</td>
          <td><small>${textoHTML(v.detalleTexto || "—")}</small></td>
          <td>${badge}</td>
          <td class="fw-bold">S/ ${Number(v.total).toFixed(2)}</td>
          <td>${accionesMozo(v)}</td>
        </tr>`;
    });

    html += `</tbody></table></div>`;

    Swal.fire({
      title: "Pedidos",
      html,
      width: "90%",
      confirmButtonText: "Cerrar",
      confirmButtonColor: "#0d6efd"
    });

  } catch (e) {
    Swal.fire("Error", "No se pudieron cargar los pedidos.", "error");
  }
}

/* ================================================================
   HELPER: badge de estado
   ================================================================ */
function badgeEstado(estado) {
  const mapa = {
    nuevo:     "bg-warning text-dark",
    pendiente: "bg-orange text-white",
    preparando:"bg-primary",
    listo:     "bg-success",
    entregado: "bg-secondary",
    rechazado: "bg-danger"
  };
  const cls = mapa[estado] || "bg-secondary";
  return `<span class="badge ${cls}">${textoHTML(ESTADO_PEDIDO[estado] || estado || "—")}</span>`;
}


function accionesMozo(pedido) {
  if (pedido.tipoServicio === "Delivery") return "—";
  const id = pedido.idVenta;
  if (pedido.estado === "nuevo") {
    return `<button class="btn btn-sm btn-success" onclick="actualizarPedidoMozo(${id}, 'nuevo', 'pendiente')">Aceptar</button>
            <button class="btn btn-sm btn-outline-danger" onclick="actualizarPedidoMozo(${id}, 'nuevo', 'rechazado')">Rechazar</button>`;
  }
  if (pedido.estado === "listo") {
    return `<button class="btn btn-sm btn-primary" onclick="actualizarPedidoMozo(${id}, 'listo', 'entregado')">Entregar</button>`;
  }
  return "—";
}

async function actualizarPedidoMozo(id, desde, estado) {
  if (estado === "rechazado" && !window.confirm("¿Rechazar el pedido y devolver sus unidades al stock?")) return;
  try {
    const params = new URLSearchParams({id, desde, estado});
    const res = await fetch(BASE + "/api/ventas?" + params, {method: "PUT"});
    const data = await res.json();
    if (!res.ok || !data.ok) {
      await Swal.fire("Error", data.mensaje || "No se pudo actualizar el pedido.", "error");
    }
    await cargarProductos();
    await verPedidos();
  } catch {
    await Swal.fire("Error", "No se pudo actualizar el pedido.", "error");
  }
}
