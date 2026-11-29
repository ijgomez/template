# Requirements Document

## Introduction

Hoy los informes se asignan **a cada usuario** mediante la tabla `user2report` (entidad `User2Report`), y el formulario de usuario permite elegir los informes de cada cuenta (`UserDTO.reportIds`). Esta feature mueve la asociación al **perfil**: cada perfil tendrá asociada una lista de informes (tabla `profile2report`) y un usuario podrá ver y ejecutar los informes de su perfil. Desaparece la asociación directa usuario–informe.

### Análisis del estado actual (puntos afectados)

| Capa | Elementos actuales afectados |
|------|------------------------------|
| Domain (entidades) | `User2Report`, `User2ReportPK`, `User.userReports`, `Report.userReports`; `Profile` no tiene informes. Test `User2ReportPKTest`. |
| Domain (DTO) | `UserDTO.reportIds` (se elimina); `ProfileDTO` no tiene `reportIds` (se añade, igual que `actionIds`). |
| Domain (Liquibase XML) | `migrations/v1.0.0/20250106-create-user2report-table.xml` (inmutable). Semilla `data/v1.0.0/20250117-seed-local-reports.xml` (changeset `20250117-seed-local-admin-reports` inserta en `user2report`). Includes en `db.changelog-master.xml` y `db.changelog-local.xml`. |
| Core | `User2ReportRepository`; `ReportService.findByUser` y `validateUserAccess` (usados por `getFilters`, `execute`, `export`); `UserService` (`validateNoDuplicateReports`, `saveUserReportAssociations`, `update`, `delete`, `toDTO`); `ProfileService` (create/update/findById/delete, `toDTO`) y `Profile2ActionRepository` como patrón a replicar. |
| Webapp | `ReportController` (`GET /api/v1/reports`, `/all`, `/search`, `/{id}/filters`, `/{id}/execute`, `/{id}/export/{format}`); `ProfileController`; `UserController`; `SecurityConfig` (reglas de `/reports/**` y `/profiles/**`); `GrantAuthorityChecker` (`PROFILE_GRANT`, `USER_GRANT`); `@Auditable` en `ProfileService`/`UserService`. |
| Dashboard | `profile-form` (sin sección de informes), `user-form` (sección `user-reports` con `tp-report-selected-list`), `user-list` y `user-me` (usan `reportIds`), `user.model.ts` (`reportIds`, `ReportRef`), `user.service.ts` (`getReports`), `profile.model.ts`, servicio de perfiles, `layout.component.ts` (menú lateral con `findUserReports`), i18n `es.json`/`en.json` (`users.form.*Report*`). |
| Pruebas | Backend: `ReportServiceTest`, `UserServiceTest`, `UserServiceDuplicateReportsPropertyTest`, `UserServiceCrudRoundTripPropertyTest`, `UserServiceUniquenessPropertyTest`, `SystemManagedTimestampsPropertyTest`, `PaginationMetadataConsistencyPropertyTest`, `ReportAccessIntegrationTest`, `GrantSecurityIntegrationTest`, `UserControllerTest`, `ReportControllerTest`, `ProfileService*Test`. Frontend (Vitest): specs de `user-form`, `user-list`, `user-me`, `profile-form`, `profile-list`, `user.service`, `report.service`. E2E Playwright: `e2e/tests/administration/users.spec.ts` (TC-USR-11), `profiles.spec.ts`, `reports/reports.spec.ts` (TC-RPT-*), `e2e/pages/users.page.ts`, `e2e/pages/profiles` y `e2e/fixtures/api-client.ts` (`reportIds` en alta de usuario). |
| Documentación | `template-docs/02-functional/reports/reports.md` (RF-RPT-6, TC-RPT-*), `02-functional/administration/security/users.md` (RF-USR-8, TC-USR-11), `.../profiles.md` (RF-PRO-*, TC-PRO-*), `03-technical/backend/database-model.md`, `03-technical/backend/security.md`, `03-technical/backend/api.md`, `03-technical/frontend/navigation.md`, `specification/data-model.md`, `specification/glossary.md`, `02-functional/README.md`. |

### Decisiones y supuestos

- **Cardinalidad usuario–perfil.** El modelo actual es N:1 (`User.profile`, un único perfil por usuario). Por tanto, "unión de los informes de sus perfiles" equivale hoy a "los informes del perfil del usuario". Si en el futuro un usuario pudiera tener varios perfiles, la regla seguiría siendo la unión de los informes de todos ellos. Esta feature no cambia la cardinalidad usuario–perfil.
- **Nomenclatura de columnas.** Se aplica la convención vigente del proyecto: en base de datos las columnas de clave foránea terminan en `_fk` (`profile_fk`, `report_fk`) y los campos Java terminan en `Id` (`profileId`, `reportId`). La petición menciona el sufijo `_fk_java_id`; se interpreta como esta convención. Las restricciones siguen el patrón `profile2report_profile_FK`, `profile2report_report_FK` y `profile2report_profile_fk_report_fk_UK`.
- **Liquibase.** Los changesets ya aplicados son inmutables: no se edita `20250106-create-user2report-table.xml`. Todo el cambio se hace con changesets nuevos en `migrations/v2.0.0` y `data/v2.0.0`, en formato XML, con `${schemaName}`, `${tablespaceData}` y `${tablespaceIndex}`.
- **Pérdida de asociaciones sin perfil.** Un usuario sin perfil (`profile_fk` nulo) con informes en `user2report` no tiene destino de migración. Esas asociaciones se descartan y no se consideran un error de migración.
- **Ampliación de acceso por compartir perfil.** Si dos usuarios con el mismo perfil tenían informes distintos, tras la migración ambos verán la unión de los informes de los dos. Es una consecuencia inherente del cambio de modelo y se documenta en las notas de versión.
- **Contrato de API.** `UserDTO.reportIds` se elimina y `ProfileDTO.reportIds` se añade. Es un cambio incompatible para clientes externos de `/api/v1/administration/**` (usuarios y perfiles).
- **Fuera de alcance.** No se cambia la cardinalidad usuario–perfil, la ejecución real de informes (sigue siendo placeholder), las acciones `REPORT_READ`/`REPORT_EXECUTE` ni el modelo de la entidad `Report`.

## Glossary

- **Sistema**: plataforma Template (backend Spring Boot + dashboard Angular).
- **Backend**: módulos `domain`, `core` y `webapp` del Sistema.
- **Dashboard**: aplicación Angular del Sistema (módulo `dashboard`).
- **Perfil**: entidad `Profile` que agrupa acciones y, tras esta feature, informes.
- **Informe**: entidad `Report` ejecutable y exportable por los usuarios.
- **Usuario**: entidad `User`, que tiene como máximo un Perfil.
- **Asociacion_Perfil_Informe**: fila de la tabla `profile2report` (entidad `Profile2Report`, clave compuesta `Profile2ReportPK`) que vincula un Perfil con un Informe.
- **Asociacion_Usuario_Informe**: fila de la tabla `user2report` (entidad `User2Report`) que vincula un Usuario con un Informe. Se elimina en esta feature.
- **Informes_Visibles**: conjunto de Informes asociados al Perfil del Usuario autenticado.
- **Report_Service**: servicio `ReportService` del módulo `core`.
- **Profile_Service**: servicio `ProfileService` del módulo `core`.
- **User_Service**: servicio `UserService` del módulo `core`.
- **Report_API**: controlador REST `ReportController` bajo `/api/v1/reports`.
- **Profile_API**: controlador REST `ProfileController` bajo `/api/v1/administration/profiles`.
- **User_API**: controlador REST `UserController` bajo `/api/v1/administration/users`.
- **Security_Config**: clase `SecurityConfig` del módulo `webapp`.
- **Migracion_Liquibase**: conjunto de changesets XML nuevos del módulo `domain` que implementan esta feature.
- **Audit_Service**: mecanismo de auditoría basado en `@Auditable` y `AuditAspect`.
- **Formulario_Perfil**: pantalla de alta y edición de Perfil del Dashboard (`profile-form`).
- **Formulario_Usuario**: pantalla de alta y edición de Usuario del Dashboard (`user-form`).
- **Selector_Informes**: componente reutilizable `tp-report-selected-list`.
- **PROFILE_GRANT**: acción que autoriza a conceder o revocar permisos de un Perfil (SEC-07).
- **Catalogo_Informes**: endpoints `GET /api/v1/reports/all` y `GET /api/v1/reports/search`.
- **Suite_Pruebas**: pruebas unitarias, de propiedades, de integración y E2E del Sistema.
- **Documentacion**: ficheros Markdown bajo `template-docs/`.

## Requirements

### Requirement 1: Modelo de datos perfil–informe

**User Story:** Como administrador de seguridad, quiero que cada perfil tenga asociada una lista de informes, para gestionar el acceso a informes por perfil y no cuenta a cuenta.

#### Acceptance Criteria

1. THE Backend SHALL persistir cada Asociacion_Perfil_Informe en la tabla `profile2report` con las columnas `profile_fk` y `report_fk`, ambas `BIGINT` y no nulas.
2. THE Migracion_Liquibase SHALL crear en `profile2report` la restricción única `profile2report_profile_fk_report_fk_UK` sobre (`profile_fk`, `report_fk`) en el tablespace `${tablespaceIndex}`.
3. THE Migracion_Liquibase SHALL crear las claves foráneas `profile2report_profile_FK` (a `profile.id`) y `profile2report_report_FK` (a `report.id`) con `baseTableSchemaName` y `referencedTableSchemaName` igual a `${schemaName}`.
4. THE Migracion_Liquibase SHALL crear la tabla `profile2report` en el esquema `${schemaName}` y el tablespace `${tablespaceData}`.
5. THE Backend SHALL mapear `profile2report` con la entidad `Profile2Report` y la clave compuesta `Profile2ReportPK` (`profileId`, `reportId`), siguiendo el patrón de `Profile2Action`.
6. THE Backend SHALL exponer en `Profile` la colección `profileReports` y en `Report` la colección `profileReports`.
7. THE Backend SHALL eliminar la entidad `User2Report`, la clave `User2ReportPK`, `User.userReports`, `Report.userReports` y `User2ReportRepository`.
8. THE Backend SHALL ofrecer un `Profile2ReportRepository` con los métodos `findByIdProfileId` y `deleteByIdProfileId`.

### Requirement 2: Migración de datos usuario→informe a perfil→informe

**User Story:** Como responsable de despliegue, quiero que las asociaciones existentes se conserven al migrar, para que ningún usuario pierda los informes que ya podía ver, salvo los que no tienen destino posible.

#### Acceptance Criteria

1. THE Migracion_Liquibase SHALL implementarse como changesets nuevos en `migrations/v2.0.0` con `labels="v2.0.0"`, sin modificar el fichero `20250106-create-user2report-table.xml` ni ningún changeset ya aplicado.
2. WHEN la Migracion_Liquibase se ejecuta sobre una base de datos con filas en `user2report`, THE Migracion_Liquibase SHALL insertar en `profile2report` una fila por cada par distinto (`profile_fk` del usuario, `report_fk`) obtenido de `user2report` unido con `users`.
3. IF un usuario tiene `profile_fk` nulo, THEN THE Migracion_Liquibase SHALL omitir sus filas de `user2report` y completar la migración sin error.
4. WHEN dos filas de `user2report` producen el mismo par (`profile_fk`, `report_fk`), THE Migracion_Liquibase SHALL insertar una única fila en `profile2report`.
5. WHEN la migración de datos ha terminado, THE Migracion_Liquibase SHALL eliminar la tabla `user2report` mediante un changeset posterior e independiente del changeset de migración de datos.
6. THE Migracion_Liquibase SHALL declarar para cada changeset una sección `rollback`; el rollback del changeset que elimina `user2report` SHALL recrear la tabla vacía con su estructura original.
7. THE Migracion_Liquibase SHALL usar `preConditions` con `onFail="MARK_RAN"` para que la ejecución repetida sobre una base de datos ya migrada no falle.
8. WHEN se ejecuta la Migracion_Liquibase sobre una base de datos nueva (sin datos en `user2report`), THE Migracion_Liquibase SHALL finalizar con `profile2report` creada y vacía y `user2report` inexistente.
9. THE Migracion_Liquibase SHALL ejecutarse correctamente sobre PostgreSQL 18 y sobre H2 (perfil `local`).
10. THE Migracion_Liquibase SHALL incluirse en `db.changelog-master.xml` tras los includes v2.0.0 existentes.
11. WHEN se modifica el esquema, THE Backend SHALL regenerar los scripts SQL de `template-dist/sql` mediante `template-dist/linux/generate-sql.sh`.

### Requirement 3: Semillas de desarrollo local y datos de prueba

**User Story:** Como desarrollador, quiero que el entorno local y las pruebas arranquen con el perfil administrador asociado a todos los informes, para seguir viendo los informes de ejemplo tras recrear la base de datos.

#### Acceptance Criteria

1. WHEN se crea una base de datos local desde cero con `db.changelog-local.xml`, THE Migracion_Liquibase SHALL insertar en `profile2report` una fila por cada Informe sembrado y el perfil Administrador.
2. THE Migracion_Liquibase SHALL ubicar la semilla local de `profile2report` en `data/v2.0.0` e incluirla en `db.changelog-local.xml` después de `20250117-seed-local-reports.xml`.
3. WHILE el perfil `dist` está activo, THE Backend SHALL omitir las semillas locales de `profile2report`, igual que el resto de semillas `seed-local-*` (SEC-01).
4. IF el perfil Administrador ya tiene filas en `profile2report`, THEN THE Migracion_Liquibase SHALL marcar la semilla local como ejecutada sin insertar duplicados.
5. WHEN la semilla `20250117-seed-local-admin-reports` se evalúa y `user2report` ya no existe, THE Migracion_Liquibase SHALL marcarla como ejecutada sin error.

### Requirement 4: Resolución de informes visibles y control de acceso

**User Story:** Como usuario, quiero ver y ejecutar los informes de mi perfil, para trabajar solo con los informes que mi rol permite.

#### Acceptance Criteria

1. WHEN el Report_API recibe `GET /api/v1/reports`, THE Report_Service SHALL devolver los Informes asociados al Perfil del Usuario autenticado.
2. IF el Usuario autenticado no tiene Perfil, THEN THE Report_Service SHALL devolver una lista vacía en `GET /api/v1/reports`.
3. IF el Perfil del Usuario autenticado no tiene Informes asociados, THEN THE Report_Service SHALL devolver una lista vacía en `GET /api/v1/reports`.
4. WHEN el Report_API recibe `GET /api/v1/reports/{id}/filters`, `POST /api/v1/reports/{id}/execute` o `POST /api/v1/reports/{id}/export/{format}`, THE Report_Service SHALL comprobar que el Informe está asociado al Perfil del Usuario autenticado antes de procesar la petición.
5. IF el Informe existe y no está asociado al Perfil del Usuario autenticado, THEN THE Report_Service SHALL lanzar `AccessDeniedException` y THE Report_API SHALL responder `403 Forbidden`.
6. IF el Informe no existe, THEN THE Report_Service SHALL lanzar `EntityNotFoundException` y THE Report_API SHALL responder `404 Not Found`.
7. IF el Usuario autenticado no tiene Perfil, THEN THE Report_Service SHALL lanzar `AccessDeniedException` en `filters`, `execute` y `export`.
8. WHEN un administrador cambia los Informes de un Perfil o el Perfil de un Usuario, THE Report_Service SHALL aplicar el nuevo conjunto en la siguiente petición a `GET /api/v1/reports/**` sin requerir un nuevo inicio de sesión.
9. THE Report_Service SHALL devolver cada Informe una sola vez en `GET /api/v1/reports`.
10. FOR ALL Usuarios, THE Report_Service SHALL devolver en `GET /api/v1/reports` exactamente los Informes de `profile2report` cuyo `profile_fk` coincide con el Perfil del Usuario (propiedad de invariante: la lista no depende de ningún dato por usuario).

### Requirement 5: Asociación de informes en la gestión de perfiles

**User Story:** Como administrador de seguridad, quiero asignar informes a un perfil al crearlo o editarlo, para definir en un solo lugar qué informes ve cada rol.

#### Acceptance Criteria

1. THE Profile_API SHALL aceptar y devolver el campo `reportIds` (lista de identificadores de Informe) en `ProfileDTO`, con el mismo tratamiento que `actionIds`.
2. WHEN el Profile_Service crea un Perfil con `reportIds`, THE Profile_Service SHALL persistir una Asociacion_Perfil_Informe por cada identificador.
3. WHEN el Profile_Service actualiza un Perfil, THE Profile_Service SHALL reemplazar el conjunto de Asociaciones_Perfil_Informe por el recibido en `reportIds`.
4. WHEN `reportIds` es nulo o está vacío, THE Profile_Service SHALL dejar el Perfil sin Informes asociados.
5. IF `reportIds` contiene identificadores duplicados, THEN THE Profile_Service SHALL lanzar `ValidationException` con el mensaje "The report list contains duplicates" y THE Profile_API SHALL responder `400 Bad Request`.
6. IF `reportIds` contiene un identificador de Informe inexistente, THEN THE Profile_Service SHALL lanzar `EntityNotFoundException("Report", id)` y THE Profile_API SHALL responder `404 Not Found`.
7. WHEN el Profile_Service devuelve un Perfil mediante `findById` o mediante las búsquedas por criterios, THE Profile_Service SHALL incluir en `reportIds` los Informes asociados.
8. WHEN el Profile_Service elimina un Perfil sin usuarios, THE Profile_Service SHALL eliminar también sus Asociaciones_Perfil_Informe.
9. IF el Perfil a eliminar tiene Usuarios asignados, THEN THE Profile_Service SHALL lanzar `EntityInUseException` y conservar las Asociaciones_Perfil_Informe.
10. IF la actualización de un Perfil falla durante el reemplazo de Asociaciones_Perfil_Informe, THEN THE Profile_Service SHALL revertir la transacción y conservar las asociaciones previas.
11. FOR ALL Perfiles válidos, crear un Perfil con `reportIds` y consultarlo con `findById` SHALL devolver el mismo conjunto de `reportIds` (propiedad de ida y vuelta).
12. WHEN el Profile_Service actualiza un Perfil con el mismo `reportIds` dos veces consecutivas, THE Profile_Service SHALL dejar el mismo conjunto de asociaciones que tras la primera actualización (idempotencia).

### Requirement 6: Retirada de los informes de la gestión de usuarios

**User Story:** Como administrador de seguridad, quiero que la gestión de usuarios deje de asignar informes, para evitar dos fuentes de verdad en el acceso a informes.

#### Acceptance Criteria

1. THE User_API SHALL omitir el campo `reportIds` en `UserDTO` tanto en peticiones como en respuestas.
2. WHEN el User_Service crea o actualiza un Usuario, THE User_Service SHALL persistir únicamente los datos del Usuario y su Perfil, sin escribir asociaciones de informes.
3. WHEN el User_Service elimina un Usuario, THE User_Service SHALL eliminar sus refresh tokens y el propio Usuario sin acceder a ninguna tabla de asociación de informes.
4. THE User_Service SHALL eliminar la validación `validateNoDuplicateReports` y la dependencia con `ReportRepository` y `User2ReportRepository`.
5. WHEN el User_API recibe un cuerpo JSON con el campo `reportIds`, THE User_API SHALL ignorar ese campo y procesar el resto de la petición.
6. WHEN el User_Service cambia el Perfil de un Usuario, THE User_Service SHALL exigir `USER_GRANT` igual que antes, y THE Report_Service SHALL aplicar los Informes del nuevo Perfil en la siguiente petición.

### Requirement 7: Seguridad y permisos

**User Story:** Como responsable de seguridad, quiero que conceder informes a un perfil siga la segregación de funciones, para que un administrador de perfiles no pueda ampliar permisos sin autorización explícita.

#### Acceptance Criteria

1. WHEN el Profile_Service crea un Perfil con `reportIds` no vacío, THE Profile_Service SHALL exigir la autoridad `PROFILE_GRANT` mediante `GrantAuthorityChecker`.
2. WHEN el Profile_Service actualiza un Perfil y el conjunto de `reportIds` solicitado difiere del conjunto actual, THE Profile_Service SHALL exigir la autoridad `PROFILE_GRANT`.
3. WHEN el Profile_Service actualiza un Perfil y el conjunto de `reportIds` no cambia, THE Profile_Service SHALL permitir la operación sin exigir `PROFILE_GRANT` por este motivo.
4. IF el actor no posee `PROFILE_GRANT` al cambiar `reportIds`, THEN THE Profile_API SHALL responder `403 Forbidden` y THE Profile_Service SHALL conservar las asociaciones previas.
5. THE Security_Config SHALL permitir `GET /api/v1/reports/all` y `GET /api/v1/reports/search` a quien posea `REPORT_READ`, `PROFILE_READ` o `PROFILE_WRITE`.
6. THE Security_Config SHALL mantener `REPORT_READ` para `GET /api/v1/reports` y `GET /api/v1/reports/{id}/filters`, y `REPORT_EXECUTE` para `POST /api/v1/reports/**`.
7. THE Security_Config SHALL mantener `PROFILE_WRITE` para crear, editar y eliminar Perfiles, y `PROFILE_READ` o `PROFILE_WRITE` para consultarlos.
8. THE Backend SHALL validar los identificadores de Informe de entrada en el Profile_Service y no confiar en la validación del Dashboard.
9. THE Backend SHALL resolver los Informes_Visibles desde la base de datos en cada petición y no desde claims del JWT.

### Requirement 8: Auditoría

**User Story:** Como auditor, quiero que los cambios en los informes de un perfil queden registrados, para mantener la trazabilidad de los permisos de acceso a informes.

#### Acceptance Criteria

1. WHEN el Profile_Service crea, actualiza o elimina un Perfil, THE Audit_Service SHALL registrar la operación con `@Auditable`, sección `SECURITY` y entidad `Profile`, incluidos los cambios de informes.
2. WHEN el Profile_Service actualiza el conjunto de Informes de un Perfil, THE Audit_Service SHALL registrar en el campo de detalle de la entrada de auditoría los identificadores de Informe añadidos y retirados.
3. THE User_Service SHALL conservar `@Auditable` en las operaciones de creación, actualización y eliminación de Usuario.
4. IF la operación del Profile_Service falla, THEN THE Audit_Service SHALL omitir el registro de éxito de esa operación, igual que en el comportamiento actual de `AuditAspect`.
5. THE Audit_Service SHALL registrar los cambios de informes dentro de la misma transacción que la operación auditada.

### Requirement 9: Dashboard, pantallas de perfil y usuario

**User Story:** Como administrador de seguridad, quiero gestionar los informes en la pantalla de perfil y no en la de usuario, para encontrar la asignación donde se define el rol.

#### Acceptance Criteria

1. THE Formulario_Perfil SHALL mostrar una sección "Informes asignados" con el Selector_Informes y `data-testid` con prefijo `profile-reports`, junto a la sección de acciones.
2. WHEN el administrador guarda el Formulario_Perfil, THE Dashboard SHALL enviar `reportIds` junto con `actionIds` en el cuerpo de la petición de alta o edición.
3. WHEN el Formulario_Perfil se abre en edición o detalle, THE Formulario_Perfil SHALL mostrar exactamente los Informes recibidos en `reportIds`.
4. WHILE el Formulario_Perfil está en modo de solo lectura, THE Selector_Informes SHALL ocultar los botones de añadir y quitar.
5. WHERE el usuario autenticado carece de `PROFILE_GRANT`, THE Formulario_Perfil SHALL mostrar el Selector_Informes en modo de solo lectura.
6. THE Formulario_Usuario SHALL eliminar la sección "Informes asignados" (`user-reports`) y la importación de `TpReportSelectedListComponent`.
7. THE Dashboard SHALL eliminar `reportIds` de `UserDTO` y de los valores iniciales de `user-form`, `user-list` y `user-me`, y añadir `reportIds` a `Profile`/`ProfileDTO`.
8. THE Dashboard SHALL eliminar `ReportRef` y `UserService.getReports` y obtener el catálogo de informes mediante `ReportService`.
9. THE Dashboard SHALL eliminar de `es.json` y `en.json` las claves `users.form.sectionReports`, `filterReports`, `addReport`, `removeReport` y `modal.*` asociadas al formulario de usuario, y añadir las equivalentes para el Formulario_Perfil en ambos idiomas.
10. WHEN el Selector_Informes se usa en el Formulario_Perfil, THE Selector_Informes SHALL conservar su comportamiento de búsqueda paginada en servidor, selección múltiple y orden de los identificadores.
11. THE Dashboard SHALL seguir cumpliendo WCAG 2.2 AA en la sección nueva (etiquetas, foco del modal y navegación por teclado).
12. THE Dashboard SHALL seguir mostrando en el menú lateral y en `user-me` los Informes_Visibles obtenidos de `GET /api/v1/reports`.
13. WHILE el Usuario autenticado no tiene Informes_Visibles, THE Dashboard SHALL mostrar la entrada "Informes" del menú sin submenú y la ruta `/reports` sin informes.

### Requirement 10: Pruebas

**User Story:** Como desarrollador, quiero que la suite de pruebas cubra el nuevo modelo, para evitar regresiones en el acceso a informes.

#### Acceptance Criteria

1. THE Suite_Pruebas SHALL sustituir en `ReportServiceTest` los mocks de `User2ReportRepository` por `Profile2ReportRepository` y el acceso por Perfil del Usuario, con casos de usuario sin Perfil y de Perfil sin Informes.
2. THE Suite_Pruebas SHALL actualizar `UserServiceTest` y las pruebas de propiedades de `UserService` para el nuevo constructor y eliminar las aserciones sobre `user2report`.
3. THE Suite_Pruebas SHALL eliminar `UserServiceDuplicateReportsPropertyTest` y `User2ReportPKTest`, y añadir sus equivalentes para `ProfileService` (duplicados) y `Profile2ReportPK` (igualdad y `hashCode`).
4. THE Suite_Pruebas SHALL añadir pruebas de `ProfileService` para crear, actualizar, consultar y eliminar con `reportIds`, incluidos los errores de Informe inexistente, duplicados y falta de `PROFILE_GRANT`.
5. THE Suite_Pruebas SHALL incluir pruebas de propiedades para la ida y vuelta (crear→consultar) y la idempotencia de la actualización de `reportIds` de un Perfil.
6. THE Suite_Pruebas SHALL actualizar `ReportAccessIntegrationTest` para crear el acceso mediante `Profile2Report` y comprobar `200`/`403`/`404` en `filters`, `execute` y `export`.
7. THE Suite_Pruebas SHALL actualizar `GrantSecurityIntegrationTest`, `UserControllerTest` y `ReportControllerTest` sin `reportIds` en `UserDTO`, y añadir una prueba de integración de la regla `PROFILE_GRANT` sobre `reportIds`.
8. THE Suite_Pruebas SHALL incluir una prueba de integración con Testcontainers que aplique la Migracion_Liquibase sobre datos de `user2report` (con usuario sin perfil y con duplicados por perfil compartido) y verifique el contenido de `profile2report`.
9. THE Suite_Pruebas SHALL actualizar las specs de Vitest de `user-form`, `user-list`, `user-me`, `profile-form`, `profile-list`, `user.service` y `report.service`.
10. THE Suite_Pruebas SHALL reemplazar el caso E2E `TC-USR-11` por casos nuevos de asignación de informes a un Perfil, actualizar `e2e/pages/users.page.ts`, `e2e/fixtures/api-client.ts` y añadir los métodos equivalentes en el page object de perfiles.
11. THE Suite_Pruebas SHALL incluir un caso E2E en el que un usuario con Perfil ve únicamente los informes del Perfil en el menú y recibe `403` al acceder a un informe no asociado.
12. WHEN se ejecuta la Suite_Pruebas, THE Suite_Pruebas SHALL pasar al completo antes de dar el cambio por terminado, incluidas las pruebas no relacionadas con esta feature.

### Requirement 11: Documentación y trazabilidad

**User Story:** Como miembro del equipo, quiero que la documentación funcional y técnica refleje el nuevo modelo, para que la trazabilidad entre requisitos y casos de prueba siga siendo válida.

#### Acceptance Criteria

1. THE Documentacion SHALL actualizar `02-functional/reports/reports.md`: RF-RPT-6 (AC6.2–AC6.4), AC1.4, RNF-RPT-8, secciones de componentes, entidades, endpoints, datos semilla y casos TC-RPT-02 y de visibilidad, sustituyendo `user2report` por `profile2report`.
2. THE Documentacion SHALL eliminar RF-USR-8 y TC-USR-11 de `02-functional/administration/security/users.md`, ajustar sus referencias a `User2Report` y `reportIds`, y conservar la numeración del resto de requisitos y casos sin reutilizar identificadores retirados.
3. THE Documentacion SHALL añadir en `02-functional/administration/security/profiles.md` un requisito funcional `RF-PRO-9` de asociación de informes a un perfil, con criterios de aceptación AC9.x, y casos de prueba nuevos `TC-PRO-12` y siguientes con su traza al requisito.
4. THE Documentacion SHALL actualizar `RF-PRO-8` para incluir la concesión de informes bajo `PROFILE_GRANT`.
5. THE Documentacion SHALL actualizar `03-technical/backend/database-model.md`, `03-technical/backend/security.md`, `03-technical/backend/api.md`, `03-technical/frontend/navigation.md`, `specification/data-model.md` (incluido el diagrama ER, que pasa de `USER2REPORT` a `PROFILE2REPORT`), `specification/glossary.md` y `02-functional/README.md`.
6. THE Documentacion SHALL describir la Migracion_Liquibase, la pérdida de asociaciones de usuarios sin perfil, la ampliación de acceso por perfil compartido y el cambio incompatible de `UserDTO`/`ProfileDTO` en las notas de versión de `04-development/release.md`.
7. WHEN se añade o retira un caso de prueba E2E, THE Documentacion SHALL mantener la trazabilidad TC con los títulos `TC-XXX-NN` de los tests de Playwright.
8. THE Documentacion SHALL conservar el informe histórico `template-docs/reports/security-audit.md` sin modificaciones.
