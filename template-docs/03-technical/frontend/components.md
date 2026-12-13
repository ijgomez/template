# Componentes Reutilizables

## Introduccion

Los **componentes reutilizables** de Template son piezas de interfaz compartidas entre diferentes pantallas y modulos funcionales de la aplicacion.

Su objetivo es evitar la duplicacion de logica de presentacion, mantener la coherencia visual y facilitar el mantenimiento del frontend. Todos los componentes reutilizables se ubican en el modulo `shared/` y son consumidos por los distintos `features/`.

Este documento describe la especificacion funcional y tecnica de cada componente reutilizable, complementando el catalogo definido en [design-system.md](design-system.md).

---

# Storybook

El frontend dispone de un **Storybook** que documenta de forma interactiva todos los componentes reutilizables de `shared/`. Cada componente tiene sus *stories* asociadas, donde se pueden explorar sus variantes, estados e Inputs/Outputs de forma visual y aislada.

Storybook es la referencia viva y ejecutable del catalogo: complementa esta documentacion textual mostrando el comportamiento real de cada componente.

| Aspecto           | Detalle                                                        |
|-------------------|----------------------------------------------------------------|
| Ubicacion stories | Junto a cada componente en `shared/components/` (`*.stories.ts`)|
| Arranque local    | `npm run storybook`                                            |
| Build estatico    | `npm run build-storybook`                                     |

Al crear o modificar un componente reutilizable, se deben actualizar tambien sus *stories* para mantener Storybook sincronizado con la implementacion.

---

# Objetivos

- Centralizar los componentes de interfaz que se utilizan en mas de una pantalla.
- Garantizar una implementacion unica y coherente para cada pieza visual.
- Facilitar la generacion automatica de interfaces por parte de agentes de IA.
- Reducir el coste de mantenimiento ante cambios de diseno.
- Servir como referencia para desarrolladores y herramientas de generacion.

---

# Principios

| Principio                  | Descripcion                                                                              |
|----------------------------|------------------------------------------------------------------------------------------|
| Responsabilidad Unica      | Cada componente resuelve una sola necesidad de interfaz.                                 |
| Composicion                | Los componentes complejos se construyen combinando componentes mas simples.              |
| Configuracion por Inputs   | El comportamiento se controla mediante `@Input()` y `@Output()`, sin estado global.     |
| Independencia de dominio   | Los componentes de `shared/` no conocen entidades de negocio; son genericos.             |
| Accesibilidad por defecto  | Todos los componentes incluyen atributos ARIA y soporte de teclado de fabrica.           |
| Testing integrado          | Cada componente incluye `data-testid` y su fichero `.spec.ts` correspondiente.           |

---

# Ubicacion en el proyecto

```
src/
└── app/
    └── shared/
        └── components/
            ├── button/
            │   ├── button.component.ts
            │   ├── button.component.html
            │   ├── button.component.scss
            │   └── button.component.spec.ts
            ├── data-table/
            │   ├── data-table.component.ts
            │   ├── data-table.component.html
            │   ├── data-table.component.scss
            │   ├── index.ts
            │   ├── models/
            │   │   ├── column-def.model.ts
            │   │   └── sort-event.model.ts
            │   └── directives/
            │       └── tp-column.directive.ts
            ├── data-list/
            │   ├── data-list.component.ts
            │   ├── data-list.component.html
            │   ├── data-list.component.scss
            │   ├── index.ts
            │   ├── models/
            │   │   └── list-item-def.model.ts
            │   └── directives/
            │       └── tp-list-item.directive.ts
            ├── profile-select/
            │   ├── profile-select.component.ts
            │   ├── profile-select.component.html
            │   ├── profile-select.component.spec.ts
            │   └── index.ts
            ├── property-table/
            │   ├── property-table.component.ts
            │   ├── property-table.component.html
            │   ├── property-table.component.spec.ts
            │   ├── property-table.util.ts
            │   └── property-table.util.spec.ts
            ├── detail-button/
            │   ├── detail-button.component.ts
            │   ├── detail-button.component.spec.ts
            │   ├── detail-button.component.stories.ts
            │   └── index.ts
            ├── create-button/        (tambien edit-, delete-, filter-, clear-, export- y execute-button, con la misma estructura)
            │   ├── create-button.component.ts
            │   ├── create-button.component.spec.ts
            │   ├── create-button.component.stories.ts
            │   └── index.ts
            ├── modal/
            ├── card/
            ├── alert/
            ├── badge/
            ├── breadcrumb/
            ├── tabs/
            ├── spinner/
            ├── toast/
            ├── pagination/
            ├── form-group/
            ├── input/
            ├── select/
            ├── checkbox/
            ├── radio/
            ├── date-picker/
            ├── date-range/
            ├── autocomplete/
            └── entity-filter/
        └── utils/
            ├── format.util.ts
            └── format.util.spec.ts
```

Cada componente sigue la convencion de un directorio propio con sus ficheros `.ts`, `.html`, `.scss` y `.spec.ts` separados.

---

# Utilidades compartidas (`shared/utils`)

## Proposito

`shared/utils/` agrupa funciones **puras, sin estado y reutilizables** entre features: no inyectan servicios, no acceden al DOM ni a `HttpClient`, y devuelven el mismo resultado para los mismos argumentos. Cada fichero se nombra `<tema>.util.ts` y tiene su `<tema>.util.spec.ts` junto a el.

## Utilidades disponibles

| Fichero          | Contenido                                                                                                              |
|------------------|------------------------------------------------------------------------------------------------------------------------|
| `format.util.ts` | `BYTES_PER_GB`, `NO_VALUE` (`'-'`), `formatGb`, `formatFreePercent` (acotado a 0..100) y `formatInteger`. Usadas por `NodeFormComponent` |

## Criterio shared frente a core

| Ubicacion          | Que contiene                                                                                       | Ejemplo                                      |
|--------------------|----------------------------------------------------------------------------------------------------|----------------------------------------------|
| `shared/utils/`    | Funciones puras sin estado ni dependencias de Angular, genericas y sin conocimiento del negocio    | `formatGb`, `formatInteger`                  |
| `core/services/`   | Logica con estado o inyeccion de dependencias, de ambito singleton (acceso a API, sesion, etc.)   | `ClusterService`                             |
| `core/models/`     | Interfaces y tipos del dominio compartidos por varias features                                     | `ClusterNode`                                |
| `features/<x>/`    | Funciones que solo tienen sentido para una feature concreta                                        | Logica propia de una pantalla                |

Reglas:

- Una utilidad va a `shared/utils/` solo si no depende de entidades de negocio ni de servicios; si necesita inyeccion o estado, va a `core/services/`.
- Una funcion usada por una unica feature se mantiene en esa feature hasta que exista un segundo consumidor.
- Las funciones puras que acompañan a un unico componente compartido viven junto a el (por ejemplo `property-table.util.ts`).

---

# Catalogo de Componentes

## Boton (`tp-button`)

| Propiedad   | Tipo                                                        | Defecto     | Descripcion                        |
|-------------|-------------------------------------------------------------|-------------|------------------------------------|
| `variant`   | `'primary' \| 'secondary' \| 'danger' \| 'outline' \| 'link' \| 'icon'` | `'primary'` | Estilo visual del boton            |
| `size`      | `'sm' \| 'md' \| 'lg'`                                     | `'md'`      | Tamano del boton                   |
| `disabled`  | `boolean`                                                   | `false`     | Deshabilita la interaccion         |
| `loading`   | `boolean`                                                   | `false`     | Muestra spinner y deshabilita      |
| `type`      | `'button' \| 'submit' \| 'reset'`                           | `'button'`  | Tipo HTML del boton                |

**Eventos:**
- `(clicked)`: Emitido al pulsar el boton (no se emite si `disabled` o `loading`).

**Accesibilidad:**
- `aria-disabled` cuando `disabled=true`.
- `aria-busy` cuando `loading=true`.
- Foco visible con anillo de `2px solid var(--tp-color-primary)`.

---

## Input (`tp-input`)

| Propiedad     | Tipo                          | Defecto  | Descripcion                              |
|---------------|-------------------------------|----------|------------------------------------------|
| `type`        | `'text' \| 'number' \| 'email' \| 'password'` | `'text'` | Tipo de input HTML                       |
| `placeholder` | `string`                      | `''`     | Texto de placeholder                     |
| `size`        | `'sm' \| 'md' \| 'lg'`       | `'md'`   | Tamano del campo                         |
| `disabled`    | `boolean`                     | `false`  | Deshabilita la entrada                   |
| `readonly`    | `boolean`                     | `false`  | Solo lectura                             |

**Accesibilidad:**
- Asociado a un `<label>` mediante `aria-labelledby` o envuelto en `<tp-form-group>`.
- `aria-invalid="true"` cuando hay error de validacion.
- `aria-describedby` apuntando al mensaje de error.

---

## Select (`tp-select`)

| Propiedad   | Tipo                    | Defecto  | Descripcion                              |
|-------------|-------------------------|----------|------------------------------------------|
| `options`   | `Array<{value, label}>` | `[]`     | Lista de opciones disponibles            |
| `size`      | `'sm' \| 'md' \| 'lg'` | `'md'`   | Tamano del select                        |
| `disabled`  | `boolean`               | `false`  | Deshabilita la seleccion                 |
| `multiple`  | `boolean`               | `false`  | Permite seleccion multiple               |

---

## Checkbox (`tp-checkbox`)

| Propiedad     | Tipo      | Defecto | Descripcion                              |
|---------------|-----------|---------|------------------------------------------|
| `label`       | `string`  | `''`    | Texto asociado al checkbox               |
| `disabled`    | `boolean` | `false` | Deshabilita la interaccion               |
| `indeterminate` | `boolean` | `false` | Estado indeterminado (parcial)           |

---

## Radio (`tp-radio`)

| Propiedad  | Tipo      | Defecto | Descripcion                              |
|------------|-----------|---------|------------------------------------------|
| `label`    | `string`  | `''`    | Texto asociado al radio                  |
| `value`    | `any`     | —       | Valor que representa esta opcion         |
| `disabled` | `boolean` | `false` | Deshabilita la interaccion               |

---

## Tabla de datos (`tp-data-table`)

Componente reutilizable que encapsula una tabla con paginacion, seleccion de filas, ordenacion por columna, redimensionamiento de columnas, reordenacion por drag & drop, estados de carga/vacio y soporte para templates de celda personalizados.

**Selector:** `<tp-data-table>`

**Ubicacion:** `shared/components/data-table/`

> La **barra de filtros** que acompaña a `tp-data-table` en las pantallas de listado (búsqueda automática al teclear, con debounce en server-side) se documenta aparte en [list-filters.md](list-filters.md). Este componente solo cubre la tabla, la paginación y los estados.

### Inputs

| Propiedad       | Tipo                          | Defecto           | Descripcion                                |
|-----------------|-------------------------------|-------------------|--------------------------------------------|
| `columns`       | `ColumnDef[]`                 | `[]` (required)   | Definicion de columnas                     |
| `data`          | `Array<T>`                    | `[]` (required)   | Datos de la pagina actual                  |
| `loading`       | `boolean`                     | `false`           | Muestra estado de carga (spinner)          |
| `totalElements` | `number`                      | `0`               | Total de elementos (para paginacion)       |
| `currentPage`   | `number`                      | `0`               | Pagina actual (0-indexed)                  |
| `pageSize`      | `number`                      | `10`              | Elementos por pagina                       |
| `pageSizes`     | `number[]`                    | `[5, 10, 20, 50]` | Opciones de tamano de pagina              |
| `sortColumn`    | `string`                      | `''`              | Columna ordenada (opcional; restaura el indicador de orden, p. ej. desde la URL) |
| `sortDirection` | `'asc' \| 'desc' \| ''`       | `''`              | Direccion del orden (opcional, junto a `sortColumn`) |
| `selectable`    | `boolean`                     | `true`            | Permite seleccion de filas                 |
| `selectedItem`  | `T \| null`                   | `null`            | Item seleccionado (comparado por `id`)     |
| `ariaLabel`     | `string`                      | `''`              | Label de accesibilidad para la tabla       |
| `testId`        | `string`                      | `''`              | Atributo `data-testid` de la tabla         |

### Outputs

| Evento              | Tipo                          | Descripcion                                    |
|---------------------|-------------------------------|------------------------------------------------|
| `(pageChange)`      | `EventEmitter<number>`        | Emitido al cambiar de pagina                   |
| `(pageSizeChange)`  | `EventEmitter<number>`        | Emitido al cambiar tamano de pagina            |
| `(rowSelect)`       | `EventEmitter<T>`             | Emitido al seleccionar/deseleccionar fila      |
| `(rowDoubleClick)`  | `EventEmitter<T>`             | Emitido al hacer doble clic en una fila        |
| `(sortChange)`      | `EventEmitter<SortEvent>`     | Emitido al cambiar la ordenacion               |
| `(columnResize)`    | `EventEmitter<{column, width}>` | Emitido al redimensionar una columna        |
| `(columnsReorder)`  | `EventEmitter<ColumnDef[]>`   | Emitido al reordenar columnas (drag & drop)    |

### Modelo ColumnDef

```typescript
interface ColumnDef {
  key: string;           // Clave que identifica la columna (propiedad del objeto)
  header: string;        // Clave de traduccion para la cabecera
  sortable?: boolean;    // Si la columna es ordenable (click en cabecera)
  resizable?: boolean;   // Si el usuario puede redimensionar la columna
  reorderable?: boolean; // Si la columna puede reordenarse por drag & drop
  width?: string;        // Ancho inicial (valor CSS, e.g. '150px', '20%')
  minWidth?: number;     // Ancho minimo al redimensionar (px). Defecto: 50
  maxWidth?: number;     // Ancho maximo al redimensionar (px). Sin limite por defecto
  cssClass?: string;     // Clase CSS aplicada a <th> y <td>
}
```

### Modelo SortEvent

```typescript
type SortDirection = 'asc' | 'desc' | '';

interface SortEvent {
  column: string;        // Clave de la columna ordenada
  direction: SortDirection; // Direccion del orden (vacio = sin orden)
}
```

### Ordenacion por columna

Las columnas con `sortable: true` permiten al usuario hacer clic en la cabecera para ciclar entre los estados: ascendente, descendente y sin orden.

- **Indicadores visuales**: Icono `bi-sort-up` (asc), `bi-sort-down` (desc), `bi-arrow-down-up` (sin orden).
- **Icono activo**: Color `--bs-primary` cuando la columna esta ordenada.
- **Navegacion por teclado**: `Enter` y `Space` activan el sort.
- **Accesibilidad**: `aria-sort` con valores `ascending`, `descending` o `none`.
- **Integracion backend**: El evento `(sortChange)` emite `{column, direction}`. Los componentes consumidores construyen el parametro `sort=field,direction` (formato Spring Data) y lo envian al backend.

### Redimensionamiento de columnas

Las columnas con `resizable: true` muestran un handle de arrastre en el borde derecho de la cabecera.

- **Handle visual**: Linea de 4px transparente que se ilumina en `--bs-primary` al hover.
- **Cursor**: `col-resize` durante el arrastre.
- **Limites**: Configurable via `minWidth` (defecto 50px) y `maxWidth` (sin limite).
- **Layout**: Cuando alguna columna tiene `width` o `resizable`, la tabla usa `table-layout: fixed`.
- **Evento**: `(columnResize)` emite la clave y el nuevo ancho en px.

### Reordenacion de columnas (Drag & Drop)

Las columnas con `reorderable: true` pueden arrastrarse y soltarse para cambiar el orden.

- **API**: HTML5 Drag and Drop nativo (`draggable="true"`).
- **Feedback visual**:
  - Cursor `grab`/`grabbing` en cabeceras arrastrables.
  - La columna arrastrada se muestra con opacidad reducida (0.4).
  - El destino muestra un borde izquierdo azul (`--bs-primary`) como indicador de drop.
- **Evento**: `(columnsReorder)` emite el nuevo array de `ColumnDef[]` tras soltar.
- **Compatibilidad**: No interfiere con la funcionalidad de sort (el drag solo se activa al arrastrar, no al hacer clic simple).

### Templates de celda personalizados (TpColumnDirective)

Para personalizar el renderizado de una celda, se usa la directiva `tpColumn`:

```html
<tp-data-table [columns]="columns" [data]="users()" ...>
  <ng-template tpColumn="profileName" let-user>
    <span class="badge bg-primary-subtle text-primary">{{ user.profileName }}</span>
  </ng-template>
  <ng-template tpColumn="lastAccess" let-user>
    {{ user.lastAccess | localDate }}
  </ng-template>
</tp-data-table>
```

Si no se define un template para una columna, se muestra el valor plano de `item[column.key]`.

### Comportamiento comun de componentes de datos

Las secciones de **Estados**, **Paginacion** y **Accesibilidad** de `tp-data-table` son la definicion canonica que reutilizan el resto de componentes de datos (`tp-data-list`, `tp-selected-*`). Dichos componentes solo documentan sus diferencias respecto a esta referencia.

#### Estados

| Estado  | Comportamiento                                                   |
|---------|------------------------------------------------------------------|
| Carga   | Muestra `spinner-border` centrado en el tbody                    |
| Vacio   | Muestra mensaje traducido `common.noData` centrado               |
| Datos   | Renderiza las filas con seleccion visual (`table-active`)        |

### Paginacion integrada

El componente incluye un `card-footer` con:
- Contador de registros: "Mostrando X-Y de Z" (clave i18n `common.pagination.showing`)
- Navegacion de paginas (maximo 5 visibles, ventana deslizante, chevrons `bi-chevron-left`/`bi-chevron-right`)
- Selector de elementos por pagina (opciones 5, 10, 20, 50)

### Accesibilidad

- `aria-label` configurable en la tabla.
- `aria-sort` en cabeceras ordenables (`ascending`, `descending`, `none`).
- `aria-selected` en las filas seleccionadas.
- `aria-current="page"` en la pagina activa.
- `aria-hidden="true"` en iconos decorativos (chevrons, sort icons, resize handles).
- `role="row"` en las filas de datos.
- `role="status"` en el spinner con texto oculto.
- `tabindex="0"` en cabeceras sortables para navegacion por teclado.
- Soporte de `Enter` y `Space` para activar ordenacion.

### Ejemplo de uso completo

```html
<tp-data-table
  [columns]="columns"
  [data]="users()"
  [loading]="isLoading()"
  [totalElements]="totalElements()"
  [currentPage]="currentPage()"
  [pageSize]="pageSize()"
  [selectable]="true"
  [selectedItem]="selectedRow()"
  (rowSelect)="selectRow($event)"
  (rowDoubleClick)="viewDetail($event)"
  (pageChange)="goToPage($event)"
  (pageSizeChange)="changePageSize($event)"
  (sortChange)="onSort($event)"
  (columnResize)="onResize($event)"
  (columnsReorder)="onReorder($event)"
  ariaLabel="Listado de usuarios"
  testId="users-table">

  <ng-template tpColumn="profileName" let-user>
    <span class="badge bg-primary-subtle text-primary">{{ user.profileName }}</span>
  </ng-template>

  <ng-template tpColumn="lastAccess" let-user>
    {{ user.lastAccess | localDate }}
  </ng-template>
</tp-data-table>
```

### Definicion de columnas con todas las opciones

```typescript
readonly columns: ColumnDef[] = [
  { key: 'username', header: 'users.fields.username', sortable: true, resizable: true, reorderable: true },
  { key: 'firstName', header: 'users.fields.firstName', sortable: true, resizable: true, reorderable: true },
  { key: 'email', header: 'users.fields.email', sortable: true, resizable: true, reorderable: true, width: '200px', minWidth: 100, maxWidth: 400 },
  { key: 'profileName', header: 'users.fields.profile', sortable: true, resizable: true, reorderable: true },
  { key: 'lastAccess', header: 'users.fields.lastAccess', sortable: true, resizable: true, reorderable: true },
];
```


---

## Lista de datos (`tp-data-list`)

Componente reutilizable que encapsula una lista vertical con header (titulo + badge contador), filtro de texto, estados de carga/vacio, paginacion y soporte para templates de item personalizados. Es el equivalente de `tp-data-table` para representaciones en formato lista (list-group) en lugar de tabla.

**Selector:** `<tp-data-list>`

**Ubicacion:** `shared/components/data-list/`

### Inputs

| Propiedad          | Tipo       | Defecto           | Descripcion                                    |
|--------------------|------------|-------------------|------------------------------------------------|
| `data`             | `Array<T>` | `[]` (required)   | Items de la pagina actual                      |
| `loading`          | `boolean`  | `false`           | Muestra estado de carga (spinner)              |
| `totalElements`    | `number`   | `0`               | Total de elementos (para paginacion y badge)   |
| `currentPage`      | `number`   | `0`               | Pagina actual (0-indexed)                      |
| `pageSize`         | `number`   | `10`              | Elementos por pagina                           |
| `pageSizes`        | `number[]` | `[5, 10, 20, 50]` | Opciones de tamano de pagina                  |
| `title`            | `string`   | `''`              | Titulo en el header (uppercase, bold)          |
| `filterable`       | `boolean`  | `true`            | Muestra el input de filtro                     |
| `filterPlaceholder`| `string`   | `''`              | Placeholder del filtro (fallback a i18n)       |
| `filterText`       | `string`   | `''`              | Texto del filtro actual                        |
| `showAdd`          | `boolean`  | `false`           | Muestra boton "+" en el header                 |
| `showRemove`       | `boolean`  | `false`           | Muestra boton "x" en cada item                 |
| `disabled`         | `boolean`  | `false`           | Deshabilita toda interaccion                   |
| `showPagination`   | `boolean`  | `true`            | Muestra controles de paginacion                |
| `ariaLabel`        | `string`   | `''`              | Label de accesibilidad de la lista             |
| `testId`           | `string`   | `'data-list'`     | Prefijo para `data-testid`                     |

### Outputs

| Evento             | Tipo                   | Descripcion                                    |
|--------------------|------------------------|------------------------------------------------|
| `(pageChange)`     | `EventEmitter<number>` | Emitido al cambiar de pagina                   |
| `(pageSizeChange)` | `EventEmitter<number>` | Emitido al cambiar tamano de pagina            |
| `(filterChange)`   | `EventEmitter<string>` | Emitido al cambiar el texto del filtro         |
| `(add)`            | `EventEmitter<void>`   | Emitido al pulsar el boton "+"                 |
| `(remove)`         | `EventEmitter<T>`      | Emitido al pulsar "x" en un item              |

### Template de item personalizado (TpListItemDirective)

Para personalizar el renderizado de cada item de la lista, se usa la directiva `tpListItem`:

```html
<tp-data-list [data]="items()" ...>
  <ng-template tpListItem let-item>
    <span class="badge bg-primary-subtle text-primary">{{ item.type }}</span>
    <span>{{ item.code }} — {{ item.name }}</span>
  </ng-template>
</tp-data-list>
```

Si no se define un template, se muestra `{{ item }}` como texto plano.

### Estructura visual

```
+-------------------------------------------------------------+
| TITULO  (N)                         [Filtrar...]  [+]       | <- Header
+-------------------------------------------------------------+
| Item 1 contenido personalizado                         [x]  | <- Lista
| Item 2 contenido personalizado                         [x]  |
| Item 3 contenido personalizado                         [x]  |
+-------------------------------------------------------------+
| Mostrando 1-3 de 8   [<] [1] [2] [>]   Pag: [5 v]         | <- Paginacion
+-------------------------------------------------------------+
```

### Estados

Sigue el [comportamiento estándar de componentes de datos](#comportamiento-comun-de-componentes-de-datos), con la particularidad de que renderiza los items con `list-group list-group-flush` y diferencia el estado vacío entre "sin datos" y "sin resultados del filtro".

### Paginacion integrada

Paginación idéntica a [`tp-data-table`](#paginacion-integrada). Se puede ocultar con `[showPagination]="false"` cuando la paginacion se gestiona externamente (ej: dentro de `tp-selected-*`).

### Accesibilidad

Además de las reglas comunes, usa `role="list"` en el contenedor y `role="listitem"` en cada item, con `aria-label` en el filtro y en los botones "+" y "x".

### Estilos

- Usa tokens del Design System (`--tp-border-width`, `--tp-color-border`, `--tp-border-radius`, `--tp-color-background`, `--tp-color-surface`, `--tp-space-*`, `--tp-font-size-sm`, `--tp-font-weight-bold`).
- BEM: `.tp-data-list`, `.tp-data-list__header`, `.tp-data-list__list-wrapper`, etc.
- Responsive: el header y footer se reordenan en pantallas < 576px.
- Estado deshabilitado: `opacity: 0.6`, `pointer-events: none`.

### Ejemplo de uso completo

```html
<tp-data-list
  [data]="filteredReports()"
  [loading]="isLoading()"
  [totalElements]="totalReports()"
  [currentPage]="currentPage()"
  [pageSize]="pageSize()"
  [title]="'INFORMES ASIGNADOS'"
  [filterable]="true"
  [showAdd]="true"
  [showRemove]="true"
  [showPagination]="true"
  (pageChange)="goToPage($event)"
  (pageSizeChange)="changePageSize($event)"
  (filterChange)="onFilter($event)"
  (add)="openModal()"
  (remove)="removeItem($event)"
  ariaLabel="Lista de informes asignados"
  testId="assigned-reports">

  <ng-template tpListItem let-report>
    <span>{{ report.name }}</span>
  </ng-template>
</tp-data-list>
```

### Uso interno en componentes tp-selected-*

Los componentes `tp-report-selected-list` y `tp-action-selected` utilizan `tp-data-list` internamente para renderizar la lista de items seleccionados (con `[showPagination]="false"`), delegando toda la logica visual de header, filtro, lista y estados al componente compartido. Cada uno proporciona su template personalizado via `tpListItem`.

---

## Modal (`tp-modal`)

Componente unico para todos los modales del dashboard (confirmaciones de borrado, seleccion de informes/acciones, asignacion de jobs, dialogo de errores). Envuelve un `<dialog>` nativo abierto con `showModal()`. No usar `<dialog open>` ni `div.modal-backdrop` a mano.

| Propiedad     | Tipo              | Defecto     | Descripcion                                                            |
|---------------|-------------------|-------------|------------------------------------------------------------------------|
| `title`       | `string`          | obligatorio | Titulo ya traducido; es tambien el nombre accesible del dialogo        |
| `titleId`     | `string`          | generado    | Id del titulo (`aria-labelledby`)                                      |
| `size`        | `'md' \| 'lg'`    | `'md'`      | Ancho del modal (`lg` aplica `modal-lg`)                               |
| `compact`     | `boolean`         | `false`     | Cabecera y titulo reducidos (modales de seleccion)                     |
| `showClose`   | `boolean`         | `true`      | Muestra el boton de cierre (X)                                         |
| `titleIcon`   | `string \| null`  | `null`      | Icono Bootstrap antes del titulo (p. ej. `bi-exclamation-triangle-fill`) |
| `headerClass` | `string`          | `''`        | Clases extra de la cabecera (p. ej. `bg-danger text-white`)            |
| `bodyClass`   | `string`          | `''`        | Clases extra del cuerpo (p. ej. `p-0`)                                 |
| `testId`      | `string \| null`  | `null`      | `data-testid` del `<dialog>`                                           |
| `closeTestId` | `string \| null`  | `null`      | `data-testid` del boton de cierre                                      |

**Eventos:**
- `(closed)`: emitido al pulsar `Escape` o el boton de cierre. El modal no se cierra solo: el padre decide quitarlo.

**Proyeccion de contenido:**
- Contenido por defecto: cuerpo del modal (`.modal-body`).
- `[tpModalFooter]`: pie, normalmente `<div class="modal-footer" tpModalFooter>`.

**Ciclo de vida:** se renderiza dentro de un `@if`. Se abre al crearse y se cierra al destruirse.

```html
@if (showDeleteConfirm()) {
  <tp-modal [title]="'users.delete.confirmTitle' | translate" (closed)="cancelDelete()">
    <p>{{ 'users.delete.confirmMessage' | translate: { username: name } }}</p>
    <div class="modal-footer" tpModalFooter>
      <button type="button" class="btn btn-outline-secondary" (click)="cancelDelete()">{{ 'button.cancel' | translate }}</button>
      <button type="button" class="btn btn-danger" (click)="executeDelete()">{{ 'button.confirm' | translate }}</button>
    </div>
  </tp-modal>
}
```

**Accesibilidad (la aporta el navegador al usar `showModal()`):**
- `aria-modal="true"` y `aria-labelledby` apuntando al titulo.
- Foco atrapado dentro del modal; el resto de la pagina queda `inert`.
- Cierre con tecla `Escape` (emite `closed`).
- Al cerrarse, el foco vuelve al elemento que abrio el modal.
- Se pinta en la capa superior (`top layer`), por encima de cualquier `z-index`; el fondo es `::backdrop`.
- Animacion de entrada respetando `prefers-reduced-motion`.

---

## Card (`tp-card`)

| Propiedad   | Tipo      | Defecto | Descripcion                              |
|-------------|-----------|---------|------------------------------------------|
| `title`     | `string`  | `''`    | Titulo de la cabecera (opcional)         |
| `collapsible` | `boolean` | `false` | Permite colapsar/expandir el contenido  |

**Contenido proyectado:**
- `<ng-content select="[card-header]">`: Cabecera personalizada.
- `<ng-content>`: Cuerpo principal.
- `<ng-content select="[card-footer]">`: Pie de la card.

---

## Alert (`tp-alert`)

| Propiedad    | Tipo                                              | Defecto  | Descripcion                  |
|--------------|---------------------------------------------------|----------|------------------------------|
| `variant`    | `'success' \| 'danger' \| 'warning' \| 'info'`   | `'info'` | Tipo de alerta               |
| `dismissible` | `boolean`                                        | `false`  | Permite cerrar la alerta     |

---

## Badge (`tp-badge`)

| Propiedad | Tipo                                              | Defecto     | Descripcion                |
|-----------|---------------------------------------------------|-------------|----------------------------|
| `variant` | `'primary' \| 'secondary' \| 'success' \| 'danger' \| 'warning' \| 'info'` | `'primary'` | Color del badge |
| `pill`    | `boolean`                                         | `false`     | Forma redondeada (pill)    |

---

## Breadcrumb (`tp-breadcrumb`)

| Propiedad | Tipo                          | Defecto | Descripcion                              |
|-----------|-------------------------------|---------|------------------------------------------|
| `items`   | `Array<{label, routerLink?}>` | `[]`    | Segmentos de la miga de pan              |

**Accesibilidad:**
- `<nav aria-label="breadcrumb">`.
- Ultimo item con `aria-current="page"`.

---

## Tabs (`tp-tabs`)

| Propiedad    | Tipo                           | Defecto | Descripcion                              |
|--------------|--------------------------------|---------|------------------------------------------|
| `tabs`       | `Array<{id, label, disabled?}>` | `[]`   | Definicion de pestanas                   |
| `activeTab`  | `string`                       | —       | ID del tab activo                        |

**Eventos:**
- `(tabChange)`: Emitido al cambiar de pestana.

**Accesibilidad:**
- `role="tablist"`, `role="tab"`, `role="tabpanel"`.
- Navegacion con flechas de teclado.

---

## Spinner (`tp-spinner`)

| Propiedad | Tipo                    | Defecto | Descripcion                              |
|-----------|-------------------------|---------|------------------------------------------|
| `size`    | `'sm' \| 'md' \| 'lg'` | `'md'`  | Tamano del indicador                     |

**Accesibilidad:**
- `role="status"` con `aria-label` descriptivo.

---

## Toast (`tp-toast`)

| Propiedad  | Tipo                                              | Defecto  | Descripcion                          |
|------------|---------------------------------------------------|----------|--------------------------------------|
| `variant`  | `'success' \| 'danger' \| 'warning' \| 'info'`   | `'info'` | Tipo de notificacion                 |
| `duration` | `number`                                          | `5000`   | Milisegundos antes del cierre auto   |
| `closable` | `boolean`                                         | `true`   | Permite cierre manual                |

**Accesibilidad:**
- `role="alert"` y `aria-live="polite"`.

---

## Pagination (`tp-pagination`)

| Propiedad    | Tipo     | Defecto | Descripcion                              |
|--------------|----------|---------|------------------------------------------|
| `total`      | `number` | `0`    | Total de elementos                       |
| `pageSize`   | `number` | `10`   | Elementos por pagina                     |
| `currentPage` | `number` | `1`   | Pagina actual                            |

**Eventos:**
- `(pageChange)`: Emitido al cambiar de pagina.
- `(pageSizeChange)`: Emitido al cambiar el tamano de pagina.

---

## Form Group (`tp-form-group`)

| Propiedad | Tipo     | Defecto | Descripcion                              |
|-----------|----------|---------|------------------------------------------|
| `label`   | `string` | `''`    | Texto del label                          |
| `for`     | `string` | `''`    | ID del control asociado                  |
| `required` | `boolean` | `false` | Muestra indicador de obligatorio        |
| `error`   | `string` | `''`    | Mensaje de error de validacion           |

Agrupa un label, un control de formulario y un mensaje de error/ayuda. Gestiona automaticamente `aria-describedby` entre el campo y el mensaje.

---

## Date Picker (`tp-date-picker`)

| Propiedad   | Tipo      | Defecto | Descripcion                              |
|-------------|-----------|---------|------------------------------------------|
| `min`       | `string`  | —       | Fecha minima seleccionable (ISO)         |
| `max`       | `string`  | —       | Fecha maxima seleccionable (ISO)         |
| `disabled`  | `boolean` | `false` | Deshabilita el selector                  |
| `format`    | `string`  | —       | Formato de visualizacion (via i18n)      |

---

## Date Range (`tp-date-range`)

| Propiedad   | Tipo      | Defecto | Descripcion                              |
|-------------|-----------|---------|------------------------------------------|
| `minDate`   | `string`  | —       | Fecha minima para ambos campos           |
| `maxDate`   | `string`  | —       | Fecha maxima para ambos campos           |
| `disabled`  | `boolean` | `false` | Deshabilita ambos selectores             |

**Validacion:**
- "Desde" no puede ser posterior a "Hasta".
- Ambos campos son opcionales individualmente.

---

## Autocomplete (`tp-autocomplete`)

| Propiedad     | Tipo                             | Defecto | Descripcion                              |
|---------------|----------------------------------|---------|------------------------------------------|
| `searchFn`    | `(term: string) => Observable<T[]>` | —    | Funcion de busqueda                      |
| `displayWith` | `(item: T) => string`            | —       | Funcion para mostrar el valor            |
| `minChars`    | `number`                         | `2`     | Caracteres minimos para buscar           |
| `debounce`    | `number`                         | `300`   | Milisegundos de debounce                 |
| `disabled`    | `boolean`                        | `false` | Deshabilita el campo                     |

**Accesibilidad:**
- `role="combobox"` con `aria-expanded`.
- Lista de sugerencias con `role="listbox"`.
- Navegacion con flechas y seleccion con `Enter`.

---

## Selector de Items (`tp-selected-*`)

Patron de componente reutilizable para gestionar una lista de items seleccionados con un modal de seleccion paginado. Implementado como `ControlValueAccessor` para integrarse directamente con formularios (template-driven y reactive).

**Implementaciones:**

| Componente             | Selector                | Ubicacion                            | Entidad   | Servicio                           |
|------------------------|-------------------------|--------------------------------------|-----------|------------------------------------|
| `TpReportSelectedListComponent` | `<tp-report-selected-list>` | `features/reports/components/report-selected-list/` | `Report`  | `ReportService.search()` (server-side) |
| `TpActionSelectedComponent` | `<tp-action-selected>` | `features/security/components/action-selected/` | `Action`  | `ProfileService.findAllActions()` (client-side) |

**Implementacion de referencia:** `tp-report-selected-list` en `features/reports/components/report-selected-list/`

### Concepto

El componente encapsula el patron completo de:
1. **Listado de items seleccionados** con filtro de texto y boton de eliminar por fila.
2. **Boton "+"** que abre un **modal** de seleccion.
3. **Modal** con tabla paginada, checkboxes, busqueda, select-all por pagina, y botones Aceptar/Cancelar.
4. **ControlValueAccessor** que escribe un array de IDs (`number[]`) como valor del formulario.

El componente carga internamente los datos disponibles desde un servicio (sin depender del padre).

### Estructura visual

```
+-------------------------------------------------------------+
| TITULO  (4)                         [Filtrar...]  [+]       | <- Header
+-------------------------------------------------------------+
| Item seleccionado 1                                    [x]  | <- Lista
| Item seleccionado 2                                    [x]  |
| Item seleccionado 3                                    [x]  |
| Item seleccionado 4                                    [x]  |
+-------------------------------------------------------------+
```

Al pulsar `[+]` se abre el modal:

```
+-------------------------------------------------------------+
|  Seleccionar informes                                  [x]  | <- Modal header
+-------------------------------------------------------------+
|  [buscar informe...]                                        | <- Busqueda
+-------------------------------------------------------------+
|  [ ]  Nombre              Descripcion                       | <- Tabla
|  [v]  Informe actividad   Resumen mensual...                |
|  [ ]  Resumen accesos     Accesos al sistema...             |
|  [v]  Estadisticas uso    Metricas de uso...                |
|  [ ]  Informe errores     Errores registrados...            |
|  [ ]  Consumo interfaces  Operaciones IN/OUT...             |
+-------------------------------------------------------------+
|  Mostrando 1 a 5 de 8    [<] [1] [2] [>]   Pag: [5 v]     | <- Paginacion
+-------------------------------------------------------------+
|  2 seleccionados              [Cancelar]  [Aceptar]         | <- Footer
+-------------------------------------------------------------+
```

### Inputs

| Propiedad          | Tipo      | Defecto            | Descripcion                                    |
|--------------------|-----------|--------------------|------------------------------------------------|
| `title`            | `string`  | `''`               | Titulo en el header (uppercase, bold)          |
| `showAdd`          | `boolean` | `true`             | Muestra el boton "+"                           |
| `showRemove`       | `boolean` | `true`             | Muestra los botones "x" en cada item           |
| `filterPlaceholder`| `string`  | `''`               | Placeholder del filtro (fallback a i18n)       |
| `ariaLabel`        | `string`  | `''`               | Label de accesibilidad de la lista             |
| `testId`           | `string`  | `'report-selected-list'`| Prefijo para `data-testid`                    |

### ControlValueAccessor

- **Valor**: `number[]` — array de IDs de items seleccionados.
- Compatible con `ngModel`, `formControlName` y `formControl`.
- Soporta `setDisabledState` (opacidad reducida, sin interaccion).

### Estilos del header

| Elemento      | Estilo                                                            |
|---------------|-------------------------------------------------------------------|
| Titulo        | `font-size: var(--tp-font-size-sm)`, `font-weight: bold`, `uppercase`, `letter-spacing: 0.025em` |
| Badge         | `badge bg-secondary-subtle text-secondary`, `font-size: 0.75rem` |
| Filtro        | `form-control form-control-sm`, ancho `8rem` (expandible a `12rem` en focus) |
| Boton +       | `btn btn-outline-primary`, `font-size: 0.7rem`, `padding: 0.2rem 0.5rem` |

### Estilos de la lista

| Elemento      | Estilo                                                            |
|---------------|-------------------------------------------------------------------|
| Contenedor    | `border-radius: var(--tp-border-radius)`, border, `font-size: 0.8rem` |
| Items         | `list-group-item`, `py-1 px-3`, flex con justify-between         |
| Boton remove  | `btn-close`, `font-size: 0.5rem`                                 |
| Estado vacio  | Centrado, `font-size: 0.75rem`, `text-muted`                     |

### Modal de seleccion

El modal sigue el patron estandar de Bootstrap:

| Aspecto           | Especificacion                                                  |
|-------------------|-----------------------------------------------------------------|
| Tamano            | `modal-lg`, `modal-dialog-centered`                             |
| Busqueda          | `input-group input-group-sm` con icono `bi-search`              |
| Tabla             | `table table-hover tp-table`, columnas: checkbox, nombre, descripcion |
| Checkbox header   | Select-all de la pagina actual                                  |
| Fila seleccionada | Clase `table-active`, click en fila togglea checkbox            |
| Paginacion        | Identica a `tp-data-table`: chevrons, max 5 paginas visibles, selector de page-size (5/10/20) |
| Counter           | `"Mostrando X a Y de Z"` usando `common.pagination.showing`    |
| Footer            | Counter de seleccionados + Cancelar + Aceptar                   |

### Paginacion

Paginación (lista y modal) idéntica a [`tp-data-table`](#paginacion-integrada), con selector de page-size de opciones 5, 10, 20.

### Estados

Sigue el [comportamiento estándar de componentes de datos](#comportamiento-comun-de-componentes-de-datos), con estos textos y estados específicos:

| Estado    | Comportamiento                                                     |
|-----------|--------------------------------------------------------------------|
| Carga     | Spinner centrado con texto "Cargando informes..."                  |
| Vacio     | Mensaje centrado: "No hay informes asignados" / "No se encontraron informes con ese filtro" |
| Disabled  | Opacidad 0.6, `pointer-events: none`, inputs y botones deshabilitados |
| Modal vacio | Mensaje en tabla: "No hay informes disponibles"                  |

### Accesibilidad

Además de las reglas comunes, el modal usa `role="dialog"`, `aria-modal="true"` y `aria-labelledby`; el filtro y los botones add/remove llevan `aria-label` (el de remove incluye el nombre del item) y los checkboxes un `aria-label` individual.

### Claves de traduccion (i18n)

El componente usa las siguientes claves bajo el namespace `selected-reports`:

```json
{
  "selected-reports": {
    "count": "Total",
    "filter": { "placeholder": "Filtrar...", "aria": "Filtrar informes seleccionados" },
    "add": { "aria": "Anadir informe" },
    "remove": { "aria": "Eliminar informe" },
    "loading": "Cargando informes...",
    "empty": { "filtered": "No se encontraron informes con ese filtro", "none": "No hay informes asignados" },
    "modal": {
      "title": "Seleccionar informes",
      "search": "Buscar informe...",
      "selectAll": "Seleccionar todos",
      "selectReport": "Seleccionar informe",
      "columnName": "Nombre",
      "columnDescription": "Descripcion",
      "noData": "No hay informes disponibles",
      "paginationLabel": "Paginacion de informes",
      "selected": "seleccionados",
      "accept": "Aceptar"
    }
  }
}
```

Ademas reutiliza: `common.pagination.showing`, `common.pagination.previous`, `common.pagination.next`, `common.pagination.pageSize`, `button.cancel`, `button.close`.

### Ejemplo de uso

```html
<tp-report-selected-list
  [ngModel]="formUser().reportIds"
  (ngModelChange)="updateFormField('reportIds', $event)"
  name="reportIds"
  [title]="'users.form.sectionReports' | translate"
  testId="user-reports">
</tp-report-selected-list>
```

### Variante: `tp-action-selected`

Componente que gestiona la asignacion de acciones de seguridad a un perfil. Diferencias respecto a `tp-report-selected-list`:

- **Paginacion client-side**: Carga todas las acciones via `ProfileService.findAllActions()` en `ngOnInit` y pagina/filtra en memoria.
- **Columnas del modal**: checkbox | codigo | tipo (badge coloreado) | nombre.
- **Items seleccionados**: Muestran badge de tipo (READ/WRITE/EXECUTE) + `code — name`.
- **Badges de tipo**: `READ` → `bg-info-subtle text-info`, `WRITE` → `bg-warning-subtle text-warning`, `EXECUTE` → `bg-success-subtle text-success`.
- **Namespace i18n**: `action-selected.*`.
- **testId default**: `'action-selected'`.

Ejemplo de uso (en formulario de perfiles):

```html
<tp-action-selected
  [ngModel]="selectedActionIds()"
  (ngModelChange)="selectedActionIds.set($event)"
  name="actionIds"
  [title]="'profiles.form.sectionActions' | translate"
  testId="profile-actions">
</tp-action-selected>
```

### Crear un nuevo componente con este patron

Para crear un componente similar (e.g. `tp-selected-profiles`):

1. Copiar la estructura de `features/reports/components/report-selected-list/`.
2. Renombrar ficheros y clases (e.g. `TpSelectedProfilesComponent`).
3. Cambiar el servicio inyectado y el metodo de carga por el servicio correspondiente.
4. Ajustar el modelo de datos (debe tener al menos `id: number` y `name: string`; opcionalmente `description`).
5. Crear las claves de traduccion bajo un nuevo namespace (e.g. `selected-profiles`).
6. El selector sera `tp-selected-profiles`, el testId default `'selected-profiles'`.
7. El valor del formulario siempre es `number[]` (array de IDs).
8. Mantener la misma estetica (header, boton `btn-outline-primary`, lista `list-group-flush`, modal `modal-lg` con tabla paginada).
9. Decidir si la paginacion es server-side (como reports) o client-side (como actions, cuando el dataset es pequeno).

---

## Selector de Perfil (`tp-profile-select`)

Selector desplegable de un unico perfil de seguridad, implementado como `ControlValueAccessor` para integrarse directamente con formularios (template-driven y reactive). Encapsula el `<select>` de perfiles que antes se duplicaba en el filtro del listado de usuarios y en el formulario de usuario.

**Selector:** `<tp-profile-select>`

**Ubicacion:** `shared/components/profile-select/`

### Concepto

El componente:

1. **Carga internamente la lista de perfiles** desde `UserService.getProfiles()` en `ngOnInit` (no depende del padre para obtener los datos).
2. Renderiza un `<select class="form-select form-select-sm">` con una opcion de placeholder configurable y una opcion por cada perfil.
3. Como `ControlValueAccessor`, escribe el **ID del perfil seleccionado** (`number | null`) como valor del formulario.

Soporta dos estilos de opcion vacia mediante inputs, para cubrir sus dos usos:

- **Formulario** (perfil obligatorio): placeholder deshabilitado y no seleccionable (`placeholderSelectable=false`, `required=true`).
- **Filtro** (opcion "todos"): opcion vacia seleccionable que representa "sin filtro" (`placeholderSelectable=true`).

### Inputs

| Propiedad               | Tipo      | Defecto           | Descripcion                                                      |
|-------------------------|-----------|-------------------|------------------------------------------------------------------|
| `placeholderKey`        | `string`  | `''`              | Clave i18n de la opcion vacia/placeholder                        |
| `placeholderSelectable` | `boolean` | `false`           | Si la opcion vacia es seleccionable (`true` en filtros, `false` en formularios) |
| `required`              | `boolean` | `false`           | Anade el atributo `required` al `<select>`                       |
| `name`                  | `string`  | `'profileId'`     | Atributo `name` del `<select>` (necesario dentro de forms template-driven) |
| `ariaLabelKey`          | `string`  | `''`              | Clave i18n para el `aria-label` del `<select>`                   |
| `testId`                | `string`  | `'profile-select'`| Valor de `data-testid` del `<select>`                            |

### ControlValueAccessor

- **Valor**: `number | null` — ID del perfil seleccionado (`null` cuando no hay seleccion o se elige la opcion vacia).
- Compatible con `ngModel`, `formControlName` y `formControl`.
- Soporta `setDisabledState` (deshabilita el `<select>`).

### Accesibilidad

- `aria-label` configurable via `ariaLabelKey` (traducido).
- Atributo `required` reflejado en el `<select>` cuando `required=true`.

### Nota sobre el modo solo lectura (view)

El componente cubre los modos editables (crear/filtrar/editar). En el [formulario unificado](#formulario-unificado-create--edit--view) en modo `view`, el perfil se muestra como `<input readonly disabled>` con el nombre textual del perfil, siguiendo el patron general de "select → input readonly" descrito mas abajo; en ese caso no se usa `tp-profile-select`.

### Ejemplo de uso (formulario, perfil obligatorio)

```html
<tp-profile-select
  [ngModel]="formUser().profileId"
  (ngModelChange)="updateField('profileId', $event)"
  name="profileId"
  [required]="true"
  placeholderKey="users.form.selectProfile"
  ariaLabelKey="users.fields.profile"
  testId="select-profile">
</tp-profile-select>
```

### Ejemplo de uso (filtro, opcion "todos")

```html
<tp-profile-select
  [(ngModel)]="filterProfileId"
  name="filterProfile"
  placeholderKey="users.filters.allProfiles"
  [placeholderSelectable]="true"
  ariaLabelKey="users.fields.profile"
  testId="filter-profile">
</tp-profile-select>
```

### Claves de traduccion (i18n)

Reutiliza claves existentes del namespace `users`, no define namespace propio:

- `users.form.selectProfile` — placeholder del formulario ("Seleccione un perfil...").
- `users.filters.allProfiles` — opcion "todos" del filtro ("Todos los perfiles").
- `users.fields.profile` — texto del `aria-label`.

---

## Boton de Detalle (`tp-detail-button`)

Boton de accion "Detalle" reutilizable para las barras de herramientas de los listados (usuarios, perfiles, acciones, parametros, auditoria, nodos del cluster, monitor de interfaces). Unifica el boton primario con icono de ojo que se deshabilita cuando no hay fila seleccionada y emite un evento `detail` al pulsarlo.

**Selector:** `<tp-detail-button>`

**Ubicacion:** `shared/components/detail-button/`

### Concepto

El componente encapsula el patron comun del boton de detalle de la barra de acciones:

1. Renderiza un `<button class="btn btn-primary btn-sm">` con el icono `bi-eye` y la etiqueta traducida.
2. Se deshabilita cuando `disabled=true` (tipicamente cuando no hay fila seleccionada en el listado).
3. Emite el evento `detail` al hacer clic (no emite si esta deshabilitado).

No depende de ningun servicio ni conoce el dominio: es un boton generico de presentacion configurable por inputs.

### Inputs

| Propiedad   | Tipo      | Defecto         | Descripcion                                               |
|-------------|-----------|-----------------|-----------------------------------------------------------|
| `disabled`  | `boolean` | `false`         | Deshabilita el boton (tipicamente sin fila seleccionada)  |
| `labelKey`  | `string`  | `'common.detail'` | Clave i18n de la etiqueta del boton                     |
| `testId`    | `string`  | `'btn-detail'`  | Valor de `data-testid` del boton                          |

### Outputs

| Evento     | Tipo            | Descripcion                              |
|------------|-----------------|------------------------------------------|
| `(detail)` | `output<void>`  | Emitido al pulsar el boton (si no esta deshabilitado) |

### Accesibilidad

- El atributo `disabled` del `<button>` refleja el input `disabled`; un boton deshabilitado no recibe foco ni emite eventos.
- El icono `bi-eye` es decorativo (`aria-hidden="true"`); el texto accesible proviene de la etiqueta traducida.

### Ejemplo de uso

```html
<tp-detail-button
  [disabled]="!selectedItem()"
  (detail)="viewDetail(selectedItem()!)"
  testId="users-view-detail">
</tp-detail-button>
```

### Claves de traduccion (i18n)

- `common.detail` — etiqueta por defecto del boton ("Detalle"). Se puede sobrescribir con `labelKey`.

---

## Botones de Accion (`tp-edit-button`, `tp-create-button`, `tp-delete-button`, `tp-filter-button`, `tp-clear-button`, `tp-export-button`, `tp-execute-button`)

Familia de botones de accion reutilizables, complementaria a `tp-detail-button`. Unifica en un unico componente cada boton que se repetia en los listados y en las cabeceras de los formularios, de modo que icono, estilo, etiqueta traducida y `data-testid` sean homogeneos en todas las pantallas.

**Ubicacion:** `shared/components/<nombre>-button/` (cada carpeta contiene `.component.ts`, `.component.spec.ts`, `.component.stories.ts` e `index.ts`).

### Concepto

Todos los botones comparten el mismo patron:

1. Renderizan un unico `<button class="btn btn-sm ...">` con un icono Bootstrap Icons decorativo (`aria-hidden="true"`) y la etiqueta traducida.
2. Aceptan los inputs `disabled`, `labelKey` y `testId`, con valores por defecto propios de cada boton.
3. Emiten un evento al hacer clic (no emiten si estan deshabilitados).
4. No dependen de ningun servicio ni conocen el dominio: son componentes de presentacion.

### Catalogo

| Selector             | Icono              | Estilo                 | Evento      | Etiqueta por defecto (`labelKey`) | `testId` por defecto | Uso tipico                                       |
|----------------------|--------------------|------------------------|-------------|-----------------------------------|----------------------|--------------------------------------------------|
| `tp-create-button`   | `bi-plus-lg`       | `btn-primary`          | `(create)`  | `button.create`                   | `btn-create`         | Barra de acciones del listado                    |
| `tp-edit-button`     | `bi-pencil`        | `outline-secondary` o `primary` (input `variant`) | `(edit)` | `button.edit` | `btn-edit` | Listado (con fila seleccionada) y cabecera del formulario en modo vista |
| `tp-delete-button`   | `bi-trash`         | `btn-danger`           | `(delete)`  | `button.delete`                   | `btn-delete`         | Listado (con fila seleccionada) y cabecera del formulario en modo vista |
| `tp-filter-button`   | `bi-search`        | `btn-primary`          | `(filter)`  | `button.filter`                   | `btn-filter-search`  | Formulario de filtros del listado                |
| `tp-clear-button`    | `bi-x-circle`      | `btn-outline-secondary`| `(clear)`   | `button.clear`                    | `btn-filter-clear`   | Formulario de filtros del listado                |
| `tp-export-button`   | `bi-download`      | `btn-outline-secondary`| `(export)`  | `button.export`                   | `btn-export`         | Barra de acciones del listado (exportacion CSV)  |
| `tp-execute-button`  | `bi-play-fill`     | `btn-primary`          | `(execute)` | `button.execute`                  | `btn-execute`        | Ejecucion de informes                            |

### Inputs comunes

| Propiedad  | Tipo      | Descripcion                                                     |
|------------|-----------|-----------------------------------------------------------------|
| `disabled` | `boolean` | Deshabilita el boton (defecto `false`); tipicamente sin fila seleccionada |
| `labelKey` | `string`  | Clave i18n de la etiqueta (ver tabla del catalogo)              |
| `testId`   | `string`  | Valor de `data-testid` del boton (ver tabla del catalogo)       |

### Inputs especificos

| Componente           | Propiedad     | Tipo                                  | Defecto               | Descripcion                                                                 |
|----------------------|---------------|---------------------------------------|-----------------------|-----------------------------------------------------------------------------|
| `tp-edit-button`     | `variant`     | `'outline-secondary' \| 'primary'`    | `'outline-secondary'` | `outline-secondary` en listados; `primary` en la cabecera de los formularios |
| `tp-filter-button`   | `type`        | `'submit' \| 'button'`                | `'submit'`            | Con `submit` dispara el `(ngSubmit)` del formulario que lo contiene         |
| `tp-execute-button`  | `type`        | `'submit' \| 'button'`                | `'submit'`            | Igual que en `tp-filter-button`                                             |
| `tp-export-button`   | `labelSuffix` | `string`                              | `''`                  | Texto literal anadido a la etiqueta traducida (p. ej. `" CSV"`)             |

### Notas de uso

- **Posicionamiento:** al ser componentes, las clases de layout se aplican sobre el elemento host, no sobre el `<button>` interno. Ejemplo: `<tp-export-button class="ms-auto" ... />` para alinear el boton a la derecha de la barra.
- **Formularios de filtros:** `tp-filter-button` es `submit` por defecto, por lo que basta con que el formulario tenga `(ngSubmit)`. Solo se usa `type="button"` junto con `(filter)` cuando no hay `<form>` (p. ej. el monitor de interfaces).
- **Formularios en modo vista:** `tp-edit-button` se usa con `variant="primary"` para conservar el estilo de la cabecera.
- **Pruebas E2E:** cada pantalla mantiene su propio `testId` (por ejemplo `user-form-btn-edit` o `audit-export-csv`), por lo que los selectores existentes no cambian.

### Accesibilidad

- El atributo `disabled` del `<button>` refleja el input `disabled`; un boton deshabilitado no recibe foco ni emite eventos.
- Los iconos son decorativos (`aria-hidden="true"`); el texto accesible proviene de la etiqueta traducida.

### Ejemplos de uso

```html
<!-- Barra de acciones del listado -->
<div class="tp-toolbar d-flex gap-2 mb-3">
  <tp-create-button testId="btn-create" (create)="showCreateForm()" />
  <tp-edit-button [disabled]="!selectedRow()" testId="btn-edit" (edit)="editSelected()" />
  <tp-delete-button [disabled]="!selectedRow()" testId="btn-delete" (delete)="deleteSelected()" />
  <tp-export-button class="ms-auto" testId="btn-export" (export)="exportCsv()" />
</div>

<!-- Formulario de filtros -->
<form (ngSubmit)="applyFilters()">
  <tp-filter-button testId="btn-filter-search" />
  <tp-clear-button testId="btn-filter-clear" (clear)="clearFilters()" />
</form>

<!-- Cabecera de formulario en modo vista -->
<tp-edit-button variant="primary" testId="user-form-btn-edit" (edit)="onEdit()" />

<!-- Ejecucion de un informe -->
<tp-execute-button [disabled]="isExecuting()" testId="report-execute-btn" />
```

### Claves de traduccion (i18n)

Definidas en el namespace `button` de `assets/i18n/en.json` y `es.json`:

- `button.create`, `button.edit`, `button.delete`, `button.filter`, `button.export` — etiquetas existentes.
- `button.clear` ("Limpiar") y `button.execute` ("Ejecutar") — anadidas con esta familia de componentes.
- `button.search` — etiqueta alternativa que usa `tp-filter-button` en el monitor de interfaces (`labelKey="button.search"`).

---

## Selector de Interfaz (`tp-interface-select`)

Selector desplegable de una unica interfaz, implementado como `ControlValueAccessor`. Es el equivalente a `tp-profile-select` para el dominio de interfaces: encapsula el `<select>` de interfaces del filtro del monitor. A diferencia de los componentes de `shared/`, vive en la feature de interfaces porque esta ligado a su dominio.

**Selector:** `<tp-interface-select>`

**Ubicacion:** `features/interfaces/components/interface-select/` (componente de feature, no `shared/`)

### Concepto

El componente:

1. **Carga internamente la lista de interfaces** desde `InterfaceService.findAllConfigurations()` en `ngOnInit` (no depende del padre para obtener los datos). El servicio mapea la entidad backend `Interface` a `InterfaceDTO` via el `InterfaceService` de Java.
2. Renderiza un `<select class="form-select form-select-sm">` con una opcion de placeholder configurable y una opcion por cada interfaz, mostrando su nombre.
3. Como `ControlValueAccessor`, escribe el **nombre de la interfaz seleccionada** (`string`, o `''` cuando no hay seleccion) como valor del formulario.

> **Decision de diseno:** el valor es el **nombre** de la interfaz, no su `id`. Los registros de operacion (`InterfaceLog`) se correlacionan con su interfaz por nombre (`interfaceName`), que es el campo por el que filtra el backend del monitor (con igualdad exacta). Usar el nombre evita el desajuste `id`/`name` entre el combo y el criterio de busqueda.

Al igual que `tp-profile-select`, soporta dos estilos de opcion vacia mediante inputs:

- **Filtro** (opcion "todas"): opcion vacia seleccionable que representa "sin filtro" (`placeholderSelectable=true`).
- **Formulario** (interfaz obligatoria): placeholder deshabilitado y no seleccionable (`placeholderSelectable=false`, `required=true`).

### Inputs

| Propiedad               | Tipo      | Defecto             | Descripcion                                                      |
|-------------------------|-----------|---------------------|------------------------------------------------------------------|
| `placeholderKey`        | `string`  | `''`                | Clave i18n de la opcion vacia/placeholder                        |
| `placeholderSelectable` | `boolean` | `false`             | Si la opcion vacia es seleccionable (`true` en filtros, `false` en formularios) |
| `required`              | `boolean` | `false`             | Anade el atributo `required` al `<select>`                       |
| `name`                  | `string`  | `'interfaceName'`   | Atributo `name` del `<select>` (necesario dentro de forms template-driven) |
| `ariaLabelKey`          | `string`  | `''`                | Clave i18n para el `aria-label` del `<select>`                   |
| `testId`                | `string`  | `'interface-select'`| Valor de `data-testid` del `<select>`                            |

### ControlValueAccessor

- **Valor**: `string` — nombre de la interfaz seleccionada (`''` cuando no hay seleccion o se elige la opcion vacia).
- Compatible con `ngModel`, `formControlName` y `formControl`.
- Soporta `setDisabledState` (deshabilita el `<select>`).

### Accesibilidad

- `aria-label` configurable via `ariaLabelKey` (traducido).
- Atributo `required` reflejado en el `<select>` cuando `required=true`.

### Ejemplo de uso (filtro, opcion "todas")

```html
<tp-interface-select
  [ngModel]="filterInterfaceName()"
  (ngModelChange)="filterInterfaceName.set($event)"
  name="filterInterface"
  [placeholderSelectable]="true"
  placeholderKey="interfaces.interfaceList.filters.allInterfaces"
  ariaLabelKey="interfaces.interfaceList.fields.interfaceName"
  testId="interface-list-filter-interface">
</tp-interface-select>
```

### Claves de traduccion (i18n)

Reutiliza claves existentes del namespace `interfaces`, no define namespace propio:

- `interfaces.interfaceList.filters.allInterfaces` — opcion "todas" del filtro ("Todas las interfaces").
- `interfaces.interfaceList.fields.interfaceName` — texto del `aria-label`.

---

## Tabla de Propiedades (`tp-property-table`)

Tabla de solo lectura de pares clave-valor, ordenada por clave y con un filtro de texto propio. Se usa en el detalle de nodos del cluster para las propiedades de la JVM y las variables de entorno (dos instancias independientes). Es un componente `standalone` con `OnPush`.

**Selector:** `<tp-property-table>`

**Ubicacion:** `shared/components/property-table/`

### Inputs

| Propiedad     | Tipo                                              | Defecto | Descripcion                                                                                   |
|---------------|---------------------------------------------------|---------|-----------------------------------------------------------------------------------------------|
| `properties`  | `Record<string, string> \| null \| undefined`     | —       | Mapa clave-valor a mostrar (obligatorio). Nulo, indefinido o vacio se trata como sin datos    |
| `heading`     | `string`                                          | —       | Clave i18n del titulo de la seccion (obligatorio)                                             |
| `filterLabel` | `string`                                          | —       | Clave i18n de la etiqueta del campo de filtro (obligatorio)                                   |
| `testId`      | `string`                                          | —       | Prefijo de los `data-testid` y de los `id` del componente (obligatorio)                       |

El componente no tiene outputs. El texto del filtro es un estado interno (`filter`), por lo que cada instancia filtra de forma independiente.

### Funciones puras (`property-table.util.ts`)

| Funcion                          | Descripcion                                                                                                  |
|----------------------------------|--------------------------------------------------------------------------------------------------------------|
| `PropertyRow`                    | Interfaz `{ key: string; value: string }`                                                                    |
| `toSortedRows(props)`            | Convierte el mapa en filas ordenadas por clave sin distinguir mayusculas; nulo o indefinido devuelve `[]`     |
| `filterRows(rows, text)`         | Conserva las filas cuya clave o valor contiene el texto sin distinguir mayusculas; texto vacio devuelve todas |

### Estados

| Estado                 | Condicion                                          | Comportamiento                                                                                  |
|------------------------|----------------------------------------------------|-------------------------------------------------------------------------------------------------|
| Sin propiedades        | `properties` nulo, indefinido o vacio              | Solo muestra el mensaje `cluster.nodes.form.noProperties`; no hay filtro ni tabla               |
| Con datos              | Hay filas y el filtro esta vacio o coincide        | Muestra el filtro y la tabla con cabeceras Clave y Valor                                        |
| Sin coincidencias      | Hay propiedades pero el filtro no coincide con ninguna | Mantiene el filtro con su texto y muestra `cluster.nodes.form.noMatches` en lugar de la tabla |

### `data-testid` e `id`

Todos se derivan de `testId` (ejemplo con `node-form-jvm`):

| Elemento                         | `data-testid`                | `id`                    |
|----------------------------------|------------------------------|-------------------------|
| Seccion (`<section>`)            | `node-form-jvm-section`      | —                       |
| Titulo (`<h6>`)                  | —                            | `node-form-jvm-heading` |
| Campo de filtro                  | `node-form-jvm-filter`       | `node-form-jvm-filter`  |
| Tabla                            | `node-form-jvm-table`        | —                       |
| Fila de la tabla                 | `node-form-jvm-row`          | —                       |
| Mensaje de sin coincidencias     | `node-form-jvm-no-matches`   | —                       |
| Mensaje de sin propiedades       | `node-form-jvm-empty`        | —                       |

### Accesibilidad

- La seccion se asocia a su titulo con `aria-labelledby` apuntando a `<testId>-heading`.
- El campo de filtro tiene un `<label>` asociado mediante `for` a `<testId>-filter`.
- La tabla usa `<th scope="col">` en las cabeceras y un `<caption>` oculto visualmente (`visually-hidden`) con el titulo.
- El mensaje de sin coincidencias usa `role="status"` para que se anuncie a los lectores de pantalla.
- Los valores largos usan `text-break` para evitar desbordes en pantallas estrechas.

### Ejemplo de uso

```html
<tp-property-table
  [properties]="detail()?.jvmProperties"
  heading="cluster.nodes.form.sectionJvm"
  filterLabel="cluster.nodes.form.filterLabelJvm"
  testId="node-form-jvm" />
```

### Claves de traduccion (i18n)

Reutiliza las claves del namespace `cluster.nodes.form`: `filterPlaceholder`, `columnKey`, `columnValue`, `noMatches` y `noProperties`. El titulo y la etiqueta del filtro los aporta el consumidor.

---

## Entity Filter (`tp-entity-filter`)

| Propiedad    | Tipo                             | Defecto | Descripcion                              |
|--------------|----------------------------------|---------|------------------------------------------|
| `columns`    | `Array<ColumnDef>`               | `[]`    | Columnas a mostrar en la tabla           |
| `items`      | `Array<T>`                       | `[]`    | Elementos seleccionados                  |
| `searchFn`   | `(params) => Observable<Page<T>>` | —      | Funcion de busqueda para el modal        |
| `pageSize`   | `number`                         | `10`    | Elementos por pagina                     |

**Eventos:**
- `(itemsChange)`: Emitido al modificar la lista de seleccionados.

**Comportamiento:**
- Incluye toolbar con botones: Anadir Todos, Anadir, Borrar, Borrar Todos.
- Abre modales para seleccion (listado) y carga masiva (textarea).
- Ver patron completo en [design-system.md](design-system.md#filtro-por-entidad-lista-de-seleccion).

---

## Formulario Unificado (Create / Edit / View)

Patron de componente de formulario que unifica las vistas de creacion, edicion y detalle (solo lectura) en un unico componente. Evita duplicacion de codigo entre componentes `*-form` y `*-detail`.

**Selector:** `<app-entity-form>` (por entidad, e.g. `<app-user-form>`)

**Ubicacion:** Dentro del directorio de cada feature (e.g. `features/security/pages/user-form/`)

### Modos

| Modo     | Descripcion                                    | Campos          | Botones                    |
|----------|------------------------------------------------|-----------------|----------------------------|
| `create` | Formulario vacio para crear una entidad        | Editables       | Save, Cancel               |
| `edit`   | Formulario precargado para editar una entidad  | Editables (algunos readonly, e.g. username) | Save, Cancel |
| `view`   | Vista de solo lectura con layout de formulario | Todos readonly + disabled | Edit, Delete, Back |

### Estilo visual en modo `view`

Los campos no editables usan `readonly` + `disabled` simultaneamente:

```html
<input type="text"
       class="form-control form-control-sm"
       [value]="..."
       readonly
       disabled
       [attr.aria-label]="...">
```

Esto aplica el fondo gris de Bootstrap (`var(--bs-secondary-bg)`) que senaliza claramente que el campo no es editable. Es el mismo patron usado en el campo `code` de `action-form`.

### Campos especiales en modo `view`

| Campo         | Comportamiento                                                        |
|---------------|-----------------------------------------------------------------------|
| Password      | Se muestra como texto enmascarado (`••••••••`), `readonly disabled`  |
| Select        | Se sustituye por `<input readonly disabled>` con el valor textual    |
| Campos audit  | Solo visibles en modo view (createdAt, lastModifiedAt, lastAccess)   |
| CVA (tp-selected-*) | `disabled=true`, `showAdd=false`, `showRemove=false`           |

### Indicadores y validacion

- Los indicadores de campo obligatorio (`*`) no se muestran en modo view.
- Las validaciones (`required`, etc.) se desactivan condicionalmente.

### Accesibilidad

- Todos los campos readonly mantienen `[attr.aria-label]` con la traduccion del nombre del campo.
- Los botones de accion (Edit, Delete) solo se muestran si el usuario tiene permisos (`canWrite`).
- Los iconos decorativos incluyen `aria-hidden="true"`.

### Ejemplo de implementacion

Referencia: `UserFormComponent` en `features/security/pages/user-form/`.

---

# Reglas de Uso

1. **No duplicar**: Antes de crear un componente nuevo, verificar si ya existe uno en `shared/components/` que cubra la necesidad.
2. **No extender con logica de negocio**: Los componentes de `shared/` son genericos. Si se necesita comportamiento especifico de dominio, crear un componente wrapper en el `feature/` correspondiente.
3. **Responsabilidad unica**: Cada componente resuelve un unico problema de interfaz. Si un componente crece en complejidad, descomponerlo en componentes mas pequenos.
4. **Inputs tipados**: Usar interfaces o tipos estrictos para los `@Input()`. Evitar `any`.
5. **Documentar variantes**: Si un componente soporta multiples variantes visuales, documentarlas en su propio README o en este fichero.
6. **Testing obligatorio**: Todo componente reutilizable debe incluir tests unitarios con Angular Testing Library.

---

# Documentacion relacionada

- [design-system.md](design-system.md) — Tokens, catalogo y patrones de pantalla.
- [layout.md](layout.md) — Estructura visual de la aplicacion.
- [navigation.md](navigation.md) — Sistema de navegacion.
- [internacionalizacion.md](internacionalizacion.md) — Sistema de traduccion.
- [angular.md](../../04-development/coding-guidelines/angular.md) — Reglas de codificacion Angular.
