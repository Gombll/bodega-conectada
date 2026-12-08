# rappi-inventory-system

Backend del proyecto *Propuesta de mejora mediante sistemas de información para Rappi Perú* (curso Sistema de Información Empresarial, Piura 2026).
Automatiza la sincronización del inventario de un pequeño comercio (POS) con una plataforma de delivery simulada.

> Proyecto académico. El simulador **no** usa ni imita la API real de Rappi (no hay acceso autorizado a ella); es una
> plataforma externa ficticia para probar la integración. Las metas de los RNF son académicas.

## Arquitectura

```
 POS / Admin (apps/web)                             Cliente (pedidos)
          │ JWT                                           │
          ▼                                               ▼
 ┌─────────────────┐  outbox → HTTP   ┌──────────────────────┐   PUT catálogo   ┌──────────────────┐
 │ pos-api  :8080  │ ───────────────▶ │ inventory-middleware │ ───────────────▶ │ rappi-mock-api   │
 │ inventario      │ ◀─────────────── │ :8081                │                  │ :8082            │
 │ autoritativo    │   resultado      │ dedup + reintentos   │ ◀─────────────── │ catálogo/pedidos │
 └─────────────────┘   (callback)     └──────────────────────┘   pedido digital └──────────────────┘
        │ H2 (dev) / PostgreSQL (prod)          │ H2                                    │ H2
```

| Servicio | Responsabilidad |
|---|---|
| `services/pos-api` | Auth JWT, usuarios/roles, comercios, categorías, productos, inventario, movimientos, ventas, pedidos digitales, outbox de sincronización, auditoría, indicadores. Las 14 tablas del informe (§3.4). |
| `services/inventory-middleware` | Recibe eventos del outbox, deduplica por `eventId`, actualiza el simulador con reintentos y backoff exponencial, informa el resultado a pos-api y reenvía los pedidos digitales con idempotencia. |
| `services/rappi-mock-api` | Catálogo visible para clientes, creación de pedidos y un interruptor para simular caídas. |
| `services/common-events` | Contratos (DTO) compartidos. |

### Reglas de negocio → implementación

| Regla (§3.4) | Cómo se garantiza |
|---|---|
| Inventario nunca negativo | `CHECK (quantity >= 0)` en BD y validación en `InventoryService.apply` → 422 `INSUFFICIENT_STOCK` |
| Cada comercio solo accede a sus datos | `merchantId` en el JWT + `MerchantAccessGuard` → 403 |
| Una venta descuenta una sola vez | Venta en una transacción + `Idempotency-Key` (`sales.client_request_id UNIQUE`) |
| Toda modificación de stock genera movimiento | `InventoryService.apply` es el único punto de escritura: movimiento + auditoría + evento |
| Sin sobreventa con ventas simultáneas | `SELECT … FOR UPDATE` (`@Lock(PESSIMISTIC_WRITE)`) en orden de `productId` |
| Una venta no se pierde ante desconexión | Outbox transaccional (`sync_events`) escrito en la misma transacción que la venta |
| Sincronización fallida se reintenta | Relay del outbox y worker del middleware con backoff; `POST /api/sync/retry/{id}` |
| Eventos duplicados no descuentan | Dedup por `eventId` en el middleware; los eventos llevan el estado absoluto + `stockVersion` y el simulador ignora versiones antiguas |

## Requisitos

- JDK 21 o superior (probado con JDK 25) y Maven 3.9+
- No necesita Docker: en el perfil `dev` cada servicio usa H2 en archivo (`./data/`) en modo PostgreSQL.

## Documentación

- [Manual de usuario](docs/manual-usuario.md): uso de cada pantalla, roles y guion de demostración.
- [Manual técnico](docs/manual-tecnico.md): arquitectura, instalación, configuración, API, datos, seguridad y pruebas.

## Inicio rápido

```powershell
Copy-Item .env.example .env      # y completar los tres valores
powershell -ExecutionPolicy Bypass -File scripts\iniciar.ps1     # -Reiniciar para datos demo limpios
# ... abrir http://localhost:5173
powershell -ExecutionPolicy Bypass -File scripts\detener.ps1
```

## Puesta en marcha (paso a paso)

1. Configurar secretos (el `.env` **no** se versiona):
   ```powershell
   Copy-Item .env.example .env
   # editar .env: JWT_SECRET (mín. 32 caracteres; p. ej. `openssl rand -base64 48`), SYSTEM_PASSWORD y SEED_PASSWORD
   ```
2. Compilar y probar:
   ```powershell
   mvn verify
   ```
3. Levantar los tres servicios **desde la raíz del repositorio** (así leen `.env` y crean `./data/`), cada uno en su terminal:
   ```powershell
   java -jar services/pos-api/target/pos-api-0.1.0-SNAPSHOT.jar
   java -jar services/inventory-middleware/target/inventory-middleware-0.1.0-SNAPSHOT.jar
   java -jar services/rappi-mock-api/target/rappi-mock-api-0.1.0-SNAPSHOT.jar
   ```
   También sirve `mvn -pl services/pos-api spring-boot:run` (lee `../../.env` y crea `data/` dentro del módulo).
4. Swagger UI: http://localhost:8080/swagger-ui.html · http://localhost:8081/swagger-ui.html · http://localhost:8082/swagger-ui.html
5. Simulación del §8 de punta a punta:
   ```powershell
   powershell -ExecutionPolicy Bypass -File tests\simulacion.ps1
   ```

Para reiniciar los datos, detener los servicios y borrar la carpeta `data/`.

### Usuarios demo (perfil dev)

Los crea `DataSeeder` en una base vacía con la contraseña `SEED_PASSWORD`:

| Usuario | Rol | Comercio |
|---|---|---|
| `admin` | ADMIN_GENERAL | — |
| `operador` | OPERADOR_TECNICO | — |
| `admin.bodega` / `vendedor` | ADMIN_COMERCIO / VENDEDOR | 1 · Bodega San Miguel (5 productos, stock 20) |
| `admin.sol` / `vendedor.sol` | ADMIN_COMERCIO / VENDEDOR | 2 · Minimarket El Sol |
| `SYSTEM_USERNAME` (`sistema`) | SISTEMA_EXTERNO | — (usado por middleware y simulador; contraseña `SYSTEM_PASSWORD`) |

## Endpoints de pos-api

Los 14 del informe (§7) más los que piden los RF:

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
| `GET /api/alerts/low-stock` | Alertas de stock bajo | RF11 |
| `GET /api/inventory/movements` | Consultar movimientos | RF12 |
| `GET /api/sync/events[/{id}]` | Sincronizaciones y sus errores | RF10, RF13 |
| `POST /api/sync/retry/{id}` | Reintentar | RF14 |
| `GET /api/tickets?date=&channel=` | Ventas y pedidos del día con detalle y stock antes/después | RF09, RF12 |
| `GET /api/dashboard` | Indicadores | RF15 |
| `GET /api/audit-logs` | Auditoría | RF16 |
| `POST /internal/sync-events/{id}/result` | Callback del middleware (solo SISTEMA_EXTERNO) | — |

Los errores siguen RFC 7807 (`application/problem+json`) con un campo `code` estable. Los montos están en soles (PEN, 2 decimales).
Especificaciones OpenAPI exportadas y colección Postman en [`docs/api/`](docs/api/).

## Pruebas (casos del §9)

`mvn verify` ejecuta 42 pruebas (JUnit 5, Mockito, Spring Boot Test + MockMvc sobre H2 en memoria):

| Caso | Prueba |
|---|---|
| CP01, CP02 | `AuthIntegrationTest` |
| CP03, CP11 | `CatalogIntegrationTest` |
| CP04, CP06, CP07, CP12 | `SaleIntegrationTest` (CP07: 16 ventas concurrentes contra stock 10 → 10 aceptadas, 6 rechazadas, stock final 0) |
| CP05, CP08, CP09, CP10 | `OrderAndSyncIntegrationTest` (pos-api) y `MiddlewareIntegrationTest` |
| Historial de ventas (RF09, RF12) | `TicketIntegrationTest` |
| Reglas de stock (unitarias) | `InventoryServiceTest` |
| Simulador | `RappiMockIntegrationTest` |
| Flujo completo con los 3 servicios | `tests/simulacion.ps1` |

## Frontend (`apps/web`)

Una sola app React 19 + TypeScript (Vite) con tres áreas según el rol:

| Ruta | Quién | Qué hace |
|---|---|---|
| `/vender` | Vendedor, admin de comercio | POS: ticket, cobro con `Idempotency-Key` (no duplica la venta si se reintenta) |
| `/ventas` | Admins y operador técnico | Ticket de cada venta del mostrador y cada pedido de la app, con stock antes → después |
| `/inventario`, `/sincronizacion`, `/indicadores`, `/auditoria`, `/equipo` | Admins y operador técnico | Inventario con stock tienda/app lado a lado, envíos a la app con reintento y caída simulada, indicadores, auditoría, usuarios |
| `/tienda` | Público | "al toque", plataforma de delivery **ficticia** (rappi-mock-api): catálogo, carrito y pedidos |

```powershell
cd apps/web
npm install
npm run dev        # http://localhost:5173 (proxy /api → 8080 y /mock → 8082)
npm test           # pruebas unitarias (vitest)
npm run e2e        # Playwright con el Chrome del equipo; requiere los 3 servicios encendidos
npm run build      # build de producción en dist/
```

Las pruebas E2E (`apps/web/e2e/flujo.spec.ts`) cubren CP02, CP04, CP05, CP09/CP10 y la pantalla Ventas desde la interfaz, y leen
la contraseña demo de `SEED_PASSWORD` o del `.env` de la raíz.

## Perfil `prod` y pendientes

- `application-prod.yml` en cada servicio apunta a PostgreSQL (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`). Las migraciones Flyway son SQL compatible con PostgreSQL.
- **Pendiente:** el transporte entre pos-api y el middleware es HTTP (outbox + relay). Pasar a RabbitMQ (§3.1) supone sustituir `MiddlewareClient` (pos-api) y el endpoint `/integration/events` por un publicador y un consumidor de cola; el resto (outbox, dedup y reintentos) no cambia.
- **Pendiente:** `docker-compose.yml`, Testcontainers y k6, porque requieren Docker (sprint 5).
