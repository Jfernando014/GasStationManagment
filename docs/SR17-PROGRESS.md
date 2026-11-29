# SR-17 — Incremento 3: Rendimiento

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
