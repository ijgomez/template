# Implementation Plan
> Estado: Borrador (pendiente de implementar)
> Feature: `report-definition-engine`
> Cada tarea referencia los requisitos (RF/RNF) que cubre.

## Overview
Sustituir la implementación placeholder de informes por un motor declarativo:
definición JSON en BD, validación, ejecución SQL de solo lectura con parámetros
enlazados, y UI genérica de filtros y tabla. Se organiza en cinco fases:
modelo de datos, validación y ejecución, API, frontend, y pruebas y
documentación. Según la regla de flujo del repositorio, la compilación y los
tests se ejecutan una vez al final de cada fase.

## Tasks

### Fase 1 — Modelo de datos
- [x] 1.1 Crear en `domain` los records del documento (`ReportDefinitionDocument`, `FilterDef`, `ColumnDef`, `SelectOption`) y `ReportResultDTO`. (RF-1, RF-2, RF-4)
- [x] 1.2 Crear la entidad `ReportDefinition` (1:1 con `Report`, columna `report_fk`, `definition` jsonb). (RF-1.2)
- [x] 1.3 Changeset Liquibase XML para `report_definition` (esquema/tablespaces del proyecto, FK `report_definition_report_FK`) y semilla `local` con un informe de ejemplo. (RF-1.2)
- [x] 1.4 Regenerar `template-dist/sql/*.sql` con `generate-sql.sh`. (RF-1.2)
- [x] 1.5 Añadir acción `REPORT_DEFINITION_WRITE` en semillas de acciones y perfil administrador. (RF-6.1)

### Fase 2 — Validación y ejecución (`core`)
- [x] 2.1 `ReportDefinitionRepository`. (RF-1)
- [x] 2.2 JSON Schema de la definición (con `query.language`, `query.dataSource`, `query.text`; `HQL` rechazado) y `ReportDefinitionValidator` (coherencia filtros/parámetros, columnas únicas, nombres válidos). (RF-1.1, RF-2.3)
- [x] 2.3 `SqlQueryValidator` con parser SQL y `SqlDialect` (solo `POSTGRESQL` en esta iteración); decidir dependencia (evaluar JSqlParser) respetando la preferencia de starters. (RNF-1.1)
- [x] 2.4 `ReportParameterConverter` por tipo de filtro. (RF-3.1)
- [x] 2.5 Configuración `template.reports.*` y `ReportDataSourceRegistry` con datasources con nombre de solo lectura (`default` obligatorio), con `statement_timeout`. (RF-3.6, RF-3.7, RNF-1.2, RNF-1.3)
- [x] 2.6 `ReportQueryExecutor` (datasource por nombre, paginación por `SqlDialect`): envoltorio con orden por lista blanca, paginación, `COUNT`, parámetros nombrados, transacción `readOnly`. (RF-3.2, RF-3.3, RF-3.5)
- [x] 2.7 `ReportDefinitionService` (`findByReportId`, `save`, `test`) con auditoría. (RF-6, RNF-2.1)
- [x] 2.8 Modificar `ReportService`: `getFilters`, `execute`, `export` CSV real con límite de filas, y mantener el comportamiento actual sin definición. (RF-1.4, RF-2.4, RF-3, RF-5.4)
- [x] 2.9 Registro de ejecución (usuario, informe, parámetros enmascarados, duración). (RNF-2.2)
- [x] 2.10 Tests unitarios de 2.2 a 2.8 (validador SQL con corpus de ataque, conversión de tipos, ejecutor, servicio). (RNF-4.1)

### Fase 3 — API (`webapp`)
- [x] 3.1 Ampliar el contrato de `execute` a `ReportResultDTO` (columnas con metadatos, `totalElements`, `number` base 0), aceptar `sort=field,dir` validado con la lista blanca de la definición y dejar que `size` se limite en silencio al `max-page-size` de Spring Data (100), sin validación propia, devolviendo el `size` real. (RF-3.3, RF-3.4, RNF-3.1)
- [x] 3.2 `ReportDefinitionController` (interfaz con anotaciones + `Impl`) con `GET`, `PUT` y `POST /test`, restringido por `REPORT_DEFINITION_WRITE`. (RF-6.1, RF-6.2)
- [x] 3.3 Manejo de errores sin filtrar SQL y orden por lista blanca con HTTP 400. (RF-3.3, RNF-1.4)
- [x] 3.4 Tests de controlador (permisos, errores) y de integración con Testcontainers (usuario `SELECT`, intento de `UPDATE` rechazado). (RNF-1.2, RNF-4.1)

### Fase 4 — Frontend (`dashboard`)
- [x] 4.1 Ampliar `report.model.ts` (`ReportColumn`, `BOOLEAN`, `defaultValue`) y `ReportService.execute` con `sort`; crear `report-definition.service.ts`. (RF-3.4, RF-6)
- [x] 4.2 Adaptar el formulario de filtros de `report-list` (controles por tipo incluido `BOOLEAN`, valor por defecto, validación) conservando su layout y botones compartidos; extraer `report-filter-form` solo si simplifica. (RF-5.1)
- [x] 4.3 Sustituir la tabla y el paginador artesanales de `report-list` por `tp-data-table`: mapeo `ReportColumn`→`ColumnDef`, formateo por tipo con `DateService`, `sortChange`/`pageChange`/`pageSizeChange`, `selectable=false`, estado en URL con `ListUrlState`, estados de carga/vacío/error. (RF-4.3, RF-4.4, RF-4.5, RF-5.2, RF-5.3)
- [x] 4.4 Exportación CSV desde la página de ejecución. (RF-5.4)
- [x] 4.5 Página `report-definition-form` (editor JSON, probar, guardar, errores). (RF-6.3)
- [x] 4.6 Rutas, guard por acción, entrada de menú y claves i18n `es.json`/`en.json`. (RF-5, RF-6)
- [x] 4.7 Actualizar specs existentes de `report-list` y `report.service` y añadir los nuevos; comprobar WCAG 2.2 AA y mantener el layout actual. (RNF-4)

### Fase 5 — Pruebas de extremo a extremo y documentación
- [x] 5.1 E2E Playwright: administrador guarda definición, usuario ejecuta con filtros, ordena y exporta CSV. (RNF-4.1)
- [x] 5.2 Verificación en navegador contra el stack local (responsive, tablas). (RNF-4.2)
- [x] 5.3 Documento funcional en `template-docs/02-functional` y actualización de sus índices; actualizar documentación técnica de informes y de propiedades `template.reports.*`. (RNF-4)
- [x] 5.4 Ejecución final agrupada: `mvn test -pl domain,core,webapp -am` y tests del dashboard; todos deben pasar antes de dar por cerrado. (RNF-4.1)

## Task Dependency Graph

```json
{
  "waves": [
    { "wave": 1, "tasks": ["1.1", "1.2", "1.3", "1.4", "1.5"], "dependsOn": [] },
    { "wave": 2, "tasks": ["2.1", "2.2", "2.3", "2.4", "2.5"], "dependsOn": [1] },
    { "wave": 3, "tasks": ["2.6", "2.7", "2.8", "2.9", "2.10"], "dependsOn": [2] },
    { "wave": 4, "tasks": ["3.1", "3.2", "3.3", "3.4"], "dependsOn": [3] },
    { "wave": 5, "tasks": ["4.1", "4.2", "4.3", "4.4", "4.5", "4.6", "4.7"], "dependsOn": [4] },
    { "wave": 6, "tasks": ["5.1", "5.2", "5.3", "5.4"], "dependsOn": [5] }
  ]
}
```

## Notes
- No hay cambios de comportamiento para informes sin definición: siguen devolviendo el placeholder.
- Decisiones abiertas para la implementación: dependencia del parser SQL, si el datasource `default` es independiente en `dist` o reutiliza el principal, y si las definiciones se editan solo desde la UI o también se importan por seed.
- Las columnas FK usan sufijo `_fk` y las constantes de orden se basan en el metamodelo JPA.
- Sin cambios en `target/` ni artefactos generados; el SQL de `template-dist` se regenera con el script.
