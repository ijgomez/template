# Documentación Funcional

Índice de la documentación funcional de la plantilla. Reúne la especificación de cada pantalla y módulo de la aplicación: qué hace, qué reglas de negocio aplica, cómo se comporta y cómo se verifica. Cada documento combina una parte funcional (qué cubre y qué flujos afecta) y una parte técnica (componentes, endpoints, modelo de datos y pruebas).

Para la documentación técnica transversal (layout, navegación, seguridad backend, API, modelo de datos) consulta `03-technical/`. Para la especificación global (glosario, requisitos de producto, casos de uso) consulta `specification/`.

## Convenciones

- Cada pantalla documenta sus requisitos con identificadores locales `RF-XXX-*` (funcionales) y `RNF-XXX-*` (no funcionales), donde `XXX` es un prefijo propio del documento.
- La estructura estándar de cada documento funcional debe seguir el formato definido en [Reglas de Documentación](../04-development/coding-guidelines/documentation.md).
- Este formato es común a cualquier modificación funcional, ya sea una incidencia, un bugfix, una corrección puntual o un evolutivo; no existe un formato alternativo para casos distintos.
- Los documentos de nivel superior de cada módulo (`administration.md`, `interfaces.md`, `security.md`, `cluster.md`) son índices que agrupan sus pantallas.

## Estructura

```text
02-functional/
├── login/                      Autenticación y acceso
│   ├── login.md                Pantalla de inicio de sesión
│   └── authentication.md       Modelo global de autenticación y sesión
├── dashboard/                  Página de inicio
│   └── dashboard.md
├── layout/                     Estructura visual de la aplicación
│   └── layout.md
├── global-search/              Buscador global del header
│   └── global-search.md
├── reports/                    Módulo de Informes
│   ├── reports.md              Ejecución y exportación de informes
│   └── report-definitions.md   Motor de definiciones de informe
├── interfaces/                 Módulo de Interfaces
│   ├── interfaces.md           Índice del módulo
│   ├── monitor/monitor.md      Monitor de actividad de integraciones
│   └── configuration/          Configuración de interfaces
│       └── configuration.md
└── administration/             Módulo de Administración
    ├── administration.md       Índice del módulo
    ├── security/               Seguridad
    │   ├── security.md         Índice de seguridad
    │   ├── users.md            Gestión de usuarios
    │   ├── profiles.md         Gestión de perfiles
    │   └── actions.md          Catálogo de acciones (permisos)
    ├── parameters/parameters.md  Parámetros globales
    ├── audit/audit.md          Registro de auditoría
    ├── sql-editor/sql-editor.md  Editor SQL
    ├── jmx-viewer/jmx-viewer.md  Visor JMX
    └── cluster/                Cluster (alta disponibilidad)
        ├── cluster.md          Índice de cluster
        ├── cluster-nodes.md    Nodos del cluster
        └── cluster-blocks.md   Bloqueos del cluster
```

## Módulos y pantallas

### Login (Autenticación y acceso)

Punto de entrada de todos los usuarios y modelo de autenticación de la plataforma.

| Documento                                                    | Descripción                                                                                                                                                                                                                                 |
|--------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| [Login](login/login.md)                                      | Pantalla de inicio de sesión: formulario de credenciales, validaciones, gestión de errores, selección de idioma y redirección al dashboard.                                                                                                 |
| [Autenticación y Gestión de Sesión](login/authentication.md) | Modelo global y transversal de autenticación: login y emisión de tokens, persistencia y recuperación de sesión, renovación del access token, logout, seguridad del refresh token y configuración externalizable (`RF-AUT-*` / `RNF-AUT-*`). |

### Dashboard y Layout

| Documento                          | Descripción                                                                                                                                         |
|------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------|
| [Dashboard](dashboard/dashboard.md) | Página de inicio con tarjetas de usuarios, nodos e interfaces con datos reales, estado del sistema, frescura y recarga (`RF-DSH-*` / `RNF-DSH-*`). |
| [Layout](layout/layout.md)          | Menú lateral según permisos, contraíble y redimensionable, barra superior, breadcrumb, pie y menú móvil (`RF-LAY-*` / `RNF-LAY-*`).                 |

### Buscador global

| Documento                                          | Descripción                                                                                                                      |
|----------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------|
| [Buscador global](global-search/global-search.md)  | Búsqueda transversal en usuarios, parámetros e interfaces desde el header, con popup agrupado, navegación al detalle y accesibilidad ARIA (`RF-GSR-*` / `RNF-GSR-*`). |

### Informes

| Documento                      | Descripción                                                                                                                                                                                              |
|--------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| [Informes](reports/reports.md) | Ejecución de los informes asociados al perfil del usuario (`profile2report`), con filtros dinámicos, paginación en servidor y exportación en múltiples formatos. Incluye el componente reutilizable de selección múltiple de informes. |
| [Definición de informes](reports/report-definitions.md) | Motor declarativo: definición JSON (filtros, consulta SQL de solo lectura y columnas), ejecución en datasource de solo lectura, exportación CSV y administración de la definición (`RF-RDE-*` / `RNF-RDE-*`). |

### Interfaces

Supervisión e integración de la aplicación con sistemas externos.

| Documento                                                            | Descripción                                                                                                                  |
|----------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------|
| [Interfaces](interfaces/interfaces.md)                               | Índice del módulo: visión unificada del estado, la actividad y la configuración de las interfaces.                           |
| [Listado de Interfaces](interfaces/interface-list/interface-list.md) | Listado de actividad de las integraciones: consulta y filtrado de los logs de operación de las interfaces.                   |
| [Configuración](interfaces/configuration/configuration.md)           | Consulta en solo lectura de la definición y el estado de las interfaces registradas, con filtros, detalle y exportación CSV. |

### Administración

Pantallas y dominios reservados a operadores y administradores.

| Documento                                          | Descripción                                                           |
|----------------------------------------------------|-----------------------------------------------------------------------|
| [Administración](administration/administration.md) | Índice del módulo: agrupa seguridad, parámetros, auditoría y cluster. |

#### Seguridad

| Documento                                        | Descripción                                                                                                        |
|--------------------------------------------------|--------------------------------------------------------------------------------------------------------------------|
| [Seguridad](administration/security/security.md) | Índice de las pantallas de seguridad (usuarios, perfiles y acciones).                                              |
| [Usuarios](administration/security/users.md)     | Consulta, alta, edición y eliminación de usuarios, con asignación de perfil y exportación CSV.                    |
| [Perfiles](administration/security/profiles.md)  | Consulta, alta, edición y eliminación de perfiles, con asociación de las acciones y los informes a los que dan acceso. |
| [Acciones](administration/security/actions.md)   | Catálogo de permisos del sistema (semilla), con consulta, edición de metadatos y exportación; sin alta ni borrado. |

#### Parámetros

| Documento                                             | Descripción                                                                                               |
|-------------------------------------------------------|-----------------------------------------------------------------------------------------------------------|
| [Parámetros](administration/parameters/parameters.md) | Gestión de los parámetros globales de la aplicación, con validación de compatibilidad entre tipo y valor. |

#### Auditoría

| Documento                                  | Descripción                                                                                               |
|--------------------------------------------|-----------------------------------------------------------------------------------------------------------|
| [Auditoría](administration/audit/audit.md) | Consulta y exportación del registro de auditoría del sistema; de solo lectura desde la interfaz y la API. |

#### Editor SQL

| Documento | Descripción |
|-----------|-------------|
| [Editor SQL](administration/sql-editor/sql-editor.md) | Ejecución controlada de sentencias DML con transacción única, límites de filas y tiempo, auditoría e histórico por usuario. |

#### Visor JMX

| Documento | Descripción |
|-----------|-------------|
| [Visor JMX](administration/jmx-viewer/jmx-viewer.md) | Consulta de solo lectura de dominios, MBeans, atributos y operaciones de la JVM local, con enmascarado de valores sensibles y auditoría. |

#### Cluster

Alta disponibilidad y coordinación de instancias.

| Documento                                                        | Descripción                                                                                                      |
|------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------|
| [Cluster](administration/cluster/cluster.md)                     | Índice del módulo: instancias registradas, salud operativa, nodo maestro y bloqueos distribuidos.                |
| [Nodos del Cluster](administration/cluster/cluster-nodes.md)     | Consulta del estado de las instancias, filtrado, detalle, exportación y designación controlada del nodo maestro. |
| [Bloqueos del Cluster](administration/cluster/cluster-blocks.md) | Consulta de los registros de bloqueos (locks) con métricas de ejecución por tarea, filtrado y exportación CSV.   |

## Referencias

- [Índice general de la documentación](../README.md)
- [Reglas de documentación](../04-development/coding-guidelines/documentation.md)
- [Requisitos de la aplicación](../specification/requirements.md)
- [Glosario](../specification/glossary.md)
