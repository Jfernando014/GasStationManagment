# ADR-008: Pirámide de pruebas multicapa y gate de calidad en GitHub Actions

- **Estado:** Aceptado
- **Fecha:** 2026-12-01 (consolidado tras `SR-04`, `SR-12`, `SR-13` y `SR-17`)
- **Módulos afectados:** `.github/workflows/ci-pipeline.yml`, `backend/src/test/`, `frontend/src/**/*.spec.ts`, `frontend/e2e/`, `frontend/scripts/pwa.spec.mjs`

## Contexto

El sistema concentra cálculos financieros y operativos críticos (cierres de planilla, cuadre de caja, variaciones de tanques, repartos de metas e incentivos) desarrollados en paralelo por seis personas. Un cambio aparentemente menor en una migración Flyway, un listener de cierre o una pantalla Angular puede introducir regresiones silenciosas si solo se prueban unidades aisladas con mocks.

Al mismo tiempo, ejecutar ~2.000 pruebas backend que levantan un contenedor PostgreSQL independiente por cada clase hacía el pipeline lento y costoso en memoria.

## Decisión

Establecer una **pirámide de pruebas de 4 capas** ejecutada obligatoriamente en cada Pull Request hacia `main` mediante `.github/workflows/ci-pipeline.yml`:

1. **Capa 1 — Pruebas unitarias y de arquitectura:**
   - **Backend:** JUnit 5 + Mockito para reglas de dominio, fórmulas matemáticas y verificación de fronteras Spring Modulith (`ApplicationModules.of(GasStationApplication.class).verify()`).
   - **Frontend:** `ng lint` (ESLint) + **Vitest** (~654 pruebas unitarias de componentes, servicios y helpers) + build de producción (`ng build --configuration=production`).
2. **Capa 2 — Pruebas de integración backend con PostgreSQL real compartido (`SR-04`, `SR-12`):**
   - Se reutiliza un contenedor PostgreSQL 16 único por ejecución mediante **Testcontainers** (`SharedPostgres`), reduciendo drásticamente el tiempo total de `mvn test` (~2.058 pruebas backend).
   - `FullBackendIntegrationTestBase`, `SecurityAndAppearanceIntegrationTest` y `JournalLifecycleIntegrationTest` validan el stack completo real: Flyway `V1`–`V52`, autenticación JWT, personalización de colores, ciclo completo de Pasos 1–6, bloqueo en solo lectura, los 5 listeners de `JournalClosedEvent` y descarga real de los 4 archivos `.xlsx`.
3. **Capa 3 — Verificación de artefacto PWA:**
   - `npm run test:pwa` (`frontend/scripts/pwa.spec.mjs`) verifica sobre el build real de producción la presencia y coherencia de `ngsw.json`, `manifest.webmanifest`, íconos y exclusión de `/api/**`.
4. **Capa 4 — Pruebas End-to-End (E2E) en navegador real (`SR-13`):**
   - **Playwright** (`frontend/e2e/`) se ejecuta en CI contra el stack real levantado con Docker Compose (`db` + `backend` + `frontend`):
     - `01-journal-closing.spec.ts`: login UI, preparación de pasos, observación, cierre definitivo y bloqueo solo lectura.
     - `02-journal-step-reset.spec.ts`: apertura de jornada, guardado, restablecimiento con confirmación modal y verificación de estado limpio.
     - `03-incentives-rules-and-calculation.spec.ts`: navegación de incentivos, consulta histórica, programación de regla futura y cálculo mensual.
   - En CI, Playwright se instala en un directorio aislado (`/tmp/pw-runner` con `NODE_PATH`) para evitar colisiones de permisos `EACCES` con el volumen `frontend/node_modules` montado por Docker como `root`.
   - Se complementa con un guion de validación asistida junto al cliente en `docs/e2e-client-validation-checklist.md`.

## Alternativas descartadas

- **Usar H2 en memoria para pruebas de integración:** descartado porque no valida sintaxis ni constraints específicos de PostgreSQL 16 (`NUMERIC(30,12)`, índices parciales únicos, `pg_dump`/`pg_restore`, SQL nativo de migraciones).
- **Ejecutar pruebas E2E solo manualmente antes de la entrega:** descartado porque no protege contra regresiones en flujos críticos entre Pull Requests.

## Consecuencias

### Positivas
- Alta confianza antes de cada merge a `main`: un PR verde garantiza integridad desde el SQL de Flyway hasta la UI renderizada en Chromium.
- Tiempo de CI contenido (~6–8 minutos completos) gracias a `SharedPostgres` y al runner aislado de Playwright.
- Artefactos de reporte Playwright subidos automáticamente si algún flujo E2E falla en CI.

### Negativas / compromisos
- Requiere Docker disponible tanto en el runner de CI como localmente para ejecutar la capa de Testcontainers y E2E.
- Las pruebas E2E deben mantenerse deterministas e idempotentes respecto a la zona horaria (`America/Bogota`) y fechas ya cerradas.

## Trazabilidad en el código

- Pipeline CI: `.github/workflows/ci-pipeline.yml`
- Integración backend: `backend/src/test/java/.../integration/` (`FullBackendIntegrationTestBase.java`, `SecurityAndAppearanceIntegrationTest.java`, `JournalLifecycleIntegrationTest.java`)
- E2E Playwright y checklist cliente: `frontend/playwright.config.ts`, `frontend/e2e/`, `docs/e2e-client-validation-checklist.md`
- Pruebas PWA: `frontend/scripts/pwa.spec.mjs`
