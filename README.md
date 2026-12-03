<div align="center">

# ⛽ Gas Station Management System (EDS Primax Bellavista)

**Enterprise Full-Stack Platform for Service Station Operations, Daily Cash Reconciliation, Inventory Control, Targets & Shift Management**

[![Java](https://img.shields.io/badge/Java-21_LTS-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.2.4-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Modulith](https://img.shields.io/badge/Spring_Modulith-1.1.3-6DB33F?style=flat-square&logo=spring&logoColor=white)](https://spring.io/projects/spring-modulith)
[![Angular](https://img.shields.io/badge/Angular-21_PWA-DD0031?style=flat-square&logo=angular&logoColor=white)](https://angular.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)](https://www.docker.com/)

</div>

---

## 📖 Overview

**EDS Primax Bellavista — Gas Station Management System** is a full-stack web platform built by **WhiteCode** (Universidad del Cauca — FIET) to digitize, audit, and automate daily fuel service station operations. Built on a **Spring Modulith** modular backend and an **Angular 21 Progressive Web App (PWA)** frontend, the platform enforces strict domain boundaries, exact `BigDecimal` financial reconciliation, tank gauge interpolation, versioned parameters/targets, and automated Excel/PDF/PowerPoint reporting.

- **Portal del Proyecto, Instalación y Capacitación (WhiteCode):** https://jfernando014.github.io/WhiteCode/eds-bellavista/

---

## 🏗️ Technology Stack

| Layer | Technologies | Architectural Pattern |
| :--- | :--- | :--- |
| **Backend** | Java 21 LTS, Spring Boot 3.2.4, Spring Modulith 1.1.3, Spring Security (JWT), Spring Data JPA, MapStruct, Flyway, Apache POI, OpenAPI 3 / Swagger | **Modular Monolith (12 Modules) + Transactional Event Outbox** |
| **Frontend** | Angular 21, TypeScript, Signals, RxJS, Service Worker (PWA), ExcelJS, PptxGenJS, Vitest, Playwright | **Atomic Design + 13 Lazy-Loaded Feature Modules** |
| **Database** | PostgreSQL 16 (`postgres:16-alpine`), Flyway Versioned Migrations (`V1`–`V52`, 51 scripts) + Repeatable August 2026 Operational Seed | **Domain-Scoped Tables without Cross-Module Foreign Keys** |
| **DevOps & QA** | Docker, Docker Compose (`dev`, `ci`, `prod`), Nginx, Windows Installer (`GasStationControlSetup.exe`), Testcontainers, JUnit 5, Playwright E2E, GitHub Actions | **4-Layer CI Quality Gate + On-Premise LAN Deployment** |

---

## 🏛️ System Architecture

> Detailed architectural rationale and trade-offs are documented in the **[Architecture Decision Records (`docs/adr/`)](./docs/adr/README.md)**.

### Modular Monolith & Inter-Module Communication

The backend (`com.edu.unicauca.gasstation.backend`) is structured with **Spring Modulith** into **12 self-contained modules**. Modules never access each other's persistence repositories or JPA entities directly; boundaries are enforced automatically via `ApplicationModules.of(GasStationApplication.class).verify()`:

1. **Explicit Public Query Contracts (`*Query`, `*ReadPort`, `catalog/`):** Read-only ports exposed in each module's root/public package returning immutable DTOs/records.
2. **Transactional Domain Events (`Spring Modulith Event Publication`):** Backed by `event_publication` (`republish-outstanding-events-on-restart=true`) for durable delivery across module boundaries.
3. **Cycle-Free Event Inversion:** `inventory.JournalClosingNotification` is implemented by `sales.JournalClosedEvent`, so `inventory` listens to closures without importing `sales`.

| Contract / Event | Provider Module | Consumer Module(s) | Purpose |
| :--- | :--- | :--- | :--- |
| **`dayStaffQuery` / `ScheduleAssignmentQuery`** | `shifts` | `sales`, `workers` | Retrieves confirmed operators, shift assignments, holidays, and overtime parameters. |
| **`fuelPriceQuery` / `inventoryQuery`** | `inventory` | `sales`, `competition`, `reports`, `incentives` | Supplies effective-dated fuel prices, additive catalog, tank measurements, and stock variations. |
| **`sellerCloseQuery` / `ConfirmedSalesQuery`** | `sales` | `reports`, `incentives`, `statistics` | Exposes consolidated cash, electronic media, fuel gallons, and basket sales per seller and day. |
| **`CashBalanceQuery`** | `sales` | `reports` | Supplies daily cash balance, savings fund, and Dominus reconciliation rows for Excel/PDF exports. |
| **`MonthlyIncentiveQuery` / `IncentiveRuleQuery`** | `incentives` | `statistics` | Exposes verified monthly/daily additive incentive earnings and active unit rules. |
| **`JournalClosedEvent`** | `sales` | `sales` (savings), `inventory`, `incentives`, `statistics`, `workers` | Published atomically when Step 6 locks a journal as `CLOSED`, triggering 5 idempotent listeners. |

### Backend Domain & Support Modules (12)

| Module | Domain Scope | Core Responsibilities |
| :--- | :--- | :--- |
| **`sales`** | Ventas y Cierre Diario | 6-step daily close, seller closes, cell notes, electronic media, cash/Dominus reconciliation, savings fund, administrative expenses, sales targets (`V51`), and distribution profiles (`V52`). |
| **`inventory`** | Inventario y Tanques | 6 underground fuel tanks, gauge tables (cm → gallons), dip readings, receptions, product catalog, effective-dated fuel prices, autonomy alerts, and ONAC inspections. |
| **`shifts`** | Turnos y Parámetros | Flexible shift catalog (titular & custom support hours), schedule matrix, daily novelties, Colombian holiday calendar, and overtime parameters. |
| **`workers`** | Trabajadores | Staff directory, contracts, social security (EPS/AFP/ARL), active status, and accumulated worked hours from closed journals. |
| **`incentives`** | Incentivos | Effective-dated additive incentive rules (protected against retroactive edits), additive sales sync, and monthly/accumulated payout calculation. |
| **`reports`** | Reportes | Styled `.xlsx` daily workbooks (`PLANILLA VENTAS`, `LUBRICANTES Y VARIOS`, `VARIACIÓN`, `COMPLEMENTO DOMINUS`), Dominus PDF complement, and `.pptx` executive balance. |
| **`statistics`** | Estadísticas y Rendimiento | Historical shift sales analytics, scenario comparison (including holidays), seller performance vs. station cohorts, and versioned evaluation parameters (`V50`). |
| **`competition`** | Competencia | Manual competitor fuel price surveys, spread charts, and price/margin simulator. |
| **`appearance`** | Apariencia (`SR-09`) | Editable WCAG-checked color settings for fuels, shift families, and individual sellers (`V48`), zero cross-module dependencies. |
| **`backup`** | Respaldos | Secure PostgreSQL custom `.dump` export/restore via `pg_dump`/`pg_restore` (no Docker socket), maintenance mode (`503`), safety snapshot, and audit history. |
| **`security`** | Seguridad | Stateless JWT auth, BCrypt hashing, 5-attempt lockout (`HU-1`), bootstrap `AdminInitializer`, and per-module `ADMIN` authorization checks. |
| **`excel`** | Identidad Excel | Shared corporate spreadsheet styling and formatting primitives consumed independently by `sales` and `reports`. |

### Core Business Workflow: The 6-Step Daily Journal Close (`sales`)

```text
[Step 1: Personal] ➔ [Step 2: Vendedores] ➔ [Step 3: Electrónicos] ➔ [Step 4: Caja] ➔ [Step 5: Inventario] ➔ [Step 6: Cierre (CLOSED)]
```

| Step | Screen / Route | Functional Scope |
| :---: | :--- | :--- |
| **Step 1** | **Personal del día** (`/jornada/personal`) | Confirms operators on duty (`DIA`, `NOCHE`, apoyo) from `shifts` and records daily novelties or replacements. |
| **Step 2** | **Cierre por vendedor** (`/jornada/vendedores`) | Captures Planilla 289 cash, GA, Credibanco, QR, redemptions, fuel gallons, basket products, cell notes, and safe reset (when `OPEN`). |
| **Step 3** | **Medios electrónicos** (`/jornada/electronicos`) | Reconciles Credibanco dataphone batches, Redeban QR CSV imports, and Puntos Colombia against Step 2 totals and card commissions. |
| **Step 4** | **Consolidado y caja** (`/jornada/caja`) | Reconciles Dominus cash balance, vault movements, administrative expenses, and rent savings fund (`Fondo de ahorro`). |
| **Step 5** | **Tanques e inventario** (`/jornada/inventario`) | Records physical stick readings (cm), converts to gallons via gauge tables, computes fuel variations, and evaluates autonomy alerts. |
| **Step 6** | **Cierre de jornada** (`/jornada/cierre`) | Validates Steps 1–5, locks the date permanently as **Read-Only (`CLOSED`)**, emits `JournalClosedEvent`, and enables daily Excel/PDF downloads. |

<details>
<summary><strong>📂 View Internal Directory Structure (Backend & Frontend)</strong></summary>

<br>

**Backend Module Layout (Clean / Hexagonal Layering):**
```text
backend/src/main/java/com/edu/unicauca/gasstation/backend/<module>/
├── package-info.java                 # Spring Modulith @ApplicationModule declaration & public API contract
├── api/                              # REST Controllers, Request/Response DTOs & OpenAPI annotations
├── application/                      # Use cases, cross-module *Query implementations & event listeners
├── domain/                           # Pure business rules, BigDecimal calculations, models & repository ports
├── infrastructure/                   # JPA entities, Spring Data repositories, adapters & MapStruct mappers
└── exception/                        # Module-specific domain exceptions
```

**Frontend Application Layout (Atomic Design + 13 Feature Modules):**
```text
frontend/src/
├── atomic-design/                    # Reusable UI system (atoms, molecules, organisms, templates, pages)
├── core/                             # Singleton API services, AppConfigService, auth/unsaved guards & JWT interceptor
├── features/                         # 13 lazy-loaded domains: annual-goals, configuration, expenses, fuel-profit,
│                                     # incentives, inventory, overtime, performance, sales, shifts, statistics,
│                                     # variation, workers
└── shared/                           # Cross-cutting components, pipes, formatting helpers & DTO contracts
```

</details>

---

## 🚀 Quick Start & Execution

### Prerequisites
- **Docker** & **Docker Compose** (v2+)
- *Optional (for host execution without Docker)*: **JDK 21 LTS**, **Maven 3.9+**, **Node.js 20+**

### 1. Configure Environment Variables (`.env`)

Create a `.env` file in the root directory of the repository:

```env
# Container user configuration
DOCKER_USER=gasstation_user
DOCKER_GROUP=gasstation_group

# Frontend - Angular PWA Container
FRONTEND_PORT=4200
FRONTEND_PROD_PORT=81

# Backend - Spring Boot API Container
SERVER_PORT=8080
JPA_DDL_AUTO=validate
JPA_SHOW_SQL=false
SWAGGER_PATH=/swagger-ui.html
API_DOCS_PATH=/v3/api-docs
APP_CORS_ALLOWED_ORIGINS=http://localhost:4200,http://localhost:81

# Database - PostgreSQL 16 Container
POSTGRES_DB_NAME=gasstation_db
POSTGRES_DB_USER=<your_db_user>
POSTGRES_DB_PASSWORD=<your_secure_password>
POSTGRES_LOCAL_PORT=5432
```

### 2. Start the Platform

**Development Mode (Live Reload + Dev Containers):**
```bash
docker compose up --build
```

**Production Mode (Multi-Stage Nginx + Hardened JRE Runtime):**
```bash
docker compose -f docker-compose.prod.yml up --build -d
```

> [!TIP]
> **On-Premise Windows Deployment (`GasStationControlSetup.exe`):**
> The official Windows installer (`GasStation Control v1.0.0`) deploys the production stack into `C:\Program Files\GasStationControl` and `C:\ProgramData\GasStationControl`, starts Docker automatically, exposes the PWA on port **`:81`** (`http://localhost:81/` and LAN URL) and the API on **`:8080`**, and provides a visual Start/Stop desktop launcher. See the step-by-step visual guide at https://jfernando014.github.io/WhiteCode/eds-bellavista/#instalacion.

### 3. Service Endpoints

| Service | URL / Port | Description |
| :--- | :--- | :--- |
| **Frontend Web App (Dev)** | `http://localhost:4200` | Angular 21 PWA with live reload |
| **Frontend Web App (Prod / Installer)** | `http://localhost:81` (default compose `:80`) | Nginx production PWA bundle (PC & LAN tablets) |
| **Backend REST API** | `http://localhost:8080` | Spring Boot 3.2 / Modulith REST API |
| **Swagger UI (OpenAPI 3)** | `http://localhost:8080/swagger-ui.html` | Interactive API documentation |
| **PostgreSQL 16 Database** | `localhost:5432` | Relational DB managed by Flyway (`V1`–`V52` + August seed) |

> [!NOTE]
> **Initial Account Provisioning & Security Policy:**
> On first startup, `AdminInitializer` seeds the initial administrator account with BCrypt hashing when the `users` table is empty. Authentication enforces stateless JWT tokens and a **5-attempt temporary lockout policy** (`HU-1`).

### 4. Run Automated Tests (4-Layer Suite)

```bash
# 1. Backend unit, Spring Modulith & Testcontainers integration tests (~2,058 tests)
cd backend && ./mvnw test

# 2. Frontend lint, Vitest unit tests (~654 tests), production build & PWA verification
cd frontend
npx ng lint
npx ng test --watch=false
npx ng build --configuration=production
npm run test:pwa

# 3. Critical End-to-End flows (Playwright against running Docker Compose stack)
cd frontend && npm run test:e2e
```

---

## 📚 Project Documentation Index

All living technical documentation resides in [`docs/`](./docs):

- 🏛️ [**Architecture Decision Records (`docs/adr/`)**](./docs/adr/README.md) — `ADR-001` through `ADR-008` documenting Spring Modulith, immutable closing, versioned parameters, safe backups, Angular PWA, Flyway, JWT security, and CI testing.
- 💾 [**Database Backups & Restore (`docs/backup-restore.md`)**](./docs/backup-restore.md) — Export/import workflow, `pg_dump`/`pg_restore` TOC filtering, maintenance mode, and troubleshooting.
- 🧪 [**Client E2E Validation Checklist (`docs/e2e-client-validation-checklist.md`)**](./docs/e2e-client-validation-checklist.md) — Playwright critical flows and assisted client UAT validation script.
- 🗃️ [**Database Change Control (`docs/database-change-control.md`)**](./docs/database-change-control.md) — Flyway versioning protocol, schema rules, and migration coordination.
- 📊 [**SR-17 Functional & Mathematical Guide (`docs/SR17-FUNCTIONAL-GUIDE.md`)**](./docs/SR17-FUNCTIONAL-GUIDE.md) — Target distribution formulas, holiday scenarios, performance cohorts, and pending business rules.
- 🌱 [**August 2026 Calibrated Seed (`docs/august-2026-seed.md`)**](./docs/august-2026-seed.md) — Operational baseline dataset loaded via Flyway repeatable seed `R__seed_august_2026_operational_data.sql`.
- 🎓 [**Interactive Project & Training Portal (WhiteCode)**](https://jfernando014.github.io/WhiteCode/eds-bellavista/) — Step-by-step Windows/PWA install guide, module training, and 9:16 video capsules.

---

## 📐 Engineering & Git Standards

### Coding Conventions
- **Codebase Language:** **100% English** across source code, database tables/columns, REST endpoints, and OpenAPI documentation (user-facing UI copy in Colombian Spanish).
- **Naming Rules:** `lowerCamelCase` for variables/methods, `PascalCase` for classes/interfaces/components, `SCREAMING_SNAKE_CASE` for constants/enums.
- **Database Migrations:** Strictly via Flyway (`V1`–`V52` in `backend/src/main/resources/db/migration/`) with `spring.jpa.hibernate.ddl-auto=validate`, `spring.flyway.out-of-order=true`, zero cross-module foreign keys, and zero sensitive personal data.

### Git Flow & Pull Request Policy
- **`main`:** Protected, production-ready branch. Direct commits are prohibited.
- **Branch Naming:** `feat/<scope>/<short-desc>`, `fix/<scope>/<short-desc>`, `refactor/<scope>/<short-desc>`, `test/<scope>/<short-desc>`, `docs/<short-desc>`.
- **CI Quality Gate:** Every Pull Request must pass `.github/workflows/ci-pipeline.yml` (Backend + Modulith + Frontend Lint/Tests/Build/PWA + Playwright E2E) and peer review.

---

## 📝 Commit Convention

Commits follow the **[Platzi Git Commit Guide](https://platzi.com/blog/guia-de-commits-en-git/)** written in **English**:

```git
<emoji> <type>(<scope>): <imperative summary in lower case>
```

| Type | Description | Type | Description |
| :--- | :--- | :--- | :--- |
| `✨ feat` | New feature implementation | `✅ test` | Add or update unit / integration / E2E tests |
| `🐛 fix` | Bug fix | `📝 docs` | Documentation and ADR updates |
| `♻️ refactor` | Code refactoring without behavior change | `🔧 config` | Configuration or build file updates |
| `💄 ui` | UI layout, CSS, and visual styling | `👷 ci` | CI/CD pipeline and workflow changes |
| `🗃️ db` | Database migrations, seeds, or schema changes | `🧹 chore` | Maintenance and cleanup outside `src` |
| `🛂 auth` | Authentication, security, roles, and permissions | `🔀 merge` | Branch and Pull Request merges |

> [!IMPORTANT]
> **AI Co-Authorship Policy:** `Co-authored-by:` trailers referencing automated assistants must **never** be included in commits or Pull Request merges.

---

## 👥 Engineering Team — WhiteCode (Universidad del Cauca · FIET)

| Developer | GitHub | Primary Modules & Role |
| :--- | :--- | :--- |
| **Juan Fernando Portilla Collazos** | [@Jfernando014](https://github.com/Jfernando014) | Project Lead, `sales` (Steps 2, 4, 6), `appearance`, `security`, Integration & E2E QA |
| **Santiago Alejandro Hurtado Campo** | [@santihurtado114](https://github.com/santihurtado114) | `sales` (Steps 1, 3, 4, 5), Cash Reconciliation & `workers` |
| **José Alejandro Rodríguez Dueñas** | [@joserodriguezgn](https://github.com/joserodriguezgn) | `inventory` (Tanks, Gauge Tables, Prices & ONAC Inspections) & Styled Excel Reports |
| **Nicolle Alexandra Montaño Cifuentes** | [@NICOLLEUNI](https://github.com/NICOLLEUNI) | `shifts` (Schedules, Overtime & Parameters), `incentives`, Fuel Profit & Test Optimization |
| **Javier Mauricio Solano Páez** | [@javiersolanop777](https://github.com/javiersolanop777) | `reports`, `backup`, Production Docker/Windows Installer & Database Governance |
| **José Nicolás Bambague Sánchez** | [@nicolas28B](https://github.com/nicolas28B) | `statistics`, `competition`, Targets & Performance Stabilization (`SR-17`) |
