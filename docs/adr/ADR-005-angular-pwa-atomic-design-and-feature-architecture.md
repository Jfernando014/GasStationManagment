# ADR-005: Frontend Angular 21 PWA con Atomic Design y módulos por dominio

- **Estado:** Aceptado
- **Fecha:** 2026-10-15 (actualizado con tema editable `SR-09` y configuración en arranque en 2026-12-02)
- **Módulos afectados:** `frontend/src/atomic-design/`, `frontend/src/features/`, `frontend/src/core/`, `frontend/src/shared/`, `backend/appearance`

## Contexto

La interfaz del sistema debe servir simultáneamente al computador de escritorio de la oficina (donde el administrador digita la Planilla 289, revisa estadísticas y descarga Excel/PDF/PPTX) y a una tablet o teléfono en pista (para medir los 6 tanques subterráneos con vara o revisar el turno del día sin instalar software nativo separado por sistema operativo).

Además, los seis desarrolladores necesitan reutilizar patrones visuales homogéneos (cabeceras, barras de navegación, stepper de 6 pasos, modales de confirmación, descargas diarias) sin que cada pantalla reimplemente estilos o servicios transversales.

## Decisión

Construir el frontend con **Angular 21 (componentes standalone, Signals y detección `OnPush`)** bajo una arquitectura híbrida **Atomic Design + Feature Modules**, desplegado como **Progressive Web App (PWA)**:

1. **Separación de responsabilidades en `frontend/src/`:**
   - `atomic-design/`: sistema de diseño y componentes reutilizables (`atoms`, `molecules`, `organisms`, `templates`, `pages`), incluyendo `DashboardLayoutComponent`, `JournalStepperComponent`, `DailyDownloadsComponent` y `DominusComplementComponent`.
   - `features/`: **13 módulos funcionales** cargados bajo demanda (`loadComponent` en `app.routes.ts`): `annual-goals`, `configuration`, `expenses`, `fuel-profit`, `incentives`, `inventory`, `overtime`, `performance`, `sales`, `shifts`, `statistics`, `variation` y `workers`.
   - `core/`: servicios singleton de API, configuración dinámica (`AppConfigService`), `authGuard`, `unsavedStepChangesGuard` e interceptores JWT.
   - `shared/`: helpers puros, modelos/DTOs y utilidades de descarga/PDF.
2. **PWA instalable segura (`ngsw-config.json` + `manifest.webmanifest`):**
   - El Service Worker precarga únicamente el *app shell* (`/index.html`, `/*.css`, `/*.js`, manifiesto e íconos) para apertura instantánea en PC y tablet.
   - `dataGroups` permanece vacío y `navigationUrls` excluye explícitamente `!/api` y `!/api/**`, evitando cachear respuestas financieras o tokens de sesión en el navegador.
3. **Configuración de endpoint sin recompilar (`config.json`):**
   - En desarrollo `scripts/generate-config.mjs` y en producción los scripts en `frontend/docker-entrypoint.d/*.sh` (con `eol=lf` fijado en `.gitattributes`) inyectan la URL del API según la IP LAN de la estación.
4. **Personalización visual persistida (`appearance`, `SR-09`):**
   - Los colores de combustibles, familias de turnos y vendedores se almacenan en `ui_color_setting` (`V48`) y se aplican como variables CSS globales, con contraste WCAG validado en backend y frontend.

## Alternativas descartadas

- **Aplicación móvil nativa separada (Android/iOS) + web de oficina:** descartada por duplicar el esfuerzo de desarrollo, pruebas y despliegue para una sola estación.
- **Cachear respuestas de `/api/**` en el Service Worker:** descartado porque servir datos obsoletos de saldos, cierres o inventario en una estación de servicio introduce riesgo financiero directo.

## Consecuencias

### Positivas
- Una sola base de código instalable como app de escritorio (Chrome, Brave, Edge) y móvil/tablet (Android, iPadOS/iOS).
- Carga rápida inicial gracias al lazy-loading por ruta y `app-shell` en caché.
- Coherencia visual uniforme entre todas las vistas, responsive de escritorio a móvil (`390px`).

### Negativas / compromisos
- Requiere mantener actualizada la verificación de manifiesto y Service Worker (`npm run test:pwa`) ante cambios de build.
- Las políticas de caché agresivo en navegadores exigen cuidado al publicar nuevas versiones del bundle en producción.

## Trazabilidad en el código

- Rutas lazy-loaded y guardias: `frontend/src/app/app.routes.ts`
- Configuración PWA: `frontend/ngsw-config.json`, `frontend/public/manifest.webmanifest`, `frontend/scripts/pwa.spec.mjs`
- Configuración dinámica de entorno: `frontend/scripts/generate-config.mjs`, `frontend/src/core/config/app-config.service.ts`, `.gitattributes`
- Personalización de colores: `backend/src/main/java/.../appearance/` y `frontend/src/features/configuration/pages/colors-tab/`
