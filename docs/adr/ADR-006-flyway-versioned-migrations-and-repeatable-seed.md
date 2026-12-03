# ADR-006: Migraciones Flyway (`V1`–`V52`), validación estricta JPA y seed repetible

- **Estado:** Aceptado
- **Fecha:** 2026-10-18 (actualizado hasta `V52` en 2026-12-02)
- **Módulos afectados:** `backend/src/main/resources/db/migration/`, `backend/src/main/resources/db/seed/`, persistencia JPA de todos los módulos

## Contexto

El sistema evoluciona a lo largo de múltiples sprints y ramas paralelas con seis desarrolladores modificando tablas de distintos módulos. Al mismo tiempo, las pruebas y validaciones con el cliente requieren un conjunto de datos reales calibrados (agosto de 2026) que no debe mezclarse con el esquema estructural ni duplicarse al reiniciar el contenedor.

Dejar que Hibernate genere o modifique el esquema automáticamente (`ddl-auto=update`) ocultaría desalineaciones entre entidades JPA y SQL real, rompiendo despliegues en producción o restauraciones de respaldos.

## Decisión

Gestionar el 100 % del esquema relacional en **PostgreSQL 16** exclusivamente mediante **Flyway**, con tres reglas estrictas:

1. **Separación entre migraciones versionadas y seed repetible:**
   - `classpath:db/migration` contiene únicamente DDL e invariantes de esquema (`V1`–`V52`, 51 scripts activos, inmutables una vez integrados en `main`).
   - `classpath:db/seed/R__seed_august_2026_operational_data.sql` es una migración repetible idempotente cargada explícitamente en `application-dev.properties` y `application-prod.properties` (`spring.flyway.locations=classpath:db/migration,classpath:db/seed`), aplicada solo cuando se inicializa un volumen nuevo o cambia su checksum.
2. **Validación estricta de JPA y soporte de ramas paralelas:**
   - `spring.jpa.hibernate.ddl-auto=validate` garantiza que cada arranque (local, producción y pruebas de integración) falle de inmediato si una entidad JPA no coincide exactamente con las columnas y tipos definidos en Flyway.
   - `spring.flyway.out-of-order=true` permite integrar ramas desarrolladas en paralelo sin reescribir versiones ya aplicadas en otros entornos.
3. **Aislamiento de datos y privacidad en SQL versionado:**
   - **Cero claves foráneas (`FOREIGN KEY`) entre tablas de módulos distintos** (por ejemplo, `V49` añade `vendor_close_products.product_id` con `CHECK (product_id > 0)` sin FK hacia `inventory`), preservando los límites de Spring Modulith también en la base de datos.
   - **Cero datos personales reales sensibles** (cédulas reales, teléfonos personales, contraseñas en texto plano) ni parámetros comerciales ficticios en migraciones de esquema.

## Alternativas descartadas

- **`spring.jpa.hibernate.ddl-auto=update`:** descartado por impredecible en producción, incapaz de expresar constraints complejos (`CHECK`, índices parciales únicos, `NUMERIC(30,12)`) e incompatible con auditoría de cambios.
- **Claves foráneas globales entre todos los módulos:** descartadas porque acoplan físicamente tablas de módulos independientes y dificultan restauraciones parciales o migraciones desacopladas.

## Consecuencias

### Positivas
- Esquema 100 % reproducible desde cero en desarrollo, CI (Testcontainers) y producción (`GasStationControlSetup.exe`).
- Detección temprana de cualquier desfase JPA vs SQL antes de llegar a `main`.
- Base calibrada de agosto de 2026 disponible automáticamente para demostraciones y validaciones sin pasos manuales.

### Negativas / compromisos
- Requiere coordinar el siguiente número de versión `V<N>` entre ramas abiertas antes de hacer merge (documentado en `docs/database-change-control.md`).
- La integridad referencial entre módulos (p. ej. `worker_id` o `product_id`) se valida en la capa de aplicación mediante contratos públicos en lugar de FKs SQL.

## Trazabilidad en el código

- Migraciones: `backend/src/main/resources/db/migration/V1__*.sql` .. `V52__monthly_distribution_profile_validity.sql`
- Seed operativo: `backend/src/main/resources/db/seed/R__seed_august_2026_operational_data.sql` y `docs/august-2026-seed.md`
- Configuración: `backend/src/main/resources/application.properties`, `application-dev.properties`, `application-prod.properties`
- Protocolo de control de cambios: `docs/database-change-control.md`
