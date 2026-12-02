# El Batán · Gestión de pedidos

Aplicación web para la pollería El Batán. Gestiona el catálogo, el stock y el recorrido de cada pedido desde su registro hasta la entrega. Usa Java 21, Jakarta Servlets, Tomcat y MySQL 8.4.

- El **cliente** se registra, consulta el menú, arma su carrito y sigue el estado de sus pedidos.
- El **mozo** registra comandas para mesa, recojo o reparto. Confirma los pedidos de clientes y cierra las entregas en el local.
- El equipo de **cocina** organiza la preparación, marca pedidos como listos e imprime tickets.
- El equipo de **reparto** toma pedidos listos para delivery y confirma la entrega.
- La **administración** gestiona productos, imágenes y categorías, y consulta ventas, inventario e ingresos de pedidos entregados.

El servidor calcula los importes con los precios del catálogo, descuenta el stock al registrar un pedido y lo repone si el pedido se rechaza.

## Puesta en marcha

Con Docker y Docker Compose, copia `.env.example` a `.env` y define contraseñas distintas para `DB_PASSWORD` y `DB_ROOT_PASSWORD`.

```sh
docker compose up --build --wait
docker compose exec app crear-usuario admin admin@example.com "Administrador"
```

El mismo comando crea cuentas con los roles `mozo`, `cocina` y `delivery`. Los clientes se registran en la aplicación. La base de datos y las imágenes se conservan en volúmenes de Docker. [Abrir El Batán](http://localhost:3000/).

## Hecho por

<a href="https://github.com/James20i789"><img src="https://avatars.githubusercontent.com/u/197356014?v=4" width="64" height="64" alt="Avatar de James Rios"></a>

© 2026 **James Rios** · [@James20i789 en GitHub](https://github.com/James20i789)

Programador en desarrollo y autor del proyecto base del curso  
** PROYECTO - ENTREGABLE 02 - Lenguaje de Programación I**.

[Instagram](https://www.instagram.com/jamechouu.rs__/) · [Facebook](https://web.facebook.com/james.alfredo.3979489/)
