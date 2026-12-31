# Auditoría

Documentación funcional y técnica de la pantalla de consulta del registro de auditoría, dentro del módulo de Administración. Permite localizar, revisar y exportar las operaciones registradas por el sistema. Los registros son de solo lectura desde la interfaz y la API.

- **Ruta frontend:** `/administration/audit`
- **Componente:** `AuditListComponent` (listado y detalle)
- **Endpoint backend base:** `/api/v1/administration/audit` (`AuditController`)
- **Acceso:** requiere sesión y la acción `SYSTEM_LOG_READ`

---

## 1. Requisitos

Identificadores locales de este documento: `RF-AUD-*` (requisitos funcionales) y `RNF-AUD-*` (requisitos no funcionales).

### 1.1. Requisitos funcionales

#### RF-AUD-1: Consulta paginada de registros

**Descripción:** el sistema debe permitir consultar los registros de auditoría en un listado paginado y ordenable.

**Criterios de aceptación:**

- AC1.1: El listado muestra fecha/hora, usuario, operación, sección y detalle; la columna de detalle ocupa todo el espacio restante. La entidad y su identificador se consultan en el detalle de la entrada y en el CSV.
- AC1.2: Las columnas fecha/hora, usuario, operación, sección y entidad permiten ordenación ascendente o descendente.
- AC1.3: La paginación permite navegar entre páginas y elegir 5, 10, 20 o 50 registros por página.

#### RF-AUD-2: Búsqueda y filtrado

**Descripción:** el sistema debe permitir restringir el listado por usuario, operación, sección y rango de fechas.

**Criterios de aceptación:**

- AC2.1: El filtro de usuario aplica coincidencia parcial, sin distinguir mayúsculas de minúsculas.
- AC2.2: Los filtros de operación permiten `CREATE`, `UPDATE`, `DELETE` y `EXECUTE`.
- AC2.3: Los filtros de sección permiten `SECURITY`, `REPORTS`, `INTERFACES`, `CLUSTER` y `SYSTEM`.
- AC2.4: Al aplicar o limpiar filtros, el listado vuelve a la primera página.
- AC2.5: La acción de limpiar restablece todos los filtros y recarga la consulta sin criterios.
- AC2.6: La URL del listado refleja los filtros, la página, el tamaño de página y el orden activos: recargar o compartir la URL muestra el mismo listado. Los cambios no añaden entradas al historial del navegador y, al volver del detalle, se conservan. Las fechas se guardan como día local `YYYY-MM-DD`; un rango con fecha desde posterior a fecha hasta se descarta.

#### RF-AUD-3: Consulta de detalle

**Descripción:** el sistema debe permitir consultar un registro de auditoría en modo de solo lectura.

**Criterios de aceptación:**

- AC3.1: Se accede al detalle seleccionando una fila y pulsando el botón *Detalle* (`audit-view-detail`), que solo está habilitado cuando hay una fila seleccionada, o mediante doble clic sobre la fila.
- AC3.2: El detalle muestra todos los datos conservados por el registro, incluidos usuario, operación, sección, entidad y detalle.
- AC3.3: El detalle no ofrece acciones para crear, editar ni eliminar registros.
- AC3.4: La acción Volver restaura el listado y elimina la selección actual.

#### RF-AUD-4: Exportación a CSV

**Descripción:** el sistema debe permitir exportar todos los registros que cumplan los filtros activos.

**Criterios de aceptación:**

- AC4.1: La exportación no queda limitada a la página visible.
- AC4.2: El fichero contiene las columnas fecha/hora, usuario, operación, sección, identificador de entidad, entidad y detalle.
- AC4.3: El nombre del fichero sigue el patrón `audit_YYYY-MM-DD.csv`.
- AC4.4: Si no hay resultados, se informa de que no hay datos que exportar.

#### RF-AUD-5: Inmutabilidad del registro

**Descripción:** los registros de auditoría constituyen evidencia de trazabilidad y no se pueden modificar ni eliminar desde la aplicación.

**Criterios de aceptación:**

- AC5.1: La API pública expone únicamente endpoints de consulta.
- AC5.2: La pantalla no muestra botones ni flujos CRUD.
- AC5.3: Las operaciones auditables se registran automáticamente después de completarse correctamente.

### 1.2. Requisitos no funcionales

- **RNF-AUD-1 (Autorización):** el acceso a la ruta requiere sesión y la acción `SYSTEM_LOG_READ`.
- **RNF-AUD-2 (Trazabilidad):** cada entrada conserva fecha/hora, actor, operación, sección y entidad afectada cuando estén disponibles.
- **RNF-AUD-3 (Integridad):** los campos de `AuditLog` se persisten como no actualizables; no se exponen operaciones públicas de modificación o borrado.
- **RNF-AUD-4 (Aislamiento):** un error al registrar una auditoría se registra técnicamente, pero no revierte la operación de negocio ya completada.
- **RNF-AUD-5 (Idioma):** los textos de pantalla son traducibles mediante el grupo i18n `audit.*`.
- **RNF-AUD-6 (Feedback):** las consultas, exportaciones y sus errores muestran notificaciones de progreso, éxito o error.
- **RNF-AUD-7 (Idioma del detalle):** el detalle de cada entrada se guarda como clave de mensaje y argumentos, no como texto. Se muestra, en pantalla y en el CSV, en el idioma del usuario (cabecera `Accept-Language`, o parámetro `lang` en la exportación) y, si no hay traducción, en inglés. Las entradas anteriores conservan su texto original. Los textos están en `audit/messages*.properties` del módulo `core`; las claves son un contrato estable y no se renombran ni se eliminan.

---

## 2. Parte funcional

### 2.1. Objetivo

Ofrecer a los administradores una vista trazable de la actividad registrada por la aplicación:

- Consultar operaciones registradas de forma paginada.
- Acotar la consulta mediante filtros combinables.
- Revisar el detalle inmutable de cada entrada.
- Exportar el resultado completo de una consulta.

### 2.2. Vistas de la pantalla

La pantalla gestiona dos modos de vista dentro de `AuditListComponent`:

| Modo     | Descripción                                                |
|----------|------------------------------------------------------------|
| `list`   | Listado paginado con filtros, ordenación y exportación CSV |
| `detail` | Vista de solo lectura de una entrada de auditoría          |

### 2.3. Patrón visual reutilizable y wireframes

La estructura visual base se define en [layout.md](../../../03-technical/frontend/layout.md). Para auditoría se aplica el patrón `List screen` y una variante de `Form screen` de solo lectura; no se usan formularios de alta, edición ni modal de confirmación.

| Tipo de pantalla              | Uso en auditoría       | Estructura base                                          |
|-------------------------------|------------------------|----------------------------------------------------------|
| `List screen`                 | Consulta principal     | Cabecera, filtros, barra de acciones, tabla y paginación |
| `Form screen` de solo lectura | Detalle de una entrada | Encabezado, datos no editables y acción de volver        |

#### 2.3.1. Wireframe del `List screen`

```text
+--------------------------------------------------------------------------------+
| Registro de auditoría                                                          |
+--------------------------------------------------------------------------------+
| Usuario | Operación | Sección | Desde | Hasta | [Filtrar] [Limpiar]           |
+--------------------------------------------------------------------------------+
| [Detalle]                                         [Exportar CSV]               |
+--------------------------------------------------------------------------------+
| Fecha/Hora | Usuario | Operación | Sección | Detalle            |
|------------|---------|-----------|---------|--------------------------------------|
| ...                                                                            |
+--------------------------------------------------------------------------------+
| < 1 2 3 > | Registros por página: 5 / 10 / 20 / 50                            |
+--------------------------------------------------------------------------------+
```

#### 2.3.2. Wireframe del detalle

```text
+------------------------------------------------------------------+
| Detalle de auditoría                                  [Volver]  |
+------------------------------------------------------------------+
| Fecha/Hora | 2026-09-30 10:15 | Usuario | admin                |
| Operación  | UPDATE           | Sección | SECURITY             |
| Entidad    | User             | ID      | 42                   |
| Detalle    | Información registrada por la operación            |
+------------------------------------------------------------------+
```

### 2.4. Listado

**Columnas de la tabla:**

| Columna    | Clave i18n                   | Ordenable | Notas                                                         |
|------------|------------------------------|-----------|---------------------------------------------------------------|
| Fecha/Hora | `audit.fields.timestamp`     | Sí        | Se presenta con `LocalDatePipe`                               |
| Usuario    | `audit.fields.username`      | Sí        | Usuario autenticado o `SYSTEM` cuando no existe autenticación |
| Operación  | `audit.fields.operationType` | Sí        | Se muestra como etiqueta visual                               |
| Sección    | `audit.fields.section`       | Sí        | Área funcional donde se produjo la operación                  |
| Entidad    | `audit.fields.entityName`    | Sí        | Nombre técnico de la entidad afectada                         |
| ID Entidad | `audit.fields.entityId`      | No        | Identificador conservado como texto                           |
| Detalle    | `audit.fields.detail`        | No        | Información adicional, si existe                              |

**Filtros disponibles:**

| Filtro    | Tipo      | Valores o regla                                                 | `data-testid`                 |
|-----------|-----------|-----------------------------------------------------------------|-------------------------------|
| Usuario   | Texto     | Coincidencia parcial                                            | `audit-filter-username`       |
| Operación | Selección | Todos, `CREATE`, `UPDATE`, `DELETE`, `EXECUTE`                  | `audit-filter-operation-type` |
| Sección   | Selección | Todos, `SECURITY`, `REPORTS`, `INTERFACES`, `CLUSTER`, `SYSTEM` | `audit-filter-section`        |
| Desde     | Fecha     | Inicio inclusivo del rango                                      | `audit-filter-date-from`      |
| Hasta     | Fecha     | Fin inclusivo del rango                                         | `audit-filter-date-to`        |

**Barra de acciones:**

| Acción       | Condición de disponibilidad    | `data-testid`         |
|--------------|--------------------------------|-----------------------|
| Filtrar      | Siempre disponible             | `audit-apply-filters` |
| Limpiar      | Siempre disponible             | `audit-clear-filters` |
| Detalle      | Requiere una fila seleccionada | `audit-view-detail`   |
| Exportar CSV | Siempre disponible             | `audit-export-csv`    |

- La selección de una fila alterna (seleccionar / deseleccionar) y mantiene la fila marcada en el listado.
- El detalle se abre pulsando el botón *Detalle* con una fila seleccionada o mediante doble clic sobre la fila.
- Al no haber resultados, el listado queda vacío y la exportación informa de que no hay datos.
- Los tamaños de página disponibles son 5, 10, 20 y 50; el valor inicial es 10.

### 2.4. Identificadores para pruebas (`data-testid`)

| Elemento              | `data-testid`                 |
|-----------------------|-------------------------------|
| Formulario de filtros | `audit-filter-form`           |
| Filtro de usuario     | `audit-filter-username`       |
| Filtro de operación   | `audit-filter-operation-type` |
| Filtro de sección     | `audit-filter-section`        |
| Filtro desde          | `audit-filter-date-from`      |
| Filtro hasta          | `audit-filter-date-to`        |
| Tabla de auditoría    | `audit-table`                 |
| Botón Filtrar         | `audit-apply-filters`         |
| Botón Limpiar         | `audit-clear-filters`         |
| Botón Detalle         | `audit-view-detail`           |
| Botón Exportar CSV    | `audit-export-csv`            |

### 2.5. Detalle de una entrada

El detalle muestra los mismos valores recibidos en el listado: fecha/hora, usuario, operación, sección, identificador de entidad, entidad y detalle. Todos los campos se presentan como texto no editable.

La operación se identifica visualmente por tipo: `CREATE`, `UPDATE`, `DELETE` o `EXECUTE`. La sección se presenta como una etiqueta independiente para facilitar la lectura de la trazabilidad.

### 2.6. Diagramas

#### 2.6.1. Flujo de consulta y exportación

```mermaid
flowchart TD
  A[Abre auditoria] --> B[Carga listado paginado]
  B --> C{Aplica filtros}
  C -->|Si| D[Reinicia en pagina uno]
  D --> B
  C -->|No| E{Abre detalle con boton o doble clic}
  E -->|Si| F[Muestra detalle]
  F --> G[Volver al listado]
  G --> B
  E -->|No| H{Exporta CSV}
  H -->|Si| I[Consulta todos los resultados filtrados]
  I --> J{Hay resultados}
  J -->|Si| K[Descarga CSV]
  J -->|No| L[Notifica que no hay datos]
```

---

## 3. Parte técnica

### 3.1. Componentes afectados

| Capa     | Elemento                        | Responsabilidad                                                                |
|----------|---------------------------------|--------------------------------------------------------------------------------|
| Frontend | `AuditListComponent`            | Estado de filtros, paginación, ordenación, detalle y exportación.              |
| Frontend | `AuditService`                  | Consultas paginadas, recuento y recuperación completa para exportación.        |
| Frontend | `TpDataTableComponent`          | Tabla reutilizable para ordenación, selección y paginación.                    |
| Frontend | `LocalDatePipe` y `DateService` | Presentación local de fechas y serialización para CSV.                         |
| Frontend | `NotificationService`           | Feedback de carga, error y progreso en la exportación.                         |
| Backend  | `AuditControllerImpl`           | Exposición de endpoints REST de consulta de registros.                         |
| Backend  | `AuditService`                  | Consulta por criterios y persistencia interna de entradas.                     |
| Backend  | `AuditAspect` y `@Auditable`    | Creación automática de registros al completar operaciones auditables.          |
| Domain   | `AuditLog`                      | Entidad append-only para guardar los eventos de auditoría.                     |
| Domain   | `AuditLogDTO` y `AuditCriteria` | Transporte de datos y criterios de consulta para la pantalla.                  |
| Security | `SecurityConfig`                | Protección de rutas de consulta y control de permisos del módulo de auditoría. |

### 3.2. Modelos de datos

#### Frontend (TypeScript)

```typescript
type OperationType = 'CREATE' | 'UPDATE' | 'DELETE' | 'EXECUTE';
type AuditSection = 'SECURITY' | 'REPORTS' | 'INTERFACES' | 'CLUSTER' | 'SYSTEM';

interface AuditLog {
  id: number;
  timestamp: string;
  username: string;
  operationType: OperationType;
  section: AuditSection;
  entityId: string;
  entityName: string;
  detail: string;
}

interface AuditCriteria {
  dateFrom?: string;
  dateTo?: string;
  username?: string;
  operationType?: OperationType;
  section?: AuditSection;
}
```

#### Backend DTOs (Java)

```java
public record AuditLogDTO(
    Long id,
    OffsetDateTime timestamp,
    String username,
    OperationType operationType,
    AuditSection section,
    String entityId,
    String entityName,
    String detail
) {}

public record AuditCriteria(
    OffsetDateTime fromDate,
    OffsetDateTime toDate,
    String username,
    OperationType operationType,
    AuditSection section
) {}
```

#### Entidades JPA

```java
@Entity
@Table(name = "audit_log")
public class AuditLog extends BaseEntity {
    @Column(nullable = false)
    private OffsetDateTime timestamp;

    @Column(nullable = false)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OperationType operationType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditSection section;

    @Column(nullable = false)
    private String entityName;
}
```

En backend, `AuditCriteria` representa los mismos criterios con fechas `OffsetDateTime` llamadas `fromDate` y `toDate`. `AuditLog` es una entidad append-only: sus campos se mapean con `updatable = false`.

### 3.3. Endpoints

Ruta base: `/api/v1/administration/audit`.

| Método y ruta | Descripción                                                                                                                   | Respuesta                      |
|---------------|-------------------------------------------------------------------------------------------------------------------------------|--------------------------------|
| `GET /`       | Listado paginado con filtros `fromDate`, `toDate`, `username`, `operationType`, `section` y parámetros `page`, `size`, `sort` | 200 OK con página de registros |
| `GET /count`  | Número de registros que cumplen los mismos filtros                                                                            | 200 OK con el total            |

No hay endpoints `POST`, `PUT`, `PATCH` ni `DELETE` para registros de auditoría.

### 3.4. Validaciones

- El usuario, la operación y la sección deben respetar los valores admitidos por el backend; los filtros no válidos se descartan antes de ejecutar la consulta.
- Los rangos de fecha deben ser coherentes: `fromDate` no puede ser posterior a `toDate`, y la consulta debe devolver un conjunto vacío si la selección no produce coincidencias.
- Las fechas del filtro son días locales del navegador (`YYYY-MM-DD`). `AuditService` (frontend) los envía como el rango UTC semiabierto `[fromDate, toDate)`: `fromDate` = 00:00 local del día inicial y `toDate` = 00:00 local del día siguiente al final, ambos en ISO-8601 UTC. El backend aplica `fromDate` inclusivo y `toDate` exclusivo, de modo que los días de cambio de hora (23 o 25 horas) se filtran completos. Ver [api-rest.md — Fechas y Zonas Horarias](../../../04-development/coding-guidelines/api-rest.md#fechas-y-zonas-horarias).
- La pantalla es de solo lectura; no se exponen endpoints ni acciones para crear, modificar ni borrar registros de auditoría.
- La autorización de acceso se verifica antes de consultar los registros y puede fallar si el usuario no tiene la acción correcta para la sección.

### 3.5. Exportación

- El botón de exportación funciona igual que en el resto de pantallas del módulo: está siempre disponible y exporta la totalidad de registros que cumplen los filtros activos.
- Para construir el CSV se reutiliza la misma consulta del listado contra los mismos métodos backend (`GET /api/v1/administration/audit` y `GET /api/v1/administration/audit/count`) con los filtros activos.
- La exportación incluye **todos los registros que cumplen los filtros activos**, no solo la página visible en pantalla.
- Si no existen filas coincidentes, la UI informa del caso y evita generar un archivo vacío.

### 3.6. Paginación, orden, filtros y exportación

- La tabla envía `page`, `size` y, cuando existe, `sort` con formato `campo,dirección`.
- Estado del listado en la URL (AC2.6): `?dateFrom=&dateTo=&username=&operationType=&section=&page=&size=&sort=`, gestionado con `ListUrlState` (patrón en [list-filters.md §7](../../../03-technical/frontend/list-filters.md#7-estado-del-listado-en-la-url)). La vista de detalle no se refleja en la URL.

### 3.7. Registro automático e inmutabilidad

1. Un método de negocio anotado con `@Auditable` completa su ejecución correctamente.
2. `AuditAspect` lo intercepta mediante `@AfterReturning` y obtiene el usuario autenticado; si no existe, utiliza `SYSTEM`.
3. El aspecto crea un `AuditLogEntry` con tipo de operación, sección, entidad, identificador y detalle disponible.
4. `AuditService.log()` establece la marca temporal UTC y persiste el registro.
5. Si el registro de auditoría falla, el aspecto registra el error técnico y no lo propaga a la operación de negocio.

Los detalles con texto traducible se guardan como clave (`detail_key`) y argumentos (`detail_args`, array JSON de textos); `AuditService` resuelve el texto al leer, en el idioma de la petición. En los registros de la aplicación (logs) el mismo mensaje se escribe siempre en inglés, nunca como clave. `AuditLogEntry.ofMessage(...)` y `AuditDetailContext.setMessage(...)` son los puntos de entrada; el detalle de texto libre queda para datos sin traducción.

La consulta de la pantalla utiliza el mismo servicio de dominio para filtrar y paginar, pero no interviene en la creación de registros ni permite su mutación.

---

## 4. Pruebas

### 4.1. Cobertura unitaria (backend)

| Ubicación                                                                                               | Alcance                                                                                                |
|---------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------|
| `core/src/test/java/org/myorganization/template/core/service/AuditServiceTest.java`                     | Consulta por criterios, mapeo de resultados, persistencia de una entrada y comportamiento de retención |
| `core/src/test/java/org/myorganization/template/core/service/AuditServiceImmutabilityPropertyTest.java` | Propiedades de inmutabilidad: ausencia de API pública de modificación y campos JPA no actualizables    |
| `core/src/test/java/org/myorganization/template/core/audit/AuditAspectTest.java`                        | Creación de entradas por el aspecto tras operaciones auditables                                        |
| `webapp/src/test/java/org/myorganization/template/webapp/integration/DateRangeFilterIntegrationTest.java` | Integración con PostgreSQL: rango `[fromDate, toDate)` en UTC sobre el día de 25 horas y rechazo de fechas sin zona |

### 4.2. Cobertura unitaria (frontend)

| Ubicación                                                                                     | Alcance                                                                                                         |
|-----------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------|
| `dashboard/src/app/core/services/audit.service.spec.ts`                                       | Construcción de peticiones paginadas, envío de filtros (rango de fechas UTC), exportación y recuento            |
| `dashboard/src/app/core/services/date.service.spec.ts`                                        | Conversión de día local a rango UTC, incluidos los días de 23 y 25 horas por cambio de hora                     |
| `dashboard/src/app/features/administration/pages/audit-list/audit-list.component.spec.ts`     | Carga inicial, filtros y rango inválido, limpieza, selección, detalle y Volver (AC3.4), exportación y sin datos |

### 4.3. Cobertura E2E (Playwright)

Ubicación: `dashboard/e2e/tests/administration/audit.spec.ts` (Page Object en `dashboard/e2e/pages/audit.page.ts`). Cada test se nombra con el caso que automatiza.

| Caso       | Test E2E                                                                                   | Comprobaciones principales                                                                                                   |
|------------|--------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------|
| TC-AUD-01  | `TC-AUD-01 should list audit logs read-only with sorting and pagination`                   | Tabla, filtros y 7 columnas; sin acciones CRUD; orden asc/desc (`aria-sort`); tamaños 5/10/20/50; página siguiente           |
| TC-AUD-02  | `TC-AUD-02 should filter by username, operation and section and reset on clear`            | Coincidencia parcial sin mayúsculas; todas las filas cumplen los filtros; vuelta a página 1; limpiar vacía campos y criterios |
| TC-AUD-03  | `TC-AUD-03 step 1`, `TC-AUD-03 step 2` y casos de rango vacío e invertido                  | Con zona del navegador `Pacific/Kiritimati` (UTC+14): `fromDate`/`toDate` en UTC, registros de hoy y hora mostrada en local  |
| TC-AUD-04  | `TC-AUD-04 should open the detail read-only and clear the selection on back` y doble clic  | Detalle con los datos de la fila y sin acciones CRUD; Volver restaura el listado sin selección                               |
| TC-AUD-05  | `TC-AUD-05 should export every filtered row to CSV…` y `…no data to export`                | `audit_YYYY-MM-DD.csv` con todas las filas filtradas (más que la página de 5); aviso y sin descarga si no hay datos           |
| TC-AUD-06  | `TC-AUD-06 should only expose read endpoints` (API)                                        | `GET` y `GET /count` 200; `POST`, `PUT`, `PATCH` y `DELETE` rechazados (403/405)                                             |
| TC-AUD-07  | `TC-AUD-07 should record the login as an EXECUTE/SECURITY audit entry`                     | El login por la UI genera una entrada `EXECUTE`/`SECURITY` posterior al inicio del test, visible en la pantalla             |

Cada caso de UI inicia sesión con el usuario administrador. Ese inicio de sesión genera la operación auditable `EXECUTE` en la sección `SECURITY`, que proporciona un registro conocido para las comprobaciones sin modificar el registro desde la pantalla de auditoría.

### 4.4. Datos de prueba

Los datos semilla de backend para registros de auditoría se encuentran en `domain/src/main/resources/db/changelog/data/v1.0.0/20250119-seed-local-audit-log.xml`.

### 4.5. Dependencias de ejecución

- Las consultas reales y la exportación requieren el backend de integración levantado y datos en la tabla `audit_log`.
- El usuario de prueba debe contar con `SYSTEM_LOG_READ`; de lo contrario, el guard de ruta impide el acceso a `/administration/audit`.
- Los filtros de fecha dependen de la zona horaria del navegador; el test E2E de TC-AUD-03 la fija con `timezoneId` para que el resultado sea determinista.

### 4.6. Casos de prueba detallados (TCY-AUD)

Catálogo de test cases derivado de los requisitos funcionales de auditoría (`RF-AUD-*`, `RNF-AUD-*`). Para el marco global de pruebas, variables (`{{BASE_URL_UI}}`, `{{BASE_URL_API}}`, `{{ADMIN_USER}}`, `{{TODAY}}`) y modelo de ejecución, consultar el [Plan Maestro de Pruebas](../../../specification/test-case.md).

Precondición del ciclo: usuario con `SYSTEM_LOG_READ`; tabla `audit_log` con datos (el propio login genera un registro `EXECUTE` en sección `SECURITY`). Pantalla de solo lectura.


#### TC-AUD-01 · Listado de solo lectura paginado

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional · **Traza:** RF-AUD-1 (AC1.1–AC1.3), RF-AUD-5 (AC5.2) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}` (genera un registro de auditoría conocido).
- **Teardown:** logout.

| # | Acción                                                             | Resultado esperado                                                                         |
|---|--------------------------------------------------------------------|--------------------------------------------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/administration/audit`                   | `audit-table` y los filtros son visibles; no existen acciones de crear, editar ni eliminar |
| 2 | Ordenar por una columna y cambiar el tamaño de página (5/10/20/50) | Ordenación y paginación funcionan                                                          |

#### TC-AUD-02 · Filtrado por usuario, operación y sección

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-AUD-2 (AC2.1–AC2.5) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                                                                                                                                             | Resultado esperado                                                |
|---|--------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------|
| 1 | Rellenar `audit-filter-username` = `{{ADMIN_USER}}`, `audit-filter-operation-type` = `EXECUTE`, `audit-filter-section` = `SECURITY` y pulsar `audit-apply-filters` | El listado muestra los registros coincidentes y vuelve a página 1 |
| 2 | Pulsar `audit-clear-filters`                                                                                                                                       | Se recarga la consulta sin criterios                              |

#### TC-AUD-03 · Filtrado por rango de fechas
- **Versión:** 1.1 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-AUD-2 (AC2.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                                                                                   | Resultado esperado                                                                                         |
|---|----------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------|
| 1 | Informar `audit-filter-date-from` = fecha de hace 7 días y `audit-filter-date-to` = `{{TODAY}}`, aplicar | Los registros se restringen al rango de días locales del navegador; incluye los registros de hoy          |
| 2 | Informar `audit-filter-date-from` = `audit-filter-date-to` = `{{TODAY}}`                                 | Solo se muestran registros de hoy en hora local (el login del setup aparece); las horas se ven en hora local |

#### TC-AUD-04 · Consulta de detalle

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-AUD-3 (AC3.1–AC3.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; al menos un registro en el listado.
- **Teardown:** logout.

| # | Acción                                  | Resultado esperado                                                     |
|---|-----------------------------------------|------------------------------------------------------------------------|
| 1 | Seleccionar la primera fila del listado | Se abre el detalle con todos los datos del registro, sin acciones CRUD |
| 2 | Pulsar *Volver*                         | Se restaura el listado y se elimina la selección                       |

#### TC-AUD-05 · Exportación CSV filtrada

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-AUD-4 (AC4.1–AC4.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** eliminar el fichero descargado; logout.

| # | Acción                                                                             | Resultado esperado                                                                   |
|---|------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| 1 | Filtrar por `audit-filter-username` = `{{ADMIN_USER}}` y pulsar `audit-export-csv` | Descarga `audit_{{TODAY}}.csv` con todos los registros filtrados (no solo la página) |
| 2 | Filtrar por un usuario inexistente y exportar                                      | Se notifica que no hay datos; sin descarga                                           |

#### TC-AUD-06 · Inmutabilidad del registro (API)

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Seguridad, Negativo, API · **Traza:** RF-AUD-5 (AC5.1), RNF-AUD-3 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** vía API con token de `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                                          | Resultado esperado                                                      |
|---|---------------------------------------------------------------------------------|-------------------------------------------------------------------------|
| 1 | `GET {{BASE_URL_API}}/api/v1/administration/audit` y `GET .../audit/count`      | 200 OK (son los únicos verbos expuestos)                                |
| 2 | Intentar `POST`, `PUT`, `PATCH` o `DELETE` sobre `/api/v1/administration/audit` | No existe endpoint de escritura; la operación se rechaza (no permitida) |

#### TC-AUD-07 · Registro automático de operación auditable

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional · **Traza:** RF-AUD-5 (AC5.3), RNF-AUD-4 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** vía API/UI. Partir sin sesión.
- **Teardown:** logout.

| # | Acción                                                            | Resultado esperado                                                      |
|---|-------------------------------------------------------------------|-------------------------------------------------------------------------|
| 1 | Iniciar sesión con `{{ADMIN_USER}}` (operación auditable)         | Tras completarse, se genera una entrada `EXECUTE` en sección `SECURITY` |
| 2 | Consultar la auditoría filtrando por `{{ADMIN_USER}}` y `EXECUTE` | Aparece el registro recién generado por el login                        |

---

## Referencias

- [Plan Maestro de Pruebas](../../../specification/test-case.md)
- [Requisitos](../../../specification/requirements.md)
- [Glosario](../../../specification/glossary.md)
- [Modelo de datos](../../../specification/data-model.md)
- [Módulo Administración](../administration.md)
- [Autenticación y Gestión de Sesión](../../login/authentication.md)
- [Seguridad (backend)](../../../03-technical/backend/security.md)
- [API (backend)](../../../03-technical/backend/api.md)
- [Diseño (frontend)](../../../03-technical/frontend/design-system.md)
