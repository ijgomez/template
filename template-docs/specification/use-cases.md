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
