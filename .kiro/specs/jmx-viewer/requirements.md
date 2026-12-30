# Requirements Document

## Introduction

Se añade un visualizador de objetos JMX dentro del módulo de Administración del dashboard. Permite explorar, en modo solo lectura, los MBeans registrados en la JVM del nodo que atiende la petición: dominios, MBeans, atributos y operaciones disponibles.

La funcionalidad no modifica atributos ni invoca operaciones. Exige una acción de seguridad específica, limita el tamaño de los valores devueltos, enmascara valores sensibles y registra cada consulta en auditoría. Consulta únicamente la JVM local del nodo; la consulta de otros nodos del cluster queda fuera de alcance.

## Glossary

- **JMX_Viewer**: Pantalla del dashboard, dentro de Administración, que muestra el árbol de MBeans y el detalle del MBean seleccionado.
- **JMX_Viewer_API**: Endpoints REST de solo lectura del backend (`webapp`) que delegan en el JMX_Viewer_Service.
- **JMX_Viewer_Service**: Servicio de negocio del backend (`core`) que consulta el MBean_Server local.
- **MBean_Server**: Servidor de MBeans de la plataforma de la JVM local (`ManagementFactory.getPlatformMBeanServer()`).
- **MBean**: Objeto gestionado registrado en el MBean_Server e identificado por un Object_Name.
- **Object_Name**: Nombre único de un MBean con formato `dominio:clave=valor[,clave=valor...]`.
- **Domain**: Parte del Object_Name anterior a `:`, que agrupa MBeans (por ejemplo `java.lang`).
- **MBean_Attribute**: Atributo de un MBean con nombre, tipo, valor, y marcas de legible y escribible.
- **MBean_Operation**: Operación de un MBean con nombre, tipo de retorno y parámetros. El JMX_Viewer solo la lista.
- **Composite_Value**: Valor de atributo de tipo compuesto, tabular, mapa, colección o array.
- **Sensitive_Attribute**: MBean_Attribute cuyo nombre coincide con un patrón de dato sensible (por ejemplo `password`, `secret`, `token`, `credential`, `key`).
- **Masked_Value**: Valor fijo `******` que sustituye al valor real de un Sensitive_Attribute.
- **Max_Value_Length**: Longitud máxima de la representación textual de un valor de atributo. Valor por defecto: 10000 caracteres.
- **Max_Collection_Items**: Número máximo de elementos de un Composite_Value devueltos. Valor por defecto: 500.
- **JMX_Read_Action**: Acción de seguridad `JMX_VIEWER_READ` que autoriza el uso del JMX_Viewer.
- **Audit_Service**: Mecanismo existente de auditoría de operaciones de administración.
- **Administration_Menu**: Menú de navegación lateral del dashboard, sección Administración.

## Requirements

### Requirement 1: Acceso desde Administración

**User Story:** Como administrador, quiero acceder al visualizador JMX desde el menú de Administración, para inspeccionar el estado de la JVM sin herramientas externas.

#### Acceptance Criteria

1. WHERE el usuario posee la JMX_Read_Action, THE Administration_Menu SHALL mostrar la entrada "Visualizador JMX".
2. WHEN el usuario selecciona la entrada "Visualizador JMX", THE JMX_Viewer SHALL mostrarse en la ruta `/administration/jmx-viewer`.
3. IF el usuario no posee la JMX_Read_Action, THEN THE Administration_Menu SHALL ocultar la entrada "Visualizador JMX".
4. IF el usuario sin la JMX_Read_Action accede directamente a la ruta del JMX_Viewer, THEN THE JMX_Viewer SHALL redirigirlo a la página de acceso denegado.

### Requirement 2: Seguridad y solo lectura

**User Story:** Como responsable de seguridad, quiero que el acceso JMX sea de solo lectura y esté protegido, para que no se pueda alterar la JVM desde la aplicación.

#### Acceptance Criteria

1. THE JMX_Viewer_API SHALL exponer únicamente endpoints con método GET.
2. IF una petición a la JMX_Viewer_API usa un método distinto de GET, THEN THE JMX_Viewer_API SHALL responder con un error 405.
3. IF el usuario que invoca la JMX_Viewer_API no posee la JMX_Read_Action, THEN THE JMX_Viewer_API SHALL responder con un error 403.
4. IF la petición a la JMX_Viewer_API no está autenticada, THEN THE JMX_Viewer_API SHALL responder con un error 401.
5. THE JMX_Viewer_Service SHALL limitarse a leer MBean_Attribute y metadatos del MBean_Server, sin invocar MBean_Operation ni modificar MBean_Attribute.
6. THE JMX_Read_Action SHALL estar disponible para asignarse a perfiles en la gestión de seguridad existente.

### Requirement 3: Árbol de dominios y MBeans

**User Story:** Como administrador, quiero ver los dominios y MBeans en un árbol, para localizar rápidamente el objeto que me interesa.

#### Acceptance Criteria

1. WHEN el JMX_Viewer se abre, THE JMX_Viewer SHALL mostrar la lista de Domains registrados en el MBean_Server ordenada alfabéticamente.
2. WHEN el usuario expande un Domain, THE JMX_Viewer SHALL mostrar los MBeans de ese Domain ordenados alfabéticamente por Object_Name.
3. THE JMX_Viewer SHALL mostrar junto a cada Domain el número de MBeans que contiene.
4. WHEN el usuario escribe texto en el campo de búsqueda, THE JMX_Viewer SHALL mostrar únicamente los MBeans cuyo Object_Name contiene el texto, sin distinguir mayúsculas de minúsculas.
5. IF ningún MBean coincide con el texto de búsqueda, THEN THE JMX_Viewer SHALL mostrar un mensaje indicando que no hay resultados.
6. WHEN el usuario pulsa el botón "Actualizar", THE JMX_Viewer SHALL recargar el árbol desde el MBean_Server.

### Requirement 4: Detalle de un MBean

**User Story:** Como administrador, quiero ver los atributos y operaciones de un MBean, para conocer su estado y capacidades.

#### Acceptance Criteria

1. WHEN el usuario selecciona un MBean, THE JMX_Viewer SHALL mostrar su Object_Name, su descripción y su nombre de clase.
2. WHEN el usuario selecciona un MBean, THE JMX_Viewer SHALL mostrar una tabla de MBean_Attribute con nombre, tipo, valor y marca de escribible.
3. WHEN el usuario selecciona un MBean, THE JMX_Viewer SHALL mostrar una lista de MBean_Operation con nombre, tipo de retorno y parámetros.
4. THE JMX_Viewer SHALL presentar las MBean_Operation únicamente como información, sin controles que permitan invocarlas.
5. THE JMX_Viewer SHALL presentar todos los MBean_Attribute en modo solo lectura, incluidos los marcados como escribibles.
6. IF el MBean seleccionado ya no está registrado en el MBean_Server, THEN THE JMX_Viewer_API SHALL responder con un error 404 y THE JMX_Viewer SHALL mostrar un mensaje indicando que el MBean no existe.
7. IF el Object_Name recibido por la JMX_Viewer_API no tiene un formato válido, THEN THE JMX_Viewer_API SHALL responder con un error 400.
8. WHEN el usuario pulsa el botón "Actualizar" con un MBean seleccionado, THE JMX_Viewer SHALL recargar los valores de sus MBean_Attribute.

### Requirement 5: Presentación de valores

**User Story:** Como administrador, quiero ver los valores de atributos complejos de forma legible, para interpretar métricas como memoria o hilos.

#### Acceptance Criteria

1. THE JMX_Viewer_Service SHALL convertir el valor de cada MBean_Attribute a una representación serializable en JSON.
2. WHEN el valor de un MBean_Attribute es un Composite_Value, THE JMX_Viewer SHALL mostrarlo de forma estructurada con sus claves y valores.
3. IF un Composite_Value contiene más elementos que Max_Collection_Items, THEN THE JMX_Viewer_Service SHALL devolver solo los primeros Max_Collection_Items elementos e indicar que el valor está truncado.
4. IF la representación textual de un valor supera Max_Value_Length, THEN THE JMX_Viewer_Service SHALL truncarla a Max_Value_Length caracteres e indicar que el valor está truncado.
5. IF la lectura de un MBean_Attribute produce una excepción o no está soportada, THEN THE JMX_Viewer_Service SHALL devolver ese atributo con un mensaje de error y continuar con el resto de atributos del MBean.
6. WHEN el valor de un MBean_Attribute es nulo, THE JMX_Viewer SHALL mostrar el texto "null".

### Requirement 6: Protección de datos sensibles

**User Story:** Como responsable de seguridad, quiero que los secretos no se muestren, para evitar fugas de credenciales a través del visualizador.

#### Acceptance Criteria

1. WHEN un MBean_Attribute es un Sensitive_Attribute, THE JMX_Viewer_Service SHALL devolver el Masked_Value en lugar del valor real.
2. THE JMX_Viewer_Service SHALL aplicar la comparación del nombre con los patrones sensibles sin distinguir mayúsculas de minúsculas.
3. WHERE un valor de un Composite_Value tiene una clave que coincide con un patrón sensible, THE JMX_Viewer_Service SHALL devolver el Masked_Value para ese valor.
4. THE JMX_Viewer_Service SHALL obtener la lista de patrones sensibles de la configuración, con un conjunto por defecto que incluya `password`, `secret`, `token`, `credential` y `key`.

### Requirement 7: Auditoría

**User Story:** Como responsable de seguridad, quiero que las consultas JMX queden registradas, para mantener la trazabilidad de los accesos.

#### Acceptance Criteria

1. WHEN el usuario consulta el detalle de un MBean, THE Audit_Service SHALL registrar el usuario, la fecha y el Object_Name consultado.
2. THE Audit_Service SHALL registrar las consultas JMX sin incluir los valores de los MBean_Attribute.
3. WHEN el usuario consulta el árbol de dominios y MBeans, THE Audit_Service SHALL registrar el usuario y la fecha de la consulta.
4. IF la consulta de un MBean falla, THEN THE Audit_Service SHALL registrar el fallo junto con el Object_Name.

### Requirement 8: Interfaz y accesibilidad

**User Story:** Como administrador, quiero una pantalla coherente con el resto del dashboard, para usarla sin curva de aprendizaje.

#### Acceptance Criteria

1. THE JMX_Viewer SHALL utilizar los componentes compartidos y el estilo visual existentes del dashboard.
2. THE JMX_Viewer SHALL tener todas sus etiquetas y mensajes disponibles en los idiomas soportados por la internacionalización del dashboard.
3. WHILE una consulta al backend esté en curso, THE JMX_Viewer SHALL mostrar un indicador de progreso.
4. IF la JMX_Viewer_API responde con un error, THEN THE JMX_Viewer SHALL mostrar un mensaje de error comprensible mediante el mecanismo de notificación de errores existente.
5. THE JMX_Viewer SHALL permitir navegar el árbol y la tabla de atributos con teclado y cumplir WCAG 2.2 AA.
6. WHILE el ancho de pantalla sea el de un dispositivo móvil, THE JMX_Viewer SHALL mostrar el árbol y el detalle en vistas apiladas.
7. WHEN el puntero se sitúa sobre un elemento pulsable del árbol (Domain o MBean), THE JMX_Viewer SHALL mostrar el cursor de mano.
8. THE JMX_Viewer SHALL presentar la tabla de MBean_Attribute con el mismo estilo visual que las tablas de datos (datatable) del resto del dashboard.

### Requirement 9: Documentación

**User Story:** Como desarrollador, quiero la funcionalidad documentada según el estándar del proyecto, para mantenerla y probarla.

#### Acceptance Criteria

1. THE JMX_Viewer SHALL disponer de un documento funcional en `template-docs/02-functional/administration/` con las secciones Requisitos, Parte funcional, Parte técnica y Pruebas.
2. THE documento funcional del JMX_Viewer SHALL estar enlazado desde los índices de documentación funcional existentes.
3. THE JMX_Viewer SHALL disponer de casos de prueba con trazabilidad en la especificación de pruebas del proyecto.
