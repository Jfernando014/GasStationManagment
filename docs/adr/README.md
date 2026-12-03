# Architecture Decision Records (ADRs) — EDS Primax Bellavista

Este directorio reúne las decisiones arquitectónicas clave del sistema **Gas Station Management System (EDS Primax Bellavista)** desarrollado por **WhiteCode** (Universidad del Cauca — FIET). Cada registro documenta el **contexto**, la **decisión adoptada**, las **alternativas evaluadas**, las **consecuencias** y su **trazabilidad directa en el código fuente**.

## Índice de ADRs

| ID | Título | Estado | Alcance principal |
| :--- | :--- | :---: | :--- |
| [ADR-001](./ADR-001-modular-monolith-spring-modulith-and-events.md) | Monolito modular con Spring Modulith y bus interno de eventos | Aceptado | 12 módulos backend, contratos `*Query`, `event_publication` |
| [ADR-002](./ADR-002-immutable-daily-journal-closing-workflow.md) | Jornada operativa de 6 pasos e inmutabilidad de cierres | Aceptado | `sales`, `JournalClosedEvent`, 5 listeners, `BigDecimal` |
| [ADR-003](./ADR-003-effective-dated-versioned-parameters-and-targets.md) | Parámetros, precios, reglas y metas versionados por vigencia | Aceptado | `inventory`, `shifts`, `incentives`, `sales`, `statistics` (`V50`–`V52`) |
| [ADR-004](./ADR-004-safe-postgresql-backup-and-restore-strategy.md) | Respaldo y restauración segura de PostgreSQL sin socket Docker | Aceptado | `backup`, `pg_dump` / `pg_restore`, modo mantenimiento |
| [ADR-005](./ADR-005-angular-pwa-atomic-design-and-feature-architecture.md) | Frontend Angular 21 PWA con Atomic Design y módulos por dominio | Aceptado | `frontend/src/atomic-design`, `features/`, `ngsw-config.json`, `appearance` |
| [ADR-006](./ADR-006-flyway-versioned-migrations-and-repeatable-seed.md) | Migraciones Flyway (`V1`–`V52`), validación JPA y seed repetible | Aceptado | `db/migration`, `db/seed`, sin FKs inter-módulo |
| [ADR-007](./ADR-007-jwt-stateless-security-and-admin-authorization.md) | Seguridad JWT stateless, bloqueo temporal y autorización por módulo | Aceptado | `security`, `AuthService`, guardias `ADMIN`, CORS LAN |
| [ADR-008](./ADR-008-multi-layer-testing-pyramid-and-ci-quality-gate.md) | Pirámide de pruebas multicapa y gate de calidad en GitHub Actions | Aceptado | JUnit 5, Testcontainers, Vitest, PWA, Playwright E2E, CI |

## Convención de mantenimiento

- **Numeración:** secuencial e inmutable (`ADR-NNN-slug-en-ingles.md`).
- **Estados válidos:** `Propuesto`, `Aceptado`, `Reemplazado por ADR-XXX`, `Deprecado`.
- **Regla de evolución:** un ADR aceptado no se reescribe para borrar la historia; si una decisión cambia, se crea un nuevo ADR que referencia y reemplaza al anterior.
- **Trazabilidad:** todo ADR debe enlazar clases, migraciones o configuraciones reales existentes en el repositorio.
