"""Pruebas sobre una instalación de prueba con cuentas de personal ya creadas."""

import concurrent.futures
import http.cookiejar
import json
import os
import struct
import urllib.error
import urllib.parse
import urllib.request
import uuid
import zlib


BASE = os.environ.get("TEST_BASE_URL", "http://127.0.0.1:3000").rstrip("/")
PASSWORD = os.environ["TEST_PASSWORD"]
SUFIJO = uuid.uuid4().hex[:10]


class Sesion:
    def __init__(self):
        self.http = urllib.request.build_opener(
            urllib.request.ProxyHandler({}),
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()),
        )

    def pedir(self, ruta, codigo=200, metodo="GET", datos=None, cabeceras=None, binario=None):
        cuerpo = urllib.parse.urlencode(datos, doseq=True).encode() if datos is not None else binario
        req = urllib.request.Request(BASE + ruta, data=cuerpo, method=metodo, headers=cabeceras or {})
        try:
            respuesta = self.http.open(req, timeout=15)
        except urllib.error.HTTPError as error:
            respuesta = error
        with respuesta:
            contenido = respuesta.read()
            assert respuesta.status == codigo, f"{metodo} {ruta}: {respuesta.status} != {codigo}: {contenido[:300]}"
            if respuesta.headers.get_content_type() == "application/json":
                return json.loads(contenido)
            return contenido

    def iniciar(self, correo, rol, password=PASSWORD):
        acceso = self.pedir("/api/login", metodo="POST",
                            datos={"identificador": correo, "password": password})
        assert acceso["rol"] == rol
        assert self.pedir("/api/sesion")["id"] == acceso["id"]
        return acceso["id"]


def crear_cliente(anonimo, prefijo):
    correo = f"{prefijo}.{SUFIJO}@example.test"
    password = f" {PASSWORD} "
    datos = dict(nombre="Cliente de prueba", correo=correo, password=password,
                 direccion="Av. Pruebas 123")
    anonimo.pedir("/api/usuarios/registrar", 201, "POST", datos)
    anonimo.pedir("/api/usuarios/registrar", 409, "POST", datos)
    cliente = Sesion()
    cliente.iniciar(correo, "cliente", password)
    return cliente


def multipart(campos, archivo):
    limite = uuid.uuid4().hex
    lineas = []
    for clave, valor in campos.items():
        lineas.append(f'--{limite}\r\nContent-Disposition: form-data; name="{clave}"\r\n\r\n{valor}\r\n'.encode())
    lineas.append(f'--{limite}\r\nContent-Disposition: form-data; name="imagenFile"; filename="producto.png"\r\n'
                  'Content-Type: image/png\r\n\r\n'.encode())
    lineas.extend([archivo, f"\r\n--{limite}--\r\n".encode()])
    return {"Content-Type": f"multipart/form-data; boundary={limite}"}, b"".join(lineas)


def png():
    def bloque(tipo, contenido):
        return (struct.pack(">I", len(contenido)) + tipo + contenido
                + struct.pack(">I", zlib.crc32(tipo + contenido)))

    return (b"\x89PNG\r\n\x1a\n"
            + bloque(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0))
            + bloque(b"IDAT", zlib.compress(b"\x00\xcc\x88\x44"))
            + bloque(b"IEND", b""))


def estado(sesion, pedido, destino, codigo=200, desde=None):
    campos = {"id": pedido, "estado": destino}
    if desde is not None:
        campos["desde"] = desde
    return sesion.pedir("/api/ventas?" + urllib.parse.urlencode(campos), codigo, "PUT")


def main():
    anonimo = Sesion()
    assert anonimo.pedir("/api/health")["ok"]
    assert b"pages/FormularioRegistro.html" in anonimo.pedir("/")
    assert anonimo.pedir("/pages/FormularioRegistro.html")
    assert anonimo.pedir("/webjars/bootstrap/5.3.8/js/bootstrap.bundle.min.js")
    assert anonimo.pedir("/webjars/bootstrap-icons/1.13.1/font/fonts/bootstrap-icons.woff2")
    assert anonimo.pedir("/webjars/sweetalert2/11.26.17/dist/sweetalert2.all.min.js")
    anonimo.pedir("/api/ventas", 401)
    anonimo.pedir("/api/categorias", 401, "POST", {"nombre": "Sin sesión"})
    anonimo.pedir("/api/productos", 401, "POST", {"nombre": "Sin sesión"})

    admin, mozo, cocina, delivery, otro_delivery = (Sesion() for _ in range(5))
    for sesion, rol, cuenta, pagina in [
        (admin, "admin", "admin", "VistaAgregarProducto"),
        (mozo, "mozo", "mozo", "VistaMozo"),
        (cocina, "cocina", "cocina", "VistaCocina"),
        (delivery, "delivery", "delivery", "VistaDelivery"),
        (otro_delivery, "delivery", "delivery2", "VistaDelivery"),
    ]:
        sesion.iniciar(f"{cuenta}@example.test", rol)
        assert sesion.pedir(f"/pages/{pagina}.html")
    cliente = crear_cliente(anonimo, "cliente")
    otro_cliente = crear_cliente(anonimo, "otro")
    assert cliente.pedir("/pages/VistaCliente.html")
    cliente.pedir("/pages/VistaAgregarProducto.html", 403)
    cliente.pedir("/api/categorias", 403, "POST", {"nombre": "Sin permisos"})
    assert all("password" not in usuario for usuario in admin.pedir("/api/usuarios"))

    nombre = f"Cocina de prueba {SUFIJO}"
    admin.pedir("/api/categorias", 201, "POST", {"nombre": nombre, "color": "#ffee55"})
    categorias = anonimo.pedir("/api/categorias")
    categoria = next(c["idCategoria"] for c in categorias if c["nombre"] == nombre)
    admin.pedir(f"/api/categorias?id={categoria}", 200, "PUT",
                {"nombre": f"{nombre} Perú & Sabor", "color": "#123456"})
    assert any(c["nombre"] == f"{nombre} Perú & Sabor" for c in anonimo.pedir("/api/categorias"))

    campos = dict(nombre=f"Plato {SUFIJO}", precio="12.35", stock=4, idCategoria=categoria)
    cabeceras, cuerpo = multipart(campos, png())
    admin.pedir("/api/productos", 201, "POST", cabeceras=cabeceras, binario=cuerpo)
    cabeceras, cuerpo = multipart(campos, b"imagen invalida")
    admin.pedir("/api/productos", 400, "POST", cabeceras=cabeceras, binario=cuerpo)
    admin.pedir("/api/productos", 400, "POST", dict(campos, stock=-1))
    admin.pedir("/api/productos", 400, "POST", dict(campos, precio="12.345"))

    def producto():
        todos = anonimo.pedir(f"/api/productos?categoria={categoria}&nombre={SUFIJO}")
        assert len(todos) == 1
        return todos[0]

    ficha = producto()
    item = ficha["idProducto"]
    ruta_imagen = urllib.parse.urlsplit(ficha["imagen"]).path
    contexto = urllib.parse.urlsplit(BASE).path.rstrip("/")
    if contexto and ruta_imagen.startswith(contexto + "/"):
        ruta_imagen = ruta_imagen[len(contexto):]
    assert anonimo.pedir(ruta_imagen).startswith(b"\x89PNG\r\n\x1a\n")
    assert ficha["stock"] == 4

    cliente.pedir("/api/ventas", 400, "POST", {"idProducto": item, "cantidad": 0})
    cliente.pedir("/api/ventas", 400, "POST", {"idProducto": item, "cantidad": 1, "tipoServicio": "Delivery"})
    cliente.pedir("/api/ventas", 409, "POST", {"idProducto": item, "cantidad": 2, "totalEsperado": "1"})
    cliente.pedir("/api/ventas", 409, "POST", {"idProducto": [item, item + 123456], "cantidad": [2, 1]})
    assert producto()["stock"] == 4

    datos = dict(idProducto=[item, item], cantidad=[1, 1], total="0", precioUnitario=[0, 0],
                 claveSolicitud=str(uuid.uuid4()), nombreCliente="María & Luis")
    pedido = cliente.pedir("/api/ventas", 201, "POST", datos)
    repetido = cliente.pedir("/api/ventas", 200, "POST", datos)
    assert pedido["idVenta"] == repetido["idVenta"] and pedido["total"] == repetido["total"] == 24.70
    id_cliente = pedido["idVenta"]
    assert producto()["stock"] == 2
    otro_cliente.pedir(f"/api/ventas?id={id_cliente}", 404)
    assert otro_cliente.pedir("/api/ventas") == []
    assert not delivery.pedir("/api/ventas?estado=nuevo")
    cliente.pedir("/api/ventas?reporte=ingresos", 403)
    estado(cliente, id_cliente, "rechazado", 403)
    estado(mozo, id_cliente, "rechazado", desde="nuevo")
    estado(mozo, id_cliente, "rechazado", desde="nuevo")
    assert producto()["stock"] == 4

    # Dos pedidos simultáneos compiten por las mismas tres de cuatro unidades.
    comprador = Sesion()
    comprador.iniciar(f"otro.{SUFIJO}@example.test", "cliente", f" {PASSWORD} ")
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as ejecutor:
        def reservar(sesion):
            try:
                nuevo = sesion.pedir("/api/ventas", 201, "POST",
                                     {"idProducto": item, "cantidad": 3, "claveSolicitud": str(uuid.uuid4())})
                return nuevo["idVenta"]
            except AssertionError as error:
                assert "409 != 201" in str(error), error
                return None

        competidores = [id_pedido for id_pedido in ejecutor.map(reservar, (otro_cliente, comprador)) if id_pedido]
    assert len(competidores) == 1 and producto()["stock"] == 1
    estado(mozo, competidores[0], "rechazado")
    assert producto()["stock"] == 4

    despacho = mozo.pedir("/api/ventas", 201, "POST",
                         {"idProducto": item, "cantidad": 2, "tipoServicio": "Delivery",
                          "mesa": "Av. Perú 123", "metodoPago": "Yape"})
    id_despacho = despacho["idVenta"]
    assert admin.pedir(f"/api/ventas?id={id_despacho}")["estado"] == "pendiente"
    assert producto()["stock"] == 2
    admin.pedir(f"/api/productos?id={item}", 200, "POST",
                dict(campos, stockAnterior=4, imagen=ficha["imagen"]))
    assert producto()["stock"] == 2
    admin.pedir(f"/api/productos?id={item}", 409, "POST", dict(campos, stock=6, stockAnterior=4))
    estado(cocina, id_despacho, "listo", 409)
    estado(cocina, id_despacho, "preparando", desde="pendiente")
    estado(cocina, id_despacho, "listo", desde="preparando")
    assert any(v["idVenta"] == id_despacho for v in delivery.pedir("/api/ventas?tipo=Delivery"))
    estado(mozo, id_despacho, "entregado", 403)
    estado(delivery, id_despacho, "en_camino", desde="listo")
    estado(otro_delivery, id_despacho, "entregado", 404)
    estado(delivery, id_despacho, "entregado", desde="en_camino")

    retiro = cliente.pedir("/api/ventas", 201, "POST", {"idProducto": item, "cantidad": 1})
    id_retiro = retiro["idVenta"]
    estado(mozo, id_retiro, "pendiente", desde="nuevo")
    estado(cocina, id_retiro, "preparando", desde="pendiente")
    estado(cocina, id_retiro, "listo", desde="preparando")
    estado(mozo, id_retiro, "entregado", desde="listo")
    assert cliente.pedir(f"/api/ventas?id={id_retiro}")["estado"] == "entregado"
    assert admin.pedir("/api/ventas?reporte=ingresos")["total"] >= 37.05

    admin.pedir(f"/api/productos?id={item}", 200, "DELETE")
    assert not anonimo.pedir(f"/api/productos?categoria={categoria}")
    assert f"Plato {SUFIJO}" in admin.pedir(f"/api/ventas?id={id_despacho}")["detalleTexto"]
    admin.pedir(f"/api/categorias?id={categoria}", 200, "DELETE")
    cliente.pedir("/api/logout", 200, "POST")
    cliente.pedir("/api/sesion", 401)
    print("Integración OK: acceso, catálogo, stock, concurrencia, pedidos de mesa, reparto y cierre de sesión.")


if __name__ == "__main__":
    main()
