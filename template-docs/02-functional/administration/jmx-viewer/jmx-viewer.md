# Visor JMX

Documentación funcional y técnica de la pantalla del visor JMX, dentro del módulo de Administración. Permite explorar, en modo solo lectura, los MBeans registrados en la JVM del nodo que atiende la petición: dominios, MBeans, atributos (con su valor) y operaciones disponibles (solo listadas). No modifica atributos ni invoca operaciones. Cada consulta queda en la auditoría.

- **Ruta frontend:** `/administration/jmx-viewer`
- **Componentes:** `JmxViewerComponent`, `JmxTreeComponent`, `JmxMBeanDetailComponent` y `JmxValueComponent`
- **Endpoint backend base:** `/api/v1/administration/jmx` (`JmxViewerController`)
- **Acceso:** toda la funcionalidad exige la acción `JMX_VIEWER_READ`
- **Alcance:** solo la JVM local del nodo; la consulta de otros nodos del cluster queda fuera de alcance
- **Especificación de origen:** [requirements](../../../../.kiro/specs/jmx-viewer/requirements.md) y [design](../../../../.kiro/specs/jmx-viewer/design.md)

> **Aviso de riesgo residual.** Aunque se enmascaren los atributos con nombres sensibles, un valor puede contener secretos en atributos con nombres no previstos (por ejemplo, propiedades del sistema o argumentos de la JVM en `java.lang:type=Runtime`). La acción `JMX_VIEWER_READ` debe asignarse solo a administradores de confianza y la lista de patrones sensibles es configurable. Además, leer un atributo puede ser costoso o bloquear: la lectura es síncrona y no tiene tiempo máximo.

---

## 1. Requisitos

Identificadores locales de este documento: `RF-JMX-*` (requisitos funcionales) y `RNF-JMX-*` (requisitos no funcionales). La correspondencia con los requisitos de la spec (`Requirement N`) se indica en cada uno.

### 1.1. Requisitos funcionales

#### RF-JMX-1: Acceso desde Administración

**Descripción:** el visor se abre desde el menú de Administración y solo para usuarios con la acción `JMX_VIEWER_READ` (Requirement 1).

**Criterios de aceptación:**

- AC1.1: La entrada "Visor JMX" del menú (clave `menu.administration.jmxViewer`) solo se muestra con `JMX_VIEWER_READ`.
- AC1.2: La pantalla se muestra en `/administration/jmx-viewer`.
- AC1.3: Sin la acción, la entrada del menú se oculta.
- AC1.4: Sin la acción, el acceso directo a la ruta redirige a la página de acceso denegado.

#### RF-JMX-2: Seguridad y solo lectura

**Descripción:** el acceso es de solo lectura y está protegido (Requirement 2).

**Criterios de aceptación:**

- AC2.1: La API solo expone endpoints `GET`.
- AC2.2: Cualquier otro método (`POST`, `PUT`, `PATCH`, `DELETE`) responde 405.
- AC2.3: Sin la acción `JMX_VIEWER_READ` se responde 403.
- AC2.4: Sin autenticar se responde 401.
- AC2.5: El servicio solo lee atributos y metadatos; nunca invoca operaciones ni modifica atributos.
- AC2.6: La acción está disponible para asignarse a perfiles desde la gestión de seguridad.

#### RF-JMX-3: Árbol de dominios y MBeans

**Descripción:** el usuario localiza el MBean en un árbol con buscador (Requirement 3).

**Criterios de aceptación:**

- AC3.1: Al abrir la pantalla se listan los dominios del `MBeanServer` en orden alfabético.
- AC3.2: Al expandir un dominio se listan sus MBeans ordenados alfabéticamente por `ObjectName`.
- AC3.3: Cada dominio muestra el número de MBeans que contiene.
- AC3.4: El campo de búsqueda filtra los MBeans cuyo `ObjectName` contiene el texto, sin distinguir mayúsculas.
- AC3.5: Si ningún MBean coincide, se muestra un mensaje de "sin resultados".
- AC3.6: El botón *Actualizar* recarga el árbol.

#### RF-JMX-4: Detalle de un MBean

**Descripción:** al seleccionar un MBean se muestran sus atributos y operaciones (Requirement 4).

**Criterios de aceptación:**

- AC4.1: Se muestran el `ObjectName`, la descripción y el nombre de clase.
- AC4.2: Se muestra una tabla de atributos con nombre, tipo, valor y marca de escribible.
- AC4.3: Se muestra una lista de operaciones con nombre, tipo de retorno y parámetros.
- AC4.4: Las operaciones se presentan solo como información, sin controles para invocarlas.
- AC4.5: Todos los atributos se presentan en solo lectura, incluidos los escribibles.
- AC4.6: Si el MBean ya no está registrado, la API responde 404 y la pantalla muestra el mensaje "MBean no encontrado".
- AC4.7: Si el `ObjectName` no es válido, o contiene comodines, la API responde 400.
- AC4.8: *Actualizar* con un MBean seleccionado recarga los valores de sus atributos.

#### RF-JMX-5: Presentación de valores

**Descripción:** los valores complejos se muestran de forma legible y acotada (Requirement 5).

**Criterios de aceptación:**

- AC5.1: El servicio convierte cada valor a una representación serializable en JSON.
- AC5.2: Los valores compuestos (mapas, listas, datos compuestos y tabulares) se muestran de forma estructurada.
- AC5.3: Un valor con más elementos que `max-collection-items` se recorta a los primeros elementos y se marca como truncado.
- AC5.4: Un texto de más de `max-value-length` caracteres se recorta y se marca como truncado.
- AC5.5: Si la lectura de un atributo falla, ese atributo se devuelve con un mensaje de error y el resto se devuelve con normalidad.
- AC5.6: Un valor nulo se muestra como el texto `null`.

#### RF-JMX-6: Protección de datos sensibles

**Descripción:** los secretos no salen del servidor (Requirement 6).

**Criterios de aceptación:**

- AC6.1: El valor de un atributo sensible se sustituye por `******`.
- AC6.2: La comparación del nombre con los patrones es por subcadena y no distingue mayúsculas.
- AC6.3: En valores compuestos, todo valor cuya clave coincide con un patrón sensible se sustituye por `******`, a cualquier nivel de anidamiento.
- AC6.4: Los patrones se leen de la configuración; por defecto `password`, `secret`, `token`, `credential` y `key`.

#### RF-JMX-7: Auditoría

**Descripción:** cada consulta queda registrada sin incluir valores (Requirement 7).

**Criterios de aceptación:**

- AC7.1: La consulta del detalle registra usuario, fecha y `ObjectName`.
- AC7.2: El registro nunca incluye valores de atributos.
- AC7.3: La consulta del árbol (dominios y MBeans) registra usuario y fecha.
- AC7.4: Si la consulta de un MBean falla (formato inválido, no registrado o error interno), se registra el fallo junto con el `ObjectName`.

#### RF-JMX-8: Interfaz y accesibilidad

**Descripción:** la pantalla es coherente con el resto del dashboard (Requirement 8).

**Criterios de aceptación:**

- AC8.1: Usa los componentes compartidos y el estilo del dashboard.
- AC8.2: Todas las etiquetas y mensajes tienen clave i18n en `es` y `en`.
- AC8.3: Durante una consulta se muestra un indicador de progreso.
- AC8.4: Un error de la API se muestra con el mecanismo de notificación de errores existente.
- AC8.5: El árbol y la tabla de atributos son navegables con teclado y cumplen WCAG 2.2 AA.
- AC8.6: En móvil, árbol y detalle se muestran apilados.
- AC8.7: Al situar el puntero sobre un dominio o un MBean del árbol se muestra el cursor de mano; los nodos deshabilitados mantienen el cursor por defecto.
- AC8.8: La tabla de atributos tiene el mismo estilo visual que las tablas de datos (`tp-data-table`/`.tp-table`) del resto del dashboard.

### 1.2. Requisitos no funcionales

- **RNF-JMX-1 (Autorización):** todos los endpoints exigen `JMX_VIEWER_READ` mediante una regla `hasAuthority` en `SecurityConfig`; los métodos distintos de `GET` se deniegan con `denyAll()`.
- **RNF-JMX-2 (Idioma):** todos los textos usan claves i18n `jmxViewer.*` y `menu.administration.jmxViewer`.
- **RNF-JMX-3 (Accesibilidad):** WCAG 2.2 AA: etiqueta en el buscador, árbol con `role="tree"`, región de detalle con `aria-live="polite"` y `role="alert"` en errores.
- **RNF-JMX-4 (Diseño adaptable):** la tabla de atributos se desplaza horizontalmente sin romper el layout.
- **RNF-JMX-5 (Trazabilidad):** la auditoría no incluye valores; un fallo al escribirla se registra en log y no altera la respuesta.
- **RNF-JMX-6 (Mínimo privilegio):** la acción debe asignarse solo a administradores de confianza (ver aviso de riesgo residual).
- **RNF-JMX-7 (Sin persistencia propia):** no se crean tablas ni entidades; la funcionalidad solo lee del `MBeanServer` y escribe en la auditoría existente.

---

## 2. Parte funcional

### 2.1. Objetivo

Permitir a administradores de confianza inspeccionar el estado de la JVM sin herramientas externas, con salvaguardas:

- Solo lectura: nunca se invocan operaciones ni se modifican atributos.
- Acción de seguridad específica `JMX_VIEWER_READ`.
- Valores acotados en longitud, número de elementos y profundidad.
- Enmascarado en el servidor de los valores sensibles.
- Auditoría de cada consulta, sin valores.

### 2.2. Estructura de la pantalla

```text
+---------------------------------------------------------------------+
| Visor JMX                                          [Actualizar]     |
+-----------------------------+---------------------------------------+
| [ Buscar MBean ]            | ObjectName                            |
| > java.lang (22)            | Descripción · Clase                   |
|   - java.lang:type=Memory   +---------------------------------------+
|   - java.lang:type=Runtime  | Atributos: nombre | tipo | valor | esc. |
| > java.nio (2)              | Operaciones: nombre | retorno | params |
+-----------------------------+---------------------------------------+
En móvil: árbol y detalle se apilan en vertical.
```

### 2.3. Reglas de negocio

| Regla                          | Valor                                                                            |
|--------------------------------|----------------------------------------------------------------------------------|
| Origen de datos                | `ManagementFactory.getPlatformMBeanServer()` (JVM local del nodo)                |
| Longitud máxima de un valor    | 10000 caracteres (`template.jmx-viewer.max-value-length`)                        |
| Elementos máximos de colección | 500 (`template.jmx-viewer.max-collection-items`)                                 |
| Profundidad máxima             | 6 (`template.jmx-viewer.max-depth`); al superarla el valor es `...` y se marca truncado |
| Patrones sensibles             | `password`, `secret`, `token`, `credential`, `key` (`template.jmx-viewer.sensitive-patterns`) |
| Valor enmascarado              | `******`                                                                         |
| Búsqueda                       | Subcadena sin distinguir mayúsculas, máximo 200 caracteres, con retardo de 300 ms |
| `ObjectName` con comodines     | Rechazado con 400                                                                |

### 2.4. Representación de valores

| Tipo de valor                              | Representación                                          |
|--------------------------------------------|---------------------------------------------------------|
| `null`                                     | `null` (la pantalla muestra el texto `null`)            |
| `String`                                   | Texto, recortado a `max-value-length`                   |
| `Boolean`, número finito                   | Sin cambios                                             |
| `NaN` o infinito                           | Texto con `toString()`                                  |
| Fecha o instante                           | Texto ISO-8601 en UTC                                   |
| `Enum`                                     | `name()`                                                |
| `CompositeData`, `Map`                     | Mapa clave a valor convertido                           |
| `TabularData`                              | Lista de filas, cada una como mapa                      |
| Colección o array (incluidos primitivos)   | Lista limitada a `max-collection-items`                 |
| Otro objeto                                | `toString()` recortado a `max-value-length`             |

### 2.5. Identificadores para pruebas (`data-testid`)

| Elemento                       | `data-testid`                                                    |
|--------------------------------|------------------------------------------------------------------|
| Campo de búsqueda              | `jmx-search`                                                     |
| Botón Actualizar               | `jmx-refresh`                                                    |
| Indicador de progreso          | `jmx-progress`                                                   |
| Dominio del árbol              | `jmx-domain-{name}`                                              |
| MBean del árbol                | `jmx-mbean-{index}`                                              |
| Sin resultados                 | `jmx-empty`                                                      |
| Detalle                        | `jmx-detail`                                                     |
| Cabecera del detalle           | `jmx-detail-object-name`, `jmx-detail-description`, `jmx-detail-class-name` |
| Indicación de selección        | `jmx-select-hint`                                                |
| Atributo                       | `jmx-attribute-{name}`                                           |
| Atributo con error / no legible | `jmx-attribute-error` / `jmx-attribute-unreadable`              |
| Sin atributos                  | `jmx-attributes-empty`                                           |
| Lista y operación              | `jmx-operations`, `jmx-operation-{name}`, `jmx-operations-empty` |
| Valor                          | `jmx-value-scalar`, `jmx-value-null`, `jmx-value-masked`, `jmx-value-map`, `jmx-value-list`, `jmx-value-truncated` |
| Error                          | `jmx-error`                                                      |

### 2.6. Diagramas

#### 2.6.1. Consulta del detalle de un MBean

```mermaid
sequenceDiagram
  participant U as Usuario
  participant C as JmxViewerControllerImpl
  participant S as JmxViewerService
  participant M as MBeanServer
  participant V as JmxValueConverter
  participant A as AuditService
  U->>C: GET mbean con name
  C->>S: getMBean
  S->>S: parsear ObjectName
  alt formato invalido o patron
    S->>A: registrar INVALID
    S-->>C: ValidationException
    C-->>U: 400
  else valido
    S->>M: isRegistered
    alt no registrado
      S->>A: registrar NOT_FOUND
      S-->>C: EntityNotFoundException
      C-->>U: 404
    else registrado
      S->>M: getMBeanInfo
      loop cada atributo legible
        S->>M: getAttribute
        S->>V: convert
      end
      S->>A: registrar SUCCESS
      S-->>C: JmxMBeanDetailDTO
      C-->>U: 200
    end
  end
```

#### 2.6.2. Tratamiento de un atributo

```mermaid
flowchart TD
  A["Leer atributo"] --> B{"Es legible"}
  B -->|No| C["Devolver sin valor ni error"]
  B -->|Si| D{"La lectura falla"}
  D -->|Si| E["Devolver error con el nombre de la excepcion"]
  D -->|No| F{"Nombre sensible"}
  F -->|Si| G["Devolver valor enmascarado"]
  F -->|No| H["Convertir y acotar el valor"]
```

### 2.7. Mensajes y notificaciones

- Un error de la API se muestra con el mecanismo de notificación de errores existente.
- Si el MBean seleccionado ya no existe, el detalle muestra un aviso (`role="alert"`, `jmx-error`) con el texto "MBean no encontrado"; el usuario puede pulsar *Actualizar* para recargar el árbol.
- Un atributo que no se pudo leer muestra "No se pudo leer: {error}" en su fila, sin afectar al resto.

---

## 3. Parte técnica

### 3.1. Componentes afectados

| Capa     | Elemento                                              | Responsabilidad                                                                 |
|----------|-------------------------------------------------------|---------------------------------------------------------------------------------|
| Frontend | `JmxViewerComponent`                                  | Pantalla standalone con `OnPush` y signals; orquesta árbol, detalle, búsqueda y *Actualizar*. |
| Frontend | `JmxTreeComponent`                                    | Árbol de dominios y MBeans (`role="tree"`, navegación con flechas) y buscador. Su SCSS aplica `cursor: pointer` a `[role='treeitem']:not([aria-disabled='true'])`. |
| Frontend | `JmxMBeanDetailComponent`                             | Cabecera, tabla de atributos y lista de operaciones, sin controles de edición. La tabla usa `card tp-card` > `table-responsive` > `table table-hover table-striped tp-table mb-0`, con `<caption>` y `th[scope]`. |
| Frontend | `JmxValueComponent`                                   | Valor recursivo: `null`, enmascarado, truncado, mapas y listas plegables.       |
| Frontend | `JmxViewerService` (`core/services`) y `jmx-viewer.model.ts` | Llamadas HTTP (`findDomains`, `findMBeans`, `findMBean`) y modelos.      |
| Backend  | `JmxViewerController` y `JmxViewerControllerImpl`     | Endpoints `GET`; las anotaciones Spring van solo en la interfaz; sin lógica de negocio. |
| Backend  | `JmxViewerService`                                    | Consulta el `MBeanServer`, delega la conversión y registra la auditoría.        |
| Backend  | `JmxValueConverter`, `SensitiveValueMasker`           | Clases puras: conversión acotada a JSON y detección de nombres sensibles.       |
| Backend  | `JmxViewerProperties`, `JmxViewerConfig`              | Propiedades `template.jmx-viewer.*` validadas y beans de configuración.         |
| Domain   | `JmxDomainDTO`, `JmxMBeanSummaryDTO`, `JmxMBeanDetailDTO`, `JmxAttributeDTO`, `JmxOperationDTO`, `JmxParameterDTO` | Contratos (records); sin dependencias de Spring. |
| Security | `SecurityConfig`                                      | `hasAuthority("JMX_VIEWER_READ")` para `GET` y `denyAll()` para `POST`, `PUT`, `PATCH` y `DELETE` bajo `/api/v1/administration/jmx/**`. |

Rutas de código: `core/.../service/jmx/`, `core/.../config/`, `webapp/.../controller/` y `dashboard/src/app/features/administration/pages/jmx-viewer/`.

### 3.2. Modelos de datos

No se crean tablas ni entidades.

#### Backend DTOs (Java)

```java
public record JmxDomainDTO(String name, int mbeanCount) {}
public record JmxMBeanSummaryDTO(String objectName, String domain) {}
public record JmxMBeanDetailDTO(String objectName, String className, String description,
    List<JmxAttributeDTO> attributes, List<JmxOperationDTO> operations) {}
public record JmxAttributeDTO(String name, String type, boolean readable, boolean writable,
    Object value, boolean masked, boolean truncated, String error) {}
public record JmxOperationDTO(String name, String returnType, String description,
    List<JmxParameterDTO> parameters) {}
public record JmxParameterDTO(String name, String type) {}
```

`value` es un árbol JSON (`String`, `Number`, `Boolean`, `null`, `List` o `Map`). `error` es `null` salvo que la lectura haya fallado; entonces contiene el nombre simple de la excepción, sin traza ni mensaje. Un atributo no legible se devuelve sin valor ni error.

#### Configuración

| Propiedad                                | Valor por defecto                              |
|------------------------------------------|------------------------------------------------|
| `template.jmx-viewer.max-value-length`   | `10000`                                        |
| `template.jmx-viewer.max-collection-items` | `500`                                        |
| `template.jmx-viewer.max-depth`          | `6`                                            |
| `template.jmx-viewer.sensitive-patterns` | `password, secret, token, credential, key`     |

### 3.3. Endpoints

Base: `/api/v1/administration/jmx`. Todos exigen `JMX_VIEWER_READ`. El `ObjectName` viaja como parámetro de consulta porque contiene caracteres no seguros en una ruta.

| Método y ruta   | Entrada                                                  | Respuestas                                        |
|-----------------|----------------------------------------------------------|---------------------------------------------------|
| `GET /domains`  | Ninguna                                                  | 200 `List<JmxDomainDTO>` ordenada por nombre; 401, 403 |
| `GET /mbeans`   | `domain` (opcional), `search` (opcional, máx. 200)       | 200 `List<JmxMBeanSummaryDTO>` ordenada por `objectName`; 400, 401, 403 |
| `GET /mbean`    | `name` (obligatorio, `ObjectName` exacto)                | 200 `JmxMBeanDetailDTO`; 400, 401, 403, 404       |

Cualquier ruta con `POST`, `PUT`, `PATCH` o `DELETE` responde 405 para un usuario autenticado y con la acción, y 401 sin token.

### 3.4. Validaciones

- Bean Validation en el controlador: `name` no en blanco y `search` de máximo 200 caracteres.
- `name` con formato inválido (`MalformedObjectNameException`) o con comodines (`isPattern()`): `ValidationException` (400) con mensaje genérico.
- MBean no registrado, o dado de baja durante la lectura: `EntityNotFoundException` (404).
- Fallo al obtener `MBeanInfo`: `IllegalStateException` genérica (500 sin traza).
- Los atributos se leen de uno en uno con `getAttribute` para que un fallo no impida mostrar el resto.

### 3.5. Seguridad y permisos

- Acción `JMX_VIEWER_READ` (tipo `READ`, nombre "Administración > Visualizador JMX"), sembrada en `data/v2.0.0/20261027-seed-actions.xml` (changeset `20261230-seed-jmx-viewer-read-action`, con precondición `MARK_RAN`).
- Asignación al perfil Administrador solo en el contexto `local` (`20261230-seed-local-profile-admin-jmx-viewer.xml`, incluido en `db.changelog-local.xml`); en otros entornos se asigna desde la pantalla de perfiles.
- Ruta frontend con `actionGuard` y `data.actions = ['JMX_VIEWER_READ']`; entrada de menú condicionada a la acción, que también figura en las listas del menú padre (`layout.component.ts`) y de `app.routes.ts`.
- Ver el aviso de riesgo residual al inicio del documento.

### 3.6. Reglas de comportamiento relevantes

- **Solo lectura:** el servicio usa `getMBeanInfo`, `getAttribute`, `queryNames`, `getDomains` e `isRegistered`; nunca `setAttribute` ni `invoke`.
- **Auditoría sin `@Auditable`:** `AuditAspect` solo registra llamadas correctas; el servicio llama directamente a `AuditService.log` para registrar también los fallos. Usa `OperationType.EXECUTE`, `AuditSection.SYSTEM` y entidad `JmxViewer`.
- **Detalle de auditoría:** `[LIST_DOMAINS]`, `[LIST_MBEANS] domain=<dominio> search=<texto recortado a 200>`, `[GET_MBEAN][SUCCESS] <objectName>` y `[GET_MBEAN][FAILED] <objectName>` (también para `INVALID` y `NOT_FOUND`). Nunca incluye valores.
- **Fallo de auditoría:** se captura y se registra con SLF4J, sin alterar la respuesta.
- **Enmascarado en el servidor:** por nombre de atributo y por clave dentro de valores compuestos; el valor real nunca sale del backend.
- **`MBeanServer` inyectado como bean:** permite sustituirlo en las pruebas.
- **Errores de lectura de atributo:** `MBeanException`, `RuntimeMBeanException`, `ReflectionException`, `UnsupportedOperationException` y `LinkageError` se devuelven en `error` sin detener el resto.
- **Sin paginación:** la lista de MBeans de un dominio se devuelve completa.

---

## 4. Pruebas

### 4.1. Cobertura unitaria y de integración (backend)

| Ubicación                                                                      | Alcance                                                                  |
|--------------------------------------------------------------------------------|--------------------------------------------------------------------------|
| `core/.../service/jmx/JmxViewerServiceDomainsPropertyTest`                     | Propiedad 1: dominios y MBeans ordenados y contados                      |
| `core/.../service/jmx/JmxViewerServiceSearchPropertyTest`                      | Propiedad 2: búsqueda por subcadena sin distinguir mayúsculas            |
| `core/.../service/jmx/JmxValueConverterSerializationPropertyTest`              | Propiedad 3: la conversión produce siempre JSON serializable             |
| `core/.../service/jmx/JmxValueConverterCollectionTruncationPropertyTest`       | Propiedad 4: truncado de colecciones                                     |
| `core/.../service/jmx/JmxValueConverterTextTruncationPropertyTest`             | Propiedad 5: truncado de texto                                           |
| `core/.../service/jmx/JmxViewerServiceAttributeFailurePropertyTest`            | Propiedad 6: un atributo que falla no afecta a los demás                 |
| `core/.../service/jmx/JmxValueConverterAttributeMaskingPropertyTest`           | Propiedad 7: enmascarado por nombre de atributo                          |
| `core/.../service/jmx/JmxValueConverterNestedMaskingPropertyTest`              | Propiedad 8: enmascarado de claves sensibles anidadas                    |
| `core/.../service/jmx/JmxViewerServiceInvalidNamePropertyTest`                 | Propiedad 9: un nombre inválido se rechaza con 400                       |
| `core/.../service/jmx/JmxViewerServiceReadOnlyPropertyTest`                    | Propiedad 10: el servicio nunca modifica ni invoca                       |
| `core/.../service/jmx/JmxViewerServiceTest`, `SensitiveValueMaskerTest`        | 404 y 400, metadatos, auditoría (usuario, `ObjectName`, sin valores, fallos) y patrones sensibles |
| `core/.../service/jmx/JmxViewerServiceIT`                                      | `MBeanServer` real: `java.lang:type=Memory` y `Runtime`, y MBean de prueba con atributo `Password` enmascarado |
| `core/.../config/JmxViewerPropertiesTest`                                      | Valores por defecto y sobrescritura de `template.jmx-viewer.*`           |
| `webapp/.../controller/JmxViewerControllerSecurityTest`                        | 200, 400, 404, 500 sin traza, 401, 403 y 405 en métodos de escritura     |
| `webapp/.../architecture/JmxViewerControllerArchitectureTest`                  | ArchUnit: el controlador solo declara métodos `GET`                      |
| `webapp/.../security/AuthorizationEnforcementProperties`                       | Incluye `/api/v1/administration/jmx/domains` en el mapeo de autorización |

### 4.2. Cobertura unitaria (frontend)

| Ubicación (`dashboard/src/app/...`)                                          | Alcance                                                          |
|------------------------------------------------------------------------------|------------------------------------------------------------------|
| `features/administration/pages/jmx-viewer/jmx-viewer.component.spec.ts`      | Carga, expansión, búsqueda, sin resultados, detalle, actualización, progreso y errores |
| `.../jmx-viewer/components/jmx-tree/jmx-tree.component.spec.ts`              | Árbol, contadores, búsqueda y teclado                            |
| `.../jmx-viewer/components/jmx-mbean-detail/jmx-mbean-detail.component.spec.ts` | Tabla de atributos (clases `tp-table`), operaciones sin controles de invocación, `null`, enmascarado y truncado |
| `.../jmx-viewer/jmx-viewer.access.spec.ts`                                   | Menú y guard                                                     |
| `.../jmx-viewer/jmx-viewer.i18n.spec.ts`                                     | Mismas claves `jmxViewer.*` en todos los ficheros i18n           |
| `core/services/jmx-viewer.service.spec.ts`                                   | Llamadas HTTP del servicio                                       |

### 4.3. Cobertura E2E (Playwright)

Implementada (tarea 9.1): Page Object `dashboard/e2e/pages/jmx-viewer.page.ts` y spec bajo `dashboard/e2e/tests/administration/`, con menú visible con la acción y oculto sin ella, acceso directo denegado, apertura de `java.lang` con consulta de `Memory`, vista móvil apilada y comprobación de accesibilidad. Los casos `TC-JMX-01` a `TC-JMX-06` describen estos escenarios y coinciden con los títulos de `jmx-viewer.spec.ts`. `TC-JMX-07` (búsqueda y actualización) no tiene prueba E2E y se cubre con `jmx-viewer.component.spec.ts`.

### 4.4. Datos de prueba

- Usuario `{{ADMIN_USER}}` con `JMX_VIEWER_READ` (en `local` se concede por semilla).
- Usuario sin `JMX_VIEWER_READ` para los casos de acceso denegado.
- MBeans estándar de la JVM: `java.lang:type=Memory` y `java.lang:type=Runtime`.

### 4.5. Dependencias de ejecución

- Backend con PostgreSQL y datos semilla; frontend servido para la vía UI.
- `JmxViewerServiceIT` usa el `MBeanServer` real de la JVM de pruebas.

### 4.6. Casos de prueba detallados (TCY-JMX)

Catálogo derivado de `RF-JMX-*` y `RNF-JMX-*`. El marco global, las variables y la convención de versión están en el [Plan Maestro de Pruebas](../../../specification/test-case.md).

Precondición del ciclo: usuario `{{ADMIN_USER}}` con `JMX_VIEWER_READ`.

#### TC-JMX-01 · Entrada de menú y apertura del visor

- **Versión:** 2.0 · **Prioridad:** Alta · **Tipo:** E2E · **Traza:** RF-JMX-1 (AC1.1, AC1.3), RF-JMX-3 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}` (posee `JMX_VIEWER_READ`).
- **Teardown:** No aplica.

| # | Acción                                                  | Resultado esperado                                                  |
|---|---------------------------------------------------------|---------------------------------------------------------------------|
| 1 | Expandir la sección Administración del menú             | La entrada del visualizador JMX es visible                          |
| 2 | Pulsar la entrada del menú                              | La URL pasa a `/administration/jmx-viewer`                          |
| 3 | Observar la pantalla                                    | Se muestran el buscador `jmx-search` y la indicación de seleccionar un MBean |

#### TC-JMX-02 · Entrada de menú oculta sin la acción

- **Versión:** 2.0 · **Prioridad:** Alta · **Tipo:** E2E, Seguridad · **Traza:** RF-JMX-1 (AC1.1, AC1.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** perfil con solo `USER_READ` y usuario asociado, creados por API.
- **Teardown:** eliminar el usuario y el perfil de prueba.

| # | Acción                                                                        | Resultado esperado                                    |
|---|-------------------------------------------------------------------------------|-------------------------------------------------------|
| 1 | Iniciar sesión con el usuario sin acción y abrir `/administration/security/users` | Se carga la pantalla de usuarios                  |
| 2 | Expandir la sección Administración del menú                                   | La sección es visible y no aparece la entrada JMX     |

#### TC-JMX-03 · Apertura de `java.lang` y consulta del MBean Memory

- **Versión:** 2.0 · **Prioridad:** Alta · **Tipo:** E2E · **Traza:** RF-JMX-3 (AC3.2), RF-JMX-4 (AC4.2) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                         | Resultado esperado                                                                 |
|---|----------------------------------------------------------------|------------------------------------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/administration/jmx-viewer`          | Se muestra el árbol de dominios                                                    |
| 2 | Expandir el dominio `java.lang`                                | `aria-expanded` es `true` y aparece el MBean `java.lang:type=Memory`               |
| 3 | Seleccionar `java.lang:type=Memory`                            | El detalle muestra `ObjectName`, clase y tabla de 4 columnas con `HeapMemoryUsage` (con valor) y `Verbose` |
| 4 | Observar la sección de operaciones                             | Las operaciones se listan sin botones de invocación                                |

#### TC-JMX-04 · Acceso directo denegado sin la acción

- **Versión:** 2.0 · **Prioridad:** Alta · **Tipo:** E2E, Seguridad · **Traza:** RF-JMX-1 (AC1.3, AC1.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** usuario sin `JMX_VIEWER_READ` (el mismo de TC-JMX-02).
- **Teardown:** eliminar el usuario y el perfil de prueba.

| # | Acción                                                         | Resultado esperado                                          |
|---|----------------------------------------------------------------|-------------------------------------------------------------|
| 1 | Iniciar sesión con el usuario sin acción                       | Se abandona `/login`                                        |
| 2 | Navegar a `{{BASE_URL_UI}}/administration/jmx-viewer`          | Redirige a `/forbidden` con el enlace `link-go-dashboard`   |
| 3 | Buscar `jmx-search` en la página                               | No existe                                                   |

#### TC-JMX-05 · Vista móvil apilada

- **Versión:** 2.0 · **Prioridad:** Media · **Tipo:** E2E · **Traza:** RF-JMX-8 (AC8.5), RNF-JMX-3 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; viewport de 375x812.
- **Teardown:** No aplica (el viewport es por prueba).

| # | Acción                                                                   | Resultado esperado                                                       |
|---|--------------------------------------------------------------------------|--------------------------------------------------------------------------|
| 1 | Abrir `/administration/jmx-viewer`, expandir `java.lang` y seleccionar `java.lang:type=Memory` | Árbol y detalle visibles                       |
| 2 | Comparar las posiciones de árbol y detalle                               | El detalle queda debajo del árbol, con el mismo origen horizontal y ancho superior a 300 px |
| 3 | Medir el desbordamiento horizontal de la página                          | No supera 1 px                                                           |

#### TC-JMX-06 · Accesibilidad y navegación con teclado

- **Versión:** 2.0 · **Prioridad:** Media · **Tipo:** E2E, Accesibilidad · **Traza:** RF-JMX-8 (AC8.6), RNF-JMX-4 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                                  | Resultado esperado                                                                 |
|---|-------------------------------------------------------------------------|------------------------------------------------------------------------------------|
| 1 | Abrir `/administration/jmx-viewer`                                      | El buscador tiene la etiqueta "Buscar MBeans", el árbol tiene `aria-label` y solo un `treeitem` tiene `tabindex="0"` |
| 2 | Enfocar `java.lang` y pulsar Enter, después ArrowDown y Enter           | Se expande el dominio, el foco pasa a un elemento de nivel 2 y se muestra el detalle |
| 3 | Revisar la región de detalle y la tabla de atributos                    | Región `aria-live="polite"`, `caption`, 4 cabeceras `th[scope="col"]` y cabeceras de fila `th[scope="row"]` |
| 4 | Revisar botones y enlaces visibles                                      | Todos tienen nombre accesible                                                      |

#### TC-JMX-07 · Búsqueda y actualización

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** E2E (no automatizado en Playwright; cubierto por pruebas unitarias del componente) · **Traza:** RF-JMX-3 (AC3.4, AC3.5, AC3.6), RF-JMX-4 (AC4.8) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                         | Resultado esperado                                                |
|---|----------------------------------------------------------------|-------------------------------------------------------------------|
| 1 | Escribir `MEMORY` en `jmx-search`                              | Solo se muestran MBeans cuyo `ObjectName` contiene `memory`, sin distinguir mayúsculas |
| 2 | Escribir un texto sin coincidencias                            | Aparece `jmx-empty` con el mensaje de sin resultados              |
| 3 | Borrar el texto, seleccionar un MBean y pulsar `jmx-refresh`   | Se recargan los valores de los atributos del MBean seleccionado   |

#### TC-JMX-08 · Autorización y solo lectura en la API

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** API, Seguridad · **Traza:** RF-JMX-2 (AC2.1 a AC2.4), RNF-JMX-1 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** token de `{{ADMIN_USER}}` y token de un usuario sin `JMX_VIEWER_READ`.
- **Teardown:** No aplica.

| # | Acción                                                                       | Resultado esperado                       |
|---|------------------------------------------------------------------------------|------------------------------------------|
| 1 | `GET {{BASE_URL_API}}/api/v1/administration/jmx/domains` sin token           | 401                                      |
| 2 | Mismo `GET` con el token sin la acción                                       | 403                                      |
| 3 | Mismo `GET` con `{{ADMIN_USER}}`                                             | 200 con la lista de dominios ordenada    |
| 4 | `POST`, `PUT`, `PATCH` y `DELETE` sobre `/api/v1/administration/jmx/domains` con `{{ADMIN_USER}}` | 405 en todos                |

#### TC-JMX-09 · Errores de la consulta de un MBean

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** API · **Traza:** RF-JMX-4 (AC4.6, AC4.7) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** token de `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                                          | Resultado esperado                          |
|---|---------------------------------------------------------------------------------|---------------------------------------------|
| 1 | `GET .../jmx/mbean?name=java.lang:type=Memory`                                  | 200 con atributos y operaciones             |
| 2 | `GET .../jmx/mbean?name=no-es-un-object-name`                                   | 400 sin traza                               |
| 3 | `GET .../jmx/mbean?name=java.lang:type=*`                                       | 400 (patrón con comodines)                  |
| 4 | `GET .../jmx/mbean?name=no.existe:type=X`                                       | 404 sin traza                               |
| 5 | `GET .../jmx/mbean` sin `name`                                                  | 400                                         |

#### TC-JMX-10 · Enmascarado de valores sensibles

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Integración, Seguridad · **Traza:** RF-JMX-6 (AC6.1 a AC6.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** MBean de prueba registrado con un atributo `Password` (como en `JmxViewerServiceIT`) y valores compuestos con claves sensibles (propiedad 8).
- **Teardown:** anular el registro del MBean de prueba.

| # | Acción                                         | Resultado esperado                                                            |
|---|------------------------------------------------|-------------------------------------------------------------------------------|
| 1 | Consultar el detalle del MBean de prueba       | El atributo `Password` devuelve `******` con `masked = true`                  |
| 2 | Convertir un valor compuesto con una clave `token` | El valor de esa clave es `******`; el resto de claves conserva su valor   |

#### TC-JMX-11 · Límites y atributos con error

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Unitaria, Integración · **Traza:** RF-JMX-5 (AC5.3 a AC5.6) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** `JmxViewerProperties` con límites reducidos y un MBean cuyo atributo lanza una excepción.
- **Teardown:** No aplica.

| # | Acción                                                        | Resultado esperado                                                     |
|---|---------------------------------------------------------------|------------------------------------------------------------------------|
| 1 | Consultar un atributo con más elementos que `max-collection-items` | Se devuelven solo los primeros elementos y `truncated = true`     |
| 2 | Consultar un atributo de texto mayor que `max-value-length`   | Texto recortado a ese tamaño y `truncated = true`                      |
| 3 | Consultar un MBean con un atributo que lanza excepción        | Ese atributo lleva `error` y sin valor; los demás se devuelven con normalidad |
| 4 | Consultar un atributo nulo en la pantalla                     | Se muestra el texto `null`                                             |

#### TC-JMX-12 · Auditoría de las consultas

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Integración, Seguridad · **Traza:** RF-JMX-7 (AC7.1 a AC7.4), RNF-JMX-5 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** token de `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                              | Resultado esperado                                                              |
|---|---------------------------------------------------------------------|---------------------------------------------------------------------------------|
| 1 | Consultar `GET .../jmx/mbean?name=java.lang:type=Memory`            | La auditoría contiene usuario, fecha y `[GET_MBEAN][SUCCESS] java.lang:type=Memory`, sin valores |
| 2 | Consultar un MBean inexistente                                      | La auditoría contiene `[GET_MBEAN][FAILED] <objectName>`                        |
| 3 | Consultar `GET .../jmx/domains`                                     | La auditoría contiene `[LIST_DOMAINS]` con usuario y fecha                      |

---

## Referencias

- [Plan Maestro de Pruebas](../../../specification/test-case.md)
- [Requisitos](../../../specification/requirements.md)
- [Casos de uso](../../../specification/use-cases.md)
- [Glosario](../../../specification/glossary.md)
- [Módulo Administración](../administration.md)
- [Auditoría](../audit/audit.md)
- [Editor SQL](../sql-editor/sql-editor.md)
- [Seguridad (backend)](../../../03-technical/backend/security.md)
- [Spec: requirements](../../../../.kiro/specs/jmx-viewer/requirements.md)
- [Spec: design](../../../../.kiro/specs/jmx-viewer/design.md)
