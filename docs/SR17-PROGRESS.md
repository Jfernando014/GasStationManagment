# SR-17 — Seguimiento de integración

Última continuación: validación integral y estabilización del 29 de noviembre de 2026.
Estadísticas, Metas y Rendimiento comprobados contra backend real y PostgreSQL aislado.
Resultado consolidado: 2.065 pruebas backend, 651 Angular y 26 PWA/aislamiento aprobadas,
sin fallos pendientes. Véase «Validación integral final» al final para las ejecuciones,
correcciones y evidencias. Docker/PostgreSQL 16 e imágenes comprobados posteriormente:
véase «Cierre de pendientes Docker». El instalador se revisó, sin ejecutarlo.
Los apartados anteriores conservan el historial de incrementos y sus validaciones.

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

## Validación integral final — 2026-11-29

### Resultado y reproducción

Validación local con Java 21, Maven 3.9.11, Node 24.14, Chrome y PostgreSQL 18.3.
Persistencia exclusivamente en clústeres nuevos, con marcador de propiedad, puertos
aleatorios y escucha en loopback bajo `backend/target/`; ninguna base existente usada.
Sin operaciones Git de escritura ni modificaciones de instalador, despliegue o seed.

| Comprobación | Resultado final | Evidencia local |
| --- | --- | --- |
| Backend y fuentes de pruebas | Compilación correcta | `backend/target/sr17-test-compile.log` |
| Empaquetado Spring Boot y recorrido final sobre el bundle definitivo | `BUILD SUCCESS`, HTTP real 1/1; 50 migraciones del JAR idénticas a fuentes, incluidas V49–V51 | `backend/target/sr17-package-browser-final.log` |
| Suite backend completa: unitarias, integración, HTTP, arquitectura y Spring Modulith | 2.065 casos: 2.064 aprobados y 1 fallo de orden de conjunto; corregido y repetido: 1/1 aprobado. Consolidado: **2.065 aprobados, 0 fallos, 0 errores, 0 omitidos**, 246 suites | `backend/target/sr17-backend-final.log`, `sr17-coverage-retest.log`, XML en `surefire-reports/` |
| Suite Angular completa después de las correcciones | **651/651**, 107 archivos, sin errores no controlados | `backend/target/sr17-frontend-final.log` |
| Angular producción | Correcta; inicial 633,65 kB, transferencia estimada 143,75 kB | `backend/target/sr17-frontend-production-final.log` |
| PWA y aislamiento de navegador | **26/26**, incluidos casos con Chrome real | `backend/target/sr17-deployment-final.log` |
| Migraciones nuevas y actualización desde main | **2/2** incluidas en la suite backend | `Sr17MigrationCompatibilityTest`, XML de Surefire |
| Navegador contra HTTP real, escritorio y 390 px | Estadísticas, Metas y Rendimiento; sin HTTP 500 ni errores JavaScript | `backend/target/sr17-real-browser/result.json`, capturas y descargas del mismo directorio |

Comandos desde `backend`: `mvn -B -ntp -DskipTests test-compile` y
`mvn -B -ntp "-Dpriority3.postgres.bin=C:\Program Files\PostgreSQL\18\bin" test`.
Repetición del único caso inestable: `mvn -B -ntp -Dtest=EffectiveDistributionCoverageTest test`.
Desde `frontend`: `node node_modules/@angular/cli/bin/ng.js test --watch=false`,
`node node_modules/@angular/cli/bin/ng.js build --configuration production` y
`node --test scripts/pwa.spec.mjs scripts/visual-isolation.spec.mjs scripts/visual-isolation.browser.spec.mjs`.
El recorrido real es optativo mediante `-Dsr17.browser=true` y
`-Dtest=SellerPerformanceRealHttpIntegrationTest`, con la misma propiedad de binarios
PostgreSQL; necesita previamente el bundle de producción y Chrome.
Sus fixtures se crean únicamente dentro del test. No ejecutarlo contra una aplicación externa.
Última ejecución: los mismos argumentos con el objetivo `package`; 92 respuestas HTTP
(82 × 200, 8 × 201, un 404 y un 409 esperados), ninguna respuesta 500 ni error JavaScript.
Los clústeres con marcador creados por el adaptador quedaron detenidos al terminar.

### Correcciones y archivos modificados

- `frontend/src/core/services/competition.service.ts`: importación faltante de `FuelType`.
  `frontend/src/test-setup.ts`: exportación iterable requerida por `providersFile` de Angular.
- `frontend/src/features/statistics/statistics-components.spec.ts`: mocks reales de
  `trends`, `charts` y `balance`, y cancelación de respuestas obsoletas.
  `frontend/src/core/services/statistics-http.spec.ts`: contratos de tendencias,
  zona horaria Bogotá, balance parcial y diferencia entre nulos y ceros confirmados.
- `frontend/src/features/annual-goals/components/scheduled-distribution.component.ts`
  y su `.spec.ts`: exportación bloqueada mientras se releen las aprobaciones persistidas;
  se evita descargar una hoja de aprobadas vacía inmediatamente después de aprobar.
  `target-registration.component.ts`, `monthly-fuel-budgets.component.ts` y el componente
  de distribución reutilizan `flat-select` para conservar la presentación de main.
  `frontend/src/features/performance/pages/performance-page.component.html`: identificadores
  estables para los filtros accesibles del recorrido real.
- Nuevos `frontend/scripts/sr17-real.visual.mjs` y `sr17-real.flow.mjs`: proxy hacia una
  única aplicación efímera, bloqueo de red externa, navegación real y comprobación del
  contenido de los XLSX descargados. Sin respuestas HTTP simuladas ni cambios de configuración.
- Nuevos `backend/src/test/java/com/edu/unicauca/gasstation/backend/statistics/IsolatedPostgresContainer.java`
  y `Sr17MigrationCompatibilityTest.java`. El adaptador mantiene Testcontainers por defecto;
  solo la propiedad explícita habilita binarios locales y siempre crea un clúster propio.
  Las pruebas de persistencia de competition, inventory, sales, shifts, statistics y workers
  sustituyen únicamente el constructor del contenedor por este adaptador, conservando sus casos.
  Incluye `DisposablePerformancePostgres` y el reinicio persistente de
  `ShiftSaleHistoryHttpIntegrationTest`; la ruta Docker original sigue disponible.
- Fixtures backend actualizadas: `SalesTargetApiIntegrationTest` y
  `SalesTargetRepositoryTest` limpian también revisiones para respetar la FK de V51;
  `ReportControllerTest` usa el serializador ISO/ProblemDetail de Spring;
  `ShiftSaleHistoryRealSourcesIntegrationTest` comprueba resolución exacta de documento
  registrado, documento realmente desconocido y rechazo superior al límite actual de 64;
  `SellerPerformanceRealHttpIntegrationTest` distingue aprobados sin cierres de ventas cero
  y añade el recorrido optativo; `EffectiveDistributionCoverageTest` compara el conjunto
  exacto de horas sin imponer orden a `Set.copyOf`.
- `docs/SR17-PROGRESS.md`: resultados y pendientes. Inventario de archivos rastreados
  modificados en `backend/target/sr17-modified-files.txt`; los cuatro archivos nuevos de
  prueba/recorrido se enumeran arriba. No se modificaron fuentes productivas backend.

Se conservaron los fallos iniciales en los logs: configuración Angular inválida, mocks de
Estadísticas incompletos, fixtures backend antiguas y tres migraciones compiladas obsoletas
de otra numeración. Se retiraron exclusivamente esos archivos generados de `target/classes`
sin equivalente en fuentes (V40/V41/V42 antiguos); ninguna migración fuente fue eliminada.
La última ejecución completa encontró únicamente la aserción de orden, repetida tras su
corrección; no se borraron pruebas ni se alteraron reglas para obtener resultados verdes.

### Criterios de aceptación comprobados

Se consultó `docs/references/Historias Usuario Estacion.xlsx`; extracción de referencia en
`backend/target/sr17-acceptance-reference.json`. Se contrastó con el alcance actual de SR-17:

- **HU-14 / Metas:** alta anual y mensual por categoría, revisiones optimistas e historial,
  conflicto 409, cuatro presupuestos por combustible y advertencia de suma incompatible;
  perfil persistido con ponderaciones explícitas, reparto titular/apoyo 70/30 en el perfil
  de prueba, malla completa, proyección y aprobación individual explícita persistida.
  El criterio antiguo de bloqueo absoluto de edición se interpreta según el alcance actual
  autorizado de revisiones auditadas; no se certifica una inmutabilidad que el contrato no ofrece.
- **HU-15 / Cumplimiento:** ranking y porcentajes del servidor con metas aprobadas del
  período exacto, alimentación por cierres confirmados, día/semana/mes/rango, ausencia de
  meta o de cierres y ceros reales; proyección separada de aprobación.
- **HU-18 / Rendimiento:** comparaciones equivalentes, multiplicadores y procedencia de
  parámetros aprobados, normalización e históricos filtrados por vendedor/período/turno/rol.
  Turnos personalizados y cambios de filtros cubiertos por pruebas; incompatibilidad de rol
  comprobada también en navegador (`APPROVAL_ROLE_SCOPE_MISMATCH`). No se crea denominador por rol.
- **HU-21 / Estadísticas y exportación:** promedios de cierres reales, tendencias del
  servidor y gráficas, escenarios equivalentes, canastilla incompleta, competencia y balance;
  PNG, PPTX y XLSX reales con sus períodos, unidades, revisiones y filtros.
- **Incentivos:** consulta mensual y acumulada con estados certificados/incompletos del
  servidor; ningún incentivo se calcula desde el ranking. Pruebas de ausencia de reglas,
  datos incompletos, errores de fuente y separación de nulos frente a ceros.
- **Integración y presentación:** sin fixtures importadas por componentes/servicios productivos,
  sin HTTP 500 en el recorrido real; errores esperados de recurso ausente y revisión obsoleta
  quedan visibles. Escritorio/móvil sin desbordamiento horizontal, colores y componentes
  existentes conservados; XLSX abiertos y comprobados automáticamente.

### Migraciones, despliegue y pendientes reales

- V1–V48 idénticas a `main` local `235b8e0`; el diff de migraciones contiene solamente
  V49, V50 y V51. Flyway validó instalación vacía, actualización incremental desde V48,
  checksums anteriores, preservación de importes/productos/aprobaciones, revisión inicial,
  presupuesto cero, rechazo de negativo y segunda ejecución sin migraciones pendientes.
- Dockerfiles/configuración existentes revisados sin cambios: Java 21, bundle en
  `dist/frontend-tmp/browser`, configuración runtime/PWA y separación de red compatibles
  con los artefactos locales. Advertencias conservadas: presupuesto inicial de aviso de
  500 kB (por debajo del error de 1 MB), CSS y dependencias CommonJS de exportación.
- **Pendiente manual real:** Docker Desktop no expone su motor (`dockerDesktopLinuxEngine`
  inexistente). No se arrancó para evitar reinicios automáticos de contenedores existentes.
  Por ello falta repetir migraciones con la imagen exacta PostgreSQL 16 y el smoke test de
  imágenes/instalador en un host desechable. Las pruebas locales usaron PostgreSQL 18.3;
  Flyway advierte que es posterior a su versión soportada, aunque todas las migraciones
  y comprobaciones finalizaron correctamente. No se declara validación Docker ni instalación real.
- No quedan fallos automatizados pendientes; no se usaron bases, volúmenes, respaldos,
  credenciales ni seed de producción. Los artefactos locales bajo `target` son evidencia
  generada y no deben incluirse en un commit.

## Cierre de pendientes Docker — 2026-11-29

El bloqueo anterior del motor Docker quedó resuelto. No se repitieron las 2.742
pruebas aprobadas: se ejecutaron únicamente los dos casos de migraciones y los
smoke tests descritos aquí. Sin operaciones Git de escritura, compose productivo,
prune, eliminación de recursos ni acceso a bases existentes.

### Validaciones ejecutadas

- **PostgreSQL 16 / Flyway / adaptador Docker:**
  `mvn -B -ntp -Dtest=Sr17MigrationCompatibilityTest test`, sin
  `priority3.postgres.bin`: **2 aprobadas, 0 fallidas/errores/omitidas**.
  `IsolatedPostgresContainer` delegó en Testcontainers y levantó `postgres:16-alpine`
  (servidor 16.13) con puerto aleatorio. Instalación nueva y actualización desde V48
  pasando V49/V50/V51, conservación de datos/checksums, restricciones e idempotencia
  comprobadas. Evidencia: `backend/target/sr17-postgres16-docker.log`.
- **Imágenes construidas desde los Dockerfiles existentes:**
  `sr17-backend:validation-20261129` y `sr17-frontend:validation-lf-20261129`.
  Backend compilado/empaquetado dentro de Docker; frontend compilado con el Node 20
  de su Dockerfile y servido por Nginx. Logs `sr17-docker-backend-build.log`,
  `sr17-docker-frontend-build.log`, `sr17-docker-frontend-lf-build.log`, bajo `backend/target`.
- **Corrección técnica de arranque:** la primera imagen frontend SR-17 reprodujo
  salida 127. El shebang del script tenía `#!/bin/sh\r` (CRLF): Linux no encontraba
  el intérprete. Se normalizó `frontend/docker-entrypoint.d/40-generate-config.sh`
  a LF y se añadió `.gitattributes` para conservar LF al hacer checkout.
  Ningún cambio funcional, de Dockerfile, instalador o credenciales existentes.
  La imagen corregida arrancó mediante su entrypoint original; `nginx -t` correcto.
- **Aplicación aislada:** backend en `127.0.0.1:18087`, frontend en
  `127.0.0.1:18088`, PostgreSQL sin puerto publicado; escucha HTTP interna Nginx
  habitual en 80, sin publicar 80/81/8080. Perfil prod con ubicación Flyway limitada
  explícitamente a `db/migration` para no ejecutar seed. Validación JPA correcta.
  Admin y credenciales exclusivamente de prueba, creados en la base nueva.
- **HTTP:** login válido 200, contraseña incorrecta 401 y consulta anónima 403;
  tendencias/histórico, cumplimiento aprobado, escenarios e incentivos contestaron
  con estados reales sin datos. Balance vacío devuelve el 404 `REPORT_NO_DATA`
  documentado; un mes futuro de incentivos devuelve 400, no se sustituyó por ceros.
  Alta de meta 201, actualización a cero confirmado/revisión 1, historial y conflicto
  optimista 409 comprobados. **14 solicitudes verificadas** en el primer smoke y
  **11** tras reiniciar únicamente backend y PostgreSQL SR-17: dato y revisión persistieron.
  Evidencias `sr17-image-smoke-result.json`, `sr17-image-persisted-result.json`.
- **Navegador real sobre las imágenes:** Estadísticas, Metas y Rendimiento renderizadas;
  **22 respuestas JSON de API con estado 200**, excluyendo preflight CORS, sin HTTP 500
  ni excepciones JavaScript. Runtime configurado con protocolo `http:` (con dos puntos),
  host loopback y puerto 18087. Se descartó una comprobación preliminar mal configurada
  con `http` que llegaba al fallback HTML de Nginx; el smoke final exige origen backend
  y MIME JSON para evitar ese falso positivo. Capturas y resultado final:
  `backend/target/sr17-image-{estadisticas,metas,rendimiento}.png`,
  `sr17-image-browser-result.json` y `sr17-image-browser.log`.
- **Conectividad y servicios de despliegue:** DNS de la red exclusiva desde frontend
  hacia backend y `/v3/api-docs` correctos; healthcheck equivalente al compose correcto;
  volumen `/app/backups` escribible por el usuario de la imagen, cliente `pg_dump` 16.16
  disponible. Base de prueba en V51, cero migraciones fallidas. No se hicieron backups
  ni restauraciones sobre volúmenes existentes.

### Recursos y protección

Red `sr17-validation-20261129`; volúmenes nuevos `sr17-validation-pg16-20261129`
y `sr17-validation-backups-20261129`. Contenedores con prefijo `sr17-validation-`
y etiqueta `purpose=sr17-validation`; las tres instancias de aplicación/base quedaron
detenidas al terminar, sin borrar imágenes, contenedores, red ni volúmenes.
Testcontainers gestionó exclusivamente su instancia temporal.

No se montaron ni modificaron `repo_postgres_prod_data`, `repo-main_postgres_prod_data`,
`repo_backend_backups` ni `repo-main_backend_backups`. Las imágenes `repo-backend`
(`cf50d8a1fdac`) y `repo-frontend` (`6bf90175cb22`) conservaron sus identificadores;
los contenedores antiguos siguieron en su estado previo.
**Incidencia de procedimiento:** para confirmar los bytes CRLF se lanzó por error
`sr17-validation-entrypoint-check-20261129` desde `repo-frontend`, sin volúmenes y con
un comando de lectura. Esto incumplió la restricción de no reutilizar esa imagen;
no se modificó la imagen ni se utilizó para construir o validar la aplicación SR-17.
El contenedor diagnóstico terminó con salida 0.

### Diagnóstico antiguo y revisión de compatibilidad (sin intervención)

- `gs-old-backend-prod`: logs identifican `jwtService.jwtExpiration` vacío,
  `NumberFormatException` al convertirlo a `long`, salida 1. La configuración existente
  pasa `JWT_EXPIRATION` explícitamente; una cadena vacía no usa el default de Spring.
  `.env.example` contiene `86400000`. No se leyeron ni modificaron credenciales reales.
- `gs-old-frontend-prod`: script presente, pero shebang CRLF; entrada original reporta
  `40-generate-config.sh: not found`, salida 127. Se copió solo para inspección a
  `backend/target/sr17-old-entrypoint-evidence.sh`. No se reemplazó el script ni se
  reinició/recreó el contenedor antiguo.
- **Revisión, no ejecución del instalador:** se contrastaron `docker-compose.prod.yml`,
  Dockerfiles, `.env.example`, generación de `config.json`, puertos, variables, rutas
  del bundle, volumen de respaldos y healthcheck. Compatibles con las imágenes probadas
  siempre que las variables numéricas no estén vacías y los scripts mantengan LF.
  El ejemplo permite protocolo vacío para deducirlo del navegador; si se especifica,
  debe ser `http:`/`https:`. No se ejecutó el instalador ni un compose productivo;
  no se certifica instalación completa ni restauración de respaldos.
- **Pendientes reales:** los dos contenedores antiguos requieren intervención del
  responsable del despliegue para corregir su configuración/artefacto y recrearlos;
  no son fallos de las imágenes SR-17 nuevas. No quedan bloqueos técnicos del smoke
  aislado. Flyway conserva su aviso de soporte: esta versión declara probado hasta
  PostgreSQL 15, aunque las dos pruebas completas pasaron en PostgreSQL 16.13.
