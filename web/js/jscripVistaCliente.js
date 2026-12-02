/* 
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/JSP_Servlet/JavaScript.js to edit this template
 */


let productos = [];
let categorias = [];
let carrito = [];
let productoActual = null;
let confirmando = false;
let ultimaSolicitud = null;

/* ── INIT ─────────────────────────────────────────────────────── */
document.addEventListener("DOMContentLoaded", async () => {
    await verificarSesionCliente();
    await cargarCategorias();
    await cargarProductos();
    actualizarCarritoUI();
});

/* ── SESIÓN ───────────────────────────────────────────────────── */
async function verificarSesionCliente() {
    try {
        const res = await fetch(BASE + "/api/sesion");
        const data = await res.json();
        if (!res.ok || !data.ok) {
            redirigir();
            return;
        }
        const el = document.getElementById("userName");
        if (el)
            el.textContent = "👋 Hola, " + (data.nombre?.split(" ")[0] || "Cliente");
    } catch {
        redirigir();
    }
}

/* ── CARGAR DATOS ─────────────────────────────────────────────── */
async function cargarCategorias() {
    try {
        const res = await fetch(BASE + "/api/categorias");
        categorias = await res.json();
        if (!Array.isArray(categorias))
            categorias = [];
        renderFiltrosCategorias();
    } catch (e) {
        console.error("Error categorías:", e);
    }
}

async function cargarProductos(filtro = "all") {
    try {
        let url = BASE + "/api/productos";
        if (filtro !== "all")
            url += "?categoria=" + filtro;
        const res = await fetch(url);
        if (!res.ok) throw new Error("No se pudo cargar el catálogo");
        productos = await res.json();
        if (!Array.isArray(productos))
            productos = [];
        renderProductos();
    } catch (e) {
        console.error("Error productos:", e);
}
}

/* ── RENDER ───────────────────────────────────────────────────── */
function renderFiltrosCategorias() {
    const cont = document.getElementById("categoryFilters");
    if (!cont)
        return;

    cont.innerHTML = `<button class="btn btn-sm active" data-cat="all">🍽️ Todos</button>`;
    categorias.forEach(c => {
        cont.innerHTML += `
      <button class="btn btn-sm" data-cat="${c.idCategoria}"
              style="background:${colorCategoria(c.color)}22;border:1px solid ${colorCategoria(c.color)}">
        ${textoHTML(c.nombre)}
      </button>`;
    });

    cont.querySelectorAll(".btn").forEach(btn => {
        btn.onclick = () => {
            cont.querySelectorAll(".btn").forEach(b => b.classList.remove("active"));
            btn.classList.add("active");
            cargarProductos(btn.dataset.cat);
        };
    });
}

function renderProductos() {
    const grid = document.getElementById("productsGrid");
    const empty = document.getElementById("emptyProducts");
    if (!grid)
        return;

    if (productos.length === 0) {
        grid.innerHTML = "";
        empty?.classList.remove("d-none");
        return;
    }
    empty?.classList.add("d-none");
    grid.innerHTML = "";

    productos.forEach(p => {
        const cat = categorias.find(c => c.idCategoria == p.idCategoria);
        const sinStock = p.stock <= 0;
        const img = urlImagen(p.imagen);

        grid.innerHTML += `
      <div class="product-card ${sinStock ? "opacity-75" : ""}"
           onclick="${sinStock ? "" : `abrirModal(${p.idProducto})`}">
        <button class="add-cart-btn"
                onclick="agregarDesdeCard(event, ${p.idProducto})"
                ${sinStock ? "disabled" : ""}>
          <i class="bi ${sinStock ? "bi-slash-circle" : "bi-cart-plus"}"></i>
        </button>
        <img src="${textoHTML(img)}" alt="${textoHTML(p.nombre)}"
             onerror="this.onerror=null;this.src=IMG_PH">
        <div class="card-body">
          <h6>${textoHTML(p.nombre)}</h6>
          <span class="badge mb-2" style="background:${colorCategoria(cat?.color)}">
            ${textoHTML(cat?.nombre || "General")}
          </span>
          <p class="price">S/ ${Number(p.precio).toFixed(2)}</p>
          <p class="stock-text ${sinStock ? "text-danger fw-bold" : "text-muted"}">
            ${sinStock ? "AGOTADO" : "Stock: " + p.stock}
          </p>
        </div>
      </div>`;
    });
}

/* ── MODAL PRODUCTO ───────────────────────────────────────────── */
function abrirModal(id) {
    productoActual = productos.find(p => p.idProducto == id);
    if (!productoActual)
        return;

    const cat = categorias.find(c => c.idCategoria == productoActual.idCategoria);

    document.getElementById("modalImg").src
            = urlImagen(productoActual.imagen);
    document.getElementById("modalNombre").textContent
            = productoActual.nombre;
    document.getElementById("modalCategoria").textContent
            = cat?.nombre || "General";
    document.getElementById("modalDescripcion").textContent
            = productoActual.descripcion || "Sin descripción.";
    document.getElementById("modalPrecio").textContent
            = "S/ " + Number(productoActual.precio).toFixed(2);

    new bootstrap.Modal(document.getElementById("modalProducto")).show();
}

function agregarAlCarrito() {
    if (productoActual && validarStock(productoActual)) {
        insertarAlCarrito(productoActual);
        bootstrap.Modal.getInstance(document.getElementById("modalProducto"))?.hide();
    }
}

function agregarDesdeCard(e, id) {
    e.stopPropagation();
    const prod = productos.find(p => p.idProducto == id);
    if (prod && validarStock(prod))
        insertarAlCarrito(prod);
}

/* ── CARRITO ──────────────────────────────────────────────────── */
function validarStock(prod) {
    const item = carrito.find(i => i.idProducto === prod.idProducto);
    const cant = item ? item.cantidad : 0;
    if (prod.stock <= 0) {
        Swal.fire("Agotado", "Este producto no tiene stock.", "error");
        return false;
    }
    if (cant >= prod.stock) {
        Swal.fire("Límite de stock",
                `Solo hay ${prod.stock} unidades disponibles.`, "warning");
        return false;
    }
    return true;
}

function insertarAlCarrito(prod) {
    const item = carrito.find(i => i.idProducto === prod.idProducto);
    if (item)
        item.cantidad++;
    else
        carrito.push({...prod, cantidad: 1});
    actualizarCarritoUI();
    Swal.mixin({toast: true, position: "top-end",
        showConfirmButton: false, timer: 1800, timerProgressBar: true})
            .fire({icon: "success", titleText: `${prod.nombre} agregado 🛒`});
}

function actualizarCarritoUI() {
    const total = carrito.reduce((a, i) => a + i.cantidad, 0);
    const el = document.getElementById("cartItems");
    if (el)
        el.textContent = total;
}

/* ── CARRITO Y CONFIRMACIÓN ── */
async function finalizarPedido() {
    if (confirmando) return;
    if (carrito.length === 0) return Swal.fire("Carrito vacío", "Agrega productos primero.", "info");
    confirmando = true;

    try {
        const {isConfirmed, value: nombre} = await Swal.fire({
            title: "Confirmar pedido",
            html: `
                <div class="text-start">
                    ${carrito.map(p => `
                        <div class="d-flex justify-content-between align-items-center gap-2 border-bottom py-2">
                            <span>${textoHTML(p.nombre)} · S/ ${Number(p.precio).toFixed(2)}</span>
                            <input type="number" min="0" max="${Math.min(p.stock, 999)}" value="${p.cantidad}"
                                   data-producto="${p.idProducto}" class="form-control form-control-sm w-auto"
                                   aria-label="Cantidad de ${textoHTML(p.nombre)}">
                        </div>`).join("")}
                    <small class="text-muted d-block">Ingresa 0 para quitar un producto.</small>
                    <p id="totalCarrito" class="text-end fw-bold mt-2"></p>
                </div>`,
            input: "text",
            inputLabel: "Tu nombre para el pedido",
            inputAttributes: {maxlength: "120"},
            showCancelButton: true,
            confirmButtonText: "Confirmar",
            cancelButtonText: "Seguir comprando",
            didOpen: () => {
                const ventana = Swal.getPopup();
                const inputs = Array.from(ventana.querySelectorAll("[data-producto]"));
                const actualizarTotal = () => {
                    const total = inputs.reduce((suma, input) => {
                        const p = carrito.find(item => item.idProducto === Number(input.dataset.producto));
                        return suma + p.precio * (Number(input.value) || 0);
                    }, 0);
                    ventana.querySelector("#totalCarrito").textContent = "Total S/ " + total.toFixed(2);
                };
                inputs.forEach(input => input.addEventListener("input", actualizarTotal));
                actualizarTotal();
            },
            inputValidator: valor => !valor?.trim() ? "Ingresa el nombre para el pedido." : null,
            preConfirm: valor => {
                const inputs = Array.from(Swal.getPopup().querySelectorAll("[data-producto]"));
                if (inputs.some(input => input.value === "" || !input.checkValidity())) {
                    Swal.showValidationMessage("Revisa las cantidades del carrito.");
                    return false;
                }
                carrito = carrito.map(p => ({
                    ...p, cantidad: Number(inputs.find(input => Number(input.dataset.producto) === p.idProducto).value)
                })).filter(p => p.cantidad > 0);
                actualizarCarritoUI();
                return valor.trim();
            }
        });
        if (!isConfirmed || carrito.length === 0) return;

        const total = carrito.reduce((suma, p) => suma + p.precio * p.cantidad, 0);
        const params = new URLSearchParams({nombreCliente: nombre, totalEsperado: total.toFixed(2)});
        carrito.forEach(p => {
            params.append("idProducto", p.idProducto);
            params.append("cantidad", p.cantidad);
        });
        const contenido = params.toString();
        if (ultimaSolicitud?.contenido !== contenido) ultimaSolicitud = {contenido, clave: clavePedido()};
        params.set("claveSolicitud", ultimaSolicitud.clave);

        const res = await fetch(BASE + "/api/ventas", {method: "POST", body: params});
        const data = await res.json();
        if (!res.ok || !data.ok) {
            if (res.status === 409) {
                await cargarProductos();
                carrito = carrito.flatMap(item => {
                    const disponible = productos.find(p => p.idProducto === item.idProducto);
                    return disponible?.stock > 0
                        ? [{...disponible, cantidad: Math.min(item.cantidad, disponible.stock)}] : [];
                });
                actualizarCarritoUI();
            }
            await Swal.fire("Error", data.mensaje || "No se pudo registrar el pedido.", "error");
            return;
        }
        carrito = [];
        ultimaSolicitud = null;
        actualizarCarritoUI();
        await cargarProductos();
        await Swal.fire("Pedido registrado", `Pedido #${data.idVenta}. Puedes seguirlo en Mis pedidos.`, "success");
    } catch {
        await Swal.fire("Error de conexión", "Vuelve a intentar para confirmar el estado de tu pedido.", "error");
    } finally {
        confirmando = false;
    }
}

async function verMisPedidos() {
    try {
        const res = await fetch(BASE + "/api/ventas");
        if (!res.ok) throw new Error();
        const pedidos = await res.json();
        if (!pedidos.length) return Swal.fire("Mis pedidos", "Aún no tienes pedidos.", "info");
        await Swal.fire({
            title: "Mis pedidos",
            html: pedidos.map(p => `
                <article class="text-start border-bottom py-2">
                    <strong>#${p.idVenta} · ${textoHTML(ESTADO_PEDIDO[p.estado] || p.estado)}</strong>
                    <div>${textoHTML(p.detalleTexto || "—")}</div>
                    <small>${fechaPedido(p.fechaVenta)} · S/ ${Number(p.total).toFixed(2)}</small>
                </article>`).join("")
        });
    } catch {
        await Swal.fire("Error", "No se pudieron consultar tus pedidos.", "error");
    }
}
