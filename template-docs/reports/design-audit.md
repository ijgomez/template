# Auditoría de diseño frontend (UX/UI) del dashboard

- **Alcance:** `template/dashboard` (Angular 22, Bootstrap 5.3 recortado, Bootstrap Icons, ngx-translate).
- **Tipo de trabajo:** solo análisis. No se ha modificado código, estilos, dependencias ni configuración.
- **Criterio de referencia:** skill `design-taste-frontend` (coherencia de sistema, jerarquía, bordes iguales, estados, contraste, responsive), adaptada a un dashboard empresarial. Las reglas de la skill pensadas para webs de marketing (fotografías, escenas, efectos, momentos de scroll) **no se aplican** a una aplicación de gestión y no se han usado como criterio.

## Método y cobertura

Se arrancó la aplicación local (`http://localhost:4200`, backend en `:8080`), se inició sesión con el usuario semilla de desarrollo y se inspeccionó en Chromium (Playwright) con métricas de DOM/estilos calculados y capturas, a 1440, 1024, 768 y 390 px de ancho.

| Pantalla | Ruta | Revisión visual (captura vista) | Solo métricas DOM |
|---|---|---|---|
| Login | `/login` | 1440 | No revisado en otros anchos |
| Panel principal | `/dashboard` | 1440 | 1024, 768, 390 |
| Usuarios (lista) | `/administration/security/users` | 1440, 390 | 1024, 768 |
| Usuarios (alta) | desde el botón Create | 1440 | – |
| Nodos de cluster | `/administration/cluster/nodes` | 1440, 768 (con menú abierto) | 1024, 390 |
| Monitor y configuración de interfaces, perfiles, acciones, parámetros, auditoría, bloques de cluster, mi usuario | ver rutas | No (solo capturas no examinadas) | Sí, a los 4 anchos: desbordamiento, nombres accesibles, tamaño de controles, encabezados |
| Informes | `/reports` | **No revisado**: la ruta redirige a `/dashboard` y no se abrió un informe concreto | – |

Limitaciones: no se probó el tema oscuro (`.tp-dark`) ni la PWA, no se hicieron pruebas con lector de pantalla, no se midió contraste de todas las combinaciones y no se revisaron los formularios de perfil, acción, parámetro, nodo ni configuración de interfaces. Los hallazgos de esas áreas, si existen, no están recogidos.

Convenciones: **[Confirmado]** = observado en la interfaz renderizada o en estilos calculados. **[Código]** = visto en el código fuente, sin reproducir visualmente. **[Oportunidad]** = mejora sin fallo observable.

---

## Estado de resolución

Seguimiento posterior a la auditoría. Los hallazgos corregidos se verificaron en el navegador y con la suite de tests del dashboard.

| Id | Estado | Notas |
|---|---|---|
| H-01 | Corregido | `margin-left` del `main` pasa a variable CSS `--tp-sidebar-offset`; la media query <992 px vuelve a aplicar. |
| H-02 | Corregido | `$primary: #1d4ed8` en `bootstrap-custom.scss`. |
| H-03 | Corregido | `I18nService` se instancia al arrancar; placeholder de email y `aria-label` de los filtros traducidos. Los datos de semilla («Administrador», «Usuario») siguen en español porque son datos, no textos de interfaz. |
| H-04 | Corregido | Ancho mínimo de tabla y `min-width: 0` en el contenedor principal. |
| H-05 | Corregido | Cabeceras con salto de línea en lugar de puntos suspensivos. |
| H-06 | Corregido | Las tarjetas del panel enlazan a Usuarios, Nodos e Interfaces. No se añadió contenido nuevo al panel. |
| H-07 | Corregido | Texto de ayuda «Seleccione una fila…» bajo el contador de registros mientras no hay fila seleccionada. |
| H-08 | Parcial | Las fechas ya no se parten en dos líneas. No se añadieron ceros a la izquierda: el formato sigue el locale del navegador y TC-AUD-03 lo comprueba. |
| H-09 | Parcial | Insignias a 12 px y mejor contraste con el nuevo primario. Los botones deshabilitados mantienen la opacidad estándar de Bootstrap. |
| H-10 | Corregido | `document.title` = `<pantalla> · Template`. |
| H-11 | Corregido | `aside` con un único `nav`. |
| H-12 | Parcial | Engranaje de columnas a 28 px. No se revisaron otros controles pequeños. |
| H-13 | Parcial | Leyenda «* campo obligatorio» y miga con la acción (Crear/Editar/Detalle). Corrección a la auditoría: los campos obligatorios ya llevan el atributo `required`, que los lectores de pantalla anuncian, así que la falta de `aria-required` no era un fallo. El formulario sigue sin rellenar el resto de la página. |

---

## A. Resumen ejecutivo

**Valoración general: 6,0 / 10.** En escritorio la aplicación tiene una base sobria y coherente (barra lateral navy, cabecera limpia, migas de pan, cabecera de página, filtros en tarjeta, barra de acciones y tabla con paginación) con un sistema de tokens propio (`--tp-*`). En móvil y tablet el layout está roto.

**Fortalezas**
- Estructura de página repetida de forma consistente en todas las listas: migas, título h1, filtros, acciones, tabla y paginación.
- Sistema de tokens definido en `styles.scss` (color, tipografía, espaciado, radio, sombras, movimiento, z-index) y componentes compartidos para los botones de acción.
- Indicador de foco visible (`outline` azul 2 px más halo) en los controles probados. Enlace «saltar al contenido». Controles con nombre accesible en todas las rutas medidas (0 controles sin nombre). Soporte de `prefers-reduced-motion`.
- Estados de tabla con insignias de color e icono (Active/Inactive), no solo color.

**Problemas principales**
1. **Layout móvil y tablet roto [Confirmado]:** el contenido se desplaza 260 px a la derecha y queda recortado a ≤991 px (H-01).
2. **El color primario real no es el del sistema de diseño [Confirmado]:** botones, enlaces y paginación usan `#0d6efd` de Bootstrap; logo, foco y barra lateral usan `#1d4ed8` (H-02).
3. **Idioma inconsistente [Confirmado]:** la interfaz cambió entre español e inglés al recargar con `app_language=es` guardado, y se mezclan idiomas dentro de una misma pantalla (H-03).
4. **Panel principal casi vacío [Confirmado]:** tres tarjetas ocupan un tercio de la altura y no hay navegación hacia el detalle (H-06).

**Nivel global:** calidad visual en escritorio *buena*; UX *aceptable*; responsive *deficiente*; accesibilidad *aceptable con carencias*.

---

## B. Evaluación por categorías

| Categoría | Nota | Justificación |
|---|---|---|
| Diseño visual | 7,0 | Paleta slate/navy contenida, tipografía de sistema, radios de 6 px, sombras suaves y jerarquía clara h1 / etiqueta / valor. Resta el desajuste de azules (H-02), textos de 9,75 px en insignias (H-09), tipografía de sistema sin carácter propio y falta de acabado en el panel (H-06). |
| Layout y navegación | 6,0 | En escritorio la barra lateral (colapsable y redimensionable), la cabecera y las migas son claras y estables. Resta el fallo a <992 px (H-01), la doble navegación redundante (migas + h1 + barra lateral sin ancestros resaltados en los datos observados) y la ruta `/reports` sin pantalla propia. |
| Consistencia de componentes | 6,5 | Los botones de acción están unificados (`tp-button`) y las listas comparten estructura. Resta la mezcla de idiomas en datos y etiquetas (H-03), los tres criterios de formato de fecha (H-08) y el azul doble (H-02). |
| Experiencia de usuario | 6,0 | Pocos pasos para tareas habituales (filtrar, seleccionar fila, actuar). Resta que las acciones sobre fila exigen seleccionar primero y los botones deshabilitados no indican por qué (H-07), el panel principal sin accionables (H-06), las columnas truncadas (H-05) y el título de pestaña idéntico en toda la app (H-10). |
| Responsive | 3,0 | A 1440 y 1024 px no hay desbordamiento. A 768 y 390 px hay desplazamiento horizontal en las 12 rutas medidas (scrollWidth 809 / 486–784 px) y las tablas se vuelven ilegibles (H-01, H-04). |
| Accesibilidad | 6,5 | Buen punto de partida (foco, skip link, nombres, `aria-sort`, `lang`). Resta contraste de insignias y botones deshabilitados (H-09), `nav` anidado (H-11), asteriscos de obligatorio sin `aria-required` y tamaños de objetivo de 30 px (H-12). |
| Calidad de implementación | 7,0 | Tokens, estilos de componente cortos (≤206 líneas excepto layout con 522), Bootstrap recortado a un subconjunto y estilos compartidos en `shared/styles`. Resta que los tokens `--tp-*` no alimentan a las variables `--bs-*` (H-02) y que el margen del `main` se fija con un estilo en línea que gana a las media queries (H-01). |

---

## C. Hallazgos

### Confirmados

**H-01 · Layout móvil y tablet desplaza y recorta el contenido**
- **Pantalla:** todas las pantallas autenticadas (`LayoutComponent`).
- **Categoría:** Responsive / Layout.
- **Severidad:** Crítica.
- **Descripción:** a <992 px la barra lateral pasa a off-canvas (`left: -260px`), pero el contenedor `.tp-main` conserva `margin-left: 260px`.
- **Evidencia:** a 390 px, `getComputedStyle(.tp-main).marginLeft = 260px`, con el atributo `style="margin-left: 260px;"` en línea (en `layout.component.html`, `[style.margin-left.px]="sidebarCollapsed() ? null : sidebarWidth()"`). El `main` mide 385 px empezando en x=260. La captura de Usuarios a 390 px muestra 260 px en blanco a la izquierda y los campos recortados por la derecha. `document.scrollWidth` = 486 px (dashboard), 645–784 px (listas). A 768 px, `scrollWidth` = 809 px en las 12 rutas.
- **Impacto:** en móvil y tablet la app no es utilizable sin desplazamiento horizontal; los botones principales quedan fuera de pantalla.
- **Recomendación:** aplicar el margen solo a partir de 992 px (clase CSS o `matchMedia`/signal por breakpoint) en lugar de un estilo en línea. Verificar con la media query de `layout.component.scss:445`, que no puede ganar al estilo en línea.

**H-02 · Dos azules primarios distintos**
- **Pantalla:** global.
- **Categoría:** Diseño visual / Implementación.
- **Severidad:** Alta.
- **Descripción:** `--tp-color-primary` (`#1d4ed8`) no se propaga a Bootstrap, que mantiene `--bs-primary: #0d6efd`.
- **Evidencia:** `.btn-primary` calculado: `rgb(13, 110, 253)`. `--tp-color-primary` en `:root`: `#1d4ed8`. En las capturas, el logo, el avatar y el borde de la tarjeta de usuarios son azul oscuro y los botones Filter/Create/Save, la paginación y los enlaces de migas son un azul más claro y saturado.
- **Impacto:** identidad visual diluida; el sistema de tokens documentado no gobierna los componentes que más se ven. Cambiar la marca exigiría tocar ambos sitios.
- **Recomendación:** mapear los tokens a Bootstrap (`$primary` en Sass antes de `@import 'bootstrap/scss/variables'`, o sobrescribir `--bs-primary`, `--bs-primary-rgb`, `--bs-link-color`) para que exista una única fuente.

**H-03 · Idioma inconsistente**
- **Pantalla:** global, listas, formularios.
- **Categoría:** UX / Consistencia.
- **Severidad:** Alta.
- **Descripción:** el idioma mostrado no coincide con el guardado, y dentro de una pantalla se mezclan idiomas.
- **Evidencia:** tras iniciar sesión el panel se mostró en español («Panel Principal», «Informes», «Usuarios»). En la navegación posterior por URL la interfaz apareció en inglés («Dashboard», «Reports», «Create User»), con `localStorage.app_language = "es"` y `<html lang="en">`. En la lista de usuarios, junto a las cabeceras en inglés aparecen el perfil «Administrador» y el apellido «Usuario»; en el alta, el placeholder `usuario@ejemplo.com` en una interfaz en inglés.
- **Impacto:** el usuario ve un idioma distinto al elegido; los lectores de pantalla pronuncian mal el contenido por un `lang` incorrecto.
- **Recomendación:** inicializar el idioma desde `app_language` antes del primer render y mantener `<html lang>` sincronizado. Traducir los placeholders y decidir qué datos de semilla son traducibles. *Nota: que el cambio ocurra solo al navegar por URL (recarga completa) es lo observado; la causa exacta no se ha investigado.*

**H-04 · Tablas ilegibles en tablet y móvil**
- **Pantalla:** Nodos de cluster y el resto de listas.
- **Categoría:** Responsive / Componentes.
- **Severidad:** Alta.
- **Descripción:** las celdas se comprimen hasta un carácter por línea en lugar de desplazarse en un contenedor con scroll o convertirse en tarjetas.
- **Evidencia:** captura de Nodos a 768 px: hostname y fechas se renderizan en vertical («n-o-d-e…»); en Usuarios a 390 px, «admin» aparece como «ad / mi / n». 10 columnas en nodos, 8 en usuarios y auditoría.
- **Impacto:** la información principal de las listas no se puede leer en dispositivos pequeños.
- **Recomendación:** `min-width` por columna dentro de un contenedor `overflow-x: auto` (ya existe `white-space: nowrap` en parte de las celdas), y para ≤575 px evaluar una vista de tarjetas con las columnas esenciales. Usar la herramienta de visibilidad de columnas (engranaje) como valor inicial reducido en móvil.

**H-05 · Cabeceras truncadas en la tabla de nodos**
- **Pantalla:** Nodos de cluster (1440 px).
- **Categoría:** Componentes / Legibilidad.
- **Severidad:** Media.
- **Evidencia:** cabeceras «Sta…», «Ma…», «Used (…», «Total (…», «Free …» visibles en la captura, aunque hay espacio libre en la página (la tabla ocupa el ancho disponible, la columna Start Date envuelve en dos líneas).
- **Impacto:** columnas sin significado claro; hay que adivinar o abrir otras vistas.
- **Recomendación:** reparto de anchos por contenido (cabeceras sin truncar, `title` o abreviaturas con `<abbr>`), y no envolver fechas.

**H-06 · Panel principal con poca información accionable**
- **Pantalla:** `/dashboard`.
- **Categoría:** UX / Diseño visual.
- **Severidad:** Media.
- **Evidencia:** a 1440×900, tres tarjetas ocupan ~120 px de 900; el resto está vacío. Las tarjetas muestran «1», «1 / 5» y «6» con avisos («4 inactivo(s)», «1 con error») pero no se comprobó que sean enlaces. El título «Dashboard» se repite con la miga «Panel Principal» y el elemento del menú.
- **Impacto:** la pantalla de entrada no orienta ni permite actuar sobre los avisos.
- **Recomendación:** hacer las tarjetas navegables al detalle filtrado (nodos inactivos, interfaces con error), añadir estado de carga/error visibles y, si procede, un bloque de actividad reciente. Es una **oportunidad** de contenido; el diseño visual de las tarjetas es correcto.

**H-07 · Botones de fila deshabilitados sin explicación**
- **Pantalla:** listas (Usuarios, Nodos…).
- **Categoría:** UX / Componentes.
- **Severidad:** Media.
- **Evidencia:** «Detail» y «Edit» aparecen deshabilitados (opacidad 0,65, texto gris `rgb(108,117,125)` sin fondo) hasta que se selecciona una fila. «Delete» en rojo atenuado en la lista de usuarios. No hay texto de ayuda ni `title` que lo indique (no verificado en todos los casos).
- **Impacto:** el usuario no sabe que debe seleccionar una fila; los deshabilitados casi no se distinguen del fondo.
- **Recomendación:** mensaje de ayuda breve junto a la barra («Selecciona una fila para ver, editar o eliminar»), o fila con casilla de selección explícita, y `aria-describedby` en los botones.

**H-08 · Formatos de fecha heterogéneos**
- **Pantalla:** Nodos de cluster.
- **Categoría:** Consistencia.
- **Severidad:** Baja.
- **Evidencia:** «10/1/2025 7:00:00», «15/1/2025 11:30:00» y «11/12/2026 23:41:55» (esta última envuelta en dos líneas) sin ceros a la izquierda y con segundos; en usuarios «12/12/2026 0:06:44».
- **Impacto:** lectura y comparación más lentas; envoltura inconsistente de filas.
- **Recomendación:** un formato único con cero a la izquierda (`dd/MM/yyyy HH:mm`), sin saltos de línea, y `<time datetime>`.

**H-09 · Texto muy pequeño y contrastes límite en insignias y botones deshabilitados**
- **Pantalla:** listas.
- **Categoría:** Accesibilidad.
- **Severidad:** Media.
- **Evidencia:** insignia de perfil «Administrador»: 9,75 px, color `rgb(13,110,253)` sobre `rgb(207,226,255)`, contraste estimado ≈3,4:1 (por debajo de 4,5:1, WCAG 2.2 AA para texto pequeño). Texto base de controles: 13 px; botones sm de 30 px de alto. *El contraste se calculó a partir de los colores computados, no con una herramienta específica.*
- **Impacto:** lectura difícil para baja visión; incumple el objetivo AA fijado para el proyecto.
- **Recomendación:** mínimo 12 px en insignias, pares de colores con ≥4,5:1 (texto `--tp-color-primary` más oscuro sobre el fondo claro) y revisar los estados deshabilitados.

**H-10 · Título del documento idéntico en todas las pantallas**
- **Pantalla:** global.
- **Categoría:** Accesibilidad / UX.
- **Severidad:** Media.
- **Evidencia:** `document.title = "Template Dashboard"` en las 12 rutas; `index.html` fija `<title>Template Dashboard</title>` y no se encontró `title:` en las rutas (WCAG 2.4.2).
- **Impacto:** pestañas e historial indistinguibles; lectores de pantalla no anuncian el cambio de página.
- **Recomendación:** `title` en las rutas con una `TitleStrategy` que componga «Pantalla · Template».

**H-11 · `nav` anidado en la barra lateral**
- **Pantalla:** barra lateral.
- **Categoría:** Accesibilidad / Semántica.
- **Severidad:** Baja.
- **Evidencia:** `layout.component.html`: `<nav class="tp-sidebar" aria-label=…>` contiene `<nav class="sidebar-nav" aria-label=…>`; la comprobación `nav nav` devuelve verdadero. Además el contenedor tiene una `hr` con `aria-orientation` como separador redimensionable.
- **Impacto:** dos landmarks de navegación para el mismo menú; ruido para lectores de pantalla.
- **Recomendación:** usar un único `nav` y convertir el externo en `aside`/`div`.

**H-12 · Objetivos táctiles pequeños**
- **Pantalla:** listas y cabeceras.
- **Categoría:** Accesibilidad / Responsive.
- **Severidad:** Baja.
- **Evidencia:** 3–4 controles por pantalla con lado <24 px (p. ej. engranaje de columnas de 19 px de alto). Botones `btn-sm` de 30 px de alto.
- **Impacto:** difícil de pulsar en táctil; WCAG 2.2 AA (2.5.8) exige 24 px; 44 px es la referencia cómoda.
- **Recomendación:** aumentar el área pulsable (padding) del engranaje y, en pantallas táctiles, usar botones de tamaño normal.

**H-13 · Formulario: asteriscos de obligatorio y pie vacío**
- **Pantalla:** alta de usuario.
- **Categoría:** Accesibilidad / UX.
- **Severidad:** Baja.
- **Evidencia:** los campos obligatorios tienen `required` pero `aria-required` es nulo; el asterisco es solo visual. La miga muestra «Users» y no «Create User». El formulario ocupa ~300 px de 900 y deja el resto en blanco. El botón «Save» aparece atenuado (inactivo) hasta completar los datos, sin mensaje.
- **Impacto:** poca orientación; la miga no refleja el lugar.
- **Recomendación:** leyenda «* obligatorio», `aria-required`, miga con la acción actual y mensajes de validación junto al campo.

### Oportunidades (no son fallos confirmados)

**O-01 · Densidad y tamaño base.** Texto base de 14 px (`--tp-font-size-base`) y controles de 13 px: adecuado para un dashboard denso; valorar 14–16 px en formularios.
**O-02 · Identidad.** La tipografía es la del sistema operativo y el logo es una «T» en un cuadrado; hay margen para dar más personalidad (una familia propia) sin cambiar la arquitectura.
**O-03 · Login.** Pantalla correcta (tarjeta centrada sobre fondo oscuro, iconos, mostrar contraseña, selector EN | ES); el botón usa el azul de Bootstrap (ver H-02) y el selector de idioma es muy discreto. Revisada solo a 1440 px.
**O-04 · Consola.** En la carga del login hay un 401 en `/auth/refresh` (esperado sin sesión) y un error de certificado SSL desde `https://localhost:4430` que no se investigó.
**O-05 · Pantallas no revisadas.** Informes, formularios de perfil/acción/parámetro/nodo, tema oscuro, PWA y estados de carga/vacío/error (no se provocaron).

---

## D. Recomendaciones

### Quick wins
1. Corregir el margen del `main` a <992 px (H-01).
2. Mapear `--tp-color-primary` a las variables de Bootstrap (H-02).
3. Sincronizar idioma guardado, `<html lang>` y primera carga (H-03).
4. Títulos de pestaña por ruta (H-10).
5. Subir las insignias a ≥12 px y revisar su contraste (H-09).
6. Unificar un único `nav` en la barra lateral (H-11).

### Mejoras de diseño
- Tablas responsive: scroll horizontal controlado y vista de tarjetas en móvil (H-04, H-05).
- Panel principal accionable, con tarjetas enlazadas y estados de carga/error (H-06).
- Ayuda sobre acciones deshabilitadas y selección de fila (H-07).
- Formato único de fecha y hora (H-08).
- Formularios con leyenda de obligatorios, `aria-required` y miga de la acción (H-13).

### Mejoras estructurales
- Una sola fuente de color: tokens `--tp-*` como origen y Bootstrap derivado de ellos (H-02).
- Estado de layout por breakpoint (signal/CSS) en vez de estilos en línea (H-01).
- Componente de tabla con política de anchos y densidad definida, reutilizada por todas las listas.
- Pruebas visuales (Playwright) a 390/768/1024/1440 en las listas principales, para evitar regresiones responsive.

### Largo plazo
- Revisar la identidad visual (tipografía, marca) y la documentación del sistema de diseño frente a la implementación real.
- Auditoría de accesibilidad con lector de pantalla y contraste automatizado en ambos temas.
- Reevaluar la dependencia de Bootstrap si se amplía el sistema de tokens.

---

## E. Propuesta de evolución

| Fase | Contenido | Depende de | Prioridad |
|---|---|---|---|
| 1. Desbloquear móvil/tablet | H-01, y revisión de H-04 mínima (scroll horizontal en tablas) | – | Máxima |
| 2. Fuente única de color y idioma | H-02, H-03 | – (puede ir en paralelo con la fase 1) | Alta |
| 3. Accesibilidad básica | H-09, H-10, H-11, H-12, H-13 | Fase 2 (los colores nuevos fijan los contrastes) | Alta |
| 4. Tablas y listas | H-04 completo, H-05, H-07, H-08 | Fase 1 | Media |
| 5. Panel principal | H-06 | Fase 2 | Media |
| 6. Verificación continua | Pruebas visuales por breakpoint, auditoría de pantallas no revisadas (O-05) | Fases 1–4 | Media |

Se mantiene Angular, Bootstrap recortado y la estructura `features/core/shared`; no se propone reescribir componentes, solo corregir el layout, unificar tokens y completar estados.

---

## F. Conclusión

Abordar primero **H-01**: sin él la aplicación no funciona en móvil y tablet, y el arreglo es acotado (un estilo en línea contra una media query). Después, **H-02 y H-03**, que afectan a todas las pantallas y a la percepción de calidad: un solo azul de marca y un idioma coherente. El mayor impacto global por esfuerzo viene de esas tres correcciones; las tablas responsive (H-04) y la accesibilidad (H-09, H-10) son el siguiente bloque.
