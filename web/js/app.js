"use strict";

const BASE = new URL("../", document.currentScript.src).pathname.replace(/\/$/, "");
const IMG_PH = BASE + "/image/logo.jpeg";
const ESTADO_PEDIDO = {
    nuevo: "Por confirmar",
    pendiente: "En cola de cocina",
    preparando: "En preparación",
    listo: "Listo",
    en_camino: "En camino",
    entregado: "Entregado",
    rechazado: "Rechazado"
};

function textoHTML(valor) {
    const entidades = {"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"};
    return String(valor ?? "").replace(/[&<>"']/g, caracter => entidades[caracter]);
}

function colorCategoria(valor) {
    return /^#[0-9a-f]{6}$/i.test(valor) ? valor : "#6b7280";
}

function urlImagen(valor) {
    if (!valor) return IMG_PH;
    try {
        const url = new URL(valor, location.href);
        return ["http:", "https:"].includes(url.protocol) ? url.href : IMG_PH;
    } catch {
        return IMG_PH;
    }
}

function fechaPedido(valor) {
    if (!valor) return "—";
    const fecha = new Date(valor);
    return Number.isNaN(fecha.getTime()) ? "—" : fecha.toLocaleString("es-PE", {timeZone: "America/Lima"});
}

function clavePedido() {
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 15) | 64;
    bytes[8] = (bytes[8] & 63) | 128;
    const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, "0")).join("");
    return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join("-");
}

async function cerrarSesion() {
    try {
        const res = await fetch(BASE + "/api/logout", {method: "POST"});
        if (!res.ok) throw new Error();
        redirigir();
    } catch {
        window.alert("No se pudo cerrar la sesión. Vuelve a intentarlo.");
    }
}

function redirigir() {
    location.replace(BASE + "/index.html");
}
