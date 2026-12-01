# Guion y Checklist de Validación E2E con el Cliente — EDS Bellavista (`SR-13` / `SCRUM-123`)

Este documento sirve como guía estructurada para ejecutar y registrar la sesión de validación extremo a extremo (E2E / UAT) con la administración de la **EDS Primax Bellavista**, complementando la suite automatizada en Playwright (`frontend/e2e/`).

---

## 1. Datos de la sesión

| Campo | Detalle |
| :--- | :--- |
| **Sistema / Versión** | EDS Bellavista — PWA Gestión Operativa y Administrativa (`main`) |
| **Fecha de sesión** | `____ / ____ / 2026` |
| **Participante cliente** | Administración EDS Bellavista |
| **Facilitador equipo** | Equipo de Ingeniería EDS Bellavista |
| **Entorno validado** | `http://localhost:4200` (o URL LAN de la estación) · Perfil `dev` / datos operativos de agosto 2026 |

---

## 2. Cobertura automatizada (Playwright)

Antes de la sesión con el cliente, ejecutar la suite automatizada contra el entorno completo (`db` + `backend:8080` + `frontend:4200`):

```bash
cd frontend
npx playwright install chromium
npm run test:e2e
```

| Spec automatizado | Flujo cubierto | Resultado esperado |
| :--- | :--- | :--- |
| `e2e/01-journal-closing.spec.ts` | Guardia de autenticación → Login real → Observación operativa → Cierre de jornada (Paso 6) → Bloqueo en solo lectura (Pasos y pantalla de cierre) | Pasa en verde sin errores de consola |
| `e2e/02-journal-step-reset.spec.ts` | Login → Paso 4 (`Consolidado y saldo en caja`) en jornada abierta → Guardado persistente de saldo Dominus → Botón **Restablecer** con confirmación → Limpieza verificada tras recarga | Pasa en verde sin errores de consola |
| `e2e/03-incentives-rules-and-calculation.spec.ts` | Login → Módulo **Incentivos** (`Aditivos`) → Creación de regla futura y verificación en historial → Cambio a pestaña **Cálculo del mes** y consulta del mes semilla (`2026-08`) | Pasa en verde sin errores `5xx` ni excepciones |

---

## 3. Guion de validación presencial / remota con el cliente

### Bloque A · Acceso, seguridad y personalización visual
- [ ] **A1. Inicio de sesión:** Intentar abrir `/jornada` sin sesión (debe redirigir a `/login`). Iniciar sesión con las credenciales del administrador y confirmar ingreso al inicio.
- [ ] **A2. Cambio de contraseña (opcional / validación de acceso):** Confirmar que el menú de sesión muestra la opción de cambiar contraseña y cierre de sesión.
- [ ] **A3. Paleta de colores operativa (`Configuración › Parámetros › Colores`):** Verificar colores asignados a combustibles (`Motor`, `Diésel`, `Extra`, `Max Pro`), turnos y vendedores; comprobar contraste y legibilidad en pantalla/tablet.

### Bloque B · Ciclo operativo de la Jornada diaria (Pasos 1 a 6)
- [ ] **B1. Paso 1 — Personal del día (`/jornada/personal`):** Verificar la malla cargada para la fecha operativa, registrar una novedad de prueba (reemplazo o cambio de turno) si aplica y pulsar **Confirmar personal del día**.
- [ ] **B2. Paso 2 — Cierre por vendedor (`/jornada/vendedores`):** Digitar ventas de combustible, efectivo, Credibanco, QR, redenciones y al menos un producto de canasta/aditivo. Verificar cálculo automático de **Total entregado**, **Descuadre** (`Cuadra` / `Sobra` / `Falta`), notas en celda (clic derecho / esquina) y guardado.
- [ ] **B3. Botón Restablecer en jornada abierta:** En una fecha abierta de prueba, modificar campos del Paso 2 o del saldo acumulado Dominus en el Paso 4, pulsar **Restablecer**, confirmar en el diálogo y verificar que los campos quedan limpios y el paso regresa a `Pendiente`.
- [ ] **B4. Paso 3 — Medios electrónicos (`/jornada/electronicos`):** Validar totales de Credibanco, comisión vigente (`2,65 %`), QR Redeban y Puntos Colombia; completar Paso 3.
- [ ] **B5. Paso 4 — Consolidado y saldo en caja (`/jornada/caja`):** Digitar el saldo acumulado de Dominus, validar diferencia contra saldo de planilla, revisar fondo de ahorro y gastos del día, y completar Paso 4 (opcional: adjuntar PDF Dominus y descargar PDF consolidado).
- [ ] **B6. Paso 5 — Tanques e inventario (`/jornada/inventario`):** Digitar alturas con vara (cm) de los tanques, comprobar cálculo de galones, tabla de variación contra tolerancia y días de autonomía; revisar pestaña de lubricantes/aditivos y completar Paso 5.
- [ ] **B7. Paso 6 — Cierre y bloqueo solo lectura (`/jornada/cierre`):** Registrar observación operativa, revisar el resumen de los 5 pasos, pulsar **Cerrar jornada** y confirmar. Comprobar que:
  - El estado cambia a **Cerrada** y aparece el aviso de solo lectura.
  - Los botones de guardado y restablecimiento quedan deshabilitados en todos los pasos.
  - En `/jornada/cerrada` funcionan las vistas de **Rendimiento**, **Control de inventario** y la descarga **Ver la jornada completa (.xlsx)**.

### Bloque C · Actualización post-cierre, Incentivos y Reportes
- [ ] **C1. Fondo de ahorro (`/jornada/caja` / movimientos):** Confirmar que al cerrar la jornada se registra automáticamente el aporte diario vigente (`$250.000`).
- [ ] **C2. Incentivos por aditivos (`/resultados/incentivos`):**
  - Pestaña **Aditivos:** revisar valores vigentes por unidad, expandir el historial de un aditivo y validar creación de una nueva regla futura.
  - Pestaña **Cálculo del mes:** consultar el mes operativo y confirmar totales por vendedor y acumulado.
- [ ] **C3. Descargas diarias y reportes (`/jornada/cierre` y `/resultados/rendimiento`):** Descargar y abrir en Excel:
  - `PLANILLA VENTAS (.xlsx)`
  - `LUBRICANTES Y VARIOS (.xlsx)`
  - `VARIACIÓN (.xlsx)`
  - `COMPLEMENTO DOMINUS (.xlsx)`
- [ ] **C4. Historial y estadísticas (`/historial`, `/resultados/variacion`, `/resultados/estadisticas`):** Consultar jornadas cerradas de agosto 2026 y comprobar coherencia con las planillas de la estación.

---

## 4. Registro de hallazgos y aprobación

| # | Bloque / Pantalla | Observación o ajuste reportado | Severidad (Alta / Media / Baja) | Acción acordada |
| :-: | :--- | :--- | :-: | :--- |
| 1 | | | | |
| 2 | | | | |
| 3 | | | | |

- **Veredicto de validación E2E:** `[ ] Aprobado` · `[ ] Aprobado con observaciones menores` · `[ ] Requiere ajustes previos`
- **Observaciones generales del cliente:**

  > _____________________________________________________________________________________

- **Firma / confirmación Administración EDS Bellavista:** _______________________________
- **Firma / confirmación Equipo EDS Bellavista:** ______________________________________
