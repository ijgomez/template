# Design Document

## Overview

El visualizador JMX añade a Administración una pantalla de solo lectura donde un usuario con la acción `JMX_VIEWER_READ` explora los MBeans de la JVM del nodo que atiende la petición: árbol de dominios y MBeans, y, para el MBean elegido, sus atributos (con valor) y las operaciones disponibles (solo listadas). Cada consulta queda en la auditoría.

### Decisiones clave

| Decisión | Motivo |
|----------|--------|
| Solo lectura: el servicio usa `getMBeanInfo`, `getAttribute`, `queryNames`, `getDomains` e `isRegistered`. Nunca `setAttribute` ni `invoke`. | Requirement 2. Reduce el riesgo a fuga de información. |
| Se consulta `ManagementFactory.getPlatformMBeanServer()`. | Es la JVM local del nodo (alcance acordado). En WildFly incluye también los MBeans del servidor de aplicaciones. |
| Tres endpoints GET: `domains`, `mbeans` y `mbean`. El `ObjectName` viaja como parámetro de consulta, no como segmento de ruta. | Un `ObjectName` contiene `:`, `=`, `,`, `/` y comillas, que no son seguros en una ruta. |
| Los atributos se leen de uno en uno con `getAttribute`, no con `getAttributes`. | Un atributo que falla no debe impedir mostrar el resto (Requirement 5.5). |
| Un `ObjectName` con comodines (`isPattern()`) se rechaza con 400. | El endpoint de detalle consulta un único MBean. |
| La conversión de valores a JSON se hace en una clase pura, `JmxValueConverter`, con límites de longitud, de elementos y de profundidad. | Es lógica con casos límite; al ser pura se prueba con propiedades. |
| El enmascarado se aplica en el backend, por nombre de atributo y por clave dentro de valores compuestos. El valor real nunca sale del servidor. | Requirement 6. El frontend no es una barrera de seguridad. |
| Los patrones sensibles se leen de `template.jmx-viewer.sensitive-patterns`, con valores por defecto `password`, `secret`, `token`, `credential`, `key`. | Requirement 6.4. La coincidencia es por subcadena, sin distinguir mayúsculas. |
| La auditoría no usa `@Auditable`: `JmxViewerService` llama a `AuditService.log` directamente. | `AuditAspect` solo registra llamadas correctas; aquí también se registran los fallos (Requirement 7.4). Es el mismo enfoque que `SqlEditorService`. |
| Se usa `OperationType.EXECUTE` y `AuditSection.SYSTEM`. | No existe un tipo de operación de lectura; añadir uno cambiaría el modelo de auditoría y queda fuera de alcance. |
| Los métodos distintos de GET se deniegan en `SecurityConfig` con `denyAll()`, como en las demás pantallas de solo lectura (auditoría, interfaces). | Respuesta 405 coherente con el resto del proyecto (Requirement 2.2). |
| La acción se siembra con un changeset nuevo y se concede automáticamente al perfil Administrador solo en el contexto `local`. | En entornos desplegados el permiso se asigna desde la pantalla de perfiles (SEC-01). |
| No hay base de datos nueva ni histórico. | La funcionalidad no persiste datos propios; solo escribe en auditoría. |

### Riesgos residuales

- Aunque se enmascaren nombres sensibles, un valor puede contener secretos en atributos con nombres no previstos (por ejemplo, propiedades del sistema o argumentos de la JVM en `java.lang:type=Runtime`). La acción `JMX_VIEWER_READ` debe asignarse solo a administradores de confianza y la lista de patrones es configurable.
- Leer un atributo puede ser costoso o bloquear (por ejemplo, volcado de hilos). Esta iteración no añade tiempo máximo de lectura; la lectura es sincrónica en el hilo de la petición.
- La lista de MBeans de un dominio no se pagina. Una JVM con servidor de aplicaciones registra miles de MBeans, un volumen que se devuelve en una sola respuesta de pocos cientos de KB.

## Architecture

```mermaid
flowchart LR
    UI["JmxViewerComponent<br/>(dashboard)"] -->|GET domains, mbeans, mbean| CTRL["JmxViewerControllerImpl<br/>(webapp)"]
    CTRL --> SVC["JmxViewerService<br/>(core)"]
    SVC --> MBS[("MBeanServer<br/>JVM local")]
    SVC --> CONV["JmxValueConverter"]
    CONV --> MASK["SensitiveValueMasker"]
    SVC --> AUD["AuditService.log"]
    SVC --> PROP["JmxViewerProperties"]
```

```mermaid
sequenceDiagram
    participant U as Usuario
    participant C as JmxViewerControllerImpl
    participant S as JmxViewerService
    participant M as MBeanServer
    participant V as JmxValueConverter
    participant A as AuditService
    U->>C: GET /jmx/mbean?name=...
    C->>S: getMBean(name, username)
    S->>S: parsear ObjectName
    alt formato invalido o patron
        S->>A: log(INVALID)
        S-->>C: ValidationException
        C-->>U: 400
    else valido
        S->>M: isRegistered
        alt no registrado
            S->>A: log(NOT_FOUND)
            S-->>C: EntityNotFoundException
            C-->>U: 404
        else registrado
            S->>M: getMBeanInfo
            loop cada atributo legible
                S->>M: getAttribute
                S->>V: convert(nombre, valor)
            end
            S->>A: log(SUCCESS)
            S-->>C: JmxMBeanDetailDTO
            C-->>U: 200
        end
    end
```

### Reparto por módulo

| Módulo | Contenido |
|--------|-----------|
| `domain` | DTOs (`JmxDomainDTO`, `JmxMBeanSummaryDTO`, `JmxMBeanDetailDTO`, `JmxAttributeDTO`, `JmxOperationDTO`, `JmxParameterDTO`) y changeset de la acción. Sin dependencias de Spring. |
| `core` | `JmxViewerService`, `JmxValueConverter`, `SensitiveValueMasker`, `JmxViewerProperties`. |
| `webapp` | `JmxViewerController` y `JmxViewerControllerImpl`, reglas en `SecurityConfig`. Sin lógica de negocio. |
| `dashboard` | Feature `administration/pages/jmx-viewer`, servicio y modelos Angular, claves i18n, ruta y entrada de menú. |

## Components and Interfaces

### Backend (`core`)

| Clase | Responsabilidad |
|-------|-----------------|
| `JmxViewerService` | `List<JmxDomainDTO> listDomains(String username)`, `List<JmxMBeanSummaryDTO> listMBeans(String domain, String search, String username)` y `JmxMBeanDetailDTO getMBean(String name, String username)`. Consulta el `MBeanServer`, delega la conversión y registra la auditoría. El `MBeanServer` se inyecta como bean para poder sustituirlo en tests. |
| `JmxValueConverter` | Clase pura. `ConvertedValue convert(String attributeName, Object value)` devuelve `ConvertedValue(Object json, boolean truncated, boolean masked)`. Convierte a `String`, `Number`, `Boolean`, `null`, `List<Object>` o `Map<String, Object>`. |
| `SensitiveValueMasker` | Clase pura. `boolean isSensitive(String name)` compara el nombre con los patrones, por subcadena y sin distinguir mayúsculas. Expone la constante `MASK = "******"`. |
| `JmxViewerProperties` | `@ConfigurationProperties("template.jmx-viewer")` validado. |

Propiedades nuevas, con el prefijo `template` que exige la convención del proyecto:

| Propiedad | Valor por defecto |
|-----------|-------------------|
| `template.jmx-viewer.max-value-length` | `10000` |
| `template.jmx-viewer.max-collection-items` | `500` |
| `template.jmx-viewer.max-depth` | `6` |
| `template.jmx-viewer.sensitive-patterns` | `password, secret, token, credential, key` |

`max-depth` es una salvaguarda interna frente a estructuras cíclicas o muy profundas; no figura en los requisitos. Al superarla, el valor se sustituye por el texto `...` y se marca como truncado.

Reglas de conversión de `JmxValueConverter`:

| Tipo de valor | Representación |
|---------------|----------------|
| `null` | `null` |
| `String` | Texto, recortado a `max-value-length` (marca `truncated`) |
| `Boolean`, `Number` finito | Sin cambios |
| `Double` o `Float` `NaN` o infinito | Texto con `toString()` |
| `Date`, `Instant`, `TemporalAccessor` | Texto ISO-8601 en UTC |
| `Enum` | `name()` |
| `CompositeData` | `Map` clave a valor convertido |
| `TabularData` | `List` de filas, cada una convertida como `CompositeData` |
| `Map` | `Map` con las claves convertidas a texto |
| `Collection`, array (incluidos los primitivos) | `List`, limitada a `max-collection-items` elementos (marca `truncated`) |
| Otro objeto | `toString()` recortado a `max-value-length` |

Cuando la clave de un `Map` o de un `CompositeData` es sensible, su valor se sustituye por `MASK` en cualquier nivel de anidamiento.

### API REST (`webapp`)

Base: `/api/v1/administration/jmx`. Todas las rutas exigen `JMX_VIEWER_READ` mediante `hasAuthority` en `SecurityConfig`. Las anotaciones Spring van solo en la interfaz `JmxViewerController`.

| Método y ruta | Entrada | Salida |
|---------------|---------|--------|
| `GET /domains` | Ninguna | 200 `List<JmxDomainDTO>` ordenada por nombre |
| `GET /mbeans` | `domain` (opcional), `search` (opcional, máx. 200 caracteres) | 200 `List<JmxMBeanSummaryDTO>` ordenada por `objectName` |
| `GET /mbean` | `name` (obligatorio, `ObjectName` exacto) | 200 `JmxMBeanDetailDTO`; 400 formato inválido o patrón; 404 no registrado |

Cualquier ruta con POST, PUT, PATCH o DELETE responde 405. Sin autenticar responde 401 y sin la acción, 403.

### Frontend (`dashboard`)

```text
features/administration/pages/jmx-viewer/
├── jmx-viewer.component.ts|html|scss|spec.ts
└── components/
    ├── jmx-tree/              (dominios, MBeans y buscador)
    ├── jmx-mbean-detail/      (cabecera, atributos y operaciones)
    └── jmx-value/             (valor estructurado y recursivo)
core/services/jmx-viewer.service.ts
core/models/jmx-viewer.model.ts
```

| Elemento | Detalle |
|----------|---------|
| `JmxViewerComponent` | Standalone, `OnPush`, con signals (`domains`, `mbeans`, `selected`, `detail`, `search`, `loading`, `error`). En escritorio muestra árbol y detalle en dos columnas; en móvil, en vistas apiladas. |
| `JmxViewerService` (Angular) | `findDomains()`, `findMBeans(domain?, search?)` y `findMBean(name)`. Única capa que usa `HttpClient`. |
| Árbol | Carga los dominios al abrir con su número de MBeans. Al expandir un dominio pide sus MBeans. Con texto de búsqueda (con retardo de 300 ms) pide `mbeans?search=` y agrupa el resultado por dominio. Sin resultados muestra un mensaje. Implementado con `role="tree"`, `role="treeitem"` y navegación con flechas. |
| Detalle | Cabecera con `objectName`, descripción y clase. Tabla de atributos (`table-responsive`, con `<caption>`) y lista de operaciones. Sin ningún control de edición ni de invocación. |
| `JmxValueComponent` | Recursivo. Muestra `null` como el texto `null`, un valor enmascarado como texto fijo, y mapas y listas como estructura plegable. Indica los valores truncados. |
| Botón "Actualizar" | Recarga el árbol, o los atributos si hay un MBean seleccionado. Usa los botones `tp-*` compartidos. |
| Ruta | `jmx-viewer` en `administration.routes.ts` con `actionGuard` y `data.actions = ['JMX_VIEWER_READ']`. |
| Menú | Entrada `menu.administration.jmxViewer` con la acción `JMX_VIEWER_READ`. La acción se añade además a las listas del menú padre en `layout.component.ts` y de `app.routes.ts`. |
| i18n | Claves `jmxViewer.*` y `menu.administration.jmxViewer` en todos los ficheros de `assets/i18n`. |
| Accesibilidad | Etiqueta en el buscador, `aria-live="polite"` en la región de detalle, `role="alert"` en errores, foco gestionado al seleccionar un MBean. Objetivo WCAG 2.2 AA. |
| `data-testid` | `jmx-search`, `jmx-refresh`, `jmx-domain-{name}`, `jmx-mbean-{index}`, `jmx-detail`, `jmx-attribute-{name}`, `jmx-operation-{name}`, `jmx-error`, `jmx-empty`. |

## Data Models

No se crean tablas ni entidades. La funcionalidad solo lee del `MBeanServer` y escribe en la tabla de auditoría existente.

### Acción de seguridad

- Changeset `20261230-seed-jmx-viewer-read-action` añadido a `data/v2.0.0/20261027-seed-actions.xml`: código `JMX_VIEWER_READ`, tipo `READ`, nombre "Administración > Visualizador JMX". Con precondición `MARK_RAN` si ya existe, como el changeset del editor SQL.
- Fichero nuevo `data/v2.0.0/20261230-seed-local-profile-admin-jmx-viewer.xml` (contexto `local`) que concede la acción al perfil Administrador con un `INSERT ... SELECT` idempotente, incluido en `db.changelog-local.xml`.

### DTOs

```java
public record JmxDomainDTO(String name, int mbeanCount) {}

public record JmxMBeanSummaryDTO(String objectName, String domain) {}

public record JmxMBeanDetailDTO(
    String objectName, String className, String description,
    List<JmxAttributeDTO> attributes, List<JmxOperationDTO> operations) {}

public record JmxAttributeDTO(
    String name, String type, boolean readable, boolean writable,
    Object value, boolean masked, boolean truncated, String error) {}

public record JmxOperationDTO(
    String name, String returnType, String description, List<JmxParameterDTO> parameters) {}

public record JmxParameterDTO(String name, String type) {}
```

`value` es un árbol JSON (`String`, `Number`, `Boolean`, `null`, `List` o `Map`). `error` es `null` salvo que la lectura haya fallado; en ese caso contiene el nombre simple de la excepción, sin traza ni mensaje. Un atributo no legible (`readable = false`) se devuelve sin valor ni error.

### Registro de auditoría

`AuditLogEntry(username, OperationType.EXECUTE, AuditSection.SYSTEM, null, "JmxViewer", detail)`, con `detail`:

| Consulta | Detalle |
|----------|---------|
| Dominios | `[LIST_DOMAINS]` |
| MBeans | `[LIST_MBEANS] domain=<dominio> search=<texto recortado a 200>` |
| Detalle correcto | `[GET_MBEAN][SUCCESS] <objectName>` |
| Detalle con fallo | `[GET_MBEAN][FAILED] <objectName>` (también para `INVALID` y `NOT_FOUND`) |

El detalle nunca incluye valores de atributos. Los fallos de escritura de auditoría se capturan y se registran con SLF4J, sin alterar la respuesta.

## Error Handling

| Situación | Resultado |
|-----------|-----------|
| `name` ausente o vacío | 400 por Bean Validation. |
| `name` con formato inválido (`MalformedObjectNameException`) o con comodines | `ValidationException` (400) con mensaje genérico; se audita como `INVALID`. |
| MBean no registrado, o dado de baja durante la lectura (`InstanceNotFoundException`) | `EntityNotFoundException` (404); se audita como `NOT_FOUND`. |
| Fallo al leer un atributo (`MBeanException`, `RuntimeMBeanException`, `ReflectionException`, `UnsupportedOperationException`, `LinkageError`) | El atributo se devuelve con `error` y sin valor; el resto se devuelve con normalidad. |
| Fallo al obtener `MBeanInfo` (`IntrospectionException`, `ReflectionException`) | `IllegalStateException` genérica, 500 sin traza; se audita como `FAILED`. |
| Valor con más elementos o más texto que los límites | Se recorta y se marca `truncated = true`. |
| Método distinto de GET | 405 por `denyAll()`. |
| Sin autenticar | 401. Sin acción: 403. |
| `search` de más de 200 caracteres | 400 por Bean Validation. |
| Fallo al escribir auditoría | Se registra con SLF4J y no afecta a la respuesta. |

El frontend muestra los errores con el mecanismo de notificación existente; si el MBean seleccionado ya no existe, muestra un mensaje en el detalle e invita a actualizar el árbol.

## Testing Strategy

| Nivel | Qué cubre | Herramienta |
|-------|-----------|-------------|
| Propiedades backend | Propiedades 1 a 10 | jqwik 1.9.2, mínimo 100 iteraciones |
| Unitarias backend | `JmxViewerService` con un `MBeanServer` simulado: 404 y 400, metadatos del detalle, auditoría (usuario, `ObjectName`, ausencia de valores, fallos), no uso de `invoke` ni `setAttribute`. Defaults de `JmxViewerProperties` y su sobrescritura. | JUnit 5, Mockito, AssertJ, Instancio |
| Integración backend | `JmxViewerServiceIT` contra el `MBeanServer` real: `java.lang:type=Memory` y `java.lang:type=Runtime` devuelven atributos y operaciones, y un MBean de test con atributo `password` se devuelve enmascarado. | `*IT.java`, Spring Boot Test |
| Controlador y seguridad | MockMvc: 200, 400, 404, 401, 403 y 405 en POST, PUT, PATCH y DELETE. Se añade `/api/v1/administration/jmx/domains` al mapeo de `AuthorizationEnforcementProperties`. | MockMvc, Spring Security Test |
| Arquitectura | Reglas existentes de capas y sufijos; el controlador solo declara métodos GET. | ArchUnit |
| Componentes Angular | Árbol (carga, expansión, búsqueda, mensaje sin resultados, teclado), detalle (tabla, operaciones sin controles de invocación, `null`, enmascarado, truncado), actualización, progreso y errores. | Vitest, Angular Testing Library |
| E2E | Entrada de menú visible con la acción y oculta sin ella, acceso directo denegado, abrir `java.lang` y consultar `Memory`, vista móvil apilada y comprobación de accesibilidad. | Playwright, Page Object |
| Smoke | Los ficheros i18n contienen las mismas claves `jmxViewer.*`; la acción se siembra y se concede en `local`. | Test de ficheros, Testcontainers |

Los changesets y la configuración no llevan pruebas de propiedades; se cubren con las pruebas de integración y de ejemplo.

## Correctness Properties

Los criterios de interfaz, seguridad por método HTTP, auditoría, configuración y documentación se verifican con las pruebas de ejemplo, integración y smoke de la tabla anterior; no son propiedades.

### Property 1: Dominios y MBeans ordenados y contados

*For any* conjunto de `ObjectName` registrados en un `MBeanServer`, `listDomains` devuelve cada dominio exactamente una vez, en orden alfabético, con `mbeanCount` igual al número de MBeans de ese dominio; y *for any* dominio del conjunto, `listMBeans(domain, null)` devuelve exactamente los MBeans de ese dominio ordenados por `objectName`.

**Validates: Requirements 3.1, 3.2, 3.3**

### Property 2: La búsqueda filtra por subcadena sin distinguir mayúsculas

*For any* conjunto de `ObjectName` registrados y *for any* texto de búsqueda no vacío, `listMBeans(null, search)` devuelve exactamente los MBeans cuyo `objectName` contiene el texto, ignorando mayúsculas y minúsculas.

**Validates: Requirements 3.4**

### Property 3: La conversión produce siempre JSON serializable

*For any* valor generado (primitivos, `String`, `Date`, `Enum`, arrays, colecciones, `Map`, `CompositeData`, `TabularData`, objetos arbitrarios y anidamientos de estos), `JmxValueConverter.convert` devuelve un árbol compuesto solo por `String`, `Number` finito, `Boolean`, `null`, `List` y `Map` con claves `String`, y Jackson lo serializa sin error.

**Validates: Requirements 5.1**

### Property 4: Truncado de colecciones

*For any* colección de `n` elementos y límite `m >= 1`, la conversión devuelve exactamente `min(n, m)` elementos, que son los primeros en su orden original, y `truncated` es verdadero si y solo si `n > m`.

**Validates: Requirements 5.3**

### Property 5: Truncado de texto

*For any* texto de longitud `n` y límite `m >= 1`, la conversión devuelve un texto de longitud `min(n, m)` que es prefijo del original, y `truncated` es verdadero si y solo si `n > m`.

**Validates: Requirements 5.4**

### Property 6: Un atributo que falla no afecta a los demás

*For any* MBean con atributos legibles y *for any* subconjunto de ellos cuya lectura lanza una excepción, `getMBean` devuelve todos los atributos; los del subconjunto llevan `error` y sin valor, y los demás llevan su valor convertido y `error` nulo.

**Validates: Requirements 5.5**

### Property 7: Enmascarado por nombre de atributo

*For any* nombre de atributo que contenga un patrón sensible con cualquier combinación de mayúsculas y minúsculas y cualquier prefijo y sufijo, y *for any* valor, el atributo se devuelve con `value` igual a `******` y `masked = true`; y *for any* nombre que no contenga ningún patrón sensible, el valor no se enmascara.

**Validates: Requirements 6.1, 6.2**

### Property 8: Enmascarado de claves sensibles anidadas

*For any* estructura de `Map` y `CompositeData` anidados a cualquier profundidad hasta `max-depth`, todo valor cuya clave contiene un patrón sensible se devuelve como `******`, y todo valor cuya clave no lo contiene conserva su valor convertido.

**Validates: Requirements 6.3**

### Property 9: Un nombre inválido se rechaza con 400

*For any* cadena que no sea un `ObjectName` válido, o que sea un patrón con comodines, `getMBean` lanza `ValidationException` sin consultar el `MBeanServer` para leer atributos.

**Validates: Requirements 4.7**

### Property 10: El servicio nunca modifica ni invoca

*For any* `ObjectName` y *for any* secuencia de llamadas a `listDomains`, `listMBeans` y `getMBean`, el `MBeanServer` no recibe ninguna llamada a `setAttribute`, `setAttributes` ni `invoke`.

**Validates: Requirements 2.5**
