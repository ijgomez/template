# Template Documentation

Bienvenido a la documentación del proyecto **Template**.

En este directorio se encuentra toda la documentación funcional y técnica de la plantilla. Aquí se describen la arquitectura, las funcionalidades, las decisiones de diseño, las guías de desarrollo y la especificación funcional que sirven como referencia para la creación de nuevas aplicaciones basadas en esta plataforma.

## Índice

### Introducción

Describe la arquitectura general, las tecnologías utilizadas y la estructura del proyecto.

- [Visión general](01-introduction/overview.md)
- [Arquitectura](01-introduction/architecture.md)
- [Tecnologías utilizadas](01-introduction/technologies.md)
- [Estructura del proyecto](01-introduction/project-structure.md)

### Funcionalidades

Describe los distintos módulos funcionales de la aplicación.

- [Login](02-functional/login/login.md)
  - [Autenticación y Gestión de Sesión](02-functional/login/authentication.md)
- [Dashboard](02-functional/dashboard/dashboard.md)
- [Layout](02-functional/layout/layout.md)
- [Buscador global](02-functional/global-search/global-search.md)
- [Informes](02-functional/reports/reports.md)
  - [Definición de informes](02-functional/reports/report-definitions.md)
- [Interfaces](02-functional/interfaces/interfaces.md)
  - [Listado de Interfaces](02-functional/interfaces/interface-list/interface-list.md)
  - [Configuración](02-functional/interfaces/configuration/configuration.md)
- [Administración](02-functional/administration/administration.md)
  - [Seguridad](02-functional/administration/security/security.md)
    - [Usuarios](02-functional/administration/security/users.md)
    - [Perfiles](02-functional/administration/security/profiles.md)
    - [Acciones](02-functional/administration/security/actions.md)
  - [Parámetros](02-functional/administration/parameters/parameters.md)
  - [Auditoría](02-functional/administration/audit/audit.md)
  - [Editor SQL](02-functional/administration/sql-editor/sql-editor.md)
  - [Visor JMX](02-functional/administration/jmx-viewer/jmx-viewer.md)
  - [Cluster](02-functional/administration/cluster/cluster.md)
    - [Nodos del Cluster](02-functional/administration/cluster/cluster-nodes.md)
    - [Bloqueos del Cluster](02-functional/administration/cluster/cluster-blocks.md)

### Documentación técnica

#### Frontend

- [Layout](03-technical/frontend/layout.md)
- [Navegación](03-technical/frontend/navigation.md)
- [Internacionalización](03-technical/frontend/internacionalizacion.md)
- [PWA](03-technical/frontend/pwa.md)
- [Notificaciones](03-technical/frontend/notifications.md)
- [Componentes](03-technical/frontend/components.md)
- [Filtros de listados](03-technical/frontend/list-filters.md)

#### Backend

- [Seguridad](03-technical/backend/security.md)
- [Modelo de datos](03-technical/backend/database-model.md)
- [API](03-technical/backend/api.md)
- [Liquibase](03-technical/backend/liquibase.md)

### Desarrollo

- [Instalación](04-development/installation.md)
- [Configuración](04-development/configuration.md)
- [Compilación](04-development/build.md)
- [Entornos](04-development/environments.md)
- [Buenas prácticas](04-development/coding-guidelines.md)
- [Test](04-development/testing.md)
- [Release](04-development/release.md)
- [Figma](04-development/ia/figma.md)
- [Serena](04-development/ia/serena.md)
- [Reglas de documentación](04-development/coding-guidelines/documentation.md)

### Especificación funcional

Documentación funcional completa del sistema.

- [Visión general]()
- [Glosario](specification/glossary.md)
- [Requisitos](specification/requirements.md)
- [Casos de uso](specification/use-cases.md)
- [Modelo de datos](specification/data-model.md)
- [Wireframes]()
- [Mockups]()
- [Diagramas]()
- [Reglas de negocio]()
- [Historias de usuario]()
- [Criterios de aceptación]()
- [Siguientes pasos](specification/roadmap.md)
