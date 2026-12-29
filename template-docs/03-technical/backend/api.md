# Arquitectura de API

## Introducción

Template desacopla completamente la lógica de negocio de los mecanismos utilizados para exponer los servicios.

Para ello, la plataforma distingue entre las API utilizadas por la interfaz de usuario y aquellas destinadas a la integración con sistemas externos.

Todas las API consumen los mismos servicios de negocio, garantizando que la lógica funcional se implemente una única vez.

---

# Arquitectura

```mermaid
flowchart LR

Angular["Angular Dashboard"]

subgraph APIs["Capa de APIs"]

UI["Frontend API"]

REST["REST API"]

SOAP["SOAP API"]

end

Business["Business Services"]

Persistence[(Database)]

Angular --> UI

UI --> Business

REST --> Business

SOAP --> Business

Business --> Persistence
```

La lógica de negocio permanece completamente independiente de la tecnología utilizada para exponer los servicios.

---

# Frontend API

## Objetivo

La Frontend API proporciona todos los servicios necesarios para la aplicación Angular.

Está optimizada para minimizar el número de peticiones realizadas por la interfaz de usuario.

No constituye una API pública y puede evolucionar conjuntamente con el frontend.

---

## Características

- Uso exclusivo del Dashboard.
- DTO específicos para la interfaz de usuario.
- Autenticación mediante JWT.
- Optimizada para reducir llamadas.
- No garantiza compatibilidad entre versiones.

---

## Ejemplo

```
GET /api/ui/dashboard

GET /api/ui/users

GET /api/ui/reports
```

---

# API de Integración

## Objetivo

Las API de integración permiten que aplicaciones externas interactúen con Template.

Estas API representan contratos públicos y deben mantenerse estables entre versiones.

---

## REST API

La REST API está orientada a aplicaciones modernas.

Características:

- JSON
- HTTPS
- Versionado
- OpenAPI
- JWT u otros mecanismos de autenticación

Ejemplo:

```
GET /api/rest/users

POST /api/rest/contracts
```

---

## SOAP API

La plataforma puede exponer servicios SOAP cuando sea necesario mantener compatibilidad con aplicaciones existentes.

Los contratos se publican mediante WSDL.

---

## Futuras API

La arquitectura permite incorporar nuevas tecnologías de integración sin modificar la lógica de negocio.

Por ejemplo:

- GraphQL
- gRPC
- Kafka
- WebSockets

---

# Organización

Todas las API siguen la misma estructura lógica.

```mermaid
flowchart TB
    Controller --> DTO
    DTO --> BS["Business Service"]
    BS --> Repository
    Repository --> Database
```

Cada API implementa únicamente la adaptación entre el protocolo utilizado y los servicios de negocio.

---

# Versionado

Las API públicas utilizan versionado.

Ejemplo:

```
/api/rest/v1

/api/rest/v2
```

La Frontend API evoluciona junto con la versión del Dashboard y no requiere mantener compatibilidad con versiones anteriores.

---

# Seguridad

Las API implementan autenticación y autorización.

Dependiendo del tipo de API podrán utilizarse diferentes mecanismos:

- JWT
- OAuth2
- API Keys
- Certificados
- Basic Authentication (SOAP)

La autorización siempre se realiza sobre los servicios de negocio.

---

# DTO

Las API nunca exponen directamente las entidades JPA.

Todas las operaciones utilizan objetos DTO específicos para cada consumidor.

Esto permite:

- Desacoplar la persistencia.
- Optimizar el tamaño de las respuestas.
- Mantener compatibilidad.
- Adaptar la información a cada consumidor.

---

# Gestión de errores

Todas las API proporcionan una respuesta uniforme en caso de error.

Las API REST utilizan códigos HTTP estándar.

Las API SOAP utilizan SOAP Fault.

---

# Documentación

Las API públicas se documentan mediante OpenAPI y, en el caso de SOAP, mediante WSDL.

La Frontend API no tiene por qué publicarse externamente, aunque puede documentarse internamente para facilitar el desarrollo del Dashboard.

---

# Principios de diseño

Todas las API desarrolladas sobre Template deben cumplir los siguientes principios:

- La lógica de negocio debe implementarse únicamente en los servicios de negocio.
- Las API actúan únicamente como adaptadores.
- No acceder directamente a la persistencia desde los controladores.
- No exponer entidades JPA.
- Mantener contratos estables para las API públicas.
- Optimizar la Frontend API para la experiencia de usuario.
- Documentar todas las API.

---

# Endpoints de búsqueda para el buscador global

El [buscador global](../../02-functional/global-search/global-search.md) del header reutiliza los endpoints paginados con criterios de usuarios y parámetros, y añade uno nuevo para interfaces:

| Método y ruta                                    | Parámetros                                              | Respuesta              | Permiso           |
|--------------------------------------------------|---------------------------------------------------------|------------------------|-------------------|
| `GET /api/v1/interfaces/configuration/search`    | `page`, `size`, `name`, `protocol`, `status`, `sort`    | 200 con `Page<InterfaceDTO>` | `INTERFACES_READ` |

`name` y `protocol` son parciales e insensibles a mayúsculas; `status` es exacto. El listado sin paginar `GET /api/v1/interfaces/configuration` se eliminó: el frontend obtiene la lista completa recorriendo las páginas de este endpoint (máximo 100 por página). Detalle en [configuración de interfaces](../../02-functional/interfaces/configuration/configuration.md#33-endpoints).

---

# Informes asociados a perfiles

Los informes se asocian al **perfil** (`profile2report`) y no al usuario. Un usuario ve y ejecuta los informes de su perfil. Detalle funcional en [reports.md](../../02-functional/reports/reports.md).

| Método y ruta                                     | Respuesta                                             | Permiso                                        |
|---------------------------------------------------|-------------------------------------------------------|------------------------------------------------|
| `GET /api/v1/reports`                             | 200 con los informes del perfil del usuario (vacía si no tiene perfil o informes) | `REPORT_READ`                  |
| `GET /api/v1/reports/all`, `/search`              | 200 con el catálogo (selector del formulario de perfil) | `REPORT_READ`, `PROFILE_READ` o `PROFILE_WRITE` |
| `GET /api/v1/reports/{id}/filters`                | 200; 403 si el informe no es de su perfil; 404 si no existe | `REPORT_READ`                            |
| `POST /api/v1/reports/{id}/execute`, `/{id}/export/{format}` | 200; 403 si no es de su perfil; 404 si no existe | `REPORT_EXECUTE`                       |

Contrato ampliado por el motor de definiciones de informe (detalle en [report-definitions.md](../../02-functional/reports/report-definitions.md#33-endpoints)):

| Método y ruta                                        | Respuesta                                                                      | Permiso                    |
|------------------------------------------------------|--------------------------------------------------------------------------------|----------------------------|
| `POST /api/v1/reports/{id}/execute?page=&size=&sort=` | `ReportResultDTO` (filas, columnas, paginación); `sort=campo,asc\|desc` en lista blanca; `400` si no es válido | `REPORT_EXECUTE`           |
| `POST /api/v1/reports/{id}/export/CSV`               | CSV real con límite `max-export-rows`; `400` si se supera                      | `REPORT_EXECUTE`           |
| `GET /api/v1/reports/{id}/definition`                | 200, 204 sin definición, 404 informe inexistente                               | `REPORT_DEFINITION_WRITE`  |
| `PUT /api/v1/reports/{id}/definition`                | 200 guardada; 400 con lista de errores                                         | `REPORT_DEFINITION_WRITE`  |
| `POST /api/v1/reports/{id}/definition/test`          | Resultado de prueba con límite bajo de filas, sin guardar                      | `REPORT_DEFINITION_WRITE`  |

Los errores SQL (`DataAccessException`/`SQLException`) responden `500` genérico sin texto SQL ni mensaje del driver.

Cambios de contrato en `/api/v1/administration/**` (incompatibles para clientes externos):

- `ProfileDTO` incorpora `reportIds` (lista de ids de informe, mismo tratamiento que `actionIds`). Errores: `400` si hay duplicados ("The report list contains duplicates"), `404` si un informe no existe, `403` si cambia el conjunto sin `PROFILE_GRANT`.
- `UserDTO` elimina `reportIds`; si un cliente lo envía, el backend lo ignora.

---

# Exportación a CSV

Todos los CSV se generan en el servidor (listados y informes). El dashboard solo envía los mismos filtros y la misma ordenación del listado, más el idioma elegido (`lang`) y la zona horaria del usuario (`timeZone`), y descarga el fichero recibido.

| Pantalla                | Endpoint (`GET`)                                         | Permiso                          |
|-------------------------|----------------------------------------------------------|----------------------------------|
| Usuarios                | `/api/v1/administration/security/users/export`           | `USER_READ` o `USER_WRITE`       |
| Perfiles                | `/api/v1/administration/security/profiles/export`        | `PROFILE_READ` o `PROFILE_WRITE` |
| Acciones                | `/api/v1/administration/security/actions/export`         | `ACTION_READ` o `ACTION_WRITE`   |
| Parámetros              | `/api/v1/administration/parameters/export`               | `SYSTEM_PARAMETER_READ` o `_WRITE` |
| Auditoría               | `/api/v1/administration/audit/export`                    | `SYSTEM_LOG_READ`                |
| Monitor de interfaces   | `/api/v1/interfaces/monitor/export`                      | `INTERFACES_READ`                |
| Configuración de interfaces | `/api/v1/interfaces/configuration/export`            | `INTERFACES_READ`                |
| Bloques del cluster     | `/api/v1/administration/cluster/blocks/export`           | `CLUSTER_LOCK_READ`              |
| Nodos del cluster       | `/api/v1/administration/cluster/nodes/export`            | `CLUSTER_NODE_READ` o `_WRITE`   |

- **Permisos:** cada exportación exige la misma autoridad que su listado (regla de `SecurityConfig` sobre la ruta base). La ordenación pasa por la misma lista blanca (`400` si el campo no está permitido).
- **Codificación:** UTF-8 con BOM (`Content-Type: text/csv;charset=UTF-8`), para que Excel y el Bloc de notas en Windows y los editores de Linux muestren bien tildes y símbolos. Saltos de línea `CRLF`.
- **Idioma:** las cabeceras y las etiquetas Sí/No se escriben en el idioma `lang` (`en` por defecto si no está soportado). Los textos están en `core/src/main/resources/csv-export/messages*.properties` y deben mantenerse alineados con `dashboard/src/assets/i18n`.
- **Fechas:** `yyyy-MM-dd HH:mm:ss` en la zona horaria `timeZone` (UTC si falta o no es válida).
- **Separador:** configurable con `template.reports.csv-separator` (variable `REPORTS_CSV_SEPARATOR`): `,` (por defecto), `;` o `|`. Usar `;` para Excel con configuración regional española. Aplica a los CSV de listados y de informes.
- **Límite:** `template.reports.max-export-rows` (`REPORTS_MAX_EXPORT_ROWS`, 100000 por defecto); `400` si se supera.
- **Seguridad del contenido:** los textos que empiezan por `= + - @` se prefijan con `'` para evitar inyección de fórmulas en hojas de cálculo.
- **Usuario autenticado:** `AbstractCriteria.loggedUsername` lleva el nombre de usuario de quien consulta. Los controladores lo informan al construir cada criteria (listado, recuento y exportación) para que cualquier consulta pueda usarlo.

# Resumen

Template diferencia claramente entre las API orientadas a la interfaz de usuario y aquellas destinadas a la integración con otros sistemas.

Esta separación permite optimizar cada interfaz para su consumidor específico, manteniendo una única implementación de la lógica de negocio y facilitando la evolución independiente de cada mecanismo de integración.