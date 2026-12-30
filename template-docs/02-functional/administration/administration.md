# Administración

Documentación funcional del módulo de Administración. Agrupa las pantallas y dominios reservados a operadores y administradores de la aplicación: seguridad, parámetros globales, registro de auditoría y orquestación de cluster. Los documentos de este área describen el comportamiento funcional y técnico de las pantallas colgadas de `/administration`:

- **Seguridad:** gestión de usuarios, perfiles y catálogo de acciones del sistema. Controla identidad, autorización y asignación de permisos.
- **Parámetros:** mantenimiento CRUD de los parámetros globales de la aplicación, con tipado fuerte (`STRING`, `INTEGER`, `BOOLEAN`, `DATE`) y validación de compatibilidad entre tipo y valor.
- **Auditoría:** consulta de solo lectura y exportación del registro de operaciones ejecutadas en el sistema, con trazabilidad de actor, operación, sección y entidad afectada.
- **Editor SQL:** ejecución controlada de sentencias DML (`SELECT`, `INSERT`, `UPDATE`, `DELETE`) con transacción única, límites de filas y tiempo, auditoría e histórico por usuario.
- **Visor JMX:** exploración de solo lectura de los MBeans de la JVM del nodo (dominios, atributos y operaciones), con enmascarado de valores sensibles y auditoría de cada consulta.
- **Cluster:** orquestación de alta disponibilidad: nodos del cluster (estado, maestro, heartbeat, métricas) y consulta de bloqueos distribuidos por tarea con métricas acumuladas de duración.

Todos los módulos comparten la protección por `actionGuard` a nivel de ruta frontend y, en backend, reglas de autorización en Spring Security; las operaciones de escritura sensibles se registran automáticamente en auditoría.

## Conceptos clave

| Concepto   | Descripción                                                                        |
|------------|------------------------------------------------------------------------------------|
| Seguridad  | Gestión de usuarios, perfiles y permisos funcionales del sistema.                  |
| Parámetros | Catálogo global de configuración con tipado fuerte y validación de compatibilidad. |
| Auditoría  | Registro inmutable de operaciones realizadas por usuarios y procesos del sistema.  |
| Cluster    | Orquestación de alta disponibilidad, salud de nodos y exclusión mutua distribuida. |
| Editor SQL | Pantalla para ejecutar DML contra la base de datos de la aplicación, con auditoría e histórico. |

## Modelo de entidades

Las entidades principales del módulo Administración se distribuyen por submódulo:

- **Seguridad:** `Usuario`, `Perfil`, `Acción`. Controlan identidad, asignación de roles y permisos funcionales.
- **Parámetros:** `Parameter` (entidad de negocio), con código único, valor textual y tipado declarado.
- **Auditoría:** `AuditLog` (append-only), con campos de trazabilidad de cada operación auditable.
- **Editor SQL:** `SqlHistory` (histórico de ejecuciones por usuario, tabla `sql_history`).
- **Cluster:** `ClusterTask`, `ClusterNode`, `ClusterBlock`, `ClusterJob`. Gestionan instancias, tareas clusterizadas y exclusión mutua distribuida.

```mermaid
classDiagram
    class Usuario {
        +Long id
        +String username
        +String email
        +String status
    }

    class Perfil {
        +Long id
        +String code
        +String name
    }

    class Accion {
        +Long id
        +String code
        +String type
    }

    class Parameter {
        +Long id
        +String code
        +String value
        +String type
    }

    class AuditLog {
        +Long id
        +String username
        +String operationType
        +String section
        +String entityName
        +OffsetDateTime timestamp
    }

    class ClusterTask {
        +Long id
        +String name
        +String description
        +Integer nodes
        +Integer minNodes
    }

    class ClusterNode {
        +Long id
        +String hostname
        +String ip
        +String status
        +Boolean master
    }

    class ClusterBlock {
        +Long id
        +String name
        +Long avgTime
        +Long total
    }

    class ClusterJob {
        +Long id
        +String status
    }

    Usuario "1" --> "N" Perfil : pertenece
    Perfil "N" --> "N" Accion : asigna
    ClusterTask "1" --> "N" ClusterJob : orquesta
    ClusterNode "1" --> "N" ClusterJob : ejecuta
    ClusterTask "1" --> "1" ClusterBlock : bloqueado_por
```

### Relaciones de negocio

- Un usuario pertenece a uno o varios perfiles, y cada perfil agrupa acciones; la autorización en UI y API se basa en la suma de acciones de sus perfiles.
- Un parámetro se identifica por su código; su valor persiste como texto y se valida contra su tipo tanto en frontend como en el servicio de dominio.
- Un registro de auditoría es inmutable: se crean tras completar una operación auditable correctamente y carecen de API pública de escritura.
- Una tarea clusterizada (`ClusterTask`) se bloquea por nombre a través de un `ClusterBlock` y se ejecuta como `ClusterJob` sobre un `ClusterNode`; en el cluster existe un único nodo maestro activo.

## Seguridad

Permisos principales del módulo:

- **Seguridad:** `USER_READ`, `USER_WRITE`, `PROFILE_READ`, `PROFILE_WRITE`, `ACTION_READ`, `ACTION_WRITE`.
- **Parámetros:** `SYSTEM_PARAMETER_READ`, `SYSTEM_PARAMETER_WRITE`.
- **Auditoría:** `SYSTEM_LOG_READ`.
- **Cluster:** `CLUSTER_NODE_READ`, `CLUSTER_NODE_WRITE`, `CLUSTER_LOCK_READ`.
- **Editor SQL:** `SQL_EDITOR_EXECUTE`.
- **Visor JMX:** `JMX_VIEWER_READ`.

## Navegación

```
Administración > Auditoria
Administración > Cluster
Administración > Editor SQL
Administración > Visor JMX
Administración > Parametros
Administración > Seguridad
```

## Pantallas

| Pantalla                                 | Tipo    | Descripción |
|------------------------------------------|---------|-------------|
| [Seguridad](./security/security.md)      | Sección |             |
| [Parámetros](./parameters/parameters.md) | Pagina  |             |
| [Auditoría](./audit/audit.md)            | Pagina  |             |
| [Cluster](./cluster/cluster.md)          | Sección |             |
| [Editor SQL](./sql-editor/sql-editor.md) | Pagina  | Ejecución controlada de SQL (DML) con histórico y auditoría. |
| [Visor JMX](./jmx-viewer/jmx-viewer.md) | Pagina  | Consulta de solo lectura de los MBeans de la JVM local. |

## Referencias

- [Seguridad](security/security.md)
- [Parámetros](parameters/parameters.md)
- [Auditoría](audit/audit.md)
- [Cluster](cluster/cluster.md)
- [Editor SQL](sql-editor/sql-editor.md)
- [Visor JMX](jmx-viewer/jmx-viewer.md)
