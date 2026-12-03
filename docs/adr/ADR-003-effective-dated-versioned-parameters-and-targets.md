# ADR-003: Parámetros, precios, reglas y metas versionados por vigencia

- **Estado:** Aceptado
- **Fecha:** 2026-11-18 (actualizado con migraciones `V50`–`V52` en 2026-12-02)
- **Módulos afectados:** `inventory`, `shifts`, `incentives`, `sales`, `statistics`

## Contexto

En una estación de servicio cambian periódicamente el precio del galón de combustible, el porcentaje de comisión de tarjetas, los recargos legales de horas extra, el valor pagado por unidad de aditivo en incentivos, las metas mensuales/anuales y los perfiles de ponderación por hora y día de semana.

Si estos valores se sobrescribieran en una única fila mutable sin fecha de vigencia o revisión, consultar un mes pasado (por ejemplo, agosto de 2026) recalcularía ventas, ganancias, cumplimiento o incentivos históricos con tarifas nuevas, invalidando auditorías y liquidaciones pasadas.

## Decisión

Implementar **versionamiento append-only con vigencia efectiva explícita** para todos los parámetros de negocio que inciden en cálculos históricos:

1. **Precios de combustible (`inventory`):** tabla con fecha de vigencia efectiva; las consultas resuelven el precio vigente para la fecha de la jornada consultada.
2. **Parámetros laborales y comisión de tarjeta (`shifts`, `sales`):** cada cambio registra fecha de inicio de vigencia; el historial previo permanece intacto.
3. **Reglas de incentivos por aditivo (`incentives`):**
   - Cada regla define valor por unidad y fecha de vigencia `effectiveFrom`.
   - Solo se admiten nuevas reglas con fecha **posterior a la última jornada cerrada**, impidiendo alterar liquidaciones históricas.
4. **Metas de venta, presupuestos por combustible y revisiones auditadas (`sales`, `V51`):**
   - `sales_targets` incorpora control de concurrencia optimista (`revision`) y auditoría obligatoria en `sales_target_revision` (`old_value`, `new_value`, `actor`, `reason`, `changed_at`).
   - Las metas anuales aprobadas quedan bloqueadas tras su registro según `HU-14`.
   - `sales_monthly_fuel_target` almacena presupuestos explícitos por año, mes, combustible y revisión (`MOTOR`, `DIESEL`, `EXTRA`, `MAX_PRO`), reemplazando cualquier adaptador temporal/stub.
5. **Perfiles de distribución con vigencia mensual (`sales`, `V52`):**
   - `sales_distribution_profiles.effective_from_month` (siempre día 1 del mes, índice único parcial) selecciona la versión efectiva mediante `máximo mes publicado <= mes consultado`, prohibiendo publicaciones retrospectivas o duplicadas y preservando el perfil legado sin fecharlo artificialmente.
6. **Parámetros de rendimiento y clasificación (`statistics`, `V50`):**
   - `statistics_individual_target`, `statistics_shift_multiplier` y `statistics_shift_classification` registran rango `date_from..date_to`, unidad, procedencia (`source`), actor y marca temporal.
   - Si no existe un parámetro aprobado ni datos suficientes, el sistema expone **ausencia explícita** en lugar de inventar valores por defecto o rellenar con ceros.

## Alternativas descartadas

- **Configuración global mutable (una sola fila por parámetro):** descartada porque corrompe cualquier consulta o exportación retroactiva.
- **Sembrar metas o factores ficticios en migraciones:** descartado porque mezclaría suposiciones técnicas con aprobaciones comerciales reales del cliente.

## Consecuencias

### Positivas
- Reproducibilidad histórica: los reportes de meses cerrados mantienen exactamente las cifras con las que fueron auditados.
- Trazabilidad completa de quién cambió un parámetro, cuándo y con qué justificación.
- Cero sobrescrituras silenciosas gracias al control de `expectedRevision`.

### Negativas / compromisos
- Las consultas requieren predicados por fecha/mes efectivo en lugar de búsquedas simples por clave única.
- En instalaciones nuevas vacías, el administrador debe registrar metas mensuales y parámetros aprobados desde la interfaz antes de obtener porcentajes de cumplimiento.

## Trazabilidad en el código

- Migraciones: `V50__version_seller_performance_parameters.sql`, `V51__version_targets_and_record_monthly_fuel_budgets.sql`, `V52__monthly_distribution_profile_validity.sql`
- Servicios clave: `SalesTargetService.java`, `MonthlyFuelTargetService.java`, `SalesDistributionService.java`, `IncentiveRuleService.java`, `PersistedSellerPerformanceParameters.java`
- Guía matemática y de reglas: `docs/SR17-FUNCTIONAL-GUIDE.md`
