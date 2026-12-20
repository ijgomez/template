# Requirements Document
> Estado: Borrador (pendiente de implementar)
> Feature: `report-definition-engine`
> Ámbito: Backend (`domain`, `core`, `webapp`) + Frontend Angular (`template/dashboard`)
> Los resultados se muestran con el componente compartido `tp-data-table` (`shared/components/data-table`), paginados y ordenados en servidor.

## Introduction

### Contexto
El módulo de informes tiene hoy `ReportService.execute` y `export` como
**implementación placeholder** (devuelve una fila con id, nombre y descripción) y
`loadFilterDefinitions` devuelve siempre una lista vacía. La entidad `Report`
solo guarda nombre, descripción y categoría. No hay forma de definir qué filtros
tiene un informe, qué consulta ejecuta ni qué columnas muestra.

### Objetivo
Implementar un **motor de informes declarativo**, inspirado en JasperReports y
Eclipse BIRT pero limitado a informes tabulares: cada informe guarda en base de
datos un documento JSON que define (1) los campos de filtro, (2) la consulta SQL
de solo lectura y (3) las columnas de la tabla de resultados. El backend ejecuta
la consulta con parámetros enlazados y el dashboard pinta el formulario de
filtros y el `tp-data-table` de forma genérica a partir de esa definición.

### Fuera de alcance
- Diseño visual de página, subinformes, gráficos y exportación PDF/XLSX.
- Editor visual de definiciones (en esta iteración la definición se edita como JSON).
- Importación de plantillas `.jrxml` / `.rptdesign`.
- Filtros dependientes (select cuyas opciones salen de otra consulta): fase posterior.
- Ejecución de consultas `HQL` (el esquema las contempla, la implementación es posterior).

## Glossary
| Término                | Definición                                                                                      |
|------------------------|-------------------------------------------------------------------------------------------------|
| Definición de informe  | Documento JSON (`jsonb`) con `filters`, `query` y `columns` asociado a un `Report`.             |
| Filtro                 | Campo de entrada declarado en la definición; su valor se enlaza como parámetro nombrado a la consulta. |
| Consulta               | Objeto `query` con `language`, `dataSource` y `text`; el texto es un único `SELECT` con parámetros nombrados (`:nombre`). |
| Lenguaje de consulta   | `SQL` (nativo) o `HQL`. En esta iteración solo se implementa `SQL`; `HQL` se acepta en el esquema pero se rechaza al guardar. |
| Datasource de informes | Conexión con nombre configurada en el servidor (`template.reports.datasources.<nombre>.*`); su dialecto se deduce de la conexión. |
| Columna                | Elemento de la definición que mapea un alias de la consulta a una columna de `tp-data-table`.   |
| Lista blanca de orden  | Conjunto de campos de `columns` marcados `sortable`; único origen válido para `ORDER BY`.       |
| Usuario de informes    | Usuario de BD con solo `SELECT`, usado por el `DataSource` de ejecución de informes.            |

## Requirements

### RF-1: Almacenamiento de la definición
**Historia de usuario:** Como administrador, quiero guardar la definición JSON de
un informe en base de datos, para cambiar filtros, consulta y columnas sin
desplegar código.

Criterios de aceptación:
1. WHEN se crea o actualiza una definición, THE sistema SHALL validarla contra un JSON Schema y rechazarla con HTTP 400 y el detalle de errores si no cumple.
2. THE sistema SHALL guardar la definición en una columna `jsonb` asociada a un único `Report` (relación 1:1) mediante una migración Liquibase XML.
3. THE sistema SHALL versionar la definición con un campo `schemaVersion` dentro del documento.
4. WHEN un `Report` no tiene definición, THE sistema SHALL comportarse como hasta ahora (placeholder) y marcarlo como "sin definición" en la API.

### RF-2: Definición de filtros
**Historia de usuario:** Como administrador, quiero declarar los campos de filtro
de un informe, para que el usuario los rellene antes de ejecutarlo.

Criterios de aceptación:
1. THE definición SHALL admitir filtros de tipo `TEXT`, `NUMBER`, `DATE`, `BOOLEAN` y `SELECT` (con lista fija de opciones como cadenas), compatibles con el modelo actual `ReportFilter` del dashboard (que hoy no incluye `BOOLEAN`).
2. EACH filtro SHALL tener `name` (identificador válido de parámetro), `label` (clave i18n), `type`, `required` y opcionalmente `defaultValue`.
3. WHEN la consulta referencia un parámetro `:x` sin filtro `x` declarado, o un filtro no se usa en la consulta, THE sistema SHALL rechazar la definición al guardarla.
4. `getFilters` SHALL devolver las definiciones reales de filtro (nombre, tipo, etiqueta, obligatoriedad, opciones, valor por defecto).

### RF-3: Ejecución de la consulta
**Historia de usuario:** Como usuario con el informe asignado, quiero ejecutarlo
con mis filtros, para ver los datos paginados.

Criterios de aceptación:
1. WHEN se ejecuta un informe, THE sistema SHALL validar acceso del usuario, obligatoriedad de filtros y convertir cada valor a su tipo declarado; un valor no convertible SHALL devolver HTTP 400.
2. THE sistema SHALL enlazar los valores como parámetros nombrados y nunca concatenarlos en el texto SQL.
3. THE sistema SHALL aplicar paginación y orden en servidor; el orden solo podrá usar campos de la lista blanca de orden y un campo desconocido SHALL devolver HTTP 400.
4. THE respuesta SHALL incluir las filas y los metadatos de columnas (`field`, `label`, `type`, `sortable`, `hidden`, `width`) y los datos de paginación (`totalElements`, `number` base 0, `size`) que necesita `tp-data-table`.
   THE sistema SHALL aceptar `page`, `size` y un único `sort=<field>,<asc|desc>` (el componente solo ordena por una columna).
   WHEN `size` supera `max-page-size` (`spring.data.web.pageable.max-page-size`, 100), THE sistema SHALL limitarlo en silencio a ese máximo, igual que el resto de listados, y devolver el tamaño real en `size`.
5. WHEN un filtro opcional no se informa, THE sistema SHALL enlazarlo como `NULL`.
6. THE `query` SHALL declarar `language` (`SQL` por defecto) y `dataSource` (`default` por defecto); WHEN `language` es `HQL`, THE sistema SHALL rechazar la definición con HTTP 400 indicando que aún no está soportado.
7. WHEN `dataSource` no existe en la configuración del servidor, THE sistema SHALL rechazar la definición al guardarla.
8. THE sistema SHALL NOT aceptar URL, usuario ni contraseña dentro de la definición; solo el nombre del datasource.

### RF-4: Columnas de la tabla
**Historia de usuario:** Como usuario, quiero ver los resultados en una tabla con
las columnas que define el informe.

Criterios de aceptación:
1. EACH columna SHALL tener `field` (alias de la consulta), `label` (clave i18n), `type` (`STRING`, `NUMBER`, `DATE`, `DATETIME`, `BOOLEAN`), `sortable` y opcionalmente `hidden` y `width`.
   THE `field` SHALL cumplir `^[a-z_][a-z0-9_]*$` (sin puntos, porque `tp-data-table` lee la celda por clave directa) y se comparará con el alias devuelto por la BD sin distinguir mayúsculas, ya que PostgreSQL pliega a minúsculas los alias sin comillas.
2. WHEN un `field` de `columns` no aparece en el resultado de la consulta, THE sistema SHALL devolverlo como `null` sin fallar y registrar un aviso.
3. THE dashboard SHALL pintar las columnas con `tp-data-table`, transformando cada columna de la definición en un `ColumnDef` (`key`=`field`, `header`=`label`, `sortable`, `hidden`, `width`) y reutilizando el selector de visibilidad de columnas existente.
4. WHEN `label` no es una clave i18n existente, THE dashboard SHALL mostrar el texto tal cual (comportamiento por defecto del pipe `translate`).
5. THE dashboard SHALL formatear los valores según `type` (fechas con `DateService`, booleanos y números con la configuración regional) antes de pasarlos a `tp-data-table`, que muestra el valor de la celda sin formato.

### RF-5: UI genérica en el dashboard
**Historia de usuario:** Como usuario, quiero que el formulario de filtros y la
tabla se generen a partir de la definición.

Criterios de aceptación:
1. THE dashboard SHALL evolucionar la pantalla existente `report-list` (filtros con `tp-date-picker` y botones compartidos `TpExecuteButton`/`TpClearButton`) conservando su layout actual, generando los controles desde `getFilters` por tipo y validando obligatorios.
2. WHEN se ejecuta, THE dashboard SHALL mostrar los resultados con `tp-data-table` (`columns`, `data`, `totalElements`, `currentPage`, `pageSize`, `sortColumn`, `sortDirection`, `loading`), sustituyendo la tabla y el paginador artesanales actuales de `report-list`, con `selectable=false`.
   `pageChange`, `pageSizeChange` y `sortChange` SHALL relanzar la ejecución en servidor; un cambio de orden o de tamaño de página SHALL volver a la página 0.
   THE informe SHALL poder restaurarse desde la URL (filtros, página, tamaño y orden) siguiendo el patrón `ListUrlState`.
3. THE dashboard SHALL mostrar estados de carga, vacío y error con los mensajes de error compartidos.
4. THE exportación CSV SHALL generarse en servidor con la misma consulta, filtros y columnas, sin paginar (con límite máximo de filas).

### RF-6: Administración de definiciones
**Historia de usuario:** Como administrador, quiero crear y editar la definición
de un informe desde la aplicación.

Criterios de aceptación:
1. THE sistema SHALL exponer endpoints para leer y guardar la definición de un informe, restringidos a una acción de administración nueva (por ejemplo `REPORT_DEFINITION_WRITE`).
2. THE sistema SHALL ofrecer un endpoint de "probar definición" que valida y ejecuta la consulta con un límite bajo de filas sin guardar.
3. THE dashboard SHALL ofrecer un formulario con un editor de texto JSON y los errores de validación.

### RNF-1: Seguridad de la consulta
1. THE sistema SHALL aceptar únicamente un `SELECT` único: sin `;` intermedio, sin DML/DDL, sin `INTO`, sin funciones peligrosas (`pg_sleep`, `pg_read_file`, `dblink`, `COPY`, etc.); la validación SHALL usar un parser SQL y no solo expresiones regulares.
2. THE ejecución SHALL usar el datasource con nombre indicado en la definición, con usuario de BD de permisos solo `SELECT` sobre un esquema o vistas de informes, dentro de una transacción `readOnly`.
   Solo podrán usarse los datasources declarados bajo `template.reports.datasources.*`.
3. THE ejecución SHALL aplicar `statement_timeout` y máximo de filas de exportación configurables bajo el prefijo `template.reports.*`; el tamaño máximo de página usa el de Spring Data (`max-page-size`), común a todos los listados.
4. THE sistema SHALL NOT exponer en errores al cliente el texto SQL ni mensajes del driver; se registrarán solo en el log del servidor.

### RNF-2: Auditoría y trazabilidad
1. THE creación, modificación y prueba de definiciones SHALL auditarse (`@Auditable`/`AuditService`) incluyendo el hash de la definición.
2. THE ejecución y exportación SHALL registrar usuario, informe, parámetros (con valores sensibles enmascarados) y duración.

### RNF-3: Compatibilidad y despliegue en cluster
1. THE sistema SHALL mantener los endpoints actuales (`/api/v1/reports/**`) y los DTO existentes de forma compatible.
2. THE implementación SHALL ser stateless (sin caché local obligatoria ni ficheros en disco) para permitir despliegue multinodo.

### RNF-4: Calidad
1. THE módulo SHALL tener pruebas unitarias de validador de definición, validador SQL, conversión de parámetros y ejecución, e integración con Testcontainers para la consulta real.
2. THE UI SHALL cumplir WCAG 2.2 AA y mantener el aspecto del layout actual de las pantallas de informes.
