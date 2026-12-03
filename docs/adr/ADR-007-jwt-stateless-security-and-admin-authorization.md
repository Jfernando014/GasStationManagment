# ADR-007: Seguridad JWT stateless, bloqueo temporal y autorización por módulo

- **Estado:** Aceptado
- **Fecha:** 2026-10-16 (actualizado con guardias por módulo en 2026-12-02)
- **Módulos afectados:** `security`, `sales`, `inventory`, `shifts`, `workers`, `incentives`, `reports`, `statistics`, `competition`, `appearance`, `backup`, `frontend/src/core/`

## Contexto

El sistema administra información financiera sensible de la estación de servicio (cierres de efectivo, saldos en caja, fondo de ahorro, gastos administrativos, respaldos completos de base de datos y nómina/horas extra). Además, se accede tanto desde el PC principal (`http://localhost:81/`) como desde tablets en la red Wi-Fi local de la estación (`http://<IP-LAN>:81/`).

Se necesita un esquema de autenticación simple de operar sin servidores externos de identidad, resistente a intentos de fuerza bruta y con protección explícita de cada endpoint administrativo.

## Decisión

Implementar seguridad **stateless basada en JSON Web Tokens (JWT)** sobre **Spring Security** con defensa en profundidad:

1. **Autenticación JWT y contraseñas seguras (`security`):**
   - `AuthController` y `AuthService` emiten tokens firmados HMAC-SHA (`JwtService`) con secreto y tiempo de expiración inyectados por variables de entorno (`JWT_SECRET`, `JWT_EXPIRATION`).
   - Las contraseñas se almacenan exclusivamente con hash **BCrypt**. En el primer arranque, `AdminInitializer` verifica la tabla `users` y aprovisiona la cuenta administrativa inicial desde `ADMIN_USERNAME` / `ADMIN_PASSWORD` únicamente si no existe.
   - `JwtAuthenticationFilter` valida el encabezado `Authorization: Bearer <token>` en cada solicitud sin mantener sesiones HTTP en servidor (`SessionCreationPolicy.STATELESS`).
2. **Bloqueo temporal contra fuerza bruta (`HU-1`):**
   - Tras **5 intentos fallidos consecutivos**, `AuthService` bloquea temporalmente la cuenta y responde con `AccountLockedException` / `AccountLockedResponse`, informando el estado en la pantalla de login.
3. **Autorización administrativa explícita en controladores:**
   - Además de la protección global en `SecurityConfig`, los módulos críticos verifican explícitamente autoridad `ADMIN` en sus controladores (`SalesAdminAuthorization`, `CompetitionAdminAuthorization`, `ReportAdminAuthorization`, `SellerPerformanceController.requireAdmin`, y validación en `BackupController`).
4. **CORS parametrizable para red LAN:**
   - `APP_CORS_ALLOWED_ORIGINS` permite definir por entorno los orígenes exactos de desarrollo (`http://localhost:4200`) y producción/LAN sin abrir `*` con credenciales.
5. **Protección en el frontend:**
   - `authGuard` bloquea rutas protegidas si no hay sesión válida y el interceptor HTTP adjunta el token JWT y redirige a `/login` ante respuestas `401`.

## Alternativas descartadas

- **Servidor de identidad externo (Keycloak / OAuth2 separado):** descartado para el despliegue local de una sola estación porque agrega un contenedor pesado adicional y complejidad innecesaria para un único rol operativo (`ADMIN`).
- **Sesiones HTTP con cookies en memoria del servidor:** descartadas para mantener el API REST stateless y simplificar el consumo desde clientes SPA/PWA y pruebas automatizadas.

## Consecuencias

### Positivas
- Despliegue autónomo con cero dependencias de servicios externos de autenticación.
- Protección uniforme contra accesos no autorizados, ataques de fuerza bruta y cambios accidentales por usuarios sin rol `ADMIN`.
- Fácil integración en pruebas de integración (`FullBackendIntegrationTestBase`) y Playwright E2E.

### Negativas / compromisos
- Un JWT emitido sigue siendo válido hasta su expiración salvo rotación de clave o cierre de sesión en cliente (por eso en restauración de respaldo el frontend cierra la sesión de inmediato).
- El administrador debe configurar un `JWT_SECRET` propio y cambiar la contraseña inicial en producción.

## Trazabilidad en el código

- Módulo `security`: `SecurityConfig.java`, `JwtAuthenticationFilter.java`, `JwtService.java`, `AuthService.java`, `AdminInitializer.java`, `AccountLockedException.java`
- Verificaciones por módulo: `SalesAdminAuthorization.java`, `CompetitionAdminAuthorization.java`, `ReportAdminAuthorization.java`, `SellerPerformanceController.java`
- Pruebas de seguridad: `backend/src/test/java/.../integration/SecurityAndAppearanceIntegrationTest.java`
- Frontend: `frontend/src/core/guards/auth.guard.ts` e interceptores de autenticación
