# Requirements Document

## Introduction

Se añade un editor SQL web dentro del módulo de Administración del dashboard. El usuario escribe una o varias sentencias SQL en un campo de texto y las ejecuta contra la base de datos de la aplicación. El resultado se muestra en una sección inferior: una tabla para las sentencias `SELECT` y un área de texto para `INSERT`, `UPDATE` y `DELETE`.

Dado que ejecuta SQL arbitrario, la funcionalidad se limita a sentencias DML (`SELECT`, `INSERT`, `UPDATE`, `DELETE`), exige una acción de seguridad específica, aplica límites de filas y de tiempo, y registra cada ejecución en auditoría.

## Glossary

- **SQL_Editor**: Pantalla del dashboard, dentro de Administración, con el campo de consultas y la sección de resultados.
- **SQL_Editor_API**: Endpoint REST del backend (`webapp`) que recibe el texto SQL y delega en el SQL_Editor_Service.
- **SQL_Editor_Service**: Servicio de negocio del backend (`core`) que valida, clasifica y ejecuta las sentencias.
- **Statement**: Sentencia SQL individual extraída del texto introducido, separada de las demás por `;`.
- **Query_Statement**: Statement de tipo `SELECT` que devuelve filas.
- **Update_Statement**: Statement de tipo `INSERT`, `UPDATE` o `DELETE` que devuelve un número de filas afectadas.
- **Forbidden_Statement**: Statement que no es `SELECT`, `INSERT`, `UPDATE` ni `DELETE` (por ejemplo DDL como `DROP`, `ALTER`, `TRUNCATE`, `CREATE`, o `GRANT`, `CALL`, `COPY`).
- **Execution_Result**: Resultado de un Statement: columnas y filas para un Query_Statement, o recuento de filas afectadas para un Update_Statement, o el error producido.
- **SQL_Execute_Action**: Acción de seguridad `SQL_EDITOR_EXECUTE` que autoriza el uso del SQL_Editor.
- **Max_Rows**: Número máximo de filas devueltas por un Query_Statement. Valor por defecto: 1000.
- **Statement_Timeout**: Tiempo máximo de ejecución de un Statement. Valor por defecto: 30 segundos.
- **Audit_Service**: Mecanismo existente de auditoría de operaciones de administración.
- **Execution**: Cada petición de ejecución de un texto SQL, con independencia de su resultado (correcto, rechazado o fallido).
- **SQL_History**: Registro persistente en base de datos de las Executions realizadas por cada usuario.
- **History_Entry**: Elemento de la SQL_History con el texto SQL, el usuario, la fecha, el resultado global y la duración.
- **SQL_File**: Fichero local con extensión `.sql` y codificación UTF-8 que contiene texto SQL.
- **Max_File_Size**: Tamaño máximo de un SQL_File cargable. Valor por defecto: 1 MB.
- **Administration_Menu**: Menú de navegación lateral del dashboard, sección Administración.

## Requirements

### Requirement 1: Acceso desde Administración

**User Story:** Como administrador, quiero acceder al editor SQL desde el menú de Administración, para consultar y modificar datos sin salir de la aplicación.

#### Acceptance Criteria

1. WHERE el usuario posee la SQL_Execute_Action, THE Administration_Menu SHALL mostrar la entrada "Editor SQL".
2. WHEN el usuario selecciona la entrada "Editor SQL", THE SQL_Editor SHALL mostrarse en la ruta `/administration/sql-editor`.
3. IF el usuario no posee la SQL_Execute_Action, THEN THE Administration_Menu SHALL ocultar la entrada "Editor SQL".
4. IF el usuario sin la SQL_Execute_Action accede directamente a la ruta del SQL_Editor, THEN THE SQL_Editor SHALL redirigirlo a la página de acceso denegado.

### Requirement 2: Campo de consultas

**User Story:** Como administrador, quiero un campo donde escribir una o varias consultas, para ejecutarlas de una sola vez.

#### Acceptance Criteria

1. THE SQL_Editor SHALL mostrar un campo de texto multilínea para introducir el SQL.
2. THE SQL_Editor SHALL mostrar un botón "Ejecutar".
3. WHILE el campo de texto esté vacío o contenga solo espacios, THE SQL_Editor SHALL mantener deshabilitado el botón "Ejecutar".
4. WHILE una ejecución esté en curso, THE SQL_Editor SHALL mantener deshabilitado el botón "Ejecutar" y mostrar un indicador de progreso.
5. THE SQL_Editor SHALL mostrar un botón "Limpiar" que vacíe el campo de texto y la sección de resultados.
6. WHEN el usuario pulsa Ctrl+Enter (o Cmd+Enter) con el foco en el campo de texto, THE SQL_Editor SHALL ejecutar el SQL introducido.

### Requirement 3: Validación y clasificación de sentencias

**User Story:** Como administrador, quiero que el backend separe y valide las sentencias, para ejecutar solo operaciones permitidas.

#### Acceptance Criteria

1. WHEN el SQL_Editor_Service recibe un texto SQL, THE SQL_Editor_Service SHALL dividirlo en Statements por el carácter `;` sin considerar los `;` contenidos en literales de texto, identificadores entrecomillados ni comentarios.
2. THE SQL_Editor_Service SHALL ignorar los Statements vacíos y los comentarios sueltos.
3. THE SQL_Editor_Service SHALL clasificar cada Statement como Query_Statement, Update_Statement o Forbidden_Statement según su primera palabra clave.
4. IF el texto contiene al menos un Forbidden_Statement, THEN THE SQL_Editor_Service SHALL rechazar la petición completa sin ejecutar ningún Statement y responder con un error que identifique el Statement rechazado.
5. IF el texto no contiene ningún Statement tras ignorar vacíos y comentarios, THEN THE SQL_Editor_API SHALL responder con un error 400.
6. IF un Statement `SELECT` contiene `INTO` o la cláusula `FOR UPDATE`, THEN THE SQL_Editor_Service SHALL tratarlo como un Forbidden_Statement y rechazar la petición completa sin ejecutar ningún Statement.

### Requirement 4: Ejecución controlada

**User Story:** Como administrador, quiero que las sentencias se ejecuten de forma controlada, para evitar efectos parciales y consumos excesivos.

#### Acceptance Criteria

1. WHEN el SQL_Editor_Service ejecuta varios Statements, THE SQL_Editor_Service SHALL ejecutarlos secuencialmente en el orden en que fueron escritos.
2. THE SQL_Editor_Service SHALL ejecutar todos los Statements de una petición dentro de una única transacción.
3. IF un Statement falla, THEN THE SQL_Editor_Service SHALL revertir la transacción, detener la ejecución y devolver el error del Statement fallido junto con los resultados de los Statements previos marcados como revertidos.
4. WHEN todos los Statements finalizan sin error, THE SQL_Editor_Service SHALL confirmar la transacción.
5. THE SQL_Editor_Service SHALL aplicar el Statement_Timeout a cada Statement.
6. IF un Statement supera el Statement_Timeout, THEN THE SQL_Editor_Service SHALL cancelarlo, revertir la transacción y devolver un error de tiempo agotado.
7. THE SQL_Editor_Service SHALL devolver como máximo Max_Rows filas por Query_Statement.
8. IF un Query_Statement produce más filas que Max_Rows, THEN THE SQL_Editor_Service SHALL indicar en el Execution_Result que el resultado está truncado.
9. THE SQL_Editor_Service SHALL leer Max_Rows y Statement_Timeout de propiedades de configuración con el prefijo `template`.

### Requirement 5: Resultados de consultas

**User Story:** Como administrador, quiero ver los resultados de las consultas en una tabla, para leer los datos con claridad.

#### Acceptance Criteria

1. WHEN un Query_Statement finaliza correctamente, THE SQL_Editor SHALL mostrar su Execution_Result en una tabla con una columna por cada columna devuelta y una fila por cada fila devuelta.
2. WHEN un valor devuelto es nulo, THE SQL_Editor SHALL mostrarlo con un texto distinguible de una cadena vacía.
3. WHEN un Query_Statement no devuelve filas, THE SQL_Editor SHALL mostrar los nombres de columna y un mensaje de "Sin resultados".
4. WHEN el Execution_Result de un Query_Statement está truncado, THE SQL_Editor SHALL mostrar un aviso con el valor de Max_Rows aplicado.
5. THE SQL_Editor SHALL mostrar el número de filas devueltas y el tiempo de ejecución de cada Query_Statement.

### Requirement 6: Resultados de modificaciones

**User Story:** Como administrador, quiero ver el resultado de inserciones, actualizaciones y borrados en un área de texto, para confirmar su efecto.

#### Acceptance Criteria

1. WHEN un Update_Statement finaliza correctamente, THE SQL_Editor SHALL mostrar en un área de texto de solo lectura el tipo de sentencia y el número de filas afectadas.
2. WHEN se ejecutan varios Statements, THE SQL_Editor SHALL mostrar un bloque de resultado por Statement en el mismo orden de ejecución, tabla para Query_Statement y área de texto para Update_Statement.
3. THE SQL_Editor SHALL mostrar el tiempo de ejecución de cada Update_Statement.

### Requirement 7: Gestión de errores

**User Story:** Como administrador, quiero ver mensajes de error claros, para corregir el SQL.

#### Acceptance Criteria

1. IF el backend devuelve un error de validación o de ejecución, THEN THE SQL_Editor SHALL mostrar el mensaje de error en un área de texto de solo lectura dentro de la sección de resultados.
2. IF un Statement falla, THEN THE SQL_Editor SHALL indicar qué Statement (posición y texto) produjo el error.
3. IF la transacción se revierte, THEN THE SQL_Editor SHALL indicar que no se ha aplicado ningún cambio.
4. IF la ejecución produce un error, THEN THE SQL_Editor_API SHALL devolver siempre un mensaje de error de la base de datos y SHALL omitir las trazas de pila.

### Requirement 8: Seguridad y auditoría

**User Story:** Como responsable de seguridad, quiero que solo usuarios autorizados ejecuten SQL y que quede trazabilidad, para controlar el uso de una función de alto riesgo.

#### Acceptance Criteria

1. THE SQL_Editor_API SHALL exigir la SQL_Execute_Action para atender cualquier petición.
2. IF el usuario no posee la SQL_Execute_Action, THEN THE SQL_Editor_API SHALL responder con un error 403.
3. IF la petición no está autenticada, THEN THE SQL_Editor_API SHALL responder con un error 401 sin evaluar la SQL_Execute_Action.
4. WHEN se realiza una Execution, THE Audit_Service SHALL crear un registro de auditoría con el usuario, la fecha, el texto SQL recibido y el resultado global (correcto, rechazado o fallido).
5. THE Audit_Service SHALL crear el registro de auditoría también cuando la Execution es rechazada por contener un Forbidden_Statement o falla y se revierte.
6. THE Audit_Service SHALL omitir los datos de las filas devueltas en el registro de auditoría.
7. THE Liquibase changelog SHALL incluir la SQL_Execute_Action y, en el contexto `local`, su asignación al perfil Administrador.
8. THE SQL_Editor_Service SHALL limitar el texto SQL aceptado a 100000 caracteres.

### Requirement 9: Accesibilidad e internacionalización

**User Story:** Como usuario del dashboard, quiero que la pantalla sea accesible y esté traducida, para usarla igual que el resto de pantallas.

#### Acceptance Criteria

1. THE SQL_Editor SHALL mostrar todos los textos mediante claves de i18n en los idiomas soportados por el dashboard.
2. THE SQL_Editor SHALL cumplir el nivel WCAG 2.2 AA, incluyendo etiqueta asociada al campo de texto y anuncio de resultados y errores a lectores de pantalla.
3. THE SQL_Editor SHALL asignar atributos `data-testid` a los elementos interactivos y a los bloques de resultado.
4. WHILE el ancho de la pantalla sea reducido, THE SQL_Editor SHALL permitir desplazamiento horizontal de la tabla de resultados sin romper el layout.

### Requirement 10: Histórico de ejecuciones

**User Story:** Como administrador, quiero conservar lo que he ejecutado, para volver a ejecutarlo en el futuro.

#### Acceptance Criteria

1. WHEN se realiza una Execution, THE SQL_Editor_Service SHALL guardar una History_Entry en la SQL_History con el texto SQL completo, el usuario, la fecha, el resultado global y la duración.
2. THE SQL_Editor_Service SHALL guardar la History_Entry también cuando la Execution es rechazada o falla.
3. THE SQL_Editor_Service SHALL guardar la History_Entry fuera de la transacción de los Statements, de modo que la reversión de estos no elimine la History_Entry.
4. THE SQL_Editor_Service SHALL omitir los datos de las filas devueltas en la History_Entry.
5. THE SQL_Editor SHALL mostrar un panel "Histórico" con las History_Entry del usuario autenticado, ordenadas de la más reciente a la más antigua y paginadas.
6. THE SQL_Editor_API SHALL devolver únicamente las History_Entry del usuario autenticado.
7. WHEN el usuario selecciona "Cargar" en una History_Entry, THE SQL_Editor SHALL volcar su texto SQL en el campo de texto sin ejecutarlo.
8. WHEN el usuario selecciona "Ejecutar" en una History_Entry, THE SQL_Editor SHALL volcar su texto SQL en el campo de texto y ejecutarlo como una nueva Execution.
9. WHEN el usuario elimina una History_Entry propia, THE SQL_Editor_Service SHALL borrarla de la SQL_History sin alterar el registro de auditoría.
10. IF el usuario intenta eliminar una History_Entry de otro usuario, THEN THE SQL_Editor_API SHALL responder con un error 404.
11. THE SQL_Editor_API SHALL ordenar el histórico solo por campos de una lista permitida y responder 400 ante cualquier otro campo de ordenación.

### Requirement 11: Carga de ficheros SQL

**User Story:** Como administrador, quiero cargar un fichero SQL, para ejecutarlo posteriormente sin copiar y pegar.

#### Acceptance Criteria

1. THE SQL_Editor SHALL mostrar un botón "Cargar fichero" que abra el selector de ficheros del navegador.
2. WHEN el usuario selecciona un SQL_File válido, THE SQL_Editor SHALL volcar su contenido en el campo de texto sin ejecutarlo.
3. WHEN el campo de texto ya contiene SQL, THE SQL_Editor SHALL pedir confirmación antes de reemplazar su contenido con el del SQL_File.
4. IF el fichero seleccionado no tiene extensión `.sql`, THEN THE SQL_Editor SHALL rechazarlo y mostrar un mensaje de error.
5. IF el fichero seleccionado supera Max_File_Size, THEN THE SQL_Editor SHALL rechazarlo y mostrar un mensaje de error con el tamaño máximo permitido.
6. IF el contenido del SQL_File supera el límite de caracteres aceptado por el SQL_Editor_Service, THEN THE SQL_Editor SHALL rechazarlo inmediatamente tras leerlo, sin volcarlo en el campo de texto, y mostrar un mensaje de error.
7. THE SQL_Editor SHALL leer el SQL_File en el navegador, sin enviarlo al backend hasta que el usuario pulse "Ejecutar".
8. WHEN el usuario pulsa "Ejecutar" tras cargar un SQL_File, THE SQL_Editor SHALL tratar el contenido como cualquier otro texto SQL.

### Requirement 12: Documentación y pruebas

**User Story:** Como mantenedor, quiero documentación y pruebas, para sostener la funcionalidad en el tiempo.

#### Acceptance Criteria

1. THE SQL_Editor SHALL disponer de un documento funcional en `template-docs/02-functional/administration/` con el formato de secciones del proyecto.
2. THE SQL_Editor_Service SHALL disponer de pruebas unitarias para la separación, clasificación, rechazo de Forbidden_Statement, límites y reversión.
3. THE SQL_Editor_API SHALL disponer de pruebas de controlador para los códigos 200, 400, 401 y 403.
4. THE SQL_Editor SHALL disponer de pruebas unitarias del componente y una prueba E2E del flujo de ejecución de un `SELECT` y de un `UPDATE`.
5. THE SQL_History SHALL disponer de pruebas de integración con PostgreSQL (Testcontainers) que verifiquen la persistencia, el filtrado por usuario y la conservación de la History_Entry tras una reversión.
6. THE SQL_Editor SHALL disponer de pruebas unitarias de la carga de SQL_File (extensión, tamaño y confirmación de reemplazo) y de la recarga y reejecución desde el histórico.
