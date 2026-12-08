# Manual técnico: Bodega conectada

Documento para quien instala, mantiene o extiende el sistema (equipo de desarrollo, docente evaluador). Para el uso
de las pantallas, vea el [manual de usuario](manual-usuario.md).

## Contenido

1. [Visión general y arquitectura](#1-visión-general-y-arquitectura)
2. [Requisitos](#2-requisitos)
3. [Puesta en marcha](#3-puesta-en-marcha)
4. [Configuración](#4-configuración)
5. [Estructura del repositorio](#5-estructura-del-repositorio)
6. [Servicios](#6-servicios)
7. [Flujos de integración](#7-flujos-de-integración)
8. [Modelo de datos](#8-modelo-de-datos)
9. [Seguridad](#9-seguridad)
10. [API REST](#10-api-rest)
11. [Frontend](#11-frontend)
12. [Pruebas](#12-pruebas)
13. [Operación y diagnóstico](#13-operación-y-diagnóstico)
14. [Paso a producción (PostgreSQL)](#14-paso-a-producción-postgresql)
15. [Trazabilidad con el informe](#15-trazabilidad-con-el-informe)
16. [Limitaciones y trabajo pendiente](#16-limitaciones-y-trabajo-pendiente)

## 1. Visión general y arquitectura

El sistema sincroniza el inventario de un pequeño comercio (POS) con una plataforma de delivery. **pos-api es la
única fuente de verdad del stock**; la plataforma externa solo recibe copias. Está formado por tres servicios Spring
Boot independientes, cada uno con su propia base de datos, y una aplicación web.

```mermaid
flowchart LR
    W["apps/web<br/>React :5173"]
    P["pos-api :8080<br/>inventario autoritativo"]
    M["inventory-middleware :8081<br/>dedup + reintentos"]
    R["rappi-mock-api :8082<br/>plataforma ficticia"]
    W -- "/api (JWT)" --> P
    W -- "/mock" --> R
    P -- "outbox → POST /integration/events" --> M
    M -- "POST /internal/sync-events/{id}/result" --> P
    M -- "PUT /mock/catalog/{merchantId}/{sku}" --> R
    R -- "POST /integration/orders" --> M
    M -- "POST /api/orders (Idempotency-Key)" --> P
    P --- DB1[(H2 / PostgreSQL)]
    M --- DB2[(H2)]
    R --- DB3[(H2)]
```

| Componente | Puerto | Responsabilidad |
|---|---|---|
| `services/pos-api` | 8080 | Autenticación, usuarios, comercios, catálogo, inventario, ventas, pedidos, outbox de sincronización, auditoría, indicadores |
| `services/inventory-middleware` | 8081 | Recibe eventos, deduplica por `eventId`, actualiza la plataforma con reintentos y backoff, informa el resultado, reenvía pedidos con idempotencia |
| `services/rappi-mock-api` | 8082 | Catálogo visible al cliente, pedidos y un interruptor para simular caídas |
| `services/common-events` | — | Librería de contratos (records Java) compartida por los tres servicios |
| `apps/web` | 5173 | SPA para el comercio y la tienda en línea simulada |

**Decisiones de diseño principales**

- **Outbox transaccional.** Toda modificación de stock escribe, en la misma transacción, la fila de `inventory`, el
  movimiento, la auditoría y un evento en `sync_events`. Si la base confirma la venta, el evento existe; si la red
  falla después, el evento se reenvía. Ninguna venta se pierde por una caída (CP09).
- **Eventos con estado absoluto.** Cada evento lleva la cantidad final y el `stockVersion` (la versión `@Version`
  del inventario), no un delta. Aplicarlo dos veces da el mismo resultado y la plataforma ignora versiones antiguas,
  así que el orden de llegada no importa (CP08).
- **Transporte HTTP.** El informe (§3.1) prevé RabbitMQ; esta versión usa HTTP + outbox para no requerir un broker.
  La semántica (entrega al menos una vez, deduplicación, reintentos) es la misma; ver la
  [sección 16](#16-limitaciones-y-trabajo-pendiente).

## 2. Requisitos

| Herramienta | Versión probada | Para |
|---|---|---|
| JDK | 21 o superior (probado con 25) | Compilar y ejecutar los servicios |
| Maven | 3.9+ (probado con 3.9.11) | Construcción del backend |
| Node.js | 20+ (probado con 24) | Frontend |
| Google Chrome | Cualquiera reciente | Pruebas E2E (Playwright usa el Chrome instalado) |
| Windows PowerShell | 5.1+ | Scripts `scripts/*.ps1` y `tests/simulacion.ps1` |

No se necesita Docker ni PostgreSQL: en el perfil `dev` cada servicio usa H2 en archivo, en modo compatible con
PostgreSQL.

## 3. Puesta en marcha

### 3.1 Configurar secretos (una sola vez)

```powershell
Copy-Item .env.example .env
```

Edite `.env` y reemplace los tres valores (ver [sección 4](#4-configuración)). Para generar un `JWT_SECRET`:

```powershell
[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
```

El archivo `.env` está en `.gitignore` y **nunca** debe subirse al repositorio.

### 3.2 Levantar todo con un comando

Desde la raíz del repositorio:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\iniciar.ps1
```

El script:

1. Verifica que exista `.env` y que los puertos 8080, 8081, 8082 y 5173 estén libres.
2. Compila los servicios (`mvn -DskipTests package`) si falta algún `.jar`.
3. Ejecuta `npm install` en `apps/web` si falta `node_modules`.
4. Inicia los tres servicios y el servidor de Vite en segundo plano, con la salida en `logs/`.
5. Espera a que los tres `/actuator/health` respondan `UP` y muestra las direcciones.

Con `-Reiniciar` borra antes la carpeta `data/` y el sistema arranca con los datos de demostración limpios.

Para apagar:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\detener.ps1
```

`detener.ps1` termina únicamente los procesos que escuchan en los puertos del sistema.

### 3.3 Arranque manual (alternativa)

Cada servicio en su propia terminal, **desde la raíz** (así leen `.env` y crean `./data/`):

```powershell
mvn -DskipTests package
java -jar services/pos-api/target/pos-api-0.1.0-SNAPSHOT.jar
java -jar services/inventory-middleware/target/inventory-middleware-0.1.0-SNAPSHOT.jar
java -jar services/rappi-mock-api/target/rappi-mock-api-0.1.0-SNAPSHOT.jar
cd apps/web; npm install; npm run dev
```

El orden de arranque no importa: los servicios reintentan entre sí hasta que el otro está disponible.

### 3.4 Direcciones

| Recurso | URL |
|---|---|
| Web del comercio | http://localhost:5173 |
| Tienda en línea simulada | http://localhost:5173/tienda |
| Swagger UI | http://localhost:8080/swagger-ui.html, http://localhost:8081/swagger-ui.html, http://localhost:8082/swagger-ui.html |
| Salud | `http://localhost:{8080,8081,8082}/actuator/health` |

### 3.5 Acceso desde otro dispositivo de la red

Vite escucha solo en `localhost`. Para probar desde un celular en la misma red wifi, inicie la web con
`npx vite --host` dentro de `apps/web` y abra `http://<IP-del-PC>:5173`. El proxy de Vite sigue enviando `/api` y
`/mock` a los servicios locales, así que el backend no necesita cambios. Puede ser necesario permitir el puerto 5173
en el Firewall de Windows.

### 3.6 Datos de demostración

`DataSeeder` (solo perfil `dev`, solo con la base vacía) crea:

- **Comercio 1, Bodega San Miguel**, con 5 productos en stock 20: `AGUA-625`, `GASEOSA-500`, `ARROZ-1KG`,
  `LECHE-400`, `GALLETA-SODA`. Usuarios `admin.bodega` (ADMIN_COMERCIO) y `vendedor` (VENDEDOR).
- **Comercio 2, Minimarket El Sol**, con usuarios `admin.sol` y `vendedor.sol`.
- `admin` (ADMIN_GENERAL), `operador` (OPERADOR_TECNICO) y el usuario técnico `SYSTEM_USERNAME` (SISTEMA_EXTERNO).

Todos los usuarios demo usan `SEED_PASSWORD`; el técnico usa `SYSTEM_PASSWORD`. Los productos se publican solos en
la plataforma simulada a los pocos segundos de arrancar, por el mismo mecanismo de outbox.

## 4. Configuración

### 4.1 Variables de entorno (`.env`)

| Variable | Usada por | Descripción |
|---|---|---|
| `JWT_SECRET` | los tres servicios | Secreto HMAC-SHA256 compartido para firmar y validar los JWT. Mínimo 32 caracteres |
| `SYSTEM_USERNAME` | los tres | Usuario técnico con rol SISTEMA_EXTERNO (por defecto `sistema`) |
| `SYSTEM_PASSWORD` | los tres | Su contraseña. pos-api lo crea; middleware y simulador inician sesión con él |
| `SEED_PASSWORD` | pos-api | Contraseña de los usuarios demo |
| `SPRING_PROFILES_ACTIVE` | opcional | `dev` (por defecto) o `prod` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | perfil `prod` | Conexión PostgreSQL |
| `MIDDLEWARE_URL` | pos-api en `prod` | URL del middleware |

Spring Boot lee `.env` mediante `spring.config.import: optional:file:.env[.properties]` (y `../../.env` cuando se
ejecuta desde la carpeta del módulo). Cualquier variable del sistema operativo tiene prioridad sobre el archivo.

### 4.2 Parámetros de sincronización

| Propiedad | Valor | Efecto |
|---|---|---|
| `app.relay.interval-ms` (pos-api) | 2000 | Cada cuánto el relay revisa el outbox |
| `app.relay.batch-size` | 50 | Eventos por ciclo |
| `app.relay.base-backoff-seconds` / `max-backoff-seconds` | 2 / 30 | Backoff exponencial ante fallas de entrega al middleware |
| `app.relay.sent-timeout-seconds` | 120 | Un evento `SENT` sin resultado en ese tiempo vuelve a enviarse |
| `app.worker.interval-ms` (middleware) | 1000 | Cada cuánto el worker procesa su bandeja |
| `app.worker.base-backoff-seconds` / `max-backoff-seconds` | 2 / 30 | Backoff ante fallas de la plataforma |
| `app.worker.max-attempts` | 10 | Intentos antes de marcar el evento como fallido definitivo |
| `security.jwt.expiration-minutes` | 480 | Duración de la sesión (8 h) |

Se cambian en el `application.yml` del servicio o como variable de entorno (por ejemplo
`APP_WORKER_MAX_ATTEMPTS=5`).

## 5. Estructura del repositorio

```
rappi-inventory-system/
├── pom.xml                      # POM padre: Spring Boot 4.0.6, Java 21, módulos
├── .env.example                 # plantilla de secretos (el .env real no se versiona)
├── scripts/                     # iniciar.ps1 y detener.ps1
├── services/
│   ├── common-events/           # contratos: InventoryChangedEvent, EventAck, SyncResult, DigitalOrder*...
│   ├── pos-api/
│   │   └── src/main/java/pe/sie/inventory/pos/
│   │       ├── auth, security, config        # login, JWT, reglas de acceso, OpenAPI
│   │       ├── user, merchant, catalog       # usuarios/roles, comercios, categorías y productos
│   │       ├── inventory                     # InventoryService.apply: único punto de escritura de stock
│   │       ├── sales, orders                 # venta presencial y pedido digital
│   │       ├── sync                          # outbox, relay, cliente del middleware, callback
│   │       ├── audit, dashboard, seed        # auditoría, indicadores, datos demo
│   │       └── common                        # errores RFC 7807, paginación
│   ├── inventory-middleware/    # EventIngestService, SyncWorker, OrderForwardService, clientes HTTP
│   └── rappi-mock-api/          # catálogo, pedidos, interruptor de caída
├── apps/web/                    # frontend React (ver sección 11)
├── tests/simulacion.ps1         # recorrido del §8 contra los servicios en marcha
├── docs/
│   ├── api/                     # OpenAPI exportado de cada servicio y colección Postman
│   ├── manual-usuario.md
│   └── manual-tecnico.md
├── data/                        # bases H2 (generada, no versionada)
└── logs/                        # salida de los servicios (generada, no versionada)
```

**Ramas Git** (§4.2 del informe): `main` (entregable), `develop` (integración) y `feature/*` (auth, products,
inventory, sales, middleware, rappi-mock, frontend). Los cambios se integran en `develop` y de ahí a `main`.

## 6. Servicios

### 6.1 pos-api

- **`InventoryService.apply(...)`** es el único método que modifica stock. Bloquea la fila con
  `@Lock(PESSIMISTIC_WRITE)` (`SELECT … FOR UPDATE`), valida que el resultado no sea negativo, hace
  `saveAndFlush` para obtener la nueva versión y escribe el movimiento, la auditoría y el evento de outbox. Ventas,
  pedidos, movimientos manuales y altas de productos pasan por aquí.
- **Ventas** (`SaleService`): una transacción por venta. Los productos se bloquean en orden de `productId` para
  evitar interbloqueos entre ventas concurrentes. El header `Idempotency-Key` se guarda en
  `sales.client_request_id` (único); repetir la misma clave devuelve la venta original con `200` en lugar de `201`.
- **Pedidos digitales** (`OrderService`): mismo mecanismo con `orders.external_order_id` como clave. Si falta stock
  el pedido queda `REJECTED` con el motivo, sin tocar el inventario.
- **Outbox** (`OutboxRelay`, cada 2 s): toma eventos `PENDING`/`RETRYING` vencidos, los envía al middleware y los
  marca `SENT`. Si la entrega falla, registra un `sync_error` con etapa `DELIVERY` y programa el reintento.
- **Ventas** (`tickets/TicketService`, solo lectura): une las ventas del mostrador y los pedidos de la app de un día
  (hora de Lima), con el nombre de cada producto, el vendedor y el stock antes/después de cada línea, que obtiene de
  `inventory_movements` por `reference_type`/`reference_id` (`SALE`/`ORDER`). Los pedidos rechazados aparecen sin
  movimiento de stock.
- **Callback** (`InternalSyncController`): el middleware informa el resultado y el evento pasa a `SYNCED`,
  `RETRYING` o `FAILED`; los errores de la plataforma se guardan con etapa `TARGET`.
- **Reintento manual** (`POST /api/sync/retry/{id}`): vuelve a poner en cola cualquier evento que no esté `SYNCED`
  (si ya lo está responde `409 ALREADY_SYNCED`) y deja un registro `SYNC_RETRY` en la auditoría.

Estados de un `sync_event`:

```mermaid
stateDiagram-v2
    [*] --> PENDING: cambio de stock
    PENDING --> SENT: entregado al middleware
    PENDING --> RETRYING: middleware no responde
    RETRYING --> SENT: reintento
    SENT --> SYNCED: plataforma actualizada
    SENT --> RETRYING: plataforma falló
    SENT --> SENT: sin resultado en 120 s, se reenvía
    SENT --> FAILED: intentos agotados en el middleware
    FAILED --> PENDING: POST /api/sync/retry/{id}
    SYNCED --> [*]
```

### 6.2 inventory-middleware

- **`EventIngestService`** guarda cada evento en `inbound_events` usando el `eventId` como clave primaria. Un
  duplicado responde `ALREADY_SYNCED` (si ya se aplicó) o `ACCEPTED` sin crear otra fila.
- **`SyncWorker`** (cada 1 s) envía los eventos pendientes a la plataforma (`PUT /mock/catalog/{merchantId}/{sku}`).
  Ante un error aplica backoff exponencial (2, 4, 8… hasta 30 s) y, tras `max-attempts`, marca la falla como
  definitiva. El resultado se informa a pos-api; si pos-api no está disponible, el aviso queda pendiente
  (`ack_pending`) y se reintenta.
- **`OrderForwardService`** reenvía los pedidos de la plataforma a pos-api con `Idempotency-Key` igual al id externo,
  y registra cada pedido en `processed_orders` para no duplicarlo.
- **`PosTokenProvider`** inicia sesión en pos-api con el usuario técnico y renueva el token cuando vence.

### 6.3 rappi-mock-api

- **Catálogo** (`catalog_items`): un ítem por `(merchantId, sku)`. Un `PUT` con `stockVersion` menor o igual al
  guardado se ignora, así un evento atrasado nunca pisa uno más nuevo.
- **Pedidos** (`mock_orders`): valida disponibilidad local y reenvía al middleware. Estados `PENDING`, `CONFIRMED`,
  `REJECTED` y `ERROR` (sin conexión, reintentable con `/retry`).
- **Caída simulada**: `POST /mock/admin/outage {"enabled": true}` hace que el catálogo responda `503`. Es un estado en
  memoria, global para todos los usuarios, y se pierde al reiniciar el servicio.

## 7. Flujos de integración

### 7.1 Escenario A: venta presencial (§3.3 del informe)

```mermaid
sequenceDiagram
    actor V as Vendedor
    participant P as pos-api
    participant M as middleware
    participant R as plataforma
    V->>P: POST /api/sales (Idempotency-Key)
    Note over P: Transacción: bloquea inventario,<br/>descuenta, movimiento, auditoría,<br/>sync_event PENDING
    P-->>V: 201 venta registrada
    P->>M: (relay) POST /integration/events
    M-->>P: ACCEPTED
    M->>R: PUT /mock/catalog/1/AGUA-625 {stock, stockVersion}
    R-->>M: 200
    M->>P: POST /internal/sync-events/{id}/result
    Note over P: sync_event SYNCED
```

Si la plataforma responde `503`, el worker reintenta con backoff y pos-api muestra el evento en `RETRYING`. La venta
ya está confirmada desde el primer paso; la caída solo retrasa la copia.

### 7.2 Escenario B: pedido digital

```mermaid
sequenceDiagram
    actor C as Cliente
    participant R as plataforma
    participant M as middleware
    participant P as pos-api
    C->>R: POST /mock/orders
    R->>M: POST /integration/orders
    M->>P: POST /api/orders (Idempotency-Key = id externo)
    Note over P: Transacción: valida y descuenta<br/>o rechaza por falta de stock
    P-->>M: CONFIRMED / REJECTED
    M-->>R: resultado
    R-->>C: estado del pedido
    Note over P,R: El descuento genera su propio sync_event,<br/>que vuelve a actualizar el catálogo (flujo A)
```

## 8. Modelo de datos

### 8.1 pos-api (14 tablas del §3.4 + tabla puente)

| Tabla | Contenido | Restricciones relevantes |
|---|---|---|
| `roles`, `users`, `user_roles` | Usuarios, contraseñas BCrypt y roles | `username` único |
| `merchants` | Comercios | `ruc` único |
| `categories` | Categorías por comercio | |
| `products` | Productos | `UNIQUE (merchant_id, sku)`, `price >= 0`, `low_stock_threshold` |
| `inventory` | Stock actual por producto | `CHECK (quantity >= 0)`, columna `version` (bloqueo optimista y `stockVersion`) |
| `inventory_movements` | Cada cambio de stock con antes/después, tipo y referencia | |
| `sales`, `sale_details` | Ventas presenciales | `client_request_id` único (idempotencia) |
| `orders`, `order_details` | Pedidos digitales | `external_order_id` único |
| `sync_events` | Outbox de sincronización | id UUID = `eventId` |
| `sync_errors` | Cada intento fallido con etapa (`DELIVERY`/`TARGET`) | |
| `audit_logs` | Auditoría inmutable | |

El esquema lo crea Flyway (`services/pos-api/src/main/resources/db/migration/V1__schema.sql`). Hibernate funciona con
`ddl-auto: validate`: si una entidad no coincide con la base, el servicio no arranca. Todo cambio de esquema debe ir
en una migración nueva (`V2__...sql`), nunca editando `V1`.

Montos en `NUMERIC(12,2)` / `BigDecimal`, en soles (PEN tiene 2 decimales).

### 8.2 inventory-middleware y rappi-mock-api

| Servicio | Tabla | Contenido |
|---|---|---|
| middleware | `inbound_events` | Bandeja de eventos recibidos (clave `event_id`), estado, intentos, próximo intento, aviso pendiente |
| middleware | `processed_orders` | Pedidos ya reenviados (idempotencia) |
| simulador | `catalog_items` | Catálogo visible al cliente con `stock_version` |
| simulador | `mock_orders` | Pedidos de clientes |

Las bases H2 quedan en `data/` (`pos-api.mv.db`, etc.). Con `AUTO_SERVER=TRUE` se pueden inspeccionar con un cliente
JDBC mientras el servicio corre (usuario `sa`, sin contraseña).

## 9. Seguridad

- **Autenticación**: `POST /api/auth/login` devuelve un JWT HS256 firmado con `JWT_SECRET`, válido 8 horas. Lleva
  los claims `roles` y `merchantId`. Los tres servicios validan el token con el mismo secreto (Spring Security OAuth2
  Resource Server).
- **Contraseñas**: BCrypt. El sistema no guarda contraseñas en texto plano ni las escribe en los logs.
- **Autorización por rol** (`@PreAuthorize` y reglas en `SecurityConfig`):

| Rol | Puede |
|---|---|
| ADMIN_GENERAL | Todo, en todos los comercios; crear comercios |
| ADMIN_COMERCIO | Gestionar productos, inventario, usuarios y ver sincronización, indicadores y auditoría de su comercio |
| VENDEDOR | Ver productos y registrar ventas de su comercio |
| OPERADOR_TECNICO | Ver sincronización, indicadores y auditoría de todos los comercios; reintentar envíos |
| SISTEMA_EXTERNO | Endpoints de integración (`/internal/**`, `/integration/**`, `POST /api/orders`) |
| CLIENTE | Reservado; la tienda simulada no requiere sesión |

- **Aislamiento por comercio**: `MerchantAccessGuard` compara el `merchantId` pedido con el del token. Un usuario de
  comercio que pide datos de otro recibe `403` (CP11).
- **Secretos**: solo por variables de entorno o `.env`, que no se versiona. El repositorio contiene únicamente
  `.env.example` con marcadores.
- **Endpoints públicos**: login, `/actuator/health`, Swagger y los endpoints de la tienda simulada (`/mock/**`),
  que en un sistema real estarían del lado de la plataforma externa.

## 10. API REST

Referencia completa: Swagger UI de cada servicio, o los archivos de `docs/api/` (OpenAPI 3 y colección Postman).

### 10.1 pos-api

| Método y ruta | Función | RF |
|---|---|---|
| `POST /api/auth/login` | Iniciar sesión | RF01 |
| `GET/POST /api/users`, `PUT /api/users/{id}` | Usuarios y roles | RF02 |
| `GET/POST /api/merchants`, `GET/PUT /api/merchants/{id}` | Comercios | RF03 |
| `GET/POST /api/categories`, `PUT /api/categories/{id}` | Categorías | RF04 |
| `GET/POST /api/products`, `GET/PUT/DELETE /api/products/{id}` | Productos (DELETE = desactivar) | RF05 |
| `GET /api/inventory`, `POST /api/inventory/movements` | Existencias y movimientos | RF06 |
| `POST /api/sales` (`Idempotency-Key`), `GET /api/sales[/{id}]` | Venta presencial | RF07, RF09 |
| `POST /api/orders` (`Idempotency-Key`), `GET /api/orders[/{id}]` | Pedido digital | RF08 |
| `GET /api/alerts/low-stock` | Stock bajo | RF11 |
| `GET /api/inventory/movements` | Historial de movimientos | RF12 |
| `GET /api/sync/events[/{id}]` | Envíos y sus errores | RF10, RF13 |
| `POST /api/sync/retry/{id}` | Reintentar un envío | RF14 |
| `GET /api/tickets?date=&channel=` | Ventas y pedidos de un día con detalle y stock antes/después | RF09, RF12 |
| `GET /api/dashboard` | Indicadores | RF15 |
| `GET /api/audit-logs` | Auditoría | RF16 |
| `POST /internal/sync-events/{id}/result` | Resultado del middleware (SISTEMA_EXTERNO) | — |

### 10.2 inventory-middleware y rappi-mock-api

| Servicio | Método y ruta | Función |
|---|---|---|
| middleware | `POST /integration/events` | Recibir un evento de inventario |
| middleware | `POST /integration/orders` | Recibir un pedido de la plataforma |
| middleware | `GET /integration/monitor/events` | Estado de la bandeja (también OPERADOR_TECNICO) |
| simulador | `GET /mock/catalog[?merchantId=]` | Catálogo visible al cliente |
| simulador | `GET/PUT /mock/catalog/{merchantId}/{sku}` | Leer / actualizar un ítem (el PUT lo usa el middleware) |
| simulador | `POST /mock/orders`, `GET /mock/orders/{id}`, `POST /mock/orders/{id}/retry` | Pedidos |
| simulador | `GET/POST /mock/admin/outage` | Consultar / activar la caída simulada |

### 10.3 Convenciones

- Listados paginados: `?page=0&size=20&sort=campo,asc`; respuesta `{content, page, size, totalElements, totalPages}`.
- Errores en formato RFC 7807 (`application/problem+json`) con un campo `code` estable, por ejemplo:

```json
{ "status": 422, "title": "Unprocessable Content", "code": "INSUFFICIENT_STOCK",
  "detail": "Stock insuficiente para AGUA-625: disponible 2, solicitado 3" }
```

- Ejemplo de venta con `curl`:

```bash
TOKEN=$(curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"vendedor","password":"<SEED_PASSWORD>"}' | jq -r .accessToken)
curl -s localhost:8080/api/sales -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $(uuidgen)" \
  -d '{"items":[{"productId":1,"quantity":2}]}'
```

## 11. Frontend

`apps/web`: React 19, TypeScript, Vite, React Router y TanStack Query. Una sola aplicación con tres áreas.

| Carpeta | Contenido |
|---|---|
| `src/api` | `http.ts` (cliente `fetch` con token, errores `ApiError` con `code` y `fields`) y `types.ts` (DTO) |
| `src/auth` | `AuthContext`: sesión en `sessionStorage`, roles, comercio elegido por los roles globales |
| `src/components` | `Shell` (menú por rol), `StockPair` (contador tienda/app), `Modal`, `Toast`, estados |
| `src/pages` | Login, Vender, Ventas, Inventario, Sincronización, Indicadores, Auditoría, Equipo |
| `src/store` | Tienda en línea simulada "al toque" (`StorePage.tsx` y su hoja `store.css`): convenciones de app de delivery con marca ficticia; no reproduce nombre, logo ni colores de Rappi |
| `src/lib` | Carrito (reducer con montos en céntimos), formato de moneda y fechas es-PE, catálogo de la app |
| `e2e` | Pruebas Playwright |

- **Proxy**: `vite.config.ts` envía `/api` a `:8080` y `/mock` a `:8082`; el navegador habla con un solo origen y
  no hace falta CORS.
- **Datos en vivo**: las pantallas de sincronización, inventario e indicadores consultan cada 3–5 s
  (`refetchInterval`).
- **Idempotencia en el POS**: cada ticket genera su `Idempotency-Key` con `crypto.randomUUID()` y la conserva hasta
  que la venta se confirma.
- **Rutas protegidas**: `RequireRole` redirige a la pantalla inicial del rol. Es solo comodidad de interfaz; la
  autorización real la hace el backend.
- **Diseño**: tipografía Archivo (variable), paleta verde (tienda) y cobalto (app), mostaza para pendientes. Los
  tokens están al inicio de `src/styles.css`.

Comandos (en `apps/web`): `npm run dev`, `npm run build`, `npm test`, `npm run e2e`, `npm run lint`.

## 12. Pruebas

| Nivel | Comando | Qué cubre |
|---|---|---|
| Backend (42 pruebas) | `mvn verify` en la raíz | JUnit 5, Mockito, Spring Boot Test + MockMvc sobre H2 en memoria |
| Frontend unitarias (4) | `npm test` en `apps/web` | Carrito: totales, límite de stock, quitar y vaciar |
| Frontend E2E (6) | `npm run e2e` en `apps/web` | Flujos reales en Chrome; requiere los servicios encendidos |
| Simulación del §8 | `powershell -ExecutionPolicy Bypass -File tests\simulacion.ps1` | Recorrido 20/20 → 17/17 → 15/17 → 15/15 → 14/14 contra los servicios |

Casos de prueba del §9 del informe:

| Caso | Dónde |
|---|---|
| CP01, CP02 (login válido / inválido) | `AuthIntegrationTest`; CP02 también en E2E |
| CP03, CP11 (catálogo, aislamiento por comercio) | `CatalogIntegrationTest` |
| CP04, CP06, CP07, CP12 (venta, stock negativo, concurrencia, movimientos) | `SaleIntegrationTest`; CP04 también en E2E |
| CP05, CP08, CP09, CP10 (pedido digital, duplicados, caída, reintento) | `OrderAndSyncIntegrationTest`, `MiddlewareIntegrationTest`; CP05 y CP09/CP10 también en E2E |
| Historial de ventas RF09/RF12 (detalle, stock antes/después, rechazos, permisos) | `TicketIntegrationTest`; también en E2E |

CP07 lanza 16 ventas simultáneas contra un stock de 10: deben aceptarse exactamente 10 y el stock final debe ser 0.
Las pruebas E2E leen la contraseña demo de la variable `SEED_PASSWORD` o del `.env` de la raíz.

## 13. Operación y diagnóstico

| Síntoma | Causa probable | Qué hacer |
|---|---|---|
| Un servicio no arranca: `JWT_SECRET` no resuelto | Falta `.env` o se ejecutó fuera de la raíz | Crear `.env`; ejecutar los `.jar` desde la raíz |
| `Port 8080 was already in use` | Quedó una instancia anterior | `scripts\detener.ps1` |
| `Schema validation: missing column` | Se cambió una entidad sin migración | Agregar `V2__...sql`; en desarrollo, borrar `data/` |
| La app no se actualiza y los envíos quedan `RETRYING` | Caída simulada activa o simulador apagado | `GET /mock/admin/outage`; revisar `logs/rappi-mock-api.log` |
| Envíos en `SENT` que no avanzan | Middleware apagado tras recibirlos | Encender el middleware; a los 120 s se reenvían solos |
| `401` en todas las llamadas desde la web | Token vencido o `JWT_SECRET` cambiado | Volver a iniciar sesión |
| Las tildes se ven mal en la consola de un script | PowerShell 5.1 leyó el script sin BOM | Los `.ps1` del repositorio se guardan en UTF-8 con BOM; mantenerlo al editarlos |

- **Logs**: `logs/<servicio>.log`. Los mensajes de sincronización registran el id, tipo y fecha del evento, nunca la
  carga completa. Un `WARN` durante la caída simulada es esperado.
- **Monitoreo**: `/actuator/health` en cada servicio; la pantalla *Sincronización* y `GET /api/sync/events` para el
  estado del outbox; `GET /integration/monitor/events` para la bandeja del middleware.
- **Reiniciar datos**: `scripts\iniciar.ps1 -Reiniciar`, o detener los servicios y borrar `data/`.

## 14. Paso a producción (PostgreSQL)

Cada servicio incluye `application-prod.yml`. Para usar PostgreSQL:

1. Crear una base por servicio (por ejemplo `pos_api`, `inventory_middleware`, `rappi_mock`).
2. Definir `SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` y las URL entre servicios.
3. Arrancar: Flyway crea el esquema. Las migraciones están escritas en SQL compatible con PostgreSQL.
4. Servir el frontend compilado (`npm run build` genera `apps/web/dist/`) detrás de un proxy inverso que envíe `/api`
   y `/mock` a los servicios, igual que hace Vite en desarrollo.

En `prod` el seeder está desactivado: el primer administrador general debe crearse por migración o script.

## 15. Trazabilidad con el informe

| Informe | Implementación |
|---|---|
| RF01–RF16 | Tabla de la [sección 10.1](#101-pos-api) y pantallas del manual de usuario (RF09/RF12: pantalla *Ventas*) |
| RNF01 seguridad | JWT, BCrypt, roles, aislamiento por comercio ([sección 9](#9-seguridad)) |
| RNF de integridad | `CHECK (quantity >= 0)`, bloqueo pesimista, transacciones, idempotencia |
| RNF de disponibilidad | Outbox + reintentos: la tienda vende aunque la plataforma esté caída |
| RNF08 sincronización ≥ 99 % | Medido en vivo en *Indicadores* (envíos sincronizados / total) |
| RNF de auditoría | `audit_logs` inmutable, un registro por cada cambio |
| §3.4 reglas de negocio | Tabla *Reglas de negocio → implementación* del `README.md` |
| §4.2 ramas | `main`, `develop`, `feature/*` |
| §8 simulación | `tests/simulacion.ps1` y guion del manual de usuario |
| §9 casos de prueba | [Sección 12](#12-pruebas) |

## 16. Limitaciones y trabajo pendiente

- **RabbitMQ**: el transporte pos-api → middleware es HTTP. Para pasar a una cola basta con sustituir
  `MiddlewareClient` (pos-api) por un publicador y `POST /integration/events` por un consumidor; outbox,
  deduplicación y reintentos se mantienen.
- **Docker Compose y Testcontainers**: no incluidos porque el equipo de desarrollo no dispone de Docker. Las pruebas
  de integración usan H2 en modo PostgreSQL.
- **Pruebas de carga (k6)**: pendientes; CP07 cubre la concurrencia a nivel funcional.
- **Plataforma simulada**: no implementa la API real de Rappi (no hay acceso autorizado); su contrato es propio.
- **Caída simulada**: estado en memoria y global; se pierde al reiniciar el simulador.
