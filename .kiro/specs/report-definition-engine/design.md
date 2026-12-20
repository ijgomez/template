# Design Document
> Estado: Borrador (pendiente de implementar)
> Feature: `report-definition-engine`

## Overview

Motor de informes declarativo. Cada `Report` puede tener una **definición JSON**
(`filters`, `query`, `columns`) almacenada en BD. `ReportService` deja de usar
datos placeholder: carga la definición, valida y convierte los filtros, ejecuta
el SQL con `NamedParameterJdbcTemplate` sobre un `DataSource` de solo lectura y
devuelve filas y metadatos de columnas. El dashboard genera filtros y tabla
a partir de esos metadatos.

Decisiones principales:
- **SQL nativo** con parámetros nombrados: devuelve filas planas y permite apuntar a vistas de informes. El documento declara `language` (`SQL`/`HQL`) para no cambiar el esquema cuando se soporte HQL; en la primera fase solo se implementa `SQL`.
- **Datasource con nombre**: la definición referencia `dataSource` (por defecto `default`); URL y credenciales viven en la configuración del servidor y el dialecto se deduce de la conexión.
- **JSON en `jsonb`** validado con JSON Schema; sin XML.
- **Tabla propia `report_definition`** (1:1 con `report`) en lugar de una columna en `report`, para no cargar el JSON en los listados.
- **Doble defensa** para el SQL: validación sintáctica con parser y usuario de BD con solo `SELECT`.

## Architecture

Respeta el reactor `commons → domain → core → cluster → ws → dashboard → webapp`.

```mermaid
flowchart LR
  UI["Dashboard<br/>report-list con tp-data-table,<br/>report-definition-form"]
  C["webapp<br/>ReportController y<br/>ReportDefinitionController"]
  S["core<br/>ReportService y<br/>ReportDefinitionService"]
  V["core<br/>ReportDefinitionValidator y<br/>SqlQueryValidator"]
  X["core<br/>ReportQueryExecutor"]
  D["domain<br/>report_definition jsonb"]
  R["Datasource con nombre<br/>usuario SELECT"]
  UI --> C --> S
  S --> V
  S --> D
  S --> X --> R
```

| Capa      | Responsabilidad                                                                 |
|-----------|---------------------------------------------------------------------------------|
| `domain`  | Entidad `ReportDefinition`, DTO/records del documento, migración Liquibase XML. |
| `core`    | Validación, conversión de parámetros, ejecución, exportación CSV, auditoría.    |
| `webapp`  | Controladores finos (anotaciones solo en la interfaz), `SortWhitelist`, seguridad. |
| `dashboard` | Páginas de ejecución y de administración; componentes de filtros dinámicos.   |

La lógica de negocio (validación, ejecución) vive en `core`; `webapp` solo delega.

### Flujo de ejecución
1. `POST /api/v1/reports/{id}/execute` con filtros y `Pageable`.
2. `ReportService` valida acceso (`validateUserAccess`) y carga la definición.
3. `ReportDefinitionValidator` comprueba obligatorios y convierte valores por tipo.
4. `ReportQueryExecutor` envuelve la consulta: `SELECT * FROM (<query>) q ORDER BY <whitelist> LIMIT :limit OFFSET :offset`, más un `COUNT(*)` equivalente.
5. Se devuelve `ReportResultDTO` (filas, columnas, paginación).

## Components and Interfaces

### Backend
- `ReportDefinition` (entidad, `domain`): `report` (1:1), `definition` (`jsonb`), `schemaVersion`.
- `ReportDefinitionDocument` (records, `domain`): `schemaVersion`, `List<FilterDef> filters`, `QueryDef query` (`language`, `dataSource`, `text`), `List<ColumnDef> columns`.
- `ReportDefinitionRepository` (`core`).
- `ReportDefinitionService` (`core`): `findByReportId`, `save` (valida + audita), `test` (ejecuta con límite bajo).
- `ReportDefinitionValidator` (`core`): valida contra JSON Schema, coherencia filtros/parámetros, columnas únicas, `name` válido.
- `SqlQueryValidator` (`core`): recibe el `SqlDialect`; parser SQL (p. ej. JSqlParser, evaluar según la regla de starters/dependencias); admite un único `SELECT`, rechaza `INTO`, DML/DDL y lista negra de funciones.
- `ReportParameterConverter` (`core`): `Map<String,Object>` → tipos Java (`LocalDate`, `BigDecimal`, `Boolean`, `String`, opción de `select`).
- `ReportDataSourceRegistry` (`core`): resuelve el nombre de datasource a su `NamedParameterJdbcTemplate` y a su `SqlDialect` (`POSTGRESQL` inicialmente), según `template.reports.datasources.*`.
- `SqlDialect` (`core`): estrategia por motor para la paginación del envoltorio (`LIMIT/OFFSET`, `FETCH FIRST`), el dialecto del parser y la lista de funciones prohibidas.
- `ReportQueryExecutor` (`core`): obtiene el datasource del registro, `readOnly`, `statement_timeout`; delega el envoltorio de orden y paginación en `SqlDialect`.
- `ReportService` (modificado): `getFilters`, `execute`, `export` pasan a usar los componentes anteriores; `loadFilterDefinitions` lee la definición.

### Configuración
Propiedades `template.reports.datasources.<nombre>.*` (url, usuario, contraseña, dialecto opcional por entorno; el nombre `default` es obligatorio),
`template.reports.statement-timeout`,
`template.reports.max-export-rows`. Por defecto, en `local`/`test`, el
datasource `default` reutiliza el principal.

### API REST (`webapp`)
| Método | Ruta                                  | Descripción                                   | Acción |
|--------|---------------------------------------|-----------------------------------------------|--------|
| GET    | `/api/v1/reports/{id}/filters`        | Filtros reales de la definición (existente)   | informe asignado |
| POST   | `/api/v1/reports/{id}/execute`        | Ejecuta y devuelve filas + columnas (existente, contrato ampliado) | informe asignado |
| POST   | `/api/v1/reports/{id}/export/CSV`     | CSV desde la consulta real (existente)        | informe asignado |
| GET    | `/api/v1/reports/{id}/definition`     | Lee la definición                             | `REPORT_DEFINITION_WRITE` |
| PUT    | `/api/v1/reports/{id}/definition`     | Valida y guarda                               | `REPORT_DEFINITION_WRITE` |
| POST   | `/api/v1/reports/{id}/definition/test`| Valida y ejecuta con límite bajo, sin guardar | `REPORT_DEFINITION_WRITE` |

Los orden permitidos de `execute` salen de la definición; el de `/search` sigue
con `ALLOWED_SORT_FIELDS` basado en el metamodelo `Report_`.

### Frontend
No se crea una pantalla de ejecución nueva: se evoluciona `features/reports/pages/report-list` (ya tiene filtros con `tp-date-picker`, botones `TpExecuteButton`/`TpClearButton`, `ReportService.getFilters/execute/export`) para mantener su layout, y se sustituye su tabla y paginador artesanales por `tp-data-table`.

- `core/models/report.model.ts`: `ReportFilter` añade `BOOLEAN`, `defaultValue`; `ReportResult.columns` pasa de `string[]` a `ReportColumn[]` (`field`, `label`, `type`, `sortable`, `hidden`, `width`).
- `core/services/report.service.ts`: `execute(reportId, filters, page, size, sort?)` envía `sort=<field>,<dir>`; los valores de filtro siguen viajando como cadenas y el backend los convierte.
- `features/reports/components/report-filter-form/`: extrae del `report-list` el formulario dinámico por tipo si el componente crece.
- `features/reports/pages/report-definition-form/`: editor JSON de administración.
- `features/reports/services/report-definition.service.ts`.
- Botones con `tp-button`, modales con `tp-modal`, estado de lista en URL con `ListUrlState`.

#### Integración con `tp-data-table`
| `tp-data-table`            | Origen                                                                 |
|----------------------------|------------------------------------------------------------------------|
| `columns: ColumnDef[]`     | `ReportColumn` → `{ key: field, header: label, sortable, hidden, width }` |
| `data`                     | `rows`, con valores ya formateados por `type` (`DateService`, locale)   |
| `totalElements`            | `ReportResult.totalElements`                                            |
| `currentPage`, `pageSize`  | `ReportResult.number` (base 0) y `size`                                 |
| `pageSizes`                | Valores del componente (5, 10, 20, 50) (el servidor limita en silencio a 100) |
| `sortColumn`, `sortDirection`, `sortChange` | Orden de una sola columna; se envía como `sort=field,dir` |
| `pageChange`, `pageSizeChange` | Relanzan `execute`; el cambio de tamaño u orden vuelve a la página 0 |
| `loading`                  | Estado de ejecución                                                     |
| `selectable`               | `false` (las filas no tienen acción)                                    |
| `ariaLabel`, `testId`      | Nombre del informe y `data-testid` para E2E                             |

Como el componente muestra el valor de la celda tal cual, el formateo por tipo se hace al mapear las filas; no hace falta una plantilla `tpColumn` por columna.

## Data Models

### Tabla `report_definition` (Liquibase XML en `domain`)
| Columna          | Tipo         | Notas                                               |
|------------------|--------------|-----------------------------------------------------|
| `id`             | bigint       | Generador de IDs del proyecto                       |
| `report_fk`      | bigint       | FK a `report`, única (`report_definition_report_FK`) |
| `schema_version` | integer      | Versión del esquema del documento                   |
| `definition`     | jsonb        | Documento completo                                  |
| auditoría        | —            | Campos heredados de `BaseEntity`                    |

Respetar tablespaces/esquema `template` y regenerar `template-dist/sql/*.sql`
con `generate-sql.sh`. Añadir semillas `local` con una definición de ejemplo.

### Documento JSON
```json
{
  "schemaVersion": 1,
  "filters": [
    {"name": "from", "label": "report.users.from", "type": "DATE", "required": true},
    {"name": "status", "label": "report.users.status", "type": "SELECT",
     "options": ["ACTIVE", "LOCKED"]}
  ],
  "query": {
    "language": "SQL",
    "dataSource": "default",
    "text": "SELECT u.login AS login, u.created_at AS created_at FROM template.users u WHERE u.created_at >= :from AND (:status IS NULL OR u.status = :status)"
  },
  "columns": [
    {"field": "login", "label": "report.users.login", "type": "STRING", "sortable": true},
    {"field": "created_at", "label": "report.users.created", "type": "DATETIME", "sortable": true, "width": "180px"}
  ]
}
```

`language` y `dataSource` son opcionales (`SQL` y `default`). `language: HQL` se rechaza en esta iteración.

### Contrato de resultado
`ReportResultDTO { List<ReportColumnDTO> columns; List<Map<String,Object>> rows; long totalElements; int totalPages; int size; int number }`.
Extiende el `ReportResult` actual del dashboard (que hoy tiene `columns: string[]`), que pasará a `columns: ReportColumn[]`. `number` es base 0, como espera `tp-data-table`.
Las claves de cada fila coinciden con `columns[].field` en minúsculas; el ejecutor normaliza los alias devueltos por la BD.

## Correctness Properties

### Property 1: Los valores nunca se interpolan en el SQL
Para cualquier mapa de filtros, el texto SQL ejecutado es idéntico al de la definición (más el envoltorio de orden/paginación) y los valores solo viajan como parámetros enlazados.

**Validates: Requirements 1.3, 2.2** (RF-3.2)

### Property 2: Solo se ejecuta un SELECT de solo lectura
Para cualquier texto de consulta, `SqlQueryValidator` lo acepta únicamente si es un único `SELECT` sin `INTO`, DML/DDL ni funciones prohibidas; cualquier otro texto se rechaza al guardar y, por defensa en profundidad, también al ejecutar.

**Validates: Requirements 2.1** (RNF-1.1)

### Property 3: El orden está limitado por la lista blanca
Para cualquier parámetro `sort`, solo los campos `sortable` de la definición llegan a `ORDER BY`; cualquier otro produce HTTP 400 y no ejecuta la consulta.

**Validates: Requirements 1.3** (RF-3.3)

### Property 4: Filtros y parámetros son coherentes
Una definición guardada cumple: el conjunto de parámetros `:x` de la consulta es igual al conjunto de `name` de los filtros.

**Validates: Requirements 1.2, 1.3** (RF-2.3)

### Property 5: Conversión de tipos total
Para cada tipo de filtro, un valor válido se convierte a su tipo Java y un valor inválido produce un error de validación (HTTP 400), nunca una excepción SQL.

**Validates: Requirements 1.3** (RF-3.1)

### Property 6: Acceso y obligatorios antes de ejecutar
Un usuario sin el informe asignado, o sin algún filtro obligatorio, no provoca ninguna ejecución SQL.

**Validates: Requirements 1.3** (RF-3.1)

### Property 7: Los errores no filtran SQL
Ante un fallo de ejecución, el cuerpo de la respuesta no contiene el texto de la consulta ni el mensaje del driver.

**Validates: Requirements 2.4** (RNF-1.4)

### Property 8: El datasource solo puede ser uno configurado
Para cualquier valor de `dataSource`, la definición solo se guarda y ejecuta si coincide con un datasource declarado en el servidor; la definición nunca contiene credenciales ni URL.

**Validates: Requirements 1.6, 1.7, 1.8** (RF-3.7, RF-3.8)

### Property 9: Las columnas encajan en `tp-data-table`
Para cualquier definición válida, cada `field` es un identificador en minúsculas sin puntos y toda fila devuelta contiene exactamente esas claves, de modo que `tp-data-table` puede leer cada celda por clave directa y la paginación base 0 coincide con `Pageable`.

**Validates: Requirements 1.4, 1.5** (RF-3.4, RF-4.1)

## Error Handling

| Situación                                  | Respuesta |
|--------------------------------------------|-----------|
| Definición inválida (schema, SQL, parámetros, `HQL`, datasource desconocido) | 400 con lista de errores (sin texto del driver) |
| Informe inexistente                        | 404 `EntityNotFoundException` |
| Informe no asignado al usuario             | 403 `AccessDeniedException` |
| Filtro obligatorio ausente o valor no convertible | 400 `ValidationException` |
| Orden por campo no permitido               | 400 `ValidationException` |
| Timeout o error SQL en ejecución           | 500 genérico; detalle solo en log; mensaje i18n en el dashboard |
| Exportación por encima de `max-export-rows` | 400 con mensaje de límite |

## Testing Strategy

- **Unitarios (`core`)**: `ReportDefinitionValidatorTest`, `SqlQueryValidatorTest` (casos: `;`, `INSERT`, `SELECT INTO`, `pg_sleep`, comentarios, subconsultas válidas), `ReportParameterConverterTest`, `ReportQueryExecutorTest` y `ReportServiceTest` ampliado.
- **Propiedades**: pruebas parametrizadas para las Properties 2, 4 y 5 con un corpus amplio de entradas.
- **Integración (`webapp`, Testcontainers)**: ejecución real contra PostgreSQL con una definición semilla, usuario de BD con solo `SELECT` y comprobación de que un `UPDATE` falla.
- **Controladores**: pruebas de permisos y de `SortWhitelist`.
- **Frontend**: specs de `report-list` (columnas mapeadas a `ColumnDef`, formateo por tipo, `pageChange`/`pageSizeChange`/`sortChange` relanzan la ejecución, vuelta a página 0 al ordenar), `report-definition-form` y `report.service`; ejecutar con el comando de spec único del dashboard.
- **E2E Playwright**: ejecutar informe con filtros y verificar tabla, orden, exportación CSV y trazabilidad TC en `template-docs/02-functional`.
- **Documentación**: nuevo doc funcional en `template-docs/02-functional` con sus índices.
