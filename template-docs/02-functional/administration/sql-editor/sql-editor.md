# Editor SQL
Documentación funcional y técnica de la pantalla del editor SQL, dentro del módulo de Administración. Permite escribir o cargar desde fichero uno o varios scripts SQL (`SELECT`, `INSERT`, `UPDATE`, `DELETE`), ejecutarlos contra la base de datos de la aplicación y consultar el resultado. Cada ejecución queda en la auditoría y en un histórico por usuario desde el que se puede recargar o reejecutar.
- **Ruta frontend:** `/administration/sql-editor`
- **Componentes:** `SqlEditorComponent`, `SqlResultTableComponent`, `SqlResultTextComponent` y `SqlHistoryPanelComponent`
- **Endpoint backend base:** `/api/v1/administration/sql-editor` (`SqlEditorController`)
- **Acceso:** toda la funcionalidad exige la acción `SQL_EDITOR_EXECUTE`
- **Especificación de origen:** [requirements](../../../../.kiro/specs/sql-editor/requirements.md) y [design](../../../../.kiro/specs/sql-editor/design.md)
> **Aviso de riesgo residual.** El control sintáctico no sustituye a los permisos de base de datos. Un `SELECT` puede invocar funciones con efectos que no figuren en la lista de funciones prohibidas, y la reversión de la transacción no deshace efectos externos a ella (secuencias, `pg_notify`). El usuario de base de datos de la aplicación debe tener los **permisos mínimos necesarios** y la acción `SQL_EDITOR_EXECUTE` debe asignarse solo a administradores de confianza.
---
## 1. Requisitos
Identificadores locales de este documento: `RF-SQL-*` (requisitos funcionales) y `RNF-SQL-*` (requisitos no funcionales). La correspondencia con los requisitos de la spec (`Requirement N`) se indica en cada uno.
### 1.1. Requisitos funcionales
#### RF-SQL-1: Acceso desde Administración
**Descripción:** el editor se abre desde el menú de Administración y solo para usuarios con la acción `SQL_EDITOR_EXECUTE` (Requirement 1).
**Criterios de aceptación:**
- AC1.1: La entrada "Editor SQL" del menú solo se muestra con `SQL_EDITOR_EXECUTE`.
- AC1.2: La pantalla se muestra en `/administration/sql-editor`.
- AC1.3: Sin la acción, el acceso directo a la ruta redirige a la página de acceso denegado.
#### RF-SQL-2: Campo de consultas
**Descripción:** el sistema ofrece un campo multilínea y los botones para ejecutar y limpiar (Requirement 2).
**Criterios de aceptación:**
- AC2.1: El botón *Ejecutar* está deshabilitado si el campo está vacío o solo tiene espacios.
- AC2.2: Durante una ejecución el botón se deshabilita y se muestra un indicador de progreso.
- AC2.3: *Limpiar* vacía el campo y los resultados.
- AC2.4: `Ctrl+Enter` (o `Cmd+Enter`) con el foco en el campo ejecuta el SQL.
#### RF-SQL-3: Validación y clasificación de sentencias
**Descripción:** el backend separa el texto en sentencias y solo admite DML (Requirement 3).
**Criterios de aceptación:**
- AC3.1: La separación por `;` ignora los `;` dentro de literales, identificadores entrecomillados, `$tag$...$tag$` y comentarios.
- AC3.2: Se ignoran las sentencias vacías y los comentarios sueltos.
- AC3.3: Cada sentencia se clasifica como consulta (`SELECT`), modificación (`INSERT`, `UPDATE`, `DELETE`) o prohibida (cualquier otra).
- AC3.4: Si hay una sentencia prohibida, se rechaza toda la petición sin ejecutar nada y el error identifica la sentencia.
- AC3.5: Un texto sin sentencias responde 400.
- AC3.6: Un `SELECT` con `INTO` o `FOR UPDATE`, un DML con `RETURNING` o una sentencia no analizable se rechazan.
#### RF-SQL-4: Ejecución controlada
**Descripción:** las sentencias se ejecutan en una única transacción con límites (Requirement 4).
**Criterios de aceptación:**
- AC4.1: Las sentencias se ejecutan en el orden escrito y dentro de una sola transacción.
- AC4.2: Si una falla, se revierte todo y se devuelve el error junto con las sentencias previas marcadas como revertidas.
- AC4.3: Si todas terminan bien, se confirma la transacción.
- AC4.4: Cada sentencia tiene un tiempo máximo (por defecto 30 s); al superarlo se cancela y se revierte.
- AC4.5: Una consulta devuelve como máximo `max-rows` filas (por defecto 1000) y se marca como truncada si hay más.
- AC4.6: Los límites se leen de propiedades `template.sql-editor.*`.
#### RF-SQL-5: Resultados
**Descripción:** el resultado se muestra por sentencia, en orden de ejecución (Requirements 5 y 6).
**Criterios de aceptación:**
- AC5.1: Un `SELECT` se muestra en una tabla con una columna por columna devuelta.
- AC5.2: Un valor nulo se muestra como `NULL`, distinguible de la cadena vacía.
- AC5.3: Sin filas se muestran los nombres de columna y "Sin resultados".
- AC5.4: Un resultado truncado muestra un aviso con el límite aplicado.
- AC5.5: Cada consulta muestra número de filas y tiempo; cada modificación, tipo de sentencia, filas afectadas y tiempo, en un área de texto de solo lectura.
#### RF-SQL-6: Gestión de errores
**Descripción:** los errores se muestran con claridad y sin detalles internos (Requirement 7).
**Criterios de aceptación:**
- AC6.1: El error se muestra en un área de texto de solo lectura con la posición y el texto de la sentencia que falló.
- AC6.2: Si hubo reversión, se indica que no se ha aplicado ningún cambio.
- AC6.3: La API devuelve el mensaje de la base de datos (recortado a 1000 caracteres) y nunca trazas de pila.
#### RF-SQL-7: Seguridad y auditoría
**Descripción:** solo usuarios autorizados ejecutan SQL y toda ejecución queda auditada (Requirement 8).
**Criterios de aceptación:**
- AC7.1: Sin autenticar se responde 401; sin `SQL_EDITOR_EXECUTE`, 403.
- AC7.2: Cada ejecución (correcta, rechazada o fallida) crea un registro de auditoría con usuario, fecha, SQL y resultado global, sin filas devueltas.
- AC7.3: El texto SQL se limita a 100000 caracteres.
- AC7.4: Un changeset de Liquibase siembra la acción y, en el contexto `local`, la asigna al perfil Administrador.
#### RF-SQL-8: Histórico de ejecuciones
**Descripción:** cada usuario conserva sus ejecuciones para reutilizarlas (Requirement 10).
**Criterios de aceptación:**
- AC8.1: Cada ejecución, incluidas las rechazadas y fallidas, guarda una entrada con SQL, usuario, fecha, resultado y duración, fuera de la transacción de las sentencias.
- AC8.2: El panel *Histórico* lista solo las entradas del usuario, de la más reciente a la más antigua y paginadas.
- AC8.3: *Cargar* vuelca el SQL en el campo sin ejecutarlo; *Ejecutar* lo vuelca y lo ejecuta como una ejecución nueva.
- AC8.4: *Eliminar* borra una entrada propia sin alterar la auditoría; una ajena responde 404.
- AC8.5: La ordenación solo admite `createdAt`, `status` y `durationMs`; otro campo responde 400.
#### RF-SQL-9: Carga de ficheros SQL
**Descripción:** el usuario puede cargar un fichero `.sql` en el campo de texto (Requirement 11).
**Criterios de aceptación:**
- AC9.1: El botón *Cargar fichero* abre el selector del navegador y vuelca el contenido sin ejecutarlo.
- AC9.2: Si el campo ya tiene SQL, se pide confirmación antes de reemplazarlo.
- AC9.3: Se rechaza un fichero sin extensión `.sql`, de más de 1 MB o con más de 100000 caracteres.
- AC9.4: El fichero se lee en el navegador y no se envía al backend hasta pulsar *Ejecutar*.
### 1.2. Requisitos no funcionales
- **RNF-SQL-1 (Autorización):** todos los endpoints exigen `SQL_EDITOR_EXECUTE` mediante una regla en `SecurityConfig`.
- **RNF-SQL-2 (Idioma):** todos los textos usan claves i18n `sqlEditor.*` y `menu.administration.sqlEditor`.
- **RNF-SQL-3 (Accesibilidad):** WCAG 2.2 AA: etiqueta asociada al campo, región de resultados con `aria-live` y `role="alert"` en errores.
- **RNF-SQL-4 (Diseño adaptable):** la tabla de resultados se desplaza horizontalmente sin romper el layout.
- **RNF-SQL-5 (Trazabilidad):** auditoría e histórico no incluyen filas devueltas; un fallo al escribirlos se registra en log y no altera la respuesta.
- **RNF-SQL-6 (Mínimo privilegio):** el usuario de base de datos de la aplicación debe tener los permisos mínimos necesarios (ver aviso de riesgo residual).
---
## 2. Parte funcional
### 2.1. Objetivo
Permitir a administradores de confianza consultar y modificar datos sin salir de la aplicación, con salvaguardas:
- Solo DML; cualquier otra sentencia se rechaza antes de ejecutar nada.
- Transacción única con reversión ante fallo.
- Límites de filas y de tiempo.
- Auditoría e histórico de cada ejecución.
### 2.2. Estructura de la pantalla
```text
+---------------------------------------------------------------------+
| Editor SQL                                                          |
+---------------------------------------------------------------------+
| [ textarea multilínea con etiqueta ]                                |
| [Ejecutar] [Limpiar] [Cargar fichero]                               |
+---------------------------------------------------------------------+
| Resultados (aria-live)                                              |
|  #1 SELECT  -> tabla, filas y tiempo, aviso de truncado             |
|  #2 UPDATE  -> textarea solo lectura: tipo, filas afectadas, tiempo |
|  Error      -> textarea solo lectura con role alert                 |
+---------------------------------------------------------------------+
| Histórico: fecha | estado | duración | [Cargar] [Ejecutar] [Eliminar] |
| < 1 2 3 >                                                           |
+---------------------------------------------------------------------+
```
### 2.3. Estados de una ejecución
| Estado     | Significado                                                       | Respuesta HTTP |
|------------|-------------------------------------------------------------------|----------------|
| `SUCCESS`  | Todas las sentencias se ejecutaron y se confirmó la transacción.  | 200            |
| `FAILED`   | Una sentencia falló o superó el tiempo; se revirtió todo.         | 200 con `error` |
| `REJECTED` | La validación rechazó el texto; no se ejecutó nada.               | 400            |
### 2.4. Reglas de negocio
| Regla                | Valor                                                                 |
|----------------------|-----------------------------------------------------------------------|
| Sentencias admitidas | `SELECT`, `INSERT`, `UPDATE`, `DELETE`                                |
| Prohibido            | DDL (`DROP`, `ALTER`, `TRUNCATE`, `CREATE`), `GRANT`, `CALL`, `COPY`, `SELECT ... INTO`, `FOR UPDATE`, `RETURNING` |
| Longitud máxima      | 100000 caracteres (`template.sql-editor.max-script-length`)           |
| Filas máximas        | 1000 (`template.sql-editor.max-rows`)                                 |
| Tiempo por sentencia | 30 s (`template.sql-editor.statement-timeout`)                        |
| Fichero SQL          | Extensión `.sql`, máximo 1 MB (constante del frontend)                |
### 2.5. Identificadores para pruebas (`data-testid`)
| Elemento                     | `data-testid`                                  |
|------------------------------|------------------------------------------------|
| Campo de SQL                 | `sql-editor-input`                             |
| Botón Ejecutar               | `sql-editor-execute`                           |
| Botón Limpiar                | `sql-editor-clear`                             |
| Botón Cargar fichero         | `sql-editor-load-file`                         |
| Entrada de fichero           | `sql-editor-file-input`                        |
| Error de fichero             | `sql-editor-file-error`                        |
| Confirmar / cancelar reemplazo | `sql-editor-replace-confirm` / `sql-editor-replace-cancel` |
| Indicador de progreso        | `sql-editor-progress`                          |
| Región de resultados         | `sql-editor-results`                           |
| Entrada del histórico        | `sql-history-item-{id}`                        |
| Acciones del histórico       | `sql-history-load-{id}`, `sql-history-run-{id}`, `sql-history-delete-{id}` |
### 2.6. Diagramas
#### 2.6.1. Flujo de una ejecución
```mermaid
sequenceDiagram
  participant U as Usuario
  participant C as SqlEditorControllerImpl
  participant S as SqlEditorService
  participant R as SqlEditorRunner
  participant A as Auditoria e historico
  U->>C: POST execute con sql
  C->>S: execute
  S->>S: separar y validar
  alt rechazada
    S->>A: registrar REJECTED
    S-->>C: ValidationException
    C-->>U: 400
  else valida
    S->>R: ejecutar en una transaccion
    R-->>S: resultados o error con rollback
    S->>A: registrar SUCCESS o FAILED
    S-->>C: respuesta
    C-->>U: 200
  end
```
#### 2.6.2. Decisión por sentencia
```mermaid
flowchart TD
  A["Texto SQL"] --> B["Separar en sentencias"]
  B --> C{"Alguna prohibida"}
  C -->|Si| D["Rechazar todo y no ejecutar nada"]
  C -->|No| E["Ejecutar en una transaccion"]
  E --> F{"Alguna falla o supera el tiempo"}
  F -->|Si| G["Rollback y devolver error"]
  F -->|No| H["Commit y devolver resultados"]
```
### 2.7. Mensajes y notificaciones
- Los errores de validación y ejecución se muestran en el área de resultados (`role="alert"`), no mediante notificaciones emergentes.
- La sustitución del contenido del campo por un fichero cargado solicita confirmación mediante `tp-modal`.
---
## 3. Parte técnica
### 3.1. Componentes afectados
| Capa     | Elemento                                   | Responsabilidad                                                                    |
|----------|--------------------------------------------|------------------------------------------------------------------------------------|
| Frontend | `SqlEditorComponent`                       | Campo, botones, atajo de teclado, carga de fichero y orquestación de resultados.   |
| Frontend | `SqlResultTableComponent`                  | Tabla de un `SELECT` (nulos, truncado, recuento y tiempo).                         |
| Frontend | `SqlResultTextComponent`                   | Área de texto de solo lectura para DML y errores.                                  |
| Frontend | `SqlHistoryPanelComponent`                 | Histórico paginado con cargar, ejecutar y eliminar.                                |
| Frontend | `SqlEditorService` y `validateSqlFile`     | Llamadas HTTP y validación pura de ficheros (`shared/utils/sql-file.ts`).          |
| Backend  | `SqlEditorControllerImpl`                  | Endpoints REST; sin lógica de negocio.                                             |
| Backend  | `SqlEditorService`                         | Orquesta separación, validación, ejecución, auditoría e histórico.                 |
| Backend  | `SqlScriptSplitter`, `SqlEditorValidator`  | Tokenizador de sentencias y clasificación/validación (JSqlParser, `SqlQueryValidator`). |
| Backend  | `SqlEditorRunner`, `RowCollector`          | Ejecución transaccional con timeout y límite de filas.                             |
| Backend  | `SqlEditorHistoryService`, `SqlHistoryRepository` | Persistencia del histórico (`REQUIRES_NEW`).                                |
| Domain   | `SqlHistory`, DTOs y enums                 | Entidad y contratos; sin dependencias de Spring.                                   |
| Security | `SecurityConfig`                           | `hasAuthority("SQL_EDITOR_EXECUTE")` para `/api/v1/administration/sql-editor/**`.  |
### 3.2. Modelos de datos
#### Backend DTOs (Java)
```java
public record SqlExecutionRequest(@NotBlank @Size(max = 100000) String sql) {}
public record SqlStatementResult(int position, String statement, SqlStatementType type,
    List<String> columns, List<List<Object>> rows, boolean truncated,
    Long affectedRows, long durationMs, boolean rolledBack) {}
public record SqlStatementError(int position, String statement, String message) {}
public record SqlExecutionResponseDTO(SqlExecutionStatus status, long durationMs,
    List<SqlStatementResult> results, SqlStatementError error) {}
public record SqlHistoryDTO(Long id, String sqlText, SqlExecutionStatus status,
    long durationMs, OffsetDateTime createdAt) {}
```
#### Tabla `sql_history`
Changeset `20261228-create-sql-history-table` (`migrations/v2.0.0/`), secuencia `sql_history_seq` e índice `idx_sql_history_username_created` sobre `(username, created_at)`.
| Columna            | Tipo                       | Notas                                   |
|--------------------|----------------------------|-----------------------------------------|
| `id`               | `BIGINT`                   | PK, secuencia `sql_history_seq`         |
| `username`         | `VARCHAR(100)`             | Texto, sin clave foránea                |
| `sql_text`         | `TEXT`                     | Texto completo recibido                 |
| `status`           | `VARCHAR(20)`              | `SUCCESS`, `REJECTED` o `FAILED`        |
| `duration_ms`      | `BIGINT`                   | Duración de la ejecución                |
| `created_at`       | `TIMESTAMP WITH TIME ZONE` | UTC, por `BaseEntity`                   |
| `last_modified_at` | `TIMESTAMP WITH TIME ZONE` | UTC, por `BaseEntity`                   |
### 3.3. Endpoints
Base: `/api/v1/administration/sql-editor`. Todos exigen `SQL_EDITOR_EXECUTE`.
| Método y ruta           | Descripción                                             | Respuestas              |
|-------------------------|---------------------------------------------------------|-------------------------|
| `POST /execute`         | Ejecuta el script del cuerpo `{ sql }`                  | 200, 400, 401, 403      |
| `GET /history`          | Histórico del usuario autenticado (`page`, `size`, `sort`) | 200, 400, 401, 403   |
| `DELETE /history/{id}`  | Elimina una entrada propia                              | 204, 401, 403, 404      |
### 3.4. Validaciones
- Bean Validation en `SqlExecutionRequest`: no en blanco y como máximo 100000 caracteres.
- `SqlEditorValidator`: los `SELECT` pasan por `SqlQueryValidator.validate`; `INSERT`, `UPDATE` y `DELETE` se parsean con JSqlParser y se rechazan `RETURNING`, funciones prohibidas de `SqlDialect` y lo no analizable (fail closed). Los mensajes son genéricos, sin texto del parser.
- Ordenación del histórico con `SortWhitelist` (`createdAt`, `status`, `durationMs`; por defecto `createdAt,desc`).
### 3.5. Seguridad y permisos
- Acción `SQL_EDITOR_EXECUTE` (tipo `WRITE`, nombre "Administración > Editor SQL"), sembrada en `data/v2.0.0/20261027-seed-actions.xml` (changeset `20261228-seed-sql-editor-execute-action`).
- Asignación al perfil Administrador solo en el contexto `local` (`20261228-seed-local-profile-admin-sql-editor.xml`); en otros entornos se asigna desde la pantalla de perfiles.
- Ruta frontend con `actionGuard` y entrada de menú condicionada a la acción.
- Ver el aviso de riesgo residual al inicio del documento.
### 3.6. Reglas de comportamiento relevantes
- **Auditoría sin `@Auditable`:** `AuditAspect` solo registra llamadas que terminan bien; el servicio llama directamente a `AuditService.log` (`EXECUTE`, sección `SYSTEM`, entidad `SqlEditor`) para registrar también rechazos y fallos.
- **Histórico fuera de la transacción:** `REQUIRES_NEW`, de modo que la reversión no elimina la entrada.
- **Error SQL con HTTP 200:** la respuesta lleva `status = FAILED` y las sentencias previas con `rolledBack = true`.
- **Borrado de entrada ajena:** `EntityNotFoundException` (404), sin revelar si existe.
- **Valores de fila:** números y booleanos nativos, fechas ISO-8601 UTC, `byte[]` como texto `\x...`, resto como `toString()`.
- **Configuración:** `template.sql-editor.max-rows`, `statement-timeout` y `max-script-length` en `application.yml`.
---
## 4. Pruebas
### 4.1. Cobertura unitaria y de integración (backend)
| Ubicación                                                                           | Alcance                                                                         |
|-------------------------------------------------------------------------------------|---------------------------------------------------------------------------------|
| `core/.../service/SqlScriptSplitterPropertyTest`                                    | Propiedad 1: separación estable ante ruido                                      |
| `core/.../service/SqlEditorValidatorClassifyPropertyTest`                           | Propiedad 2: clasificación por palabra clave                                    |
| `core/.../service/SqlEditorServiceRejectionPropertyTest`                            | Propiedad 3: un rechazo no ejecuta nada                                         |
| `core/.../service/SqlEditorValidatorUnsafeSelectPropertyTest`                       | Propiedad 4: construcciones inseguras de `SELECT`                               |
| `core/.../helper/RowCollectorTruncationPropertyTest`                                | Propiedad 5: truncado de filas                                                  |
| `core/.../service/SqlEditorServiceTest`, `SqlEditorHistoryServiceTest`              | Estados, orden de auditoría e histórico, límite de longitud, borrado propio     |
| `core/.../service/SqlEditorServiceIT` (Testcontainers PostgreSQL)                   | Orden, transacción única, rollback, timeout, truncado, auditoría e histórico tras rollback, aislamiento |
| `webapp/.../integration/SqlEditorControllerIntegrationTest`                         | Códigos 200, 400, 401, 403 y 404, orden no permitido y ausencia de trazas       |
### 4.2. Cobertura unitaria (frontend)
| Ubicación (`dashboard/src/app/...`)                                    | Alcance                                                              |
|------------------------------------------------------------------------|----------------------------------------------------------------------|
| `features/administration/pages/sql-editor/sql-editor.component.spec.ts` | Tablas, textarea, nulos, truncado, errores, carga de fichero, atajo, histórico |
| `.../sql-editor.component.property.spec.ts`                            | Propiedad 6: el botón *Ejecutar* depende solo de que haya texto      |
| `.../sql-editor.access.spec.ts`                                        | Menú y guard                                                         |
| `shared/utils/sql-file.spec.ts`, `sql-file.property.spec.ts`           | Validación de ficheros; propiedad 7                                  |
| `core/services/sql-editor.service.spec.ts`                             | Llamadas HTTP del servicio                                           |
### 4.3. Cobertura E2E (Playwright)
Page Object `dashboard/e2e/pages/sql-editor.page.ts` y spec `dashboard/e2e/tests/administration/sql-editor.spec.ts`: ejecución de un `SELECT` (tabla), de un `UPDATE` (textarea) y recarga y reejecución desde el histórico.
### 4.4. Datos de prueba
- Usuario `{{ADMIN_USER}}` con `SQL_EDITOR_EXECUTE` (en `local` se concede por semilla).
- Sentencias de ejemplo sobre tablas existentes; el caso de `UPDATE` debe usar un registro propio del caso.
### 4.5. Dependencias de ejecución
- Backend con PostgreSQL y datos semilla; frontend servido para la vía UI.
- Los tests de integración requieren Docker para Testcontainers.
### 4.6. Casos de prueba detallados (TCY-SQL)
Catálogo derivado de `RF-SQL-*` y `RNF-SQL-*`. El marco global, las variables y la convención de versión están en el [Plan Maestro de Pruebas](../../../specification/test-case.md).
Precondición del ciclo: usuario `{{ADMIN_USER}}` con `SQL_EDITOR_EXECUTE`.
#### TC-SQL-01 · Ejecución de un SELECT
- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** E2E · **Traza:** RF-SQL-2, RF-SQL-5 (AC5.1) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** No aplica.
| # | Acción                                                         | Resultado esperado                                        |
|---|----------------------------------------------------------------|-----------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/administration/sql-editor`          | Se muestra la pantalla con *Ejecutar* deshabilitado       |
| 2 | Escribir un `SELECT` en `sql-editor-input` y pulsar `sql-editor-execute` | Aparece una tabla con columnas, filas y tiempo     |
#### TC-SQL-02 · Ejecución de un UPDATE
- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** E2E · **Traza:** RF-SQL-5 (AC5.5) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; registro propio del caso.
- **Teardown:** revertir el cambio aplicado.
| # | Acción                                               | Resultado esperado                                              |
|---|------------------------------------------------------|-----------------------------------------------------------------|
| 1 | Escribir un `UPDATE` sobre el registro propio y ejecutar | Un área de texto muestra el tipo, las filas afectadas y el tiempo |
#### TC-SQL-03 · Recarga y reejecución desde el histórico
- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** E2E · **Traza:** RF-SQL-8 (AC8.2, AC8.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; ejecutar antes un `SELECT`.
- **Teardown:** eliminar la entrada creada.
| # | Acción                                         | Resultado esperado                                       |
|---|------------------------------------------------|----------------------------------------------------------|
| 1 | Pulsar `sql-editor-clear` y `sql-history-load-{id}` | El SQL vuelve al campo sin ejecutarse               |
| 2 | Pulsar `sql-history-run-{id}`                  | Se ejecuta de nuevo y aparece una entrada nueva          |
#### TC-SQL-04 · Rechazo de sentencia prohibida
- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** API, Seguridad · **Traza:** RF-SQL-3 (AC3.4, AC3.6), RF-SQL-7 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** token de `{{ADMIN_USER}}`.
- **Teardown:** No aplica.
| # | Acción                                                                                   | Resultado esperado                                         |
|---|------------------------------------------------------------------------------------------|------------------------------------------------------------|
| 1 | `POST {{BASE_URL_API}}/api/v1/administration/sql-editor/execute` con `SELECT 1; DROP TABLE x` | 400 sin traza; no se ejecuta ninguna sentencia         |
| 2 | `GET /api/v1/administration/sql-editor/history`                                          | La entrada aparece con estado `REJECTED`                   |
#### TC-SQL-05 · Reversión ante fallo
- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** API · **Traza:** RF-SQL-4 (AC4.2), RF-SQL-6 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** token de `{{ADMIN_USER}}`; registro propio del caso.
- **Teardown:** No aplica (nada se confirma).
| # | Acción                                                               | Resultado esperado                                                    |
|---|----------------------------------------------------------------------|-----------------------------------------------------------------------|
| 1 | `POST .../execute` con un `UPDATE` válido y un `SELECT` sobre una tabla inexistente | 200, `status = FAILED`, `error` con posición y sin traza; el `UPDATE` con `rolledBack = true` |
| 2 | Consultar el registro por API                                        | El valor original no cambió                                           |
#### TC-SQL-06 · Autorización
- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Seguridad · **Traza:** RF-SQL-1, RF-SQL-7 (AC7.1), RNF-SQL-1 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** usuario sin `SQL_EDITOR_EXECUTE`.
- **Teardown:** No aplica.
| # | Acción                                                  | Resultado esperado                                  |
|---|---------------------------------------------------------|-----------------------------------------------------|
| 1 | `POST .../execute` sin token                            | 401                                                 |
| 2 | `POST .../execute` con el token del usuario sin acción  | 403                                                 |
| 3 | Navegar a `{{BASE_URL_UI}}/administration/sql-editor` con ese usuario | Redirige a acceso denegado; el menú no muestra "Editor SQL" |
---
## Referencias
- [Plan Maestro de Pruebas](../../../specification/test-case.md)
- [Requisitos](../../../specification/requirements.md)
- [Casos de uso](../../../specification/use-cases.md)
- [Glosario](../../../specification/glossary.md)
- [Modelo de datos](../../../specification/data-model.md)
- [Módulo Administración](../administration.md)
- [Auditoría](../audit/audit.md)
- [Seguridad (backend)](../../../03-technical/backend/security.md)
- [Spec: requirements](../../../../.kiro/specs/sql-editor/requirements.md)
- [Spec: design](../../../../.kiro/specs/sql-editor/design.md)
