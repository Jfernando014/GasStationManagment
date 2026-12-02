# SR-17 — Seguimiento de integración

## Últimas correcciones para PR · 01/12/2026, 23:24 COT

- Presentación comercial en Metas, consulta/copia de perfil, presupuestos e historiales, sin alterar procedencia almacenada. Corregido falso bloqueo anual sin meta existente. Fechas españolas; lógica semanal, fórmulas y vigencia intactas.
- Canastilla superior ligada a la respuesta de su pestaña y período explícito; documentos provisionales no registrados; singular/plural y categorías legibles. Gráficas traducidas, colores diferenciados y escala numérica. PPTX comercial con cantidades/fechas reales; rango parcial preservado aun sin observaciones de combustible. Producto registrado comprobado en prueba aislada.
- Rendimiento distingue falta de cierre de falta de meta y explica ausencia de referencia diaria previa. Agosto: 19 escenarios nocturnos / 46 sin restricciones; Noche + DIA vacío compatible con datos. 01/08 sin referencia anterior; 20/08 y 28/08 con tres comparaciones. Factores y procedencia conservados. Incentivos lateral HTTP 200 sin fuentes de aditivos/cálculos; integrado no certifica importes: 28 jornadas sin sincronización. No se modificó Incentivos ni se forzaron sincronizaciones. Simulador no tiene fuente de volumen proyectado; no se infiere de ventas históricas.
- **78 Angular dirigidas y seis backend aprobadas**; siete rechecks Angular del último formato de meses aprobados (no son casos únicos adicionales). Build frontend y navegador escritorio/móvil aprobados; HTTP y PPTX real verificados. Se reutilizan 2.058/654 completos, V52, arquitectura, integración y E2E; sin suites generales, migraciones nuevas ni Docker.
- Conservados 78 cierres, 24.905,884/26.920 gal (92,52 %), $7.180.900/$8.400.000 (85,49 %), perfil 24+7, cuatro presupuestos y malla 124. **Activos 18098/18097: `main-LUMZOOSG.js`, SHA-256 `7183fbe4e172267d0e86772ec657f8f7b0427d00eeb417a0e114ce61c0ca6983`**, comprobado sobre bytes HTTP.
- Main remoto sigue en `339a573`, ya integrado. Diff acumulado sin conflictos/whitespace; staging intacto. Ningún cambio nuevo productivo ajeno o del instalador. Tres scripts propios solo pierden blancos finales. Fuentes, pruebas y archivos detallados en `SR17-PREPR-TECHNICAL-CLOSURE.md`.
- **Publicación pendiente de privacidad puntual**, no por identidades reutilizadas del seed: los dos presupuestos anuales adicionales se omitieron de la guía actual, pero siguen en `1726c81`, junto con una ruta local; metadato de usuario DB permanece en `567cb79`. Falta decisión explícita del propietario para publicar esos contenidos o acordar entrega saneada. No se reescribió historial ni se creó rama. Originales, respaldos, credenciales y artefactos siguen excluidos. Limitaciones comerciales anteriores conservadas.

## Verificación final para entrega · 01/12/2026

- **Suites completas definitivas: backend 2.058/2.058 y Angular 654/654 (108 archivos), sin fallos, errores ni omitidas.** No hubo que modificar código productivo. Logs locales `sr17-delivery-backend-full.log` y `sr17-delivery-angular-full.log`; se reutilizan V52, Modulith, integración y E2E vigentes.
- Comparación dirigida con main: identificador y cuatro nombres ya estaban en el seed/archivos publicados; metas mensuales, parámetros, malla y referencias de Excel también. No son nueva exposición personal. Totales históricos documentados son derivados de datos publicados. **Adicionales localizados:** dos presupuestos anuales sin antecedente literal encontrado y metadatos locales propios. Se rectifica el bloqueo general anterior: no procede anonimización masiva ni propuesta genérica de reescribir historial. El supuesto path de `567cb79:PROGRESS:736` era un usuario local de DB, no una ruta ni un password; ahora se usa un marcador. La ruta real de la guía ya es portable.
- Desarrollo recuperado **sin tocar lo anterior**: contenedor `sr17-dev-v52-pg`, volumen persistente nuevo `sr17-dev-v52-data`, base `gasstation_dev_v52`, puerto 5434, API 8080 y Angular 4200. Copia del respaldo V52 verificado; no seed, repair, clean ni cambios de checksum. Nuevo Run/Debug IntelliJ **SR17 Dev V52** en XML ignorado, con credenciales locales excluidas de Git; configuración anterior intacta.
- HTTP y Chrome confirman login y Cumplimiento en desarrollo. API usa `127.0.0.1` explícito para evitar el fallo de conexión de Chrome con `localhost`/IPv4. Validación **18098/18097** sigue operativa: 78 cierres, 24.905,884/26.920 gal (92,52 %), $7.180.900/$8.400.000 COP (85,49 %), perfil legado, cuatro presupuestos y 124 asignaciones. Evidencia `sr17-delivery-smoke.json`.
- Instrucciones exactas de arranque y paso a IntelliJ, tabla de procedencia y pendientes puntuales en [el cierre técnico](SR17-PREPR-TECHNICAL-CLOSURE.md). La base antigua V40–V42 queda conservada, no es necesaria para el desarrollo nuevo. Ninguna operación Git de escritura; NUL, referencias, Excel originales, respaldos, credenciales y artefactos excluidos.

## Cierre técnico previo al PR · 01/12/2026

- Publicación de perfiles desbloqueada con **V52**, después de comprobar V48 de main y V49–V51 propios. Vigencia mensual explícita futura, append-only y orden creciente, selección por mes y rechazo de retrospectividad/incompatibilidades. Agosto conserva id 1 sin fecha inferida; la política mensual queda pendiente de ratificación comercial. Sin alterar migraciones publicadas ni fórmulas.
- Suite backend completa **2.058 casos, 0 omitidos**, siete fallos iniciales; repetición afectada **37/37 aprobados**, incluidos V52 y Modulith. Angular completo **654 casos**, seis fallos y tres excepciones iniciales; repetición afectada **15/15** y formulario final **7/7**, sin errores pendientes conocidos. No se repitieron suites generales ni se desactivaron pruebas. Se recuperó la protección de main frente a ajustes negativos y compatibilidad HTTP sin `totalBasket`; se actualizaron expectativas antiguas de precisión/V51/cobertura parcial.
- Integración de main **4/4** aprobada; Playwright conserva sus tres specs originales: dos pasan directamente, cierre pasa tras preparar los cinco pasos y una observación editable del paso 6 en la copia. Compilaciones JAR/Angular finales correctas; Docker/instalador revisados con Compose `config --quiet`, sin reconstruir imágenes ni ejecutar despliegues.
- Última compilación disponible en **18098/18097**, V52 y JPA validate correctos. Navegador final 1366/390 px, escenarios, reparto, factores y exportaciones aprobados. SQL/HTTP conservan **78 cierres, 24.905,884/26.920 gal (92,52 %), $7.180.900/$8.400.000 COP (85,49 %)** y 124 asignaciones. Cierre nuevo de fixture solo en copia independiente: **37,035 gal y 4,27 %**. Respaldos V51/V52 externos íntegramente leídos por pg_restore, anteriores intactos.
- Base habitual no intervenida: copia de `gasstation_db_v2` restaurada y validación falla por V40–V42/seed, sin repair/clean/checksum edits. Continúa bloqueado su arranque; el contenedor habitual estaba detenido. No se tocó producción ni volúmenes anteriores.
- Revisión del diff completo contra main y de los tres commits locales: ampliaciones ajenas justificadas como contratos de lectura/integración. **PR bloqueado por privacidad:** rutas privadas históricas en `567cb79`/`1726c81`, referencias identificables de persona/cliente y autorización de difusión pendiente. Se saneó la ruta actual de la guía; no se reescribió historial. NUL/referencias/artefactos excluidos, sin staging/commit/push/merge/reset/rebase.
- Detalle, comandos seguros de diagnóstico, archivos y resultados iniciales/finales: [SR17-PREPR-TECHNICAL-CLOSURE.md](SR17-PREPR-TECHNICAL-CLOSURE.md). Evidencias locales `backend/target/sr17-prepr-*`; guía funcional actualizada solo con evidencia nueva.

## Cierre funcional y pulido definitivo · 01/12/2026

- Escenarios permite elegir rango y medida en su pestaña y comparar festivos diurnos/nocturnos, días regulares y consulta anterior incluyendo festivos. Usa `HolidayQuery` y códigos históricos existentes; `dayType` es opcional y conserva solicitudes previas. Agosto festivo: **439,858 / 218,5685 gal, dos observaciones**; sin muestra informa ausencia, no venta cero.
- HU-14: backend y formulario bloquean revisiones de metas anuales guardadas; historial anterior y revisiones mensuales permanecen. Perfil en consulta con 24 horas/pesos separados; borrador explícito y copia exacta. Se protege publicar un segundo perfil hasta definir vigencia comercial, evitando sustituir retrospectivamente el actual; no se agregó una vigencia inferida ni migración.
- Metas explica global lineal frente a individual ponderado y semanas sin equivalencia. Rendimiento diferencia total de estación/subtotal seleccionado, procedencia configurada/estimada y requisitos del factor ausente; fechas/unidades uniformadas. Se corrigió la importación de `ActionButtonDirective` en cierres y se estilizó Consultar malla. Interfaces y gráficas conservadas, sin modificar Incentivos ni contratos de compañeros.
- **5 pruebas backend funcionales + 3 existentes de competencia/simulador aprobadas**; grupos Angular de **18 + 44 aprobadas (58 casos distintos)** y cuatro comprobaciones repetidas al proteger el cambio al modo de observaciones explícitas. HTTP actualizado preserva 24.905,884/26.920 gal (**92,52 %**) y $7.180.900/$8.400.000 (**85,49 %**). Chrome 1366/390 px verifica escenarios, formularios abiertos, factores, cobertura y exportación de dos cierres con productos ausentes, sin desbordamientos ni errores JavaScript. SQL final conserva 78 cierres, un perfil, dos metas, cuatro presupuestos y 124 asignaciones.
- Última compilación en `frontend/dist/sr17-functional-final/browser`, servida en **18098**; API actualizada en **18097**, base `sr17_metas` intacta. Flyway comprobó V51 sin migraciones pendientes. Evidencia en `backend/target/sr17-functional-http.json` y `sr17-functional-browser/verification.json`. La [guía](SR17-FUNCTIONAL-GUIDE.md#uso-después-del-cierre-funcional) incorpora instrucciones, tabla de configuraciones/responsables y pendientes reales de negocio/fuentes. Sin suites generales, imágenes Docker ni operaciones Git de escritura.
- El recorrido final de escritorio/móvil pasó sobre `main-I5DWF3KG.js`; índice y bundle servido coinciden con disco (SHA-256 en la guía y `sr17-functional-served.json`). Diff final sin errores de espacios y sin archivos de compañeros, migraciones o instalador modificados.

## Cierre matemático y recuperación · 01/12/2026

- Recuperada únicamente la copia `sr17_metas` (`sr17-recovery-pg:15473`, volumen `sr17-recovery-data`). Dos metas por API: **26.920 gal y $8.400.000 COP**; cuatro presupuestos: **24.250/2.000/450/220 gal**. Se conservó el perfil existente con 24 pesos, siete referencias y 70/30–50/50. El SQL original restituyó la malla Excel de **124 asignaciones** sin duplicados (12 altas, 32 códigos divergentes reconciliados).
- Antes y después: **78 cierres, 24.905,884 gal y $7.180.900 COP**, sin editar ventas. Respaldos custom `sr17_metas-before.dump` y `sr17_metas-after.dump` fuera del repositorio en `%LOCALAPPDATA%/SR17-backups/2026-12-01-mathematical`, verificados con listado y lectura completa de `pg_restore`; huellas y detalle en la guía.
- Oráculo independiente desde las fórmulas y matrices XML del Excel: las cuatro metas oficiales y referencia coinciden. **20/08: 868,387096774… gal globales = mes/31; 881,938410598… individuales = reparto ponderado**. Son indicadores distintos del libro, no un defecto de conservación. Los **6,400 gal** históricos se localizaron en `MODELO NUEVO!O14` (Ana, 13/08: +0,400) y `W16` (Wiltom, 21/08: +6,000); pendiente soporte Dominus para decidir la corrección de origen.
- **Dos pruebas Java nuevas aprobadas**: explicación del 20/08 y meta modificada de 30.000,123456789012 gal con conservación exacta. HTTP dirigido y aserciones independientes verificaron medias, lunes con cuatro fechas reales, factores, cohorte Carlos 2/4, máximas, titular único, cero, ausencia y cobertura parcial. Chrome confirmó **92,52 %** en Metas/Rendimiento y **85,49 %** en canastilla. API **18097** y frontend **18098** siguen activos; sin recompilar aplicación ni repetir suites/exportaciones ya acreditadas.
- [Guía funcional y matriz de fuentes, fórmulas y pendientes](SR17-FUNCTIONAL-GUIDE.md). Revisión de los siete archivos acumulados en Incentivos sin nuevas modificaciones: contratos anteriores preservados, proyección certificada parcial/nula explícita. Pendientes: máximas anuales, reglas de semanas/perfil/factores, escenario festivo de Estadísticas, fuentes de productos/precios/incentivos y cierres ausentes. No se comprobó otro defecto matemático que justificara cambiar código productivo. Se mantienen las interfaces revisadas y los módulos protegidos.

## Reconstrucción selectiva de Rendimiento · 30/11/2026

- [Vista previa local](http://127.0.0.1:18098/resultados/rendimiento), usuario `sr17`. Consulta PostgreSQL 16.13 V51 mediante la API aislada del puerto 18097. Para reproducir el histórico, elige agosto de 2026.
- Se sustituyeron la plantilla y estilos de `performance-page`, el ranking y el panel de incentivos. Se adaptaron `performance-filters`, `seller-comparison-table`, `divergent-index-chart`, `normalized-sales-table`, `day-sales-card`, `daily-recorded-closes` y `performance-parameters`. La cobertura compacta y los formatos regionales viven en `performance-coverage.component.ts` y `performance-display.ts`. Las fuentes previas y el diff quedan en `backend/target/sr17-rendimiento-before/`.
- El ranking reutiliza la consulta de Metas para el mismo período y categoría. El selector filtra los vendedores conservando su puesto y los indicadores de estación. Frente a la estación conserva gráficas y detalles separados por escenario, con ambos promedios y sus muestras. Ajustado conserva los factores y sus cálculos, identifica los estimados y separa la administración de revisiones. Se mantienen históricos, cierres e incentivos a través de sus servicios existentes. El diff de esta ejecución es de Rendimiento y este seguimiento.
- Agosto conserva cuatro vendedores históricos y **24.905,884 gal / 26.920 gal (92,52 %)** y **$7.180.900 / $8.400.000 COP (85,49 %)**, con cobertura parcial del 01 al 28. La prueba HTTP dirigida `ShiftSaleHistoryHttpIntegrationTest` pasó en PostgreSQL 16 desechable e incluye el caso de incentivo de **$2.000 COP** para el día y como subtotal mensual sincronizado.
- Chrome comprobó los filtros diario, semanal, mensual, histórico y por rango, incluido un rango sin cierres. El 01/08 mostró **1.107,099 gal y 127,49 %**. Carlos conserva **18 cierres** y Mónica **22**. En martes diurno titular, Carlos promedió **503,721 gal** frente a **462,785 gal** de estación, con **2 / 4** observaciones e índice de **108,85 %**. Los factores de agosto fueron **1,009207297227** y **0,983969560928** y aparecen como estimados con cobertura parcial.
- Pasaron **47 pruebas Angular dirigidas**, una prueba HTTP y la compilación de producción. Se verificaron las tres pestañas y los paneles expandidos a 1366 y 390 px sin desbordamiento horizontal ni estados técnicos visibles. Se descargaron y contrastaron los XLSX de ranking, escenarios, histórico e incentivos. La huella SHA-256 de `main-6BHYAVE2.js` coincide con lo servido. [Resultados y capturas de Chrome](../backend/target/sr17-rendimiento-browser-release/verification.json).
- Pendientes de datos. La base de agosto carece de cierres del 29 al 31 y de sincronización histórica suficiente para certificar los incentivos de agosto o su acumulado. El ejemplo del factor 1,15 del prototipo carece de respaldo como factor vigente del cliente. La vista identifica como estimaciones los factores documentados derivados de ventas confirmadas.

## Reconstrucción de Metas y Cumplimiento · 30/11/2026

- [Vista previa local](http://127.0.0.1:18098/resultados/metas), usuario `sr17`. API en `127.0.0.1:18097`. Para ver el histórico, selecciona agosto de 2026. PostgreSQL 16.13 con V51 usa la copia aislada `sr17_metas`. El respaldo previo de fuentes y diff está en `backend/target/sr17-metas-before-reconstruction/`.
- Metas separa el presupuesto mensual, el reparto individual y la configuración. Cumplimiento presenta indicadores de estación, ranking por vendedor y cobertura agrupada. La selección de vendedor preserva los indicadores de estación. Una meta vigente se consulta en solo lectura y sus cambios requieren una revisión explícita con motivo. El backend distingue presupuesto, perfil y malla ausentes y conserva las ventas confirmadas. El reparto usa 12 decimales antes de mostrar o exportar sus totales.
- En Chrome se registraron y se volvieron a consultar **26.920 gal**, **$8.400.000 COP** y los cuatro presupuestos por combustible (**24.250, 2.000, 450 y 220 gal**). Se cotejaron los 24 pesos horarios, las siete referencias diarias y el reparto 70/30 y 50/50 con `PARAMETROS` y `CALC METAS!C4:H7`. La malla de validación procede de `ESQUEMA TURNOS!C5:AG8`, con 124 asignaciones que reemplazan los códigos divergentes únicamente en la copia. El reparto conserva ambas metas y redistribuye las tres horas sin personal del 23/08. [Registro](../backend/target/sr17-metas-browser/registro-inicial.json) · [Contraste con Excel](../backend/target/sr17-metas-excel.json).
- SQL confirma **24.905,884 gal** y **$7.180.900 COP** en 78 cierres. El avance mensual de combustibles es **92,52 %** con **28 de 31 días**. El 01/08 muestra **1.107,099 gal** frente a **868,387 gal**. En una segunda copia, la jornada de prueba del 29/08 pasó de sin ventas a **37,035 gal y 4,27 %** tras pulsar «Cerrar jornada» en Chrome. SQL confirmó tres cierres y estado `CLOSED`. El histórico disponible en la vista previa conserva sus 78 cierres. [Cierre en navegador](../backend/target/sr17-metas-close-browser/verification.json).
- Pasaron 21 pruebas Angular y nueve Java dirigidas. La compilación final de producción quedó servida y se verificaron el índice y la huella SHA-256 de `main-3IFSCX62.js`. En Chrome, a 1366 y 390 px, se abrieron siete paneles de Metas con los 24 campos horarios rellenados, sin desbordamiento horizontal. Se descargaron y abrieron los cuatro XLSX de metas, presupuestos, reparto y cumplimiento. Se verificaron los importes y el porcentaje en sus celdas. [Verificación y capturas de navegador](../backend/target/sr17-metas-browser-final/verification.json).
- Archivos de esta ejecución. Se sustituyeron las plantillas de `annual-goals-page`, `goal-compliance` y `scheduled-distribution`, y el CSS de Metas. Se adaptaron `target-registration`, `monthly-fuel-budgets`, `distribution-profile-form`, `goal-display.ts`, `target-planning.service.ts` y `sales-distribution.service.ts`. En backend se ajustaron `SalesTargetComplianceService` e `IndividualTargetQueryService` con sus pruebas dirigidas. El diff acumulado se contrastó con el respaldo para verificar el alcance.
- Pendientes documentales. El libro aporta presupuestos anuales pero las celdas de venta anual contienen históricos, sin máximos aprobados verificables. Los cierres reales del 29–31/08 siguen ausentes. Las demás fuentes citadas no estaban como Excel separados en `docs/references`. La diferencia de **6,400 gal** entre el libro y el seed permanece visible como discrepancia de origen.

## Incremento 3 · Presentación y vista previa

- Vista previa actual en **http://127.0.0.1:18088**. Sirve `frontend/dist/sr17-i3/browser` y consulta la API corregida en el puerto 18087. PostgreSQL 16 aislado usa almacenamiento temporal en memoria y contiene 78 cierres y $7.180.900 COP de agosto. La vista previa queda activa en esta sesión.
- Se reutilizaron la jerarquía y los estilos de Metas de `origin/main`, los paneles plegables de `backup/sr17-before-main` y las tarjetas y tablas de Rendimiento de `0a475ff` y `a091ac9`. Se contrastaron con las vistas `metas.js`, `cumplimiento.js`, `rendimiento.js`, `promedios.js` y `competencia.js` del prototipo.
- Metas deja los presupuestos y el reparto al frente y agrupa la edición en paneles. El perfil muestra 24 entradas por hora, siete referencias diarias, participaciones en porcentaje y turnos de apoyo del catálogo. Cumplimiento conserva las ventas automáticas y presenta unidades y estados legibles.
- Rendimiento usa un selector de vendedor para comparar y consultar el histórico. Los filtros de escenario se pliegan y quedan fuera del modo diario. Se conservan las tablas de comparación y ajuste, el ranking y el acceso a los incentivos vinculados al cierre.
- Estadísticas conserva sus cuatro pestañas. El consolidado elimina la columna de alcance repetida, mantiene ambas medidas y conserva el desglose de vendedores. Canastilla muestra el subtotal confirmado y la disponibilidad del detalle. El simulador muestra únicamente el precio del combustible seleccionado y el costo opcional.
- Acceso local a [Estadísticas](http://127.0.0.1:18088/resultados/estadisticas), [Metas](http://127.0.0.1:18088/resultados/metas) y [Rendimiento](http://127.0.0.1:18088/resultados/rendimiento). Usuario `sr17`. El 30/11 se confirmó que el índice servido coincide con la compilación y que `main-CEVYOKKK.js` y `styles-S7L6AJQH.css` coinciden por SHA-256. La configuración del frontend apunta a la API aislada y el inicio de sesión funciona.
- Compilación Angular de producción y 53 pruebas dirigidas aprobadas en cuatro archivos, conservadas de la ejecución anterior. En Chrome se comprobó un promedio de 564,99 gal, el escenario del lunes con 573,74 gal, $7.180.900 COP en canastilla para cuatro vendedores, un campo de precio por combustible en el simulador y el registro del perfil del Excel. Se abrieron las descargas de Balance (PPTX, cinco diapositivas) y Rendimiento (XLSX, cinco hojas). La navegación de escritorio y las comprobaciones móviles terminaron sin errores JavaScript. [Evidencia de escritorio](../backend/target/sr17-i3-browser/result.json) · [Evidencia móvil](../backend/target/sr17-i3-mobile/result.json).
- A 390 px se comprobó el selector de agosto de Rendimiento, la apertura de ponderaciones de Metas y el visor de gráficas de Estadísticas con datos de agosto. El ancho de la página se mantiene en 390 px. Queda pendiente ajustar Rendimiento móvil: su panel mide 354 px y el contenido alcanza 450 px, por lo que parte de las pestañas requiere desplazamiento horizontal. La gráfica de Estadísticas tiene desplazamiento dentro de su propio visor. [Captura de Rendimiento](../backend/target/sr17-i3-mobile/rendimiento-390.png) · [Mediciones](../backend/target/sr17-i3-mobile/metrics.json).
- Pendientes de datos. El seed carece de sondeos de competencia y líneas históricas de productos. El perfil del Excel está registrado en la instancia aislada. Los resultados que requieren malla o presupuestos vigentes están pendientes de configuración. Las comprobaciones finales usaron la instancia aislada y no requirieron otra compilación ni repetir las pruebas aprobadas.

### Archivos del incremento de presentación

Rutas relativas a `frontend/src/`, salvo el seguimiento de este documento.

- `core/services/sales-distribution.service.ts`
- `features/annual-goals/components/` · `distribution-profile-form.component.ts`, `goal-compliance.component.ts`, `scheduled-distribution.component.ts`, `target-registration.component.ts`
- `features/annual-goals/pages/` · `annual-goals-page.component.html`, `annual-goals-page.component.css`
- `features/performance/components/` · `approved-compliance.component.ts`, `monthly-earned-incentives.component.ts`, `performance-filters/performance-filters.component.ts`, `performance-filters/performance-filters.component.html`
- `features/performance/pages/` · `performance-page.component.ts`, `performance-page.component.html`
- `features/statistics/components/` · `competition-statistics.component.ts`, `competition-statistics.component.html`, `shift-averages.component.html`
- `features/statistics/pages/statistics-page.component.html`
- `docs/SR17-PROGRESS.md`

## Incremento 2 · Correcciones funcionales

- Se separaron los importes de Dominus, los cierres por vendedor, el detalle de productos y la asistencia. El subtotal visible usa la cobertura de las jornadas confirmadas. Los promedios conservan una observación por fecha y jornada, con ambas medidas y acceso a los cierres que las componen.
- Metas y Rendimiento consultan el reparto oficial del último perfil configurado y la malla mensual. El cálculo usa la normalización del Excel para horas cubiertas. El reparto conserva identificador de meta, revisión y perfil. Los formularios de aprobación individual se retiraron del flujo de usuario. Se conservan los registros y las rutas históricas para compatibilidad.
- Rendimiento presenta ventas y comparaciones parciales. Desde Jornada consulta la referencia anterior por tipo de turno, día y rol, y usa el documento del cierre para incentivos. El cálculo de aditivos sigue en su módulo y se limita a las fechas sincronizadas.
- Validación con Testcontainers en PostgreSQL 16.13, seed de agosto cargado una sola vez en base desechable y actualización a V51. Las comparaciones de datos se ejecutan dentro de `ShiftSaleHistoryHttpIntegrationTest`. El Excel se comprobó directamente en `MODELO NUEVO!B6:B8,B24:B26`, `PRESUPUESTO 2026!L5:L13,S9,S12` y `CALC METAS!C4:E7,O545:O547`.
- **Backend principal** con 106 aprobadas y cero fallidas. Incluye Competencia, reparto, cumplimiento, incentivos y recorrido HTTP de jornada. El 29/08 se verificaron seis pasos, publicación de ventas, porcentaje sin aprobación individual, cantidades de productos, incentivo y comparación histórica contrastada con SQL. También se verificaron factores con cobertura parcial, persistencia tras reinicio y la huella de agosto. Log en `backend/target/sr17-incremento2-backend.log` y resultados por clase en `backend/target/surefire-reports/`.
- **Angular dirigido** con 109 aprobadas en nueve archivos. Incluye HTTP y parser de Estadísticas, ausencia frente a cero confirmado, signos en SVG, exportación/proyección, Cumplimiento, incentivos y navegación de Rendimiento. Ejecución con `ng test --watch=false` y nueve filtros `--include`.
- **Meta anual** con una prueba HTTP adicional aprobada. Verifica que la venta máxima se exige al registrar una meta anual y se conserva con su precisión. Log en `backend/target/sr17-incremento2-meta-anual.log`.
- Las cifras, alcances y casos pendientes se recogen en la [matriz del incremento](SR17-FINAL-PLAN.md#incremento-2--seguimiento-de-ejecución). Solo se ejecutaron grupos de pruebas dirigidos. Las migraciones, los archivos de despliegue y los volúmenes existentes se preservaron.

Validación integral anterior, 29 de noviembre de 2026.
Estadísticas, Metas y Rendimiento comprobados contra backend real y PostgreSQL aislado.
Resultado consolidado: 2.065 pruebas backend, 651 Angular y 26 PWA/aislamiento aprobadas,
sin fallos pendientes. Véase «Validación integral final» al final para las ejecuciones,
correcciones y evidencias. Docker/PostgreSQL 16 e imágenes comprobados posteriormente:
véase «Cierre de pendientes Docker». El instalador se revisó, sin ejecutarlo.
Los apartados anteriores conservan el historial de incrementos y sus validaciones.

Entorno habitual de desarrollo: véase «Recuperación del entorno local» al final.
PostgreSQL operativo y Angular comprobado; backend bloqueado por el historial Flyway
antiguo de la base local. Se documenta también una colisión de Compose que sustituyó
por error el contenedor de PostgreSQL productivo, conservando su volumen.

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

## Recuperación del entorno local — 2026-11-29

### Estado y configuración exacta

- Docker Desktop: iniciar **`gas-station-db-dev`**, imagen `postgres:16-alpine`,
  volumen **`repo_postgres_dev_data`**, puerto host **5433** → PostgreSQL 5432.
  `pg_isready` confirma conexiones disponibles; contenedor saludable. Red aislada
  `gasstation-local-development`. No iniciar backend/frontend Docker para este flujo.
- IntelliJ, configuración existente **`GasStationApplication`**, JDK 21,
  clase `com.edu.unicauca.gasstation.backend.GasStationApplication`, perfil **`dev`**.
  Variables no secretas existentes:

  ```text
  SPRING_PROFILES_ACTIVE=dev
  SERVER_PORT=8080
  DB_URL=jdbc:postgresql://localhost:5433/gasstation_db_v2
  DB_USER=<usuario de la base antigua>
  JPA_DDL_AUTO=validate
  JPA_SHOW_SQL=true
  SWAGGER_PATH=/swagger-ui.html
  API_DOCS_PATH=/v3/api-docs
  JWT_EXPIRATION=86400000
  ```

  Conservar `DB_PASSWORD`, `JWT_SECRET` y credenciales admin actuales; no se cambiaron.
  `.env` no es cargado automáticamente por ejecutar una clase Java: usar las variables
  de esa configuración IntelliJ. Se añadió `JWT_EXPIRATION=86400000` al XML de la
  configuración existente en `.idea/workspace.xml` (archivo local ignorado).
  **No dar Run sobre los datos originales hasta resolver el bloqueo Flyway siguiente.**
- Angular, PowerShell desde `frontend`: **`npm.cmd start`**. Equivale a `npm start`
  y evita el bloqueo de `npm.ps1` por la política de ejecución, sin cambiarla.
  No fue necesario instalar paquetes. Arranque realmente comprobado mediante
  `npm.cmd start -- --host 127.0.0.1`: compilación correcta, watch activo y HTTP 200.
  Dirección comprobada: **http://127.0.0.1:4200/**. El proceso de verificación se
  detuvo tras comprobar su ruta/argumentos para liberar 4200 al PowerShell del usuario.
  Para el arranque habitual sin `--host`: **http://localhost:4200/**.
  Backend esperado **http://localhost:8080/**, Swagger **http://localhost:8080/swagger-ui.html**.
- No hay proxy Angular configurado ni hace falta: `prestart` genera `public/config.json`
  desde `.env`, protocolo/host vacíos y API 8080; el navegador toma su propio host.
  CORS por defecto permite **http://localhost:4200**, por lo que usar ese origen al
  ejecutar ambos servicios. Si se elige 127.0.0.1, configurar explícitamente
  `APP_CORS_ALLOWED_ORIGINS=http://localhost:4200,http://127.0.0.1:4200` en IntelliJ.
  Se verificó `/config.json`: `apiProtocol=""`, `apiHost=""`, `apiPort="8080"`.

### Respaldo e impacto de migraciones

El volumen contiene **dos bases**, sin confundirlas: `.env`/compose inicializan
`gasstation_db`, pero IntelliJ ya utiliza `gasstation_db_v2`.

- `gasstation_db`: 11 migraciones antiguas; sus V9–V11 no corresponden a las actuales.
- `gasstation_db_v2`: 42 entradas de historial, último conjunto versionado V40–V42
  con numeración antigua y seed repetible aplicado. Se conserva el usuario `admin`.
- Se hicieron `pg_dump -Fc` de ambas bases, se listaron con `pg_restore --list` y
  **se restauraron completamente con `--exit-on-error`** en PostgreSQL temporal
  `gasstation-dev-backup-check-20261129`, sin montar el volumen original allí.
  Verificados historial, tablas y usuario admin. La instancia verificadora quedó detenida.
- Copias persistentes, fuera de `target` y fuera de Git:
  **`.idea/dev-backups/20261129/dev-before-sr17.dump`** y
  **`.idea/dev-backups/20261129/dev-v2-before-sr17.dump`**, con listas, históricos y
  `SHA256.json`. SHA256 de la segunda:
  `A7BAB32C0152886E309576A720B1C4C39AB6302FFAD8F1971487E6E4A69C0551`.
  También se conservaron evidencias en `backend/target/dev-*`.
- `Flyway validate` del código actual **contra la copia restaurada**, usando
  `flyway/flyway:9.22.3`, confirmó diferencias de checksum V40, V41 y V42; V43–V51
  pendientes y seed repetible modificado. Evidencia `dev-v2-flyway-validation.log`.
  No se ejecutaron `migrate`, `repair`, `clean` ni modificaciones de esquema sobre
  las bases originales. El seed actual empieza eliminando/reinsertando datos de
  agosto de 2026 en cierres, estadísticas, jornadas, turnos y otras tablas; no es
  seguro permitir su repetición silenciosa sobre esta base.
- **Bloqueo backend real:** requiere reconciliar el historial antiguo en una copia,
  verificar los cambios de esquema equivalentes y definir cómo conservar los datos
  afectados por el seed antes de trasladarlo a la base habitual. No se falsearon
  checksums ni se deshabilitó la validación para aparentar un arranque correcto.
  Se verificaron PostgreSQL y Angular; no se declara backend local funcionando.

### Incidente de Compose y recuperación pendiente de autorización

**Error de procedimiento:** se ejecutó
`docker compose -p repo -f docker-compose.yml up -d --no-deps --no-build db`.
Aunque se limitó a `db`, Docker identificó el contenedor antiguo **`gs-old-db-prod`**
por las etiquetas compartidas `project=repo, service=db` y lo **recreó** como
`gas-station-db-dev`. Esto incumplió la instrucción de no intervenir producción.
El volumen **`repo_postgres_prod_data` se conserva**, no se montó en el nuevo
contenedor y no se ejecutaron consultas o migraciones sobre él. El contenedor
productivo original ya no existe: **no se oculta ni se declara recuperado**.

Para contener el incidente, el contenedor nuevo de desarrollo se conectó a una red
propia y se desconectó de `repo_default`, evitando que el alias `db` redirigiera
conexiones productivas a desarrollo. Los contenedores backend/frontend productivos
no se modificaron y siguen reiniciándose por sus fallos previamente documentados.
No se tocaron `repo-main_postgres_prod_data`, `repo_backend_backups` ni
`repo-main_backend_backups`. No hubo reconstrucción de imágenes, suites ni instalador.

**No volver a usar `-p repo ... up db`: persiste la colisión de proyecto/servicio.**
Para desarrollo basta iniciar el contenedor existente desde Docker Desktop.
Restaurar la disponibilidad productiva exige autorización expresa para recrear
`gs-old-db-prod` con `postgres:16-alpine`, su volumen `repo_postgres_prod_data`,
red `repo_default`/alias `db`, sin puertos publicados y conservando credenciales.
No se hizo automáticamente porque volvería a intervenir producción en contra de
la restricción del usuario. Antes de futuras ejecuciones Compose debe separarse
su identidad de proyecto; el compose y el instalador no fueron modificados aquí.
