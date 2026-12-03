# ADR-002: Jornada operativa de 6 pasos e inmutabilidad de jornadas cerradas

- **Estado:** Aceptado
- **Fecha:** 2026-10-28 (actualizado con listeners y guardias finales en 2026-12-02)
- **Módulos afectados:** `sales`, `inventory`, `incentives`, `statistics`, `workers`, `reports`

## Contexto

El proceso diario de la estación de servicio combina el registro de personal en turno, el cuadre de cada vendedor (Planilla 289 y tirilla Dominus), la conciliación de medios electrónicos (Credibanco, QR Redeban y Puntos Colombia), el saldo en caja con fondo de ahorro, la medición física de los 6 tanques subterráneos y el cierre oficial del día.

En el proceso manual anterior sobre hojas de cálculo, una modificación posterior en una fecha ya cerrada alteraba retroactivamente saldos acumulados, inventarios teóricos, horas trabajadas e incentivos sin dejar rastro.

## Decisión

Modelar cada fecha operativa como una **Jornada Diaria (`DailyJournal`)** con máquina de estados estricta y cierre inmutable en 6 pasos secuenciales:

1. **Flujo guiado de 6 pasos:**
   - **Paso 1 (`Personal`):** confirmación de operadores activos y novedades del día.
   - **Paso 2 (`Vendedores`):** cierres por vendedor (efectivo, GA, Credibanco, QR, redenciones, galones, canasta y notas por celda).
   - **Paso 3 (`Electrónicos`):** conciliación contra lotes de Credibanco, archivo CSV de Redeban QR y Puntos Colombia.
   - **Paso 4 (`Caja`):** saldo acumulado contra Dominus, movimientos de caja, gastos administrativos y fondo de ahorro.
   - **Paso 5 (`Inventario`):** medición física con regla en cm convertida a galones vía tabla de aforo y cálculo de variación/autonomía.
   - **Paso 6 (`Cierre`):** validación de completitud de los Pasos 1–5, bloqueo definitivo y descarga de reportes oficiales.
2. **Inmutabilidad post-cierre (`CLOSED`):**
   - Una vez cerrada la jornada en `JournalService`, el registro pasa a estado `CLOSED` en modo **estrictamente solo lectura**. Ningún endpoint de edición o restablecimiento (`reset`) acepta cambios sobre una fecha cerrada.
   - El restablecimiento de pasos está permitido únicamente mientras la jornada permanece en estado `OPEN` y exige confirmación explícita del administrador.
3. **Precisión financiera y volumétrica exacta:**
   - Todos los cálculos monetarios (COP) y volumétricos (galones) en dominio y persistencia usan `BigDecimal` y columnas `NUMERIC` (hasta `NUMERIC(30,12)` en distribuciones y métricas), evitando errores de coma flotante binaria (`double`/`float`).
4. **Propagación desacoplada mediante `JournalClosedEvent`:**
   - Antes de confirmar el cierre, `JournalClosingSalesGuard` valida que existan cierres registrados consistentes.
   - Al cerrarse la jornada, `JournalService` publica `JournalClosedEvent` de forma transaccional, disparando 5 listeners independientes e idempotentes:
     1. `sales.application.SavingsContributionOnJournalClosed` — registra el aporte diario al fondo de ahorro.
     2. `inventory.infrastructure.listeners.JournalClosingInventoryListener` — consolida movimientos y alertas de inventario.
     3. `incentives.infrastructure.listeners.JournalClosedAdditiveSalesListener` — sincroniza unidades de aditivos vendidas para cálculo de incentivos.
     4. `statistics.infrastructure.listeners.JournalClosedShiftSalesListener` — registra los snapshots históricos por turno/vendedor (con recuperación en `ShiftSaleHistoryRecoveryService`).
     5. `workers.infrastructure.listeners.JournalClosedWorkerHoursListener` — acumula las horas trabajadas del personal confirmado.

## Alternativas descartadas

- **Permitir reabrir o editar jornadas cerradas directamente:** descartado por el alto riesgo de corrupción en saldos encadenados de caja, fondo de ahorro, variación de combustible e incentivos ya pagados.
- **Orquestar las 5 actualizaciones de cierre de forma síncrona dentro de `JournalService`:** descartado porque acoplaría `sales` a todos los módulos consumidores y haría frágil la transacción de cierre.

## Consecuencias

### Positivas
- Trazabilidad contable y operativa confiable: una jornada cerrada constituye un snapshot auditable.
- Los módulos analíticos (`statistics`, `incentives`, `reports`, `workers`) se actualizan automáticamente sin doble digitación.
- La interfaz muestra claramente el banner de solo lectura y deshabilita controles de mutación cuando `status == CLOSED`.

### Negativas / compromisos
- Si se descubre un error real después del cierre, debe gestionarse mediante ajuste controlado documentado o restauración de respaldo, no editando la planilla cerrada.
- Requiere que los tests de integración y E2E utilicen fechas abiertas dedicadas o entornos aislados porque las jornadas cerradas no se revierten por API.

## Trazabilidad en el código

- Servicio de cierre y publicación de evento: `backend/src/main/java/.../sales/domain/services/JournalService.java`
- Evento público: `backend/src/main/java/.../sales/JournalClosedEvent.java`
- Listeners: `SavingsContributionOnJournalClosed.java`, `JournalClosingInventoryListener.java`, `JournalClosedAdditiveSalesListener.java`, `JournalClosedShiftSalesListener.java`, `JournalClosedWorkerHoursListener.java`
- Verificación integral: `backend/src/test/java/.../integration/JournalLifecycleIntegrationTest.java` y `frontend/e2e/01-journal-closing.spec.ts`
