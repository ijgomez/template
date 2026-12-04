# Estructura del proyecto

## Introducción

El proyecto **Template** está organizado como un conjunto de repositorios especializados que agrupan los distintos componentes de la plataforma.

Esta organización permite mantener separados los diferentes ámbitos de responsabilidad (backend, frontend, despliegue, base de datos y documentación), facilitando el mantenimiento, la evolución y la reutilización de cada uno de ellos.

La siguiente figura muestra la estructura general del proyecto.

```text
template/                          ← Raíz del workspace
├── template/                      ← Backend principal (multi-módulo Maven)
│   ├── pom.xml                    ← POM padre
│   ├── commons/                   ← Utilidades y librerías comunes
│   ├── cluster/                   ← Gestión del cluster y alta disponibilidad
│   ├── domain/                    ← Modelo de dominio (Entidades, DTO, VO) + migraciones Liquibase
│   ├── core/                      ← Servicios y lógica de negocio
│   ├── webapp/                    ← API REST, seguridad y configuración
│   └── dashboard/                 ← Frontend Angular
│
├── template-dist/                 ← Scripts de compilación y despliegue
├── template-docker/               ← Contenedores Docker y Docker Compose
├── template-properties/           ← Configuración por entorno
└── template-docs/                 ← Documentación funcional y técnica
```

---

# Organización de los componentes

La plataforma se divide en varios componentes independientes, cada uno con una responsabilidad claramente definida.

## Backend (`template`)

Contiene toda la lógica de negocio de la aplicación.

Está organizado como un proyecto **Maven multi-módulo**, donde cada módulo implementa una responsabilidad concreta.

| Módulo    | Descripción                                                                                      |
|-----------|--------------------------------------------------------------------------------------------------|
| commons   | Clases, utilidades y componentes reutilizables                                                   |
| cluster   | Funcionalidades de alta disponibilidad y coordinación entre nodos                                |
| domain    | Modelo de dominio, entidades JPA, DTO y objetos de transferencia                                 |
| core      | Servicios de negocio, repositorios, procesos y lógica de aplicación                              |
| ws        | Lógica de servicios web                                                                          |
| dashboard | Frontend Angular (módulo Maven `pom`); compila y testea el frontend con Maven                    |
| webapp    | API REST, configuración de Spring Boot y seguridad; empaqueta el `dist/` del dashboard en el WAR |

Las dependencias entre módulos y el orden del reactor Maven son:

```text
commons → domain → core → cluster → ws → dashboard → webapp
```

- `domain` depende de `commons`.
- `cluster` depende de `core` y `commons` (aloja `ClusterLockService` y `ClusterHeartbeatService`, que implementan las interfaces `Heartbeat*`).
- `core` depende de `domain` (y transitivos).
- `webapp` depende de `core` (salida WAR); el `dashboard` se construye antes que `webapp` para que su `dist/` exista al empaquetar el WAR.

---

## Frontend (`dashboard`)

Contiene la aplicación cliente desarrollada con **Angular**. Reside como módulo `dashboard/` dentro del backend (`template/template/dashboard/`).

Es responsable de:

- Interfaz de usuario.
- Navegación.
- Internacionalización.
- Gestión del estado.
- Consumo de la API REST.
- Funcionalidades PWA.

El frontend puede evolucionar independientemente del backend siempre que se mantengan los contratos de la API.

### Estructura modular del frontend

La aplicación Angular sigue una organización por feature y separa claramente componentes de pantalla y componentes reutilizables:

```text
template/dashboard/src/app/
├── app.routes.ts
├── core/
│   ├── models/
│   ├── services/
│   └── guards/
├── features/
│   ├── reports/
│   │   ├── components/
│   │   │   └── report-selected-list/
│   │   ├── pages/
│   │   │   └── report-list/
│   │   ├── services/
│   │   └── reports.routes.ts
│   ├── security/
│   │   ├── components/
│   │   │   └── action-selected/
│   │   ├── models/
│   │   ├── pages/
│   │   │   ├── user-list/
│   │   │   └── ...
│   │   ├── services/
│   │   └── security.routes.ts
│   ├── cluster/
│   │   ├── components/
│   │   │   └── node-jobs/
│   │   ├── pages/
│   │   └── cluster.routes.ts
│   └── ...
└── shared/
    ├── components/
    ├── directives/
    └── pipes/
```

En esta convención:

- `pages/` agrupa pantallas o rutas principales de la feature, como `report-list`.
- `components/` contiene componentes reutilizables dentro de la misma feature, como `report-selected-list`.
- `models/` agrupa las interfaces y tipos propios de la feature, como `action.model.ts`.
- `services/` centraliza llamadas a la API y lógica de acceso a datos.

Esto mantiene la estructura Angular más clara y facilita la reutilización de componentes sin mezclar responsabilidades.

---

## Base de datos (`domain`)

La definición y evolución del modelo de datos reside dentro del módulo `domain`, junto a las entidades JPA. Los changelogs se ubican en `template/template/domain/src/main/resources/db/changelog/`.

Las modificaciones del esquema se gestionan mediante **Liquibase**, permitiendo:

- Versionar la base de datos.
- Automatizar migraciones.
- Mantener sincronizados todos los entornos.

---

## Configuración (`template-properties`)

Centraliza la configuración utilizada por los distintos entornos de ejecución.

Incluye, entre otros:

- Desarrollo.
- Integración.
- Preproducción.
- Producción.

Esta separación permite desacoplar la configuración del código fuente.

---

## Despliegue (`template-dist`)

Contiene los scripts necesarios para la construcción y despliegue de la plataforma.

Entre otras tareas:

- Compilación.
- Empaquetado.
- Publicación.
- Instalación.

Los scripts están organizados por sistema operativo cuando es necesario.

---

## Contenedores (`template-docker`)

Incluye la infraestructura necesaria para ejecutar la plataforma mediante Docker.

Puede contener, entre otros:

- Dockerfiles.
- Docker Compose.
- Configuración de redes.
- Volúmenes.

Su objetivo es facilitar la puesta en marcha de entornos locales y de integración.

---

## Documentación (`template-docs`)

Contiene toda la documentación funcional y técnica del proyecto.

La documentación está organizada en distintas secciones:

- Introducción.
- Arquitectura.
- Funcionalidades.
- Desarrollo.
- Especificación funcional.

---

# Organización del repositorio

La separación del proyecto en varios componentes proporciona numerosas ventajas:

- Separación clara de responsabilidades.
- Independencia entre frontend y backend.
- Evolución independiente de cada componente.
- Reutilización entre proyectos.
- Facilidad de despliegue.
- Mantenimiento simplificado.

Esta organización constituye la estructura de referencia para todos los proyectos desarrollados a partir de Template.

---

# Convenciones de estructura

- Usar kebab-case para todos los nombres de directorios y módulos.
- Mantener el modelo de ramas: `master` para código estable, `release/*` para candidatos a release.
- No añadir lógica de negocio en `webapp`; delegar siempre a `core`.
- No añadir dependencias de Spring en `domain`; debe ser un módulo Java puro (salvo JPA y `Pageable` de `spring-data-commons`, usado por `AbstractCriteria`).
- Los ficheros de propiedades sensibles (contraseñas, tokens) nunca se versionan; usar `template-properties` solo para plantillas o propiedades no sensibles.
- Los changelogs de Liquibase se mantienen en formato **XML** dentro de `domain` (`template/template/domain/src/main/resources/db/changelog/**`).
