# Reglas de Codificación — Maven

Directrices para la gestión de builds del backend con Maven.

## General

- Maven es el sistema de gestión de builds del backend (Java / Spring Boot).
- Usar siempre la versión más reciente estable del Maven Wrapper (`mvnw`) incluido en el proyecto.
- El fichero principal es `pom.xml` en la raíz del módulo backend.

## Estructura del POM

- Declarar siempre `<groupId>`, `<artifactId>`, `<version>` y `<packaging>`.
- Usar `<parent>` apuntando a `spring-boot-starter-parent` para heredar la gestión de versiones.
- Centralizar versiones de dependencias en `<properties>`.
- No declarar versiones directamente en `<dependency>` si ya están gestionadas por el BOM de Spring Boot.

## Gestión de Dependencias

- Scopes: `compile` (por defecto), `test`, `provided`.
- En `webapp` (WAR), `spring-boot-starter-tomcat` se excluye de `spring-boot-starter-web` y se declara `provided`: así no se empaqueta `tomcat-embed-core` (trae sus propias clases `jakarta.servlet.*` y rompe el despliegue en WildFly con `IncompatibleClassChangeError`), pero `spring-boot:run` sigue funcionando. Por el mismo motivo se excluye `tomcat-embed-el` de `spring-boot-starter-validation` (el EL lo aporta el contenedor). Igualmente, `spring-boot-starter-logging` (Logback) se declara `provided` en `webapp`: WildFly aporta SLF4J sobre JBoss LogManager y Spring Boot falla con `LoggerFactory is not a Logback LoggerContext` si Logback viaja en el WAR.
- Drivers JDBC en `webapp` (H2 y PostgreSQL): su scope lo gobierna la propiedad `db.driver.scope`. Por defecto (build sin `-P`, equivalente a `dist` por SEC-04) vale `provided` y los perfiles `local` y `test` la pasan a `runtime`, de modo que el WAR por defecto y el de `dist` no llevan los drivers en `WEB-INF/lib` (Spring Boot los deja en `WEB-INF/lib-provided`, que WildFly no carga) y el DataSource lo aporta WildFly por JNDI (`java:jboss/datasources/TemplateDS`). Se usa scope y no `packagingExcludes` porque este último no filtra las librerías. Además, por defecto (build sin `-P` o `dist`) `spring-boot.repackage.skip=true`: el WAR es un WAR plano (sin `WEB-INF/lib-provided` ni cargador `java -jar`) pensado sólo para contenedor; el arranque lo hace `SpringBootServletInitializer`. `local` y `test` lo ponen a `false` y conservan el repackage.
- Apache CXF no está gestionado por el BOM de Spring Boot: su versión se declara en la propiedad `cxf.version` del POM padre. `ws` usa `cxf-spring-boot-starter-jaxws` (SOAP) y `cxf-spring-boot-starter-jaxrs` (REST, con `jackson-jakarta-rs-json-provider` para JSON), excluyendo `spring-boot-starter-tomcat` (el servlet lo aporta WildFly), por el mismo motivo que en `webapp`.
- `domain` declara `hibernate-core` con scope `provided` (versión del BOM) solo para las anotaciones/tipos de Hibernate que JPA no cubre, como `@JdbcTypeCode(SqlTypes.JSON)` en columnas `jsonb`; el runtime lo aporta `core`/`webapp`.
- `core` declara `com.networknt:json-schema-validator` (validación JSON Schema de las definiciones de informe) y `com.github.jsqlparser:jsqlparser` (validación de que la consulta es un único `SELECT`). Ninguna está gestionada por el BOM de Spring Boot: sus versiones están en las propiedades `json-schema-validator.version` y `jsqlparser.version` del POM padre. Con JSqlParser en el classpath, `webapp` fija `NativeQueryEnhancerSelector` para que Spring Data no cambie el parseo de las consultas nativas; los tests de integración de `core` que arrancan un contexto JPA propio deben fijar el mismo selector.
- `core` declara `spring-boot-starter-cache` y `com.github.ben-manes.caffeine:caffeine` (caché local, perfiles `local`/`test`), y `spring-boot-starter-data-redis` (cliente Lettuce) con `tools.jackson.core:jackson-databind` (Jackson 3, serialización JSON de los valores) para la caché distribuida del perfil `dist`; todas con versión del BOM de Spring Boot (`CacheConfig`, `template.cache.*`). `webapp` desactiva los repositorios Redis (`spring.data.redis.repositories.enabled=false`) y su health (`management.health.redis.enabled=false`). Los servicios usan `@Cacheable`/`@CacheEvict` sobre los nombres de caché declarados en `CacheConfig`; cada caché está acotada (tamaño) y con TTL. Solo se cachean datos que toleran quedar obsoletos hasta el TTL en otros nodos; nunca seguridad (perfiles, acciones, tokens) ni estado de cluster.
- `core` declara `spring-boot-starter-validation` con scope `test`: en producción el proveedor de Bean Validation lo aporta `webapp`, pero los tests de integración de `core` enlazan propiedades `@Validated` (p. ej. `SqlEditorProperties`) y necesitan un proveedor en el classpath.
- `core` declara `spring-boot-configuration-processor` como `optional` (versión del BOM): el procesador ya se ejecuta vía `annotationProcessorPaths`, pero STS/Eclipse avisa si no lo encuentra en el classpath al usar `@ConfigurationProperties`.
- Agrupar dependencias por categoría con comentarios.
- Evitar dependencias transitivas innecesarias con `<exclusions>`.

## Plugins

- `spring-boot-maven-plugin` para generar el jar ejecutable.
- `maven-surefire-plugin` para tests unitarios.
- `maven-failsafe-plugin` para tests de integración (`*IT.java`).
- `maven-compiler-plugin` con `<release>21</release>` y `annotationProcessorPaths` con Lombok, `hibernate-processor` (Static Metamodel de JPA, versión `${hibernate.version}`) y `spring-boot-configuration-processor` (versión `${spring-boot.version}`), definidos en el `pluginManagement` del POM padre. Las versiones vienen de las propiedades del BOM de Spring Boot. Al definir `annotationProcessorPaths` solo se ejecutan los procesadores declarados.
- `jacoco-maven-plugin` para cobertura de tests. Configurado en el POM padre y **activo por defecto** en todos los módulos que compilan Java (declarado en `<build><plugins>`), por lo que la cobertura se mide por módulo en cualquier `mvn verify` sin necesidad de activar el perfil `test`. Genera reportes separados para tests unitarios (Surefire → `jacoco.exec`, reporte en `target/site/jacoco`) e integración (Failsafe → `jacoco-it.exec`, reporte en `target/site/jacoco-it`), más un reporte combinado (`jacoco-merged.exec` → `target/site/jacoco-merged`). Los módulos sin tests no generan datos hasta que se les añadan tests. Del cálculo de cobertura se **excluye el modelo de datos sin lógica de negocio** vía `<excludes>` del plugin (patrones sobre la clase compilada): `**/dto/**`, `**/criteria/**`, `**/enums/**`, `**/exception/**` y las entities JPA que son sólo getters/setters. Se mantiene en cobertura las clases del paquete `entity` con lógica real (`BaseEntity` y las claves compuestas `*PK`). Al añadir nuevas entities-POJO o DTOs sueltos sin lógica, agregar su exclusión (p. ej. `**/entity/<Nombre>.class`). Además, `webapp` genera un **reporte agregado** (`report-aggregate`) con la cobertura de todos los módulos del reactor en `webapp/target/site/jacoco-aggregate`; para ello `webapp` declara explícitamente como dependencia todos los módulos (`commons`, `cluster`, `domain`, `core`, `ws`), que ya llegaban en compile de forma transitiva. El agregado se obtiene ejecutando el reactor completo (`mvn verify`).
- `sonar-maven-plugin` para análisis de calidad.
- `maven-war-plugin` en `webapp`: el WAR sólo incluye el `application-<perfil>.yml` del perfil Maven activo. `packagingExcludes` usa la propiedad `war.excluded.profiles` (por defecto y en cada perfil `local`/`dist`/`test` del POM padre excluye los de los otros perfiles). El artefacto se llama `template.war` (`<finalName>template</finalName>` en `webapp`). Se excluye en el empaquetado, no en los recursos, para que los tests sigan viendo `application-test.yml` en `target/classes`.
- `maven-war-plugin` también añade al `MANIFEST.MF` la entrada `Logging-Profile` con el valor de la propiedad `war.logging.profile` (`template` por defecto y en `dist`; vacía en `local` y `test`), que enlaza el WAR con el logging profile de WildFly.
- `frontend-maven-plugin` (com.github.eirslett, v1.15.1) en el módulo **`dashboard`**: instala Node.js, ejecuta `npm install`, compila el frontend Angular (`generate-resources`) y ejecuta sus **tests unitarios** (`ng test --no-watch`) en la fase `test` de Maven. Skippable con `-Dfrontend.skip=true` (todo el frontend) o `-Dfrontend.test.skip=true` (solo los tests de Angular). El módulo `webapp` ya no compila el frontend: solo copia el `dist/` generado por `dashboard` al WAR (paso también gobernado por `frontend.skip`) y declara una dependencia `pom`/`provided` a `template-dashboard` para forzar el orden del reactor.
- `liquibase-maven-plugin` (org.liquibase) en `domain`: ejecución manual de migraciones (`mvn liquibase:update`) usando `src/main/resources/liquibase.properties`. Sus dependencias (`liquibase-core`, `postgresql`) se declaran **dentro de `<plugin><dependencies>`**, no como dependencias del módulo, para que `domain` siga siendo Java puro en compile.

## Estructura Multi-módulo

Estructura de módulos y responsabilidades: ver [project-structure.md](../../01-introduction/project-structure.md).

Orden de reactor: `commons → domain → core → cluster → ws → dashboard → webapp`
(el `dashboard` se construye antes que `webapp` para que el `dist/` exista al empaquetar el WAR).

Packaging relevante para el build: el POM padre y `dashboard` son `packaging: pom`; `webapp` genera el WAR y empaqueta el `dist/` del dashboard.

## Comandos Habituales

```bash
./mvnw clean install              # Compilar, testear y empaquetar
./mvnw spring-boot:run            # Arrancar la aplicación en local
./mvnw test                       # Ejecutar tests unitarios
./mvnw verify                     # Tests unitarios + integración + cobertura JaCoCo
./mvnw clean package -DskipTests  # Empaquetar sin ejecutar tests
./mvnw verify sonar:sonar         # Tests, cobertura y análisis SonarQube
```

## Buenas Prácticas

- No hacer commit del directorio `target/`.
- Versionar el Maven Wrapper (`.mvn/` y `mvnw`).
- Usar perfiles: `local`, `dist`, `test`.
- Mantener el `pom.xml` ordenado y legible.
