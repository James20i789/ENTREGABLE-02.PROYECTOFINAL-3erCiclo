/* 
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/JSP_Servlet/JavaScript.js to edit this template
 */

let cargando = false;
document.addEventListener("DOMContentLoaded", async () => {
    await renderCocina();
    setInterval(renderCocina, 3000);
});

async function renderCocina() {
    if (cargando) return;
    cargando = true;
    const error = document.getElementById("errorCocina");
    try {
        const res = await fetch(BASE + "/api/ventas");
        if (res.status === 401) return redirigir();
        if (!res.ok) throw new Error();
        const pedidos = (await res.json()).reverse();
        pintar("colPendientes", pedidos.filter(p => p.estado === "pendiente"));
        pintar("colPreparacion", pedidos.filter(p => p.estado === "preparando"));
        pintar("colListos", pedidos.filter(p => p.estado === "listo"));
        error.hidden = true;
    } catch {
        error.hidden = false;
    } finally {
        cargando = false;
    }
}

/* ── PINTAR COLUMNA ───────────────────────────────────────────── */
function pintar(id, lista) {
    const cont = document.getElementById(id);
    if (!cont)
        return;
    cont.innerHTML = "";

    if (lista.length === 0) {
        cont.innerHTML = `<p style="text-align:center;color:#9ca3af;margin-top:1rem">Sin pedidos</p>`;
        return;
    }

    lista.forEach(p => {
        const hora = fechaPedido(p.fechaVenta);

        cont.innerHTML += `
      <div class="card big-card">
        <div class="top">
          <strong>🪑 ${textoHTML(p.mesa || p.nombreCliente || "Sin referencia")}</strong>
          <span>⏰ ${hora}</span>
        </div>
        <div class="body">
          🍽️ <b>Pedido:</b> ${textoHTML(p.detalleTexto || "—")}<br>
          📦 <b>Tipo:</b>   ${textoHTML(p.tipoServicio || "—")}<br>
          💳 <b>Método:</b> ${textoHTML(p.metodoPago || "—")}<br>
          💰 <b>Total:</b>  S/ ${Number(p.total).toFixed(2)}
          ${p.notas ? `<br>📝 <b>Notas:</b> ${textoHTML(p.notas)}` : ""}
        </div>
        <div class="bottom">
          <div>${botonesAccion(p)}</div>
          <button onclick="imprimirPedido(${p.idVenta})" class="btn-print">
            🧾 Imprimir
          </button>
        </div>
      </div>`;
    });
}

/* ── BOTONES POR ESTADO ───────────────────────────────────────── */
function botonesAccion(p) {
    if (p.estado === "pendiente") {
        return `<button class="btn-prep"
              onclick="cambiarEstado(${p.idVenta}, '${p.estado}', 'preparando')">
              🔵 Preparación
            </button>`;
    }
    if (p.estado === "preparando") {
        return `
      <button class="btn-ok"
              onclick="cambiarEstado(${p.idVenta}, '${p.estado}', 'listo')">✅ Listo</button>
      <button class="btn-cancel"
              onclick="cambiarEstado(${p.idVenta}, '${p.estado}', 'pendiente')">↩ Regresar</button>`;
    }
    if (p.estado === "listo") {
        return `<button class="btn-cancel"
              onclick="cambiarEstado(${p.idVenta}, '${p.estado}', 'preparando')">↩ Volver</button>`;
    }
    return "";
}

/* ── CAMBIAR ESTADO ───────────────────────────────────────────── */
async function cambiarEstado(idVenta, desde, nuevoEstado) {
    try {
        const res = await fetch(
                `${BASE}/api/ventas?id=${idVenta}&desde=${desde}&estado=${nuevoEstado}`,
                {method: "PUT"}
        );
        const data = await res.json();
        if (!res.ok || !data.ok)
            window.alert(data.mensaje || "No se pudo cambiar el estado");
        await renderCocina();
    } catch (e) {
        window.alert("No se pudo cambiar el estado del pedido.");
    }
}

/* ── IMPRIMIR TICKET ──────────────────────────────────────────── */
async function imprimirPedido(idVenta) {
    const ventana = window.open("", "_blank", "width=400,height=600");
    if (!ventana) return window.alert("El navegador bloqueó la ventana de impresión");
    try {
        const res = await fetch(`${BASE}/api/ventas?id=${idVenta}`);
        if (!res.ok) throw new Error("No se pudo cargar el pedido");
        const p = await res.json();
        const hora = fechaPedido(p.fechaVenta);
        ventana.document.write(`
      <!DOCTYPE html><html><head>
        <meta charset="UTF-8">
        <title>Ticket #${p.idVenta}</title>
        <style>
          body { font-family: monospace; padding: 12px; font-size: 13px; }
          h2   { text-align: center; }
          hr   { border: 1px dashed #000; }
          .fila { display:flex; justify-content:space-between; }
        </style>
      </head><body>
        <h2>🍽️ EL BATÁN</h2>
        <p style="text-align:center">Pedido #${p.idVenta}</p>
        <hr>
        <div class="fila"><span><b>Mesa:</b></span>   <span>${textoHTML(p.mesa || "—")}</span></div>
        <div class="fila"><span><b>Tipo:</b></span>   <span>${textoHTML(p.tipoServicio || "—")}</span></div>
        <div class="fila"><span><b>Pago:</b></span>   <span>${textoHTML(p.metodoPago || "—")}</span></div>
        <div class="fila"><span><b>Total:</b></span>  <span>S/ ${Number(p.total).toFixed(2)}</span></div>
        <hr>
        <p><b>Detalle:</b><br>${textoHTML(p.detalleTexto || "—")}</p>
        ${p.notas ? `<p><b>Notas:</b> ${textoHTML(p.notas)}</p>` : ""}
        <hr>
        <p style="text-align:center"><small>${hora}</small></p>
        <script>window.print(); window.close();<\/script>
      </body></html>`);
        ventana.document.close();
    } catch (e) {
        ventana.close();
        alert("No se pudo generar el ticket: " + e.message);
    }
}

/* ── SALIR ────────────────────────────────────────────────────── */
function salir() {
    cerrarSesion();
}
