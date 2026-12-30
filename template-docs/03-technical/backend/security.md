# Seguridad

## Introducción

La seguridad constituye uno de los pilares fundamentales de **Template**.

La plataforma incorpora un modelo de seguridad completo que permite controlar tanto la autenticación de los usuarios como la autorización sobre las funcionalidades disponibles.

Su diseño sigue el principio de **Security by Design**, integrando los mecanismos de seguridad desde la propia arquitectura de la aplicación.

---

# Objetivos

El modelo de seguridad persigue los siguientes objetivos:

- Garantizar la autenticación de los usuarios.
- Controlar el acceso a las funcionalidades.
- Proteger la información sensible.
- Facilitar la integración con sistemas corporativos.
- Permitir distintos mecanismos de autenticación.
- Centralizar la gestión de permisos.

---

# Arquitectura

La seguridad se implementa como una capa transversal utilizada por toda la plataforma.

```mermaid
flowchart TB

User["Usuario"]

Frontend["Angular"]

Security["Spring Security"]

Business["Business Services"]

Database[(Database)]

User --> Frontend

Frontend --> Security

Security --> Business

Business --> Database
```

Todas las peticiones protegidas son validadas antes de acceder a la lógica de negocio.

---

# Modelo de seguridad

Template basa su modelo de autorización en cuatro elementos principales:

```mermaid
erDiagram

USER ||--o{ USER_ROLE : has

ROLE ||--o{ ROLE_PERMISSION : contains

PERMISSION ||--o{ ROLE_PERMISSION : assigned
```

Los conceptos principales son:

| Elemento | Descripción                             |
|----------|-----------------------------------------|
| Usuario  | Persona que accede al sistema           |
| Perfil   | Agrupación de permisos                  |
| Acción   | Permiso para ejecutar una funcionalidad |
| Sesión   | Contexto de autenticación del usuario   |

---

# Usuarios

Los usuarios representan las identidades autorizadas para acceder a la aplicación.

Entre otras características disponen de:

- Identificador.
- Nombre de usuario.
- Contraseña (o autenticación externa).
- Estado.
- Idioma.
- Preferencias.

---

# Perfiles

Los perfiles agrupan un conjunto de permisos.

Ejemplos:

- Administrador
- Supervisor
- Operador
- Consulta

Un usuario puede pertenecer a uno o varios perfiles.

---

# Acciones

Las acciones representan el nivel mínimo de autorización.

Cada funcionalidad protegida de la plataforma requiere una acción determinada.

Este enfoque permite desacoplar las funcionalidades de los perfiles concretos.

Todas las acciones deben registrarse en la tabla `ACCION`.

## Nomenclatura

El código de cada acción sigue el formato `<IDENTIFICADOR>_<SUFIJO>`, donde el sufijo indica el tipo de operación:

| Sufijo       | Significado                                      |
|--------------|--------------------------------------------------|
| `_READ`      | Leer, consultar o visualizar datos               |
| `_WRITE`     | Editar o modificar datos                         |
| `_EXECUTE`   | Ejecutar una operación                           |

## Catálogo de acciones

| Código                     | Descripción                                        |
|----------------------------|----------------------------------------------------|
| `DASHBOARD_READ`           | Visualizar el panel principal (Dashboard)          |
| `REPORT_READ`              | Acceder al módulo de Informes (catálogo y filtros) |
| `REPORT_EXECUTE`           | Ejecutar y exportar informes                       |
| `REPORT_DEFINITION_WRITE`  | Leer, guardar y probar la definición de un informe |
| `INTERFACES_READ`          | Acceder al módulo de Interfaces (Monitor y Config) |
| `USER_READ`                | Consultar usuarios                                 |
| `USER_WRITE`               | Crear, editar o eliminar usuarios                  |
| `PROFILE_READ`             | Consultar perfiles                                 |
| `PROFILE_WRITE`            | Crear, editar o eliminar perfiles                  |
| `ACTION_READ`              | Consultar acciones del sistema                     |
| `SYSTEM_PARAMETER_READ`    | Consultar parámetros del sistema                   |
| `SYSTEM_PARAMETER_WRITE`   | Modificar parámetros del sistema                   |
| `SYSTEM_LOG_READ`          | Consultar registros de auditoría                   |
| `CLUSTER_NODE_READ`        | Consultar nodos del clúster                        |
| `CLUSTER_NODE_WRITE`       | Modificar la configuración de nodos                |
| `CLUSTER_LOCK_READ`        | Consultar bloqueos del clúster                     |
| `SQL_EDITOR_EXECUTE`       | Usar el Editor SQL y su histórico (ver [Editor SQL](../../02-functional/administration/sql-editor/sql-editor.md)) |
| `JMX_VIEWER_READ`          | Usar el Visor JMX, de solo lectura (ver [Visor JMX](../../02-functional/administration/jmx-viewer/jmx-viewer.md)) |

## Reglas de visibilidad

Las acciones gobiernan qué opciones de menú ve cada usuario en el frontend (ver el mapeo menú → acción en [navigation.md](../frontend/navigation.md)):

1. **Definición de informes** (acción adicional): `/api/v1/reports/{id}/definition/**` exige `REPORT_DEFINITION_WRITE`; su regla en `SecurityConfig` va antes de las genéricas de `/api/v1/reports/**`. Las consultas de informes se ejecutan con un usuario de BD solo `SELECT`, en transacción `readOnly`, tras validar que son un único `SELECT` (ver [report-definitions.md](../../02-functional/reports/report-definitions.md#12-requisitos-no-funcionales)).
1. **Informes**: el acceso a la sección y al catálogo requiere `REPORT_READ` (menú, `GET /api/v1/reports/**`), mientras que ejecutar o exportar requiere además `REPORT_EXECUTE`. La visibilidad de cada informe individual depende de los informes asociados al **perfil** del usuario (`profile2report`): solo se muestran y pueden consultarse (`/{id}/filters`, `/{id}/execute`, `/{id}/export/{format}`) los informes de su perfil. Un usuario sin perfil, o con un perfil sin informes, no ve ninguno y recibe `403` al acceder a un informe concreto. Los informes visibles se resuelven en base de datos en cada petición, no desde claims del JWT.

   Los endpoints de catálogo `GET /api/v1/reports/all` y `GET /api/v1/reports/search` (que alimentan el selector de informes del formulario de perfil) se autorizan con `REPORT_READ`, `PROFILE_READ` o `PROFILE_WRITE`. Asociar o retirar informes de un perfil exige la autoridad `PROFILE_GRANT` (segregación de funciones, SEC-07) cuando el conjunto de informes cambia; editar solo el nombre o la descripción no la requiere.

2. **Interfaces**: toda la sección (Monitor y Configuración) se gobierna con una única acción (`INTERFACES_READ`).

3. **Herencia en secciones padre**: una sección del menú con varias opciones hijas se muestra únicamente si el usuario dispone de al menos una acción asociada a alguno de sus hijos.

   - **Seguridad** se muestra si el usuario tiene `USER_READ`, `USER_WRITE`, `PROFILE_READ`, `PROFILE_WRITE` o `ACTION_READ`.
   - **Cluster** se muestra si el usuario tiene `CLUSTER_NODE_READ`, `CLUSTER_NODE_WRITE` o `CLUSTER_LOCK_READ`.
   - **Administración** se muestra si el usuario tiene acceso a al menos una de sus subsecciones (Seguridad, Parámetros, Auditoría o Cluster).

---

# Autenticación

La plataforma soporta distintos mecanismos de autenticación.

Actualmente:

- Usuario y contraseña.
- JWT.
- Cookies HttpOnly.

Opcionalmente podrán incorporarse:

- LDAP.
- Active Directory.
- OAuth2.
- OpenID Connect.
- Single Sign-On.

La autenticación seleccionada dependerá de las necesidades del proyecto.

---

# Flujo de autenticación

```mermaid
sequenceDiagram

actor Usuario

participant Angular

participant API

participant Security

Usuario->>Angular: Login

Angular->>API: Credenciales

API->>Security: Validar usuario

Security-->>API: JWT

API-->>Angular: Cookie HttpOnly

Angular->>API: Petición protegida

API->>Security: Validar JWT

Security-->>API: Usuario autenticado

API-->>Angular: Respuesta
```

---

# Autorización

Una vez autenticado, el usuario únicamente podrá acceder a aquellas funcionalidades para las que disponga de autorización.

La autorización se realiza mediante acciones y no mediante perfiles.

Los perfiles únicamente agrupan dichas acciones.

---

# Seguridad de las API

Todas las API pueden protegerse mediante mecanismos de autenticación.

Dependiendo del tipo de API podrán utilizarse:

- JWT.
- OAuth2.
- API Keys.
- Basic Authentication.
- Certificados digitales.

La autorización siempre se realiza sobre la lógica de negocio.

---

# Gestión de sesiones

La plataforma utiliza autenticación basada en tokens.

El estado de autenticación se mantiene mediante:

- JWT.
- Cookies HttpOnly.

Este mecanismo evita el uso de sesiones tradicionales en el servidor y facilita el despliegue en arquitecturas distribuidas.

---

# Contraseñas

Las contraseñas nunca se almacenan en texto plano.

Se recomienda utilizar algoritmos robustos de hash, como BCrypt, junto con las políticas de seguridad definidas por la organización.

---

# Protección de datos

Template incorpora mecanismos para proteger la información sensible.

Entre ellos:

- HTTPS.
- Cookies seguras.
- Protección CSRF cuando sea necesaria.
- Validación de entradas.
- Control de acceso.
- Gestión de errores sin exposición de información sensible.

---

# Auditoría

Las operaciones sensibles pueden registrarse para facilitar el seguimiento de la actividad de los usuarios.

Entre otras:

- Inicio de sesión.
- Cierre de sesión.
- Modificación de usuarios.
- Cambios de permisos.
- Operaciones administrativas.

Los cambios de informes de un perfil se auditan con `@Auditable` (sección `SECURITY`, entidad `Profile`) en `ProfileService`. Para registrar en el campo de detalle los identificadores de informe añadidos y retirados, el servicio fija el texto mediante `AuditDetailContext` (`core/audit`), un contexto de hilo que `AuditAspect` consume al registrar la entrada tras una operación exitosa (si la operación falla, no se registra y el contexto se limpia). El registro se realiza dentro de la misma transacción que la operación auditada.

La auditoría se documenta en el módulo correspondiente.

---

# Integración corporativa

La plataforma permite integrarse con servicios corporativos de autenticación.

Por ejemplo:

- LDAP.
- Active Directory.
- Proveedores OAuth2.
- OpenID Connect.

Estas integraciones son opcionales y pueden configurarse según las necesidades de cada despliegue.

---

# Buenas prácticas

Durante el desarrollo deben respetarse las siguientes recomendaciones:

- No implementar lógica de autorización en el frontend.
- Validar siempre los permisos en el backend.
- No exponer información sensible.
- Utilizar siempre HTTPS.
- No almacenar contraseñas.
- Utilizar DTO para todas las API.
- Centralizar la gestión de permisos.
- Evitar permisos codificados en la aplicación.

---

# Documentación relacionada

Para ampliar la información consultar:

- [backend.md](backend.md)
- [api.md](api.md)
- [database-model.md](database-model.md)
- [coding-guidelines.md](../../04-development/coding-guidelines.md)

---

# Resumen

Template proporciona un modelo de seguridad completo basado en autenticación, autorización y protección de la información.

La separación entre usuarios, perfiles y acciones permite definir un sistema flexible y escalable, mientras que el uso de JWT, cookies HttpOnly y mecanismos estándar de autenticación facilita la integración con infraestructuras corporativas y el despliegue en arquitecturas modernas.