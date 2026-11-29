# Documento de Diseño

## Overview

Esta feature traslada la asociación de informes desde el Usuario hacia el Perfil. Hoy `User2Report` vincula cada cuenta con sus informes; tras el cambio, `Profile2Report` vincula cada Perfil con sus informes, y un Usuario ve y ejecuta los informes de su Perfil (`User.profile`, relación N:1 ya existente). El diseño replica, columna a columna, patrón a patrón y capa a capa, la asociación `Profile2Action` ya existente entre `Profile` y `Action`, de modo que el cambio introduce un segundo join table con la misma forma en vez de un concepto nuevo.

El alcance cubre: modelo de datos y migración Liquibase (incluida la migración de datos de `user2report` a `profile2report` y el borrado de `user2report`), semillas de desarrollo local, `ProfileService`/`ReportService`/`UserService`, `SecurityConfig`, el Dashboard (`profile-form`, `user-form`, menú lateral, `user-me`) y la suite de pruebas y documentación asociadas.

Es una funcionalidad de backend empresarial de tipo CRUD/autorización con un componente puro y testeable (resolución de acceso y reemplazo de asociaciones) y un componente de infraestructura (migración Liquibase, Dashboard). El diseño distingue ambos para aplicar property-based testing (PBT) solo donde aporta valor.

## Architecture

### Vista de capas

```mermaid
flowchart TD
    DB["Formulario_Perfil<br/>(reportIds + actionIds)"] --> PAPI["Profile_API<br/>ProfileController"]
    DU["Formulario_Usuario<br/>(sin reportIds)"] --> UAPI["User_API<br/>UserController"]
    MN["Menu lateral / user-me"] --> RAPI["Report_API<br/>ReportController"]

    PAPI --> PS["Profile_Service"]
    UAPI --> US["User_Service"]
    RAPI --> RS["Report_Service"]

    PS --> P2RR["Profile2ReportRepository"]
    PS --> PR["ProfileRepository"]
    RS --> P2RR
    RS --> RR["ReportRepository"]
    US --> PR
    US --> UR["UserRepository"]

    P2RR --> DBX[("profile2report")]
    PR --> DBP[("profile")]
    RR --> DBR[("report")]
    UR --> DBU[("users")]
```

`User2Report`, `User2ReportRepository` y las colecciones `User.userReports` / `Report.userReports` se eliminan. `UserService` deja de depender de `ReportRepository` y de la tabla de asociación de informes; su única relación con informes desaparece.

### Migración de esquema y datos (Liquibase)

```mermaid
sequenceDiagram
    participant M as Migracion_Liquibase v2.0.0
    participant U2R as user2report
    participant USERS as users
    participant P2R as profile2report

    M->>P2R: createTable (profile_fk, report_fk) + UK + FKs
    M->>U2R: SELECT DISTINCT users.profile_fk, user2report.report_fk<br/>JOIN users ON user2report.user_fk = users.id<br/>WHERE users.profile_fk IS NOT NULL
    M->>P2R: INSERT (profile_fk, report_fk) por cada par distinto
    M->>U2R: dropTable user2report (changeset independiente)
```

El changeset que crea `profile2report` y migra los datos es independiente del changeset que elimina `user2report`, tal como exige el Requisito 2.1/2.5. La deduplicación de pares (`profile_fk`, `report_fk`) y la UK de `profile2report` garantizan que compartir perfil no produzca filas duplicadas (Requisito 2.4).

### Resolución de acceso a informes (runtime)

```mermaid
flowchart LR
    Req["GET /api/v1/reports<br/>(usuario autenticado)"] --> RS["Report_Service.findByUser"]
    RS --> HasProfile{"Usuario tiene Perfil"}
    HasProfile -->|No| Empty["lista vacia"]
    HasProfile -->|Si| Query["Profile2ReportRepository.findByIdProfileId(profileId)"]
    Query --> Map["map a ReportDTO"]
    Map --> Out["Informes_Visibles"]
```

No hay caché ni claims de informes en el JWT: cada petición resuelve `Informes_Visibles` desde `profile2report` en la base de datos (Requisitos 4.8 y 7.9), igual que hoy ocurre con `Profile2Action` para las autoridades.

## Components and Interfaces

### Domain

- **Nueva entidad `Profile2Report`** (`template/domain/.../entity/Profile2Report.java`): join table `Profile`↔`Report`, mismo patrón que `Profile2Action`.
  - `@EmbeddedId Profile2ReportPK id`
  - `@ManyToOne(fetch = LAZY) @MapsId("profileId") @JoinColumn(name = "profile_fk") Profile profile`
  - `@ManyToOne(fetch = LAZY) @MapsId("reportId") @JoinColumn(name = "report_fk") Report report`
  - Constructor `Profile2Report(Profile profile, Report report)`.
- **Nueva clave `Profile2ReportPK`** (`@Embeddable`, `@Getter @Setter @EqualsAndHashCode`): columnas `profile_fk` → `profileId`, `report_fk` → `reportId`. Análoga a `Profile2ActionPK`.
- **`Profile`**: se añade `@OneToMany(mappedBy = "profile") List<Profile2Report> profileReports = new ArrayList<>();`.
- **`Report`**: se sustituye `userReports` por `@OneToMany(mappedBy = "report") List<Profile2Report> profileReports = new ArrayList<>();`.
- **`User`**: se elimina el campo `userReports` y el import de `User2Report`.
- **Se eliminan**: `User2Report.java`, `User2ReportPK.java`.
- **`ProfileDTO`**: se añade el campo `List<Long> reportIds` tras `actionIds`, sin anotaciones de validación adicionales (igual tratamiento que `actionIds`, que tampoco las tiene).
- **`UserDTO`**: se elimina el campo `reportIds`. Jackson ignorará cualquier `reportIds` presente en el JSON de entrada porque el record ya no declara esa propiedad (comportamiento por defecto sin `FAIL_ON_UNKNOWN_PROPERTIES`), cumpliendo el Requisito 6.5 sin configuración adicional.

### Core

- **`Profile2ReportRepository`** (nuevo, interfaz `JpaRepository<Profile2Report, Profile2ReportPK>`):
  - `List<Profile2Report> findByIdProfileId(Long profileId)`
  - `void deleteByIdProfileId(Long profileId)`

  Análogo a `Profile2ActionRepository`, sin métodos adicionales.

- **`User2ReportRepository`**: se elimina.

- **`ReportService`**:
  - Sustituye `User2ReportRepository` por `Profile2ReportRepository`.
  - `findByUser(Long userId)` cambia de firma conceptual: resuelve primero el `Profile` del usuario (vía `UserRepository` o un `ProfileRepository.findByUserId`, a decidir en implementación con el patrón ya usado por `UserDetailsService`) y después `profile2ReportRepository.findByIdProfileId(profileId)`. Si el usuario no tiene perfil, devuelve lista vacía sin consultar el repositorio de asociaciones.
  - `validateUserAccess(Long userId, Long reportId)` se reescribe sobre el mismo mecanismo: sin perfil → `AccessDeniedException`; con perfil, comprueba `findByIdProfileId(profileId)` contiene `reportId`.
  - El resto de métodos (`findAll`, `getFilters`, `execute`, `export`, exportación CSV/TXT, validación de filtros obligatorios) no cambian.

- **`ProfileService`**:
  - Constructor recibe `Profile2ReportRepository profile2ReportRepository` y `ReportRepository reportRepository` además de las dependencias actuales (`ProfileRepository`, `Profile2ActionRepository`, `ActionRepository`).
  - `create(ProfileDTO dto)`: tras `saveProfileActions`, llama a `saveProfileReports(savedProfile, dto.reportIds())`. Antes de persistir, `validateNoDuplicateReports(dto.reportIds())` y `requireGrantWhenGrantingReports(dto.reportIds())` (exige `PROFILE_GRANT` si `reportIds` no es nulo ni vacío, igual patrón que `requireGrantWhenGranting` para acciones).
  - `update(Long id, ProfileDTO dto)`: `validateNoDuplicateReports`, `requireGrantIfReportsChange(id, dto.reportIds())` (compara el conjunto solicitado contra `currentReportIds(id)`), reemplaza asociaciones (`deleteByIdProfileId` + `flush` + `saveProfileReports`) igual que con acciones.
  - `findById(Long id)`: añade `reportIds` cargados de `profile2ReportRepository.findByIdProfileId(id)` al `toDTO`.
  - `delete(Long id)`: añade `profile2ReportRepository.deleteByIdProfileId(id)` junto al borrado de acciones, antes de eliminar el perfil. Sigue fallando con `EntityInUseException` si el perfil tiene usuarios, sin tocar ninguna asociación (de informes ni de acciones).
  - `toDTO(Profile profile)` (override de criterios): añade `reportIds` cargados igual que `actionIds`.
  - Nuevos métodos privados `validateNoDuplicateReports`, `requireGrantWhenGrantingReports`, `requireGrantIfReportsChange`, `currentReportIds`, `saveProfileReports`, simétricos a sus equivalentes de acciones.
  - El mensaje de error de duplicados es `"The report list contains duplicates"` (Requisito 5.5), paralelo a `"The action list contains duplicates"`.

- **`UserService`**:
  - Se elimina la dependencia `User2ReportRepository` y el método `saveUserReportAssociations`.
  - Se elimina `validateNoDuplicateReports` (la de usuarios; `ProfileService` define la suya propia para informes de perfil).
  - `create`/`update`/`delete` dejan de tocar `user2report`.
  - El constructor pierde el parámetro `User2ReportRepository user2ReportRepository`; `ReportRepository` también se elimina si no lo usa ningún otro método de `UserService` (confirmar en implementación; si `UserService` no tiene otro uso de `ReportRepository`, se retira igual que el repositorio de asociación, Requisito 6.4).

### Webapp

- **`SecurityConfig`**: sin cambios en las reglas de `REPORT_READ`/`REPORT_EXECUTE` sobre `/api/v1/reports/**` (Requisito 7.6). Se añade `PROFILE_READ`/`PROFILE_WRITE` como autoridades válidas para `GET /api/v1/reports/all` y `GET /api/v1/reports/search`, además de `REPORT_READ`, siguiendo el patrón de autorización de endpoints `/references` por el consumidor (el Selector_Informes del Formulario_Perfil consume ese catálogo) — Requisito 7.5.
- **`ProfileController`/`UserController`**: sin cambios de ruta; los DTO ya reflejan los nuevos campos.
- **`GrantAuthorityChecker`**: sin cambios de API; `ProfileService` reutiliza `PROFILE_GRANT` para informes igual que para acciones.

### Dashboard

- **`profile-form`**: nueva sección "Informes asignados" (`data-testid="profile-reports-*"`) con `TpReportSelectedListComponent` (el mismo Selector_Informes hoy usado en `user-form`), junto a la sección de acciones existente. Envía `reportIds` en el payload de alta/edición. En modo solo lectura o sin `PROFILE_GRANT`, el selector oculta añadir/quitar (mismo patrón ya usado para `actionIds` con `PROFILE_GRANT`, si existe, o se replica el patrón de solo-lectura general del formulario).
- **`user-form`**: se elimina la sección `user-reports`, el import de `TpReportSelectedListComponent` y el campo `reportIds` de los valores iniciales.
- **`user-list`, `user-me`**: eliminan el uso de `reportIds`/`ReportRef` de `UserDTO`; `user-me` y el menú lateral siguen leyendo `Informes_Visibles` vía `ReportService.getReports` (`GET /api/v1/reports`), sin cambios de contrato en ese endpoint.
- **`user.model.ts`**: elimina `reportIds` y `ReportRef`.
- **`user.service.ts`**: elimina `getReports` (pasa a cubrirse por el `ReportService` ya existente, que seguía usándose para el catálogo).
- **`profile.model.ts` / servicio de perfiles**: añade `reportIds` al modelo de `Profile`/`ProfileDTO` del lado cliente.
- **i18n (`es.json`, `en.json`)**: mueve las claves `users.form.sectionReports`, `filterReports`, `addReport`, `removeReport`, `modal.*` a un espacio equivalente bajo `profiles.form.*`.

## Data Models

### Esquema `profile2report`

| Columna     | Tipo   | Nulo | Restricción |
|-------------|--------|------|--------------|
| `profile_fk`| BIGINT | No   | FK → `profile.id` (`profile2report_profile_FK`) |
| `report_fk` | BIGINT | No   | FK → `report.id` (`profile2report_report_FK`) |

- UK compuesta `profile2report_profile_fk_report_fk_UK` sobre (`profile_fk`, `report_fk`), tablespace `${tablespaceIndex}`.
- Tabla en esquema `${schemaName}`, tablespace `${tablespaceData}`.
- Sin columna de clave primaria propia: la identidad es la pareja (`profile_fk`, `report_fk`), igual que `profile2action` y `user2report`.

### Entidades Java

```mermaid
erDiagram
    PROFILE ||--o{ PROFILE2REPORT : "profile_fk"
    REPORT ||--o{ PROFILE2REPORT : "report_fk"
    USER }o--|| PROFILE : "profile_fk"

    PROFILE2REPORT {
        bigint profile_fk
        bigint report_fk
    }
```

### Migración de datos (changeset)

Pseudocódigo SQL embebido en el changeset (`<sql>`), análogo al patrón de `generatePlaceholderData`/semillas existentes:

```sql
INSERT INTO ${schemaName}.profile2report (profile_fk, report_fk)
SELECT DISTINCT u.profile_fk, ur.report_fk
FROM ${schemaName}.user2report ur
JOIN ${schemaName}.users u ON u.id = ur.user_fk
WHERE u.profile_fk IS NOT NULL;
```

La cláusula `DISTINCT` cubre el Requisito 2.4 (deduplicación) y la UK de `profile2report` actúa como salvaguarda adicional. El `WHERE u.profile_fk IS NOT NULL` cubre el Requisito 2.3 (usuarios sin perfil se omiten).

### Changesets Liquibase nuevos (resumen)

| Fichero | Carpeta | Contenido |
|---------|---------|-----------|
| `20270115-create-profile2report-table.xml` | `migrations/v2.0.0` | `createTable profile2report`, UK, FKs; `preConditions onFail="MARK_RAN"` de no-existencia. |
| `20270115-migrate-user2report-to-profile2report.xml` | `migrations/v2.0.0` | `<sql>` de migración DISTINCT; `preConditions` de existencia de `user2report` con `onFail="MARK_RAN"`; `rollback` que vacía las filas insertadas (o, dado que es un cambio de datos no determinista a la inversa, `rollback` documentado como no-op con eliminación de las filas resultantes de la migración mediante `DELETE` acotado por el propio `INSERT ... SELECT`, según patrón de semillas existentes). |
| `20270115-drop-user2report-table.xml` | `migrations/v2.0.0` | `dropTable user2report`; `preConditions` de existencia con `onFail="MARK_RAN"`; `rollback` que recrea la tabla original (mismo DDL que `20250106-create-user2report-table.xml`). |
| `20270115-seed-local-profile-admin-reports.xml` | `data/v2.0.0` | Inserta en `profile2report` una fila por cada informe sembrado y el perfil Administrador; `context="local"`; se incluye en `db.changelog-local.xml` después de `20250117-seed-local-reports.xml`; `preConditions onFail="MARK_RAN"` que no exige la existencia de `user2report` (Requisito 3.5). |

Los tres changesets de `migrations/v2.0.0` se añaden a `db.changelog-master.xml` tras los includes v2.0.0 existentes (Requisito 2.10). Las fechas (`20270115-*`) son provisionales; en implementación se ajustan a la fecha real de creación del fichero, manteniendo el prefijo `YYYYMMDD` y el orden relativo (tabla → migración de datos → drop).

Tras cualquier cambio de esquema, se regeneran los scripts de `template-dist/sql` con `template-dist/linux/generate-sql.sh` (Requisito 2.11).

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system-essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: Informes visibles = informes del perfil del usuario

Para cualquier Usuario y cualquier conjunto de Asociaciones_Perfil_Informe, `ReportService.findByUser` devuelve exactamente los Informes de `profile2report` cuyo `profile_fk` coincide con el Perfil del Usuario, sin duplicados y en cualquier caso en que el Usuario no tenga Perfil o su Perfil no tenga Informes la lista es vacía.

**Validates: Requirements 4.1, 4.2, 4.3, 4.9, 4.10**

### Property 2: Acceso a un informe coincide con la pertenencia al perfil

Para cualquier Usuario, cualquier Informe existente y cualquier conjunto de Asociaciones_Perfil_Informe, `ReportService.validateUserAccess` permite el acceso si y solo si el Informe pertenece al Perfil del Usuario; si el Usuario no tiene Perfil, el acceso se deniega siempre.

**Validates: Requirements 4.4, 4.5, 4.7**

### Property 3: Reemplazo de informes de un perfil es exacto (ida y vuelta)

Para cualquier Perfil válido y cualquier lista válida de `reportIds` sin duplicados y existentes, crear o actualizar el Perfil con esa lista y a continuación consultarlo con `findById` devuelve el mismo conjunto de `reportIds`, representados como conjunto (sin importar el orden).

**Validates: Requirements 5.2, 5.3, 5.4, 5.7, 5.11**

### Property 4: La actualización de informes de un perfil es idempotente

Para cualquier Perfil y cualquier lista válida de `reportIds`, actualizar el Perfil dos veces consecutivas con el mismo `reportIds` deja el mismo conjunto de Asociaciones_Perfil_Informe que tras la primera actualización.

**Validates: Requirements 5.12**

### Property 5: Duplicados en `reportIds` siempre fallan

Para cualquier lista de `reportIds` que contenga al menos un identificador repetido, `ProfileService.create`/`update` lanza `ValidationException` y no persiste ninguna Asociacion_Perfil_Informe nueva.

**Validates: Requirements 5.5**

### Property 6: `PROFILE_GRANT` se exige si y solo si cambia el conjunto de informes

Para cualquier Perfil, cualquier conjunto actual de `reportIds` y cualquier conjunto solicitado, `ProfileService.update` exige la autoridad `PROFILE_GRANT` si y solo si el conjunto solicitado (como conjunto, no como lista) difiere del conjunto actual; si coinciden, la operación no exige `PROFILE_GRANT` por este motivo. Para la creación, se exige `PROFILE_GRANT` si y solo si `reportIds` no es nulo ni vacío.

**Validates: Requirements 7.1, 7.2, 7.3**

### Reflexión de propiedades (eliminación de redundancia)

- Las propiedades de "informe asociado se ve" y "ningún duplicado en la salida" (Requisitos 4.1, 4.9) se combinan en la Property 1, porque ambas se verifican con el mismo generador: un conjunto de asociaciones perfil→informe sin duplicados en origen (garantizado por la UK) implica una salida sin duplicados.
- Los Requisitos 4.2 y 4.3 (usuario sin perfil, perfil sin informes) son casos límite del generador de la Property 1 (perfil nulo, o perfil con cero asociaciones) y no requieren una propiedad separada.
- El Requisito 4.10 (invariante: la lista no depende de datos por usuario) se verifica dentro de la Property 1 generando dos usuarios distintos con el mismo perfil y comprobando que obtienen la misma lista; no se necesita una propiedad adicional.
- Las condiciones de error de acceso (403 por informe no asociado, denegado si no hay perfil) se combinan en una sola Property 2 con un "si y solo si", en lugar de dos propiedades separadas para el caso positivo y el caso negativo.
- La ida y vuelta de creación y la de actualización (Requisitos 5.2–5.4, 5.7, 5.11) se combinan en la Property 3, ya que actualizar reemplaza el conjunto exactamente igual que crear lo establece: ambas verifican la misma invariante post-condición (`findById` refleja el conjunto escrito), solo cambia el punto de entrada.
- La exigencia de `PROFILE_GRANT` en creación y actualización (Requisitos 7.1–7.3) se combina en una sola Property 6 con generadores distintos para cada punto de entrada, en vez de dos propiedades independientes, porque la regla subyacente es idéntica: "se exige grant si y solo si el conjunto de informes del perfil cambia".

## Error Handling

| Situación | Excepción | Código HTTP | Capa |
|-----------|-----------|-------------|------|
| `reportIds` con duplicados al crear/actualizar Perfil | `ValidationException("The report list contains duplicates")` | 400 | `ProfileService` |
| `reportIds` contiene un id de Informe inexistente | `EntityNotFoundException("Report", id)` | 404 | `ProfileService` |
| Actor sin `PROFILE_GRANT` al cambiar `reportIds` | excepción lanzada por `GrantAuthorityChecker.checkGrant` (ya existente) | 403 | `ProfileService` |
| Informe inexistente en `filters`/`execute`/`export` | `EntityNotFoundException("Report", reportId)` | 404 | `ReportService` |
| Informe existente no asociado al Perfil del usuario | `AccessDeniedException` | 403 | `ReportService` |
| Usuario autenticado sin Perfil en `filters`/`execute`/`export` | `AccessDeniedException` | 403 | `ReportService` |
| Eliminar un Perfil con Usuarios asignados | `EntityInUseException` (ya existente) | 409 | `ProfileService` |
| Fallo durante el reemplazo de asociaciones en `update` | rollback transaccional (`@Transactional`), ninguna excepción nueva | 500 o la del fallo original | `ProfileService` |
| `user2report` ya no existe al evaluar la semilla local `20250117-seed-local-admin-reports` | `preConditions onFail="MARK_RAN"` evita el error; no se propaga excepción | N/A | Liquibase |
| Migración ejecutada dos veces sobre BD ya migrada | `preConditions onFail="MARK_RAN"` por changeset evita reintento y error | N/A | Liquibase |

El manejo de errores reutiliza el mecanismo global existente (`@ControllerAdvice` del `webapp`) sin introducir nuevos tipos de excepción: todas las excepciones empleadas (`ValidationException`, `EntityNotFoundException`, `AccessDeniedException`, `EntityInUseException`) ya existen en `domain.exception` y ya se traducen a los códigos HTTP indicados.

## Testing Strategy

### Enfoque dual

- **Tests unitarios (JUnit 5 + Mockito + AssertJ + Instancio)**: casos concretos, bordes y errores: informe inexistente en `filters`/`execute`/`export` (404), eliminación de perfil con usuarios asignados (409), ignorado de `reportIds` en `UserDTO` por `UserController`, mapeo de `toDTO` en `ProfileService`.
- **Tests de propiedades (jqwik, ya usado en el módulo `core`, mínimo 100 iteraciones)**: las seis propiedades de la sección anterior, implementadas con repositorios mockeados (Mockito) o un fake en memoria de `Profile2ReportRepository`/`ProfileRepository` para los casos de `create`/`update`/`findById`, evitando el coste de Testcontainers en el bucle de PBT.
- **Tests de integración (Testcontainers + PostgreSQL + MockMvc)**: migración Liquibase (Requisito 10.8), `ReportAccessIntegrationTest` reescrito sobre `Profile2Report`, `GrantSecurityIntegrationTest` con el nuevo caso de `PROFILE_GRANT` sobre informes, `UserControllerTest`/`ReportControllerTest` sin `reportIds` en `UserDTO`.
- **Tests de arquitectura (ArchUnit)**: confirmación de que `UserService` ya no depende de `ReportRepository`/`User2ReportRepository` tras el cambio, si el proyecto mantiene una regla de ese tipo; en caso contrario, se verifica por compilación y por `UserServiceTest`.
- **Tests Vitest (frontend)**: `user-form`, `user-list`, `user-me`, `profile-form`, `profile-list`, `user.service`, `report.service` actualizados para reflejar el nuevo campo `reportIds` en `ProfileDTO` y su ausencia en `UserDTO`.
- **Tests E2E (Playwright)**: sustitución de `TC-USR-11` por casos nuevos de asignación de informes a un Perfil en `profiles.spec.ts`, y un caso en `reports.spec.ts` donde un usuario con Perfil ve solo los informes de su Perfil y recibe 403 al acceder a uno no asociado.

### Property-Based Testing

PBT aplica a la lógica pura de resolución de acceso (`ReportService`) y de reemplazo/validación de asociaciones (`ProfileService`), porque ambas son funciones con entrada/salida clara (conjunto de asociaciones + petición → resultado) y el espacio de entradas (combinaciones de perfiles, informes y asociaciones) es grande. No aplica a la migración Liquibase, las semillas locales ni el Dashboard, que se cubren con tests de integración, smoke tests y Vitest/Playwright respectivamente, según los criterios de la sección "When PBT Is NOT Appropriate".

- Librería: **jqwik** (ya en uso en `template/core`, ver `UserServiceDuplicateReportsPropertyTest` y similares).
- Cada test de propiedad se configura con mínimo 100 iteraciones (`@Property(tries = 100)` o superior).
- Cada test se etiqueta con un comentario `// Feature: profile-reports-association, Property N: <texto>` referenciando la propiedad del diseño.
- Cada propiedad del diseño se implementa con un único método de test `@Property`.

| Property | Clase de test propuesta | Sustituye a |
|----------|--------------------------|-------------|
| 1 | `ReportServiceVisibleReportsPropertyTest` | — |
| 2 | `ReportServiceAccessControlPropertyTest` | — |
| 3 | `ProfileServiceReportsCrudRoundTripPropertyTest` | — |
| 4 | `ProfileServiceReportsUpdateIdempotencePropertyTest` | — |
| 5 | `ProfileServiceDuplicateReportsPropertyTest` | `UserServiceDuplicateReportsPropertyTest` (eliminado) |
| 6 | `ProfileServiceReportsGrantPropertyTest` | — |

`Profile2ReportPKTest` (igualdad y `hashCode`) se añade como test unitario convencional, análogo a `Profile2ActionPKTest` si existe, sustituyendo a `User2ReportPKTest` (eliminado).
