# Auditoría de diseño frontend (UX/UI) del dashboard, segunda ejecución

- **Alcance:** `template/dashboard` (Angular 22, Bootstrap 5.3 recortado, Bootstrap Icons, ngx-translate).
- **Versión auditada:** rama `release/2.0` con el commit `c1244102` (correcciones de la primera auditoría).
- **Tipo de trabajo:** solo análisis. No se ha modificado código ni configuración; este informe sustituye al anterior (la primera versión está en el historial de Git).
- **Criterio de referencia:** skill `design-taste-frontend`, adaptada a un dashboard empresarial. Las reglas pensadas para webs de marketing (fotografías, escenas, efectos, momentos de scroll) no se aplican a una aplicación de gestión.

## Método y cobertura

Se arrancó la aplicación local (`http://localhost:4200`, backend `:8080`), se inició sesión con el usuario semilla de desarrollo y se inspeccionó en Chromium (Playwright) con estilos calculados, DOM y capturas, a 1440, 1024, 768 y 390 px de ancho. El contraste se calculó automáticamente para todo el texto visible de cada pantalla (ratio WCAG con el primer fondo opaco del antecesor; no se evaluaron degradados ni imágenes).

| Pantalla | Ruta | Revisión visual (captura vista) | Solo métricas DOM |
|---|---|---|---|
| Login | `/login` | 390 px (métricas); 1440 px en la primera auditoría | – |
| Panel principal | `/dashboard` | 1440 | 1024, 768, 390 |
| Acciones (lista) | `/administration/security/actions` | 1440 | 1024, 768, 390 |
| Usuarios (lista, vacío, formulario de alta) | `/administration/security/users` | 1440; alta a 390 | 1024, 768, 390 |
| Auditoría | `/administration/audit` | 1440 | 1024, 768, 390 |
| Nodos de cluster | `/administration/cluster/nodes` | 1440, 390 (revisión previa) | 1024, 768, 390 |
| Monitor y configuración de interfaces, perfiles, parámetros, bloques, mi usuario, acceso denegado | ver rutas | No | Sí, a los 4 anchos |
| Informes | `/reports` | **No revisado**: redirige a `/dashboard` y no se abrió ningún informe | – |

Limitaciones:
- **Estado de error:** no se pudo comprobar. Se interceptó la respuesta de la API con un 500 pero la lista siguió mostrando datos, así que la intercepción no tuvo efecto.
- **Sin revisar:** formularios de perfil, acción, parámetro y nodo; lector de pantalla; PWA; estado de carga.
- **Idioma del navegador:** los campos de fecha muestran `dd/mm/aaaa` porque el navegador de pruebas tiene configuración regional española. Se sigue la regla del proyecto de formatear fechas según el navegador.

Convenciones: **[Confirmado]** = observado en la interfaz renderizada o en estilos calculados. **[Oportunidad]** = mejora sin fallo observable.

---

## Seguimiento posterior

- **H-14 (enlaces anidados):** corregido. Cada tarjeta lleva un único enlace en su etiqueta, extendido a toda la tarjeta, y el aviso interior es un enlace aparte; `a a` devuelve 0 en las 10 rutas medidas.
- **H-15 (contraste de insignias):** corregido. Con `bg-*-subtle text-*` ahora se usa el color de énfasis de Bootstrap; el análisis automático de contraste ya no marca ninguna insignia en las 10 rutas.
- **H-16 (contraste de botones secundarios):** corregido con `$secondary: #5c636a` en `bootstrap-custom.scss`; el análisis automático no marca ningún texto en 12 rutas.
- **H-17 (login):** título propio en el login y enlaces de idioma de 36×30 y 34×30 px. La casilla «Recordarme» sigue en 14 px, aunque su etiqueta amplía el área pulsable.
- **H-19 (controles táctiles):** por debajo de 992 px, campos, botones y botones de cabecera miden al menos 44 px en 12 rutas a 768 y 390 px, sin desbordamiento. El pie de la tabla pasa a varias líneas en móvil.
- **Siguen abiertos:** H-18, H-20, H-21.

---

## A. Resumen ejecutivo

**Valoración general: 7,2 / 10** (6,0 en la primera auditoría). Los fallos estructurales se han corregido: no hay desbordamiento horizontal a ningún ancho medido (12 rutas, 4 anchos), el azul primario es único, el idioma guardado se aplica al recargar y cada pantalla tiene título propio. Los problemas que quedan son de accesibilidad y de acabado, y uno de ellos (H-14) lo introdujo la corrección de H-06.

**Fortalezas**
- Estructura de página homogénea en todas las listas (migas, título, filtros, acciones, tabla, paginación) y adaptación correcta a 390 px: el formulario de alta ocupa el ancho y las tablas se desplazan en su contenedor.
- Foco visible en los 14 controles recorridos con Tab en Usuarios (enlace de salto, menú, buscador, notificaciones, migas, filtros). Todos los controles medidos tienen nombre accesible (0 sin nombre en las 12 rutas y 4 anchos).
- Cabeceras de tabla legibles, fechas en una línea, ayuda «Select a row to enable the actions.» bajo el contador y leyenda de campos obligatorios.
- Tokens `--tp-*` coherentes con Bootstrap (`#1d4ed8` en botones, enlaces, paginación y logo).

**Problemas principales**
1. **Insignias de tipo y estado con contraste insuficiente [Confirmado]:** `READ` en 1,68:1, `WRITE` en 1,47:1, `EXECUTE` en 3,49:1, `ERROR` en 3,39:1 (H-15).
2. **Enlaces anidados en las tarjetas del panel [Confirmado]:** la corrección de H-06 envolvió tarjetas que ya contenían enlaces (H-14).
3. **Controles de 30 px en móvil y login sin título propio [Confirmado]** (H-17, H-19).

**Nivel global:** calidad visual *buena*; UX *buena*; responsive *buena*; accesibilidad *aceptable con carencias claras*.

---

## B. Evaluación por categorías

| Categoría | Nota | Anterior | Justificación |
|---|---|---|---|
| Diseño visual | 7,5 | 7,0 | Un solo azul de marca, jerarquía clara, insignias a 12 px. Resta el contraste de las insignias semánticas (H-15) y un panel principal todavía escaso (H-06 parcial). |
| Layout y navegación | 8,0 | 6,0 | Menú, cabecera y migas estables en escritorio y móvil; título por pantalla; miga con la acción del formulario; un único `nav`. Resta el enlace visual entre migas pequeñas (H-21). |
| Consistencia de componentes | 7,0 | 6,5 | Botones y listas unificados, ayuda de selección en las 8 listas con acciones. Resta el contraste desigual entre variantes de insignia y botones (H-15, H-16) y la ausencia de estado vacío elaborado (H-20). |
| Experiencia de usuario | 7,0 | 6,0 | Pocos pasos, acciones deshabilitadas explicadas, tarjetas navegables. Resta la duplicidad de destinos dentro de las tarjetas (H-14) y el estado de error no comprobado. |
| Responsive | 7,5 | 3,0 | Sin desbordamiento de página a 1440, 1024, 768 y 390 px; tablas desplazables y legibles. Resta el tamaño de controles táctiles de 30 px (H-19). |
| Accesibilidad | 6,0 | 6,5 | Foco, nombres accesibles, landmarks y título corregidos. Baja por el contraste de insignias (H-15), los enlaces anidados (H-14), la página de login sin título (H-17) y objetivos pequeños (H-17, H-19, H-21). |
| Calidad de implementación | 7,5 | 7,0 | Variables CSS en lugar de estilos en línea, un tope de ancho de tabla calculado, i18n inicializado al arrancar. Resta el tema oscuro definido pero no accesible (H-18) y el color de las insignias repartido en plantillas y TypeScript (H-15). |

---

## C. Hallazgos

Los identificadores H-01 a H-13 de la primera auditoría figuran en la comparativa (sección E). Los hallazgos nuevos continúan la numeración.

**H-14 · Enlaces anidados en las tarjetas del panel principal**
- **Pantalla:** `/dashboard`.
- **Categoría:** Accesibilidad / Implementación.
- **Severidad:** Media.
- **Descripción:** cada tarjeta es un `<a>` que contiene, cuando hay avisos, otro `<a>` (la tarjeta de nodos con «4 inactive» y la de interfaces con «1 with error»).
- **Evidencia:** `document.querySelectorAll('a a')` devuelve 2 pares: `/administration/cluster/nodes` dentro de `/administration/cluster/nodes`, y `/interfaces/configuration` dentro de `/interfaces/monitor`. Los enlaces internos miden menos de 24 px en los 4 anchos.
- **Impacto:** HTML no válido, dos paradas de Tab por tarjeta y un destino distinto según dónde se pulse (la tarjeta de interfaces envía a Monitor, el aviso a Configuración). Es un efecto de la corrección de H-06.
- **Recomendación:** dejar un único enlace por tarjeta (por ejemplo, el título) con un área ampliada por CSS y convertir los avisos en texto, o mantener los avisos como enlaces y no envolver la tarjeta.

**H-15 · Contraste insuficiente en insignias semánticas**
- **Pantalla:** Acciones, Auditoría, Parámetros, Monitor y Configuración de interfaces, Usuarios.
- **Categoría:** Accesibilidad.
- **Severidad:** Alta.
- **Descripción:** las insignias usan `bg-info-subtle text-info`, `bg-warning-subtle text-warning` y `bg-success-subtle text-success`, que combinan el color de acento de Bootstrap con su fondo claro.
- **Evidencia (ratio, texto de 12 px):** `READ` 1,68:1 (`rgb(13,202,240)` sobre `rgb(207,244,252)`), `WRITE` 1,47:1, `INTEGER` 1,68:1, `BOOLEAN` 1,47:1, `EXECUTE` 1,68:1 en Auditoría y 3,49:1 en Acciones, `ERROR` 3,39:1, `GET/POST/PUT/DATE/SOAP/FTP/SFTP` 3,65:1, `CREATE` y `Unlocked` 3,49:1. Las clases están en `action-list.component.html`, `action-selected.component.ts` y `profile-form.component.ts`, entre otros. En la captura de Acciones, `READ` y `WRITE` se leen con dificultad.
- **Impacto:** el tipo de acción y el estado, que son la información clave de esas columnas, no se distinguen para usuarios con baja visión (WCAG 2.2 AA exige 4,5:1).
- **Recomendación:** usar las variantes `*-text-emphasis` de Bootstrap (`text-info-emphasis`, `text-warning-emphasis`, `text-success-emphasis`) o el token `--tp-color-warning-text`, y centralizar las combinaciones de insignia en una sola clase o función compartida.

**H-16 · Contraste límite en botones secundarios**
- **Pantalla:** listas (Export), mi usuario (Back), acceso denegado.
- **Categoría:** Accesibilidad.
- **Severidad:** Baja.
- **Evidencia:** texto del botón `Export` y `Back`: 4,48:1 sobre el fondo (por debajo del umbral de 4,5:1 por 0,02). El mensaje de acceso denegado (23 px, peso normal) también da 4,48:1.
- **Impacto:** margen mínimo; puede dejar de cumplir con cambios de fondo.
- **Recomendación:** oscurecer el gris secundario de los botones `btn-outline-secondary` un tono.

**H-17 · Login sin título propio y controles pequeños**
- **Pantalla:** `/login`.
- **Categoría:** Accesibilidad.
- **Severidad:** Baja.
- **Evidencia (390 px):** `document.title` es «Template Dashboard» (el título por pantalla se asigna en el layout, que el login no usa). Los enlaces de idioma `en` y `es` miden 22×20 y 18×20 px y la casilla «Recordarme» 14×14 px. Campos y botón miden 38 px. Sin desbordamiento horizontal.
- **Impacto:** pestañas indistinguibles en la pantalla de entrada y objetivos pequeños para un selector que se usa en táctil.
- **Recomendación:** título «Iniciar sesión · Template» por ruta y área pulsable mínima de 24 px (idealmente 44 px) en el selector de idioma y la casilla.

**H-18 · Tema oscuro definido pero inalcanzable**
- **Pantalla:** global.
- **Categoría:** Implementación.
- **Severidad:** Baja.
- **Evidencia:** `styles.scss` define `.tp-dark` con una paleta completa. Ninguna plantilla ni clase TypeScript aplica `tp-dark` (solo aparece en comentarios y en el CSS) y no hay control de tema en la interfaz. El login incluye un comentario sobre cómo se comportaría con `.tp-dark` activo.
- **Impacto:** código y tokens que no se pueden probar ni usar; riesgo de que se desactualicen.
- **Recomendación:** decidir si el tema oscuro es una funcionalidad prevista (añadir selector y pruebas) o retirar los tokens hasta que lo sea.

**H-19 · Controles de 30 px en móvil**
- **Pantalla:** formularios y listas a 390 px.
- **Categoría:** Responsive / Accesibilidad.
- **Severidad:** Media.
- **Evidencia (390 px, alta de usuario):** campos de formulario de 30 px de alto, botones `Cancel`/`Save` de 30 px y botón de menú móvil de 30 px, mientras que el botón de notificaciones de la cabecera mide 44 px. La clase `.tp-touch-target` (44 px) existe en `styles.scss`.
- **Impacto:** objetivos táctiles pequeños y desiguales en la misma barra.
- **Recomendación:** aplicar `min-height: 44px` a los controles de formulario y a los botones de la cabecera por debajo de 992 px (la clase auxiliar ya existe).

**H-20 · Estado vacío mínimo**
- **Pantalla:** listas sin resultados.
- **Categoría:** UX.
- **Severidad:** Baja.
- **Evidencia:** al filtrar Usuarios por un texto inexistente, la tabla muestra solo «No data available» (una fila de texto), sin icono ni sugerencia, y desaparece el pie de paginación.
- **Impacto:** el usuario no sabe si debe limpiar el filtro; el botón «Clear» está lejos de ese mensaje.
- **Recomendación:** añadir una acción «Limpiar filtros» en el propio estado vacío.

**H-21 · Enlaces de migas de 15 px de alto**
- **Pantalla:** todas las pantallas con migas.
- **Categoría:** Accesibilidad.
- **Severidad:** Baja.
- **Evidencia:** los enlaces `Administration` (87×15 px) y `Security` (50×15 px) quedan por debajo de 24 px de alto.
- **Recomendación:** aumentar el padding vertical de los enlaces de la miga.

### Oportunidades y sin verificar

**O-01 · Panel principal escaso.** Sigue habiendo tres tarjetas en un tercio de la altura. Ya enlazan al detalle, pero no hay actividad reciente ni contenido adicional.
**O-02 · Datos en español con interfaz en inglés.** «Administrador», «Usuario» y las descripciones de las acciones proceden de datos semilla, no de traducciones.
**O-03 · Fechas con ceros a la izquierda.** El formato sigue el navegador («10/1/2025 7:00:00») por regla del proyecto y por el caso TC-AUD-03.
**O-04 · Estado de error de las listas.** No comprobado: la intercepción con un 500 no tuvo efecto.
**O-05 · Orden de encabezados en «mi usuario».** La comprobación automática lo marcó, pero el área principal solo contiene `H1` y `H2`; no se identificó la causa y no se confirma como fallo.

---

## D. Recomendaciones

### Quick wins
1. Cambiar las clases de las insignias a las variantes de énfasis y definir una única clase compartida (H-15).
2. Quitar los enlaces anidados de las tarjetas (H-14).
3. Título de pestaña en la pantalla de login (H-17).
4. Oscurecer el gris de los botones secundarios (H-16).
5. Padding vertical de las migas (H-21).

### Mejoras de diseño
- Controles táctiles de 44 px por debajo de 992 px en formularios, cabecera y login (H-17, H-19).
- Estado vacío con acción para limpiar filtros (H-20).
- Contenido adicional en el panel principal (O-01).

### Mejoras estructurales
- Función o componente único para el color de las insignias de tipo y estado (H-15).
- Decidir sobre el tema oscuro (H-18).
- Prueba de contraste automatizada en los E2E (por ejemplo con axe) para evitar regresiones de H-15.

### Largo plazo
- Revisión con lector de pantalla y auditoría de pantallas no cubiertas (formularios restantes, estados de error y de carga, PWA).
- Datos semilla traducibles o neutros (O-02).

---

## E. Propuesta de evolución y comparativa con la primera auditoría

| Hallazgo anterior | Estado hoy | Evidencia |
|---|---|---|
| H-01 Layout móvil roto | Resuelto | `scrollWidth` igual al ancho de pantalla en 12 rutas a 1440, 1024, 768 y 390 px. |
| H-02 Dos azules primarios | Resuelto | Botón primario, enlaces y paginación a `rgb(29,78,216)`. |
| H-03 Idioma inconsistente | Resuelto | Interfaz, `<html lang>` y título en el idioma guardado tras recargar. Persisten datos semilla en español (O-02). |
| H-04 Tablas ilegibles | Resuelto | Ninguna celda partida por carácter en 12 rutas y 4 anchos. |
| H-05 Cabeceras truncadas | Resuelto | Sin cabeceras con puntos suspensivos. |
| H-06 Panel escaso | Parcial | Tarjetas enlazadas, pero con enlaces anidados (H-14) y poco contenido (O-01). |
| H-07 Botones deshabilitados sin explicación | Resuelto | Texto de ayuda visible bajo el contador. |
| H-08 Fechas | Parcial | Una línea por fecha; formato del navegador sin ceros (O-03). |
| H-09 Texto pequeño y contraste | Parcial | Insignias a 12 px, pero con contraste muy bajo en varias variantes (H-15). |
| H-10 Título de pestaña | Resuelto, salvo el login (H-17) | Título por pantalla en las 12 rutas autenticadas. |
| H-11 `nav` anidado | Resuelto | `aside` con un único `nav`. |
| H-12 Objetivos pequeños | Parcial | Engranaje a 28 px; persisten los de H-14, H-17, H-19 y H-21. |
| H-13 Formularios | Resuelto | Leyenda de obligatorios y miga con la acción. |

**Orden propuesto**

| Fase | Contenido | Depende de |
|---|---|---|
| 1 | H-15 y H-16 (contraste de insignias y botones) | – |
| 2 | H-14 (enlaces anidados) y H-17 (título del login) | – (puede ir en paralelo con la fase 1) |
| 3 | H-19, H-21 y objetivos del login (tamaños táctiles) | – |
| 4 | H-20 y O-01 (estado vacío y contenido del panel) | Fase 2 |
| 5 | H-18 (decisión sobre el tema oscuro) y pruebas de contraste automatizadas | Fase 1 |

Se mantiene Angular, el Bootstrap recortado y la estructura `features/core/shared`; no se propone reescribir componentes.

---

## F. Conclusión

La aplicación ha pasado de tener un layout roto en móvil a un resultado consistente en los cuatro anchos medidos. Lo primero que conviene abordar es el contraste de las insignias semánticas (H-15), porque afecta a datos clave de varias pantallas y a un criterio de accesibilidad que el proyecto fija como objetivo (WCAG 2.2 AA). Después, quitar los enlaces anidados de las tarjetas del panel (H-14), que se introdujeron al corregir H-06, y dar título propio al login. Esas tres correcciones son pequeñas y cierran los fallos confirmados de mayor impacto.
