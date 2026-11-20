# Prioridad 2 — Integración funcional de metas y estadísticas

Rama verificada: `fix/own-sprints-technical-debt`. Sin operaciones Git de escritura.

Las cuatro fuentes productivas están conectadas. SCRUM-40 y SCRUM-84 consultan el
histórico confirmado de SCRUM-107 por defecto; la carga manual queda como análisis
explícito opcional. SCRUM-83 usa líneas registradas de producto y asistencia congelada
por Workers. C-14 consulta metas/perfiles registrados y calcula la proyección con la
malla persistida y el motor existente de reparto.

## Resultado comprobado desde Angular y HTTP autenticado

| Flujo | Resultado |
| --- | --- |
| Combustible, 01–28 agosto 2026 | 56 totales fecha/jornada. Día: 15.819,654 gal; promedio 564,99. Noche: 9.086,230 gal; promedio 324,51. Cada promedio tiene 28 observaciones y fracción exacta. |
| Canastilla agregada, 01–28 agosto | Día: 5.303.300 COP; promedio 189.403,57. Noche: 1.877.600 COP; promedio 67.057,14. Estos totales no se convierten en categorías ni unidades de producto. |
| Escenarios lunes día/noche | Cuatro observaciones por escenario; promedios 573,74 y 305,74 gal. Consulta real, sin observaciones manuales. |
| Promedio histórico por día de semana | Siete filas, valores decimales y fracciones exactas; conserva la regla previa de días de estación con total distinto de cero. |
| Agosto completo, hasta el 31 | `UNAVAILABLE / INCOMPLETE_HISTORY`; sin promedios parciales presentados como mes completo ni ventas cero para fechas ausentes. |
| SCRUM-83, 01–28 agosto | `BASKET_DETAIL_INCOMPLETE`: el seed no trae líneas de producto. Angular explica la insuficiencia. |
| SCRUM-83, cierre adicional del 29 | Producto real del catálogo registrado por HTTP en la base desechable, dos unidades ADITIVO por 25 COP. Tabla, detalle, participación y gráficas disponibles. Tres turnos verificados, incluidos dos sin ventas de canastilla; promedio estación 8,33 COP/turno. |
| Cambio posterior del catálogo | Cambiar SKU, precio, categoría y activo no altera importe, categoría, cantidad ni ID del producto de la venta registrada. |
| C-14 sin configuración | El seed original no contiene metas ni perfiles. La interfaz muestra configuración faltante y exige seleccionar un perfil registrado. |
| C-14, malla original de agosto | Rechazo conservado: `2026-08-01, Mónica Dorado, DIA`, incompatible con su rol APOYO. La interfaz identifica fecha, persona y código. No se filtran asignaciones para ocultarlo. |
| C-14, configuración válida de prueba | Perfil de la fixture existente y metas registradas mediante HTTP, solo en PostgreSQL desechable. Malla válida creada mediante la API pública para agosto del año siguiente al de ejecución. Reparto oficial conserva exactamente 26.920 gal y 8.400.000 COP; cero horas descubiertas. Se identifica como proyección, sin registrar metas individuales. |
| Exportaciones | PNG válido y PPTX de cuatro diapositivas, con fuente histórica y rango 01–28 agosto. El balance no presenta ese rango parcial como mes completo. |
| Estadísticas a 390 px | Sin solapamiento con breadcrumb ni desbordamiento horizontal de la página. Tabla y pestañas conservan desplazamiento interno. |

El año y los presupuestos de la prueba de reparto son configuración de prueba
explícita, no datos operativos ni reglas incorporadas por defecto a producción.

## Contratos y persistencia

- `SalesHistoryReadPort`: suma decimal exacta de los cuatro combustibles o del COP de
  canastilla en snapshots confirmados. Una fecha ausente o pendiente impide certificar
  el intervalo. Solo fechas certificadas pueden representar cero.
- `SalesAssignmentReadPort`: usa el nuevo contrato público `ScheduleAssignmentQuery`
  de Shifts; conserva fechas de la hoja mensual, códigos reales y descansos. La malla
  no se utiliza como prueba de asistencia.
- `BasketSalesReadPort`: contrasta los cierres fuente con los snapshots confirmados,
  exige conciliación del detalle con el subtotal COP y usa UUID de línea, Worker UUID,
  ID de catálogo capturado al guardar, categoría registrada, unidades e importe neto.
  No reconstruye líneas con precios/categorías actuales ni reparte subtotales COP.
- `WorkedShiftsReadPort`: utiliza `WorkerDayHours` y `HoursSync` de Workers, con cierre
  y novedades confirmadas en cada fecha; incluye turnos vendedores sin ventas y
  excluye ausencias y roles no vendedores. Una fuente incompleta deja el denominador
  indisponible.
- V41 agrega `vendor_close_products.product_id BIGINT` nullable y una restricción de
  positividad. No actualiza filas antiguas, no agrega FK entre módulos ni modifica
  V1–V40. Los SKU desconocidos conservan su comportamiento previo y quedan sin ID
  verificable para estadísticas detalladas.
- Los perfiles se seleccionan explícitamente. No se infiere vigencia ni aprobación
  automática del último perfil; se conservan porcentajes, ponderaciones y reparto
  racional con remanentes del motor existente.
- Día/noche se clasifica por código exacto y período del catálogo público vigente.
  Si el código no puede clasificarse, la consulta queda indisponible. No se agrega
  clasificación histórica ni integración de rendimiento de prioridad 3.

Rutas nuevas: `GET /api/v1/sales/averages`,
`GET /api/v1/sales/historical-day-averages`,
`POST /api/v1/sales/scenarios/compare`,
`GET /api/v1/sales/distribution-profiles`,
`GET /api/v1/sales/targets/{id}/distribution/scheduled?profileId=...`.
Se conserva la consulta `GET /api/v1/sales/statistics/basket` y los cálculos explícitos.

## Validación reproducible

La prueba `SalesRealSourcesHttpIntegrationTest` crea PostgreSQL 16 con Testcontainers,
base `scrum_priority2_http`, no reutilizable. Migra hasta V40, ejecuta el seed una sola
vez sobre la base nueva y arranca todos los componentes productivos con URL de
datasource explícita y HTTP en un puerto aleatorio de loopback. Aplica V41, autentica
un administrador exclusivo de prueba y realiza consultas HTTP. Reinicia la aplicación
sobre esa misma base sin recargar el seed: Flyway ejecuta cero migraciones adicionales
y conserva las ventas nuevas, las 28 jornadas y los 78 snapshots originales con su
huella intacta. El contenedor se elimina al finalizar. No se conecta a la base original
ni a la canónica conservada.

`-Dpriority2.browser=true` ejecuta Angular compilado contra ese backend mediante un
proxy local exclusivo. El navegador bloquea todo tráfico externo antes de navegar;
fuentes y scripts externos conocidos se neutralizan localmente. Solo permite GET y
el POST de consulta de escenarios. No hay escrituras de negocio desde el navegador.

Para repetir el recorrido desde la raíz del repositorio, sin levantar servicios
productivos ni preparar una base existente:

```powershell
cd frontend
node node_modules/@angular/cli/bin/ng.js build
cd ../backend
mvn.cmd -o -Dtest=SalesRealSourcesHttpIntegrationTest "-Dpriority2.browser=true" test
```

Resultados:

- Backend completo: **1.639/1.639**, cero fallos, errores u omisiones. Incluye 13
  regresiones nuevas de adaptadores y una integración HTTP nueva.
- Angular completo: **458/458**, con diez regresiones nuevas de histórico/reparto.
- Aislamiento: **21/21**; PWA: **5/5**.
- Lint, build y `git diff --check`: correctos.
- Tres recorridos anteriores con fixtures: Estadísticas, Cumplimiento y Rendimiento
  aprobados. Rendimiento conserva sus 22 capturas y descargas.
- Recorrido real nuevo: **11 capturas**, PNG y PPTX comprobados; cero solicitudes
  externas enviadas y cero violaciones de aislamiento.

Evidencia local, excluida por `target`: `backend/target/priority2-http-results.json`,
`priority2-full-backend.log`, `priority2-full-backend.exitcode`, `priority2-angular.log`, `priority2-build.log`,
`priority2-lint.log`, `priority2-isolation-pwa.log`, `priority2-browser.log`,
`priority2-real-browser/result.json` y sus capturas/descargas. Los tres recorridos
anteriores están en `priority2-fixture-statistics`, `priority2-fixture-compliance`
y `priority2-fixture-performance`.

El build conserva advertencias de presupuesto y dependencias CommonJS. La primera
ejecución completa mostró el aviso previo de cierre forzado de Surefire tras 30 segundos
en la limpieza de un contexto JPA y PowerShell devolvió código 1 pese a `BUILD SUCCESS`.
Se repitió la suite completa capturando explícitamente `$LASTEXITCODE`: otras
1.639 pruebas aprobadas, `BUILD SUCCESS` y código de Maven **0**, guardado en
`priority2-full-backend.exitcode`. No se modificó lógica ajena para evitar ese aviso.

## Pendientes concretos

1. Para detalle de canastilla de agosto hacen falta las líneas originales con
   identidad verificable, categoría, cantidad e importe. No se pueden recuperar
   fielmente desde los subtotales existentes. No se rellenan históricos con V41.
2. Para reparto operativo de agosto deben existir metas mensuales y perfiles
   aprobados, y resolverse la incompatibilidad de roles de la malla con el responsable
   de esos datos. No se modifica la malla ni la lógica independiente de Shifts.
3. Los turnos de agosto sin copia congelada de Workers no se infieren de ventas ni
   de asignaciones. Solo los intervalos con asistencia confirmada ofrecen promedios
   por turno trabajado.
4. La proyección de C-14 no constituye una meta individual aprobada ni genera
   incentivos. Su integración con SCRUM-106/108 permanece para prioridad 3.

Docker, LAN, instalador, configuración runtime y `docs/references` se conservan.
Los archivos sin seguimiento que ya existían de prioridad 1 tampoco se modifican.

## Archivos de este incremento

La lista siguiente excluye los archivos sin seguimiento que ya existían de prioridad 1
y `docs/references`.

- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/api/SalesDistributionController.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/api/SalesStatisticsController.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/application/BasketStatisticsService.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/application/HistoricalSalesAnalysisService.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/application/SalesDistributionService.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/application/SellerCloseQueryServiceImpl.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/BasketSalesReadPort.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/ConfirmedSalesQuery.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/domain/models/VendorCloseProduct.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/domain/repositories/DistributionProfileRepository.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/domain/repositories/SalesAssignmentReadPort.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/domain/repositories/SalesHistoryReadPort.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/adapters/ConfirmedSalesHistoryAdapter.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/adapters/PublicShiftCoverageResolver.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/adapters/RecordedBasketSalesAdapter.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/adapters/StoredSalesAssignmentAdapter.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/persistence/adapters/DistributionProfileRepositoryAdapter.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/persistence/adapters/VendorShiftCloseRepositoryAdapter.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/persistence/entities/VendorCloseProductEntity.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/SellerCloseQuery.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/sales/WorkedShiftsReadPort.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/shifts/catalog/ScheduleAssignmentQuery.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/shifts/infrastructure/adapters/ScheduleAssignmentQueryAdapter.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/statistics/infrastructure/adapters/ConfirmedSalesQueryAdapter.java`
- `backend/src/main/java/com/edu/unicauca/gasstation/backend/workers/infrastructure/sales/VerifiedWorkedShiftsAdapter.java`
- `backend/src/main/resources/db/migration/V41__retain_product_identity_on_seller_close_lines.sql`
- `backend/src/test/java/com/edu/unicauca/gasstation/backend/sales/api/SalesTargetApiIntegrationTest.java`
- `backend/src/test/java/com/edu/unicauca/gasstation/backend/sales/api/SalesTargetStatisticsControllerTest.java`
- `backend/src/test/java/com/edu/unicauca/gasstation/backend/sales/infrastructure/adapters/RealSalesAdaptersTest.java`
- `backend/src/test/java/com/edu/unicauca/gasstation/backend/statistics/infrastructure/listeners/SalesRealSourcesHttpIntegrationTest.java`
- `backend/src/test/java/com/edu/unicauca/gasstation/backend/workers/infrastructure/sales/VerifiedWorkedShiftsAdapterTest.java`
- `docs/PRIORITY2-functional-results.md`
- `frontend/scripts/compliance.visual.mjs`
- `frontend/scripts/priority2-real.visual.mjs`
- `frontend/src/core/services/historical-sales-http.spec.ts`
- `frontend/src/core/services/sales-distribution.service.ts`
- `frontend/src/core/services/sales-statistics.service.ts`
- `frontend/src/features/annual-goals/components/scheduled-distribution.component.spec.ts`
- `frontend/src/features/annual-goals/components/scheduled-distribution.component.ts`
- `frontend/src/features/annual-goals/pages/annual-goals-page.component.html`
- `frontend/src/features/annual-goals/pages/annual-goals-page.component.spec.ts`
- `frontend/src/features/annual-goals/pages/annual-goals-page.component.ts`
- `frontend/src/features/annual-goals/README.md`
- `frontend/src/features/statistics/components/basket-statistics.component.html`
- `frontend/src/features/statistics/components/basket-statistics.component.ts`
- `frontend/src/features/statistics/components/scenarios.component.html`
- `frontend/src/features/statistics/components/shift-averages.component.html`
- `frontend/src/features/statistics/components/statistics-balance.component.html`
- `frontend/src/features/statistics/components/statistics-balance.component.ts`
- `frontend/src/features/statistics/pages/statistics-page.component.html`
- `frontend/src/features/statistics/pages/statistics-page.component.ts`
- `frontend/src/features/statistics/statistics-balance.ts`
- `frontend/src/features/statistics/statistics-components.spec.ts`
- `frontend/src/features/statistics/statistics-workspace.ts`
- `frontend/src/shared/helpers/sales-statistics.helpers.ts`
- `frontend/src/shared/models/dtos/sales-statistics.dto.ts`
