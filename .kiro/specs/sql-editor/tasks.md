# Implementation Plan

## Overview

Se implementa el editor SQL de Administración en cuatro bloques: modelo y migraciones (`domain`), lógica de separación, validación y ejecución (`core`), endpoints y seguridad (`webapp`) y pantalla Angular (`dashboard`). La verificación (compilación y tests) se agrupa en los checkpoints, no tras cada fichero. Las pruebas de propiedades usan jqwik en el backend y fast-check en el frontend, con al menos 100 iteraciones.

## Tasks

- [x] 1. Modelo de datos, migraciones y acción de seguridad
  - [x] 1.1 Crear la tabla `sql_history`
    - Añadir `migrations/v2.0.0/20261228-create-sql-history-table.xml` con esquema y tablespaces parametrizados, secuencia `sql_history_seq`, índice `idx_sql_history_username_created` y rollback explícito
    - Incluirlo en `db.changelog-master.xml`
    - _Requirements: 10.1, 10.2_
  - [x] 1.2 Sembrar la acción `SQL_EDITOR_EXECUTE`
    - Añadir el changeset `20261228-seed-sql-editor-execute-action` a `data/v2.0.0/20261027-seed-actions.xml`
    - Crear `data/v2.0.0/20261228-seed-local-profile-admin-sql-editor.xml` (contexto `local`, `INSERT ... SELECT` idempotente al perfil Administrador) e incluirlo en `db.changelog-local.xml`
    - _Requirements: 8.1, 8.7_
  - [x] 1.3 Crear entidad, enums y DTOs en `domain`
    - `SqlHistory` (extiende `BaseEntity`), `SqlExecutionStatus`, `SqlStatementType`
    - Records `SqlExecutionRequest`, `SqlStatementResult`, `SqlStatementError`, `SqlExecutionResponseDTO`, `SqlHistoryDTO`
    - Sin dependencias de Spring en el módulo
    - _Requirements: 5.1, 6.1, 7.2, 8.8, 10.1_

- [x] 2. Separación, validación y recolección de filas en `core`
  - [x] 2.1 Implementar `SqlScriptSplitter`
    - Tokenizador que respeta literales, identificadores entrecomillados, `$tag$...$tag$` y comentarios de línea y bloque
    - Descartar sentencias vacías y comentarios sueltos
    - _Requirements: 3.1, 3.2, 3.5_
  - [x] 2.2 Escribir test de propiedad para la separación
    - **Property 1: Separación estable ante ruido**
    - **Validates: Requirements 3.1, 3.2**
  - [x] 2.3 Implementar `SqlEditorValidator`
    - Clasificar en `QUERY`, `UPDATE` o `FORBIDDEN` por la primera palabra clave
    - Delegar los `SELECT` en `SqlQueryValidator.validate`
    - Para `INSERT`, `UPDATE` y `DELETE`: parsear con JSqlParser, rechazar `RETURNING` y funciones prohibidas de `SqlDialect`, y rechazar lo que no se pueda analizar
    - Mensajes de error genéricos, sin texto del parser
    - _Requirements: 3.3, 3.4, 3.6_
  - [x] 2.4 Escribir test de propiedad para la clasificación
    - **Property 2: Clasificación por palabra clave**
    - **Validates: Requirements 3.3**
  - [x] 2.5 Escribir test de propiedad para construcciones inseguras de SELECT
    - **Property 4: Construcciones inseguras de SELECT siempre rechazadas**
    - **Validates: Requirements 3.6**
  - [x] 2.6 Implementar `RowCollector`
    - Acumula como máximo `maxRows` filas y marca `truncated` si llega alguna más
    - _Requirements: 4.7, 4.8_
  - [x] 2.7 Escribir test de propiedad para el truncado de filas
    - **Property 5: Truncado de filas**
    - **Validates: Requirements 4.7, 4.8**

- [x] 3. Ejecución, auditoría e histórico en `core`
  - [x] 3.1 Crear `SqlEditorProperties`
    - `@ConfigurationProperties("template.sql-editor")` con `max-rows`, `statement-timeout` y `max-script-length`, y valores por defecto en `application.yml`
    - _Requirements: 4.9, 8.8_
  - [x] 3.2 Crear `SqlHistoryRepository` y `SqlEditorHistoryService`
    - `save` con `REQUIRES_NEW`, `findByUser` ordenado y paginado, y `deleteOwn` que lanza `EntityNotFoundException` si la entrada es de otro usuario
    - _Requirements: 10.1, 10.2, 10.3, 10.4, 10.5, 10.6, 10.9, 10.10_
  - [x] 3.3 Implementar `SqlEditorRunner`
    - `TransactionTemplate` sobre el `DataSource` principal, una sola transacción por petición
    - `java.sql.Statement` con `setQueryTimeout` y `setMaxRows(maxRows + 1)` para consultas
    - Conversión de `ResultSet` con `RowCollector` y recuento de filas afectadas para DML
    - Rollback ante fallo o timeout, devolviendo las sentencias previas con `rolledBack = true`
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6, 4.7, 4.8_
  - [x] 3.4 Implementar `SqlEditorService`
    - Validar la longitud máxima, separar, validar y ejecutar
    - Registrar en `AuditService.log` (`EXECUTE`, `SYSTEM`, entidad `SqlEditor`) y en el histórico en los tres estados `SUCCESS`, `REJECTED` y `FAILED`, sin incluir filas devueltas
    - Capturar y loguear los fallos de auditoría o histórico sin alterar la respuesta
    - Lanzar `ValidationException` ante rechazo, sin ejecutar ninguna sentencia
    - _Requirements: 3.4, 3.5, 7.1, 7.2, 7.3, 7.4, 8.4, 8.5, 8.6, 8.8, 10.1, 10.2, 10.3, 10.4_
  - [x] 3.5 Escribir test de propiedad de rechazo total
    - **Property 3: Un rechazo no ejecuta nada**
    - **Validates: Requirements 3.4**
  - [x] 3.6 Escribir tests unitarios de los servicios
    - `SqlEditorService` con mocks (estados, orden de auditoría e histórico, límite de longitud) y `SqlEditorHistoryService`
    - _Requirements: 8.4, 8.5, 8.8, 10.1, 10.2, 10.9, 10.10, 12.2_
  - [x] 3.7 Escribir tests de integración con PostgreSQL
    - `SqlEditorServiceIT` con Testcontainers: orden, transacción única, rollback, commit, timeout con consulta pesada, truncado, auditoría e histórico (incluida su supervivencia al rollback) y aislamiento entre usuarios
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6, 4.8, 8.4, 8.5, 8.6, 10.3, 10.4, 10.6, 12.5_

- [x] 4. Checkpoint del backend `core`
  - Compilar `domain` y `core` y ejecutar sus tests en una sola pasada. Preguntar al usuario si surge alguna duda.

- [x] 5. API REST y seguridad en `webapp`
  - [x] 5.1 Crear `SqlEditorController` y `SqlEditorControllerImpl`
    - `POST /execute`, `GET /history` con `SortWhitelist` (`createdAt`, `status`, `durationMs`; orden por defecto `createdAt,desc`) y `DELETE /history/{id}`
    - Anotaciones Spring solo en la interfaz; sin lógica de negocio
    - _Requirements: 3.5, 4.9, 7.4, 8.1, 10.5, 10.6, 10.9, 10.10, 10.11_
  - [x] 5.2 Añadir la regla de seguridad
    - `hasAuthority("SQL_EDITOR_EXECUTE")` para `/api/v1/administration/sql-editor/**` en `SecurityConfig`, antes de reglas genéricas
    - Añadir la ruta al mapeo de `AuthorizationEnforcementProperties` y la acción a `JwtTokenProviderProperties`
    - _Requirements: 8.1, 8.2, 8.3_
  - [x] 5.3 Escribir tests de controlador con MockMvc
    - Códigos 200, 400, 401, 403 y 404, orden no permitido y ausencia de trazas en el cuerpo de error
    - _Requirements: 7.4, 8.1, 8.2, 8.3, 10.10, 10.11, 12.3_

- [x] 6. Modelos, servicio y utilidades del frontend
  - [x] 6.1 Crear modelos y `SqlEditorService` Angular
    - `core/models/sql-editor.model.ts` y `core/services/sql-editor.service.ts` con `execute`, `findHistory` y `deleteHistory`, más su `.spec.ts`
    - _Requirements: 5.1, 6.1, 10.5, 10.9_
  - [x] 6.2 Crear `validateSqlFile`
    - Función pura en `shared/utils/sql-file.ts` con extensión `.sql`, tamaño máximo 1 MB y 100000 caracteres, más su `.spec.ts`
    - _Requirements: 11.4, 11.5, 11.6_
  - [x] 6.3 Escribir test de propiedad para la validación de ficheros
    - **Property 7: Validación de ficheros SQL**
    - **Validates: Requirements 11.4, 11.5, 11.6**

- [x] 7. Pantalla del editor SQL
  - [x] 7.1 Crear los componentes de resultado
    - `sql-result-table` (con `tp-data-table`, `NULL` en cursiva, aviso de truncado, recuento y tiempo) y `sql-result-text` (textarea de solo lectura para DML y errores)
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 5.5, 6.1, 6.3, 7.1, 7.2, 7.3, 9.3_
  - [x] 7.2 Crear `sql-history-panel`
    - Lista paginada del usuario con acciones Cargar, Ejecutar y Eliminar, con `data-testid`
    - _Requirements: 10.5, 10.7, 10.8, 10.9, 9.3_
  - [x] 7.3 Crear `SqlEditorComponent`
    - Standalone y `OnPush`; textarea con etiqueta, botones Ejecutar, Limpiar y Cargar fichero, atajo Ctrl/Cmd+Enter, indicador de progreso y bloques de resultado en orden
    - Carga de fichero leída en el navegador, con confirmación (`tp-modal`) antes de reemplazar texto y sin llamar al backend
    - Región de resultados con `aria-live` y `role="alert"` en errores, y tabla con desplazamiento horizontal
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6, 6.2, 9.2, 9.3, 9.4, 10.7, 10.8, 11.1, 11.2, 11.3, 11.7, 11.8_
  - [x] 7.4 Escribir test de propiedad para el botón Ejecutar
    - **Property 6: El botón Ejecutar depende solo de que haya texto**
    - **Validates: Requirements 2.3**
  - [x] 7.5 Integrar ruta, menú, acciones e i18n
    - Ruta `sql-editor` con `actionGuard` en `administration.routes.ts`
    - Entrada de menú y acción `SQL_EDITOR_EXECUTE` en `layout.component.ts` y `app.routes.ts`
    - Claves `sqlEditor.*` y `menu.administration.sqlEditor` en todos los ficheros de `assets/i18n`
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 9.1_
  - [x] 7.6 Escribir tests de componente
    - Renderizado de tablas, textarea, nulos, truncado y errores; carga de fichero con y sin confirmación; histórico (cargar, ejecutar, eliminar); atajo de teclado; menú y guard; cargar un fichero no lanza peticiones HTTP
    - _Requirements: 1.1, 1.3, 1.4, 2.4, 2.5, 2.6, 5.1, 5.2, 5.3, 5.4, 5.5, 6.1, 6.2, 6.3, 7.1, 7.2, 7.3, 10.5, 10.7, 10.8, 11.2, 11.3, 11.7, 12.4, 12.6_

- [x] 8. Checkpoint del frontend
  - Ejecutar los tests del dashboard afectados en una sola pasada. Preguntar al usuario si surge alguna duda.

- [x] 9. Pruebas E2E y documentación
  - [x] 9.1 Escribir pruebas E2E con Playwright
    - Page Object `sql-editor.page.ts`: ejecutar un `SELECT` (tabla) y un `UPDATE` (textarea), y recargar y reejecutar desde el histórico
    - _Requirements: 5.1, 6.1, 10.7, 10.8, 12.4_
  - [x] 9.2 Documentar el editor SQL
    - Crear el documento funcional en `template-docs/02-functional/administration/` con las secciones `1. Requisitos`, `2. Parte funcional`, `3. Parte técnica` y `4. Pruebas`
    - Actualizar los índices indicados en el checklist de documentación funcional
    - _Requirements: 12.1_

- [x] 10. Checkpoint final
  - Compilar y ejecutar los tests de `domain`, `core`, `webapp` y `dashboard` en una pasada agrupada. Preguntar al usuario si surge alguna duda.

## Notes

- Las tareas marcadas con `*` son pruebas de propiedades y son opcionales para un MVP más rápido.
- Los tests de integración usan Testcontainers con PostgreSQL; no se usa H2.
- La verificación se agrupa en los checkpoints, siguiendo el flujo de trabajo del agente.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1", "1.2", "1.3", "6.1", "6.2"] },
    { "id": 1, "tasks": ["2.1", "2.3", "2.6", "3.1", "6.3", "7.1", "7.2"] },
    { "id": 2, "tasks": ["2.2", "2.4", "2.5", "2.7", "3.2", "3.3", "7.3"] },
    { "id": 3, "tasks": ["3.4", "7.4", "7.5", "7.6"] },
    { "id": 4, "tasks": ["3.5", "3.6", "3.7", "5.1", "8"] },
    { "id": 5, "tasks": ["4", "5.2", "5.3"] },
    { "id": 6, "tasks": ["9.1", "9.2"] },
    { "id": 7, "tasks": ["10"] }
  ]
}
```
