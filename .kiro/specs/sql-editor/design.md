# Design Document

## Overview

El editor SQL añade a Administración una pantalla donde un usuario con la acción `SQL_EDITOR_EXECUTE` escribe o carga uno o varios scripts SQL, los ejecuta contra la base de datos de la aplicación y ve el resultado: una tabla por cada `SELECT` y un área de texto por cada `INSERT`, `UPDATE` o `DELETE`. Cada ejecución queda en la auditoría y en un histórico por usuario desde el que se puede recargar o reejecutar.

### Decisiones clave

| Decisión | Motivo |
|----------|--------|
| Solo DML (`SELECT`, `INSERT`, `UPDATE`, `DELETE`); todo lo demás se rechaza antes de ejecutar nada. | Acordado con el usuario: lectura y escritura con salvaguardas. |
| El texto se divide con un tokenizador propio (literales, identificadores entrecomillados, comentarios y `$$`) y cada sentencia se valida con JSqlParser. Si el parser no entiende una sentencia, se rechaza (fail closed). | Es el mismo enfoque de `SqlQueryValidator` de informes; reutiliza `SqlDialect.isForbiddenFunction` y la dependencia JSqlParser de `core`. |
| Las sentencias `SELECT` se validan con `SqlQueryValidator.validate(...)`, ya existente. | Evita duplicar reglas (`INTO`, `FOR UPDATE`, funciones prohibidas, CTE con DML). |
| Todas las sentencias de una petición corren en una sola transacción sobre el `DataSource` principal. Un fallo revierte todo. | Evita efectos parciales (Requirement 4). |
| Auditoría e histórico se escriben con `REQUIRES_NEW`, fuera de la transacción de las sentencias. | Deben persistir aunque las sentencias se reviertan o se rechacen (Requirements 8 y 10). |
| La auditoría no usa `@Auditable`. El orquestador llama directamente a `AuditService.log`. | `AuditAspect` solo registra llamadas que terminan bien (`@AfterReturning`), y aquí hay que registrar también rechazos y fallos. Es el mismo motivo por el que `ReportExecutionLog` no usa `@Auditable`. |
| Un error SQL de ejecución se devuelve con HTTP 200 y `status = FAILED`; un rechazo de validación lanza `ValidationException` (HTTP 400). | La respuesta de un fallo debe llevar los resultados de las sentencias previas marcadas como revertidas (Requirement 4.3). |
| El histórico guarda `username` como texto, sin clave foránea. | Igual que `audit_log`: sobrevive al borrado del usuario y evita un acoplamiento con `users`. |
| `RETURNING` queda fuera de esta iteración y se rechaza. | Mantiene la separación tabla (`SELECT`) y recuento (`INSERT`/`UPDATE`/`DELETE`). |
| La acción se siembra con un changeset nuevo y solo se concede automáticamente al perfil Administrador en el contexto `local`. | En entornos desplegados no se siembra el perfil Administrador (SEC-01); el permiso se asigna desde la pantalla de perfiles. |

### Riesgo residual

El control sintáctico no sustituye a los permisos de base de datos. Una sentencia `SELECT` puede invocar funciones con efectos que no figuren en la lista de `SqlDialect`. Se recomienda que el usuario de base de datos de la aplicación tenga los mínimos privilegios y que la acción `SQL_EDITOR_EXECUTE` se asigne solo a administradores de confianza. La reversión de la transacción no deshace efectos fuera de ella (secuencias, `pg_notify`).

## Architecture

```mermaid
flowchart LR
    UI["SqlEditorComponent<br/>(dashboard)"] -->|POST execute| CTRL["SqlEditorControllerImpl<br/>(webapp)"]
    UI -->|GET/DELETE history| CTRL
    CTRL --> EXE["SqlEditorService<br/>(core)"]
    CTRL --> HIS["SqlEditorHistoryService<br/>(core)"]
    EXE --> SPL["SqlScriptSplitter"]
    EXE --> VAL["SqlEditorValidator"]
    VAL --> SQV["SqlQueryValidator<br/>(existente)"]
    EXE --> RUN["SqlEditorRunner"]
    RUN --> DB[("PostgreSQL<br/>DataSource principal")]
    EXE --> AUD["AuditService.log<br/>(REQUIRES_NEW)"]
    EXE --> HIS
    HIS --> REPO["SqlHistoryRepository"]
    REPO --> DB
```

```mermaid
sequenceDiagram
    participant U as Usuario
    participant C as SqlEditorControllerImpl
    participant S as SqlEditorService
    participant V as SqlEditorValidator
    participant R as SqlEditorRunner
    participant A as AuditService
    participant H as SqlEditorHistoryService
    U->>C: POST /execute {sql}
    C->>S: execute(sql, username)
    S->>V: split y validar
    alt rechazada
        S->>A: log(REJECTED)
        S->>H: save(REJECTED)
        S-->>C: ValidationException
        C-->>U: 400
    else valida
        S->>R: run(statements) en una transaccion
        alt correcta
            R-->>S: resultados, commit
        else fallo o timeout
            R-->>S: error, rollback
        end
        S->>A: log(SUCCESS o FAILED)
        S->>H: save(SUCCESS o FAILED)
        S-->>C: SqlExecutionResponseDTO
        C-->>U: 200
    end
```

### Reparto por módulo

| Módulo | Contenido |
|--------|-----------|
| `domain` | Entidad `SqlHistory`, DTOs, enums, changesets de Liquibase. Sin dependencias de Spring. |
| `core` | `SqlScriptSplitter`, `SqlEditorValidator`, `SqlEditorRunner`, `SqlEditorService`, `SqlEditorHistoryService`, `SqlHistoryRepository`, `SqlEditorProperties`. |
| `webapp` | `SqlEditorController` y `SqlEditorControllerImpl`, regla en `SecurityConfig`. Sin lógica de negocio. |
| `dashboard` | Feature `administration/pages/sql-editor`, `SqlEditorService` Angular, modelos, claves i18n, ruta y entrada de menú. |

## Components and Interfaces

### Backend (`core`)

| Clase | Responsabilidad |
|-------|-----------------|
| `SqlScriptSplitter` | Función pura `List<String> split(String script)`. Recorre el texto con un tokenizador que respeta `'...'`, `"..."`, `$tag$...$tag$`, `-- ...` y `/* ... */`. Descarta sentencias vacías y comentarios sueltos. Devuelve el texto de cada sentencia sin el `;` final. |
| `SqlEditorValidator` | `ValidatedStatement validate(String statement, int position)`. Clasifica por primera palabra clave (ignorando comentarios) en `QUERY`, `UPDATE` o `FORBIDDEN`. Para `QUERY` delega en `SqlQueryValidator.validate`. Para `INSERT`, `UPDATE` y `DELETE` parsea con JSqlParser y comprueba que el árbol sea `Insert`, `Update` o `Delete`, que no haya `RETURNING` ni funciones prohibidas de `SqlDialect`. |
| `SqlEditorRunner` | Ejecuta una lista de sentencias validadas con un `TransactionTemplate` sobre el `DataSource` principal. Por cada sentencia usa un `java.sql.Statement` con `setQueryTimeout(timeout)` y, para consultas, `setMaxRows(maxRows + 1)`. Convierte el `ResultSet` con `RowCollector`. |
| `RowCollector` | Clase pura que acumula como máximo `maxRows` filas y marca `truncated` si llega alguna más. |
| `SqlEditorService` | Orquestador: separa, valida, ejecuta, y registra auditoría e histórico en cada caso (correcto, rechazado, fallido). |
| `SqlEditorHistoryService` | `save(...)` con `REQUIRES_NEW`, `findByUser(username, pageable)` y `deleteOwn(id, username)`. |
| `SqlEditorProperties` | `@ConfigurationProperties("template.sql-editor")`: `max-rows`, `statement-timeout`, `max-script-length`. |

Propiedades nuevas, con el prefijo `template` como pide la convención del proyecto:

| Propiedad | Valor por defecto |
|-----------|-------------------|
| `template.sql-editor.max-rows` | `1000` |
| `template.sql-editor.statement-timeout` | `30s` |
| `template.sql-editor.max-script-length` | `100000` |

El límite de tamaño de fichero (1 MB) es una constante del frontend, porque el fichero se lee en el navegador.

### API REST (`webapp`)

Base: `/api/v1/administration/sql-editor`. Todas las rutas exigen `SQL_EDITOR_EXECUTE` mediante una regla en `SecurityConfig` (`hasAuthority`). Las anotaciones Spring van solo en la interfaz `SqlEditorController`.

| Método y ruta | Entrada | Salida |
|---------------|---------|--------|
| `POST /execute` | `SqlExecutionRequest { sql }` validado con `@NotBlank` y `@Size(max = 100000)` | 200 `SqlExecutionResponseDTO`; 400 si se rechaza; 401 y 403 por seguridad |
| `GET /history` | `page`, `size`, `sort` (lista permitida: `createdAt`, `status`, `durationMs`) | 200 `Page<SqlHistoryDTO>` solo del usuario autenticado |
| `DELETE /history/{id}` | `id` | 204; 404 si no existe o es de otro usuario |

La lista permitida de ordenación se aplica con `SortWhitelist.restrict`, como en los demás listados. El orden por defecto es `createdAt,desc`.

### Frontend (`dashboard`)

Estructura, siguiendo la convención por feature:

```text
features/administration/pages/sql-editor/
├── sql-editor.component.ts|html|scss|spec.ts
├── components/
│   ├── sql-result-table/        (tabla de un SELECT)
│   ├── sql-result-text/         (textarea de un INSERT, UPDATE o DELETE o de un error)
│   └── sql-history-panel/       (histórico: cargar, ejecutar, borrar)
core/services/sql-editor.service.ts
core/models/sql-editor.model.ts
```

| Elemento | Detalle |
|----------|---------|
| `SqlEditorComponent` | Standalone, `OnPush`. Signals: `sql`, `running`, `response`, `error`. Botones Ejecutar, Limpiar y Cargar fichero con los componentes `tp-*` existentes cuando aplique. Atajo Ctrl/Cmd+Enter. |
| `SqlEditorService` (Angular) | `execute(sql)`, `findHistory(page, size, sort)`, `deleteHistory(id)`. Única capa que usa `HttpClient`. |
| `validateSqlFile(name, size, content)` | Función pura en `shared/utils/sql-file.ts`. Devuelve `ok` o un código de error (`extension`, `size`, `length`). |
| Carga de fichero | `<input type="file" accept=".sql">` oculto. Se lee con `FileReader` o `File.text()` en el navegador. Si el editor ya tiene texto, se pide confirmación con `tp-modal` antes de reemplazar. No se llama al backend. |
| Tabla de resultados | Reutiliza `tp-data-table` con columnas dinámicas, como en la pantalla de informes. El valor `null` se muestra como `NULL` en cursiva. |
| Ruta | `sql-editor` en `administration.routes.ts` con `actionGuard` y `data.actions = ['SQL_EDITOR_EXECUTE']`. |
| Menú | Entrada `menu.administration.sqlEditor` con icono `terminal` y la acción `SQL_EDITOR_EXECUTE`. La acción se añade además a las listas de acciones del menú padre en `layout.component.ts` y de `app.routes.ts`. |
| i18n | Claves `sqlEditor.*` en todos los ficheros de `assets/i18n`. |
| Accesibilidad | `label` asociado al textarea, `aria-live="polite"` en la región de resultados, `role="alert"` en errores, tabla con `<caption>` y desplazamiento horizontal con `table-responsive`. Objetivo WCAG 2.2 AA. |
| `data-testid` | `sql-editor-input`, `sql-editor-execute`, `sql-editor-clear`, `sql-editor-load-file`, `sql-editor-result-{n}`, `sql-editor-error`, `sql-history-item-{id}`, `sql-history-load-{id}`, `sql-history-run-{id}`, `sql-history-delete-{id}`. |

## Data Models

### Tabla `sql_history`

Changeset `20261228-create-sql-history-table` en `migrations/v2.0.0/`, con el esquema y los tablespaces parametrizados, incluido en `db.changelog-master.xml`.

| Columna | Tipo | Notas |
|---------|------|-------|
| `id` | `BIGINT` | PK, secuencia `sql_history_seq` |
| `username` | `VARCHAR(100)` | No nula, usuario que ejecutó |
| `sql_text` | `TEXT` | No nula, texto completo recibido |
| `status` | `VARCHAR(20)` | `SUCCESS`, `REJECTED` o `FAILED` |
| `duration_ms` | `BIGINT` | No nula |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | UTC, por `BaseEntity` |
| `last_modified_at` | `TIMESTAMP WITH TIME ZONE` | UTC, por `BaseEntity` |

Índice `idx_sql_history_username_created` sobre `(username, created_at)` en el tablespace de índices. Rollback: elimina secuencia y tabla.

### Acción de seguridad

- Changeset `20261228-seed-sql-editor-execute-action` añadido a `data/v2.0.0/20261027-seed-actions.xml`: código `SQL_EDITOR_EXECUTE`, tipo `WRITE`, nombre "Administración > Editor SQL".
- Fichero nuevo `data/v2.0.0/20261228-seed-local-profile-admin-sql-editor.xml` (contexto `local`) que concede la acción al perfil Administrador con un `INSERT ... SELECT` idempotente, incluido en `db.changelog-local.xml`. Se hace así porque en bases locales ya creadas la semilla masiva de acciones ya se ejecutó.

### Entidad y DTOs

```java
@Entity @Table(name = "sql_history") @Getter @Setter
public class SqlHistory extends BaseEntity {
    @Column(name = "username", nullable = false, length = 100) private String username;
    @Column(name = "sql_text", nullable = false, columnDefinition = "text") private String sqlText;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 20) private SqlExecutionStatus status;
    @Column(name = "duration_ms", nullable = false) private Long durationMs;
}

public enum SqlExecutionStatus { SUCCESS, REJECTED, FAILED }
public enum SqlStatementType { QUERY, UPDATE }

public record SqlExecutionRequest(@NotBlank @Size(max = 100000) String sql) {}

public record SqlStatementResult(
    int position, String statement, SqlStatementType type,
    List<String> columns, List<List<Object>> rows, boolean truncated,
    Long affectedRows, long durationMs, boolean rolledBack) {}

public record SqlExecutionResponseDTO(
    SqlExecutionStatus status, long durationMs,
    List<SqlStatementResult> results, SqlStatementError error) {}

public record SqlStatementError(int position, String statement, String message) {}

public record SqlHistoryDTO(Long id, String sqlText, SqlExecutionStatus status,
    long durationMs, OffsetDateTime createdAt) {}
```

Los valores de las filas se serializan con Jackson: números y booleanos como tales, fechas en ISO-8601 UTC, `byte[]` como texto `\x...` y el resto como `toString()`. Un valor `null` se envía como `null`.

### Registro de auditoría

`AuditLogEntry(username, OperationType.EXECUTE, AuditSection.SYSTEM, entityId = id de la History_Entry, entityName = "SqlEditor", detail = "[STATUS] " + sql)`. El campo `detail` es `TEXT`, por lo que admite el límite de 100000 caracteres. No incluye filas devueltas.

## Error Handling

| Situación | Resultado |
|-----------|-----------|
| Cuerpo vacío o con más de 100000 caracteres | 400 por Bean Validation, y se registra en auditoría e histórico solo si llega al servicio. |
| Sin sentencias tras ignorar vacíos y comentarios | `ValidationException` (400), auditada y guardada como `REJECTED`. |
| Sentencia prohibida o no analizable | `ValidationException` (400) con la posición y un motivo genérico, sin ejecutar nada. No se incluye mensaje del parser. |
| Error SQL en una sentencia | Rollback. HTTP 200, `status = FAILED`, `error` con posición, texto de la sentencia y mensaje de la base de datos sin traza. Las sentencias previas se devuelven con `rolledBack = true`. |
| Timeout de sentencia | Se cancela la consulta, rollback y `error.message` genérico de tiempo agotado. |
| Más filas que `max-rows` | Se devuelven `max-rows` filas con `truncated = true`. |
| Fallo al escribir auditoría o histórico | Se captura y se registra con SLF4J. No cambia el resultado devuelto al usuario, igual que `AuditAspect`. |
| Sin autenticar | 401. Sin acción | 403. |
| Borrado de entrada ajena o inexistente | `EntityNotFoundException` (404), sin revelar si existe. |
| Orden por campo no permitido | 400 vía `SortWhitelist`. |

El mensaje de error SQL se obtiene de la causa raíz (`SQLException.getMessage()`) y se recorta a 1000 caracteres. Nunca se devuelve la traza de pila. El frontend muestra el error en un `textarea` de solo lectura con `role="alert"`, indica la sentencia que falló y el aviso de que no se aplicó ningún cambio.

## Testing Strategy

| Nivel | Qué cubre | Herramienta |
|-------|-----------|-------------|
| Propiedades backend | Propiedades 1 a 5 (separación, clasificación, rechazo total, construcciones inseguras y recolector de filas) | jqwik 1.9.2, mínimo 100 iteraciones |
| Propiedades frontend | Propiedades 6 y 7 (botón Ejecutar y validación de fichero) | fast-check 5, mínimo 100 iteraciones, Vitest |
| Unitarias backend | `SqlEditorService` con mocks: orden de auditoría e histórico en los tres estados, límite de longitud, no ejecución ante rechazo. `SqlEditorHistoryService`. | JUnit 5, Mockito, AssertJ, Instancio |
| Integración backend | `SqlEditorServiceIT` contra PostgreSQL con Testcontainers: orden, transacción única, rollback, commit, timeout con una consulta pesada, truncado, auditoría e histórico (incluida su supervivencia al rollback) y aislamiento entre usuarios. | `*IT.java`, Testcontainers |
| Controlador | 200, 400, 401, 403, 404 y orden no permitido; el cuerpo de error no contiene trazas. | MockMvc |
| Seguridad | Se añade `/api/v1/administration/sql-editor` al mapeo de `AuthorizationEnforcementProperties`. | jqwik existente |
| Arquitectura | Reglas existentes de capas y sufijos (`Service`, `ControllerImpl`). | ArchUnit |
| Componentes Angular | Renderizado de tabla, textarea, nulos, truncado, errores, carga de fichero con confirmación, histórico (cargar, ejecutar, borrar) y que cargar un fichero no lanza ninguna petición HTTP. | Vitest, Angular Testing Library |
| E2E | Ejecutar un `SELECT` (tabla) y un `UPDATE` (textarea); recargar desde el histórico. | Playwright, Page Object |
| Liquibase | Los changesets se aplican sobre PostgreSQL en los ITs. No se usa H2. | Testcontainers |

Los changesets son configuración y no llevan pruebas de propiedades. El renderizado y las rutas se prueban con ejemplos.

## Correctness Properties

Los criterios 8.7, 1.2, 11.8 y 12.x no son comprobables como propiedad y se cubren con revisión o pruebas de ejemplo.

### Property 1: Separación estable ante ruido

*For any* lista de sentencias SQL válidas (que pueden contener `;` dentro de literales, identificadores entrecomillados y comentarios), unirlas con `;` e intercalar `;` repetidos, espacios en blanco y comentarios sueltos, `SqlScriptSplitter.split` devuelve exactamente la misma lista de sentencias, en el mismo orden y sin elementos vacíos.

**Validates: Requirements 3.1, 3.2**

### Property 2: Clasificación por palabra clave

*For any* sentencia cuya primera palabra clave, tras ignorar comentarios y mayúsculas o minúsculas, sea `SELECT` o `WITH ... SELECT`, `SqlEditorValidator` la clasifica como `QUERY`; si es `INSERT`, `UPDATE` o `DELETE`, como `UPDATE`; y *for any* otra primera palabra clave, como `FORBIDDEN`.

**Validates: Requirements 3.3**

### Property 3: Un rechazo no ejecuta nada

*For any* script que contenga al menos una sentencia prohibida en cualquier posición, `SqlEditorService.execute` lanza `ValidationException` que identifica la posición de la primera sentencia prohibida y el ejecutor de sentencias recibe cero llamadas.

**Validates: Requirements 3.4**

### Property 4: Construcciones inseguras de SELECT siempre rechazadas

*For any* `SELECT` generado al que se añade `INTO`, `FOR UPDATE`, `FOR SHARE`, una CTE con `INSERT`, `UPDATE` o `DELETE`, o una llamada a una función prohibida de `SqlDialect` (incluso en subconsultas), `SqlEditorValidator` lo rechaza.

**Validates: Requirements 3.6**

### Property 5: Truncado de filas

*For any* número de filas `n >= 0` y límite `m >= 1`, `RowCollector` devuelve exactamente `min(n, m)` filas, conserva las primeras `min(n, m)` en su orden original, y `truncated` es verdadero si y solo si `n > m`.

**Validates: Requirements 4.7, 4.8**

### Property 6: El botón Ejecutar depende solo de que haya texto

*For any* cadena formada únicamente por espacios en blanco (incluida la vacía), el botón "Ejecutar" está deshabilitado, y *for any* cadena con al menos un carácter no blanco y sin ejecución en curso, está habilitado.

**Validates: Requirements 2.3**

### Property 7: Validación de ficheros SQL

*For any* nombre, tamaño y contenido de fichero, `validateSqlFile` acepta el fichero si y solo si el nombre termina en `.sql` (sin distinguir mayúsculas), el tamaño es como máximo 1 MB y el contenido tiene como máximo 100000 caracteres; en cualquier otro caso devuelve el código de error de la primera regla incumplida.

**Validates: Requirements 11.4, 11.5, 11.6**
