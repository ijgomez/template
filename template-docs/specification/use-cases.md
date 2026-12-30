# Casos de uso

## UC-GSR-01: Buscar y abrir un registro desde el header

- **Actor:** usuario autenticado.
- **Precondición:** sesión iniciada; el usuario tiene permiso de lectura sobre al menos una entidad buscable.
- **Flujo principal:**
  1. El usuario escribe al menos 2 caracteres en el buscador global.
  2. El sistema espera 300 ms y consulta en paralelo las entidades permitidas (usuarios, parámetros, interfaces).
  3. El sistema muestra el popup de resultados agrupados por tipo.
  4. El usuario selecciona un resultado con clic o con teclado (↑/↓ y Enter).
  5. El sistema navega al detalle y cierra el popup.
- **Flujos alternativos:**
  - Sin coincidencias: se muestra el mensaje de resultados vacíos.
  - Una entidad falla: se muestran las demás y el grupo afectado indica el error (degradación elegante).
  - *Ver todos*: se abre el listado de la entidad con el filtro aplicado desde la URL.
  - `Escape`, clic fuera o campo vacío: se cierra el popup.
- **Postcondición:** el usuario ve el detalle o el listado filtrado del registro elegido.
- **Documentación:** [Buscador global](../02-functional/global-search/global-search.md).

## UC-RPT-01: Definir y probar un informe

- **Actor:** administrador con `REPORT_DEFINITION_WRITE`.
- **Precondición:** sesión iniciada; el informe existe y hay un datasource de informes configurado.
- **Flujo principal:**
  1. El administrador abre la definición del informe desde la lista de informes.
  2. Edita el JSON (filtros, consulta y columnas) y pulsa *Probar*.
  3. El sistema valida la definición y ejecuta la consulta con un límite bajo de filas sin guardar.
  4. El administrador pulsa *Guardar* y el sistema persiste la definición y la audita.
- **Flujos alternativos:**
  - Definición inválida (esquema, SQL no permitido, parámetros sin filtro, `HQL` o datasource desconocido): se muestran los errores y no se guarda.
- **Postcondición:** el informe usa la nueva definición en su siguiente ejecución.
- **Documentación:** [Definición de informes](../02-functional/reports/report-definitions.md).

## UC-RPT-02: Ejecutar y exportar un informe con definición

- **Actor:** usuario con `REPORT_READ`, `REPORT_EXECUTE` y el informe en su perfil.
- **Precondición:** el informe tiene definición.
- **Flujo principal:**
  1. El usuario abre el informe y el sistema muestra los filtros de la definición.
  2. Informa los filtros obligatorios y pulsa *Ejecutar*.
  3. El sistema ejecuta la consulta con parámetros enlazados y muestra la tabla paginada.
  4. El usuario ordena por una columna o cambia de página y el sistema relanza la ejecución en servidor.
  5. El usuario exporta a CSV y el sistema genera el fichero con la misma consulta, sin paginar.
- **Flujos alternativos:**
  - Falta un filtro obligatorio: no se ejecuta y el control se marca como inválido.
  - La exportación supera `max-export-rows`: se rechaza con un mensaje de límite.
  - Error de ejecución: mensaje genérico, sin detalle SQL.
- **Postcondición:** el usuario ve o descarga los datos; la ejecución queda registrada en el log `report.execution`.
- **Documentación:** [Definición de informes](../02-functional/reports/report-definitions.md) y [Informes](../02-functional/reports/reports.md).

## UC-SQL-01: Ejecutar SQL y consultar el resultado

- **Actor:** administrador con `SQL_EDITOR_EXECUTE`.
- **Precondición:** sesión iniciada.
- **Flujo principal:**
  1. El administrador abre *Administración > Editor SQL*, escribe o carga un script y pulsa *Ejecutar*.
  2. El sistema separa y valida las sentencias y las ejecuta en una única transacción.
  3. El sistema muestra una tabla por cada `SELECT` y un área de texto con las filas afectadas por cada `INSERT`, `UPDATE` o `DELETE`.
  4. El sistema registra la ejecución en la auditoría y en el histórico del usuario.
- **Flujos alternativos:**
  - Sentencia prohibida (DDL, `SELECT ... INTO`, `RETURNING`, no analizable): se rechaza todo el script sin ejecutar nada (400).
  - Fallo o tiempo agotado: se revierte la transacción y se muestra el error con la sentencia que falló.
  - Más filas que el límite: el resultado se muestra truncado con un aviso.
- **Postcondición:** los cambios quedan confirmados solo si todas las sentencias terminaron bien; la ejecución consta en auditoría e histórico en cualquier caso.
- **Documentación:** [Editor SQL](../02-functional/administration/sql-editor/sql-editor.md).

## UC-SQL-02: Reutilizar una ejecución anterior o un fichero SQL

- **Actor:** administrador con `SQL_EDITOR_EXECUTE`.
- **Precondición:** existe una entrada en el histórico propio o un fichero `.sql` de hasta 1 MB.
- **Flujo principal:**
  1. El administrador elige *Cargar* o *Ejecutar* en una entrada del histórico, o *Cargar fichero*.
  2. El sistema vuelca el SQL en el campo (pidiendo confirmación si ya había texto) y, solo en *Ejecutar*, lo ejecuta como una ejecución nueva.
- **Flujos alternativos:**
  - Fichero sin extensión `.sql`, demasiado grande o con más de 100000 caracteres: se rechaza con un mensaje.
  - *Eliminar* borra la entrada propia del histórico sin alterar la auditoría.
- **Postcondición:** el campo contiene el SQL elegido; el fichero no se envía al backend hasta pulsar *Ejecutar*.
- **Documentación:** [Editor SQL](../02-functional/administration/sql-editor/sql-editor.md).

## UC-JMX-01: Explorar los MBeans de la JVM y consultar uno

- **Actor:** administrador con `JMX_VIEWER_READ`.
- **Precondición:** sesión iniciada.
- **Flujo principal:**
  1. El administrador abre *Administración > Visor JMX*.
  2. El sistema muestra los dominios del `MBeanServer` local, ordenados y con su número de MBeans.
  3. El administrador expande un dominio, o escribe texto en el buscador para filtrar por `ObjectName`.
  4. El administrador selecciona un MBean y el sistema muestra su descripción, clase, atributos con valor y operaciones.
  5. El sistema registra la consulta en la auditoría, sin incluir valores.
- **Flujos alternativos:**
  - Sin la acción: la entrada del menú se oculta y el acceso directo redirige a acceso denegado (API: 403, o 401 sin autenticar).
  - MBean ya no registrado: la API responde 404 y la pantalla muestra "MBean no encontrado".
  - `ObjectName` inválido o con comodines: la API responde 400.
  - Atributo no legible o que falla: se muestra con su mensaje de error y el resto se muestra con normalidad.
  - Valor sensible, extenso o con más elementos que el límite: se muestra enmascarado (`******`) o truncado con aviso.
- **Postcondición:** no se modifica ningún atributo ni se invoca ninguna operación; la consulta consta en la auditoría.
- **Documentación:** [Visor JMX](../02-functional/administration/jmx-viewer/jmx-viewer.md).
