/* 
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/JSP_Servlet/JavaScript.js to edit this template
 */

/* ── Mapa de redirección por rol ── */
const RUTAS_ROL = {
    admin: BASE + "/pages/VistaAgregarProducto.html",
    mozo: BASE + "/pages/VistaMozo.html",
    cocina: BASE + "/pages/VistaCocina.html",
    delivery: BASE + "/pages/VistaDelivery.html",
    cliente: BASE + "/pages/VistaCliente.html",
    cajero: BASE + "/pages/VistaCliente.html"
};

document.addEventListener("DOMContentLoaded", () => {

    /* ── Toggle contraseña ── */
    const toggleBtn = document.getElementById("togglePassword");
    const passInput = document.getElementById("password");

    if (toggleBtn && passInput) {
        toggleBtn.addEventListener("click", () => {
            const visible = passInput.type === "text";
            passInput.type = visible ? "password" : "text";
            toggleBtn.querySelector("i").className = "bi bi-eye" + (visible ? "" : "-slash");
        });
    }

    /* ── Formulario de Login ── */
    const loginForm = document.getElementById("loginForm");

    if (loginForm) {
        loginForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            clearStatus();

            const identificador = document.getElementById("username").value.trim();
            const password = passInput.value;

            /* Validaciones básicas client-side */
            if (!identificador) {
                return showStatus("⚠️ Ingresa tu usuario o correo", "warning");
            }
            if (!password) {
                return showStatus("⚠️ Ingresa tu contraseña", "warning");
            }

            setLoading(true);

            try {
                const params = new URLSearchParams({identificador, password});
                const res = await fetch(BASE + "/api/login", {
                    method: "POST",
                    headers: {"Content-Type": "application/x-www-form-urlencoded"},
                    body: params.toString()
                });

                const data = await res.json();

                if (res.ok && data.ok) {
                    showStatus(`¡Bienvenido, ${data.nombre}! 👋`, "success");
                    setTimeout(() => {
                        const destino = RUTAS_ROL[data.rol];
                        window.location.href = destino;
                    }, 900);
                } else {
                    showStatus(data.mensaje || "❌ Credenciales incorrectas", "error");
                    setLoading(false);
                }

            } catch (err) {
                console.error("Error de red:", err);
                showStatus("❌ Error de conexión con el servidor", "error");
                setLoading(false);
            }
        });
    }

});

/* ── Helpers UI ── */
function setLoading(state) {
    const btn = document.getElementById("loginBtn");
    const text = btn?.querySelector(".btn-text");
    const loader = btn?.querySelector(".btn-loader");
    if (!btn)
        return;
    btn.disabled = state;
    btn.classList.toggle("loading", state);
    text?.classList.toggle("d-none", state);
    loader?.classList.toggle("d-none", !state);
}

function showStatus(msg, tipo) {
    const el = document.getElementById("statusMessage");
    if (!el)
        return;
    const colores = {success: "success", error: "danger", warning: "warning"};
    const iconos = {success: "check-circle", error: "x-circle", warning: "exclamation-triangle"};
    el.innerHTML = `
    <div class="alert alert-${colores[tipo] || "info"} alert-dismissible fade show" role="alert">
      <i class="bi bi-${iconos[tipo] || "info-circle"} me-2"></i>${textoHTML(msg)}
      <button type="button" class="btn-close" data-bs-dismiss="alert"></button>
    </div>`;
}

function clearStatus() {
    const el = document.getElementById("statusMessage");
    if (el)
        el.innerHTML = "";
}
