# Configuración de Interfaces

Documentación funcional y técnica de la pantalla de configuración de interfaces, dentro del módulo de Interfaces. Permite consultar, filtrar y visualizar en modo solo lectura la definición y el estado de todas las interfaces registradas en el sistema, así como exportar el listado filtrado a CSV. Ofrece una visión consolidada de la salud de las integraciones con indicadores visuales de estado.

- **Ruta frontend:** `/interfaces/configuration`
- **Componentes:** `ConfigurationListComponent` (listado, en `pages/configuration-list/`) y `ConfigurationFormComponent` (detalle de solo lectura reutilizable, en `pages/configuration-form/`)
- **Endpoint backend base:** `/api/v1/interfaces/configuration` (`InterfaceConfigurationController`)
- **Acceso:** requiere sesión y la acción `INTERFACES_READ`
- **Restricción de negocio:** no está permitido crear, editar ni eliminar interfaces desde la interfaz de usuario; las interfaces se gestionan externamente y solo se consultan

---

## 1. Requisitos

Identificadores locales de este documento: `RF-CFG-*` (requisitos funcionales) y `RNF-CFG-*` (requisitos no funcionales).

### 1.1. Requisitos funcionales

#### RF-CFG-1: Consulta paginada de interfaces

**Descripción:** el sistema debe permitir consultar las interfaces registradas en un listado paginado y ordenable.

**Criterios de aceptación:**
- AC1.1: El listado muestra las columnas nombre, protocolo, URL, estado, frecuencia de check y última modificación.
- AC1.2: Las columnas nombre, protocolo, estado, frecuencia de check y última modificación son ordenables (ascendente/descendente).
- AC1.3: La paginación permite navegar entre páginas y cambiar el tamaño de página.
- AC1.4: El estado se muestra como etiqueta con color: verde (`ACTIVE`), rojo (`ERROR`) y gris (`INACTIVE`).

#### RF-CFG-2: Búsqueda y filtrado

**Descripción:** el sistema debe permitir filtrar el listado por nombre, protocolo y estado.

**Criterios de aceptación:**
- AC2.1: El filtro de nombre aplica coincidencia parcial (no sensible a mayúsculas).
- AC2.2: El filtro de protocolo permite seleccionar `REST`, `SOAP`, `LDAP`, `SMTP` o todos.
- AC2.3: El filtro de estado permite seleccionar `ACTIVE`, `INACTIVE`, `ERROR` o todos.
- AC2.4: Al aplicar un filtro, el listado vuelve a la primera página.
- AC2.5: La acción de limpiar restablece todos los filtros y recarga el listado completo.
- AC2.6: La URL del listado refleja los filtros y el orden activos (no la página ni el tamaño, porque la paginación es en cliente): recargar o compartir la URL muestra el mismo listado. Los cambios no añaden entradas al historial del navegador y, al volver del detalle, se conservan.

#### RF-CFG-3: Detalle de interfaz

**Descripción:** el sistema debe permitir consultar el detalle de una interfaz en modo solo lectura.

**Criterios de aceptación:**
- AC3.1: El doble clic sobre una fila abre el detalle de la interfaz.
- AC3.2: El botón de detalle de la barra de acciones abre la interfaz seleccionada y solo está habilitado cuando hay una fila seleccionada.
- AC3.3: El detalle muestra nombre, descripción, URL, protocolo, estado y frecuencia de check. No se muestran campos de auditoría (fecha de creación ni última modificación).
- AC3.4: El detalle incluye un botón de volver que regresa al listado.

#### RF-CFG-4: Exportación a CSV

**Descripción:** el sistema debe permitir exportar el listado filtrado a un fichero CSV.

**Criterios de aceptación:**
- AC4.1: La exportación incluye todos los registros que cumplen los filtros activos, no solo la página visible.
- AC4.2: El fichero descargado sigue el patrón `interface-configurations_YYYY-MM-DD.csv`.
- AC4.3: Si no hay filas que cumplan los filtros, no se genera ninguna descarga.

#### RF-CFG-5: Pantalla de solo lectura

**Descripción:** el sistema debe tratar las interfaces como entidades de solo consulta, sin operaciones de creación, edición ni borrado.

**Criterios de aceptación:**
- AC5.1: La pantalla no ofrece acciones de crear, editar ni eliminar.
- AC5.2: La API solo expone operaciones de consulta (`GET`) sobre interfaces.
- AC5.3: Las interfaces son gestionadas externamente por el sistema, no desde la interfaz de usuario.

### 1.2. Requisitos no funcionales

- **RNF-CFG-1 (Autorización):** el acceso requiere sesión y la acción `INTERFACES_READ`.
- **RNF-CFG-2 (Visibilidad de acciones):** la pantalla muestra consulta de detalle y exportación, pero no incluye opciones de crear, editar ni borrar.
- **RNF-CFG-3 (Integridad del catálogo):** los valores de estado están restringidos a `ACTIVE`, `INACTIVE` y `ERROR`, y los de protocolo a `REST`, `SOAP`, `LDAP` y `SMTP`.
- **RNF-CFG-4 (Idioma):** todos los textos de la pantalla son traducibles (ES / EN) mediante el grupo i18n `interfaces.configuration.*`.
- **RNF-CFG-5 (Feedback):** las operaciones de carga del listado informan al usuario mediante notificaciones de progreso y error.

---

## 2. Parte funcional

### 2.1. Objetivo

Ofrecer a los administradores una pantalla para consultar y supervisar la configuración y el estado de salud de las integraciones del sistema:

- Consultar el listado paginado y filtrado de interfaces.
- Ver el detalle de solo lectura de una interfaz con su definición y estado.
- Detectar rápidamente problemas de conectividad mediante indicadores visuales de estado.
- Exportar el listado filtrado a CSV.

### 2.2. Vistas de la pantalla

La pantalla gestiona dos modos de vista (`viewMode`) desde `ConfigurationListComponent`, que delega el detalle en `ConfigurationFormComponent` (modo `view`):

| Modo     | Descripción                                                                        |
|----------|------------------------------------------------------------------------------------|
| `list`   | Listado paginado con filtros, exportación y acceso al detalle                      |
| `detail` | Vista de solo lectura de una interfaz renderizada con `ConfigurationFormComponent` |

> No existe un modo `create` ni `edit`, ni operación de borrado; las interfaces se gestionan externamente y la pantalla es exclusivamente de consulta.

### 2.3. Patrón visual reutilizable y wireframes

La estructura visual base de esta pantalla se define en [layout.md](../../../03-technical/frontend/layout.md). Ese documento es la referencia canónica para los templates `List Screen` y `Form Screen`; la documentación funcional de interfaces solo describe cómo se aplica el patrón a una pantalla de solo lectura.

| Tipo de pantalla     | Uso en interfaces        | Estructura base                                           |
|----------------------|--------------------------|-----------------------------------------------------------|
| `List screen`        | Listado principal        | Cabecera, filtros, tabla, exportación y acceso al detalle |
| `Form screen`        | Consulta en modo lectura | Encabezado, campos de solo lectura y pie con botón volver |
| `Confirmation modal` | No aplica                | No existe borrado ni edición                              |

#### 2.3.1. Wireframe del `List screen`

```text
+------------------------------------------------------------------+
| Configuración de interfaces                                       |
+------------------------------------------------------------------+
| Filtro nombre | Filtro protocolo | Filtro estado | [Buscar] [Limpiar] |
+------------------------------------------------------------------+
| [Detalle]                                             [Exportar] |
+------------------------------------------------------------------+
| Nombre | Protocolo | URL | Estado | Frecuencia | Últ. modificación |
|--------|-----------|-----|--------|------------|-------------------|
| ERP    | REST      | ... | ACTIVE | 60s        | 2026-09-29        |
| LDAP   | LDAP      | ... | ERROR  | 30s        | 2026-09-28        |
+------------------------------------------------------------------+
| < 1 2 3 > | Registros por página: 10                            |
+------------------------------------------------------------------+
```

#### 2.3.2. Wireframe del `Form screen` en modo lectura

```text
+------------------------------------------------------------------+
| Detalle de interfaz                                               |
| [Volver]                                                         |
+------------------------------------------------------------------+
| Nombre | [ERP]                           | Estado | [ACTIVE]      |
| Descripción | [Integración con el ERP corporativo]               |
| URL    | [https://erp.example.com/api]                           |
| Protocolo | [REST]                                               |
| Frecuencia de check | [60]                                       |
+------------------------------------------------------------------+
```

La diferencia frente a usuarios y acciones es que interfaces no tiene alta, edición ni borrado. Su `List screen` se centra en filtro, ordenación, exportación y acceso al detalle, y la consulta reutiliza un `Form screen` en modo exclusivamente de lectura.

### 2.4. Listado

**Columnas de la tabla:**

| Columna             | Clave i18n                                       | Ordenable | Notas                                                  |
|---------------------|--------------------------------------------------|-----------|--------------------------------------------------------|
| Nombre              | `interfaces.configuration.fields.name`           | Sí        | Nombre identificador de la interfaz                    |
| Protocolo           | `interfaces.configuration.fields.protocol`       | Sí        | Etiqueta (badge); se resalta `REST`                    |
| URL                 | `interfaces.configuration.fields.url`            | No        | Dirección del servicio externo (formato `code`)        |
| Estado              | `interfaces.configuration.fields.status`         | Sí        | Etiqueta con color por `ACTIVE` / `INACTIVE` / `ERROR` |
| Frecuencia de check | `interfaces.configuration.fields.checkFrequency` | Sí        | Intervalo de verificación en segundos                  |
| Última modificación | `interfaces.configuration.fields.lastModifiedAt` | Sí        | Formateado con `localDate`                             |

**Indicadores de estado:**

| Indicador | Estado     | Descripción                    |
|-----------|------------|--------------------------------|
| Verde     | `ACTIVE`   | La interfaz está operativa     |
| Rojo      | `ERROR`    | La interfaz presenta problemas |
| Gris      | `INACTIVE` | La interfaz está deshabilitada |

**Filtros disponibles:**

| Filtro    | Tipo                                               | `data-testid`     |
|-----------|----------------------------------------------------|-------------------|
| Nombre    | Texto (coincidencia parcial)                       | `filter-name`     |
| Protocolo | Selección (`REST`, `SOAP`, `LDAP`, `SMTP` y todos) | `filter-protocol` |
| Estado    | Selección (`ACTIVE`, `INACTIVE`, `ERROR` y todos)  | `filter-status`   |

**Barra de acciones:**

| Acción       | Condición de disponibilidad    | `data-testid`     |
|--------------|--------------------------------|-------------------|
| Detalle      | Requiere una fila seleccionada | `btn-view-detail` |
| Exportar CSV | Siempre disponible             | `btn-export`      |

- La selección de una fila alterna (seleccionar / deseleccionar).
- El doble clic sobre una fila abre la vista de detalle.
- La exportación a CSV incluye **todos los registros que cumplen los filtros activos**, no solo la página actual.

### 2.4. Identificadores para pruebas (`data-testid`)

| Elemento              | `data-testid`            |
|-----------------------|--------------------------|
| Formulario de filtros | `interfaces-filter-form` |
| Filtro de nombre      | `filter-name`            |
| Filtro de protocolo   | `filter-protocol`        |
| Filtro de estado      | `filter-status`          |
| Tabla de interfaces   | `interfaces-table`       |
| Botón Ver detalle     | `btn-view-detail`        |
| Botón Exportar CSV    | `btn-export`             |

### 2.5. Detalle de interfaz

**Campos (todos de solo lectura):**

| Campo               | Descripción                                            |
|---------------------|--------------------------------------------------------|
| Nombre              | Nombre identificador de la interfaz                    |
| Descripción         | Descripción funcional de la interfaz                   |
| URL                 | Dirección del servicio externo                         |
| Protocolo           | Protocolo de comunicación (REST, SOAP, LDAP, SMTP)     |
| Estado              | Estado actual (`ACTIVE`, `INACTIVE`, `ERROR`)          |
| Frecuencia de check | Intervalo de verificación de disponibilidad (segundos) |

> Los campos de auditoría (fecha de creación y última modificación) no se muestran en el detalle; el modelo sigue incluyéndolos pero la pantalla no los expone al usuario.

### 2.6. Validaciones funcionales

No aplican validaciones de entrada: la pantalla es de solo lectura y no dispone de formularios de alta ni edición. Los filtros no tienen reglas de obligatoriedad; cualquier combinación (incluida la vacía) es válida y recarga el listado correspondiente.

### 2.7. Diagramas

#### 2.7.1. Flujo de operaciones

```mermaid
flowchart TD
  A["Listado de interfaces"] --> B{"Acción"}
  B -->|Filtrar| C["Aplica filtros y vuelve a la pagina 0"]
  B -->|Detalle o doble clic| D["Detalle en modo view"]
  B -->|Exportar| E["Genera interface-configurations.csv"]
  C --> A
  D --> F["Boton volver"]
  F --> A
```

### 2.8. Mensajes y notificaciones

- La carga del listado muestra una notificación de progreso y, en caso de fallo, una notificación de error mediante el `NotificationService` (claves `notification.*`).
- Los cambios de estado de las interfaces se registran automáticamente en el sistema de auditoría del backend (fuera del alcance de esta pantalla).
- La exportación no genera descarga cuando no hay filas que cumplan los filtros activos.

---

## 3. Parte técnica

### 3.1. Componentes afectados

| Capa     | Elemento                     | Responsabilidad                                                                                                                      |
|----------|------------------------------|--------------------------------------------------------------------------------------------------------------------------------------|
| Frontend | `ConfigurationListComponent` | Listado, filtros, paginación, orden, exportación y gestión del modo de vista; renderiza el detalle con `ConfigurationFormComponent`. |
| Frontend | `ConfigurationFormComponent` | Formulario reutilizable (`FormMode` `create` / `edit` / `view`) que muestra el detalle de una interfaz en modo solo lectura.         |
| Frontend | `InterfaceService`           | Consulta de configuraciones de interfaz y transformación de la respuesta.                                                            |
| Frontend | `TpDataTableComponent`       | Tabla reutilizable para ordenación, paginación y selección de filas.                                                                 |
| Frontend | `NotificationService`        | Notificaciones de progreso, avisos y errores.                                                                                        |
| Backend  | `InterfaceConfigurationControllerImpl` | Exposición de los endpoints de consulta de interfaces en modo solo lectura.                                                          |
| Backend  | `InterfaceConfigurationService` | Recuperación de definiciones y estado actual de cada interfaz.                                                                       |
| Domain   | `Interface`                  | Entidad JPA que representa la configuración de una interfaz del sistema.                                                             |
| Security | `SecurityConfig`             | Protección de la API y validación de permisos `INTERFACES_READ`.                                                                     |

### 3.2. Modelos de datos

#### Frontend (TypeScript)

```typescript
type InterfaceStatus = 'ACTIVE' | 'INACTIVE' | 'ERROR';

interface InterfaceConfig {
  id: number;
  name: string;
  description: string;
  url: string;
  protocol: string;
  checkFrequency: number;
  status: InterfaceStatus;
  createdAt: string;
  lastModifiedAt: string;
}
```

#### Backend DTOs (Java)

```java
public record InterfaceDTO(
    Long id,
    String name,
    String description,
    String url,
    String protocol,
    Integer checkFrequency,
    InterfaceStatus status,
    OffsetDateTime createdAt,
    OffsetDateTime lastModifiedAt
) {}
```

#### Entidades JPA

```java
@Entity
@Table(name = "interface_config")
public class Interface extends BaseEntity {
    @Column(nullable = false)
    private String name;

    private String description;

    @Column(nullable = false)
    private String url;

    @Column(nullable = false)
    private String protocol;

    @Column(nullable = false)
    private Integer checkFrequency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InterfaceStatus status;
}
```

### 3.3. Endpoints

Ruta base: `/api/v1/interfaces/configuration`.

| Método y ruta                | Descripción                                          | Respuesta                                   |
|------------------------------|------------------------------------------------------|---------------------------------------------|
| `GET /configuration/search`  | Búsqueda paginada por criterios (`name`, `protocol`, `status`, `page`, `size`, `sort`); `name` y `protocol` son parciales e insensibles a mayúsculas. Sin filtros devuelve todas las interfaces, paginadas (máximo 100 por página); el frontend recorre las páginas para obtener el listado completo (`findAllConfigurations`). Usado también por el buscador global | 200 OK con `Page<InterfaceDTO>`             |
| `GET /configuration/{id}`    | Interfaz por identificador                           | 200 OK con `InterfaceDTO` (o 404 Not Found) |
| `POST /configuration`        | No disponible                                        | No expuesto por la API (solo lectura)       |
| `PUT /configuration/{id}`    | No disponible                                        | No expuesto por la API (solo lectura)       |
| `DELETE /configuration/{id}` | No disponible                                        | No expuesto por la API (solo lectura)       |

### 3.4. Validaciones

- El nombre de interfaz se filtra por coincidencia parcial, sin distinguir entre mayúsculas y minúsculas.
- Los filtros de protocolo y estado requieren que el valor exista en el catálogo del backend; si no se selecciona ningún valor, la consulta se ejecuta con el conjunto completo.
- La pantalla no permite crear, editar ni borrar interfaces: la validación se centra en la consistencia de la lectura y los filtros aplicados.
- La API de consulta exige la autoridad `INTERFACES_READ` antes de devolver la configuración o el estado de las interfaces.

### 3.5. Exportación

- El botón de exportación funciona igual que en el resto de pantallas del módulo: está siempre disponible y exporta la totalidad de registros que cumplen los filtros activos.
- Para construir el CSV se reutiliza la misma consulta del listado contra el mismo método backend (`GET /api/v1/interfaces/configuration/search`) con los filtros activos.
- La exportación incluye **todos los registros que cumplen los filtros activos**, no solo la página visible en pantalla.
- Si no existen filas coincidentes, la UI informa del caso y evita generar un archivo vacío.

### 3.6. Paginación, orden y filtros

- El listado completo se recupera en una sola llamada (`findAllConfigurations`); la **paginación, el orden y el filtrado se realizan en el cliente**.
- El filtro de nombre aplica coincidencia parcial no sensible a mayúsculas; los filtros de protocolo y estado aplican igualdad exacta.
- Estado del listado en la URL (AC2.6): `?name=&protocol=&status=&sort=`, gestionado con `ListUrlState` (patrón en [list-filters.md §7](../../../03-technical/frontend/list-filters.md#7-estado-del-listado-en-la-url)). `?name=` es también el enlace *Ver todos* del buscador global. La URL se actualiza 300 ms después del último cambio de filtro.

### 3.7. Seguridad y permisos

- El acceso al módulo de interfaces está protegido por `actionGuard` con la acción `INTERFACES_READ` (configurado en `app.routes.ts`).
- La ruta `/interfaces/configuration` se carga de forma perezosa dentro de las rutas del módulo de interfaces.
- La API no expone operaciones de creación, edición ni borrado de interfaces: solo métodos `GET`.

### 3.8. Reglas de comportamiento relevantes

- La pantalla es de **solo lectura**: no permite crear, editar ni eliminar interfaces.
- Las interfaces se gestionan externamente por el sistema; la pantalla solo consulta su definición y estado.
- Los cambios de estado de las interfaces se registran automáticamente en el sistema de auditoría.
- El estado se representa visualmente con etiquetas de color (verde/rojo/gris) para facilitar la detección de problemas.

---

## 4. Pruebas

### 4.1. Cobertura unitaria (backend)

La suite actual cubre tanto la lógica de servicio como el comportamiento HTTP de los endpoints de consulta y restricción de operaciones no permitidas:

| Ubicación                                                                                                  | Alcance                                                                                                                            |
|------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------|
| `template/core/src/test/java/org/myorganization/template/core/service/InterfaceConfigurationServiceTest.java`           | Consulta, detalle, estado y reglas del servicio de interfaces, además de la validación de la naturaleza de solo lectura del módulo |
| `template/webapp/src/test/java/org/myorganization/template/webapp/controller/InterfaceConfigurationControllerTest.java` | Respuestas HTTP de listado y detalle, y validación del acceso/negación de operaciones de escritura                                 |

Estas pruebas cubren la lógica principal del módulo y complementan la validación E2E del frontend para la pantalla de configuración.

### 4.2. Cobertura unitaria (frontend)

| Ubicación                              | Alcance                                                                                                                         |
|----------------------------------------|---------------------------------------------------------------------------------------------------------------------------------|
| `configuration-list.component.spec.ts` | Estado del listado, filtros en cliente, paginación, orden, apertura del detalle y exportación                                   |
| `configuration-form.component.spec.ts` | Render de solo lectura del detalle (campos readonly/disabled), `isReadonly`, ausencia de campos de auditoría y evento de volver |
| `interface.service.spec.ts`            | Construcción de las peticiones de consulta de configuraciones                                                                   |

### 4.3. Cobertura E2E (Playwright)

Ubicación: `template/dashboard/e2e/tests/interfaces/interfaces-configuration.spec.ts` con Page Object en `template/dashboard/e2e/pages/interfaces-configuration.page.ts`.

| Caso                                     | Descripción                                               | Resultado esperado                                                                                                    |
|------------------------------------------|-----------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------|
| Listar interfaces (solo lectura)         | Acceder a la pantalla tras iniciar sesión                 | La tabla, el formulario de filtros y el botón de exportar son visibles; no existen botones de crear, editar ni borrar |
| Filtrar por nombre, protocolo y estado   | Aplicar filtros y luego limpiarlos                        | El listado se filtra y, al limpiar, vuelve a mostrarse completo                                                       |
| Abrir detalle desde la barra de acciones | Seleccionar una fila y pulsar el botón de detalle         | Se muestra la vista de detalle con el botón volver; al volver reaparece el listado                                    |
| Abrir detalle con doble clic             | Hacer doble clic sobre una fila                           | Se abre la vista de detalle de la interfaz                                                                            |
| Exportar CSV                             | Pulsar la acción de exportación                           | Se descarga el fichero `interface-configurations_YYYY-MM-DD.csv`                                                      |
| Navegación desde el menú lateral         | Desplegar la sección de Interfaces y pulsar Configuración | Navega a `/interfaces/configuration` y muestra la tabla                                                               |

- Cada test inicia sesión con un usuario válido (`testUsers.valid`) y navega a `/interfaces/configuration`.
- Los casos de detalle y exportación se ejecutan solo si existen filas en el listado.
- La suite verifica explícitamente la ausencia de acciones de creación, edición y borrado para garantizar el comportamiento de solo lectura.

### 4.4. Datos de prueba

Definidos en `template/dashboard/e2e/fixtures/test-data.ts`: `testUsers.valid` (credenciales del usuario con acceso al módulo). La pantalla no crea ni modifica interfaces; los casos consultan las interfaces existentes cargadas en el entorno de integración.

### 4.5. Dependencias de ejecución

- Los casos E2E de listado, filtrado, detalle y exportación requieren el backend de integración levantado (por defecto en `http://localhost:8080`) con al menos una interfaz registrada.
- La exportación a CSV depende de que existan filas que cumplan los filtros activos; en caso contrario no se genera descarga.
- Los casos de detalle y exportación están condicionados a la existencia de filas en el listado.

### 4.6. Casos de prueba detallados (TCY-CFG)

Catálogo de test cases derivado de los requisitos funcionales de configuración de interfaces (`RF-CFG-*`, `RNF-CFG-*`). Para el marco global de pruebas, variables (`{{BASE_URL_UI}}`, `{{BASE_URL_API}}`, `{{ADMIN_USER}}`, `{{TODAY}}`) y modelo de ejecución, consultar el [Plan Maestro de Pruebas](../../../specification/test-case.md).

Precondición del ciclo: usuario con `INTERFACES_READ`; al menos una interfaz registrada. Pantalla de solo lectura; paginación/orden/filtrado en cliente.

#### TC-CFG-01 · Listado paginado con indicadores de estado

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Funcional · **Traza:** RF-CFG-1 (AC1.1–AC1.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                               | Resultado esperado                                                                                       |
|---|------------------------------------------------------|----------------------------------------------------------------------------------------------------------|
| 1 | Navegar a `{{BASE_URL_UI}}/interfaces/configuration` | `interfaces-table` visible con nombre, protocolo, URL, estado, frecuencia de check y última modificación |
| 2 | Observar la columna estado                           | Etiquetas de color: verde `ACTIVE`, rojo `ERROR`, gris `INACTIVE`                                        |

#### TC-CFG-02 · Filtrado por nombre, protocolo y estado

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-CFG-2 (AC2.1–AC2.5) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                                                                    | Resultado esperado                                                |
|---|-------------------------------------------------------------------------------------------|-------------------------------------------------------------------|
| 1 | Rellenar `filter-name` (parcial), seleccionar `filter-protocol` y `filter-status`, buscar | El listado se reduce a las filas coincidentes y vuelve a página 1 |
| 2 | Limpiar                                                                                   | Recarga el listado completo                                       |

#### TC-CFG-03 · Detalle de interfaz

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-CFG-3 (AC3.1–AC3.4) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; al menos una fila.
- **Teardown:** logout.

| # | Acción                                                               | Resultado esperado                                                                                                                          |
|---|----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------|
| 1 | Doble clic sobre una fila (o seleccionar y pulsar `btn-view-detail`) | Muestra nombre, descripción, URL, protocolo, estado y frecuencia de check; no muestra campos de auditoría (creación ni última modificación) |
| 2 | Pulsar *Volver*                                                      | Regresa al listado                                                                                                                          |

#### TC-CFG-04 · Exportación CSV

- **Versión:** 1.0 · **Prioridad:** Media · **Tipo:** Funcional · **Traza:** RF-CFG-4 (AC4.1–AC4.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** eliminar el fichero descargado; logout.

| # | Acción                                                   | Resultado esperado                                                                  |
|---|----------------------------------------------------------|-------------------------------------------------------------------------------------|
| 1 | Sin filtros, pulsar `btn-export`                         | Descarga `interface-configurations_{{TODAY}}.csv` con todos los registros filtrados |
| 2 | Filtrar por `filter-name` = `zzz_inexistente` y exportar | No se genera ninguna descarga                                                       |

#### TC-CFG-05 · Pantalla de solo lectura

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Negativo, Seguridad · **Traza:** RF-CFG-5 (AC5.1–AC5.3) · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`.
- **Teardown:** logout.

| # | Acción                                                    | Resultado esperado                             |
|---|-----------------------------------------------------------|------------------------------------------------|
| 1 | Observar la pantalla de configuración                     | No hay acciones de crear, editar ni eliminar   |
| 2 | Comprobar la API (`GET /api/v1/interfaces/configuration`) | Solo expone operaciones `GET` sobre interfaces |

#### TC-CFG-06 · Acceso sin autorización

- **Versión:** 1.0 · **Prioridad:** Alta · **Tipo:** Seguridad · **Traza:** RNF-CFG-1 · **Independiente:** Sí · **Dependencias:** requiere token/usuario sin `INTERFACES_READ`
- **Setup:** preparar un usuario sin `INTERFACES_READ`.
- **Teardown:** eliminar el usuario/perfil de prueba.

| # | Acción                                                                | Resultado esperado                                             |
|---|-----------------------------------------------------------------------|----------------------------------------------------------------|
| 1 | Con ese usuario, navegar a `{{BASE_URL_UI}}/interfaces/configuration` | Acceso denegado por `actionGuard` (redirección a `/forbidden`) |

#### TC-CFG-07 · Navegación desde el menú lateral

- **Versión:** 1.0 · **Prioridad:** Baja · **Tipo:** UI, E2E · **Traza:** RF-CFG-1 · **Independiente:** Sí · **Dependencias:** ninguna
- **Setup:** login con `{{ADMIN_USER}}`; partir del dashboard.
- **Teardown:** logout.

| # | Acción | Resultado esperado |
|---|--------|--------------------|
| 1 | Desplegar la sección *Interfaces* del menú | Se muestra la entrada *Configuración* |
| 2 | Pulsar *Configuración* | Navega a `/interfaces/configuration`; se muestran el título y la tabla |

---

## Referencias

- [Plan Maestro de Pruebas](../../../specification/test-case.md)
- [Requisitos](../../../specification/requirements.md)
- [Glosario](../../../specification/glossary.md)
- [Modelo de datos](../../../specification/data-model.md)
- [Módulo Interfaces](../interfaces.md)
- [Autenticación y Gestión de Sesión](../../login/authentication.md)
- [Seguridad (backend)](../../../03-technical/backend/security.md)
- [API (backend)](../../../03-technical/backend/api.md)
- [Diseño (frontend)](../../../03-technical/frontend/design-system.md)
