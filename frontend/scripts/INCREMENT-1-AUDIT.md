# Incremento 1: auditoría local de SCRUM-84 / SCRUM-108

Fecha: 2026-11-19. Rama: `fix/own-sprints-technical-debt`.
`HEAD` y `main`: `2e9ff1cf07398a06ac3543fc528544b8b3fd1e20`.
Node 24.14.0, Angular core 21.2.25, Angular build 21.2.26, Vitest 4.1.11.

## Resultado actual: correcciones implementadas y verificadas

Se aplicaron las correcciones autorizadas después del diagnóstico:

- `frontend/angular.json`: `providersFile: 'src/test-setup.ts'` en el target de pruebas.
- `frontend/src/test-setup.ts`: se conserva la URL de pruebas y se exporta `[]`.
- `frontend/tsconfig.spec.json`: se incluye explícitamente `src/test-setup.ts`.
- `frontend/src/core/config/app-config.service.spec.ts`: seis pruebas runtime con
  fetch simulado, incluida resolución de host LAN, HTTPS y puertos configurables;
  cada prueba restaura los globals y la base API anterior.
- `frontend/src/atomic-design/templates/dashboard-layout/dashboard-layout.component.css`:
  dos reglas móviles para colocar las acciones en otra fila. La clase de layout se
  comparte con otras rutas, por lo que se exige además el enlace activo de
  Estadísticas mediante `:has(a[href="/resultados/estadisticas"][aria-current="page"])`.
  Las reglas solo se aplican por debajo de 768 px y no alteran las demás vistas.
- `frontend/scripts/statistics.visual.mjs`: la comprobación de colisión pasa a ser
  una aserción; se registra también la comprobación de cabecera de escritorio.

No se modificaron AppConfigService, api-base, servicios HTTP, expectativas de las
pruebas existentes, CORS, configuración runtime productiva ni Docker. No se
accedió al backend real ni a PostgreSQL. Se conservan los cambios de aislamiento
visual, docs/references y la rama de trabajo. No hubo commit, push ni merge.

| Comprobación final | Resultado |
| --- | --- |
| Angular completo | **447/447**: 441 existentes y 6 nuevas; cero fallos y sin advertencia del setup |
| Aislamiento visual | **21/21** |
| SCRUM-84 | Correcto: 18 capturas de interfaz, PNG 1800×640 y PPTX con 4 diapositivas |
| SCRUM-108 Cumplimiento | Correcto: 9 capturas |
| SCRUM-108 Rendimiento | Correcto: 22 capturas, escritorio y móvil |
| Cabecera Estadísticas | Sin colisión a 1600×1200 ni en las cuatro pestañas a 390×844; capturas inspeccionadas |
| Lint | Correcto |
| Build productivo sin descarga de fuentes | Correcto, con advertencias de budgets y CommonJS |
| PWA sobre ese build | **5/5** |
| `git diff --check` y sintaxis del script | Correctos |
| Red de pruebas Angular | Sin intentos TCP/fetch absoluto en el registro separado del guard |
| Red de recorridos visuales | Cero violaciones de aislamiento y cero excepciones en los tres informes |

Limitación del build: se ejecutó `npm.cmd run build` con un guard que bloquea
conexiones. El inlining existente de Google Fonts intentó abrir una conexión HTTPS;
se bloqueó antes de llegar a la red. El stack identifica
`@angular/build/src/utils/index-file/inline-fonts.js`. No fue una llamada a una API.
Después se ejecutó el target de producción mediante Architect con el único override
temporal `optimization: { scripts: true, styles: true, fonts: false }` y el mismo
guard. No se modificó la configuración de producción para hacerlo pasar. El build
habitual sigue necesitando acceso a Google Fonts; no se valida como build offline
sin ese override. Se mantienen los límites de tamaño existentes: inicial 579,68 kB
y CSS de dashboard 5,99 kB superan sus umbrales de aviso; no hay errores de budget.
Las advertencias CommonJS incluyen jszip y pako. No se ampliaron los presupuestos.

Las descargas diarias de Rendimiento continúan comprobándose con fixtures 404;
el PNG y el PPTX de Estadísticas sí se descargaron y comprobaron como archivos.
No se ha probado integración real entre dispositivos de la LAN: la resolución
dinámica se verifica mediante pruebas simuladas, sin alterar su implementación.

Evidencia final fuera del repositorio:
`C:/Users/NICOLA~1/AppData/Local/Temp/increment1-validation-20261119-161821/`

- `angular-tests-final.json` y `.log`: suite final completa.
- `lint.log`, `build.log` (intento bloqueado), `build-offline.log`, `pwa.log`.
- `statistics/results.json`: `desktopLayout.headerTextOverlapsActions: false` y
  las cuatro entradas de `mobileLayouts` también falsas; capturas y exportaciones.
- `compliance/results.json`, `performance/results.json`: recorridos completos.
- `unit-guard/no-network.cjs`: bloqueo de red de la suite final, sin registro de intentos.
- `offline-build.mjs`: ejecución temporal de Architect sin inlining de fuentes.

El resto del documento conserva los resultados del diagnóstico anterior. Las
referencias a correcciones pendientes o fuentes aún intactas describen esa fase,
antes de la implementación y validación documentadas arriba.

## Alcance y aislamiento del diagnóstico previo

Solo se modificaron archivos de `frontend/scripts`. No se modificaron fuentes
Angular, configuración productiva, backend, PostgreSQL ni `docs/references`.
No se ejecutaron commit, push, merge, rebase ni cambios de rama.

Frontend de desarrollo servido en `127.0.0.1:4201`, sin HMR ni live reload,
iniciado directamente con `ng serve`, sin ejecutar `prestart` ni generar un
`public/config.json` a partir del `.env`.

Los tres recorridos instalan Fetch/CDP antes de navegar. Simulan `config.json`
con `http://visual-api.invalid:8080`, responden a todas las APIs previstas con
fixtures, bloquean las demás y pausan/cierran workers y frames secundarios.
Las fuentes/CDNs del prototipo y el script de antivirus inyectado por el entorno
reciben respuestas vacías locales. No se descargó ni ejecutó su contenido remoto.
Los informes finales contienen cero violaciones de aislamiento y cero excepciones.

La suite Angular se ejecutó con un preload temporal heredado por sus procesos que
bloquea conexiones TCP y fetch HTTP absoluto. No se registró ningún intento TCP
o fetch absoluto. Se reutilizaron las dependencias instaladas, sin instalar paquetes.

## Recorridos visuales

| Recorrido | Resultado | Evidencia |
| --- | --- | --- |
| SCRUM-84 Estadísticas | Completado funcionalmente, con defecto visual móvil pendiente | 18 capturas de interfaz, PNG exportado 1800×640, PPTX con 4 diapositivas; 40 solicitudes interceptadas, incluidos preflight |
| SCRUM-108 Cumplimiento | Correcto dentro del recorrido de escritorio | 9 capturas, incluida referencia original; disponible, parcial, sin meta, sin datos, pendiente, error, búsqueda y pestaña Metas; 20 solicitudes interceptadas |
| SCRUM-108 Rendimiento | Correcto en escritorio y móvil | 22 capturas, incluidas 2 originales; comparación con estación, ajuste, factores ausentes, estados de disponibilidad/error, visor, fecha independiente de descargas, menú y regreso a jornada; 46 solicitudes interceptadas |

Estadísticas comprobó cuatro pestañas, escenarios A/B, simulación de precio y costo,
formularios de estación/observación, estados vacíos/no disponibles, visor de
barras/líneas, exportaciones y desplazamiento móvil sin desbordamiento global.
El PPTX se abrió como OOXML y se contaron sus cuatro diapositivas; no se comprobó
su renderizado en PowerPoint/LibreOffice. Las descargas diarias de Rendimiento
usan fixtures 404: se verificaron ambos endpoints y su manejo de errores, no la
obtención de un XLSX exitoso.

Defecto visual concreto: en Estadísticas a 390×844, las acciones de la cabecera
(alertas, Seguridad y Cerrar sesión) se superponen al texto «Resultados /
Estadísticas». Se observa en las cuatro pestañas móviles y se registra como
`headerTextOverlapsActions: true` en `statistics-final/results.json`.
La prueba anterior de anchura del viewport no detectaba esta colisión de texto.
Rendimiento distribuye esas acciones en otra fila y pasa su comprobación de cabecera.
No se observaron otros defectos concretos en las capturas revisadas.

Correcciones menores de scripts realizadas durante esta auditoría:

- Token JWT ficticio con `exp` en Estadísticas, compatible con el guard vigente.
- Fixture de trabajadores corregido a `/api/workers`.
- Fixture GET de `/api/v1/sales/vendor-closes` para entrar y volver a jornada cerrada.
- Lecturas locales de manifiesto/iconos permitidas por ruta exacta cuando Chrome
  las clasifica como `Other`.
- Respuesta vacía a la ruta concreta del script Kaspersky inyectado por el entorno;
  otros recursos de ese host continúan bloqueados.
- Medición de colisión entre texto de breadcrumb y botones, guardada en el informe
  de Estadísticas y emitida como advertencia visual.

Pruebas de aislamiento: **21/21**, incluidas dos regresiones nuevas de recursos
locales e inyección del entorno. Pruebas PWA: **5/5** sobre el build productivo
existente. Comprobaciones de sintaxis de scripts y `git diff --check`: correctas.
No se repitieron lint/build de Angular: no hubo cambios en sus fuentes y los
resultados correctos previos forman parte del punto de partida de esta auditoría.

## Angular: causas raíz y comparación con main

El total inicial de 109 fallos no es estable. La reproducción con el mismo código
mostró los siguientes resultados:

| Ejecución | Aprobadas | Fallidas | URL visible | TestBed como primer error |
| --- | ---: | ---: | ---: | ---: |
| Rama actual, sin corrección | 330 | 111 | 7 | 104 |
| Copia limpia de main, sin corrección | 333 | 108 | 14 | 94 |
| main + reinicio diagnóstico de TestBed antes de cada prueba | 351 | 90 | 90 | 0 |
| main + inicialización de API mediante `providersFile` | 441 | 0 | 0 | 0 |

La copia se obtuvo con `git archive main frontend` en un directorio temporal.
Su `node_modules` apunta a las mismas dependencias instaladas. Las fuentes y
configuraciones Angular de la rama coinciden con main. Los cambios actuales de
aislamiento visual no participan en el descubrimiento de pruebas Angular.

### URL sin :8080: 90 pruebas, 18 archivos

`src/test-setup.ts` sí llama a `setApiBaseUrl('http://localhost:8080')`, pero la
carga de setup y los servicios compilados terminan usando instancias diferentes
del módulo `api-base` en este runner Windows. El builder conserva rutas de setup
con barras invertidas en su mapa; Vite solicita rutas normalizadas. Al no resolver
el setup como su entrada compilada, se carga su fuente y se pierde el estado
compartido con los bundles de las pruebas.

Los servicios conservan por ello la base inicial de `api-base.ts`,
`window.location.protocol + '//' + window.location.hostname`: `http://localhost`.
Las expectativas HTTP con `http://localhost:8080` son coherentes con el setup
de pruebas deseado. No corresponde cambiar el fallback productivo para satisfacerlas.

| Archivo relativo a frontend/src | Pruebas directamente afectadas |
| --- | ---: |
| core/services/auth.service.spec.ts | 1 |
| core/services/autonomy-thresholds.service.spec.ts | 2 |
| core/services/backup.service.spec.ts | 3 |
| core/services/cash-balance-step4.service.spec.ts | 4 |
| core/services/daily-download.service.spec.ts | 4 |
| core/services/electronic-payments.service.spec.ts | 5 |
| core/services/inventory-alerts.service.spec.ts | 5 |
| core/services/inventory-home.service.spec.ts | 2 |
| core/services/journal.service.spec.ts | 4 |
| core/services/monthly-reconciliation.service.spec.ts | 2 |
| core/services/product-stock.service.spec.ts | 4 |
| core/services/products.service.spec.ts | 4 |
| core/services/sales-targets.service.spec.ts | 7 |
| core/services/seller-performance.service.spec.ts | 9 |
| core/services/statistics-http.spec.ts | 11 |
| core/services/tank-measurements.service.spec.ts | 3 |
| core/services/worker-performance.service.spec.ts | 3 |
| features/sales/pages/electronic-payments-step3/electronic-payments-step3.component.spec.ts | 17 |
| Total | 90 |

### TestBed: contaminación en cascada

Tras fallar `expectOne`, queda una solicitud pendiente y el `afterEach` local
falla en `http.verify()`. En el runner instalado, el fallo del hook de la suite
interrumpe la ejecución antes del hook de limpieza del padre. El módulo queda
instanciado y los siguientes `configureTestingModule` fallan. El builder usa
`isolate: false` por defecto, por lo que también pueden afectarse otros archivos
que comparten worker. La planificación cambia los conteos de una ejecución a otra.

En la rama, los 104 errores TestBed consistieron en 83 pruebas que realmente
tenían el problema de URL y 21 pruebas adicionales contaminadas. En main, fueron
76 pruebas de URL enmascaradas y 18 adicionales. No son 104/94 defectos productivos
independientes. No se conserva el log de la ejecución original de 109, por lo que
no se atribuye una distribución histórica exacta inventada.

La corrección diagnóstica mediante `providersFile` pasó las 441 pruebas sin añadir
reinicios de TestBed ni alterar servicios, expectativas o reglas de negocio.

## Runtime, config.json y expectativas

- `AppConfigService.load()` obtiene `config.json` con `cache: 'no-store'`. Usa los
  campos de texto `apiProtocol`, `apiHost`, `apiPort`; elimina espacios.
- Protocolo/host vacíos se deducen de `window.location`. Puerto vacío significa
  puerto implícito del protocolo: no conserva el puerto del frontend ni inventa 8080.
- Configuración no disponible, HTTP no exitoso o JSON no válido usa ese fallback.
- `generate-config.mjs` toma `API_PORT`, después `SERVER_PORT`, después cadena vacía.
  `public/config.json` está ignorado y se genera mediante prestart/prebuild.
- El entrypoint de Nginx genera el archivo desde la plantilla; Compose proporciona
  `API_PORT=${SERVER_PORT}`. Nginx marca `/config.json` con `no-store` y no contiene
  proxy de API. La configuración de despliegue debe proporcionar el puerto previsto.
- El service worker no cachea config.json ni APIs. El aislamiento visual reemplaza
  config.json antes de cargar Angular y no depende del archivo generado ni del `.env`.
- Las pruebas ordinarias no arrancan `appConfig` como una aplicación real. El
  inicializador runtime no es la causa de las URLs incorrectas observadas.
- Se ejecutaron seis pruebas de contrato adicionales, únicamente en scripts de la
  copia temporal y con fetch simulado: origen explícito y trim/no-store, host local
  con puerto configurado, puerto vacío, HTTP no exitoso, fetch rechazado y JSON
  inválido. **6/6 aprobadas**.

## Corrección mínima propuesta: pendiente, no aplicada en la rama

1. `frontend/angular.json`: en `architect.test.options`, sustituir
   `setupFiles: ['src/test-setup.ts']` por `providersFile: 'src/test-setup.ts'`.
2. `frontend/src/test-setup.ts`: conservar el import y `setApiBaseUrl` actuales y
   añadir `export default [];`. Así la inicialización entra en el mismo grafo
   compilado que las pruebas, mediante una opción soportada por el builder.
3. `frontend/tsconfig.spec.json`: incluir explícitamente `src/test-setup.ts` para
   que el compilador compruebe el archivo y desaparezca la advertencia de setup.
4. `frontend/src/core/config/app-config.service.spec.ts` (nuevo): trasladar los
   seis casos runtime con fetch simulado como cobertura permanente.
5. `frontend/src/atomic-design/templates/dashboard-layout/dashboard-layout.component.css`:
   extender a Estadísticas el patrón móvil ya usado por Rendimiento: cabecera con
   `flex-wrap: wrap` y acciones con `flex-basis: 100%`, alineación final y separación.
   Verificar a 390 px antes de dar por corregido el defecto; no se aplicó ese CSS.

Los dos primeros archivos bastan para la corrección funcional del entorno; el
tercero completa su tipado. El cuarto conserva la cobertura runtime verificada.
El quinto corrige el defecto visual observado. No se requieren cambios en
`api-base.ts`, `app-config.service.ts`, servicios HTTP, expectativas de 18 specs,
`vitest.config.ts`, config.json generado, backend o bases de datos.

Después: ejecutar Angular completo esperando 441 pruebas existentes más los casos
runtime, aislamiento 21/21, los tres recorridos con salidas nuevas, lint, build y
PWA 5/5 sobre ese build. Convertir la advertencia de colisión de Estadísticas en
una aserción después de corregir el CSS. Revisar el diff y seleccionar explícitamente
los archivos del incremento, conservando `docs/references` y todos los cambios
previos. Dejar preparado para revisión; no ejecutar commit ni operaciones remotas.

## Evidencia local

Directorio fuera del repositorio:
`C:/Users/NICOLA~1/AppData/Local/Temp/increment1-audit-20261119-154059/`

- `statistics-final/`: capturas, PNG exportado, PPTX y `results.json` con medidas móviles.
- `compliance-fixed/`, `performance-fixed/`: capturas y `results.json`.
- `statistics-fixed-contact.png`, `compliance-fixed-contact.png`,
  `performance-fixed-contact.png`: mosaicos inspeccionados visualmente.
- `branch-tests.json`, `main-tests.json`: informes originales completos.
- `main-reset-tests.json`: las 90 pruebas de URL separadas de la cascada TestBed.
- `main-provider-tests.json`: 441/441 con la corrección diagnóstica compilada.
- `runtime-tests.json`: 6/6 casos runtime.
- `main/frontend/scripts/audit-*`: scripts/configuraciones temporales de diagnóstico.
- `no-network.cjs`: guard de red empleado en las pruebas Angular.

Las primeras ejecuciones fallidas se conservaron en directorios separados; no se
mezclaron sus capturas ni descargas con los resultados finales.
