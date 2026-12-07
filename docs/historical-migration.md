# Migración histórica de ventas (HE-04 / C-18)

**Autor:** javiersolanop777  
**Ámbito:** Backend y frontend GasStationManagment, módulo Sales.

## 1. Objetivo

Cargar por pantalla los cierres históricos de jornada, vendedor y turno que no están en el sistema, junto con
los medios de pago del día y los puntos Colombia, sin tocar los datos ya existentes y sin depender de SQL manual.

La ruta de la pantalla es `Configuración › Migración histórica` y solo está disponible para el rol `ADMIN`.

## 2. Semántica todo o nada

1. El archivo se valida completo antes de escribir cualquier fila.
2. Si una sola fila es inválida, se rechaza el lote entero (`422`) y se devuelven todas las filas con problema,
   su número de línea y el campo afectado.
3. Si el archivo es válido, se insertan las filas nuevas y se omiten las que ya existían. Nunca se actualiza ni
   se borra una fila previa.
4. El seed `R__seed_august_2026_operational_data.sql` sigue siendo la fuente inmutable de agosto de 2026. La
   importación solo agrega datos.

## 3. Plantilla

Descarga: `GET /api/v1/sales/migration/historical/template` (ADMIN). El archivo generado es
`plantilla-migracion-historica.xlsx` y contiene tres hojas:

- `Datos`: encabezado y columnas de origen listas para diligenciar.
- `Ejemplo`: dos filas de referencia que no se importan automáticamente.
- `Instrucciones`: reglas de diligenciamiento y tabla de columnas.

Ejemplo versionado de los datos: `docs/examples/historical-migration-template.csv`.

Una fila del archivo representa una combinación **jornada + vendedor + turno**. La plantilla solo pide las 21
columnas de origen:

| Columna | Obligatoria | Regla |
| --- | --- | --- |
| `fecha` | Sí | `yyyy-MM-dd`, `d/M/yyyy` o `d-M-yyyy`; debe ser una fecha real |
| `consecutivo` | Sí | Entero mayor que cero; todas las filas de una misma fecha deben usar el mismo consecutivo |
| `documento_vendedor` | Sí | Debe existir en `worker.document` con rol `TITULAR` o `APOYO` |
| `nombre_vendedor` | Sí | Texto |
| `turno` | Sí | Texto del turno trabajado (también se guarda como `worked_code`) |
| `bomba` | No | Entero mayor que cero |
| `efectivo` | Sí | Monto `>= 0`, máximo 2 decimales |
| `ga` | Sí | Monto `>= 0`, máximo 2 decimales |
| `credibanco` | Sí | Monto `>= 0`, máximo 2 decimales |
| `qr` | Sí | Monto `>= 0`, máximo 2 decimales |
| `redenciones` | Sí | Monto `>= 0`, máximo 2 decimales |
| `galones_motor` | Sí | Galones `>= 0`, máximo 3 decimales |
| `galones_diesel` | Sí | Galones `>= 0`, máximo 3 decimales |
| `galones_extra` | Sí | Galones `>= 0`, máximo 3 decimales |
| `galones_maxpro` | Sí | Galones `>= 0`, máximo 3 decimales |
| `canastilla_dominus` | Sí | Monto `>= 0`, máximo 2 decimales |
| `dominus_tirilla` | Sí | Monto `>= 0`, máximo 2 decimales |
| `mastercard` | No | Monto `>= 0`, máximo 2 decimales |
| `visa` | No | Monto `>= 0`, máximo 2 decimales |
| `amex` | No | Monto `>= 0`, máximo 2 decimales |
| `puntos_colombia` | No | Monto `>= 0`, máximo 2 decimales; un solo valor por fecha |

`total_entregado`, `descuadre_real` y `estado_resultado` ya no se solicitan: el backend los calcula con
efectivo + GA + Credibanco + QR + redenciones y con la tirilla Dominus. Por compatibilidad, el parser todavía
acepta esas columnas si un archivo antiguo las trae.

Formatos aceptados: XLSX (primera hoja) y CSV (coma, punto y coma o tabulador; se detecta solo). En montos se
acepta coma o punto decimal y separadores de miles.

## 4. Reglas de unicidad

- `(fecha, consecutivo)`: todas las filas de una fecha comparten el mismo consecutivo y ese consecutivo no
  puede pertenecer a otra fecha del archivo ni a otra fecha ya registrada.
- `(fecha, documento, turno)`: no puede repetirse en el archivo ni en `vendor_shift_closes`.
- `(fecha, documento)` con montos de tarjeta: solo una fila del mismo vendedor y fecha puede traer montos de
  tarjeta distintos de cero. Si hay dos, se rechaza la segunda fila; no se consolidan montos.
- `(fecha)` de `puntos_colombia`: todas las filas de una fecha deben traer el mismo valor o dejarlo vacío.

## 5. API

### `POST /api/v1/sales/migration/historical`

- `multipart/form-data`, campo `file` (`.csv` o `.xlsx`).
- Requiere autoridad `ADMIN`.
- `200`: `status = IMPORTED`.
- `422`: `status = REJECTED`; no se escribió ninguna fila operativa.
- `400`: archivo ausente, extensión no soportada o archivo ilegible.
- `403`: usuario sin autoridad `ADMIN`.

Respuesta:

```json
{
  "status": "REJECTED",
  "totalRows": 2,
  "importedRows": 0,
  "skippedRows": 0,
  "rejectedRows": 1,
  "errors": [
    { "lineNumber": 3, "field": "documento_vendedor", "message": "No existe un vendedor con el documento 0000000000" }
  ]
}
```

### `GET /api/v1/sales/migration/historical/template`

Descarga `plantilla-migracion-historica.xlsx` con las 21 columnas de origen, instrucciones y dos filas de
ejemplo en una hoja separada.

## 6. Persistencia por fila importada

Para cada fecha del archivo se garantiza:

| Tabla | Efecto |
| --- | --- |
| `journals` | Inserta la jornada con estado `CLOSED` si no existe |
| `journal_steps` | Completa los 6 pasos estándar si faltan |
| `vendor_shift_closes` | Inserta el cierre por vendedor y turno |
| `statistics_journal_sales` | Inserta el snapshot de la fecha con `sale_count` |
| `statistics_shift_sale` | Inserta el snapshot por vendedor y turno |
| `credibanco_vendor_day` | Inserta los montos de tarjeta del vendedor y fecha |
| `points_colombia_day` | Inserta los puntos Colombia de la fecha |

Todas las escrituras usan `ON CONFLICT DO NOTHING`. El resultado distingue `importedRows` (nuevas) de
`skippedRows` (ya existían).

## 7. Auditoría

La migración `V53__create_historical_migration_audit.sql` crea:

- `historical_migration_batch`: archivo, estado, conteos y fecha de importación.
- `historical_migration_error`: errores por lote con línea, campo y mensaje.

Un lote `REJECTED` también se audita, pero sin escribir filas operativas.

## 8. Advertencia de producción

La migración repetible de agosto (`R__seed_august_2026_operational_data.sql`) borra y reinserta el rango
`2026-08-01..2026-08-28` cada vez que cambia su checksum. Antes de desplegar una versión que modifique ese
archivo, haga backup y valide que no haya cierres reales en ese rango. La importación histórica por pantalla no
modifica ese comportamiento.

## 9. Verificación

```bash
cd backend && ./mvnw -B -ntp test
cd frontend && npm run lint && npx ng test --watch=false && npm run build -- --configuration=production
```

Pruebas añadidas:

- `HistoricalMigrationParserTest`: CSV, XLSX, formatos, duplicados y encabezados.
- `HistoricalMigrationServiceTest`: validación completa, rechazo y omisión de filas existentes.
- `HistoricalMigrationPersistenceIntegrationTest`: PostgreSQL real, doble ejecución y no sobrescritura.
- `HistoricalMigrationControllerTest`: `200`, `422`, `400`, `403` y descarga de plantilla.
- `historical-migration-page.component.spec.ts`: carga, reporte y descarga de plantilla.
