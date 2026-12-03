# SR-17 — Cierre técnico previo al PR

## Últimas correcciones y entrega para PR · 01/12/2026, 23:24 COT

Esta sección sustituye la identidad del bundle de las evidencias anteriores. No se cambiaron fórmulas, vigencias, contratos públicos, módulos de compañeros, migraciones ni datos comerciales.

- **Metas/Cumplimiento:** procedencia y nombres internos se presentan con etiquetas comerciales en consulta, selector, borrador copiado, historiales y exportación de presupuestos. La copia conserva los valores originales de nombre/procedencia al publicar si el usuario no los edita; no se sobrescribe la auditoría para ocultar textos. Fechas de revisiones en español. El bloqueo anual requiere ahora una meta existente: Angular devuelve `null` para navegación opcional y el anterior `existing()?.month === null` también se cumplía sin meta. Consulta semanal conservada.
- **Estadísticas:** el indicador de canastilla usa la misma respuesta que Lubricantes y otros cuando esa pestaña está activa; en las demás consultas conserva el histórico y muestra explícitamente su período. Los documentos provisionales se muestran como no registrados. Singular/plural y categorías legibles. Gráficas con enumeraciones traducidas, colores diferenciados y cinco marcas verticales numéricas; datos y series intactos. PowerPoint sin terminología interna, fechas/meses españoles y conteos reales. La exportación histórica conserva la intersección seleccionada aunque no haya observaciones de combustible; ya no amplía silenciosamente a todo el mes. Descarga real comprobada para 10–20 de agosto. Productos registrados visibles mediante fixture aislado, sin introducirlos en la base conservada.
- **Rendimiento:** si todas las incidencias son vendedores con meta pero sin cierre, el aviso identifica cierres faltantes, no metas faltantes. La consulta diaria explica la ausencia de una referencia histórica equivalente sin ocultar sus cierres. Fechas de incentivos y cobertura singular legibles. Tres pestañas, factores, procedencia, restricciones y denominadores conservados.

### Diagnósticos acotados

| Hallazgo | Resultado y responsable |
| --- | --- |
| Agosto, jornada Noche / todos los turnos, roles y tipos de día | 19 escenarios nocturnos de 46 sin restricciones. Los nocturnos registrados usan `NOCHE`. Noche + turno `DIA` no tiene intersección; navegador confirma vacío y recuperación al quitar filtros. No es defecto de cálculo. |
| Frente a la estación, consultas diarias | 01/08: dos cierres, sin referencia histórica equivalente anterior; se explica en pantalla. 20/08 y 28/08: tres cierres y tres comparaciones disponibles cada día. No se demostró regresión del cálculo. |
| Ajuste por turno | Se conserva estimación con histórico consultado/cobertura parcial y su procedencia. Las pruebas existentes y navegador mantienen distinción configurado/estimado/no disponible; no se sustituye un factor ausente por 1. |
| Simulador | `MarketPriceService.simulate` recibe combustible, precio, costo opcional y fecha de corte; calcula diferencias y margen por galón, **no recibe volumen diario ni proyecta demanda**. Existen ventas históricas, pero no una fuente/regla de volumen proyectado conectada al simulador. Se aclara esa limitación; no se inventa multiplicación ni proyección. Prueba aislada existente aprobada con precios y costo controlados. |
| Incentivos lateral | Reglas, pendientes y cálculo mensual responden HTTP 200; cero aditivos/reglas listados, cero vendedores calculados y cero marcadores pendientes. La pantalla no falla técnicamente. Su estado vacío no prueba que no hubiera ventas: falta sincronización histórica. Responsable: módulo Incentivos y validación de sus fuentes, no Metas/Estadísticas. No se modificó su interfaz ni su lógica. |
| Incentivos integrados | Contrato de lectura responde `INCOMPLETE_SYNC`, importe mensual no disponible, 28 jornadas de agosto sin marcador de sincronización. La cobertura acumulada incluye además fechas sin jornada; no se atribuyen todas a agosto. Sin importes ficticios, reprocesamientos ni sincronizaciones forzadas. |

### Validación y versión activa

- **78 pruebas Angular dirigidas aprobadas en nueve archivos**; después del último ajuste de meses, **siete comprobaciones de esos mismos archivos aprobadas** en tres archivos. Primera ejecución: un fallo del nuevo test por buscar el proveedor en el layout en vez de la página; corregido solo el acceso de la prueba. Cero fallos pendientes. No sumar los siete rechecks como casos únicos adicionales.
- **Seis pruebas backend `CompetitionMarketServiceTest` aprobadas**, sin omitidas. Sin cambios productivos backend en este incremento; no se recompiló/reinició la API ni se reconstruyó Docker.
- Reutilizados **2.058 backend y 654 Angular completos**, Flyway V52, Modulith, integración y E2E anteriores; no se repitieron suites generales. Producción frontend compilada correctamente; advertencias CommonJS existentes, sin errores.
- Navegador reutilizado 1366/390 px: perfiles, formularios, reparto, cumplimiento, escenarios regulares/festivos/sin observaciones, factores y exportación de cierres aprobados. Comprobaciones adicionales: indicador/tablas, etiquetas/eje de gráficas, PowerPoint real descomprimido, filtros nocturnos/incompatibles, comparación diaria y menú Incentivos. Dos timeouts iniciales de selectores del script (texto de label/rol de estado vacío), corregidos solo en el artefacto local; comprobaciones afectadas repetidas y aprobadas.
- HTTP/SQL de solo lectura: **78 cierres; 24.905,884/26.920 gal, 92,52 %; $7.180.900/$8.400.000 COP, 85,49 %; perfil original de 24 pesos y siete referencias, cuatro presupuestos y 124 asignaciones conservados**. Sin altas ficticias ni escrituras de configuración. Bases habituales, copia de desarrollo, respaldos y contenedores previos intactos.
- Activos **18098/18097**, Flyway **52**. Bundle **`main-LUMZOOSG.js`**, SHA-256 **`7183fbe4e172267d0e86772ec657f8f7b0427d00eeb417a0e114ce61c0ca6983`**. Hash obtenido sobre HTTP y bytes comparados con la compilación local.
- Evidencias excluidas de Git: `backend/target/sr17-final-pr-{angular-final,date-tests,backend,build,http,browser-reused,browser-performance,browser-statistics}.log`, JSON homónimos y PowerPoint descargado. Tres scripts propios anteriores solo pierden blancos finales; `node --check` aprobado. `git diff --check origin/main` y working tree limpios; sin conflictos ni staging.

### Alcance, privacidad y decisión de publicación

Consulta remota de solo lectura (`git ls-remote`): main sigue en **`339a5738d94fb0c14098dad17330fd24f60e13b5`**, ya ancestro de HEAD; **sin integración pendiente**. El diff acumulado conserva las ampliaciones justificadas de Incentivos/Reportes y los contratos de lectura de Personal documentados abajo. Este incremento no los modifica; tampoco cambia pruebas compartidas, instalador ni Docker.

Los tres commits no publicados siguen siendo `567cb79`, `1726c81`, `1eea84e`. Se reutiliza la comparación de procedencia ya acreditada: identidades, ventas, metas mensuales y parámetros estaban publicados; no son una exposición personal adicional. **No existe evidencia de autorización para publicar los dos importes anuales adicionales del Excel.** Se retiraron únicamente sus literales de la guía actual, manteniendo referencias y evidencia local original. Las rutas actuales ya son relativas/portables. **Los importes y la ruta local siguen en `1726c81`; el usuario local de DB sigue en `567cb79`**: limpiar el working tree no elimina contenido de commits anteriores.

**No lista todavía para publicar sin revisión puntual de privacidad:** el mínimo siguiente paso es obtener decisión explícita del propietario sobre esos importes y metadatos históricos; si no autoriza su exposición, acordar una entrega saneada que no los publique. No se reescribió historial ni se creó una rama. No se propone anonimizar información ya publicada. Originales Excel, respaldos, credenciales, `NUL`, `docs/references` y artefactos locales no se añadieron a Git. Continúan documentadas, sin inventarlas, ratificación mensual de perfiles, máximas anuales, semanas parciales y fuentes históricas de productos/incentivos/precios. Son limitaciones conocidas, no regresiones nuevas.

### Archivos de este último ajuste

Rutas relativas a `frontend/src/features/`, salvo indicación:
- Nuevos `customer-display.ts`, `customer-display.spec.ts`, `statistics/statistics-balance.spec.ts`.
- `annual-goals/components/`: `target-registration.component.ts` y su spec; `distribution-profile-form.component.ts`; `monthly-fuel-budgets.component.ts`; `scheduled-distribution.component.ts/html`; `goal-compliance.component.ts`. Además `annual-goals/goal-errors.ts`.
- `statistics/components/`: `basket-statistics.component.ts/html`, `competition-statistics.component.html`, `scenarios.component.html`, `statistics-balance.component.ts`, `statistics-chart.component.ts/html`; `statistics/pages/statistics-page.component.ts/html`; `statistics/statistics-balance.ts`, `statistics/statistics-components.spec.ts`, `statistics/sr17-functional.spec.ts`.
- `performance/components/`: `approved-compliance.component.ts/html/spec.ts`, `monthly-earned-incentives.component.ts/html`, `performance-coverage.component.ts`; `performance/pages/performance-page.component.ts` y su spec.
- `frontend/scripts/{mvp-real.flow,mvp-real.visual,priority4a-real.visual}.mjs`: solo blancos finales. `docs/SR17-FUNCTIONAL-GUIDE.md`: omisión puntual de dos importes no autorizados. Esta nota y `docs/SR17-PROGRESS.md`. Se conservan los cambios previos del cierre V52; no se atribuyen a este ajuste.

Fecha local: 01/12/2026; artefactos fechados 02/12 en UTC. Inicio en HEAD `1eea84e`, integración de `339a573` ya confirmada por el usuario antes de esta ejecución. No se realizaron operaciones Git de escritura ni nuevas fusiones.

## Verificación final para entrega

- **Backend completo: 2.058 aprobadas; 0 fallos, errores u omitidas.** `backend/target/sr17-delivery-backend-full.log`, 7 min 39 s.
- **Angular completo: 654 aprobadas en 108 archivos; 0 fallos y 0 excepciones no controladas.** `backend/target/sr17-delivery-angular-full.log`. No se necesitaron correcciones productivas adicionales.
- Se reutilizan las evidencias vigentes de V52, entidades, Modulith, integración y tres E2E; los tests backend de arquitectura/integración también pasan dentro de la ejecución completa actual. No se repitió Playwright E2E ni se recompilaron interfaces de producción.
- **Desarrollo habitual recuperado en una copia persistente nueva**, no reparando la base antigua: `sr17-dev-v52-pg`, volumen `sr17-dev-v52-data`, PostgreSQL en `127.0.0.1:5434`, base `gasstation_dev_v52`, API `127.0.0.1:8080`, Angular `localhost:4200`. Las instancias y volúmenes anteriores permanecen intactos.
- Login real y Cumplimiento de agosto comprobados en navegador de desarrollo. API y frontend de validación **18097/18098** siguen funcionando, con 78 cierres y todas las configuraciones recuperadas. Evidencia: `backend/target/sr17-delivery-smoke.json`.
- El contraste con main **descarta nueva exposición de los identificadores/nombres señalados**. La información comercial bruta reutiliza el seed; los totales históricos se documentan como derivados. Son nuevos respecto de los literales publicados localizados los **dos presupuestos anuales** y metadatos del equipo. El detalle acotado está en Privacidad, no se propone anonimización masiva ni reescritura del historial.

## Resultado funcional

- V52 es la siguiente versión disponible: main llega a V48 y la rama integrada tenía V49–V51. No se modificó ninguna migración histórica.
- `effective_from_month` es nullable, solo admite primer día de mes y tiene índice único para fechas explícitas. API recibe `effectiveFromMonth: "YYYY-MM"`; respuesta añade fecha `YYYY-MM-01`. Los campos y rutas anteriores permanecen.
- Las revisiones son nuevas filas, nunca actualizaciones de perfiles anteriores. Se publican únicamente desde un mes futuro de Bogotá y posterior a la última publicación; bloqueo transaccional de tabla evita carreras entre publicaciones. Mes actual, pasado, duplicado o inserción entre publicaciones se rechazan.
- Selección: última vigencia mensual no posterior al mes consultado. Antes de ella, un único legado es la configuración anterior conservada; **su fecha sigue nula**, independientemente de cuándo se creó. Sin legado ni versión aplicable se informa ausencia. Varios legados sin asociación explícita bloquean la resolución/publicación: requieren decisión del responsable, no un backfill inferido.
- Cumplimiento resuelve cada mes por separado. Cálculos y proyecciones rechazan un perfil incompatible con el mes de la meta. No se modifican las asociaciones de aprobaciones almacenadas ni snapshots de ventas.
- Formulario de revisión con mes explícito y copia del perfil seleccionado; selección automática de versión correspondiente a la meta mensual. No se reconstruyeron interfaces.
- **Decisión técnica pendiente de ratificación comercial:** granularidad mensual, corte en primer día y prohibición de sustituir publicaciones futuras ya registradas. No se presenta como regla extraída del Excel.

## Validación real

En el cierre anterior cada suite general se ejecutó una vez y después solo se repitieron archivos afectados. Por solicitud expresa de verificación final, ambas suites completas se ejecutaron nuevamente sobre todas las correcciones: ahora están aprobadas. Se conservan los logs iniciales y el registro de sus causas, sin presentar esas ejecuciones anteriores como verdes.

| Verificación | Resultado y evidencia local ignorada |
| --- | --- |
| Backend completo definitivo | **2.058 aprobados**, 0 fallos/errores/omitidos. `sr17-delivery-backend-full.log`. La ejecución previa tenía 5 fallos y 2 errores, conservados en `sr17-prepr-backend-full.log`. |
| Repetición backend afectada | **37 aprobados, 0 fallos/errores/omitidos**: los siete fallos anteriores quedan cubiertos, además de V52, HU-14 y arquitectura. `sr17-prepr-backend-retest.log`. |
| Angular completo definitivo | **654 aprobados / 108 archivos**, sin fallos ni excepciones. `sr17-delivery-angular-full.log`. La ejecución anterior de `sr17-prepr-angular-full.log` tenía 6 fallos y 3 excepciones, ya corregidos. |
| Repetición Angular afectada | **15 aprobados / 3 archivos**, sin excepciones; otros **7 aprobados** al ajustar la copia del perfil seleccionado. Antes hubo 12 pruebas dirigidas de formularios/serialización. Logs `sr17-prepr-angular-retest.log`, `sr17-prepr-final-form-test.log`. |
| Migración y entidades | Base vacía → V52; V51 → V52 conserva identidad, fecha de creación y precisión; V48 → V52 conserva checksums y snapshots. Flyway validate y JPA `validate` aprobados. `ProfileMigrationTest`, `MonthlyProfilePublicationTest`, `Sr17MigrationCompatibilityTest` y API arrancada sobre copia restaurada. |
| Arquitectura | `ApplicationModules.of(...).verify()` y tres pruebas `SalesPublicApiBoundaryTest` aprobados. No hay infracciones Modulith detectadas. |
| Integración de main | `JournalLifecycleIntegrationTest` (1) y `SecurityAndAppearanceIntegrationTest` (3) aprobados en la suite general: JWT, seis pasos, listeners reales, bloqueo y exportaciones. |
| Playwright de main | Tres specs originales ejecutados: reset e incentivos aprobados directamente; cierre aprobado en repetición dirigida tras preparar sus cinco pasos previos en la copia y una observación del paso 6 distinta. **Sin cambios a los specs ni sus aserciones.** Inicialmente el cierre tenía 0/5 pasos; las repeticiones sin cambiar la observación activaban correctamente el botón deshabilitado. `sr17-prepr-e2e.log`, `sr17-prepr-e2e-final-retest.log`. |
| Compilaciones | JAR final y Angular production aprobados. El primer empaquetado JAR falló por bloqueo del archivo abierto en Windows; se detuvieron solo las API aisladas, se empaquetó y se reiniciaron. `sr17-prepr-backend-build-final.log`, `sr17-prepr-frontend-build-final.log`. |
| Navegador final | 1366/390 px: escenarios regulares/festivos/vacíos, perfiles y formularios, reparto, factores, cobertura, estación/subtotal y XLSX. Sin excepciones JS ni desbordamientos. `sr17-prepr-functional-browser/verification.json`. |
| Cierre automático | Copia aislada, fixture controlado de tres cierres: 29/08 pasa de sin ventas a **37,035 gal / 4,27 %**; se consume el cierre sin recarga manual de metas. `sr17-prepr-close-browser/verification.json`. No escribe en `sr17_metas`. |
| Docker e instalador | Compose dev+CI y prod válidos con `config --quiet`; sin ejecutar `up`, instalador ni builds Docker. Java 21 y ruta del bundle coinciden con Dockerfiles; entrypoint LF comprobado. Compatibilidad revisada, **no certificación de nuevas imágenes ni instalación completa**. |

Los fallos se agruparon y corrigieron así:

1. Expectativas V51 y número de migraciones actualizadas a V52; se conservan verificaciones de checksums y datos.
2. La prueba de revisión auditable pasa a presupuesto mensual y mantiene rechazo por metadata vacía; el bloqueo anual HU-14 sigue probado por su regresión específica.
3. Pruebas antiguas esperaban eliminar todo resultado ante cobertura parcial. Ahora verifican explícitamente la cobertura ausente, ventas conocidas, fuentes y objetivos/porcentajes nulos sin inventar resultados completos, conforme a la guía ya contrastada.
4. Regresión real: Rendimiento consultaba parámetros para ajustes negativos. Se recupera la protección de main y la causa explícita, conservando la prueba original.
5. Angular: expectativas de precisión obsoletas (proyección 12, cumplimiento 3) provocaban solicitudes pendientes y errores encadenados de TestBed. Se corrigieron los esperados, no la precisión productiva. Respuestas antiguas sin `totalBasket` ahora conservan `null`, eliminando tres excepciones asíncronas.

Avisos sin ocultar: Flyway 9.22.3 advierte soporte probado hasta PostgreSQL 15, aunque las validaciones pasan en 16.13; algunos contextos de test parciales avisan al destruir `JpaEventPublication`. Angular conserva avisos de presupuesto CSS de módulos ajenos y dependencias CommonJS. No se modificaron para silenciarlos.

## Entorno y datos protegidos

- Final: frontend **18098**, API **18097**, PostgreSQL **sr17-recovery-pg:15473**, base **sr17_metas**, volumen **sr17-recovery-data**. Solo se añadió V52, sin seed. Se conserva perfil id 1 sin vigencia inventada, 2 metas, 4 presupuestos y 124 asignaciones.
- SQL final: **78 cierres** tanto de vendedores como snapshots; **24.905,884 gal y $7.180.900 COP**. HTTP: **26.920 gal / 92,52 %**, **$8.400.000 COP / 85,49 %**. No se corrigieron ventas reales ni se repitieron oráculos matemáticos.
- Copia independiente **sr17-prepr-pg-20261202:15474**, API **18107**, vista **18108**; sin volúmenes antiguos montados. Restaurada desde respaldo V51. Solo allí se prepararon jornadas y publicaron parámetros ficticios explícitos de validación.
- Respaldos externos `%LOCALAPPDATA%/SR17-backups/2026-12-02-prepr/`: `sr17_metas-v51.dump` SHA-256 `6ADDC6931542B491EBE86760C248A63632E6B6220ECC45582439F2E342289DAD`; `sr17_metas-v52.dump` SHA-256 `1D1711F10026E95BF5F055FC4BAE480023D6739C3ADD6D9AB3102DCF185CEB4E`. Ambos listados y leídos íntegramente por `pg_restore`; los respaldos anteriores siguen intactos.
- Bundle final comprobado contra los bytes servidos: `main-VG7XRF77.js`, SHA-256 `37bb992f24f8cfce81f04c6b39d87961d2ce4cc29db2db67aeda1ff8dbc4b5ab`.

### Desarrollo habitual recuperado: arranque preciso

Se creó **exclusivamente** el contenedor `sr17-dev-v52-pg` y volumen `sr17-dev-v52-data`, con etiqueta `purpose=sr17-development-v52`, puerto loopback 5434 y política `unless-stopped`. Se restauró el respaldo V52 ya verificado de `sr17_metas` en la nueva base `gasstation_dev_v52`; no se usó `gasstation_db_v2` ni el volumen de desarrollo antiguo. La copia conserva 78 cierres, 2 metas, 4 presupuestos, un perfil legado y 124 asignaciones. Flyway valida y registra «Schema public is up to date. No migration necessary»; JPA valida y la API arranca.

**IntelliJ:** se añadió la configuración local ignorada `.idea/runConfigurations/SR17_Dev_V52.xml`, nombre **SR17 Dev V52**, módulo `gas-station-backend`, clase `com.edu.unicauca.gasstation.backend.GasStationApplication`, directorio `$PROJECT_DIR$/backend`, JDK 21 del módulo. No se modificó la configuración anterior `GasStationApplication` ni `.idea/workspace.xml`.

| Ajuste no secreto | Valor en la nueva configuración |
| --- | --- |
| Perfil / HTTP | `SPRING_PROFILES_ACTIVE=dev`, `SERVER_PORT=8080`, `SERVER_ADDRESS=127.0.0.1` |
| JDBC | `DB_URL=jdbc:postgresql://127.0.0.1:5434/gasstation_dev_v52`, `DB_USER=postgres` |
| Entidades | `JPA_DDL_AUTO=validate`, `JPA_SHOW_SQL=false` |
| Flyway | `SPRING_FLYWAY_LOCATIONS=classpath:db/migration`, `SPRING_FLYWAY_TARGET=52` |
| Eventos | `SPRING_MODULITH_EVENTS_REPUBLISH_OUTSTANDING_EVENTS_ON_RESTART=false` |
| CORS | `http://localhost:4200,http://127.0.0.1:4200` |
| JWT / Swagger | `JWT_EXPIRATION=86400000`, `SWAGGER_PATH=/swagger-ui.html`, `API_DOCS_PATH=/v3/api-docs` |

Password PostgreSQL nueva y clave JWT local quedan **solo en el XML ignorado**, nunca en esta documentación ni en Git. Las cuentas restauradas conservan sus credenciales de validación. Los respaldos que genere este entorno apuntan a `.idea/sr17-dev-v52/backups`, también ignorado. No se ejecuta el seed repetible de dev ni se falsean checksums.

Arranque habitual desde la raíz:

```powershell
docker start sr17-dev-v52-pg
docker exec sr17-dev-v52-pg pg_isready -U postgres -d gasstation_dev_v52
```

En IntelliJ seleccionar **SR17 Dev V52** y Run/Debug. La API queda en **http://127.0.0.1:8080**, Swagger en **http://127.0.0.1:8080/swagger-ui.html**. No utilizar la configuración antigua contra `gasstation_db_v2` ni arrancar Compose para sustituir contenedores anteriores.

**Estado al entregar:** 8080 ya está ocupado por el JAR de arranque comprobado, con los mismos ajustes del XML. Para pasar a Run/Debug de IntelliJ, detener solo ese proceso mediante el helper local que verifica PID, puerto y comando antes de actuar:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .idea/sr17-dev-v52/stop-bootstrap-api.ps1
```

`Bypass` se limita a ese proceso, no cambia políticas globales. Después iniciar **SR17 Dev V52**. Si la API de arranque ya no existe, el helper no detiene otra aplicación. El estado local de los procesos está en `.idea/sr17-dev-v52-runtime.json`.

Angular, en otro terminal desde la raíz, solo si 4200 no está ya activo:

```powershell
cd frontend
$env:API_PROTOCOL='http:'
$env:API_HOST='127.0.0.1'
$env:API_PORT='8080'
npm.cmd start -- --host localhost --port 4200
```

Abrir **http://localhost:4200/**. `prestart` genera únicamente `frontend/public/config.json`, ignorado, sin editar `.env`. Se usa IPv4 explícito para la API: el primer smoke con host `localhost` recibió `ERR_EMPTY_RESPONSE` en Chrome frente al backend ligado a IPv4; con `127.0.0.1` el login real responde 200 y Cumplimiento muestra **92,52 %**. No fue necesario modificar código funcional. Angular queda funcionando en watch al entregar; no iniciar otra instancia sobre el mismo puerto.

### Base habitual antigua: diagnóstico conservado

`gas-station-db-dev` estaba detenido (salida 255); puertos 5433/8080/4200 sin servicio habitual. No se inició, recreó ni modificó. IntelliJ debe mantener JDK 21, perfil dev, JDBC de su base y variables numéricas no vacías; `.env` no se carga por ejecutar una clase Java. Angular habitual: `cd frontend; npm.cmd start`, sin cambiar políticas PowerShell. No se modificó `.idea` ni la configuración habitual.

El respaldo de `gasstation_db_v2` se restauró en **sr17_legacy_noowner**, dentro del contenedor nuevo: 42 filas de historial conservadas. Una primera restauración de prueba en otra base nueva se detuvo porque faltaba su propietario; no se borró y se repitió en otra base nueva con `--no-owner --no-acl`. Flyway volvió a demostrar checksums incompatibles de **V40, V41 y V42**, seed aplicado no incluido en el conjunto de migraciones versionadas y V43–V52 pendientes. No se ejecutó migrate sobre esa copia antigua, ni repair/clean/checksum edits sobre ninguna base.

Comandos reproducibles desde la raíz, **solo con un contenedor nuevo dedicado**, nunca el habitual:

```powershell
$copy = 'sr17-dev-diagnosis-new'
if (@(docker ps -a --format '{{.Names}}') -contains $copy) { throw 'Elegir otro nombre nuevo' }
$password = [guid]::NewGuid().ToString('N')
docker run -d --name $copy -e "POSTGRES_PASSWORD=$password" postgres:16-alpine
docker exec $copy pg_isready -U postgres
# Continuar solamente cuando pg_isready confirme disponibilidad.
docker exec $copy createdb -U postgres legacy_copy
docker cp .idea/dev-backups/20261129/dev-v2-before-sr17.dump "${copy}:/tmp/source.dump"
docker exec $copy pg_restore --exit-on-error --no-owner --no-acl -U postgres -d legacy_copy /tmp/source.dump
$sql = (Resolve-Path backend/src/main/resources/db/migration).Path
docker run --network "container:$copy" --mount "type=bind,source=$sql,target=/flyway/sql,readonly" flyway/flyway:9.22.3 "-url=jdbc:postgresql://127.0.0.1:5432/legacy_copy" -user=postgres "-password=$password" -locations=filesystem:/flyway/sql -outOfOrder=true validate
```

El último comando **debe fallar** hasta reconciliar el esquema/historial antiguos mediante una estrategia aprobada que preserve los datos y controle el seed destructivo. Esa base se conserva como antecedente; el desarrollo ya no depende de repararla porque funciona con la nueva copia V52 descrita arriba. No usar los consejos automáticos de `repair` impresos por Flyway para ocultar la diferencia. También persiste el incidente de producción previamente documentado en PROGRESS: corresponde al responsable del despliegue; no se intervino aquí.

## Revisión de alcance contra origin/main

Se inspeccionó el diff acumulado completo, no solo este working tree (311 archivos antes del ajuste; los archivos nuevos sin seguimiento se revisan aparte).

| Área fuera del núcleo | Justificación de lo conservado |
| --- | --- |
| Incentivos: 7 archivos productivos y prueba de consulta mensual | Puerto de lectura `MonthlyIncentiveQuery`, cobertura por sincronización y corte diario/mensual/acumulado. `calculateVendor` conserva firma y delega al mismo cálculo hasta fin de mes; no hay duplicación de reglas ni nueva escritura de incentivos. No se alteraron en este incremento. |
| Reportes: 6 archivos productivos y pruebas | Balance/estadísticas exige fuentes cerradas confirmadas, nulos ante ausencia, endpoint JSON aditivo y exportación coherente. Se conserva compatibilidad de descargas y no se inventan importes. |
| Personal/Turnos | `VerifiedWorkedShiftsAdapter` y contratos de lectura `ScheduleAssignmentQuery`/`WorkedShiftPeriod` permiten cobertura real y malla, sin importar repositorios ajenos desde Metas. Nuevos contratos aditivos; límites arquitectónicos aprobados. |
| Inventario | Se retiró el adaptador temporal que devolvía siempre ausencia para evitar duplicar el proveedor real de Metas. No se modificaron cálculos ni instalador. |
| Competencia | Endpoint y proyecciones de gráficas aditivos usados por Estadísticas, reutilizan comparación y simulador existentes. Pruebas de API, servicio y arquitectura aprobadas. |
| DTO/pruebas de historial frontend | Ampliaciones de tipos compatibles y nulabilidad de número de planilla ausente, más aserciones de contrato. No se reconstruyó Jornada. |
| Pruebas compartidas | Sin diferencias propias frente a main en `testsupport`; se conserva PostgreSQL compartido, perfiles y nuevos tests de integración/E2E. Las pruebas propias anteriores que crean instancias separadas siguen siendo aisladas. Los nuevos tests de V52 usan `SharedPostgres`. |
| Docker/instalador/migraciones históricas | Sin cambios acumulados en Dockerfiles/Compose/instalador; V49–V51 conservadas; solo V52 nueva. |

## Privacidad y bloqueos para publicar

Se inspeccionaron los **tres commits alcanzables locales no publicados**: `567cb79`, `1726c81`, `1eea84e`, incluyendo líneas añadidas, rutas y extensiones. El merge incorpora también cambios ya publicados de main; no se atribuyen como filtración nueva las credenciales de prueba de main.

- **Rectificación del hallazgo personal anterior:** el identificador citado por las nuevas aserciones de `567cb79` ya aparece en el seed publicado y otros nueve archivos de main. Los cuatro nombres también estaban publicados. El fixture completo de parámetros y malla de `SalesTargetDistributionTestData.java` no difiere de main. Por tanto, añadir esas referencias de prueba y documentación reutiliza información existente: no demuestra una identidad personal nueva ni justifica anonimización masiva o reescritura del historial.
- **Rectificación de metadatos:** el hallazgo de `567cb79`, `docs/SR17-PROGRESS.md:736`, era un usuario local de base de datos, no una ruta absoluta ni una contraseña; el clasificador anterior confundió el nombre del usuario con una ruta privada. Se sustituyó por un marcador en la documentación actual. La ruta absoluta de `1726c81`, `docs/SR17-FUNCTIONAL-GUIDE.md:28`, sí era nueva respecto de main; ya está sustituida por una referencia portable a respaldos externos. No se modificaron commits anteriores.

| Información contrastada, sin reproducir documentos personales | Evidencia publicada en `origin/main` | Clasificación final |
| --- | --- | --- |
| Identificador de trabajador señalado y cuatro nombres | `backend/src/main/resources/db/seed/R__seed_august_2026_operational_data.sql`, altas de trabajadores en líneas 50–56; identificador también localizado en otros nueve archivos | **Reutilizada**, no nuevo dato personal. |
| Ventas históricas originales | El seed publicado contiene los 78 `INSERT INTO vendor_shift_closes`; la guía identifica sus derivados sin agregar nuevos hechos de venta | **Datos brutos reutilizados**. Totales/porcentajes y explicaciones de validación son resultados documentales nuevos derivados, no nuevas transacciones. No se repitieron sus cálculos. |
| Metas mensuales de combustible y canastilla | `docs/seeds/seed_rendimiento_carlos_monica.sql:139` y `docs/seeds/seed_rendimiento_carlos_monica.sql:140` | **Reutilizadas**. |
| 24 pesos, siete referencias, reparto, malla y referencias de celdas | `SalesTargetDistributionTestData.java` publicado, idéntico; seed de rendimiento ya identifica el libro de objetivos | **Reutilizados**. No se incorporaron originales Excel. |
| Dos presupuestos anuales citados en la guía de `1726c81` | No se localizaron los importes literales ni sus variantes de separadores en main; proceden del Excel del cliente, no de los cierres publicados | **Información comercial adicional localizada**: revisar puntualmente su inclusión antes de publicar. No se afirma que los datos del seed sean nuevos por ello. |
| Ruta de equipo en la guía y usuario local de DB en seguimiento | Sin coincidencia publicada localizada para esos metadatos concretos | **Metadatos técnicos adicionales**, saneados en el working tree. No son nuevos documentos personales ni secretos de producción. |

Evidencia reproducible y acotada: `backend/target/sr17-delivery-provenance.json`, `sr17-delivery-amount-provenance.json` y `sr17-delivery-path-provenance.json`; solo registran categorías, archivos y coincidencias, no el identificador buscado. Las búsquedas distinguen ausencia de un literal de ausencia de los datos que permiten derivarlo. No se recomienda reescribir historia por reutilizar el seed.
- No se encontraron nuevos dumps, Excel/PDF originales, claves privadas, tokens de proveedor ni `.env` en esos commits; las coincidencias de password identificadas corresponden a credenciales explícitas de prueba de main. Es una auditoría dirigida, no garantía de inexistencia universal de secretos.
- `NUL`, `docs/references` y artefactos locales permanecen sin incluir en Git. Los scripts, trazas, capturas, respaldos y sus datos de prueba viven en rutas ignoradas o fuera del repositorio. Ningún archivo se añadió al staging en este incremento.
- **Bloqueo comercial pendiente:** ratificar la política mensual de perfiles; máximas anuales, semanas parciales, estimaciones y fuentes de productos/incentivos/precios siguen pendientes según la guía. No se sustituyen esas decisiones por datos ficticios.
- **Entorno habitual:** ya funciona sobre una copia persistente V52. Reconciliar V40–V42 solo sigue pendiente si se pretende volver a usar la base antigua, que permanece intacta; no bloquea desarrollar ni validar el PR en la copia nueva.
- **Revisión puntual antes de publicar:** los dos presupuestos anuales adicionales y los metadatos técnicos históricos propios. No hay bloqueo de privacidad demostrado por nuevas identidades personales. No se propone una reescritura automática; no se modificó historial. Las suites definitivas están verdes y no hay un bloqueo técnico de ejecución conocido.

## Archivos de este incremento

- Backend productivo: `sales/api/{SalesDistributionController,dto/CreateDistributionProfileRequest}`; `sales/application/{SalesDistributionService,IndividualTargetQueryService,TargetProjectionService}`; `sales/domain/repositories/DistributionProfileRepository`; `sales/infrastructure/persistence/adapters/DistributionProfileRepositoryAdapter`; `statistics/application/SellerPerformanceService`; nueva migración `V52__monthly_distribution_profile_validity.sql`.
- Pruebas backend: nuevas `MonthlyProfilePublicationTest`, `ProfileMigrationTest`; ajustes `SalesTargetApiIntegrationTest`, `IndividualTargetQueryServiceTest`, `TargetProjectionServiceTest`, `SalesTargetRevisionTest`, `Sr17MigrationCompatibilityTest`, `SalesRealSourcesHttpIntegrationTest`, `ShiftSaleHistoryHttpIntegrationTest`, `SellerPerformancePersistenceTest`.
- Frontend: `core/services/{sales-distribution.service.ts,sales-statistics.service.ts,target-planning.service.spec.ts,historical-sales-http.spec.ts}`; `features/annual-goals/components/{distribution-profile-form.component.ts,scheduled-distribution.component.ts,scheduled-distribution.component.html}`; `features/statistics/sr17-functional.spec.ts`.
- Documentación: esta nota, `SR17-FUNCTIONAL-GUIDE.md` y `SR17-PROGRESS.md`. Artefactos locales no forman parte del cambio.
