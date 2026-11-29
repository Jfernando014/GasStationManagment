# SR-17 — Seguimiento de integración

Última continuación: frontend de Rendimiento conectado a cumplimiento aprobado,
escenarios, históricos e incentivos certificados. Los tres frentes de frontend
(Estadísticas, Metas y Rendimiento) quedan implementados para validación integral.
Implementación y pruebas actualizadas; validación en ejecución pendiente por instrucción
expresa. Véase «Frontend de Rendimiento» al final. Los apartados anteriores conservan el
historial de incrementos y sus validaciones.

## Incremento 3: Rendimiento (histórico)

Estado: implementados los dos pendientes de integración del incremento 3.
Las aprobaciones existentes abarcan todos los roles de su vendedor/turno/período;
no existe una aprobación independiente por rol en el modelo actual.

## Implementado

- El cumplimiento general usa exclusivamente revisiones aprobadas de
  `PersistedSellerPerformanceParameters`, el mismo almacén usado por el puerto público
  `IndividualTargetApprovalPort` del incremento 2. No completa denominadores con proyecciones.
- Se eliminó la dependencia del proveedor de parámetros calculados hacia
  `IndividualTargetQuery`: consultar Rendimiento ya no ejecuta una distribución de metas.
- Reportes leen fuentes en una transacción de solo lectura REPEATABLE_READ.
  Se conserva el tratamiento existente del período en curso: ventas hasta la fecha
  de consulta contra la meta del período completo, sin prorrateo.
- Los multiplicadores calculados mantienen la fórmula y mínimo de observaciones existentes.
  No se calculan con clasificaciones incompletas ni componentes negativos.
  Se preservan la prioridad y procedencia de las revisiones aprobadas y la invalidación
  de factores calculados cuando una aprobación cambia la clasificación histórica.
- Una meta aprobada de un vendedor sin cierres, cuando hay otros vendedores con cierres,
  aparece sin ventas ni porcentaje, al final del ranking. Se mantienen ratios exactos
  y desempate por UUID.
- El histórico individual conserva conteos e importes, pero deja sin porcentaje de
  comparación las cohortes con ajustes negativos, aunque su suma sea positiva.
- Se conservan comparaciones por día, festivo, código exacto del turno y rol efectivo.

## Archivos de este incremento

Bajo `backend/src/main/java/com/edu/unicauca/gasstation/backend/statistics/`:

- `application/SellerPerformanceService.java`
- `infrastructure/adapters/ResolvedSellerPerformanceParameters.java`
- `infrastructure/adapters/PublicContractsSellerPerformanceParameterSource.java`
- `domain/calculation/SellerPerformanceCalculator.java`
- `domain/calculation/WorkerPerformanceCalculator.java`

Pruebas actualizadas bajo el mismo paquete en `backend/src/test/java/`:
`ResolvedSellerPerformanceParametersTest`, `PublicContractsSellerPerformanceParameterSourceTest`,
`SellerPerformanceCalculatorTest` y `WorkerPerformanceCalculatorTest`.

## Integración final y contratos para frontend

Ambos endpoints nuevos requieren ADMIN y son consultas. El endpoint general de
Rendimiento conserva su contrato y continúa usando las aprobaciones sin filtro de turno.

### Cumplimiento por turno

`GET /api/v1/statistics/seller-performance/compliance`

Parámetros: `from`, `to` (fechas inclusivas), `measure` (`FUEL_GALLONS` o `BASKET_COP`),
`workerId` opcional, `workedCode` opcional, `outputScale` opcional (0–12, defecto 2).

Devuelve `workerId`, `workedCode`, `effectiveRole`, `approvedRoleScope`, `asOf` y
`compliance`, que conserva cobertura, disponibilidad, motivo y vendedores con ventas,
meta, ratio exacto, porcentaje y procedencia. Usa `IndividualTargetApprovalPort.read`
para el período y código exactos; nunca suma metas generales con metas por turno.
Filtra observaciones por trabajador y código, conservando los marcadores de confirmación
y el motor de cálculo existentes. El período en curso mantiene el denominador aprobado
completo y muestra fechas futuras en la cobertura.

`approvedRoleScope = ALL_ROLES` significa que la aprobación existente incluye los roles
efectivos registrados para ese vendedor y turno. No representa una aprobación por rol.
Si se envía `effectiveRole=TITULAR` o `APOYO`, devuelve `UNAVAILABLE` con motivo
`APPROVAL_ROLE_SCOPE_MISMATCH`, sin porcentaje: el modelo no almacena ese alcance más
estrecho y no se reparte su denominador. El frontend debe omitir ese filtro al mostrar
el cumplimiento de estas aprobaciones. Una futura aprobación específica por rol requeriría
definir y persistir ese alcance; no se añadió una regla ni una migración para simularlo.

Una meta ausente no se sustituye por una proyección. Una fuente desconectada devuelve
`APPROVAL_SOURCE_NOT_CONNECTED`; las respuestas sin consultar cobertura no inventan fechas
ausentes. Cierres pendientes o ausentes impiden certificar porcentajes. Se rechazan como
fallo de fuente aprobaciones duplicadas o con período, código, métrica o unidad distintos.

### Incentivos

`GET /api/v1/statistics/seller-performance/incentives?month=yyyy-MM&vendorDocument=...`

La identidad es el documento usado por el contrato existente de Incentivos; no se infiere
de nombres ni se confunde con el UUID del trabajador.

Devuelve `month`, `vendorDocument`, `asOf`, `unit=COP`, `state`, `reason`, `monthTotal`,
`accumulatedState`, `accumulatedReason`, `accumulatedTotal`, `accumulatedFrom`, `coverage`
y `source`. El frontend debe comprobar cada estado antes de presentar su importe:
`null` significa información no certificada y cero solo es válido con `AVAILABLE`.

Se añadió el contrato público mínimo `incentives.MonthlyIncentiveQuery`: el contrato
público previo `IncentiveRuleQuery` solo consulta reglas, no importes calculados ni
cobertura. Su implementación delega en `IncentiveCalculationService` y reutiliza
`sales.JournalStateQuery` y los registros de sincronización existentes. Rendimiento
no importa clases internas de Incentivos. La lectura de sincronización se agrupa por rango.

La cobertura abarca desde el inicio configurado de acumulación hasta el final del mes,
limitado a la fecha actual de Bogotá. Sus estados son `PROCESSED`, `ABSENT_JOURNAL`,
`OPEN_JOURNAL`, `ABSENT_SYNC`, `PENDING_SYNC` e `INVALID_SYNC`. Solo una jornada cerrada
con sincronización procesada y metadatos completos cuenta como confirmada. No se omiten
huecos del calendario. El cálculo recibe el mismo corte para excluir ventas futuras.

El mes y el acumulado se certifican por separado. Un hueco anterior al mes deja sin
importe el acumulado, sin ocultar un mes completo. Las unidades sin producto o regla
vigente dejan el importe afectado en `null` con `UNRESOLVED_RULES`; los huecos de cobertura
usan `INCOMPLETE_SYNC`. No se convierte el ranking ni el cumplimiento en incentivos.
Los endpoints originales de Incentivos conservan su comportamiento.

### Archivos añadidos y pruebas afectadas

- `statistics/application/ScopedSellerComplianceService.java`
- `statistics/api/SellerPerformanceDetailsController.java`
- `incentives/MonthlyIncentiveQuery.java`
- `incentives/domain/services/MonthlyIncentiveQueryService.java`
- Extensiones puntuales del calculador de cumplimiento, cálculo de incentivos y repositorio
  de sincronización; sin modificar migraciones.
- Pruebas nuevas: `ScopedSellerComplianceServiceTest`, `MonthlyIncentiveQueryServiceTest`
  y `SellerPerformanceDetailsControllerTest`. Cubren alcance, roles, duplicados, unidades,
  aislamiento de códigos, cero confirmado, huecos, reglas y corte de consulta.

## Validación

Se ejecutó una sola vez `mvn -B -ntp "-DskipTests" test-compile`.
Las 1020 fuentes principales compilaron. La fase testCompile falló por una importación
estática ambigua de `DATE` entre los datos de prueba y AssertJ en
`ScopedSellerComplianceServiceTest`. Se corrigió usando importaciones explícitas de
`assertThat` y `assertThatThrownBy`. No se repitió Maven, conforme al límite solicitado;
por tanto, la compilación final de las pruebas queda pendiente de confirmar.
La ejecución de pruebas y la verificación dinámica de Modulith quedan para validación posterior.
No se modificaron frontend, despliegue, seed ni migraciones en este incremento.
Se conservaron los cambios pendientes de incrementos anteriores.

## Frontend de Estadísticas — conexión con contratos actuales

Los cinco bloques siguientes quedaron conectados. No se ejecutaron builds, pruebas,
servicios ni compiladores; la integración no se declara validada en ejecución.
En esta continuación solo se modificaron archivos del frontend de Estadísticas y este documento.

1. **Promedios y escenarios.** Se conservaron las llamadas reales existentes a
   `GET /api/v1/sales/averages` y `POST /api/v1/sales/scenarios/compare`, sus DTO y
   aritmética decimal exacta. Se limpian observaciones y cobertura anteriores al
   reconsultar promedios, y se identifica el motivo `ADJUSTMENT_POLICY_REQUIRED`.
   Los selectores de escenarios ya no atribuyen horarios fijos a todas las jornadas:
   usan la clasificación histórica del backend. Las gráficas históricas de escenarios
   presentan sus promedios devueltos, sin reconstruir una serie temporal que el contrato
   de escenarios no ofrece. Se conserva el modo explícito, identificado como datos del
   cliente; no se promociona a histórico.

2. **Lubricantes y canastilla.** Se amplió el DTO/parser de
   `GET /api/v1/sales/statistics/basket` para consumir `products`: ID exacto como texto,
   categoría, nombres históricos, cantidades e importes. Se añadió la tabla de productos
   con los componentes y estilos existentes, junto a la vista por vendedor. Las gráficas
   usan `charts.series` del servidor, sin recalcular barras agregadas desde vendedores.
   Se conserva la distinción entre disponibilidad de importes y asistencia/promedios.

3. **Gráficas de ventas.** `StatisticsWorkspace` consulta
   `GET /api/v1/sales/statistics/trends?from&to&category&period=DAY&outputScale=2`
   al consultar promedios históricos. El visor consume sus series BAR/LINE por período,
   jornada, código trabajado y día de semana. Se conservan colores personalizados de
   turnos, cancelación al cambiar filtros y estados de carga/error. Los puntos con
   valor `null` se omiten, sin convertirlos a cero; los ceros registrados se conservan.
   Se desactivaron los indicadores locales de promedio/máximo/mínimo del visor para
   series reales, evitando mezclar totales y promedios de distintos alcances.

4. **Competencia.** El visor usa `GET /api/v1/competition/charts?from&to&fuelType`
   y ya no construye una línea histórica con un único sondeo de la comparación actual.
   Se envían instantes de Bogotá para el rango de Promedios, con corte final limitado
   al instante actual; se omite `fuelType` al seleccionar todos. Cambios de rango,
   combustible o recarga cancelan la consulta anterior y limpian series obsoletas.
   Se preservan matriz, registro de estaciones/sondeos, simulación y colores existentes.
   Los precios ausentes quedan sin punto. El rango se muestra en el visor; puede
   modificarse desde Promedios por turno. Los sondeos inactivos pueden aparecer en
   el histórico conforme a la política del backend, sin alterar la matriz actual.

5. **Balance.** Se añadió la lectura de `GET /api/v1/reports/balance/data` para
   las mismas fechas de `downloadOperationalBalance`, que conserva el PPTX existente
   de `GET /api/v1/reports/balance`. La vista muestra jornadas registradas, galones,
   canastilla y fechas faltantes. Sin jornadas, los importes se muestran como ausentes;
   con cobertura parcial se etiquetan como subtotales, sin presentar huecos como cero.
   Se conserva la presentación estadística local existente, identificada por separado
   del balance operativo; no se reemplazó el exportador ni se alteró el backend.

### Archivos frontend modificados

Bajo `frontend/src/`:

- `core/services/sales-statistics.service.ts`, `core/services/competition.service.ts`.
- `shared/models/dtos/basket-statistics.dto.ts`,
  `shared/helpers/statistics-contracts.helpers.ts`.
- `features/statistics/statistics-workspace.ts` y
  `features/statistics/pages/statistics-page.component.{ts,html}`.
- Componentes de `features/statistics/components/`: `scenarios.component.html`,
  `basket-statistics.component.html`, `competition-statistics.component.ts` y
  `statistics-balance.component.{ts,html}`.

### Punto exacto de continuación del frontend

No queda un endpoint de los cinco bloques pendiente de conectar. Queda validar la
integración cuando se autorice: actualizar los mocks de servicios de las pruebas
existentes para incluir `trends`, `charts` y `balance`, y cubrir puntos `null`, ceros
confirmados, cambios rápidos de filtros y cobertura parcial del balance. Las pruebas
no se modificaron ni ejecutaron en esta continuación. Revisar especialmente
`core/services/statistics-http.spec.ts`, `features/statistics/statistics-components.spec.ts`
y los helpers de contratos; después realizar compilación y comprobación visual responsive
solo cuando se autoricen. No se tocaron Metas, Rendimiento, backend, seed ni despliegue.

## Frontend de Metas — contratos reales de SR-17

Continuación en `fix/own-sprints-technical-debt`, base `f02d48b`.
Se consultaron controladores, DTO y servicios reales. No se modificaron backend,
Estadísticas, Rendimiento, despliegue ni estilos globales.

### Implementado

- **Metas anuales y mensuales.** Se reutilizó `TargetRegistrationComponent` para
  combustibles agregados y canastilla en ambos períodos. Conserva el máximo
  obligatorio anual y opcional mensual. Consume `PUT /api/v1/sales/targets/{id}`
  con `expectedRevision`, valores y motivo, y `GET /{id}/revisions` con valores
  anteriores/nuevos, autor, fecha y motivo. Una revisión ausente no se interpreta
  como cero: el registro queda en consulta. Se eliminó el bloqueo irreversible
  incorrecto de la interfaz anterior. Las identidades no cambian al revisar.
  Ante errores de escritura se conserva el mensaje en la página y se reconsulta
  el estado; no se reenvía la mutación ni se conserva la confirmación.
  Durante una mutación se deshabilitan los selectores de período y los otros
  guardados, evitando destruir formularios con una escritura pendiente.

- **Presupuestos mensuales por combustible.** Nuevo formulario para los valores
  reales de `FuelType`: MOTOR, DIESEL, EXTRA y MAX_PRO. Consume
  `/api/v1/sales/fuel-targets/monthly/status`, `POST/PUT /{fuel}` y
  `GET /{fuel}/history`, con año/mes, procedencia y revisión vigente. Distingue
  presupuestos incompletos, agregado ausente, discrepancia y consistencia.
  No suma importes incompletos ni actualiza automáticamente el agregado.
  Canastilla se configura con unidad COP en el formulario mensual de metas.

- **Perfiles y distribución.** Se reutilizaron `DistributionProfileFormComponent`
  y `ScheduledDistributionComponent`. Se mantienen los parámetros explícitos y
  validaciones existentes; se muestran ponderaciones y procedencia persistidas.
  El reparto consume ahora `GET /api/v1/sales/targets/{id}/distribution/view`, con
  perfil, fuente PLANNED o EFFECTIVE, fechas y código exacto opcional. Presenta
  `byDate`, `byShift`, `byWorker`, importes oficiales/de referencia y horas
  ponderadas sin cobertura. Día, mes y semana usan los alcances devueltos por el
  servidor; la semana requiere fechas explícitas dentro del mes. No se infieren
  rotaciones, ponderaciones, reparto anual ni reglas de semanas parciales.

- **Aprobación individual.** Cada vendedor requiere revisar importe y alcance,
  introducir motivo y confirmar explícitamente antes de
  `POST /{id}/distribution/approvals`. Se envían perfil, fuente, período, código,
  trabajador, `approved=true` y revisión exacta devuelta por la proyección.
  Solo PROJECTION completa habilita aprobar; PARTIAL_PROJECTION y UNAVAILABLE
  permanecen en consulta. Las aprobaciones se reconsultan con
  `GET /api/v1/sales/targets/individual`, separadas de las proyecciones.
  Un conflicto o respuesta perdida invalida la propuesta y exige reconsultar
  antes de volver a confirmar. El reparto ya no se aprueba usando el formulario
  genérico de Rendimiento. No se modificaron sus archivos.
  La aprobación existente abarca todos los roles del vendedor/código; no se
  inventa una aprobación por rol. Revisar presupuestos no cambia aprobaciones previas.

- **Cumplimiento.** `GoalComplianceComponent` consume
  `GET /api/v1/sales/targets/compliance` en la pestaña existente. Presenta global
  del servidor y revisión, ventas y metas individuales aprobadas, porcentajes,
  cobertura, motivos y procedencia. Permite categoría, vendedor y código exactos,
  por día, mes o rango semanal. No completa metas con proyecciones ni usa el
  presupuesto mensual como meta de un día/semana. El global puede quedar sin
  dato al filtrar vendedor/turno por falta de equivalencia, según el contrato.
  Nombres y colores usan el directorio y avatar existentes; si falla el directorio,
  se muestran UUID y aviso, sin inventar identidades.

- **Exportaciones y estados.** XLSX de metas configuradas del año, presupuestos
  mensuales por combustible, reparto por vendedor/día/turno, aprobaciones y
  cumplimiento con cobertura. Se reutilizaron `dataWorkbook` y `saveBlob`.
  Decimales, IDs y revisiones se conservan como texto exacto y se envían como
  tokens numéricos JSON, sin conversión binaria. Se normaliza notación científica.
  Nulos permanecen ausentes/vacíos; cero confirmado conserva su valor.
  Consultas obsoletas se cancelan al cambiar filtros o período; se distinguen
  errores de perfiles, directorio y aprobaciones de listas vacías. Se reutilizan
  botones, pestañas, selectores, estados vacíos, avatares, barras y clases responsive,
  conservando la paleta de main.

### Archivos y pruebas

Bajo `frontend/src/`:

- `core/services/sales-targets.service.ts` y nuevo `target-planning.service.ts`.
- DTO/helper de metas: revisión exacta y consulta de historial con validación.
- Página de Metas y componentes existentes de registro y distribución.
- Nuevos `monthly-fuel-budgets.component.ts` y `goal-compliance.component.ts`;
  helper local `goal-errors.ts` y fixtures bajo `features/annual-goals/testing/`.
- Pruebas actualizadas de servicios, helper, página, rutas, cumplimiento, registro
  y distribución. Nuevas pruebas de planificación y presupuestos mensuales.
  Cubren precisión, revisión ausente, conflicto, confirmación explícita,
  cobertura parcial, rangos exactos, cancelación, nulos, cero confirmado,
  errores de fuente y contenido de exportación.

### Validación y pendientes

- **No se ejecutaron pruebas, builds, compiladores, Docker, servicios ni migraciones.**
  Las pruebas están escritas/actualizadas; no se afirma que pasen.
- Revisión estática de contratos y diferencias; `git diff --check` sin errores de
  espacios en los archivos versionados revisados. Rama y HEAD consultados en modo
  lectura; no se hicieron operaciones Git de escritura.
- Pendiente para validación posterior autorizada: ejecutar las pruebas afectadas,
  compilar frontend y verificar en navegador escritorio/móvil contra backend real
  autenticado como ADMIN, incluyendo conflictos concurrentes, fallos de red y XLSX.
  No se validó visualmente esta continuación.
- Límites reales: no hay prorrateo anual automático, aprobación por rol, reglas
  inferidas de semana parcial ni modificación retroactiva de aprobaciones.
  El backend recalcula el reparto al aprobar y controla la revisión del presupuesto;
  no expone una revisión independiente de malla/asistencia en este contrato.
  La interfaz reconsulta las aprobaciones persistidas después del POST.
- `docs/references/` ya estaba sin seguimiento al comenzar y no se modificó.

## Frontend de Rendimiento — último incremento de implementación

Se consultaron `SellerPerformanceDetailsController`, `ScopedSellerComplianceService`,
`SellerPerformance`, `SellerPerformanceCalculator`, `WorkerPerformanceController`,
`WorkerPerformance`, `MonthlyIncentiveQuery`, su servicio y los contratos de parámetros.
No se modificaron backend, Metas, Estadísticas, Docker, instalador, seed ni despliegue.
Se conservaron los cambios de Metas y los archivos sin seguimiento de la continuación anterior.

### Implementado

1. **Cumplimiento aprobado y ranking.** La pestaña inicial consulta
   `GET /api/v1/statistics/seller-performance/compliance` con período inclusivo,
   medida y precisión, vendedor UUID y código exacto opcionales. El rol se omite
   al seleccionar todos; una solicitud explícita de TITULAR/APOYO conserva
   `APPROVAL_ROLE_SCOPE_MISMATCH`, sin porcentajes ni cobertura inventada, y explica
   cómo quitar el filtro. Se conserva `approvedRoleScope=ALL_ROLES` y `asOf`.
   No se consulta distribución ni se completa el denominador con proyecciones.
   La tabla respeta el orden exacto del servidor y sus desempates, muestra meta,
   ventas, ratio, porcentaje, motivo y procedencia; los no calculables no reciben puesto.
   La búsqueda selecciona filas sin cambiar sus puestos ni recalcular ratios.

2. **Contratos y datos incompletos.** Los DTO/parser admiten metas aprobadas de
   vendedores sin cierres: ventas y porcentaje nulos, nombre ausente presentado
   como UUID, sin convertirlos en cero ni exigir escenarios inexistentes.
   Se incorporaron `APPROVAL_SOURCE_NOT_CONNECTED` y el motivo de alcance por rol.
   El cumplimiento sin coincidencias puede tener cobertura PROCESSED de la estación
   aunque no existan observaciones del vendedor/código filtrados. Las coberturas
   ausentes por incompatibilidad de rol o fuente desconectada permanecen vacías.
   Se conservan fechas futuras, cortes y denominadores completos del backend.

3. **Comparaciones, escenarios y multiplicadores.** Se conserva el reporte general
   `GET /api/v1/statistics/seller-performance` para comparación equivalente y
   normalización. Se consulta al abrir esas vistas, independientemente del cumplimiento.
   Los filtros de vendedor, código personalizado, rol, día de semana, jornada histórica
   y tipo de día seleccionan filas del servidor sin alterar su población de referencia.
   Se añadió la tabla explícita de escenarios con importes, observaciones, promedios,
   índices y estados reales. Se mantienen la tabla de ajuste y las procedencias de
   multiplicadores aprobados/calculados; no hay factor implícito.
   Se eliminó el índice ponderado entre escenarios que el frontend calculaba y que
   el contrato no define. Las tarjetas/gráficas solo usan el índice del servidor
   cuando el vendedor tiene un único escenario seleccionado; los demás se muestran
   separados. Se retiró la regla visual local de tres turnos y la afirmación de que
   un día siempre equivale al 100 %. No se decide un rol mayoritario para el vendedor.

4. **Parámetros aprobados.** Se reutiliza el formulario existente y sus endpoints
   `/parameters`, `/targets`, `/multipliers` y `/classifications`. Las metas manuales
   permiten código exacto opcional y muestran todos los roles en el alcance. La tabla
   identifica código, autor, fuente, vigencia y revisión persistida. Toda mutación
   exige confirmación explícita, se bloquea el formulario durante el envío y se
   revoca la confirmación tanto al editar como ante errores. Se conserva el historial.

5. **Históricos.** Se añadieron fechas explícitas para rango e historial, sin inferir
   semanas parciales ni límites desde nombres de turno. La fecha inicial anterior
   queda como selección editable, no como frontera consultada al backend.
   El desglose del período filtra por vendedor, turno exacto y rol y admite códigos
   personalizados. La ficha histórica completa existente se reutiliza, separada y
   etiquetada como independiente del rango/medida superior. Su exportación vuelve
   a leer `GET /api/v1/statistics/workers/{workerId}/performance` como texto exacto:
   período real, conteos, días/roles, promedios, porcentajes nulos y venta máxima con
   su fecha/código. No reconstruye series ni clasificaciones a partir de esa máxima.

6. **Incentivos certificados.** `MonthlyEarnedIncentivesComponent` consume ahora
   `GET /api/v1/statistics/seller-performance/incentives?month&vendorDocument`.
   El documento se obtiene del directorio por UUID exacto o se introduce explícitamente;
   no se deduce de nombres ni se sustituye por el UUID. Mantiene ceros iniciales.
   Mes e importe acumulado comprueban sus estados por separado: un hueco anterior
   puede ocultar el acumulado sin ocultar el mes certificado. Se muestran inicio de
   acumulación, corte, fuente, cobertura y motivos de sincronización/reglas incompletas.
   No se usa la antigua suma mensual de todos los vendedores ni la lista parcial de
   sincronizaciones pendientes para certificar importes. La consulta es independiente
   del reporte general y ofrece su propio mes; no calcula bonos ni podios.

7. **Exportaciones y presentación.** XLSX independientes de cumplimiento aprobado,
   escenarios/normalización, histórico completo e incentivos, con alcance y filtros
   aplicables, estados, procedencias y coberturas. Valores exactos como texto, nulos
   como celdas vacías y ceros confirmados conservados. No se incluye un cumplimiento
   general sin filtrar bajo el encabezado de un escenario filtrado. Se reutilizan
   `dataWorkbook`, `saveBlob`, avatares, barras, pestañas, selectores, tablas, ficha
   histórica y estilos existentes. Las nuevas reglas CSS usan variables de main,
   controles que se acomodan en móvil y tablas con desplazamiento; sin paleta nueva.
   Cambiar el alcance cancela consultas obsoletas; los errores no se sustituyen por
   listas vacías. Se muestran fallos de directorio y se permite introducir documentos.

### Archivos y pruebas directamente afectadas

Bajo `frontend/src/`:

- Nuevo `core/services/performance-details.service.ts` y sus pruebas HTTP.
- Nuevos DTO/helper/fixtures de detalles en `shared/models/dtos/` y `shared/helpers/`.
- Extensiones compatibles de los DTO/parser de rendimiento para ausencia de cierres
  y motivos de aprobación; prueba del reporte general con vendedores sin observaciones.
- Página, filtros, helper/modelo de vista, tablas/gráficas y formulario de parámetros
  de `features/performance/`; componente mensual reutilizado y nuevo
  `approved-compliance.component.ts`.
- Pruebas actualizadas de página, rutas, helper de vista, parámetros e incentivos;
  nuevas pruebas del cumplimiento aprobado. Cubren consultas y filtros exactos,
  fuente desconectada/rol incompatible, ausencia de metas y cierres, ranking del
  servidor, precisión, nulos/ceros, cobertura, cancelación, errores y hojas XLSX.

### Punto de partida para validación integral

- **No se ejecutaron builds, pruebas, compiladores, Docker ni migraciones.**
  Solo revisión estática y `git diff --check`; las pruebas actualizadas no se declaran
  aprobadas. No se hicieron operaciones Git de escritura.
- Queda comenzar la validación integral autorizada: compilar frontend y pruebas,
  ejecutar los casos afectados de Estadísticas/Metas/Rendimiento y revisar los
  contratos y permisos contra backend real con sesión ADMIN.
- Conservar el pendiente de Estadísticas ya documentado: actualizar sus mocks de
  `trends`, `charts` y `balance` durante su validación; no se tocaron esas pruebas aquí.
- Verificar en navegador escritorio/móvil: pestaña inicial, parámetros y códigos
  personalizados, metas aprobadas del período exacto, ausencia de cierres, ceros
  confirmados, cobertura incompleta/futura, roles incompatibles, cambios rápidos de
  filtros y errores 401/403/404/502. Comprobar los XLSX descargados y sus filtros.
- Contrastar incentivos con un mes certificado y acumulado incompleto, reglas no
  resueltas y días abiertos/sin sincronización. Los períodos admitidos dependen de
  la configuración real del backend; no se inventó una fecha inicial de acumulación.
- Límites reales conservados: aprobación ALL_ROLES, sin denominador por rol,
  sin índice combinado de escenarios, sin prorrateo ni incentivos derivados del ranking.
