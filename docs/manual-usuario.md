# Manual de usuario: Bodega conectada

Este manual explica cómo usar el sistema día a día. Está pensado para el personal del comercio (vendedores y
administradores), el operador técnico y quien prueba la tienda en línea como cliente. No hace falta saber
programar.

> **Proyecto académico.** La tienda en línea "al toque" es una plataforma de delivery **ficticia** que hace las
> veces de Rappi para las pruebas. No está conectada con Rappi ni usa su marca.

## Contenido

1. [Qué hace el sistema](#1-qué-hace-el-sistema)
2. [Antes de empezar](#2-antes-de-empezar)
3. [Iniciar y cerrar sesión](#3-iniciar-y-cerrar-sesión)
4. [Qué ve cada rol](#4-qué-ve-cada-rol)
5. [Vender en el mostrador](#5-vender-en-el-mostrador)
6. [Inventario](#6-inventario)
7. [Sincronización con la app](#7-sincronización-con-la-app)
8. [Indicadores](#8-indicadores)
9. [Auditoría](#9-auditoría)
10. [Equipo](#10-equipo)
11. [Tienda en línea (clientes)](#11-tienda-en-línea-clientes)
12. [Uso desde el celular](#12-uso-desde-el-celular)
13. [Guion de demostración](#13-guion-de-demostración)
14. [Preguntas frecuentes y problemas](#14-preguntas-frecuentes-y-problemas)

## 1. Qué hace el sistema

Una bodega vende en dos lugares a la vez: en su mostrador y en una app de delivery. Si cada uno lleva su propio
stock, la app termina ofreciendo productos que ya se vendieron. Bodega conectada mantiene **un solo stock**, el
de la tienda, y lo copia a la app automáticamente:

- Cuando se vende en el mostrador, el stock baja y en unos segundos la app muestra la nueva cantidad.
- Cuando un cliente pide por la app, el pedido se confirma contra el stock real de la tienda y se descuenta.
- Si la app se cae, la tienda sigue vendiendo. Los cambios quedan guardados y se envían solos cuando la app
  vuelve.

En todas las pantallas se usa el mismo código de colores:

| Color | Significa |
|---|---|
| Verde | Lo que hay en la tienda (el stock real) |
| Azul | Lo que ve el cliente en la app |
| Amarillo | Algo está pendiente: el stock de la tienda y el de la app todavía no coinciden |
| Rojo | Un error que necesita atención |

## 2. Antes de empezar

El sistema debe estar encendido. Si lo levanta usted mismo, siga la sección *Puesta en marcha* del
[manual técnico](manual-tecnico.md#3-puesta-en-marcha); basta con un comando.

Abra el navegador (Chrome, Edge o Firefox) en:

| Para | Dirección |
|---|---|
| Personal del comercio | http://localhost:5173 |
| Clientes (tienda en línea) | http://localhost:5173/tienda |

**Usuarios de demostración.** Todos usan la misma contraseña, la que se configuró como `SEED_PASSWORD` en el
archivo `.env` (pídasela a quien instaló el sistema).

| Usuario | Rol | Comercio |
|---|---|---|
| `vendedor` | Vendedor | Bodega San Miguel |
| `admin.bodega` | Administrador del comercio | Bodega San Miguel |
| `vendedor.sol` | Vendedor | Minimarket El Sol |
| `admin.sol` | Administrador del comercio | Minimarket El Sol |
| `operador` | Operador técnico | Todos |
| `admin` | Administrador general | Todos |

## 3. Iniciar y cerrar sesión

![Pantalla de inicio de sesión](manual/img/01-login.png)

1. Escriba su **usuario** y su **contraseña**.
2. Presione **Entrar**. El sistema lo lleva directamente a la primera pantalla que le corresponde.

Si los datos no son correctos aparece el mensaje *Usuario o contraseña incorrectos*. Revise mayúsculas y
vuelva a intentar.

Para salir, presione **Cerrar sesión** abajo a la izquierda (en el celular, en la barra inferior). La sesión
también se cierra sola al cerrar la pestaña del navegador o tras 8 horas.

## 4. Qué ve cada rol

El menú de la izquierda solo muestra las pantallas que el usuario puede usar. Si alguien escribe a mano la
dirección de otra pantalla, el sistema lo devuelve a la suya.

| Pantalla | Vendedor | Admin. del comercio | Operador técnico | Admin. general |
|---|:-:|:-:|:-:|:-:|
| Vender | ✓ | ✓ | | ✓ |
| Inventario | | ✓ | | ✓ |
| Sincronización | | ✓ | ✓ | ✓ |
| Indicadores | | ✓ | ✓ | ✓ |
| Auditoría | | ✓ | ✓ | ✓ |
| Equipo | | ✓ | | ✓ |

Cada comercio solo ve **sus propios** productos, ventas y usuarios. El operador técnico y el administrador
general ven todos los comercios; arriba del menú tienen un selector **Comercio** para elegir uno o ver todos.

## 5. Vender en el mostrador

![Pantalla Vender con un ticket armado](manual/img/02-vender.png)

1. **Agregue productos al ticket** tocando su recuadro. Cada toque suma una unidad. Puede buscar por nombre o por
   código en la caja de búsqueda. Cada recuadro muestra el precio y cuántas unidades quedan.
2. **Ajuste cantidades** en el ticket con los botones **−** y **+**. Al llegar a cero, el producto sale del ticket.
3. Revise el **Total** y presione **Cobrar**. Aparece el aviso *Venta registrada* y el stock baja al instante.
4. Para empezar de nuevo sin cobrar, use **Vaciar ticket**.

Lo que el sistema cuida por usted:

- **No permite vender más de lo que hay.** El botón **+** se desactiva al llegar al stock disponible. Si otra caja
  vendió el último producto un segundo antes, la venta se rechaza con un aviso y no se cobra nada.
- **Una venta nunca se registra dos veces.** Si se corta el internet y vuelve a presionar **Cobrar** con el mismo
  ticket, el sistema reconoce que es la misma venta.
- **La app se actualiza sola.** No tiene que hacer nada más: en unos 2 segundos la app de delivery ya muestra el
  nuevo stock.

## 6. Inventario

![Pantalla Inventario](manual/img/03-inventario.png)

Cada producto muestra dos números juntos: **verde, el stock de la tienda**, y **azul, lo que ve el cliente en la
app**. Normalmente son iguales. Si están rodeados de amarillo, el cambio todavía va en camino o está esperando un
reintento (vea [Sincronización](#7-sincronización-con-la-app)).

### Registrar un producto nuevo

1. Presione **Nuevo producto**.
2. Complete **Código (SKU)** (por ejemplo `AGUA-625`), **Nombre**, **Precio (S/)**, **Categoría**, **Stock inicial**
   y **Avisar con stock de**: el mínimo por debajo del cual el producto aparece en *Por reponer*.
3. Presione **Crear producto**. El producto aparece en la app en unos segundos.

Con **Editar** se cambian nombre, precio, categoría o el aviso de stock. El código no se puede cambiar. En esa
misma ventana, **Desactivar producto** lo quita de la venta y de la app sin borrar su historial; marque
**Mostrar desactivados** para volver a verlo.

### Mover stock (entradas, salidas y conteos)

![Ventana para mover stock](manual/img/04-mover-stock.png)

1. Presione **Mover stock** en la fila del producto.
2. Elija el tipo de movimiento:
   - **Entrada**: llegó mercadería del proveedor. Suma.
   - **Salida**: merma, producto vencido o roto. Resta.
   - **Conteo físico**: contó la góndola y quiere dejar el número exacto. Reemplaza.
3. Escriba la cantidad y, si quiere, el motivo. Debajo verá *Stock actual* y *Quedará en* antes de confirmar.
4. Presione **Registrar**.

No es posible dejar un producto con stock negativo. Cada movimiento queda guardado con fecha, usuario y motivo;
para verlos, presione **Historial**.

## 7. Sincronización con la app

![Pantalla Sincronización durante una caída simulada de la app](manual/img/05-sincronizacion-caida.png)

Esta pantalla responde a la pregunta *¿la app muestra lo mismo que la tienda?*

- **Arriba, el resumen.** *Todo coincide con la app* cuando no hay diferencias. Si las hay, muestra en grande los
  productos que no coinciden (en la imagen: 17 en tienda, 20 en la app).
- **Abajo, los envíos a la app.** Cada cambio de stock es un envío. Los botones de arriba de la tabla filtran por
  estado:

| Estado | Qué significa | ¿Hay que hacer algo? |
|---|---|---|
| En cola | Recién creado, se enviará en segundos | No |
| Reintentando | La app no respondió; el sistema volverá a intentarlo solo, cada vez con más espera | No, salvo que quiera adelantarlo con **Reenviar** |
| Sincronizado | La app ya muestra el dato | No |
| Fallido | Se agotaron los reintentos automáticos | Sí: revise el **Detalle** y presione **Reenviar** |

- **Reenviar** vuelve a mandar un envío de inmediato.
- **Detalle** muestra cada intento fallido: cuándo fue y por qué falló (por ejemplo, *HTTP 503 Service
  Unavailable*, la app no estaba disponible).

### Simular una caída de la app (para demostraciones)

1. Presione **Simular caída de la app**. El indicador cambia a *App sin conexión (simulada)*.
2. Venda algo en **Vender**. La venta se registra con normalidad; aquí verá el producto con diferencias y su envío
   en *Reintentando*.
3. Presione **Reconectar la app**. En pocos segundos todo vuelve a *Sincronizado* y aparece *Todo coincide con la
   app*.

> La caída simulada afecta a todo el sistema y a todos los usuarios. Recuerde reconectar al terminar la prueba.

## 8. Indicadores

![Pantalla Indicadores](manual/img/06-indicadores.png)

Un resumen del día que se actualiza solo cada 5 segundos:

- **Vendido** en el mostrador (monto y número de ventas).
- **Pedidos de la app** confirmados y **rechazados por falta de stock**.
- **Unidades en stock** y número de productos.
- **Productos con stock bajo** y la lista **Por reponer**.
- **Porcentaje de envíos que llegaron a la app**. La meta del proyecto es al menos 99 % (RNF08). La barra muestra
  cuántos están sincronizados, en camino, reintentando y fallidos.

## 9. Auditoría

![Pantalla Auditoría](manual/img/07-auditoria.png)

Registro de **quién hizo qué y cuándo**: inicios de sesión, ventas, entradas y salidas de stock, productos
creados o editados. Cada fila indica el stock antes y después (por ejemplo `20->17`) y a qué venta o producto
corresponde. Estos registros no se pueden editar ni borrar. Con **Mostrar** se filtra por tipo de acción.

Las acciones del usuario `system` son las que hace el propio sistema, como cargar los datos de demostración.

## 10. Equipo

![Pantalla Equipo](manual/img/08-equipo.png)

Cada persona debe entrar con su propio usuario: así la auditoría sabe quién registró cada venta.

- **Agregar usuario**: complete nombre completo, usuario, contraseña (mínimo 8 caracteres) y rol, y presione
  **Crear usuario**.
- **Quitar acceso** a alguien que ya no trabaja en el comercio le impide entrar, sin borrar su historial.
  **Dar acceso** lo revierte.

El administrador del comercio solo puede crear vendedores y administradores de **su** comercio. El administrador
general puede crear cualquier rol para cualquier comercio y, además, registra comercios nuevos.

## 11. Tienda en línea (clientes)

![Tienda en línea al toque con un pedido armado](manual/img/09-tienda.png)

Abra http://localhost:5173/tienda. No necesita usuario.

1. Si hay más de un comercio, elija la tienda arriba a la derecha (*Bodega San Miguel* o *Minimarket El Sol*).
2. Presione **Agregar** en los productos que quiera. Bajo cada uno se indica *Disponible*, *¡Quedan 3!* o
   *Agotado*. No se puede pedir más de lo que hay.
3. Revise **Tu pedido**, ajuste cantidades con **−** y **+**, y presione **Hacer pedido**.
4. El resultado aparece en **Mis pedidos**:

| Estado | Qué pasó |
|---|---|
| Confirmado | La tienda aceptó el pedido y descontó el stock |
| Rechazado | La tienda ya no tenía stock suficiente; se indica el motivo |
| Sin conexión | No se pudo hablar con la tienda. Presione **Reintentar**: el pedido no se duplica |

El catálogo se actualiza solo cada pocos segundos, así que una venta en el mostrador también se refleja aquí.
El enlace **Soy del comercio** lleva a la pantalla de inicio de sesión del personal.

## 12. Uso desde el celular

![Pantalla Sincronización en un celular](manual/img/10-celular.png)

Todas las pantallas funcionan en el celular. El menú pasa a una barra en la parte inferior (deslícela hacia los
lados si no ve todas las opciones) y las tablas se reacomodan en bloques. Para usarlo desde otro dispositivo de
la misma red wifi, vea la sección *Acceso desde otro dispositivo* del manual técnico.

## 13. Guion de demostración

Reproduce el caso del §8 del informe en unos 5 minutos. Empiece con los datos limpios (todos los productos en 20).

| Paso | Usuario y pantalla | Acción | Resultado esperado |
|---|---|---|---|
| 1 | `admin.bodega`, Inventario | Mire *Agua mineral 625 ml* | 20 tienda / 20 app |
| 2 | `vendedor`, Vender | Venda 3 aguas | 17 / 17 en segundos |
| 3 | `admin.bodega`, Sincronización | **Simular caída de la app** | *App sin conexión (simulada)* |
| 4 | `vendedor`, Vender | Venda 2 aguas | Venta registrada; tienda 15, app 17, envío en *Reintentando* |
| 5 | `admin.bodega`, Sincronización | **Reconectar la app** | 15 / 15, *Todo coincide con la app* |
| 6 | Cliente, `/tienda` | Pida 1 agua | *Confirmado*; 14 / 14 |
| 7 | `admin.bodega`, Auditoría e Indicadores | Revise | Cada paso registrado; 100 % de envíos sincronizados |

Consejo: abra la pantalla del vendedor y la del administrador en dos ventanas distintas (una de ellas en modo
incógnito) para ver los cambios a la vez.

## 14. Preguntas frecuentes y problemas

**La pantalla dice "No se pudo cargar…" o se queda cargando.** Alguno de los servicios está apagado. Pida que se
ejecute de nuevo el script de arranque (manual técnico, sección 3).

**El número azul no coincide con el verde.** Si el envío está *En cola* o *Reintentando*, espere unos segundos o
revise si la app está en caída simulada. Si está *Fallido*, presione **Reenviar** en Sincronización.

**Me sacó a la pantalla de inicio de sesión.** La sesión duró más de 8 horas o se cerró la pestaña. Vuelva a
entrar.

**No veo la pantalla Inventario.** Su rol no tiene permiso; consulte la tabla de la [sección 4](#4-qué-ve-cada-rol).

**La tienda en línea dice que un producto está agotado, pero hay en el mostrador.** El producto puede estar
desactivado, o la app estar en caída simulada. Revise Inventario y Sincronización.

**Quiero volver a los datos de demostración iniciales.** Pida que se ejecute el script de arranque con la opción
`-Reiniciar` (manual técnico, sección 3). Se borran todas las ventas y cambios de prueba.
