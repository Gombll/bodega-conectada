# Base de datos

Las migraciones viven dentro de cada servicio y las aplica Flyway al arrancar (convención de Spring Boot):

| Servicio | Migraciones | Tablas |
|---|---|---|
| pos-api | `services/pos-api/src/main/resources/db/migration` | las 14 del informe (§3.4) + `user_roles` |
| inventory-middleware | `services/inventory-middleware/src/main/resources/db/migration` | `inbound_events`, `processed_orders` |
| rappi-mock-api | `services/rappi-mock-api/src/main/resources/db/migration` | `catalog_items`, `mock_orders` |

Los datos demo (seeds) los crea `pe.sie.inventory.pos.seed.DataSeeder` cuando `app.seed.enabled=true` (perfil `dev`),
con contraseñas leídas de variables de entorno, para no versionar credenciales en SQL.

Para no romper las bases existentes, una modificación del esquema va en un archivo nuevo `V2__descripcion.sql`; nunca se editan las migraciones ya aplicadas.
