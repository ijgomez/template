# Perfiles (Gestión de perfiles)

Documentación funcional y técnica de la pantalla de gestión de perfiles, dentro del módulo de Administración > Seguridad. Permite consultar, filtrar, crear, editar y eliminar los perfiles de la aplicación, así como asociarles las acciones a las que tienen acceso y los informes que pueden ver y ejecutar los usuarios que tengan ese perfil.

- **Ruta frontend:** `/administration/security/profiles`
- **Componentes:** `ProfileListComponent` (listado) y `ProfileFormComponent` (detalle / alta / edición)
- **Endpoint backend base:** `/api/v1/administration/security/profiles` (`ProfileController`)
- **Acceso:** el módulo exige `PROFILE_READ` y la escritura requiere `PROFILE_WRITE`; además, conceder o modificar las acciones o los informes de un perfil requiere `PROFILE_GRANT`, y `GET /references` se permite a usuarios con cualquiera de `USER_READ`, `USER_WRITE`, `PROFILE_READ` o `PROFILE_WRITE`

---

## 1. Requisitos

Identificadores locales de este documento: `RF-PRO-*` (requisitos funcionales) y `RNF-PRO-*` (requisitos no funcionales).

### 1.1. Requisitos funcionales

#### RF-PRO-1: Consulta paginada de perfiles

**Descripción:** el sistema debe permitir consultar los perfiles en un listado paginado y ordenable.

**Criterios de aceptación:**
- AC1.1: El listado muestra las columnas nombre, descripción, acciones y fecha de creación.
- AC1.2: Todas las columnas son ordenables (ascendente/descendente).
- AC1.3: La paginación permite navegar entre páginas y cambiar el tamaño de página.

#### RF-PRO-2: Búsqueda y filtrado

**Descripción:** el sistema debe permitir filtrar el listado por nombre.

**Criterios de aceptación:**
- AC2.1: El filtro de nombre aplica coincidencia parcial.
- AC2.2: Al aplicar el filtro, el listado vuelve a la primera página.
- AC2.3: La acción de limpiar restablece el filtro y recarga el listado completo.
- AC2.4: La URL del listado refleja los filtros, la página, el tamaño de página y el orden activos: recargar o compartir la URL muestra el mismo listado. Los cambios no añaden entradas al historial del navegador y, al volver del detalle, se conservan.

#### RF-PRO-3: Alta de perfil

**Descripción:** un usuario con permiso de escritura debe poder crear nuevos perfiles.

**Criterios de aceptación:**
- AC3.1: El formulario exige nombre y permite definir una descripción y una colección de acciones.
- AC3.2: Un alta válida devuelve 201 y el nuevo perfil aparece en el listado.
- AC3.3: No se permiten acciones duplicadas dentro del mismo perfil.
- AC3.4: Tras el alta correcta se vuelve al listado y se recarga.
- AC3.5: El nombre debe ser único dentro del sistema. La unicidad se valida en frontend (el formulario consulta al backend al informar el nombre, muestra el error bajo el campo y en el resumen de errores, y deshabilita el guardado) y en backend (el servicio rechaza el duplicado con `409 Conflict`).

#### RF-PRO-4: Edición de perfil

**Descripción:** un usuario con permiso de escritura debe poder modificar los datos de un perfil existente.

**Criterios de aceptación:**
- AC4.1: Se puede cambiar el nombre y la descripción.
- AC4.2: Se puede reemplazar la lista de acciones asignadas.
- AC4.3: Una edición válida devuelve 200 y el cambio se refleja en el listado.
- AC4.4: Al cambiar el nombre se aplica la misma regla de unicidad que en el alta (AC3.5), ignorando el propio perfil; conservar el nombre actual no genera error.

#### RF-PRO-5: Eliminación de perfil

**Descripción:** un usuario con permiso de escritura debe poder eliminar un perfil, con confirmación previa.

**Criterios de aceptación:**
- AC5.1: La eliminación solicita confirmación explícita mediante un modal.
- AC5.2: Una eliminación confirmada devuelve 204 y el perfil desaparece del listado.
- AC5.3: Cancelar la confirmación no elimina el perfil.
- AC5.4: Un perfil asignado a usuarios no puede eliminarse y devuelve error de uso.

#### RF-PRO-6: Detalle de perfil

**Descripción:** el sistema debe permitir consultar el detalle de un perfil en modo solo lectura.

**Criterios de aceptación:**
- AC6.1: El detalle se abre seleccionando una fila y pulsando el botón *Detalle* (`btn-detail`), que solo está habilitado cuando hay una fila seleccionada, o mediante doble clic sobre la fila.
- AC6.2: El detalle muestra los datos generales y la lista de acciones asignadas.
- AC6.3: Se muestran también las fechas de creación y última modificación.

#### RF-PRO-7: Exportación a CSV

**Descripción:** el sistema debe permitir exportar el listado filtrado a un fichero CSV.

**Criterios de aceptación:**
- AC7.1: La exportación incluye todos los registros que cumplen los filtros activos, no solo la página visible.
- AC7.2: El fichero descargado sigue el patrón `profiles_YYYY-MM-DD.csv`.
- AC7.3: Si no hay filas que cumplan los filtros, se notifica que no hay datos que exportar.

#### RF-PRO-8: Segregación de funciones en la concesión de acciones e informes

**Descripción:** conceder o modificar las acciones y los informes asociados a un perfil debe estar segregado de la mera administración del perfil. Un usuario con `PROFILE_WRITE` pero sin `PROFILE_GRANT` no debe poder crear un perfil con acciones o informes ni alterar el conjunto de acciones o de informes de un perfil existente.

**Criterios de aceptación:**
- AC8.1: Un alta (`POST`) con una lista de acciones no vacía exige `PROFILE_GRANT` además de `PROFILE_WRITE`.
- AC8.2: Una edición (`PUT`) que cambia el conjunto de acciones del perfil exige `PROFILE_GRANT` además de `PROFILE_WRITE`.
- AC8.3: Una edición que solo modifica el nombre o la descripción (sin alterar el conjunto de acciones) no requiere `PROFILE_GRANT`.
- AC8.4: Cuando falta la autoridad de concesión, el backend responde 403 Forbidden y no persiste ningún cambio.
- AC8.5: Un alta (`POST`) con una lista de informes (`reportIds`) no vacía exige `PROFILE_GRANT` además de `PROFILE_WRITE`.
- AC8.6: Una edición (`PUT`) que cambia el conjunto de informes del perfil exige `PROFILE_GRANT` además de `PROFILE_WRITE`; si el conjunto no cambia no se exige por este motivo.
- AC8.7: Cuando falta la autoridad de concesión al cambiar los informes, el backend responde 403 Forbidden y conserva las asociaciones de informes previas.

#### RF-PRO-9: Asociación de informes a un perfil

**Descripción:** un usuario con permiso de escritura y de concesión debe poder asociar uno o varios informes a un perfil, tanto en el alta como en la edición. Un usuario autenticado ve y ejecuta los informes de su perfil; la asociación directa usuario–informe ya no existe.

**Criterios de aceptación:**
- AC9.1: El formulario del perfil muestra la sección *Informes asignados* (`profile-reports`), junto a la de acciones, con un selector multi-selección de informes.
- AC9.2: Al guardar, `reportIds` se envía junto con `actionIds` y los informes seleccionados se persisten con el perfil.
- AC9.3: Al abrir el perfil en edición o detalle se muestran exactamente los informes asociados.
- AC9.4: En edición la lista de informes se reemplaza completa, no se fusiona; una lista vacía deja el perfil sin informes.
- AC9.5: Los identificadores de informe duplicados se rechazan en backend con 400 Bad Request (`The report list contains duplicates`).
- AC9.6: Los identificadores de informe inexistentes se rechazan en backend con 404 Not Found.
- AC9.7: En modo detalle, o si el usuario carece de `PROFILE_GRANT`, el selector se muestra en solo lectura (sin botones de añadir ni quitar).
- AC9.8: Eliminar un perfil sin usuarios elimina también sus asociaciones de informes; un perfil con usuarios no se puede eliminar y conserva sus asociaciones.
- AC9.9: Los informes visibles de un usuario se resuelven en cada petición a partir de su perfil, sin requerir un nuevo inicio de sesión tras un cambio.

### 1.2. Requisitos no funcionales

- **RNF-PRO-1 (Autorización):** el acceso requiere sesión y la acción `PROFILE_READ`; las operaciones de escritura requieren `PROFILE_WRITE`.
- **RNF-PRO-2 (Visibilidad de acciones):** los botones de crear, editar y eliminar solo se muestran a usuarios con `PROFILE_WRITE`.
- **RNF-PRO-3 (Integridad de permisos):** un perfil no puede contener acciones duplicadas y cada acción debe existir en el catálogo.
- **RNF-PRO-4 (Idioma):** todos los textos de la pantalla son traducibles (ES / EN) mediante el grupo i18n `profiles.*`.
- **RNF-PRO-5 (Feedback):** toda operación (crear, editar, eliminar, exportar, paginar) informa al usuario mediante notificaciones de progreso, éxito o error.
- **RNF-PRO-6 (Concesión segregada):** conceder o modificar las acciones o los informes de un perfil requiere `PROFILE_GRANT`, verificado en la capa de servicio, evitando la elevación de privilegios por parte de un administrador con `PROFILE_WRITE`.

---

## 2. Parte funcional

### 2.1. Objetivo

Ofrecer a los administradores una pantalla para gestionar los perfiles de permisos del sistema:

- Consultar el listado paginado y filtrado de perfiles.
- Ver el detalle de un perfil con sus acciones asignadas.
- Crear, editar y eliminar perfiles.
- Asociar una lista de acciones a cada perfil.
- Asociar una lista de informes a cada perfil.
- Exportar el listado filtrado a CSV.

### 2.2. Vistas de la pantalla

La pantalla gestiona cuatro modos de vista (`viewMode`) dentro del mismo componente:

| Modo     | Descripción                                               |
|----------|-----------------------------------------------------------|
| `list`   | Listado paginado con barra de filtros y barra de acciones |
| `detail` | Vista de solo lectura del perfil (incluye auditoría)      |
| `create` | Formulario de alta de perfil                              |
| `edit`   | Formulario de edición de perfil                           |

### 2.3. Patrón visual reutilizable y wireframes

La estructura visual base de esta pantalla se define en [layout.md](../../../03-technical/frontend/layout.md). Ese documento es la referencia canónica para los templates `List Screen`, `Form Screen` y `Confirmation Modal`; la documentación funcional del perfil solo describe cómo se aplican a la entidad concreta.

| Tipo de pantalla     | Uso en perfiles                          | Estructura base                                             |
|----------------------|------------------------------------------|-------------------------------------------------------------|
| `List screen`        | Listado principal                        | Cabecera, filtros, tabla, acciones y paginación             |
| `Form screen`        | Alta, edición y consulta en modo lectura | Encabezado, campos, validación, auditoría y pie de acciones |
| `Confirmation modal` | Eliminación                              | Mensaje de confirmación con aceptar/cancelar                |

#### 2.3.1. Wireframe del `List screen`

```text
+------------------------------------------------------------------+
| Perfiles                                                         |
| [Crear] [Exportar]                                               |
+------------------------------------------------------------------+
| Filtro nombre | [Buscar] [Limpiar]                               |
+------------------------------------------------------------------+
| Nombre | Descripción | Acciones | Fecha creación                 |
|--------|-------------|----------|-------------------------------|
| ADMIN  | ...         | 12       | 2026-09-29                    |
| USER   | ...         | 8        | 2026-09-28                    |
+------------------------------------------------------------------+
| < 1 2 3 > | Registros por página: 10                           |
+------------------------------------------------------------------+
```

#### 2.3.2. Wireframe del `Form screen`

```text
+------------------------------------------------------------------+
| Crear perfil / Editar perfil                                     |
+------------------------------------------------------------------+
| Nombre * | [texto]                                               |
| Descripción | [textarea]                                         |
| Acciones asignadas | [multiselect]                               |
| Informes asignados | [multiselect]                               |
+------------------------------------------------------------------+
| [Guardar] [Cancelar]                                             |
+------------------------------------------------------------------+
```

#### 2.3.3. Wireframe del `Form screen` en modo lectura

```text
+------------------------------------------------------------------+
| Consultar perfil                                                 |
| [Volver] [Editar]                                                |
+------------------------------------------------------------------+
| Nombre | [ADMIN]                                                 |
| Descripción | [Perfil de administración]                         |
| Acciones asignadas | [12]                                        |
| Informes asignados | [3]                                         |
| Auditoría: Creado 2026-09-01 | Última modificación 2026-09-15    |
+------------------------------------------------------------------+
```

En perfiles, el `List screen` soporta filtrado por nombre, el `Form screen` integra la selección de acciones y el mismo `Form screen` en modo lectura muestra la auditoría y la relación con permisos. El patrón visual es equivalente al de usuarios y acciones, con campos y columnas específicos de cada entidad.

### 2.4. Listado

**Columnas de la tabla** (todas ordenables y reordenables):

| Columna           | Clave i18n                    | Notas                                  |
|-------------------|-------------------------------|----------------------------------------|
| Nombre            | `profiles.fields.name`        | Se muestra en negrita                  |
| Descripción       | `profiles.fields.description` | Muestra `-` si está vacía              |
| Acciones          | `profiles.fields.actions`     | Cuenta el número de acciones asignadas |
| Fecha de creación | `profiles.fields.createdAt`   | Formateado con `localDate`             |

**Filtros disponibles:**

| Filtro | Tipo                         | `data-testid` |
|--------|------------------------------|---------------|
| Nombre | Texto (coincidencia parcial) | `filter-name` |

**Barra de acciones:**

| Acción       | Condición de disponibilidad                      | `data-testid` |
|--------------|--------------------------------------------------|---------------|
| Detalle      | Requiere una fila seleccionada                   | `btn-detail`  |
| Crear        | Requiere `PROFILE_WRITE`                         | `btn-create`  |
| Editar       | Requiere `PROFILE_WRITE` y una fila seleccionada | `btn-edit`    |
| Eliminar     | Requiere `PROFILE_WRITE` y una fila seleccionada | `btn-delete`  |
| Exportar CSV | Siempre disponible                               | `btn-export`  |

- La selección de una fila alterna (seleccionar / deseleccionar).
- El detalle se abre pulsando el botón *Detalle* con una fila seleccionada o mediante doble clic sobre la fila.
- La exportación a CSV incluye **todos los registros que cumplen los filtros activos**, no solo la página actual.

### 2.4. Identificadores para pruebas (`data-testid`)

| Elemento              | `data-testid`          |
|-----------------------|------------------------|
| Formulario de filtros | `profiles-filter-form` |
| Filtro de nombre      | `filter-name`          |
| Tabla de perfiles     | `profiles-table`       |
| Botón Detalle         | `btn-detail`           |
| Botón Crear           | `btn-create`           |
| Botón Editar          | `btn-edit`             |
| Botón Eliminar        | `btn-delete`           |
| Botón Exportar CSV    | `btn-export`           |
| Selector de informes del formulario | `profile-reports` (con `-btn-add`, `-modal`, `-modal-row-${id}`, `-modal-accept`, `-item-${id}`) |

### 2.5. Formulario de perfil

**Campos:**

| Campo              | Obligatorio | Notas                                                                |
|--------------------|-------------|----------------------------------------------------------------------|
| Nombre             | Sí          | Requerido en alta y edición                                          |
| Descripción        | No          | Texto libre opcional                                                 |
| Acciones asignadas | No          | Multi-selección de acciones a través de `TpActionSelectedComponent` |
| Informes asignados | No          | Multi-selección de informes a través de `TpReportSelectedListComponent` (`data-testid` `profile-reports`); solo lectura sin `PROFILE_GRANT` |

**Información de auditoría** (solo en modo detalle, solo lectura): fecha de creación y última modificación.

### 2.6. Validaciones funcionales

| Campo       | Regla                                     |
|-------------|-------------------------------------------|
| Nombre      | Obligatorio y único                       |
| Unicidad    | Doble validación: el frontend avisa en el formulario si el nombre ya existe (error `profiles.errors.nameExists` y guardado deshabilitado) y el backend rechaza duplicados con `409 Conflict`, tanto en alta como en edición |
| Descripción | Opcional                                  |
| Acciones    | Deben ser únicas y existir en el catálogo |
| Informes    | Deben ser únicos y existir en el catálogo de informes |

### 2.7. Diagramas

#### 2.7.1. Flujo de operaciones CRUD

```mermaid
flowchart TD
  A["Listado de perfiles"] --> B{"Accion"}
  B -->|Crear| C["Formulario en modo create"]
  B -->|Editar| D["Formulario en modo edit"]
  B -->|Eliminar| E["Modal de confirmación"]
  B -->|Detalle o doble clic| F["Detalle en modo view"]
  C --> G["Guardar"]
  D --> G
  G --> H{"Operación correcta"}
  H -->|Sí| I["Notificación de éxito y refresco del listado"]
  H -->|No| J["Notificación de error"]
  E --> K{"Confirmar"}
  K -->|Sí| L["Elimina y refresca el listado"]
  K -->|No| A
```

### 2.8. Mensajes y notificaciones

- Las operaciones de crear, editar, eliminar, exportar y paginar muestran notificaciones de progreso, éxito o error mediante el `NotificationService` (claves `notification.*`).
- La eliminación solicita confirmación mediante un modal con el mensaje `profiles.delete.confirmMessage`, que incluye el nombre del perfil y advierte de que la acción no se puede deshacer.

---

## 3. Parte técnica

### 3.1. Componentes afectados

| Capa     | Elemento                     | Responsabilidad                                                                 |
|----------|------------------------------|---------------------------------------------------------------------------------|
| Frontend | `ProfileListComponent`       | Listado, filtros, paginación, orden, exportación y orquestación de vistas.      |
| Frontend | `ProfileFormComponent`       | Alta, edición y detalle de un perfil.                                           |
| Frontend | `ProfileService`             | Llamadas CRUD y carga de referencias de acciones asociadas.                     |
| Frontend | `TpDataTableComponent`       | Tabla reutilizable para ordenación, paginación y selección.                     |
| Frontend | `TpActionSelectedComponent` | Selección multi-acción del perfil en el formulario.                             |
| Frontend | `TpReportSelectedListComponent` | Selección multi-informe del perfil en el formulario (catálogo vía `ReportService`). |
| Frontend | `AuthService`                | Comprobación de permisos del usuario antes de acceder al módulo.                |
| Backend  | `ProfileControllerImpl`      | Exposición de endpoints CRUD y de referencias de perfiles.                      |
| Backend  | `ProfileService`             | Lógica de negocio, validaciones y persistencia del perfil.                      |
| Domain   | `Profile`                    | Entidad principal del rol de usuario y asociación con acciones.                 |
| Domain   | `Action`                     | Entidad de permisos que se vincula al perfil mediante relación muchos a muchos. |
| Domain   | `Profile2Report`             | Relación N:M entre perfiles e informes (tabla `profile2report`).                |
| Core     | `Profile2ReportRepository`   | Acceso a las asociaciones perfil–informe (`findByIdProfileId`, `deleteByIdProfileId`). |
| Security | `SecurityConfig`             | Reglas de autorización y protección de rutas del módulo de perfiles.            |

### 3.2. Modelos de datos

#### Frontend (TypeScript)

```typescript
interface Profile {
  id: number | null;
  name: string;
  description: string | null;
  actions?: Action[];
  actionIds?: number[];
  reportIds?: number[];
  createdAt?: string | null;
  lastModifiedAt?: string | null;
}

interface ProfileCriteria {
  name?: string;
}
```

#### Backend DTOs (Java)

```java
public record ProfileDTO(
    Long id,
    String name,
    String description,
    List<Long> actionIds,
    List<Long> reportIds,
    OffsetDateTime createdAt,
    OffsetDateTime lastModifiedAt
) {}

public record ProfileCriteria(
    String name
) {}
```

#### Entidades JPA

```java
@Entity
@Table(name = "profile")
public class Profile extends BaseEntity {
    @Column(nullable = false, unique = true)
    private String name;

    private String description;

    @ManyToMany
    @JoinTable(
        name = "profile_action",
        joinColumns = @JoinColumn(name = "profile_fk"),
        inverseJoinColumns = @JoinColumn(name = "action_fk")
    )
    private List<Action> actions = new ArrayList<>();

    @OneToMany(mappedBy = "profile")
    private List<Profile2Report> profileReports = new ArrayList<>();
}
```

### 3.3. Endpoints

Ruta base: `/api/v1/administration/security/profiles`.

| Método y ruta     | Descripción                                             | Respuesta                        |
|-------------------|---------------------------------------------------------|----------------------------------|
| `GET /references` | Lista ligera de perfiles para selectores (`id`, `name`) | 200 OK con lista de referencias  |
| `GET /`           | Listado paginado con filtros (`name`) y `Pageable`      | 200 OK con página de perfiles    |
| `GET /count`      | Número de perfiles que cumplen los filtros              | 200 OK con el total              |
| `GET /{id}`       | Perfil por identificador                                | 200 OK con el perfil             |
| `POST /`          | Alta de perfil (`id` nulo)                              | 201 Created con el perfil creado |
| `PUT /{id}`       | Actualización de perfil                                 | 200 OK con el perfil actualizado |
| `DELETE /{id}`    | Eliminación de perfil                                   | 204 No Content                   |

Datos de referencia consumidos por el formulario:

- Acciones: `GET /api/v1/administration/security/actions` (o la referencia equivalente de acciones del sistema)
- Informes: `GET /api/v1/reports/all` y `GET /api/v1/reports/search` (permitidos con `REPORT_READ`, `PROFILE_READ` o `PROFILE_WRITE`)

### 3.4. Validaciones

- El nombre del perfil es obligatorio y debe cumplir la regla de unicidad en el catálogo de perfiles.
- Unicidad del `name` en frontend: `ProfileFormComponent` consulta al backend (`ProfileService.findByCriteria`) cada vez que cambia el nombre y compara por coincidencia exacta, porque el filtro `name` del listado es parcial. En edición ignora el propio perfil por `id`. Si ya existe, muestra el mensaje `profiles.errors.nameExists` bajo el campo y en el resumen de errores, y deshabilita el guardado.
- Unicidad del `name` en backend: `ProfileService` rechaza el nombre duplicado con `DuplicateEntityException` en creación y en edición (cuando el nombre cambia), que `GlobalExceptionHandler` traduce a `409 Conflict`. Esta validación es la que garantiza la integridad; la del frontend solo anticipa el error.
- La descripción es opcional, pero si se informa debe cumplir la longitud y el formato requerido por el backend.
- La relación con acciones debe referenciar IDs válidos que existan en el catálogo de permisos.
- `reportIds` no admite duplicados (`ValidationException`, 400) ni informes inexistentes (`EntityNotFoundException`, 404); nulo o vacío deja el perfil sin informes.
- La operación de borrado se rechaza si el perfil está asociado a usuarios activos o si el backend detecta un uso en curso (`EntityInUseException`).

### 3.5. Exportación

- El botón de exportación funciona igual que en el resto de pantallas del módulo: está siempre disponible y exporta la totalidad de registros que cumplen los filtros activos.
- Para construir el CSV se reutiliza la misma consulta del listado contra los mismos métodos backend (`GET /` y `GET /count`) con los filtros activos.
- La exportación incluye **todos los registros que cumplen los filtros activos**, no solo la página visible en pantalla.
- Si no existen filas coincidentes, la UI informa del caso y evita generar un archivo vacío.

### 3.6. Paginación, orden y filtros

- La paginación y el orden se envían como parámetros `page`, `size` y `sort` (formato `campo,dirección`).
- El filtro de nombre se envía solo si existe valor no vacío.
- La ordenación de la columna `actions` se resuelve en cliente, porque es un contador derivado de la relación y no existe como propiedad JPA ordenable del backend.
- Estado del listado en la URL (AC2.4): `?name=&page=&size=&sort=`, gestionado con `ListUrlState` (patrón en [list-filters.md §7](../../../03-technical/frontend/list-filters.md#7-estado-del-listado-en-la-url)). El orden por la columna `actions` se resuelve en cliente y no se guarda en la URL.

### 3.7. Seguridad y permisos

- El acceso a la administración de perfiles se protege en `SecurityConfig` con `GET /api/v1/administration/security/profiles/**` usando `hasAnyAuthority("PROFILE_READ", "PROFILE_WRITE")`, y `POST/PUT/DELETE` con `hasAuthority("PROFILE_WRITE")`.
- Además de `PROFILE_WRITE`, la concesión de acciones exige `PROFILE_GRANT` (segregación de funciones, SEC-07). La comprobación se realiza en `ProfileService` mediante `GrantAuthorityChecker` y solo se exige cuando se conceden acciones: en el alta si la lista de acciones no está vacía y en la edición si el conjunto solicitado difiere del actual. Si falta la autoridad se lanza `AccessDeniedException`, que el manejador global traduce a 403 Forbidden.
- El endpoint `GET /references` se habilita con cualquiera de `USER_READ`, `USER_WRITE`, `PROFILE_READ` o `PROFILE_WRITE`, porque se usa como catálogo de selección para formularios y filtros.
- Las acciones de crear, editar y eliminar solo se muestran si el usuario posee la acción `PROFILE_WRITE` (`canWrite`).
- Cuando se intenta borrar un perfil con usuarios asociados, el backend lanza una excepción de tipo `EntityInUseException` y la operación se rechaza.
- La duplicación de acciones dentro de un perfil se valida en backend para evitar inconsistencias de permisos.
- La concesión de informes sigue la misma regla que la de acciones: `ProfileService` exige `PROFILE_GRANT` en el alta si `reportIds` no está vacío y en la edición si el conjunto solicitado difiere del actual. Los cambios de informes se auditan (`@Auditable`, sección `SECURITY`) con los identificadores añadidos y retirados.

### 3.8. Reglas de comportamiento relevantes

- En creación y edición, el formulario admite nombre, descripción y selección de acciones.
- En detalle, el formulario pasa a modo de solo lectura y muestra la auditoría.
- Al guardar, el payload se envía como `{ id, name, description, actionIds, reportIds }`.
- En edición, las listas de acciones y de informes se reemplazan completas, no se fusionan.
- Tras crear o actualizar con éxito, la aplicación vuelve al listado y lo recarga.
- La eliminación es irreversible y siempre requiere confirmación explícita del usuario.

---

## 4. Pruebas

### 4.1. Cobertura unitaria (backend)

La suite actual incluye pruebas del servicio y del controlador que cubren el CRUD, validaciones de negocio y la relación con las acciones asignadas:

| Ubicación                                                                                                | Alcance                                                                                                                        |
|----------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| `template/core/src/test/java/org/myorganization/template/core/service/ProfileServiceTest.java`           | Alta, consulta, búsqueda por criterios, actualización, borrado, validación de acciones duplicadas, gestión de perfiles en uso y segregación de funciones (`PROFILE_GRANT`) y gestión de `reportIds` (alta, edición, consulta, borrado, duplicados, inexistentes) |
| `template/core/src/test/java/org/myorganization/template/core/security/GrantAuthorityCheckerTest.java`   | Comportamiento del verificador de autoridad de concesión (`GrantAuthorityChecker`)                                                                             |
| `template/webapp/src/test/java/org/myorganization/template/webapp/controller/ProfileControllerTest.java` | Respuestas HTTP de los endpoints, filtros y propagación de excepciones del servicio                                                                            |
| `template/webapp/src/test/java/org/myorganization/template/webapp/integration/GrantSecurityIntegrationTest.java` | Integración: 403 al conceder acciones sin `PROFILE_GRANT` y 201 con la autoridad (SEC-07)                                                               |

Estas pruebas cubren la lógica principal del módulo y complementan la validación E2E del frontend.

### 4.2. Cobertura unitaria (frontend)

| Ubicación                        | Alcance                                           |
|----------------------------------|---------------------------------------------------|
| `profile-list.component.spec.ts` | Estado de listado, filtros, paginación y acciones |
| `profile-form.component.spec.ts` | Modos del formulario y emisión de eventos         |
| `profile.service.spec.ts`        | Construcción de peticiones CRUD y parámetros      |

### 4.3. Cobertura E2E (Playwright)

Ubicación: `dashboard/e2e/tests/administration/profiles.spec.ts` (Page Object en `dashboard/e2e/pages/profiles.page.ts`).

| Caso              | Descripción                                           | Resultado esperado                                                                   |
|-------------------|-------------------------------------------------------|--------------------------------------------------------------------------------------|
| Listar perfiles   | Acceder a la pantalla tras iniciar sesión             | La tabla es visible, hay al menos una fila y se muestran filtros y el botón de crear |
| Buscar por nombre | Filtrar por un nombre existente y por uno inexistente | El listado muestra la fila coincidente; con un término sin coincidencias queda vacío |
| Crear perfil      | Alta desde el formulario con datos válidos            | El backend responde 201, se vuelve al listado y el nuevo perfil aparece al buscarlo  |
| Editar perfil     | Seleccionar un perfil y modificar sus datos           | El backend responde 200 y el cambio se refleja en el listado                         |
| Eliminar perfil   | Seleccionar un perfil y confirmar el borrado          | El backend responde 204 y el perfil deja de aparecer al buscarlo                     |
| Exportar CSV      | Pulsar el botón de exportar                           | El navegador descarga el fichero `profiles_YYYY-MM-DD.csv`                           |
| Informes del perfil | Asignar, reemplazar y mostrar informes en el formulario de perfil; validaciones y solo lectura (`TC-PRO-12` a `TC-PRO-16`) | El backend responde 201/200 con `reportIds`; duplicados 400; inexistentes 404; sin `PROFILE_GRANT` 403 |
| Segregación (`PROFILE_GRANT`) | Con un token con `PROFILE_WRITE` pero sin `PROFILE_GRANT`, conceder o modificar las acciones de un perfil | El alta con acciones y el cambio de acciones responden 403; editar sin tocar las acciones responde 200; con `PROFILE_GRANT` el alta responde 201 |

- Cada test inicia sesión con un usuario administrador (acciones `PROFILE_READ` y `PROFILE_WRITE`) y navega directamente a `/administration/security/profiles`.
- La suite de segregación de funciones (`TC-PRO-10`, `TC-PRO-15`) trabaja por API con tokens de distintos perfiles (con y sin la autoridad `PROFILE_GRANT`) en lugar de la UI de administración.
- Los casos de creación y edición insertan un registro en el backend por ejecución; el caso de eliminación borra el perfil que él mismo crea.
- La exportación a CSV depende de que existan filas que cumplan los filtros activos; en caso contrario se notifica que no hay datos que exportar.

### 4.4. Datos de prueba

Definidos en `dashboard/e2e/fixtures/test-data.ts`: `testProfiles.valid` y helpers para crear perfiles con nombre único por ejecución.

### 4.5. Dependencias de ejecución

- Los casos E2E de listar, buscar, crear, editar, eliminar y exportar requieren el backend de integración levantado (por defecto en `http://localhost:8080`).
- Los casos de creación y edición insertan un registro en el backend por ejecución; el caso de eliminación borra el perfil que él mismo crea.
- La exportación a CSV depende de que existan filas que cumplan los filtros activos; en caso contrario se notifica que no hay datos que exportar.

### 4.6. Casos de prueba detallados (TCY-PRO)

Catálogo de test cases derivado de los requisitos funcionales de perfiles (`RF-PRO-*`, `RNF-PRO-*`). Para el marco global de pruebas, variables (`{{BASE_URL_UI}}`, `{{BASE_URL_API}}`, `{{ADMIN_USER}}`, `{{UNIQUE}}`) y modelo de ejecución, consultar el [Plan Maestro de Pruebas](../../../specification/test-case.md).

Precondición del ciclo: usuario con `PROFILE_READ` y `PROFILE_WRITE`. Datos de alta tomados de `buildNewProfile()`: nombre `e2e_profile_{{UNIQUE}}`, descripción `Perfil de prueba {{UNIQUE}}`. Cada caso que crea un perfil lo elimina en el teardown.

#### TC-PRO-01 · Listado paginado y ordenable

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional · **Traza:** RF-PRO-1 (AC1.1–AC1.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                                       | Resultado esperado                                                                   |
|---|--------------------------------------------------------------|--------------------------------------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/administration/security/profiles` | `profiles-table` visible con nombre, descripción, nº de acciones y fecha de creación |
| 2 | Ordenar por una columna y paginar                            | La ordenación y la paginación funcionan                                              |

#### TC-PRO-02 · Búsqueda por nombre

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-PRO-2 (AC2.1–AC2.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; existe el perfil semilla `ADMIN`.
- **Teardown:** logout.

| # | Acción                                     | Resultado esperado                                        |
|---|--------------------------------------------|-----------------------------------------------------------|
| 1 | Escribir `ADMIN` en `filter-name` y buscar | Muestra la fila del perfil `ADMIN` y vuelve a la página 1 |
| 2 | Escribir `zzz_inexistente` y buscar        | Listado vacío                                             |
| 3 | Limpiar                                    | Recarga el listado completo                               |

#### TC-PRO-03 · Alta de perfil con acciones

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-PRO-3 (AC3.1–AC3.4), RNF-PRO-3 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; catálogo de acciones disponible.
- **Teardown:** eliminar el perfil `e2e_profile_{{UNIQUE}}`.

| # | Acción                                                                                                        | Resultado esperado                                                      |
|---|---------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------|
| 1 | Pulsar `btn-create`, informar nombre `e2e_profile_{{UNIQUE}}`, descripción y seleccionar 2 acciones distintas | Formulario válido                                                       |
| 2 | Guardar                                                                                                       | El backend responde 201; el perfil aparece al buscarlo                  |
| 3 | Comprobar la integridad                                                                                       | El perfil no admite acciones duplicadas (el backend rechaza duplicados) |

#### TC-PRO-04 · Edición de perfil (reemplazo de acciones)

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-PRO-4 (AC4.1–AC4.3) · **Independiente:** Sí (crea su propio perfil) · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; crear previamente `e2e_profile_{{UNIQUE}}`.
- **Teardown:** eliminar `e2e_profile_{{UNIQUE}}`.

| # | Acción                                                                              | Resultado esperado                                                                                      |
|---|-------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------|
| 1 | Seleccionar `e2e_profile_{{UNIQUE}}` y pulsar `btn-edit`                            | Formulario en modo edición                                                                              |
| 2 | Cambiar la descripción y reemplazar la lista de acciones por otra distinta, guardar | 200 OK; la lista de acciones se reemplaza completa (no se fusiona) y el cambio se refleja en el listado |

#### TC-PRO-05 · Eliminación con confirmación

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-PRO-5 (AC5.1–AC5.3) · **Independiente:** Sí (crea su propio perfil) · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; crear `e2e_profile_{{UNIQUE}}` sin usuarios asociados.
- **Teardown:** si queda tras un fallo, eliminarlo por API.

| # | Acción                                                                | Resultado esperado                    |
|---|-----------------------------------------------------------------------|---------------------------------------|
| 1 | Seleccionar `e2e_profile_{{UNIQUE}}` y pulsar `btn-delete` → cancelar | No se elimina                         |
| 2 | Repetir y confirmar                                                   | 204; el perfil desaparece al buscarlo |

#### TC-PRO-06 · Eliminación de perfil en uso

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Negativo · **Traza:** RF-PRO-5 (AC5.4) · **Independiente:** Sí · **Dependencias:** ninguna (usa un perfil semilla asignado a usuarios, p. ej. `ADMIN`)
- **Setup:** login con `{{ADMIN_USER}}`; identificar un perfil asignado a al menos un usuario (`ADMIN`).
- **Teardown:** logout (no se elimina nada).

| # | Acción                                                            | Resultado esperado                                                                        |
|---|-------------------------------------------------------------------|-------------------------------------------------------------------------------------------|
| 1 | Seleccionar el perfil `ADMIN` (en uso) y confirmar su eliminación | El backend devuelve `EntityInUseException`; la operación se rechaza y el perfil permanece |

#### TC-PRO-07 · Detalle de perfil

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-PRO-6 (AC6.1–AC6.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                             | Resultado esperado                                                                                |
|---|------------------------------------|---------------------------------------------------------------------------------------------------|
| 1 | Doble clic sobre el perfil `ADMIN` | Detalle en solo lectura con datos generales, acciones asignadas y fechas de creación/modificación |

#### TC-PRO-08 · Exportación CSV

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional, E2E · **Traza:** RF-PRO-7 (AC7.1–AC7.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** eliminar el fichero descargado; logout.

| # | Acción                                   | Resultado esperado                                                  |
|---|------------------------------------------|---------------------------------------------------------------------|
| 1 | Sin filtros, pulsar `btn-export`         | Descarga `profiles_{{TODAY}}.csv` con todos los registros filtrados |
| 2 | Filtrar por `zzz_inexistente` y exportar | Notifica que no hay datos; sin descarga                             |

#### TC-PRO-09 · Autorización y endpoint de referencias

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Seguridad, API · **Traza:** RNF-PRO-1, RNF-PRO-2 · **Independiente:** Sí · **Dependencias:** requiere tokens con distintos permisos
- **Setup:** vía API. Preparar: (a) token sin `PROFILE_READ`; (b) token con `PROFILE_READ` sin `PROFILE_WRITE`; (c) token con `USER_READ`.
- **Teardown:** eliminar usuarios/perfiles de prueba.

| # | Acción                                                                                        | Resultado esperado                                                                   |
|---|-----------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| 1 | Con token sin `PROFILE_READ`, `GET /api/v1/administration/security/profiles`                  | 403 Forbidden                                                                        |
| 2 | Con token `PROFILE_READ` sin `PROFILE_WRITE`, abrir el listado en UI y luego `POST /profiles` | Botones crear/editar/eliminar ocultos; el POST responde 403                          |
| 3 | Con token `USER_READ`, `GET /api/v1/administration/security/profiles/references`              | 200 OK (el endpoint de referencias se permite al consumidor del listado de usuarios) |

#### TC-PRO-10 · Segregación de funciones en la concesión de acciones (`PROFILE_GRANT`)

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Seguridad, API · **Traza:** RF-PRO-8 (AC8.1–AC8.4), RNF-PRO-6 · **Independiente:** Sí · **Dependencias:** requiere tokens con distintos permisos
- **Setup:** vía API. Preparar: (a) token con `PROFILE_WRITE` sin `PROFILE_GRANT`; (b) token con `PROFILE_WRITE` y `PROFILE_GRANT`. Obtener el id de cualquier acción del catálogo y el id de un perfil existente (`ADMIN`).
- **Teardown:** eliminar el perfil creado en el paso 4 (`DELETE /api/v1/administration/security/profiles/{id}`).

| # | Acción                                                                                                                   | Resultado esperado                                                          |
|---|--------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------|
| 1 | Con token (a), `POST /api/v1/administration/security/profiles` con nombre nuevo y `actionIds` con una acción              | 403 Forbidden; no se crea el perfil                                         |
| 2 | Con token (a), `PUT /api/v1/administration/security/profiles/{ADMIN}` cambiando `actionIds`                              | 403 Forbidden; las acciones del perfil no cambian                           |
| 3 | Con token (a), `PUT /api/v1/administration/security/profiles/{ADMIN}` cambiando solo la descripción (mismos `actionIds`)  | 200 OK (editar sin tocar permisos no requiere `PROFILE_GRANT`)              |
| 4 | Con token (b), `POST /api/v1/administration/security/profiles` con nombre nuevo y `actionIds` con una acción              | 201 Created; el perfil se crea con la acción indicada                       |

#### TC-PRO-11 · Alta y edición con nombre duplicado

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Negativo, E2E, API · **Traza:** RF-PRO-3 (AC3.5), RF-PRO-4 (AC4.4) · **Independiente:** Sí (crea y luego duplica) · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; crear `e2e_profile_{{UNIQUE}}` como primer perfil.
- **Teardown:** eliminar `e2e_profile_{{UNIQUE}}`.

| # | Acción                                                                                         | Resultado esperado                                                                                                  |
|---|------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------|
| 1 | En la UI, pulsar `btn-create` e informar el nombre `e2e_profile_{{UNIQUE}}` ya existente       | El campo `input-name` se marca inválido, `error-name` muestra que el nombre ya existe y `btn-save` queda deshabilitado |
| 2 | Por API, `POST /api/v1/administration/security/profiles` con el mismo nombre                   | 409 Conflict; no se crea el perfil                                                                                  |
| 3 | En la UI, editar `e2e_profile_{{UNIQUE}}` sin cambiar el nombre                                | No se muestra error de unicidad y `btn-save` permanece habilitado                                                   |
| 4 | Por API, `PUT` sobre otro perfil existente con el nombre `e2e_profile_{{UNIQUE}}`              | 409 Conflict; el nombre del otro perfil no cambia                                                                   |

#### TC-PRO-12 · Alta de perfil con informes asignados

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-PRO-9 (AC9.1–AC9.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}` (con `PROFILE_WRITE` y `PROFILE_GRANT`); existen al menos dos informes en el catálogo (`GET /api/v1/reports/all`).
- **Teardown:** eliminar el perfil `e2e_profile_{{UNIQUE}}`.

| # | Acción                                                                                                                        | Resultado esperado                                                         |
|---|-------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------|
| 1 | Pulsar `btn-create`, informar el nombre `e2e_profile_{{UNIQUE}}` y, en *Informes asignados* (`profile-reports`), marcar los dos primeros informes y aceptar | La sección está junto a la de acciones y los dos informes quedan añadidos |
| 2 | Guardar                                                                                                                       | El backend responde 201; se vuelve al listado                              |
| 3 | Buscar `e2e_profile_{{UNIQUE}}`, seleccionarlo y pulsar `btn-edit`                                                            | El formulario muestra exactamente los dos informes asignados               |

#### TC-PRO-13 · Edición de perfil: reemplazo de informes

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-PRO-9 (AC9.2–AC9.4) · **Independiente:** Sí (crea su propio perfil) · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; crear `e2e_profile_{{UNIQUE}}` con un informe asignado.
- **Teardown:** eliminar `e2e_profile_{{UNIQUE}}`.

| # | Acción                                                                                  | Resultado esperado                                                          |
|---|-----------------------------------------------------------------------------------------|-----------------------------------------------------------------------------|
| 1 | Seleccionar el perfil y pulsar `btn-edit`                                               | El formulario muestra el informe asignado                                   |
| 2 | Añadir un segundo informe y guardar                                                     | 200 OK; al reabrir en edición se muestran exactamente los dos informes      |
| 3 | Reabrir, quitar todos los informes y guardar                                            | 200 OK; el perfil queda sin informes y el selector aparece vacío            |

#### TC-PRO-14 · Validación de `reportIds` en backend

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Negativo, API · **Traza:** RF-PRO-9 (AC9.5–AC9.6) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** vía API con `{{ADMIN_USER}}` (con `PROFILE_GRANT`); obtener el id de un informe existente.
- **Teardown:** ninguno (ninguna petición del caso debe crear el perfil).

| # | Acción                                                                                                           | Resultado esperado                                              |
|---|------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------|
| 1 | `POST /api/v1/administration/security/profiles` con nombre nuevo y `reportIds` con el mismo id repetido           | 400 Bad Request (`The report list contains duplicates`)         |
| 2 | `POST /api/v1/administration/security/profiles` con nombre nuevo y `reportIds` con un id inexistente              | 404 Not Found; no se crea el perfil                             |

#### TC-PRO-15 · Segregación de funciones en la concesión de informes (`PROFILE_GRANT`)

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Seguridad, API · **Traza:** RF-PRO-8 (AC8.5–AC8.7), RNF-PRO-6 · **Independiente:** Sí · **Dependencias:** requiere tokens con distintos permisos
- **Setup:** vía API. Preparar: (a) token con `PROFILE_WRITE` sin `PROFILE_GRANT`; (b) token con `PROFILE_WRITE` y `PROFILE_GRANT`. Obtener el id de un informe y crear con (b) un perfil `e2e_profile_{{UNIQUE}}` sin informes.
- **Teardown:** eliminar los perfiles creados.

| # | Acción                                                                                                          | Resultado esperado                                                       |
|---|-----------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------|
| 1 | Con token (a), `POST /api/v1/administration/security/profiles` con nombre nuevo y `reportIds` con un informe     | 403 Forbidden; no se crea el perfil                                      |
| 2 | Con token (a), `PUT` sobre `e2e_profile_{{UNIQUE}}` cambiando `reportIds`                                       | 403 Forbidden; las asociaciones de informes no cambian                   |
| 3 | Con token (a), `PUT` sobre el mismo perfil cambiando solo la descripción (mismos `reportIds`)                    | 200 OK                                                                   |
| 4 | Con token (b), `PUT` sobre el mismo perfil con `reportIds` de un informe                                        | 200 OK; el perfil devuelve ese informe en `reportIds`                    |

#### TC-PRO-16 · Selector de informes en solo lectura

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional, E2E · **Traza:** RF-PRO-9 (AC9.7) · **Independiente:** Sí · **Dependencias:** perfil con al menos un informe asignado (p. ej. `ADMIN` con los informes semilla)
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                           | Resultado esperado                                                                                         |
|---|--------------------------------------------------|------------------------------------------------------------------------------------------------------------|
| 1 | Doble clic sobre el perfil `ADMIN`               | Detalle en solo lectura; `profile-reports` lista los informes asignados sin botones de añadir ni quitar |

---

## Referencias

- [Plan Maestro de Pruebas](../../../specification/test-case.md)
- [Requisitos](../../../specification/requirements.md)
- [Glosario](../../../specification/glossary.md)
- [Modelo de datos](../../../specification/data-model.md)
- [Módulo Seguridad](./security.md)
- [Autenticación y Gestión de Sesión](../../login/authentication.md)
- [Seguridad (backend)](../../../03-technical/backend/security.md)
- [API (backend)](../../../03-technical/backend/api.md)
- [Diseño (frontend)](../../../03-technical/frontend/design-system.md)
