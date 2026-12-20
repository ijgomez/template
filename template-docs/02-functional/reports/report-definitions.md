# Definición de informes

Documentación funcional y técnica del motor de informes declarativo. Cada informe puede tener una **definición JSON** guardada en base de datos que declara sus filtros, su consulta SQL de solo lectura y las columnas de la tabla de resultados. El backend valida y ejecuta la consulta con parámetros enlazados y el dashboard genera el formulario de filtros y la tabla a partir de esa definición. Un administrador edita la definición desde la pantalla de definición del informe.

La ejecución y exportación por parte del usuario final se describen en [reports.md](reports.md); este documento cubre el motor, la definición y su administración.

- **Ruta frontend (administración):** `/reports/:id/definition` (`ReportDefinitionFormComponent`), protegida con `actionGuard` (`REPORT_DEFINITION_WRITE`).
- **Endpoints backend:** `/api/v1/reports/{id}/definition` (`ReportDefinitionController`) y los de ejecución de `/api/v1/reports` (`ReportController`).
- **Acceso:** leer, guardar y probar la definición exige `REPORT_DEFINITION_WRITE` (concedida al perfil Administrador en el entorno `local`). Ejecutar y exportar mantiene `REPORT_EXECUTE` y la pertenencia del informe al perfil.
- **Especificación de origen:** [requirements](../../../.kiro/specs/report-definition-engine/requirements.md) y [design](../../../.kiro/specs/report-definition-engine/design.md). Los identificadores `RF-n` / `RNF-n` de esos documentos se trazan con los `RF-RDE-*` / `RNF-RDE-*` de este.

---

## 1. Requisitos

Identificadores locales: `RF-RDE-*` (funcionales) y `RNF-RDE-*` (no funcionales).

### 1.1. Requisitos funcionales

#### RF-RDE-1: Almacenamiento y validación de la definición (spec RF-1)

**Descripción:** la definición se guarda en una tabla propia 1:1 con el informe, validada contra un JSON Schema.

**Criterios de aceptación:**

- AC1.1: Al crear o actualizar, una definición que no cumple el esquema o las reglas de coherencia se rechaza con `400` y la lista de errores.
- AC1.2: El documento incluye `schemaVersion` y se guarda en una columna `jsonb` (PostgreSQL) de `report_definition`.
- AC1.3: Un informe sin definición se comporta como antes (resultado placeholder) y la API lo marca con `withoutDefinition = true`.

#### RF-RDE-2: Filtros declarados (spec RF-2)

**Criterios de aceptación:**

- AC2.1: Tipos admitidos: `TEXT`, `NUMBER`, `DATE`, `BOOLEAN` y `SELECT` (lista fija `options` de cadenas).
- AC2.2: Cada filtro tiene `name` (identificador de parámetro), `label` (clave i18n), `type`, `required` y opcionalmente `defaultValue`.
- AC2.3: Se rechaza la definición si la consulta usa un parámetro `:x` sin filtro declarado o si un filtro no se usa en la consulta.
- AC2.4: `GET /{id}/filters` devuelve los filtros reales de la definición.

#### RF-RDE-3: Ejecución de la consulta (spec RF-3)

**Criterios de aceptación:**

- AC3.1: Antes de ejecutar se valida el acceso, la obligatoriedad de filtros y se convierte cada valor a su tipo; un valor no convertible responde `400`.
- AC3.2: Los valores se enlazan como parámetros nombrados; nunca se concatenan en el SQL. Un filtro opcional sin valor se enlaza como `NULL`.
- AC3.3: Paginación y orden en servidor. El orden (`sort=<campo>,<asc|desc>`, una sola columna) solo admite columnas `sortable` de la definición (lista blanca de orden); otro campo responde `400`. `size` se limita en silencio a `max-page-size` (100).
- AC3.4: La respuesta (`ReportResultDTO`) incluye filas, metadatos de columnas (`field`, `label`, `type`, `sortable`, `hidden`, `width`) y paginación (`totalElements`, `totalPages`, `size`, `number` base 0).
- AC3.5: `query.language` por defecto `SQL`; `HQL` se rechaza con `400` (no soportado aún). `query.dataSource` por defecto `default`; un datasource no configurado se rechaza al guardar. La definición no admite URL, usuario ni contraseña.

#### RF-RDE-4: Columnas de la tabla (spec RF-4)

**Criterios de aceptación:**

- AC4.1: Cada columna tiene `field` (`^[a-z_][a-z0-9_]*$`), `label` (clave i18n), `type` (`STRING`, `NUMBER`, `DATE`, `DATETIME`, `BOOLEAN`), `sortable` y opcionalmente `hidden` y `width`. El `field` se compara con el alias devuelto por la BD sin distinguir mayúsculas.
- AC4.2: Si un `field` no aparece en el resultado se devuelve `null` y se registra un aviso.
- AC4.3: El dashboard transforma cada columna en un `ColumnDef` de `tp-data-table` y formatea los valores según `type`; si `label` no es una clave i18n se muestra el texto tal cual.

#### RF-RDE-5: Pantalla de ejecución genérica (spec RF-5)

**Criterios de aceptación:**

- AC5.1: `report-list` genera los controles de filtro por tipo desde `getFilters` y valida los obligatorios; un obligatorio vacío marca el control con `aria-invalid="true"` y no lanza la ejecución.
- AC5.2: Los resultados se muestran con `tp-data-table` (sin selección). Cambiar página, tamaño u orden relanza la ejecución en servidor; cambiar tamaño u orden vuelve a la página 0.
- AC5.3: Filtros, página, tamaño y orden se restauran desde la URL (`ListUrlState`).
- AC5.4: La exportación CSV se genera en servidor con la misma consulta, filtros y columnas, sin paginar y con límite `max-export-rows`; si se supera, responde `400`.

#### RF-RDE-6: Administración de definiciones (spec RF-6)

**Criterios de aceptación:**

- AC6.1: `GET /{id}/definition` devuelve `200` con la definición, `204` si el informe no tiene definición y `404` si el informe no existe.
- AC6.2: `PUT /{id}/definition` valida y guarda (`200`) o responde `400` con los errores.
- AC6.3: `POST /{id}/definition/test` valida y ejecuta con un límite bajo de filas sin guardar.
- AC6.4: El formulario ofrece un editor de texto JSON, errores de validación visibles y confirmación de éxito. La lista de informes muestra el botón *Editar definición* solo con `REPORT_DEFINITION_WRITE`.

### 1.2. Requisitos no funcionales

- **RNF-RDE-1 (Seguridad de la consulta, spec RNF-1):**
  - Solo se acepta un único `SELECT`: sin `;` intermedio, DML/DDL, `INTO` ni funciones prohibidas (`pg_sleep`, `pg_read_file`, `dblink`, `COPY`…). La validación usa un parser SQL más análisis léxico.
  - La consulta se ejecuta en el datasource con nombre, con usuario de BD solo `SELECT`, conexión `readOnly` y `statement_timeout`.
  - Los errores SQL o del driver nunca llegan al cliente: respuesta `500` genérica y detalle solo en el log.
  - La exportación CSV neutraliza la inyección de fórmulas en los valores de texto que empiezan como una fórmula de hoja de cálculo; los números negativos se mantienen numéricos.
- **RNF-RDE-2 (Auditoría, spec RNF-2):** guardar y probar una definición se auditan con el hash SHA-256 del documento. Ejecución y exportación se registran en el logger `report.execution` (usuario, informe, parámetros enmascarados y truncados, duración).
- **RNF-RDE-3 (Compatibilidad y cluster, spec RNF-3):** se mantienen los endpoints y DTO existentes de `/api/v1/reports/**`; la implementación es stateless (sin caché local ni ficheros), apta para despliegue multinodo.
- **RNF-RDE-4 (Calidad, spec RNF-4):** pruebas unitarias de validador de definición, validador SQL, conversión de parámetros y ejecución; integración con Testcontainers contra PostgreSQL; interfaz conforme a WCAG 2.2 AA conservando el layout de las pantallas de informes.

---

## 2. Parte funcional

### 2.1. Objetivo

Permitir que un administrador defina informes tabulares sin desplegar código y que los usuarios los ejecuten con filtros, orden, paginación y exportación CSV desde una pantalla única.

### 2.2. Estructura de la definición

| Bloque    | Contenido                                                                                  |
|-----------|--------------------------------------------------------------------------------------------|
| `filters` | Lista de campos de filtro (`name`, `label`, `type`, `required`, `options`, `defaultValue`)  |
| `query`   | `language` (`SQL`), `dataSource` (nombre configurado en el servidor) y `text` (un `SELECT`) |
| `columns` | Lista de columnas (`field`, `label`, `type`, `sortable`, `hidden`, `width`)                |

Ejemplo mínimo:

```json
{
  "schemaVersion": 1,
  "filters": [
    { "name": "from", "label": "report.users.from", "type": "DATE", "required": true }
  ],
  "query": {
    "language": "SQL",
    "dataSource": "default",
    "text": "SELECT u.username AS username FROM users u WHERE u.created_at >= :from"
  },
  "columns": [
    { "field": "username", "label": "report.users.username", "type": "STRING", "sortable": true }
  ]
}
```

La semilla local incluye la definición del informe «Resumen de accesos».

### 2.3. Vistas

- **Ejecución** (`/reports/:id`, `report-list`): filtros dinámicos, barra de exportación y `tp-data-table` con orden y paginación en servidor. Descrita en [reports.md](reports.md).
- **Definición** (`/reports/:id/definition`, `report-definition-form`): editor JSON con acciones *Probar* y *Guardar*, lista de errores de validación y notificación de éxito.

### 2.4. Identificadores para pruebas (`data-testid`)

Los de la pantalla de ejecución están en [reports.md](reports.md#24-identificadores-para-pruebas-data-testid). La tabla de resultados usa los controles compartidos `pagination-page-size` y `pagination-next`. El Page Object `ReportDefinitionPage` (`dashboard/e2e/pages/`) agrupa los de la pantalla de definición.

### 2.5. Diagramas

#### 2.5.1. Flujo de ejecución

```mermaid
flowchart TD
    A["POST execute con filtros y Pageable"] --> B["Validar acceso al informe"]
    B --> C{"Tiene definicion"}
    C -->|No| P["Resultado placeholder<br/>withoutDefinition"]
    C -->|Si| D["Validar obligatorios y convertir tipos"]
    D --> E{"Orden en lista blanca"}
    E -->|No| X["400 Bad Request"]
    E -->|Si| F["Ejecutar COUNT y pagina<br/>en transaccion readOnly"]
    F --> G["ReportResultDTO"]
```

#### 2.5.2. Guardado de una definición

```mermaid
sequenceDiagram
    participant A as Administrador
    participant F as report-definition-form
    participant B as ReportDefinitionController
    participant S as ReportDefinitionService

    A->>F: Edita el JSON y pulsa Guardar
    F->>B: PUT /api/v1/reports/42/definition
    B->>S: save(42, documento)
    S->>S: Validar JSON Schema, SQL, parametros y datasource
    alt Definicion valida
        S->>S: Guardar y auditar con hash SHA-256
        S-->>F: 200
    else Definicion invalida
        S-->>F: 400 con lista de errores
    end
```

---

## 3. Parte técnica

### 3.1. Componentes afectados

| Capa      | Componente                                                         | Propósito                                                                                                   |
|-----------|--------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------|
| Domain    | `ReportDefinition`                                                 | Entidad 1:1 con `Report`; documento en `jsonb` vía `@JdbcTypeCode(SqlTypes.JSON)`                           |
| Domain    | `ReportDefinitionDocument`, `FilterDef`, `ColumnDef`, `QueryDef`   | Records del documento JSON                                                                                  |
| Domain    | `ReportColumnDTO`, `ReportResultDTO`, `ReportDefinitionDTO`        | Contrato de la API (`ReportResultDTO.withoutDefinition`); `SaveResult` y `TestResult` en guardado y prueba   |
| Domain    | `ReportFilterType`, `ReportColumnType`, `ReportQueryLanguage`      | Enumeraciones del documento                                                                                 |
| Core      | `ReportDefinitionValidator` + `ReportDefinitionCheck`              | JSON Schema (networknt) y coherencia; punto de extensión para comprobaciones adicionales                    |
| Core      | `SqlQueryValidator`, `SqlDialect`                                  | Un único `SELECT` (JSqlParser + análisis léxico), funciones prohibidas y paginación `LIMIT/OFFSET` (`POSTGRESQL`) |
| Core      | `ReportParameterConverter`                                         | Valores de filtro a tipos Java                                                                              |
| Core      | `ReportProperties`, `ReportDataSourceRegistry`, `ReportDataSourceCheck` | Configuración `template.reports.*`; pool Hikari `readOnly` por datasource; comprueba que el datasource existe |
| Core      | `ReportQueryExecutor`                                              | `COUNT`, orden por lista blanca, transacción `readOnly` propia, exportación con límite                      |
| Core      | `ReportDefinitionService`, `ReportService`, `ReportExecutionLog`   | Guardar y probar (auditados), filtros, ejecución, CSV y log de ejecución                                    |
| Webapp    | `ReportDefinitionController`, `ReportController`                   | Endpoints finos; `REPORT_DEFINITION_WRITE` en `SecurityConfig` antes de las reglas genéricas de informes    |
| Webapp    | `GlobalExceptionHandler`, `NativeQueryEnhancerSelector`            | `DataAccessException`/`SQLException` a `500` genérico; fija el *enhancer* de consultas nativas de Spring Data porque JSqlParser en el classpath cambia su parseo |
| Dashboard | `report-list`, `report-definition-form`, `ReportService`, `ReportDefinitionService` | Filtros por tipo, `tp-data-table`, `ListUrlState`, editor JSON, ruta con `actionGuard`           |

### 3.2. Modelo de datos

Tabla `report_definition` (Liquibase XML en `domain`):

| Columna          | Tipo                              | Notas                                              |
|------------------|-----------------------------------|----------------------------------------------------|
| `id`             | bigint                            | Secuencia `report_definition_seq`                  |
| `report_fk`      | bigint                            | FK `report_definition_report_FK`; única `report_definition_report_UK` |
| `schema_version` | integer                           | Versión del esquema del documento                  |
| `definition`     | `jsonb` (PostgreSQL) / `json` (H2) | Documento completo                                 |
| auditoría        | —                                 | Campos de `BaseEntity`                             |

La acción `REPORT_DEFINITION_WRITE` se crea en la carga maestra y se concede al perfil Administrador solo en el contexto `local`. Ver [database-model.md](../../03-technical/backend/database-model.md).

### 3.3. Endpoints

| Método HTTP | Ruta                                   | Respuesta                                                   | Permiso                    |
|-------------|----------------------------------------|-------------------------------------------------------------|----------------------------|
| `GET`       | `/api/v1/reports/{id}/filters`         | Filtros reales de la definición                             | `REPORT_READ` + perfil     |
| `POST`      | `/api/v1/reports/{id}/execute`         | `ReportResultDTO`; admite `page`, `size` y `sort=campo,dir` | `REPORT_EXECUTE` + perfil  |
| `POST`      | `/api/v1/reports/{id}/export/CSV`      | CSV real; `400` si se supera `max-export-rows`              | `REPORT_EXECUTE` + perfil  |
| `GET`       | `/api/v1/reports/{id}/definition`      | `200`, `204` sin definición, `404` informe inexistente      | `REPORT_DEFINITION_WRITE`  |
| `PUT`       | `/api/v1/reports/{id}/definition`      | `200` guardada; `400` con errores                           | `REPORT_DEFINITION_WRITE`  |
| `POST`      | `/api/v1/reports/{id}/definition/test` | Resultado de prueba con límite bajo de filas, sin guardar    | `REPORT_DEFINITION_WRITE`  |

### 3.4. Configuración (`template.reports.*`)

| Propiedad                                       | Valor por defecto | Descripción                                                                  |
|-------------------------------------------------|-------------------|------------------------------------------------------------------------------|
| `template.reports.statement-timeout`            | `30s`             | `statement_timeout` aplicado a cada conexión de informes                     |
| `template.reports.max-export-rows`              | `100000`          | Máximo de filas de una exportación; superarlo responde `400`                 |
| `template.reports.datasources.<nombre>.url`     | —                 | URL JDBC del datasource                                                      |
| `template.reports.datasources.<nombre>.username`| —                 | Usuario de BD con permisos solo `SELECT`                                     |
| `template.reports.datasources.<nombre>.password`| —                 | Contraseña (variable de entorno; nunca versionada)                           |
| `template.reports.datasources.<nombre>.dialect` | `POSTGRESQL`      | Dialecto SQL del datasource                                                  |

El datasource `default` es obligatorio salvo en `local` y `test`, donde reutiliza el datasource principal. En el perfil `dist` se alimenta con las variables `REPORTS_DS_DEFAULT_URL`, `REPORTS_DS_DEFAULT_USERNAME` y `REPORTS_DS_DEFAULT_PASSWORD`; `REPORTS_STATEMENT_TIMEOUT` y `REPORTS_MAX_EXPORT_ROWS` ajustan los límites. Ver [configuration.md](../../04-development/configuration.md).

### 3.5. Validaciones y errores

| Situación                                                              | Respuesta                                  |
|------------------------------------------------------------------------|--------------------------------------------|
| Definición inválida (esquema, SQL, parámetros, `HQL`, datasource)      | `400` con lista de errores                 |
| Filtro obligatorio ausente, valor no convertible u orden no permitido  | `400` `ValidationException`                |
| Informe no asignado al usuario                                         | `403` `AccessDeniedException`              |
| Informe inexistente                                                    | `404` `EntityNotFoundException`            |
| Exportación por encima de `max-export-rows`                            | `400` con mensaje de límite                |
| Timeout o error SQL en ejecución                                       | `500` genérico; detalle solo en el log     |

### 3.6. Dependencias

`core` incorpora `com.networknt:json-schema-validator` 1.5.9 y `com.github.jsqlparser:jsqlparser` 5.3, ambas gestionadas en el POM padre. Ver [maven.md](../../04-development/coding-guidelines/maven.md).

---

## 4. Pruebas

### 4.1. Cobertura unitaria e integración (backend)

| Ubicación                                    | Alcance                                                                                                                                  |
|----------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------|
| `core/src/test/java/.../service/`            | `ReportDefinitionValidator`, `SqlQueryValidator`, `ReportParameterConverter`, `ReportQueryExecutor`, `ReportDefinitionService` y `ReportService` (564 pruebas en `core`) |
| `webapp/src/test/java/.../controller/`       | `ReportController` y `ReportDefinitionController` (200/204/400/403/404)                                                                   |
| `webapp/src/test/java/.../integration/ReportDefinitionIntegrationTest.java` | Testcontainers + PostgreSQL: guardar y ejecutar una definición real                                                |
| `webapp/src/test/java/.../integration/ReportReadOnlyDatasourceIntegrationTest.java` | Testcontainers: un usuario solo `SELECT` ejecuta consultas y un `UPDATE` falla                                     |

### 4.2. Cobertura unitaria (frontend)

Specs de `report-list` (columnas a `ColumnDef`, formateo por tipo, `pageChange`/`pageSizeChange`/`sortChange`, vuelta a página 0), `report-definition-form`, `ReportService`, `ReportDefinitionService` y `tp-date-picker` (`describedBy`). El dashboard suma 1232 pruebas.

### 4.3. Cobertura E2E (Playwright)

Ubicación: `dashboard/e2e/tests/reports/report-definition.spec.ts`. Cubre `TC-RPT-13` a `TC-RPT-16` (ver 4.6).

### 4.4. Datos de prueba

Semilla local del informe «Resumen de accesos» con su definición, asignado al perfil Administrador, que además recibe `REPORT_DEFINITION_WRITE`. Los E2E crean un perfil y un usuario temporales con el informe asignado.

### 4.5. Dependencias de ejecución

- Backend en perfil `local` (el datasource `default` reutiliza el principal).
- Docker disponible para las pruebas con Testcontainers.
- Para los E2E, `REPORT_DEFINITION_WRITE` (administrador) y `REPORT_EXECUTE` + informe en el perfil (usuario ejecutor).

### 4.6. Casos de prueba detallados (TCY-RPT)

Continúan la numeración de [reports.md](reports.md#47-casos-de-prueba-detallados-tcy-rpt). Variables del [Plan Maestro de Pruebas](../../specification/test-case.md).

#### TC-RPT-13 · Guardar una definición válida

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-RDE-6 (AC6.2, AC6.4), RNF-RDE-2 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}` (con `REPORT_DEFINITION_WRITE`).
- **Teardown:** restaurar la definición semilla y guardarla; logout.

| # | Acción                                                                          | Resultado esperado                                  |
|---|---------------------------------------------------------------------------------|-----------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/reports/<id>/definition`                             | El editor muestra la definición actual              |
| 2 | Modificar el `width` de una columna y pulsar *Guardar*                          | `PUT` con `200`; se muestra la notificación de éxito y no hay errores |

#### TC-RPT-14 · Definición inválida muestra errores

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Negativo, E2E · **Traza:** RF-RDE-1 (AC1.1), RF-RDE-3 (AC3.5) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout (no se guarda nada).

| # | Acción                                                         | Resultado esperado                                                  |
|---|----------------------------------------------------------------|---------------------------------------------------------------------|
| 1 | Abrir la definición y cambiar `query.language` a `HQL`          | El editor acepta el texto                                           |
| 2 | Pulsar *Guardar*                                               | `400`; se muestra la lista de errores y no aparece la notificación de éxito |

#### TC-RPT-15 · Filtro obligatorio impide ejecutar

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Negativo, E2E · **Traza:** RF-RDE-5 (AC5.1), RF-RDE-3 (AC3.1) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** usuario con el informe asignado y `REPORT_READ` + `REPORT_EXECUTE`; login.
- **Teardown:** logout; eliminar usuario y perfil temporales.

| # | Acción                                                         | Resultado esperado                                                                        |
|---|----------------------------------------------------------------|-------------------------------------------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/reports/<id>` y pulsar *Ejecutar* sin informar `from` | El filtro `from` queda con `aria-invalid="true"`, no se envía `POST /execute` y no hay tabla |

#### TC-RPT-16 · Ejecutar con filtros, ordenar y exportar CSV

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-RDE-3 (AC3.3, AC3.4), RF-RDE-5 (AC5.2, AC5.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** igual que TC-RPT-15.
- **Teardown:** eliminar el CSV descargado; logout; eliminar usuario y perfil temporales.

| # | Acción                                                         | Resultado esperado                                                                         |
|---|----------------------------------------------------------------|--------------------------------------------------------------------------------------------|
| 1 | Informar `from` y pulsar *Ejecutar*                            | `tp-data-table` visible con al menos una fila                                              |
| 2 | Cambiar el tamaño de página a 5 y, si hay más páginas, ir a la siguiente | Nuevas llamadas `execute?size=5` y `page=1`                                      |
| 3 | Ordenar por la columna `username`                              | La petición lleva `sort=username` y `page=0`; la tabla sigue mostrando filas              |
| 4 | Pulsar exportar CSV                                            | Se descarga un CSV con las columnas de la definición, sin paginar                          |

### 4.7. Casos clave (matriz)

| Caso                                                          | Resultado esperado                                           |
|---------------------------------------------------------------|--------------------------------------------------------------|
| `sort` por campo fuera de la lista blanca                     | `400`; no se ejecuta la consulta                             |
| Consulta con `;`, `INSERT`, `SELECT INTO` o `pg_sleep`        | Definición rechazada al guardar (`400`)                      |
| `query.dataSource` no configurado                             | Definición rechazada al guardar (`400`)                      |
| Error SQL en ejecución                                        | `500` sin texto SQL ni mensaje del driver                    |
| Exportación con más filas que `max-export-rows`               | `400` con mensaje de límite                                  |
| Valor de texto de celda CSV que empieza como una fórmula      | Se neutraliza para evitar inyección de fórmulas              |
| `GET /{id}/definition` de un informe sin definición           | `204`                                                        |
| Informe sin definición ejecutado                              | Resultado placeholder con `withoutDefinition = true`         |
| Exportación TXT de un informe con definición                  | `ReportExportException` (solo CSV con definición)            |

---

## Referencias

- [Informes](reports.md)
- [Plan Maestro de Pruebas](../../specification/test-case.md)
- [Glosario](../../specification/glossary.md)
- [Modelo de datos funcional](../../specification/data-model.md)
- [Modelo de base de datos](../../03-technical/backend/database-model.md)
- [API (backend)](../../03-technical/backend/api.md)
- [Seguridad (backend)](../../03-technical/backend/security.md)
- [Configuración del entorno](../../04-development/configuration.md)
- [Gestión de dependencias Maven](../../04-development/coding-guidelines/maven.md)
