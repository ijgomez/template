# Configuración del entorno de desarrollo

## Introducción

Esta guía describe los pasos para configurar el entorno de desarrollo local una vez instalado el [software necesario](installation.md). Al finalizar, se dispondrá de una base de datos operativa, el backend y el frontend listos para trabajar.

---

## Base de datos

El proyecto utiliza PostgreSQL 18 como base de datos. Existen dos opciones para configurarla en local.

### Opción 1: PostgreSQL con Docker (recomendada)

Es la forma más rápida de tener la base de datos disponible sin instalación adicional.

```bash
cd template-docker
cp .env.example .env    # Solo la primera vez
docker compose up -d postgres
```

Esto levanta una instancia de PostgreSQL 18 con la siguiente configuración por defecto:

| Parámetro | Valor       |
|-----------|-------------|
| Host      | `localhost` |
| Puerto    | `5432`      |
| Base      | `template`  |
| Usuario   | `template`  |
| Contraseña| `template`  |

Los valores pueden personalizarse editando el fichero `.env`.

### Opción 2: PostgreSQL local

Si se ha instalado PostgreSQL de forma nativa, crear la base de datos y el usuario:

```sql
CREATE USER template WITH PASSWORD 'template';
CREATE DATABASE template OWNER template;
GRANT ALL PRIVILEGES ON DATABASE template TO template;
```

Verificar la conexión:

```bash
psql -h localhost -U template -d template
```

### Migraciones de esquema (Liquibase)

Las migraciones se ejecutan automáticamente al arrancar la aplicación Spring Boot. No es necesario ejecutarlas manualmente salvo que se quiera aplicar migraciones sin arrancar el backend:

```bash
cd template/domain
mvn liquibase:update -Plocal
```

Los changelogs se encuentran en `template/domain/src/main/resources/db/changelog/` en formato XML.

---

## Configuración del backend

### Perfiles de Spring Boot

La aplicación utiliza perfiles para separar la configuración por entorno:

| Perfil  | Fichero                    | Uso                                                |
|---------|----------------------------|----------------------------------------------------|
| `local` | `application-local.yml`    | Desarrollo local (activo por defecto)              |
| `dist`  | `application-dist.yml`     | Distribución (variables externalizadas)            |
| `test`  | `application-test.yml`     | Tests (usa Testcontainers para PostgreSQL)          |

El perfil `local` se activa por defecto gracias al POM padre. No es necesario configurar nada adicional si se usa la base de datos con los valores por defecto.

### Variables de configuración local

El fichero `template/webapp/src/main/resources/application-local.yml` contiene:

| Propiedad                      | Valor por defecto                           | Descripción                         |
|--------------------------------|---------------------------------------------|-------------------------------------|
| `spring.datasource.url`       | `jdbc:postgresql://localhost:5432/template`  | URL de conexión a PostgreSQL        |
| `spring.datasource.username`  | `template`                                  | Usuario de base de datos            |
| `spring.datasource.password`  | `template`                                  | Contraseña de base de datos         |
| `server.port`                 | `8080`                                      | Puerto del servidor                 |
| `template.jwt.secret`                  | (clave de desarrollo)                       | Clave para firmar tokens JWT        |
| `template.jwt.access-token-expiration` | `3600000` (1h)                              | Tiempo de vida del access token     |
| `template.jwt.refresh-token-expiration`| `604800000` (7d)                            | Tiempo de vida del refresh token    |
| `template.cors.allowed-origins`        | `http://localhost:4200`                     | Orígenes CORS permitidos            |
| `template.cluster.heartbeat-interval`  | `30000` (30s)                               | Intervalo del heartbeat del cluster |
| `template.cluster.dead-node-timeout`   | `300000` (5min)                             | Timeout para nodos inactivos        |

### Informes (`template.reports.*`)

| Propiedad                                        | Valor por defecto | Descripción                                                              |
|--------------------------------------------------|-------------------|--------------------------------------------------------------------------|
| `template.reports.statement-timeout`             | `30s`             | `statement_timeout` de las conexiones de informes (`REPORTS_STATEMENT_TIMEOUT`) |
| `template.reports.max-export-rows`               | `100000`          | Máximo de filas exportadas (`REPORTS_MAX_EXPORT_ROWS`)                   |
| `template.reports.datasources.<nombre>.url`      | —                 | URL JDBC; `default` obligatorio fuera de `local` y `test`                |
| `template.reports.datasources.<nombre>.username` | —                 | Usuario de BD con permisos solo `SELECT`                                 |
| `template.reports.datasources.<nombre>.password` | —                 | Contraseña (no versionar)                                                |
| `template.reports.datasources.<nombre>.dialect`  | `POSTGRESQL`      | Dialecto SQL                                                             |

En `local` y `test`, el datasource `default` reutiliza el principal. En `dist` se alimenta con `REPORTS_DS_DEFAULT_URL`, `REPORTS_DS_DEFAULT_USERNAME` y `REPORTS_DS_DEFAULT_PASSWORD`. Detalle en [report-definitions.md](../02-functional/reports/report-definitions.md#34-configuración-templatereports).

### Caché (`template.cache.*`)

Caché de lectura para datos de referencia que casi no cambian, sobre la abstracción de caché de Spring. El proveedor depende del perfil:

| Perfil          | Proveedor | Alcance                                                                 |
|-----------------|-----------|-------------------------------------------------------------------------|
| `local`, `test` | Caffeine  | Local a cada nodo (en memoria)                                          |
| `dist`          | Redis     | Compartida por todos los nodos; las invalidaciones llegan a todos       |

Comportamiento en `dist` cuando Redis falla:

- **Redis no configurado** (sin `spring.data.redis.host`/`SPRING_DATA_REDIS_HOST`): la aplicación arranca con Caffeine local y deja un aviso (`WARN`) en el log.
- **Redis configurado pero caído** (al arrancar o después): la aplicación arranca y funciona leyendo de la base de datos; cada fallo de caché se registra como `WARN` (como máximo uno por minuto, con el número de fallos omitidos). Al volver Redis, la caché se reanuda sola. Una invalidación perdida durante la caída se corrige al expirar el TTL.
- El health de Redis está desactivado (`management.health.redis.enabled=false`): una caída de la caché no marca el nodo como `DOWN`.

| Propiedad                               | Valor por defecto                                  | Descripción                                                         |
|-----------------------------------------|----------------------------------------------------|---------------------------------------------------------------------|
| `template.cache.enabled`                | `true`                                             | `false` desactiva todas las cachés (`CACHE_ENABLED`)                |
| `template.cache.type`                   | `caffeine` (`redis` en `dist`, `CACHE_TYPE`)       | Proveedor: `caffeine` o `redis`                                     |
| `template.cache.default-spec`           | `maximumSize=500,expireAfterWrite=60s,recordStats` | Spec de Caffeine para cualquier caché sin entrada propia            |
| `template.cache.specs.<nombre>`         | —                                                  | Spec de Caffeine de una caché concreta                              |
| `template.cache.redis.default-ttl`      | `60s` (`CACHE_REDIS_DEFAULT_TTL` en `dist`)        | TTL en Redis de cualquier caché sin entrada propia                  |
| `template.cache.redis.ttls.<nombre>`    | —                                                  | TTL en Redis de una caché concreta                                  |
| `template.cache.redis.key-prefix`       | `template:cache:`                                  | Prefijo de las claves (permite compartir la instancia Redis)        |
| `spring.data.redis.host` / `port` / `password` | — (`SPRING_DATA_REDIS_*`)                   | Conexión a Redis (solo `dist`)                                      |
| `spring.data.redis.timeout` / `connect-timeout` | `500ms` / `1s` en `dist` (`REDIS_COMMAND_TIMEOUT`, `REDIS_CONNECT_TIMEOUT`) | Tiempos máximos; acotan la espera cuando Redis no responde |

Cachés actuales: `parameters` (`ParameterService.findByCode`), `reportDefinitions` (`ReportDefinitionService.findByReportId`) y `reportDefinitionDocuments` (`ReportDefinitionLoader.load`, definición ya interpretada que usa la ejecución de informes). Las escrituras invalidan por clave (inmediato en ambos proveedores). Los resultados vacíos no se cachean. En Redis los valores se guardan como JSON con un tipo fijo por caché: al añadir una caché nueva hay que declarar su nombre y tipo de valor en `CacheConfig`. No se cachean permisos, perfiles, acciones, tokens ni estado de cluster.

### Personalizar la configuración local

Si se necesitan valores distintos (por ejemplo, otro puerto de base de datos), editar directamente `application-local.yml`. Este fichero no contiene credenciales de producción y está diseñado para ser modificado por cada desarrollador.

---

## Configuración del frontend

### Variables de entorno

La configuración del frontend se gestiona mediante ficheros `environment.ts` ubicados en `template/dashboard/src/environments/`:

| Fichero                | Configuración Angular | Uso              |
|------------------------|-----------------------|------------------|
| `environment.ts`       | `local`               | Desarrollo local |
| `environment.dist.ts`  | `dist`                | Distribución     |
| `environment.test.ts`  | `test`                | Tests            |

Variables principales en `environment.ts`:

| Variable             | Valor por defecto                | Descripción                    |
|----------------------|----------------------------------|--------------------------------|
| `apiUrl`             | `http://localhost:8080/template`  | URL base de la API backend     |
| `tokenRefreshMargin` | `60000`                          | Margen para renovar token (ms) |

### Instalar dependencias

```bash
cd template/dashboard
npm install
```

---

## Configuración del IDE

### IntelliJ IDEA (recomendado para backend)

1. Importar como proyecto Maven desde la raíz `template/`.
2. Configurar el SDK del proyecto a Java 21.
3. Marcar los directorios `src/main/java` como Sources Root y `src/test/java` como Test Sources Root en cada módulo.
4. Configurar el perfil de ejecución de Spring Boot:
   - Main class: la clase `@SpringBootApplication` en el módulo `webapp`.
   - Active profiles: `local`.
   - Working directory: `template/webapp`.

### VS Code / Kiro (recomendado para frontend)

1. Abrir la carpeta raíz del workspace (`template/`).
2. Instalar las extensiones recomendadas:
   - Angular Language Service
   - ESLint / Prettier
   - SCSS IntelliSense

---

## Docker: entorno completo (opcional)

Para levantar todo el stack (base de datos + backend + frontend) sin configuración manual:

```bash
cd template-docker
cp .env.example .env    # Solo la primera vez
docker compose up -d
```

Servicios disponibles:

| Servicio   | Puerto | Descripción                    |
|------------|--------|--------------------------------|
| PostgreSQL | 5432   | Base de datos                  |
| Backend    | 8080   | API REST (Spring Boot)         |
| Frontend   | 4200   | Aplicación Angular (via Nginx) |

Para detener:

```bash
docker compose down
```

Para detener y eliminar datos:

```bash
docker compose down -v
```

---

## Verificación del entorno

Una vez configurado todo, verificar que el entorno está operativo:

1. **Base de datos:** Conectar con `psql -h localhost -U template -d template` y comprobar que responde.
2. **Backend:** Arrancar con `mvn spring-boot:run -pl webapp -Plocal` desde `template/` y verificar que `http://localhost:8080/template` responde.
3. **Frontend:** Arrancar con `ng serve` desde `template/dashboard/` y verificar que `http://localhost:4200` carga la aplicación.

---

## Resolución de problemas

| Problema                       | Solución                                                                    |
|--------------------------------|-----------------------------------------------------------------------------|
| Error de conexión a PostgreSQL | Verificar que PostgreSQL está arrancado y las credenciales coinciden         |
| `Port 8080 already in use`     | Detener el proceso que ocupa el puerto o cambiar en `application-local.yml` |
| `Port 4200 already in use`     | Usar `ng serve --port 4201`                                                 |
| `JAVA_HOME` no configurado     | Configurar la variable de entorno apuntando al JDK 21                       |
| `ng: command not found`        | Instalar Angular CLI: `npm install -g @angular/cli@22`                      |
| Migraciones Liquibase fallan   | Verificar conexión a BD y que el schema existe                              |
| Docker no arranca              | Verificar que Docker Desktop está ejecutándose                              |

---

## Siguiente paso

Con el entorno configurado, consultar la guía de [construcción y arranque](build.md) para compilar y ejecutar el proyecto.
