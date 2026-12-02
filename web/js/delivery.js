let cargando = false;

document.addEventListener("DOMContentLoaded", async () => {
    await mostrarPedidos();
    setInterval(mostrarPedidos, 5000);
});

async function mostrarPedidos() {
    if (cargando) return;
    cargando = true;
    const lista = document.getElementById("listaPedidos");
    const vacio = document.getElementById("vacio");
    const error = document.getElementById("errorPedidos");
    const contador = document.getElementById("contadorPedidos");

    try {
        const res = await fetch(BASE + "/api/ventas?tipo=Delivery");
        if (res.status === 401) return redirigir();
        if (!res.ok) throw new Error();
        const pedidos = (await res.json()).filter(p => ["nuevo", "listo", "en_camino"].includes(p.estado));
        contador.textContent = pedidos.length === 1 ? "1 pedido" : pedidos.length + " pedidos";
        vacio.classList.toggle("d-none", pedidos.length !== 0);
        error.classList.add("d-none");
        lista.innerHTML = pedidos.map(p => `
            <div class="col-md-4">
                <article class="card card-pedido shadow-sm p-3">
                    <h5 class="fw-bold">Pedido #${p.idVenta} · ${textoHTML(ESTADO_PEDIDO[p.estado])}</h5>
                    <div>${textoHTML(p.nombreCliente || "Cliente sin nombre")}</div>
                    <small class="text-muted">${fechaPedido(p.fechaVenta)}</small>
                    <hr class="my-2">
                    <p><b>Destino:</b> ${textoHTML(p.mesa || "Sin referencia")}</p>
                    <p><b>Detalle:</b> ${textoHTML(p.detalleTexto || "—")}</p>
                    ${p.notas ? `<p class="text-muted">${textoHTML(p.notas)}</p>` : ""}
                    <p><b>${textoHTML(p.metodoPago)}</b> · S/ ${Number(p.total).toFixed(2)}</p>
                    <div class="d-flex gap-2">${acciones(p)}</div>
                </article>
            </div>`).join("");
    } catch {
        error.classList.remove("d-none");
        vacio.classList.add("d-none");
    } finally {
        cargando = false;
    }
}

function acciones(pedido) {
    const id = pedido.idVenta;
    switch (pedido.estado) {
        case "nuevo":
            return `<button class="btn btn-success" onclick="moverPedido(this, ${id}, 'nuevo', 'pendiente')">Aceptar</button>
                    <button class="btn btn-outline-danger" onclick="moverPedido(this, ${id}, 'nuevo', 'rechazado')">Rechazar</button>`;
        case "listo":
            return `<button class="btn btn-primary" onclick="moverPedido(this, ${id}, 'listo', 'en_camino')">Tomar pedido</button>`;
        case "en_camino":
            return `<button class="btn btn-success" onclick="moverPedido(this, ${id}, 'en_camino', 'entregado')">Marcar entregado</button>`;
        default:
            return "";
    }
}

async function moverPedido(boton, id, desde, estado) {
    if (estado === "rechazado" && !window.confirm("¿Rechazar el pedido?")) return;
    boton.disabled = true;
    try {
        const params = new URLSearchParams({id, desde, estado});
        const res = await fetch(BASE + "/api/ventas?" + params, {method: "PUT"});
        if (res.status === 401) return redirigir();
        const data = await res.json();
        if (!res.ok || !data.ok) {
            await Swal.fire("No se pudo actualizar", data.mensaje || "Vuelve a intentarlo.", "error");
        }
        await mostrarPedidos();
    } catch {
        await Swal.fire("Error", "No se pudo actualizar el pedido.", "error");
    } finally {
        boton.disabled = false;
    }
}

function actualizarManual() {
    mostrarPedidos();
}
