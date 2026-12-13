# Filtros de listados (búsqueda automática)

Patrón técnico de referencia para la **barra de filtros** de las pantallas de listado del frontend. Define cómo se comportan los filtros, cómo se implementan sobre signals y cómo deben esperar los tests E2E para no volverse inestables.

Este patrón es la fuente única de verdad para los filtros de cualquier listado nuevo. La tabla, la paginación y los estados visuales se documentan en [components.md](components.md) (`tp-data-table`); este documento cubre solo la **barra de filtros** que vive en el componente de pantalla, por encima de la tabla.

---

## 1. Comportamiento esperado

- **La búsqueda se aplica automáticamente** a medida que el usuario rellena o cambia cualquier filtro. No es necesario pulsar un botón para que la tabla se actualice.
- El botón **Buscar** y el botón **Limpiar** se mantienen visibles por coherencia y accesibilidad. *Buscar* queda como acción redundante (dispara la misma consulta); *Limpiar* restablece todos los filtros a su valor por defecto.
- La búsqueda automática usa **debounce** para no lanzar una petición por cada pulsación de tecla.
- Al cambiar un filtro, la paginación se **reinicia a la página 0**.
- Si una pantalla tiene **validaciones de filtro** (p. ej. rango de fechas), la búsqueda automática las respeta: no se lanza la consulta mientras los filtros no sean válidos.

La pantalla de referencia histórica de este comportamiento es el listado de nodos del cluster (`node-list`), que filtra en cliente. El resto de listados server-side se han alineado a la misma experiencia mediante debounce.

---

## 2. Dos modos de filtrado

El modo depende de cómo se obtienen los datos del listado. **No** se mezclan.

| Modo | Cuándo se usa | Cómo reacciona al filtro |
|------|---------------|--------------------------|
| **Client-side** | El listado carga todos los registros de una vez (volumen pequeño y acotado). | Un `computed` filtra el array en memoria. Reacciona de forma inmediata, sin red ni debounce. |
| **Server-side** | El listado está paginado en el backend (`findByCriteria` con `page`, `size`, `sort`). | Al cambiar un filtro se dispara una recarga paginada, con **debounce** para agrupar pulsaciones. |

### 2.1. Client-side

Los signals de filtro alimentan un `computed` que deriva la lista visible. No hay suscripción ni debounce: el cambio del signal reevalúa el `computed` y la tabla se repinta.

```typescript
readonly filterHostname = signal('');
readonly filterStatus = signal('');

readonly filteredNodes = computed(() => {
  let nodes = this.allNodes();
  const hostname = this.filterHostname().trim().toLowerCase();
  if (hostname) {
    nodes = nodes.filter((n) => n.hostname.toLowerCase().includes(hostname));
  }
  if (this.filterStatus()) {
    nodes = nodes.filter((n) => n.status === this.filterStatus());
  }
  return nodes;
});
```

### 2.2. Server-side

Los signals de filtro se agrupan en un `computed` y se observan con `toObservable` + `debounceTime` + `distinctUntilChanged`. La suscripción llama al método que aplica filtros y recarga desde el backend.

```typescript
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged, skip } from 'rxjs';

// 1) Filtros como signals
readonly filterCode = signal('');
readonly filterType = signal<ParameterType | ''>('');

// 2) Snapshot agrupado de los filtros activos
private readonly filterState = computed(() => ({
  code: this.filterCode(),
  type: this.filterType(),
}));

constructor() {
  // 3) Carga inicial (si no se hace en ngOnInit)
  this.loadParameters();

  // 4) Búsqueda automática con debounce
  toObservable(this.filterState)
    .pipe(
      skip(1),               // ignora la emisión inicial: la carga inicial ya se hizo
      debounceTime(300),     // agrupa pulsaciones (300 ms)
      distinctUntilChanged((a, b) => a.code === b.code && a.type === b.type),
      takeUntilDestroyed(),  // limpieza automática de la suscripción
    )
    .subscribe(() => this.applyFilters());
}

applyFilters(): void {
  this.currentPage.set(0);   // reinicia la paginación
  this.loadParameters();     // recarga paginada desde el backend
}
```

#### Reglas del patrón server-side

- **`skip(1)` es obligatorio**: `toObservable` emite el estado inicial de los filtros; sin `skip(1)` se dispararía una recarga duplicada justo después de la carga inicial.
- **`debounceTime(300)`**: 300 ms es el valor estándar del proyecto (coincide con el debounce del autocomplete, ver [components.md](components.md)).
- **`distinctUntilChanged`** compara campo a campo para no recargar cuando el valor efectivo no cambia.
- **`takeUntilDestroyed()`** debe invocarse en el **constructor** (contexto de inyección); por eso la suscripción se crea ahí, no en `ngOnInit`.
- Si existe validación de filtros, `applyFilters()` corta antes de la petición. Ejemplo con rango de fechas:

```typescript
readonly hasInvalidDateRange = computed(
  () => !!this.filterDateFrom() && !!this.filterDateTo() && this.filterDateFrom() > this.filterDateTo(),
);

applyFilters(): void {
  if (this.hasInvalidDateRange()) {
    return; // no se consulta con un rango inválido
  }
  this.currentPage.set(0);
  this.loadLogs();
}
```

---

## 3. Enlace en la plantilla

Los filtros se enlazan a los signals con el patrón `[ngModel]` + `(ngModelChange)` (no `[(ngModel)]` sobre propiedades planas), para que el `computed` reaccione.

```html
<div class="tp-filter-bar">
  <form class="row g-3 align-items-end" (ngSubmit)="applyFilters()" data-testid="parameters-filter-form">
    <div class="col-md-4">
      <label for="filterCode" class="form-label">{{ 'parameters.fields.code' | translate }}</label>
      <input id="filterCode" type="text" class="form-control form-control-sm"
             [ngModel]="filterCode()" (ngModelChange)="filterCode.set($event)" name="filterCode"
             data-testid="filter-code">
    </div>
    <div class="col-12 d-flex justify-content-end gap-2 mt-2">
      <button type="submit" class="btn btn-primary btn-sm" data-testid="btn-filter-search">
        {{ 'button.filter' | translate }}
      </button>
      <button type="button" class="btn btn-outline-secondary btn-sm" (click)="clearFilters()" data-testid="btn-filter-clear">
        {{ 'parameters.filters.clear' | translate }}
      </button>
    </div>
  </form>
</div>
```

El contenedor usa la clase `tp-filter-bar` (ver [layout.md](layout.md), plantilla *List Screen*).

---

## 4. Identificadores para pruebas (`data-testid`)

| Elemento | Convención |
|----------|------------|
| Formulario de filtros | `<entidad>-filter-form` |
| Campo de filtro | `filter-<campo>` o `<entidad>-filter-<campo>` |
| Botón Buscar | `btn-filter-search` (o `<entidad>-apply-filters`) |
| Botón Limpiar | `btn-filter-clear` (o `<entidad>-clear-filters`) |

Mantener la convención por pantalla; lo importante es que **todos** los elementos interactivos del filtro tengan `data-testid` (ver [angular.md](../../04-development/coding-guidelines/angular.md)).

---

## 5. Implicaciones para los tests E2E (Playwright)

La búsqueda automática introduce peticiones que pueden solaparse (la carga inicial y la del filtro). Los **Page Objects** deben esperar de forma determinista o los tests se vuelven inestables (*flaky*). Reglas obligatorias:

1. **`goto()` espera a la primera fila**, no solo a que la tabla sea visible. La tabla se vuelve visible mientras aún muestra el spinner de carga (sin filas); leer celdas o contar filas antes de que termine la carga inicial produce `0 filas` de forma intermitente.

   ```typescript
   async goto(): Promise<void> {
     await this.page.goto('/...');
     await this.table.waitFor({ state: 'visible' });
     await this.rows.first().waitFor({ state: 'visible' });
   }
   ```

2. **Las esperas de red resuelven solo con la respuesta esperada.** No basta con esperar "cualquier GET del listado": una petición previa aún en vuelo (la carga inicial que llega con retraso) satisfaría la espera antes de tiempo. Se filtra por los parámetros de URL que identifican la respuesta (`page`, o el valor del filtro aplicado: `name`, `username`, `code`, `type`...).

   ```typescript
   async searchByCode(code: string): Promise<void> {
     const response = this.waitForQuery({ code }); // espera la respuesta con ese code
     await this.filterCode.fill(code);
     await this.searchButton.click();
     await response;
   }

   private waitForQuery(match?: { code?: string; page?: number }): Promise<unknown> {
     return this.page.waitForResponse((response) => {
       const url = response.url();
       if (response.request().method() !== 'GET' || !url.includes('/administration/parameters')
           || url.includes('/count') || response.status() !== 200) {
         return false;
       }
       const params = new URL(url).searchParams;
       if (match?.code !== undefined && params.get('code') !== match.code) return false;
       if (match?.page !== undefined && params.get('page') !== String(match.page)) return false;
       return true;
     });
   }
   ```

3. **No esperar filas tras aplicar un filtro** que pueda devolver vacío (un filtro sin coincidencias es un estado legítimo). Sí esperar la primera fila tras `clearFilters()`, porque el listado completo siempre tiene datos semilla.

4. **Preferir aserciones con auto-retry** (`toContainText`, `toHaveCount`, `toBeVisible`) frente a lecturas puntuales (`allTextContents`, `count()`), que capturan un instante y son sensibles al repintado.

---

## 6. Checklist para una pantalla de listado nueva

- [ ] Decidir el modo: client-side (`computed`) o server-side (debounce). No mezclar.
- [ ] Filtros como `signal`, enlazados con `[ngModel]` + `(ngModelChange)`.
- [ ] Server-side: suscripción `toObservable(filterState)` con `skip(1)`, `debounceTime(300)`, `distinctUntilChanged` y `takeUntilDestroyed()` en el constructor.
- [ ] `applyFilters()` reinicia la paginación a 0 y respeta las validaciones de filtro.
- [ ] `data-testid` en formulario, campos y botones de filtro.
- [ ] Test de componente (`.spec.ts`) que cubra `applyFilters`/`clearFilters` y la validación si existe.
- [ ] Page Object E2E con `goto()` que espera la primera fila y esperas de red filtradas por parámetros.

---

## 7. Estado del listado en la URL

Todos los listados paginados sincronizan en ambos sentidos su estado con los query params de la URL: recargar, compartir el enlace o usar *Atrás*/*Adelante* muestra el mismo listado. La lógica común está en `shared/utils/list-url-state.ts` (`ListUrlState`); cada componente solo declara qué señales se guardan.

### 7.1. Reglas

| Aspecto | Regla |
|---------|-------|
| Parámetros | Uno por filtro, más `page`, `size` y `sort` (`campo,asc\|desc`) en los listados paginados en servidor |
| Valores por defecto | No se escriben: el listado sin filtros, en la página 1, con 10 filas y sin orden tiene la URL limpia |
| `page` | Base 1 en la URL (legible); el componente y la API usan base 0 |
| Escritura | `listUrl.sync()` tras `applyFilters`, `clearFilters`, `goToPage`, `changePageSize` y `onSort`, con `replaceUrl: true` para no llenar el historial. Solo en la vista `list` (`isListView`) |
| Lectura | `listUrl.restoreInitial()` en el arranque (si no hay `view`), antes de la primera carga; `listUrl.restore()` en la suscripción a `queryParams` (*Atrás*/*Adelante*, nuevo deep link), recargando solo si devuelve `true` |
| Validación | Valores inválidos toman el defecto: `sort` sobre columna no ordenable (el backend respondería 400), `size` fuera de las opciones de la tabla, `page`/ids no numéricos, valores fuera del catálogo en los selectores, fechas que no son un día real `YYYY-MM-DD`. Al arrancar, si la URL traía valores inválidos o por defecto, se reescribe limpia |
| Limpiar | `clearFilters` restablece solo los filtros y vuelve a la página 1; el orden y el tamaño de página se mantienen (y siguen en la URL) |
| Sub-vistas | `view=detail\|create\|edit\|form` sustituye los parámetros del listado; *Volver* (`goToListUrl`) navega con `listUrl.toParams()` para recuperarlos |
| Orden visible | `tp-data-table` recibe `[sortColumn]` y `[sortDirection]` para mostrar el orden restaurado |
| Listados en cliente | Nodos y configuración de interfaces cargan todo y paginan en el navegador: solo guardan filtros y orden. Como el filtrado es inmediato, la URL se escribe 300 ms después del último cambio de filtro |
| Rango de fechas | Auditoría y monitor de interfaces descartan las dos fechas si la URL trae `dateFrom` posterior a `dateTo` |

### 7.2. Codecs

| Codec | Valor | Defecto (no se escribe) |
|-------|-------|-------------------------|
| `urlText()` | Texto libre | `''` |
| `urlPositiveInt()` | Entero positivo (ids) | `null` |
| `urlBoolean()` | `true` / `false` | `null` (todos) |
| `urlOneOf([...])` | Uno de los valores del catálogo | `''` (todos) |
| `urlDate()` | Día local `YYYY-MM-DD` | `''` |

### 7.3. Uso en un componente

```typescript
private readonly listUrl = new ListUrlState({
  filters: {
    code: urlFilter(this.filterCode, urlText()),
    type: urlFilter(this.filterType, urlOneOf(this.actionTypes)),
  },
  page: this.currentPage,
  pageSize: { signal: this.pageSize, options: DEFAULT_PAGE_SIZES, default: 10 },
  sort: { value: this.sortParam, columns: sortableColumns(this.columns) },
  isListView: () => this.viewMode() === 'list',
});
```

- Declarar `listUrl` **después** de las señales que usa (inicializadores de campo).
- En el método de carga, `this.listUrl.markApplied()`; en la búsqueda automática con debounce, `if (this.listUrl.filtersPending()) this.applyFilters()`. Así ni `clearFilters` ni la restauración desde la URL lanzan una segunda consulta.
- `restore()` ignora el eco de su propia escritura en la URL; si no, revertiría lo que el usuario siga tecleando mientras se resuelve la navegación.

### 7.4. Parámetros por listado

| Listado | Parámetros |
|---------|------------|
| Usuarios | `username`, `firstName`, `profileId`, `locked`, `page`, `size`, `sort` |
| Perfiles | `name`, `page`, `size`, `sort` (el orden por `actions` es en cliente y no se guarda) |
| Acciones | `code`, `type`, `page`, `size`, `sort` |
| Parámetros | `code`, `description`, `type`, `page`, `size`, `sort` (con `view=detail\|edit`, `code` identifica el registro) |
| Auditoría | `dateFrom`, `dateTo`, `username`, `operationType`, `section`, `page`, `size`, `sort` |
| Monitor de interfaces | `dateFrom`, `dateTo`, `operationType`, `interfaceName`, `status`, `page`, `size`, `sort` |
| Bloqueos del cluster | `name`, `page`, `size`, `sort` |
| Nodos del cluster | `hostname`, `status`, `master`, `sort` |
| Configuración de interfaces | `name`, `protocol`, `status`, `sort` |

El buscador global usa estos mismos parámetros en *Ver todos* (`?username=`, `?code=`, `?name=`). Los informes quedan fuera: sus filtros son dinámicos por informe.

---
## Documentación relacionada

- [Componentes reutilizables](components.md) — `tp-data-table`, `tp-data-list`, paginación y estados.
- [Layout de pantallas](layout.md) — plantilla *List Screen* y clase `tp-filter-bar`.
- [Guía de codificación Angular](../../04-development/coding-guidelines/angular.md).
- [Guía de testing (Playwright E2E)](../../04-development/coding-guidelines/testing.md).
