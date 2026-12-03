# ADR-001: Monolito modular con Spring Modulith y bus interno de eventos

- **Estado:** Aceptado
- **Fecha:** 2026-10-12 (actualizado a la estructura final de 12 módulos en 2026-12-02)
- **Módulos afectados:** `appearance`, `backup`, `competition`, `excel`, `incentives`, `inventory`, `reports`, `sales`, `security`, `shifts`, `statistics`, `workers`

## Contexto

La operación diaria de EDS Primax Bellavista involucra dominios fuertemente diferenciados (cierre diario de ventas, inventario físico de tanques, malla de turnos y horas extra, gestión de personal, incentivos por aditivos, competencia, reportes Excel/PowerPoint, estadísticas, respaldos y seguridad) pero con un único punto de despliegue local en el computador de la estación de servicio y acceso en red LAN desde tablets.

Un equipo de seis desarrolladores trabajando en paralelo requería:
1. Aislamiento claro entre dominios para evitar conflictos constantes y acoplamiento accidental entre entidades JPA.
2. Despliegue simple en una sola instancia Java + PostgreSQL (mediante Docker Compose e instalador Windows `GasStationControlSetup.exe`), sin la sobrecarga operativa de múltiples microservicios, brokers externos ni transacciones distribuidas.
3. Garantía verificable en tiempo de compilación/pruebas de que ningún módulo accede a repositorios o clases internas de otro módulo.

## Decisión

Adoptar un **Monolito Modular** con **Spring Boot 3.2 + Spring Modulith 1.1**, estructurando `com.edu.unicauca.gasstation.backend` en **12 módulos de negocio/soporte** con capas internas tipo Clean Architecture (`api/`, `application/`, `domain/`, `infrastructure/`, `exception/`):

| Módulo | Responsabilidad principal |
| :--- | :--- |
| `sales` | Jornada diaria de 6 pasos, cierres por vendedor, medios electrónicos, caja, fondo de ahorro, gastos, metas y perfiles de distribución |
| `inventory` | Tanques subterráneos, tablas de aforo, mediciones en cm, recepciones, productos, precios de combustible, alertas de autonomía e inspecciones ONAC |
| `shifts` | Catálogo de turnos (titular y apoyo flexible), malla semanal/mensual, novedades del día, festivos y parámetros de horas extra |
| `workers` | Directorio de trabajadores, contratos, seguridad social y acumulación de horas trabajadas |
| `incentives` | Reglas de incentivos por aditivos con vigencia y cálculo mensual/acumulado |
| `reports` | Exportación de libros Excel diarios (`PLANILLA VENTAS`, `LUBRICANTES Y VARIOS`, `VARIACIÓN`, `COMPLEMENTO DOMINUS`) y balance ejecutivo `.pptx` |
| `statistics` | Históricos de ventas por turno, rendimiento individual frente a la estación y parámetros de evaluación |
| `competition` | Sondeos manuales de precios de competencia y simulador de margen |
| `appearance` | Personalización editable de colores por combustible, familia de turno y vendedor (`V48`), sin dependencias hacia otros módulos |
| `backup` | Exportación/restauración de base de datos PostgreSQL y auditoría de respaldos |
| `security` | Autenticación JWT stateless, bloqueo por intentos fallidos y gestión de credenciales administrativas |
| `excel` | Identidad visual compartida (paleta, estilos, formatos) para generadores Excel sin acoplar `sales` y `reports` |

La comunicación entre módulos se restringe estrictamente a dos mecanismos:
1. **Contratos públicos de consulta en el paquete raíz del módulo (`*Query`, `*ReadPort`, `catalog/`):** interfaces de solo lectura y DTOs/records inmutables. Ningún módulo importa `infrastructure/` ni entidades JPA ajenas.
2. **Eventos de dominio persistidos con Spring Modulith (`event_publication`):** habilitados con `spring.modulith.events.jdbc.schema-initialization.enabled=true` y `spring.modulith.events.republish-outstanding-events-on-restart=true`, garantizando entrega at-least-once tras reinicios.
3. **Inversión de dependencia para evitar ciclos:** `inventory` define `JournalClosingNotification` y `sales.JournalClosedEvent` la implementa, de modo que `inventory` nunca importa `sales` (evitando el ciclo `sales -> inventory -> sales`).

Los límites modulares se verifican automáticamente en la suite de pruebas mediante `ApplicationModules.of(GasStationApplication.class).verify()`.

## Alternativas descartadas

- **Arquitectura de microservicios independientes:** descartada por sobrecarga operativa innecesaria en un entorno on-premise de una sola estación (múltiples JVMs, latencia de red, coordinación distribuida y mayor consumo de RAM en el PC de oficina).
- **Monolito tradicional por capas sin límites de módulo:** descartado porque facilita dependencias cruzadas directas entre repositorios JPA y dificulta el trabajo paralelo de seis desarrolladores.

## Consecuencias

### Positivas
- Un solo artefacto desplegable (`gas-station-backend`) con bajo consumo de memoria y arranque sencillo en Docker/Windows.
- Fronteras arquitectónicas verificadas automáticamente en cada Pull Request; cualquier importación indebida a paquetes internos falla la suite de CI.
- Posibilidad real de extraer un módulo en el futuro si el sistema escalara a múltiples estaciones.

### Negativas / compromisos
- Requiere definir interfaces públicas y mappers adicionales al exponer datos entre módulos (mayor cantidad de clases pequeñas).
- Los eventos inter-módulo exigen que cada listener sea idempotente ante republicaciones tras un reinicio.

## Trazabilidad en el código

- Declaraciones de módulo: `backend/src/main/java/com/edu/unicauca/gasstation/backend/*/package-info.java`
- Inversión de evento: `inventory/JournalClosingNotification.java` y `sales/JournalClosedEvent.java`
- Configuración de outbox JDBC: `backend/src/main/resources/application.properties` (`spring.modulith.events.*`)
- Verificación automática en pruebas: `backend/src/test/java/.../competition/CompetitionModuleTest.java` y `sales/SalesStatisticsModularityTest.java`
