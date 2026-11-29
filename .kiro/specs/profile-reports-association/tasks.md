# Implementation Plan: Asociación de informes al perfil

## Overview

Se traslada la asociación de informes desde el Usuario (`user2report`) al Perfil (`profile2report`), replicando el patrón de `Profile2Action`. El plan avanza por capas: dominio y migración Liquibase, servicios de `core`, seguridad y tests de `webapp`, Dashboard Angular, pruebas E2E y documentación. El lenguaje de implementación es Java 21 (backend) y TypeScript (Dashboard), según el diseño.

Las sub-tareas de pruebas nuevas son opcionales (`*`). Las actualizaciones de pruebas existentes que dejarían de compilar o fallarían tras el cambio no son opcionales, porque el requisito 10.12 exige que toda la suite pase.

## Tasks

- [x] 1. Modelo de datos y migración Liquibase
  - [x] 1.1 Crear entidades de dominio y actualizar DTO
    - Crear `Profile2Report` y `Profile2ReportPK` en `template/domain` siguiendo el patrón de `Profile2Action` y `Profile2ActionPK` (columnas `profile_fk` y `report_fk`, campos `profileId` y `reportId`)
    - Añadir `profileReports` en `Profile`; sustituir `userReports` por `profileReports` en `Report`; eliminar `userReports` en `User`
    - Eliminar `User2Report` y `User2ReportPK`
    - Añadir `List<Long> reportIds` a `ProfileDTO` tras `actionIds`; eliminar `reportIds` de `UserDTO`
    - _Requirements: 1.5, 1.6, 1.7, 5.1, 6.1_

  - [x] 1.2 Crear changesets Liquibase de esquema y migración de datos
    - En `domain/src/main/resources/db/changelog/migrations/v2.0.0`, crear en formato XML con `labels="v2.0.0"`: creación de `profile2report` (UK `profile2report_profile_fk_report_fk_UK`, FK `profile2report_profile_FK` y `profile2report_report_FK`, `${schemaName}`, `${tablespaceData}`, `${tablespaceIndex}`)
    - Crear el changeset de migración `INSERT ... SELECT DISTINCT` desde `user2report` unido con `users`, omitiendo usuarios con `profile_fk` nulo
    - Crear el changeset independiente que elimina `user2report`, con `rollback` que recrea la tabla original
    - Usar `preConditions` con `onFail="MARK_RAN"` en cada changeset y declarar `rollback` en todos
    - Incluir los tres ficheros en `db.changelog-master.xml` tras los includes v2.0.0 existentes
    - No modificar `20250106-create-user2report-table.xml`
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 2.1, 2.2, 2.3, 2.4, 2.5, 2.6, 2.7, 2.8, 2.9, 2.10_

  - [x] 1.3 Crear semilla local y regenerar scripts SQL
    - Crear en `data/v2.0.0` el changeset que inserta en `profile2report` una fila por cada informe sembrado y el perfil Administrador, con `context="local"` y `preConditions` con `onFail="MARK_RAN"` (sin exigir `user2report`)
    - Incluirlo en `db.changelog-local.xml` después de `20250117-seed-local-reports.xml`
    - Añadir `preConditions` con `MARK_RAN` a la semilla `20250117-seed-local-admin-reports` para el caso en que `user2report` ya no exista
    - Regenerar los scripts de `template-dist/sql` con `template-dist/linux/generate-sql.sh`
    - _Requirements: 2.11, 3.1, 3.2, 3.3, 3.4, 3.5_

  - [x] 1.4 Escribir test unitario de `Profile2ReportPK`
    - Verificar `equals` y `hashCode`; eliminar `User2ReportPKTest` y sustituirlo por este test
    - _Requirements: 10.3_

  - [x] 1.5 Escribir test de integración de la migración con Testcontainers
    - Aplicar la migración sobre datos de `user2report` con un usuario sin perfil y con duplicados por perfil compartido
    - Verificar el contenido de `profile2report`, que `user2report` no existe y que una segunda ejecución no falla
    - _Requirements: 2.2, 2.3, 2.4, 2.5, 2.7, 2.8, 10.8_

- [x] 2. Capa core: repositorio y servicios
  - [x] 2.1 Crear `Profile2ReportRepository` y eliminar `User2ReportRepository`
    - Interfaz `JpaRepository<Profile2Report, Profile2ReportPK>` con `findByIdProfileId` y `deleteByIdProfileId`
    - _Requirements: 1.7, 1.8_

  - [x] 2.2 Adaptar `ReportService` al acceso por perfil
    - Sustituir `User2ReportRepository` por `Profile2ReportRepository`
    - `findByUser` resuelve el Perfil del usuario y devuelve los informes de `findByIdProfileId`; lista vacía si no hay perfil, sin consultar asociaciones
    - `validateUserAccess` lanza `AccessDeniedException` si no hay perfil o el informe no pertenece al perfil
    - Mantener sin cambios `findAll`, `getFilters`, `execute` y `export`
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6, 4.7, 4.8, 4.9, 4.10, 7.9_

  - [x] 2.3 Adaptar `ProfileService` para gestionar `reportIds`
    - Inyectar `Profile2ReportRepository` y `ReportRepository`
    - `create`: validar duplicados (mensaje "The report list contains duplicates"), exigir `PROFILE_GRANT` si `reportIds` no es vacío, validar existencia (`EntityNotFoundException("Report", id)`) y guardar asociaciones
    - `update`: validar duplicados, exigir `PROFILE_GRANT` solo si el conjunto difiere del actual, reemplazar asociaciones (`deleteByIdProfileId`, `flush`, guardar) dentro de la transacción
    - `findById` y `toDTO` incluyen `reportIds`
    - `delete`: eliminar asociaciones de informes junto a las de acciones; mantener `EntityInUseException` si hay usuarios, sin tocar asociaciones
    - Conservar `@Auditable` e incluir en el detalle de auditoría los informes añadidos y retirados
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 5.5, 5.6, 5.7, 5.8, 5.9, 5.10, 7.1, 7.2, 7.3, 7.4, 7.8, 8.1, 8.2, 8.4, 8.5_

  - [x] 2.4 Retirar los informes de `UserService`
    - Eliminar `User2ReportRepository`, `ReportRepository` (si ningún otro método los usa), `saveUserReportAssociations` y `validateNoDuplicateReports`
    - `create`, `update` y `delete` dejan de acceder a asociaciones de informes; conservar `USER_GRANT` al cambiar el Perfil y `@Auditable`
    - _Requirements: 6.2, 6.3, 6.4, 6.6, 8.3_

  - [x] 2.5 Actualizar tests existentes de `core`
    - Actualizar `ReportServiceTest` (mocks de `Profile2ReportRepository`, casos de usuario sin Perfil y Perfil sin informes)
    - Actualizar `UserServiceTest`, `UserServiceCrudRoundTripPropertyTest`, `UserServiceUniquenessPropertyTest`, `SystemManagedTimestampsPropertyTest` y `PaginationMetadataConsistencyPropertyTest` al nuevo constructor y sin aserciones sobre `user2report`
    - Eliminar `UserServiceDuplicateReportsPropertyTest`
    - _Requirements: 10.1, 10.2, 10.3_

  - [x] 2.6 Escribir property test de informes visibles
    - **Property 1: Informes visibles = informes del perfil del usuario**
    - Clase `ReportServiceVisibleReportsPropertyTest` (jqwik, mínimo 100 iteraciones); cubrir usuario sin perfil, perfil sin informes y dos usuarios con el mismo perfil
    - **Validates: Requirements 4.1, 4.2, 4.3, 4.9, 4.10**

  - [x] 2.7 Escribir property test de control de acceso
    - **Property 2: Acceso a un informe coincide con la pertenencia al perfil**
    - Clase `ReportServiceAccessControlPropertyTest`
    - **Validates: Requirements 4.4, 4.5, 4.7**

  - [x] 2.8 Escribir property test de ida y vuelta de informes de perfil
    - **Property 3: Reemplazo de informes de un perfil es exacto (ida y vuelta)**
    - Clase `ProfileServiceReportsCrudRoundTripPropertyTest`, con repositorios mockeados o fake en memoria
    - **Validates: Requirements 5.2, 5.3, 5.4, 5.7, 5.11**

  - [x] 2.9 Escribir property test de idempotencia de la actualización
    - **Property 4: La actualización de informes de un perfil es idempotente**
    - Clase `ProfileServiceReportsUpdateIdempotencePropertyTest`
    - **Validates: Requirements 5.12**

  - [x] 2.10 Escribir property test de duplicados en `reportIds`
    - **Property 5: Duplicados en `reportIds` siempre fallan**
    - Clase `ProfileServiceDuplicateReportsPropertyTest`
    - **Validates: Requirements 5.5**

  - [x] 2.11 Escribir property test de `PROFILE_GRANT` sobre informes
    - **Property 6: `PROFILE_GRANT` se exige si y solo si cambia el conjunto de informes**
    - Clase `ProfileServiceReportsGrantPropertyTest`; generadores distintos para creación y actualización
    - **Validates: Requirements 7.1, 7.2, 7.3**

  - [x] 2.12 Escribir tests unitarios de `ProfileService` con `reportIds`
    - Crear, actualizar, consultar y eliminar; informe inexistente (404), duplicados (400), falta de `PROFILE_GRANT` (403) y perfil con usuarios (`EntityInUseException`) conservando asociaciones
    - _Requirements: 5.5, 5.6, 5.8, 5.9, 5.10, 7.4, 10.4_

- [x] 3. Checkpoint - Verificar backend de dominio y core
  - Ensure all tests pass, ask the user if questions arise.

- [x] 4. Capa webapp: seguridad y tests
  - [x] 4.1 Ajustar `SecurityConfig` para el catálogo de informes
    - Permitir `GET /api/v1/reports/all` y `GET /api/v1/reports/search` con `REPORT_READ`, `PROFILE_READ` o `PROFILE_WRITE`
    - Mantener `REPORT_READ` en `GET /api/v1/reports` y `/{id}/filters`, `REPORT_EXECUTE` en `POST /api/v1/reports/**`, y las reglas de `/profiles/**`
    - _Requirements: 7.5, 7.6, 7.7_

  - [x] 4.2 Actualizar tests existentes de `webapp`
    - Reescribir `ReportAccessIntegrationTest` creando el acceso con `Profile2Report` y comprobando `200`, `403` y `404` en `filters`, `execute` y `export`
    - Actualizar `GrantSecurityIntegrationTest`, `UserControllerTest` y `ReportControllerTest` sin `reportIds` en `UserDTO`; comprobar que `UserController` ignora `reportIds` en el cuerpo
    - _Requirements: 6.5, 10.6, 10.7_

  - [x] 4.3 Escribir test de integración de `PROFILE_GRANT` sobre `reportIds`
    - Verificar `403` al cambiar `reportIds` sin `PROFILE_GRANT` y conservación de asociaciones previas
    - _Requirements: 7.1, 7.2, 7.4, 10.7_

- [x] 5. Dashboard Angular
  - [x] 5.1 Actualizar modelos y servicios del cliente
    - Añadir `reportIds` al modelo y servicio de perfiles; eliminar `reportIds` y `ReportRef` de `user.model.ts` y `getReports` de `user.service.ts`
    - Usar `ReportService` para el catálogo de informes
    - _Requirements: 9.7, 9.8_

  - [x] 5.2 Añadir la sección de informes a `profile-form`
    - Sección "Informes asignados" con `TpReportSelectedListComponent` y `data-testid` con prefijo `profile-reports`, junto a acciones
    - Enviar `reportIds` con `actionIds` al guardar y mostrar los recibidos en edición o detalle
    - Modo solo lectura (y sin `PROFILE_GRANT`) oculta añadir y quitar; cumplir WCAG 2.2 AA (etiquetas, foco del modal, teclado)
    - _Requirements: 9.1, 9.2, 9.3, 9.4, 9.5, 9.10, 9.11_

  - [x] 5.3 Retirar los informes de `user-form`, `user-list` y `user-me`
    - Eliminar la sección `user-reports`, el import de `TpReportSelectedListComponent` y `reportIds` de valores iniciales
    - Mantener menú lateral y `user-me` con los informes visibles de `GET /api/v1/reports`, y el menú "Informes" sin submenú si no hay informes
    - _Requirements: 9.6, 9.7, 9.12, 9.13_

  - [x] 5.4 Actualizar i18n
    - Eliminar de `es.json` y `en.json` las claves `users.form.sectionReports`, `filterReports`, `addReport`, `removeReport` y `modal.*` de informes de usuario
    - Añadir las equivalentes bajo `profiles.form.*` en ambos idiomas
    - _Requirements: 9.9_

  - [x] 5.5 Actualizar specs de Vitest
    - Actualizar `user-form`, `user-list`, `user-me`, `profile-form`, `profile-list`, `user.service` y `report.service`
    - _Requirements: 10.9_

- [x] 6. Pruebas E2E con Playwright
  - [x] 6.1 Actualizar page objects y fixtures
    - Actualizar `e2e/pages/users.page.ts` y `e2e/fixtures/api-client.ts` (sin `reportIds` en alta de usuario)
    - Añadir los métodos de informes en el page object de perfiles
    - _Requirements: 10.10_

  - [x] 6.2 Actualizar los casos E2E
    - Sustituir `TC-USR-11` por casos nuevos de asignación de informes a un Perfil en `profiles.spec.ts`
    - Añadir en `reports.spec.ts` un caso en el que un usuario con Perfil ve solo los informes de su Perfil y recibe `403` en uno no asociado
    - Mantener títulos `TC-XXX-NN` alineados con la documentación
    - _Requirements: 10.10, 10.11, 11.7_

- [x] 7. Documentación
  - [x] 7.1 Actualizar documentación funcional
    - `02-functional/reports/reports.md`: RF-RPT-6, AC1.4, RNF-RPT-8, componentes, entidades, endpoints, datos semilla y TC-RPT, sustituyendo `user2report` por `profile2report`
    - `users.md`: eliminar RF-USR-8 y TC-USR-11 sin reutilizar identificadores; `profiles.md`: añadir `RF-PRO-9` (AC9.x), `TC-PRO-12` y siguientes, y actualizar `RF-PRO-8`
    - Mantener el formato `## 1. Requisitos`, `## 2. Parte funcional`, `## 3. Parte técnica`, `## 4. Pruebas`; incrementar **Versión:** de los casos modificados
    - Actualizar `02-functional/README.md`
    - _Requirements: 11.1, 11.2, 11.3, 11.4, 11.5, 11.7_

  - [x] 7.2 Actualizar documentación técnica y de especificación
    - `03-technical/backend/database-model.md`, `security.md`, `api.md`, `03-technical/frontend/navigation.md`, `specification/data-model.md` (ER: `USER2REPORT` a `PROFILE2REPORT`, Mermaid 9.1.x) y `specification/glossary.md`
    - No modificar `template-docs/reports/security-audit.md`
    - _Requirements: 11.5, 11.8_

  - [x] 7.3 Actualizar notas de versión
    - En `04-development/release.md`: migración Liquibase, pérdida de asociaciones de usuarios sin perfil, ampliación de acceso por perfil compartido y cambio incompatible de `UserDTO` y `ProfileDTO`
    - _Requirements: 11.6_

- [x] 8. Checkpoint final - Ensure all tests pass
  - Ejecutar una sola vez la verificación agrupada (Maven del backend, Vitest del dashboard y E2E) y confirmar que toda la suite pasa, incluidos tests no relacionados. Ensure all tests pass, ask the user if questions arise.
  - _Requirements: 10.12_

## Notes

- Las sub-tareas con `*` son opcionales y pueden omitirse para un MVP.
- Cada tarea referencia requisitos concretos para trazabilidad.
- Los property tests validan las seis propiedades de corrección del diseño; los tests unitarios cubren ejemplos y errores.
- Siguiendo las reglas del repositorio, compilar y ejecutar tests de forma agrupada en los checkpoints, no tras cada cambio.
- Las fechas `20270115-*` de los changesets son provisionales y se ajustan a la fecha real.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1"] },
    { "id": 1, "tasks": ["1.2", "2.1"] },
    { "id": 2, "tasks": ["1.3", "2.2", "2.3", "2.4"] },
    { "id": 3, "tasks": ["1.4", "1.5", "2.5", "2.6", "2.7", "2.8", "2.9", "2.10", "2.11", "2.12"] },
    { "id": 4, "tasks": ["3"] },
    { "id": 5, "tasks": ["4.1", "5.1"] },
    { "id": 6, "tasks": ["4.2", "4.3", "5.2", "5.3", "5.4"] },
    { "id": 7, "tasks": ["5.5", "6.1"] },
    { "id": 8, "tasks": ["6.2", "7.1", "7.2", "7.3"] },
    { "id": 9, "tasks": ["8"] }
  ]
}
```
