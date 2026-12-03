# C-14 · Metas del año

Ruta protegida: `/resultados/metas`. Usa el layout y CSS existentes, con las pestañas
Cumplimiento/Metas y el acordeón anual cerrado inicialmente. Solo registra combustible
(`FUEL_AGGREGATE/GALLONS`); no registra canastilla ni modifica metas existentes.

## Contrato verificado

Referencia: `docs/SCRUM-40-implementation.md` y los controladores/DTOs productivos de
Sales. Las APIs de metas y distribución están disponibles en esta rama.

`POST /api/v1/sales/targets`: year, month null, category, value, unit y maximumSale.
La consulta inicial y posterior al guardado usa `GET /api/v1/sales/targets?year=...`.
El servicio también prepara GET por ID e identidad. El POST exige la autoridad literal
ADMIN, mientras los GET requieren autenticación. La autorización la decide el servidor.
Las cifras y los Long IDs se leen como texto sin pérdida de precisión; el POST envía
tokens numéricos JSON exactos. Los errores textuales Problem Details conservan el
mismo manejo compartido de errores de las otras pantallas.

Un HTTP 403 conserva su estado y comunica el rechazo, sin afirmar que el administrador
carezca de permisos: Spring Security también puede rechazar rutas aún inexistentes en
main. El mensaje distingue las posibles causas (permisos o API no disponible) e indica
que no se ha confirmado cuál aplica. HTTP 401 pide iniciar sesión, HTTP 404 informa de
la API no disponible y los errores de red conservan el mensaje de conexión. Una consulta
fallida nunca habilita el guardado ni se reemplaza por un resultado vacío exitoso.

## Diferencias necesarias frente al prototipo

- Sin datos de demostración, premios, vendedores ficticios ni constantes del Excel.
- El backend acepta cero, exige cantidades no negativas menores de 10^18 y una
  representación exacta a 12 decimales. No exige maximumSale > value. El formulario
  aplica ese contrato; admite punto/coma decimal sin separadores de miles.
- Margen exacto = maximumSale − value, como `metas.js`; no se fija el +20.7% de demo.
- Las equivalencias usan una meta mensual persistida si existe. Su promedio diario es
  presentación redondeada del presupuesto mensual / días calendario del mes, como el
  prototipo. No es una meta individual operativa ni una división anual entre 12 o 365.
- Sin un presupuesto mensual real, esas equivalencias muestran Sin datos. No se
  escala el presupuesto de 2026 usando la meta anual.
- Se conserva la confirmación previa. No existe botón Desbloquear: no hay PUT/PATCH/
  DELETE. Un registro anterior sin maximumSale se consulta sin inventar ese valor.
- Solo se guarda una categoría, por lo que no hay guardado conjunto ni parcial entre
  combustible y canastilla. La fila Estación puede mostrar ambos presupuestos mensuales
  consultados, sin afirmar un 100% de reparto aún no calculado.
- Año y mes de referencia son seleccionables; la fecha inicial procede del calendario
  local, sin fijar agosto de 2026. El breadcrumb se integra en el encabezado existente.

## Reparto conectado a fuentes productivas

La pestaña Metas consulta `GET /api/v1/sales/distribution-profiles`. El usuario selecciona
un perfil registrado: no existe perfil activo inferido ni porcentajes predeterminados.
`GET /api/v1/sales/targets/{id}/distribution/scheduled?profileId=...` usa la meta
**mensual** y las asignaciones reales mediante `ScheduleAssignmentQuery`, sin editar la
malla. Se conserva el motor racional y reparto de remanentes de SCRUM-40.

La tabla muestra reparto oficial mensual por trabajador para combustible y canastilla,
fuente de parámetros y horas sin cobertura. Se identifica como proyección: no registra
metas individuales ni acredita asistencia. No se divide la meta anual entre meses ni
el reparto individual entre días. Los errores de lectura, configuración ausente y malla
incompatible se muestran por separado. Cambiar el período cancela resultados anteriores.

El seed operativo de agosto de 2026 no contiene metas ni perfiles. Además, algunas
asignaciones de Mónica (APOYO) usan códigos TITULAR: el validador conserva su rechazo.
La prueba HTTP configura un perfil de la fixture de regresión y metas únicamente en
PostgreSQL desechable; demuestra el reparto con una malla de prueba válida de otro año,
sin corregir ni reescribir las asignaciones históricas de agosto.

Cumplimiento, metas individuales e incentivos se mantienen fuera de este incremento.
Las nuevas consultas históricas de Estadísticas no convierten esta proyección en metas
individuales aprobadas. El promedio mensual mostrado no se reutiliza como cumplimiento
diario o semanal.
