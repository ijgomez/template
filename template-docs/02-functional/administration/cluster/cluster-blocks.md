# Bloqueos del Cluster

Documentación funcional y técnica de la pantalla de administración de bloqueos del cluster, dentro de Administración > Cluster. Permite consultar los registros de bloqueos (locks) gestionados por el sistema, con métricas de ejecución por tarea, filtrado por nombre y exportación CSV.

- **Ruta frontend:** `/administration/cluster/blocks`
- **Componente:** `BlockListComponent` (listado); el listado muestra todas las métricas de cada bloqueo, por lo que no existe pantalla de detalle
- **Endpoint backend base:** `/api/v1/administration/cluster/blocks` (`ClusterBlockController`)
- **Acceso:** requiere sesión y `CLUSTER_LOCK_READ`; la pantalla es de solo lectura, no existe permiso de escritura

---

## 1. Requisitos

Identificadores locales de este documento: `RF-CLB-*` (requisitos funcionales) y `RNF-CLB-*` (requisitos no funcionales).

### 1.1. Requisitos funcionales

#### RF-CLB-1: Consulta de bloqueos

**Descripción:** el sistema debe permitir consultar los bloqueos registrados en el cluster en un listado ordenable y paginado, mostrando métricas de ejecución acumuladas por tarea.

**Criterios de aceptación:**

- AC1.1: El listado muestra nombre de tarea, fecha de inicio, tiempo promedio, tiempo mínimo, tiempo máximo y total de ejecuciones.
- AC1.2: Todas las columnas permiten ordenar ascendente o descendentemente.
- AC1.3: La paginación permite elegir 5, 10, 20 o 50 registros por página.
- AC1.4: La paginación, ordenación y filtrado se resuelven en el servidor mediante `Pageable`.

#### RF-CLB-2: Búsqueda y filtrado

**Descripción:** el sistema debe permitir filtrar los bloqueos por nombre de tarea.

**Criterios de aceptación:**

- AC2.1: El nombre se filtra por coincidencia parcial sin distinguir mayúsculas de minúsculas.
- AC2.2: Al aplicar o limpiar filtros, se vuelve a la primera página.
- AC2.3: La URL del listado refleja los filtros, la página, el tamaño de página y el orden activos: recargar o compartir la URL muestra el mismo listado. Los cambios no añaden entradas al historial del navegador.

#### RF-CLB-3: Consulta de métricas en el listado

**Descripción:** el sistema debe permitir consultar todas las métricas de cada bloqueo directamente en el listado, en modo de solo lectura.

**Criterios de aceptación:**

- AC3.1: El listado muestra, por fila, nombre de tarea, fecha de inicio, tiempo promedio, tiempo mínimo, tiempo máximo y total de ejecuciones.
- AC3.2: No existe una pantalla de detalle independiente: toda la información del bloqueo es visible en la propia fila del listado.
- AC3.3: La vista es exclusivamente de consulta y no permite modificar ningún dato.

#### RF-CLB-4: Exportación CSV

**Descripción:** el sistema debe permitir exportar todos los bloqueos que cumplen los filtros activos.

**Criterios de aceptación:**

- AC4.1: La exportación incluye todos los resultados filtrados, no solo la página visible (recorre todas las páginas de 100 filas, el máximo del backend, y las concatena).
- AC4.2: El fichero se descarga como `cluster_blocks_YYYY-MM-DD.csv`, donde la fecha es la del día de la exportación.
- AC4.3: El CSV incluye las columnas visibles del listado, con fechas convertidas a hora local y separador `,` con BOM UTF-8.
- AC4.4: Cuando el conjunto filtrado está vacío, se notifica error y no se descarga ningún fichero.

#### RF-CLB-5: Gestión controlada por el sistema

**Descripción:** los bloqueos no se crean, modifican ni eliminan manualmente desde la pantalla ni mediante la API pública; son registros generados por el servicio de bloqueos del cluster.

**Criterios de aceptación:**

- AC5.1: La interfaz no muestra acciones para crear, editar ni eliminar bloqueos.
- AC5.2: Los intentos de crear, actualizar o eliminar bloqueos por API se rechazan con `405 Method Not Allowed`.
- AC5.3: Los bloqueos se crean automáticamente la primera vez que se adquiere un lock sobre un nombre de recurso; sus métricas se actualizan en cada liberación.

### 1.2. Requisitos no funcionales

- **RNF-CLB-1 (Autorización):** la consulta requiere exclusivamente `CLUSTER_LOCK_READ`; cualquier operación de escritura está prohibida a nivel de API.
- **RNF-CLB-2 (Doble nivel de exclusión):** el servicio de bloqueos garantiza exclusión mutua intra-instancia (`ReentrantLock` por nombre de recurso) e inter-instancia (PostgreSQL advisory lock por clave hash del nombre).
- **RNF-CLB-3 (Tiempo de base de datos):** la fecha de inicio y el cálculo de duración usan la hora del servidor de base de datos (`CURRENT_TIMESTAMP`) para evitar desviaciones de reloj entre nodos.
- **RNF-CLB-4 (Métricas acumuladas):** tras cada liberación, se actualizan total, promedio (running average), mínimo y máximo de duración en milisegundos.
- **RNF-CLB-5 (Idioma):** todos los textos se resuelven mediante las claves i18n `cluster.blocks.*`.
- **RNF-CLB-6 (Feedback):** la carga paginada y la exportación informan del progreso, éxito o error mediante notificaciones.
- **RNF-CLB-7 (Solo lectura):** `ClusterBlockService` lanza `MethodNotAllowedException` para create, update y delete.

---

## 2. Parte funcional

### 2.1. Objetivo

Ofrecer a los administradores visibilidad sobre los bloqueos gestionados por el cluster:

- Consultar las tareas/recursos que disponen de lock registrado y sus métricas históricas.
- Identificar la fecha del último inicio y los tiempos promedio, mínimo y máximo.
- Revisar el número total de ejecuciones completadas con lock.
- Exportar la vista filtrada para análisis o soporte.

### 2.2. Vistas de la pantalla

La funcionalidad usa un único modo de vista dentro de `BlockListComponent`:

| Modo   | Descripción                                                                                                                                              |
|--------|----------------------------------------------------------------------------------------------------------------------------------------------------------|
| `list` | Listado de bloqueos con filtros, ordenación, paginación y exportación. Muestra todas las métricas de cada bloqueo, por lo que no existe vista de detalle |

### 2.3. Patrón visual reutilizable y wireframes

La estructura visual base se define en [layout.md](../../../03-technical/frontend/layout.md). La pantalla usa `List screen` para la consulta; al mostrar todas las métricas en la tabla, no requiere pantalla de detalle.

| Tipo de pantalla | Uso en bloqueos    | Estructura base                                          |
|------------------|--------------------|----------------------------------------------------------|
| `List screen`    | Consulta principal | Cabecera, filtros, barra de acciones, tabla y paginación |

#### 2.3.1. Wireframe del `List screen`

```text
+--------------------------------------------------------------------------------+
| Bloqueos del Cluster                                                           |
+--------------------------------------------------------------------------------+
| Nombre de Tarea | [Filtrar] [Limpiar]                                          |
+--------------------------------------------------------------------------------+
|                                                         [Exportar CSV]         |
+--------------------------------------------------------------------------------+
| Nombre de Tarea | Fecha Inicio | T. Medio | T. Minimo | T. Maximo | Total     |
|-----------------|--------------|----------|-----------|-----------|-----------|
| ...                                                                             |
+--------------------------------------------------------------------------------+
| < 1 2 3 > | Registros por pagina: 5 / 10 / 20 / 50                            |
+--------------------------------------------------------------------------------+
```

### 2.4. Listado

**Columnas de la tabla:**

| Columna              | Clave i18n                        | Notas                                                            |
|----------------------|-----------------------------------|------------------------------------------------------------------|
| Nombre de Tarea      | `cluster.blocks.fields.name`      | Identificador único del recurso/tarea                            |
| Fecha de Inicio      | `cluster.blocks.fields.startDate` | Última fecha/hora de adquisición del lock, formateada localmente |
| Tiempo Promedio (ms) | `cluster.blocks.fields.avgTime`   | Duración media de lock en milisegundos                           |
| Tiempo Mínimo (ms)   | `cluster.blocks.fields.minTime`   | Duración mínima histórica en milisegundos                        |
| Tiempo Máximo (ms)   | `cluster.blocks.fields.maxTime`   | Duración máxima histórica en milisegundos                        |
| Total Ejecuciones    | `cluster.blocks.fields.total`     | Número total de liberaciones de lock registradas                 |

**Filtros disponibles:**

| Filtro          | Tipo  | Regla                                                      | `data-testid`                |
|-----------------|-------|------------------------------------------------------------|------------------------------|
| Nombre de Tarea | Texto | Coincidencia parcial `LIKE %name%` insensible a mayúsculas | `cluster-blocks-filter-name` |

**Barra de acciones:**

| Acción       | Condición de disponibilidad                                          | `data-testid`                  |
|--------------|----------------------------------------------------------------------|--------------------------------|
| Filtrar      | Siempre disponible                                                   | `cluster-blocks-apply-filters` |
| Limpiar      | Siempre disponible                                                   | `cluster-blocks-clear-filters` |
| Exportar CSV | Siempre disponible; notifica vacío si no hay resultados tras filtrar | `cluster-blocks-export-csv`    |

- El listado muestra todas las métricas de cada bloqueo; no hay navegación a una pantalla de detalle.
- El filtrado, la ordenación y la paginación se resuelven en servidor (Spring Data `Pageable`).
- `data-testid` de la tabla: `cluster-blocks-table`.

### 2.5. Identificadores para pruebas (`data-testid`)

| Elemento                  | `data-testid`                  |
|---------------------------|--------------------------------|
| Formulario de filtros     | `cluster-blocks-filter-form`   |
| Filtro de nombre de tarea | `cluster-blocks-filter-name`   |
| Tabla de bloqueos         | `cluster-blocks-table`         |
| Botón Filtrar             | `cluster-blocks-apply-filters` |
| Botón Limpiar             | `cluster-blocks-clear-filters` |
| Botón Exportar CSV        | `cluster-blocks-export-csv`    |

### 2.6. Diagramas

#### 2.6.1. Flujo de adquisición y liberación de lock

```mermaid
flowchart TD
  A[Tarea solicita lock] --> B[ReentrantLock intra-instancia]
  B --> C[pg_advisory_lock inter-instancia]
  C --> D[Crear ClusterBlock si no existe]
  D --> E[start_date = CURRENT_TIMESTAMP BD]
  E --> F[Seccion critica de la tarea]
  F --> G[Calcular duracion con hora BD]
  G --> H[Actualizar metricas: total++, avg, min, max]
  H --> I[pg_advisory_unlock]
  I --> J[Liberar ReentrantLock]
```

---

## 3. Parte técnica

### 3.1. Componentes afectados

| Capa     | Elemento                                   | Responsabilidad                                                                                                                        |
|----------|--------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| Frontend | `BlockListComponent`                       | Consulta paginada, filtros del servidor, ordenación y exportación CSV. Muestra todas las métricas en el listado, sin vista de detalle. |
| Frontend | `ClusterService`                           | Llamadas REST de bloqueos para paginado, conteo y exportación.                                                                         |
| Frontend | `TpDataTableComponent`                     | Tabla reutilizable para ordenación, selección y paginación.                                                                            |
| Backend  | `ClusterBlockControllerImpl`                    | Endpoints REST de lectura de bloqueos.                                                                                                 |
| Backend  | `ClusterBlockService`                      | Consultas por criterios y por id; las operaciones CUD quedan prohibidas.                                                               |
| Backend  | `ClusterLockService`                       | Adquisición/liberación de locks y actualización automática de métricas.                                                                |
| Backend  | `ClusterBlockRepository`                   | JPA + Specifications + consultas nativas para advisory locks y hora de base de datos.                                                  |
| Domain   | `ClusterBlock`                             | Entidad JPA que persiste la estadística de bloqueo por recurso.                                                                        |
| Domain   | `ClusterBlockDTO` y `ClusterBlockCriteria` | Transporte y filtros de consulta del módulo.                                                                                           |
| Security | `SecurityConfig`                           | Reglas de autorización y protección del acceso al módulo.                                                                              |

### 3.2. Modelos de datos

#### Frontend (TypeScript)

```typescript
interface ClusterBlock {
  id: number;
  name: string;
  startDate: string | null;
  avgTime: number;
  minTime: number;
  maxTime: number;
  total: number;
}
```

#### Backend DTOs (Java)

```java
public record ClusterBlockDTO(
    Long id,
    String name,
    OffsetDateTime startDate,
    Long avgTime,
    Long minTime,
    Long maxTime,
    Long total
) {}
```

#### Entidades JPA

```java
@Entity
@Table(name = "cluster_block")
public class ClusterBlock extends BaseEntity {
    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    private OffsetDateTime startDate;

    @Column(nullable = false)
    private Long avgTime;

    @Column(nullable = false)
    private Long minTime;

    @Column(nullable = false)
    private Long maxTime;

    @Column(nullable = false)
    private Long total;
}
```

- Las métricas de tiempo (`avgTime`, `minTime`, `maxTime`) se almacenan en milisegundos.
- `total` es el número de veces que se ha liberado el lock para ese nombre de recurso.
- El cálculo de la media acumulada al liberar es: `((avg * (total-1)) + duration) / total`.
- El mínimo inicializa con la primera duración; ejecuciones posteriores aplican `Math.min`.
- El máximo aplica `Math.max` sobre el valor previo y la duración actual.
- `startDate` se actualiza con `CURRENT_TIMESTAMP` de la BD en cada adquisición exitosa.

### 3.3. Endpoints

Ruta base: `/api/v1/administration/cluster/blocks`.

| Método y ruta  | Descripción                                                                                                             | Respuesta                               |
|----------------|-------------------------------------------------------------------------------------------------------------------------|-----------------------------------------|
| `GET /`        | Obtiene bloqueos paginados con filtro opcional por `name` y ordenación `Pageable`                                       | 200 OK con `Page<ClusterBlockDTO>`      |
| `GET /count`   | Cuenta bloqueos que coinciden con el filtro `name` opcional                                                             | 200 OK con `Long`                       |
| `GET /{id}`    | Obtiene un bloqueo por identificador (expuesto en backend; no lo consume el frontend al no existir pantalla de detalle) | 200 OK con el bloqueo; 404 si no existe |
| `POST /`       | Creación manual no permitida                                                                                            | 405 Method Not Allowed                  |
| `PUT /{id}`    | Actualización no permitida                                                                                              | 405 Method Not Allowed                  |
| `PATCH /{id}`  | Modificación parcial no permitida                                                                                       | 405 Method Not Allowed                  |
| `DELETE /{id}` | Eliminación no permitida                                                                                                | 405 Method Not Allowed                  |

El controlador delega lectura en `ClusterNodeService` (que a su vez usa `ClusterBlockService`). Las operaciones CUD se interceptan en `SecurityConfig.denyAll()` y adicionalmente `ClusterBlockService` lanza `MethodNotAllowedException` por si la invocación llegase al servicio.

### 3.4. Validaciones

- El nombre de tarea y los criterios de filtrado se validan antes de consultar los bloqueos, y solo se aceptan valores válidos para la colección del backend.
- La pantalla de lectura no expone acciones de creación, edición ni borrado; cualquier intento de escritura se bloquea explícitamente por seguridad.
- El sistema exige que el backend compruebe la existencia del lock y el estado de la tarea antes de registrar o actualizar la métrica de bloqueo.
- Los datos de bloqueo se consideran de solo lectura para la UI, y cualquier operación no permitida debe devolver `405 Method Not Allowed`.

### 3.5. Exportación

- El botón de exportación funciona igual que en el resto de pantallas del módulo: está siempre disponible y exporta la totalidad de registros que cumplen los filtros activos.
- Para construir el CSV se reutiliza la misma consulta del listado contra los mismos métodos backend (`GET /api/v1/administration/cluster/blocks` y `GET /api/v1/administration/cluster/blocks/count`) con los filtros activos.
- La exportación incluye **todos los registros que cumplen los filtros activos**, no solo la página visible en pantalla.
- Si no existen filas coincidentes, la UI informa del caso y evita generar un archivo vacío.

### 3.6. Paginación, orden y filtros

- La paginación usa `page`, `size` y `sort` para enviar la ordenación y el tamaño de lote de la consulta.
- El filtro de nombre se aplica por coincidencia parcial y se envía solo si tiene valor no vacío.
- La ordenación se mantiene consistente con la representación de la tabla de métricas y la exportación usa exactamente los mismos criterios activos.
- Estado del listado en la URL (AC2.3): `?name=&page=&size=&sort=`, gestionado con `ListUrlState` (patrón en [list-filters.md §7](../../../03-technical/frontend/list-filters.md#7-estado-del-listado-en-la-url)).

### 3.7. Seguridad y permisos

- El acceso a los bloqueos se restringe por permisos del módulo de cluster; la visualización requiere lectura y cualquier operación de escritura queda bloqueada.
- Los métodos CUD están protegidos por `SecurityConfig.denyAll()` y los servicios lanzan `MethodNotAllowedException` para evitar ejecuciones accidentales.
- La UI de bloqueos es exclusivamente de lectura para proteger la integridad de los locks del sistema.

### 3.8. Reglas de comportamiento relevantes

- La obtención del bloqueo es transaccional y debe garantizar que el recurso no se ejecute simultáneamente por dos instancias distintas.
- Las métricas de tiempo y duración deben recalcularse siempre que se libera un lock para mantener la información actualizada.
- Si el recurso no existe, el sistema crea el registro del bloqueo y lo marca como activo durante la ejecución del proceso.

### 3.9. Doble nivel de locking y actualización de métricas

- `acquireLock(resourceName)`:
  1. Crea o recupera `ReentrantLock` en `ConcurrentHashMap<String, ReentrantLock>` por nombre (intra-instancia).
  2. Calcula `lockKey = resourceName.hashCode()` e invoca `pg_advisory_lock(lockKey)` (inter-instancia, bloqueante).
  3. Inserta el `ClusterBlock` si no existe (`ensureClusterBlockExists`), luego actualiza `start_date = CURRENT_TIMESTAMP` y guarda la hora BD de inicio.
- `releaseLock(resourceName)`:
  1. Calcula duración en milisegundos usando hora BD frente a la de adquisición.
  2. Invoca `updateBlockMetrics` para incrementar total y recalcular media, mínimo y máximo.
  3. Libera `pg_advisory_unlock(lockKey)`.
  4. Libera el `ReentrantLock` en bloque `finally`.
- `isLocked(resourceName)`: consulta el estado intra-instancia del `ReentrantLock`.

---

## 4. Pruebas

### 4.1. Cobertura unitaria (backend)

| Ubicación                                                                                                 | Alcance                                                                           |
|-----------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------|
| `core/src/test/java/org/myorganization/template/core/service/ClusterBlockServiceTest.java`                | Lectura por id, por criterios y `MethodNotAllowedException` en CUD                |
| `core/src/test/java/org/myorganization/template/core/service/ClusterLockServiceTest.java`                 | Flujos `acquireLock`, `releaseLock`, `isLocked` y cálculo de métricas acumuladas  |
| `webapp/src/test/java/org/myorganization/template/webapp/controller/ClusterBlockControllerTest.java`           | Contrato de los endpoints de bloqueos (paginado, count, por id, 405 en escritura) |
| `webapp/src/test/java/org/myorganization/template/webapp/integration/AuditAndClusterIntegrationTest.java` | Integración de locks y bloqueos en escenarios multi-componente                    |

### 4.2. Cobertura unitaria (frontend)

| Ubicación                                                 | Alcance                                                                                             |
|-----------------------------------------------------------|-----------------------------------------------------------------------------------------------------|
| `dashboard/src/app/core/services/cluster.service.spec.ts` | Métodos `findBlocksByCriteria`, `findAllBlocksByCriteria`, `countBlocksByCriteria`, `findBlockById` |

No hay actualmente pruebas unitarias específicas de `BlockListComponent` en el repositorio.

### 4.3. Cobertura E2E (Playwright)

Ubicación: `dashboard/e2e/tests/administration/cluster-blocks.spec.ts` (Page Object en `dashboard/e2e/pages/cluster-blocks.page.ts`).

| Caso                | Descripción                                            | Resultado esperado                                                                      |
|---------------------|--------------------------------------------------------|-----------------------------------------------------------------------------------------|
| Listado controlado  | Acceder a la pantalla tras iniciar sesión              | La tabla y filtros son visibles; no existen acciones de crear, editar ni eliminar       |
| Filtrado            | Filtrar por el nombre de una tarea existente y limpiar | El listado queda reducido a filas cuyo nombre coincide y se restaura al limpiar         |
| Métricas en listado | Observar una fila del listado                          | La fila muestra nombre, fecha de inicio y las cuatro métricas, sin navegación a detalle |
| Exportación CSV     | Exportar el listado de bloqueos                        | El navegador descarga un fichero con nombre `cluster_blocks_YYYY-MM-DD.csv`             |

La suite es de solo lectura y no modifica `cluster_block`. Para que existan filas visibles, el backend debe haber adquirido y liberado al menos un lock durante su ciclo de vida (habitualmente el bloqueo `NODOS` del `HeartbeatWorker`).

### 4.4. Datos de prueba

Los registros de `cluster_block` no se cargan mediante datos semilla: se generan automáticamente cuando `ClusterLockService` adquiere y libera locks durante la ejecución de tareas clusterizadas. Los tests E2E utilizan el usuario `admin` (`testUsers.valid` en `dashboard/e2e/fixtures/test-data.ts`), que debe poseer la acción `CLUSTER_LOCK_READ`.

### 4.5. Dependencias de ejecución

- La consulta requiere backend de integración levantado y base de datos PostgreSQL (los advisory locks no operan sobre H2).
- Los registros de `cluster_block` se generan automáticamente cuando `ClusterLockService` adquiere locks durante la ejecución de tareas clusterizadas; sin actividad no habrá filas visibles.
- La exportación solo descarga un fichero cuando existen filas que cumplan los filtros activos.
- Los tests E2E requieren que el usuario `admin` (definido en `testUsers.valid`) posea la acción `CLUSTER_LOCK_READ` y que el frontend se arranque con `--configuration=test` (perfil `test` de `playwright.config.ts`).

### 4.6. Casos de prueba detallados (TCY-CLB)

Catálogo de test cases derivado de los requisitos funcionales de bloqueos del cluster (`RF-CLB-*`, `RNF-CLB-*`). Para el marco global de pruebas, variables (`{{BASE_URL_UI}}`, `{{BASE_URL_API}}`, `{{ADMIN_USER}}`, `{{TODAY}}`) y modelo de ejecución, consultar el [Plan Maestro de Pruebas](../../../specification/test-case.md).

Precondición del ciclo: usuario con `CLUSTER_LOCK_READ`; backend con al menos un lock adquirido/liberado (habitualmente el bloqueo `NODOS` del `HeartbeatWorker`). Requiere PostgreSQL (los advisory locks no operan sobre H2). Pantalla de solo lectura.

#### TC-CLB-01 · Listado de bloqueos con métricas

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional · **Traza:** RF-CLB-1 (AC1.1–AC1.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; el backend ha generado al menos un bloqueo.
- **Teardown:** logout.

| # | Acción                                                    | Resultado esperado                                                                                                                           |
|---|-----------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/administration/cluster/blocks` | `cluster-blocks-table` visible con nombre de tarea, fecha de inicio, tiempo promedio/mínimo/máximo y total de ejecuciones; sin acciones CRUD |
| 2 | Ordenar y cambiar tamaño de página (5/10/20/50)           | Ordenación/paginación en servidor                                                                                                            |

#### TC-CLB-02 · Filtrado por nombre de tarea

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-CLB-2 (AC2.1–AC2.2) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; identificar el nombre de un bloqueo existente (p. ej. `NODOS`).
- **Teardown:** logout.

| # | Acción                                                                                                                      | Resultado esperado                                                        |
|---|-----------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------|
| 1 | Escribir parte del nombre en `cluster-blocks-filter-name` (insensible a mayúsculas) y pulsar `cluster-blocks-apply-filters` | El listado se reduce a las filas cuyo nombre coincide y vuelve a página 1 |

#### TC-CLB-03 · Métricas visibles en el listado (sin pantalla de detalle)

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-CLB-3 (AC3.1–AC3.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; al menos una fila.
- **Teardown:** logout.

| # | Acción                                       | Resultado esperado                                                                                                                 |
|---|----------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------|
| 1 | Observar una fila de `cluster-blocks-table`  | La fila muestra nombre de tarea, fecha de inicio y las cuatro métricas (promedio, mínimo, máximo, total), sin controles de edición |
| 2 | Comprobar que no existe navegación a detalle | Seleccionar la fila no abre ninguna pantalla de detalle; no existe el botón `cluster-blocks-back-to-list`                          |

#### TC-CLB-04 · Exportación CSV

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-CLB-4 (AC4.1–AC4.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** eliminar el fichero descargado; logout.

| # | Acción                                                                   | Resultado esperado                                                                                           |
|---|--------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------|
| 1 | Con filtros que devuelvan resultados, pulsar `cluster-blocks-export-csv` | Descarga `cluster_blocks_{{TODAY}}.csv` con todos los resultados filtrados, fechas en hora local y BOM UTF-8 |
| 2 | Filtrar por un nombre inexistente y exportar                             | Se notifica error y no se descarga ningún fichero                                                            |

#### TC-CLB-05 · Gestión controlada por el sistema

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Negativo, Seguridad, API · **Traza:** RF-CLB-5 (AC5.1–AC5.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** vía API con token de `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                                      | Resultado esperado                                                                                                   |
|---|-----------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------|
| 1 | Observar la pantalla                                                        | No hay acciones de crear/editar/eliminar                                                                             |
| 2 | `POST`/`PUT`/`PATCH`/`DELETE` sobre `/api/v1/administration/cluster/blocks` | 405 Method Not Allowed                                                                                               |
| 3 | Ejecutar una tarea clusterizada que adquiere y libera un lock               | Se crea el registro la primera vez y se actualizan sus métricas (total, promedio, mínimo, máximo) en cada liberación |

---

## Referencias

- [Plan Maestro de Pruebas](../../../specification/test-case.md)
- [Requisitos](../../../specification/requirements.md)
- [Glosario](../../../specification/glossary.md)
- [Modelo de datos](../../../specification/data-model.md)
- [Módulo Cluster](./cluster.md)
- [Autenticación y Gestión de Sesión](../../login/authentication.md)
- [Seguridad (backend)](../../../03-technical/backend/security.md)
- [API (backend)](../../../03-technical/backend/api.md)
- [Diseño (frontend)](../../../03-technical/frontend/design-system.md)
