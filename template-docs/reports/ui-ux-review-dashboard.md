# Informe UI/UX del dashboard (Web Interface Guidelines)

- Alcance: `template/dashboard/src` (38 plantillas HTML, 22 SCSS, `index.html`, i18n en/es).
- Referencia: Vercel Web Interface Guidelines (snapshot del skill `web-design-guidelines`).
- Método: revisión estática con búsquedas por patrón y lectura de los ficheros representativos (login, layout, data-table, listas, formularios, modales, notificaciones). No se ejecutó la app ni se midió contraste, rendimiento o lector de pantalla. No se leyó cada una de las 38 plantillas; los hallazgos con `:línea` salen de ficheros leídos, el resto se infiere de búsquedas por patrón (por eso se ha marcado "por verificar" donde aplica).

## Resumen

El nivel general es alto. Casi todos los anti-patrones de la guía están ausentes o resueltos: no hay `transition: all`, ni `outline: none` sin sustituto, ni `user-scalable=no`, ni bloqueo de paste, ni `<div (click)>`, ni `<img>` sin dimensiones. Hay skip link, `<main>`, `lang` sincronizado con el idioma, `prefers-reduced-motion`, `tabular-nums`, `overscroll-behavior: contain`, `touch-action: manipulation`, guardia de cambios sin guardar, `aria-live` en notificaciones y búsqueda, y puntos suspensivos `…` en placeholders y estados de carga.

Los hallazgos son pocos y de severidad media o baja. El más relevante es el comportamiento de los modales.

## Hallazgos

### Media

| # | Área | Hallazgo | Ubicación |
|---|------|----------|-----------|
| 1 | Accesibilidad / Focus | Los modales usan `<dialog open>` (no `showModal()`) con `aria-modal="true"` y un `div.modal-backdrop` aparte. Un `<dialog open>` no es modal para el navegador: no atrapa el foco, no pone el resto de la página como `inert` y no cierra con Esc. Con teclado se puede tabular al contenido de fondo. No se encontró manejo de Escape ni focus trap en los modales (solo en el flyout del layout y en la búsqueda global). | `features/security/pages/user-list/user-list.component.html:162`, `shared/components/error-dialog/error-dialog.component.html:6`, equivalentes en profile-list, parameter-list, node-list, node-jobs, report-selected-list, action-selected. Estilos: `styles.scss:415` |
| 2 | Accesibilidad | `aria-describedby="username-error"` y `"password-error"` apuntan a ids que solo existen cuando hay error. Con el campo válido la referencia queda colgando. | `core/pages/login/login.component.html:31`, `:60` |
| 3 | Focus | `.global-search input:focus` (no `:focus-visible`) cambia borde y sombra. Confirmar que no sustituye al anillo global y que no oculta el foco con ratón/teclado de forma incoherente. | `core/layout/global-search/global-search.component.scss:32` |

### Baja

| # | Área | Hallazgo | Ubicación |
|---|------|----------|-----------|
| 4 | Accesibilidad | 10 de 78 iconos `bi` sin `aria-hidden="true"` (los iconos decorativos del login y algunos de los listados). Los lectores de pantalla pueden leer el glifo. | `login.component.html:8`, `:21`, `:49`; `node-list.component.html:92`; `configuration-list.component.html:95`; `interface-list.component.html:150` y otros |
| 5 | Formularios | Doble `type="password"` y `[type]` dinámico en el mismo `<input>`. Funciona, pero el atributo estático es redundante. | `login.component.html:52-53` |
| 6 | Formularios | En `user-form` el email cambia a `type="text"` en modo solo lectura. Correcto para lectura, pero conviene verificar que en modo edición lleve `inputmode="email"`. Además, `autocomplete="off"` en campos de perfil (`firstName`, `lastName`) es correcto según la guía. | `features/security/pages/user-form/user-form.component.html:126-127` |
| 7 | Navegación / estado | `user-list` sincroniza filtros con la URL (`queryParams`). No se encontró el mismo patrón en otras listas (parámetros, auditoría, informes, cluster, interfaces). Por verificar lista a lista. | `user-list.component.ts:118-123` (referencia correcta) |
| 8 | Tema | `<meta name="theme-color">` es fijo (`#0d6efd`) en `index.html`. El tema oscuro (`.tp-dark`) no actualiza el color de la barra del navegador. | `src/index.html:8`, `styles.scss:104` |
| 9 | Estilos | 24 `style="…"` en plantillas (anchos de columna, `cursor: pointer`). Mantenibilidad, no un fallo de UX. | por ejemplo `report-selected-list.component.html:67`, `:91` |
| 10 | Contenido | `<noscript>` e `index.html` están en inglés, el resto de la app se traduce. Menor. | `src/index.html:16` |

### Buenas prácticas confirmadas (sin acción)

- Botones de cierre (`btn-close`) con `aria-label` traducido en todos los casos revisados.
- Checkboxes de selección masiva con `aria-label`; checkboxes de columnas con `<label>` envolvente.
- Formularios con resumen de errores enfocado al enviar (`errorSummary().nativeElement.focus()`), `role="alert"` y `aria-invalid`.
- Login: `autocomplete="username"` / `current-password`, `spellcheck="false"`, `autocapitalize="off"`, botón para mostrar contraseña.
- `<h1>` por pantalla (20 encontrados), `scope="col"` en cabeceras, tablas dentro de `.table-responsive` en las listas revisadas.
- Confirmación para borrado en usuarios, perfiles, parámetros y cluster.
- Fechas con `Intl` / `toLocale*` (`DateService`), sin formatos fijos.
- `translate="no"` en el nombre de marca.
- Estados de carga con `…` (`Saving…`, `Loading data…`).

## Estado de las acciones

| # | Acción | Estado |
|---|--------|--------|
| 1 | Componente único de modal | Hecho: `shared/components/modal` (`tp-modal`), con `showModal()`, `::backdrop`, Escape y foco restaurado. Migrados los 9 modales (usuarios, perfiles, parámetros, nodos, 2 en jobs de nodo, selección de informes, selección de acciones, diálogo de errores). Documentado en `03-technical/frontend/components.md`. |
| 1b | Tokens `--tp-z-dialog-backdrop` / `--tp-z-dialog` | Eliminados de `styles.scss` (sin uso tras `tp-modal`, que pinta en la capa superior). |
| 2 | `aria-describedby` del login | Hecho: solo se añade cuando el error está visible, igual que en los formularios de entidad. Tests en `login.component.spec.ts`. |
| 3 | `:focus` en el buscador global | Descartado (falso positivo). Es un `<input type="text">`: los navegadores aplican `:focus-visible` a los campos de texto siempre que reciben foco, también con ratón, así que el anillo global de `styles.scss` (`:focus-visible { outline … !important }`) se pinta siempre. El `:focus` del componente solo añade borde, sombra y fondo, igual que la regla global `.form-control:focus`. La regla "`:focus-visible` sobre `:focus`" aplica a botones y enlaces, no a campos de texto. |
| 4 | Iconos sin `aria-hidden` | Descartado (falso positivo). El recuento "10 de 78" salió de una búsqueda por línea que no veía las etiquetas `<i>` multilínea. Revisando la etiqueta completa quedan 6 iconos sin el atributo propio, y todos están dentro de un contenedor con `aria-hidden="true"`: `login.component.html:8`, `:21`, `:49` y los iconos de ordenación de `data-table.component.html:92-96`. |
| 5 | `type` duplicado en la contraseña del login | Hecho: eliminado el `type="password"` estático; queda solo `[type]`. |
| 6 | `inputmode` en el email de usuario | Descartado. En modo edición el campo ya es `type="email"`, que muestra el teclado de email en móvil; `inputmode="email"` sería redundante. |
| 7 | Filtros y paginación en la URL | Piloto hecho en usuarios: filtros, página, tamaño y orden en la URL con `replaceUrl` (patrón en `03-technical/frontend/list-filters.md` §7.1, caso `TC-USR-16`). Validado en navegador (despliegue local `http://localhost:8080/template`): los 6 pasos de `TC-USR-16` pasan, con una petición por acción. En esa validación se detectó que `tp-modal` no devolvía el foco al botón que lo abrió (Angular retira el `<dialog>` del DOM); corregido y cubierto en `modal.component.spec.ts`. Revalidado tras redesplegar: el foco vuelve a *Eliminar* al cerrar con Escape y con *Cancelar*, y pasan los pasos 6 (URL limpia al cargar) y 7 (*Limpiar* conserva el orden) de `TC-USR-16` v1.1. Extendido después a perfiles, acciones, parámetros, auditoría, monitor y configuración de interfaces, bloqueos y nodos con la utilidad común `shared/utils/list-url-state.ts` (`ListUrlState`, ver `list-filters.md` §7). Nodos y configuración (paginación en cliente) solo guardan filtros y orden. Informes queda fuera: sus filtros son dinámicos por informe. Cubierto con tests unitarios por listado y un spec nuevo para `block-list`, que no tenía. Validado en navegador (despliegue local) en los 8 listados: URL con valores inválidos limpiada al cargar, filtros y orden restaurados (indicador en cabecera incluido), recarga, filtro tecleado reflejado en la URL con una sola petición, *Limpiar* que conserva orden y tamaño, vuelta desde el detalle con los filtros, historial *Atrás*/*Adelante* coherente y rango de fechas invertido descartado en auditoría y monitor. |
| 8 | `theme-color` | Ajustado: `index.html` y `manifest.webmanifest` usaban `#0d6efd` (azul Bootstrap por defecto); ahora `#1d4ed8`, el primario real (`--tp-color-primary`). No se hace dinámico porque el tema oscuro (`.tp-dark`) no se activa en ningún punto de la app. |
| 9 | `style="…"` inline | Hecho: los 22 atributos pasan a clases. Nuevas utilidades en `styles.scss` (`tp-text-ui`, `tp-text-base`, `tp-text-sm`, `tp-badge-xs`, `tp-col-check`, `tp-row-clickable`, `tp-textarea-code`) y `w-auto` de Bootstrap. Mismos valores, sin cambio visual. |
| 10 | `<noscript>` | Hecho: mensaje en inglés y español (no se puede traducir sin JavaScript). |

## Acciones recomendadas (por prioridad)

1. Hacer los modales realmente modales: abrir con `showModal()` (o añadir focus trap, `inert` en el fondo y cierre con Esc) y devolver el foco al elemento que los abrió. Idealmente en un único componente compartido, para no repetirlo en 8 sitios.
2. Poner `aria-describedby` solo cuando el error está visible (`[attr.aria-describedby]`).
3. Usar `:focus-visible` en el buscador global, o confirmar que el anillo global sigue visible.
4. Añadir `aria-hidden="true"` a los iconos decorativos restantes.
5. Revisar qué listas deberían reflejar filtros y paginación en la URL, tomando `user-list` como patrón.
6. Valorar `theme-color` dinámico al cambiar a tema oscuro.

## Límites de la revisión

- Sin pruebas con lector de pantalla, navegación solo con teclado en navegador real, ni auditoría Lighthouse/axe.
- Contraste de color no medido.
- Las 8 plantillas de modal se agruparon por patrón; no se leyó cada una.
- Existe una memoria de proyecto que indica no rediseñar pantallas existentes: las recomendaciones anteriores son correcciones de accesibilidad, no cambios visuales.
