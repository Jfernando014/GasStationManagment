# ADR-004: Respaldo y restauración segura de PostgreSQL sin socket de Docker

- **Estado:** Aceptado
- **Fecha:** 2026-11-15
- **Módulos afectados:** `backup`, `security`, infraestructura Docker (`backend/Dockerfile`, `docker-compose.prod.yml`)

## Contexto

La estación de servicio opera con base de datos local en el computador de la oficina. El administrador necesita poder descargar copias de seguridad completas con un clic y, ante fallos de equipo o errores graves, restaurar un respaldo anterior desde la interfaz web (**Configuración › Respaldos**).

Montar el socket de Docker (`/var/run/docker.sock`) dentro del contenedor del backend para invocar comandos en el contenedor de PostgreSQL representaría un riesgo severo de escalada de privilegios en el host. Además, una restauración parcial o fallida podría dejar la base corrupta o borrar el propio historial de auditoría de respaldos.

## Decisión

Implementar el módulo autónomo `backup` comunicándose directamente con el servidor PostgreSQL mediante las herramientas oficiales cliente (`pg_dump` y `pg_restore` de `postgresql16-client` instaladas en la imagen del backend), sin acceso al socket de Docker:

1. **Formato nativo comprimido:** `pg_dump --format=custom --compress=9 --no-owner --no-privileges`, validando la cabecera binaria `PGDMP` antes de entregar el archivo al usuario.
2. **Preservación de auditoría local:** la tabla `backup_audit` y su secuencia `backup_audit_id_seq` se excluyen tanto en la exportación como mediante un TOC filtrado (`pg_restore --list` + `--use-list`) durante la importación, evitando perder el registro de operaciones incluso al restaurar dumps antiguos.
3. **Protección transaccional y de concurrencia en restauración:**
   - Exige autoridad `ADMIN`, bloqueo exclusivo (devuelve `409 BUSY` si hay otra operación activa) y cabecera explícita `X-Confirm-Restore: RESTAURAR`.
   - Activa `MaintenanceModeFilter` respondiendo `503 BACKUP_RESTORE_IN_PROGRESS` a peticiones operativas mientras dura la restauración.
   - Genera primero un **respaldo automático de seguridad** antes de modificar la base.
   - Cierra sesiones activas, vacía el pool de HikariCP y ejecuta `pg_restore --clean --if-exists --single-transaction --exit-on-error`.
   - Re-ejecuta migraciones **Flyway** tras restaurar (para permitir restaurar respaldos de versiones anteriores). Si Flyway falla, revierte automáticamente al respaldo de seguridad y responde `MIGRATION_FAILED`.
4. **Reinicio controlado y cierre de sesión:** tras completar la restauración, `ApplicationRestartService` reinicia el contexto/contenedor (`BACKUP_RESTART_AFTER_RESTORE=true`, desactivado en CI) y el frontend cierra la sesión para obligar reautenticación limpia.

## Alternativas descartadas

- **Montar `/var/run/docker.sock` y usar `docker exec`:** descartado por seguridad (otorga control equivalente a `root` sobre el host) y porque acopla el código Java a Docker CLI.
- **Exportar/importar JSON o CSV por entidad desde JPA:** descartado por alto costo de mantenimiento frente a 51 migraciones, riesgo de inconsistencia en secuencias/constraints y menor velocidad.

## Consecuencias

### Positivas
- Superficie de ataque mínima (sin privilegios de Docker en el contenedor backend).
- Restauración atómica y reversible ante dumps incompatibles o fallos de migración.
- Compatible tanto con Docker Compose como con ejecuciones locales con `pg_dump`/`pg_restore` en el host.

### Negativas / compromisos
- Las imágenes `backend/Dockerfile` y `backend/Dockerfile.dev` deben mantener instalado `postgresql16-client` en versión compatible con PostgreSQL 16.
- La restauración requiere una breve ventana de mantenimiento (`503`) y reinicio de la aplicación.

## Trazabilidad en el código

- Módulo: `backend/src/main/java/com/edu/unicauca/gasstation/backend/backup/` (`BackupService.java`, `PostgresBackupExecutor.java`, `MaintenanceModeFilter.java`, `ApplicationRestartService.java`)
- Documentación operativa detallada: `docs/backup-restore.md`
- UI: `frontend/src/features/configuration/pages/backup-page/`
- Pruebas: `BackupServiceTest.java`, `PostgresBackupExecutorTest.java` y `frontend/src/core/services/backup.service.spec.ts`
