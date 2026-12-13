# Acciones (Gestión de permisos)

Documentación funcional y técnica de la pantalla de gestión de permisos, dentro del módulo de Administración > Seguridad. Permite consultar, filtrar, visualizar y editar el catálogo de acciones del sistema que se usa para autorizar accesos a funcionalidades y perfiles.

- **Ruta frontend:** `/administration/security/actions`
- **Componentes:** `ActionListComponent` (listado) y `ActionFormComponent` (detalle / edición)
- **Endpoint backend base:** `/api/v1/administration/security/actions` (`ActionController`)
- **Acceso:** requiere sesión y la acción `ACTION_READ`; la edición requiere la acción `ACTION_WRITE`
- **Restricción de negocio:** no está permitido crear ni eliminar acciones; el catálogo es semilla de base de datos y solo se actualiza su nombre, descripción y tipo

---

## 1. Requisitos

Identificadores locales de este documento: `RF-ACC-*` (requisitos funcionales) y `RNF-ACC-*` (requisitos no funcionales).

### 1.1. Requisitos funcionales

#### RF-ACC-1: Consulta paginada de acciones

**Descripción:** el sistema debe permitir consultar el catálogo de acciones en un listado paginado y ordenable.

**Criterios de aceptación:**
- AC1.1: El listado muestra las columnas código, nombre, tipo y descripción.
- AC1.2: Todas las columnas son ordenables (ascendente/descendente).
- AC1.3: La paginación permite navegar entre páginas y cambiar el tamaño de página.

#### RF-ACC-2: Búsqueda y filtrado

**Descripción:** el sistema debe permitir filtrar el listado por código y tipo.

**Criterios de aceptación:**
- AC2.1: El filtro de código aplica coincidencia parcial.
- AC2.2: El filtro de tipo permite seleccionar uno de los tipos del catálogo (`READ`, `WRITE`, `EXECUTE`) o todos.
- AC2.3: Al aplicar un filtro, el listado vuelve a la primera página.
- AC2.4: La acción de limpiar restablece todos los filtros y recarga el listado completo.
- AC2.5: La URL del listado refleja los filtros, la página, el tamaño de página y el orden activos: recargar o compartir la URL muestra el mismo listado. Los cambios no añaden entradas al historial del navegador y, al volver del detalle, se conservan.

#### RF-ACC-3: Detalle de acción

**Descripción:** el sistema debe permitir consultar el detalle de una acción en modo solo lectura.

**Criterios de aceptación:**
- AC3.1: El detalle se abre seleccionando una fila y pulsando el botón *Detalle* (`btn-detail`), que solo está habilitado cuando hay una fila seleccionada, o mediante doble clic sobre la fila.
- AC3.2: El detalle muestra el código, nombre, tipo, descripción y fechas de creación y última modificación.
- AC3.3: La vista detalle incluye el botón de edición cuando el usuario tiene permiso de lectura.

#### RF-ACC-4: Edición de acción

**Descripción:** un usuario con permiso de lectura debe poder modificar los metadatos de una acción existente.

**Criterios de aceptación:**
- AC4.1: El código es de solo lectura y no puede modificarse.
- AC4.2: El nombre puede editarse y es obligatorio.
- AC4.3: El tipo puede cambiarse entre `READ`, `WRITE` y `EXECUTE`.
- AC4.4: La descripción es opcional y se guarda como texto libre.
- AC4.5: Una edición válida devuelve 200 y el cambio se refleja en el listado.

#### RF-ACC-5: Exportación a CSV

**Descripción:** el sistema debe permitir exportar el listado filtrado a un fichero CSV.

**Criterios de aceptación:**
- AC5.1: La exportación incluye todos los registros que cumplen los filtros activos, no solo la página visible.
- AC5.2: El nombre del fichero exportado se genera automáticamente con el formato `actions_YYYY-MM-DD`.
- AC5.3: Si no hay filas que cumplan los filtros, se notifica que no hay datos que exportar.

#### RF-ACC-6: Cátalogo de acciones administrado por semilla

**Descripción:** el sistema debe tratar las acciones como un catálogo definido por datos semilla y no como entidades CRUD normales.

**Criterios de aceptación:**
- AC6.1: La API no ofrece alta de acciones.
- AC6.2: La API no ofrece borrado de acciones.
- AC6.3: Cualquier intento de creación o eliminación se rechaza con `MethodNotAllowedException`.
- AC6.4: El catálogo inicial se carga mediante Liquibase y se usa para perfiles y permisos del sistema.

### 1.2. Requisitos no funcionales

- **RNF-ACC-1 (Autorización):** el acceso requiere sesión y la acción `ACTION_READ`; la edición también usa ese mismo permiso, sin necesidad de `ACTION_WRITE`.
- **RNF-ACC-2 (Visibilidad de acciones):** la pantalla muestra edición y exportación, pero no incluye opciones de crear ni borrar.
- **RNF-ACC-3 (Integridad del catálogo):** los tipos de acción están restringidos a `READ`, `WRITE` y `EXECUTE` y se gestionan como valores controlados.
- **RNF-ACC-4 (Idioma):** todos los textos de la pantalla son traducibles (ES / EN) mediante el grupo i18n `actions.*`.
- **RNF-ACC-5 (Feedback):** toda operación (filtrar, ordenar, exportar y guardar) informa al usuario mediante notificaciones de progreso, éxito o error.

---

## 2. Parte funcional

### 2.1. Objetivo

Ofrecer a los administradores una pantalla para consultar y mantener el catálogo de permisos del sistema:

- Consultar el listado paginado y filtrado de acciones.
- Ver el detalle de una acción con su información de auditoría.
- Editar nombre, descripción y tipo de una acción existente.
- Exportar el listado filtrado a CSV.

### 2.2. Vistas de la pantalla

La pantalla gestiona tres modos de vista (`viewMode`) dentro del mismo componente:

| Modo     | Descripción                                                    |
|----------|----------------------------------------------------------------|
| `list`   | Listado paginado con filtros y acciones de exportación/edición |
| `detail` | Vista de solo lectura de una acción                            |
| `edit`   | Formulario de edición de una acción                            |

> No existe un modo `create` ni una operación de borrado; la entidad acción es de tipo catálogo y se mantiene por datos semilla.

### 2.3. Patrón visual reutilizable y wireframes

La estructura visual base de esta pantalla se define en [layout.md](../../../03-technical/frontend/layout.md). Ese documento es la referencia canónica para los templates `List Screen`, `Form Screen` y `Confirmation Modal`; la documentación funcional de acciones solo describe cómo se aplica el patrón al catálogo semilla.

| Tipo de pantalla     | Uso en acciones                    | Estructura base                                          |
|----------------------|------------------------------------|----------------------------------------------------------|
| `List screen`        | Listado principal                  | Cabecera, filtros, tabla, exportación y edición          |
| `Form screen`        | Edición y consulta en modo lectura | Encabezado, campos y pie de acciones con estado readonly |
| `Confirmation modal` | No aplica                          | La eliminación está prohibida por negocio                |

#### 2.3.1. Wireframe del `List screen`

```text
+------------------------------------------------------------------+
| Acciones                                                         |
| [Exportar]                                                       |
+------------------------------------------------------------------+
| Filtro código | Filtro tipo | [Buscar] [Limpiar]                 |
+------------------------------------------------------------------+
| Código | Nombre | Tipo | Descripción                             |
|--------|--------|------|-----------------------------------------|
| USER_READ | Leer usuarios | READ | Permiso de consulta ...       |
| USER_WRITE | Modificar usuarios | WRITE | Permiso de edición ... |
+------------------------------------------------------------------+
| < 1 2 3 > | Registros por página: 10                             |
+------------------------------------------------------------------+
```

#### 2.3.2. Wireframe del `Form screen`

```text
+------------------------------------------------------------------+
| Editar acción                                                    |
+------------------------------------------------------------------+
| Código | [USER_READ]                                             |
| Nombre * | [Leer usuarios]                                       |
| Tipo * | [READ]                                                  |
| Descripción | [Permiso de consulta ...]                          |
+------------------------------------------------------------------+
| [Guardar] [Cancelar]                                             |
+------------------------------------------------------------------+
```

#### 2.3.3. Wireframe del `Form screen` en modo lectura

```text
+------------------------------------------------------------------+
| Consultar acción                                                 |
| [Volver] [Editar]                                                |
+------------------------------------------------------------------+
| Código | [USER_READ]                                             |
| Nombre | [Leer usuarios]                                         |
| Tipo   | [READ]                                                  |
| Descripción | [Permiso de consulta ...]                          |
| Auditoría: Creado 2026-09-01 | Última modificación 2026-09-15   |
+------------------------------------------------------------------+
```

La diferencia frente a usuarios y perfiles es que acciones no tiene alta ni borrado. Su `List screen` se centra en filtro, ordenación y edición, y la consulta reutiliza el mismo `Form screen` pero en modo solo lectura.

### 2.4. Listado

**Columnas de la tabla** (todas ordenables):

| Columna     | Clave i18n                   | Notas                                               |
|-------------|------------------------------|-----------------------------------------------------|
| Código      | `actions.fields.code`        | Identificador técnico, solo lectura                 |
| Nombre      | `actions.fields.name`        | Texto editable                                      |
| Tipo        | `actions.fields.type`        | Etiqueta con color por `READ` / `WRITE` / `EXECUTE` |
| Descripción | `actions.fields.description` | Muestra `-` si está vacía                           |

**Filtros disponibles:**

| Filtro | Tipo                                           | `data-testid` |
|--------|------------------------------------------------|---------------|
| Código | Texto (coincidencia parcial)                   | `filter-code` |
| Tipo   | Selección (`READ`, `WRITE`, `EXECUTE` y todos) | `filter-type` |

**Barra de acciones:**

| Acción       | Condición de disponibilidad                    | `data-testid` |
|--------------|------------------------------------------------|---------------|
| Detalle      | Requiere una fila seleccionada                 | `btn-detail`  |
| Editar       | Requiere `ACTION_WRITE` y una fila seleccionada | `btn-edit`    |
| Exportar CSV | Siempre disponible                             | `btn-export`  |

- La selección de una fila alterna (seleccionar / deseleccionar).
- El detalle se abre pulsando el botón *Detalle* con una fila seleccionada o mediante doble clic sobre la fila.
- La exportación a CSV incluye **todos los registros que cumplen los filtros activos**, no solo la página actual.

### 2.4. Identificadores para pruebas (`data-testid`)

| Elemento              | `data-testid`         |
|-----------------------|-----------------------|
| Formulario de filtros | `actions-filter-form` |
| Filtro de código      | `filter-code`         |
| Filtro de tipo        | `filter-type`         |
| Tabla de acciones     | `actions-table`       |
| Botón Detalle         | `btn-detail`          |
| Botón Editar          | `btn-edit`            |
| Botón Exportar CSV    | `btn-export`          |

### 2.5. Formulario de acción

**Campos:**

| Campo       | Obligatorio | Notas                                 |
|-------------|-------------|---------------------------------------|
| Código      | Sí          | Solo lectura, no editable             |
| Nombre      | Sí          | Texto visible para usuarios           |
| Tipo        | Sí          | Enumerado: `READ`, `WRITE`, `EXECUTE` |
| Descripción | No          | Texto libre opcional                  |

**Información de auditoría** (solo en modo detalle, solo lectura): fechas de creación y última modificación.

### 2.6. Validaciones funcionales

| Campo       | Regla                                             |
|-------------|---------------------------------------------------|
| Código      | Fijo, no editable y generado por semilla          |
| Nombre      | Obligatorio                                       |
| Tipo        | Obligatorio y limitado a los valores del catálogo |
| Descripción | Opcional                                          |

### 2.7. Diagramas

#### 2.7.1. Flujo de operaciones

```mermaid
flowchart TD
  A["Listado de acciones"] --> B{"Acción"}
  B -->|Editar| C["Formulario en modo edit"]
  B -->|Detalle o doble clic| D["Detalle en modo view"]
  C --> E["Guardar"]
  E --> F{"Operación correcta"}
  F -->|Sí| G["Notificación de éxito y refresco del listado"]
  F -->|No| H["Notificación de error"]
  D --> I["Botón editar"]
  I --> C
```

### 2.8. Mensajes y notificaciones

- Las operaciones de filtrar, exportar, ordenar y guardar muestran notificaciones de progreso, éxito o error mediante el `NotificationService` (claves `notification.*`).
- El formulario de edición usa la misma experiencia de guardado que el resto de módulos y no incluye confirmación de borrado, porque la eliminación está prohibida por negocio.

---

## 3. Parte técnica

### 3.1. Componentes afectados

| Capa     | Elemento               | Responsabilidad                                                        |
|----------|------------------------|------------------------------------------------------------------------|
| Frontend | `ActionListComponent`  | Listado, filtros, paginación, orden y orquestación de la vista.        |
| Frontend | `ActionFormComponent`  | Detalle y edición de una acción.                                       |
| Frontend | `ActionService`        | Consulta y actualización de permisos de acción.                        |
| Frontend | `TpDataTableComponent` | Tabla reutilizable para ordenación, paginación y selección.            |
| Frontend | `AuthService`          | Comprobación de permisos del usuario según la acción seleccionada.     |
| Backend  | `ActionControllerImpl` | Exposición de endpoints de consulta y actualización de acciones.       |
| Backend  | `ActionService`        | Validación, persistencia y bloqueo de operaciones no permitidas.       |
| Domain   | `Action`               | Entidad de autoridad de negocio que representa un permiso del sistema. |
| Security | `SecurityConfig`       | Reglas de autorización y protección del módulo de acciones y permisos. |

### 3.2. Modelos de datos

#### Frontend (TypeScript)

```typescript
interface Action {
  id: number | null;
  code: string;
  type: 'READ' | 'WRITE' | 'EXECUTE';
  name: string;
  description: string | null;
  createdAt?: string | null;
  lastModifiedAt?: string | null;
}

interface ActionCriteria {
  code?: string;
  name?: string;
  type?: 'READ' | 'WRITE' | 'EXECUTE';
}
```

#### Backend DTOs (Java)

```java
public record ActionDTO(
    Long id,
    String code,
    String name,
    String description,
    ActionType type,
    OffsetDateTime createdAt,
    OffsetDateTime lastModifiedAt
) {}

public record ActionCriteria(
    String code,
    String name,
    ActionType type
) {}
```

#### Entidades JPA

```java
@Entity
@Table(name = "action")
public class Action extends BaseEntity {
    @Column(nullable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ActionType type;
}
```

### 3.3. Endpoints

Ruta base: `/api/v1/administration/security/actions`.

| Método y ruta  | Descripción                                                        | Respuesta                        |
|----------------|--------------------------------------------------------------------|----------------------------------|
| `GET /`        | Listado paginado con filtros (`code`, `name`, `type`) y `Pageable` | 200 OK con página de acciones    |
| `GET /count`   | Número de acciones que cumplen los filtros                         | 200 OK con el total              |
| `GET /{id}`    | Acción por identificador                                           | 200 OK con la acción             |
| `PUT /{id}`    | Actualización del nombre, descripción y tipo                       | 200 OK con la acción actualizada |
| `POST /`       | No permitido por negocio                                           | 405 Method Not Allowed           |
| `DELETE /{id}` | No permitido por negocio                                           | 405 Method Not Allowed           |

### 3.4. Validaciones

- El código de la acción es fijo y no se puede editar; solo se acepta como valor de catálogo ya existente.
- El nombre es obligatorio y el tipo debe pertenecer al enum `READ`, `WRITE` o `EXECUTE`.
- La descripción es opcional y no debe romper la validación de longitud ni contenido del backend.
- La edición se bloquea si el usuario no tiene permiso de escritura para la acción `ACTION_WRITE`.

### 3.5. Exportación

- El botón de exportación funciona igual que en el resto de pantallas del módulo: está siempre disponible y exporta la totalidad de registros que cumplen los filtros activos.
- Para construir el CSV se reutiliza la misma consulta del listado contra los mismos métodos backend (`GET /` y `GET /count`) con los filtros activos.
- La exportación incluye **todos los registros que cumplen los filtros activos**, no solo la página visible en pantalla.
- Si no existen filas coincidentes, la UI informa del caso y evita generar un archivo vacío.

### 3.6. Paginación, orden y filtros

- La paginación y el orden se envían como parámetros `page`, `size` y `sort` (formato `campo,dirección`).
- El filtro `code` se aplica por coincidencia parcial y el filtro `type` por igualdad exacta.
- Estado del listado en la URL (AC2.5): `?code=&type=&page=&size=&sort=`, gestionado con `ListUrlState` (patrón en [list-filters.md §7](../../../03-technical/frontend/list-filters.md#7-estado-del-listado-en-la-url)). Un `type` fuera del catálogo se ignora.

### 3.7. Seguridad y permisos

- La ruta está protegida por `SecurityConfig`: `GET` sobre `/api/v1/administration/security/actions/**` exige `ACTION_READ` o `ACTION_WRITE`, y `PUT` exige `ACTION_WRITE`.
- La pantalla se muestra dentro del módulo de administración con la acción `ACTION_READ`, y la edición se habilita con la acción `ACTION_WRITE`.
- La operación de creación y borrado está bloqueada tanto a nivel de configuración (`denyAll()` en POST y DELETE) como de servicio (`MethodNotAllowedException`) para evitar inconsistencias en el catálogo.

### 3.8. Reglas de comportamiento relevantes

- El catálogo está semillado vía Liquibase y se usa como fuente autoritativa del sistema.
- Solo pueden modificarse `name`, `description` y `type`.
- El campo `code` es inmutable y sirve como clave técnica del permiso.
- Si se intenta crear o borrar una acción, el backend lanza `MethodNotAllowedException`.
- El `ActionType` soportado por la aplicación es `READ`, `WRITE` o `EXECUTE`.

---

## 4. Pruebas

### 4.1. Cobertura unitaria (backend)

La suite actual incluye pruebas del servicio y del controlador que cubren la lógica principal del catálogo semilla, la edición y las restricciones de negocio:

| Ubicación                                                                                               | Alcance                                                                                                                             |
|---------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------|
| `template/core/src/test/java/org/myorganization/template/core/service/ActionServiceTest.java`           | Validaciones de negocio, listado, filtro, detalle, actualización del nombre/descripcion/tipo y bloqueo de operaciones no permitidas |
| `template/webapp/src/test/java/org/myorganization/template/webapp/controller/ActionControllerTest.java` | Respuestas HTTP de los endpoints, parámetros de consulta y gestión de errores del controlador                                       |
| `template/webapp/src/test/java/org/myorganization/template/webapp/integration/ActionSecurityIntegrationTest.java` | Autorización real: `PUT` exige `ACTION_WRITE` (403 con solo `ACTION_READ`) y persiste el cambio; `GET` permitido con `ACTION_READ`/`ACTION_WRITE` |

Estas pruebas cubren el comportamiento principal del módulo y complementan la validación E2E del flujo de usuario.

### 4.2. Cobertura unitaria (frontend)

| Ubicación                       | Alcance                                                                         |
|---------------------------------|---------------------------------------------------------------------------------|
| `action-list.component.spec.ts` | Estado del listado, filtros, paginación, orden y exportación                    |
| `action-form.component.spec.ts` | Modo edición y modo lectura, validación y emisión de eventos                    |
| `action.service.spec.ts`        | Construcción de peticiones de consulta y actualización, y criterios de filtrado |

### 4.3. Cobertura E2E (Playwright)

Ubicación: `template/dashboard/e2e/tests/administration/actions.spec.ts` con Page Object en `template/dashboard/e2e/pages/actions.page.ts`.

| Caso                      | Descripción                                                         | Resultado esperado                                                 |
|---------------------------|---------------------------------------------------------------------|--------------------------------------------------------------------|
| Listar acciones           | Acceder a la pantalla tras iniciar sesión                           | La tabla es visible, hay más de una fila y se muestran los filtros |
| Filtrar por código y tipo | Aplicar filtro por código y luego por tipo `READ`                   | El listado se reduce y muestra solo los registros coincidentes     |
| Abrir detalle y editar    | Seleccionar una fila y guardar un cambio de nombre/descripcion/tipo | El registro aparece actualizado en la tabla                        |
| Exportar CSV              | Pulsar la acción de exportación                                     | Se descarga un fichero con nombre `actions_YYYY-MM-DD.csv`         |

- Cada test inicia sesión con un usuario válido y navega directamente a `/administration/security/actions`.
- La suite se ejecuta en modo `serial` para evitar contención con datos del catálogo semilla.
- La edición modifica un registro real del catálogo semilla y verifica el cambio visible en la tabla.
- La exportación valida el nombre del archivo descargado y confirma que la acción de exportación funciona con los filtros activos.

### 4.4. Datos de prueba

Definidos en `template/dashboard/e2e/fixtures/test-data.ts`: `testUsers.valid` (credenciales del usuario con acceso al módulo) y los datos semilla del catálogo de acciones utilizados por los casos de buscar, editar y exportar. En este módulo no se crean acciones nuevas ni se eliminan, porque el catálogo es semilla y la edición solo modifica metadatos existentes.

### 4.5. Dependencias de ejecución

- Los casos E2E de listado, filtrado, edición y exportación requieren el backend de integración levantado y la base de datos con el catálogo de permisos inicializado.
- La edición usa un registro real del catálogo semilla y válida que el cambio se refleja en la tabla del listado.
- La exportación a CSV depende de que existan filas que cumplan los filtros activos; en caso contrario se notifica que no hay datos que exportar.

### 4.6. Casos de prueba detallados (TCY-ACC)

Catálogo de test cases derivado de los requisitos funcionales del catálogo de acciones (`RF-ACC-*`, `RNF-ACC-*`). Para el marco global de pruebas, variables (`{{BASE_URL_UI}}`, `{{BASE_URL_API}}`, `{{ADMIN_USER}}`, `{{UNIQUE}}`) y modelo de ejecución, consultar el [Plan Maestro de Pruebas](../../../specification/test-case.md).

Precondición del ciclo: usuario con `ACTION_READ`; catálogo semilla cargado (p. ej. `USER_READ`, `USER_WRITE`). No hay alta ni borrado: el catálogo es semilla.

#### TC-ACC-01 · Listado paginado y ordenable

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional · **Traza:** RF-ACC-1 (AC1.1–AC1.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                                      | Resultado esperado                                             |
|---|-------------------------------------------------------------|----------------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/administration/security/actions` | `actions-table` visible con código, nombre, tipo y descripción |
| 2 | Ordenar por una columna y paginar                           | Ordenación y paginación funcionan                              |

#### TC-ACC-02 · Filtrado por código y tipo

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-ACC-2 (AC2.1–AC2.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                                                              | Resultado esperado                                                                                      |
|---|-------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------|
| 1 | Escribir `USER` en `filter-code` y seleccionar tipo `READ` en `filter-type`, buscar | El listado se reduce a las acciones cuyo código contiene `USER` y son de tipo `READ`; vuelve a página 1 |
| 2 | Limpiar                                                                             | Recarga el listado completo                                                                             |

#### TC-ACC-03 · Detalle de acción

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-ACC-3 (AC3.1–AC3.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                 | Resultado esperado                                                                  |
|---|----------------------------------------|-------------------------------------------------------------------------------------|
| 1 | Doble clic sobre la acción `USER_READ` | Detalle con código, nombre, tipo, descripción y fechas; botón de edición disponible |

#### TC-ACC-04 · Edición de metadatos (código inmutable)

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional, E2E · **Traza:** RF-ACC-4 (AC4.1–AC4.5) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`. Nota: edita un registro semilla; anotar el valor original para restaurarlo.
- **Teardown:** restaurar el nombre/descripcion/tipo originales de la acción editada.

| # | Acción                                                                               | Resultado esperado                         |
|---|--------------------------------------------------------------------------------------|--------------------------------------------|
| 1 | Seleccionar `USER_READ`, pulsar `btn-edit`                                           | El campo código es de solo lectura         |
| 2 | Cambiar el nombre a `Leer usuarios (test {{UNIQUE}})`, mantener tipo `READ`, guardar | 200 OK; el cambio se refleja en el listado |
| 3 | (Teardown) Restaurar el nombre original                                              | El registro vuelve a su valor semilla      |

#### TC-ACC-05 · Exportación CSV

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-ACC-5 (AC5.1–AC5.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** eliminar el fichero descargado; logout.

| # | Acción                                   | Resultado esperado                                                 |
|---|------------------------------------------|--------------------------------------------------------------------|
| 1 | Sin filtros, pulsar `btn-export`         | Descarga `actions_{{TODAY}}.csv` con todos los registros filtrados |
| 2 | Filtrar por `zzz_inexistente` y exportar | Notifica que no hay datos; sin descarga                            |

#### TC-ACC-06 · Alta y borrado prohibidos (catálogo semilla)

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Negativo, Seguridad, API · **Traza:** RF-ACC-6 (AC6.1–AC6.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** vía API con token de `{{ADMIN_USER}}`.
- **Teardown:** No aplica.

| # | Acción                                                                                  | Resultado esperado                                   |
|---|-----------------------------------------------------------------------------------------|------------------------------------------------------|
| 1 | `POST {{BASE_URL_API}}/api/v1/administration/security/actions` con un cuerpo cualquiera | 405 Method Not Allowed (`MethodNotAllowedException`) |
| 2 | `DELETE {{BASE_URL_API}}/api/v1/administration/security/actions/1`                      | 405 Method Not Allowed                               |
| 3 | Abrir la pantalla en la UI                                                              | No existen botones de crear ni eliminar              |

#### TC-ACC-07 · Integridad del catálogo de tipos

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Negativo, API · **Traza:** RNF-ACC-3 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** vía API con token de `{{ADMIN_USER}}`; identificar el `id` de la acción `USER_READ`.
- **Teardown:** si el valor cambiara, restaurarlo.

| # | Acción                                                                                                                              | Resultado esperado                                                       |
|---|-------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------|
| 1 | `PUT {{BASE_URL_API}}/api/v1/administration/security/actions/{id}` con `type` fuera de `READ`/`WRITE`/`EXECUTE` (p. ej. `"DELETE"`) | La operación se rechaza por validación (el tipo debe pertenecer al enum) |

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
