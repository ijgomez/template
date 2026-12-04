# Project: template

Enterprise application template — monorepo with Java backend + Angular frontend.

## Repository Layout

```
template/                   # workspace root
├── template/               # Maven multi-module parent (groupId: org.myorganization.template)
│   ├── commons/            # shared utilities, base classes
│   ├── cluster/            # heartbeat/cluster coordination (depends on core, commons); hosts ClusterLockService and ClusterHeartbeatService implementing the Heartbeat* interfaces
│   ├── domain/             # JPA entities, pure Java (depends on commons); hosts Liquibase changelogs (src/main/resources/db/changelog/**, XML)
│   ├── core/               # business logic, Spring services (depends on domain; must not depend on cluster)
│   ├── webapp/             # REST API, security, Spring Boot app — WAR (depends on core, cluster)
│   └── dashboard/          # Angular 22 SPA (standalone project, npm)
├── template-docker/        # Dockerfiles + docker-compose
├── template-dist/          # deployment scripts (linux/windows)
└── template-docs/          # project documentation (markdown)
```

## Module Dependency Chain

commons → domain → core → cluster → webapp

## Key Invariants

- `domain` must stay Spring-free (only Jakarta Persistence allowed).
- Business logic lives in `core`, never in `webapp`.
- Frontend is built by `frontend-maven-plugin` inside `webapp/pom.xml`; output copied to WAR static resources.
- Liquibase changelogs are XML only, living in `domain` (`src/main/resources/db/changelog/**`); applied at runtime from the classpath and runnable manually via `liquibase-maven-plugin` in `domain/pom.xml`.
- WAR packaging (not JAR).

## Cross-references

- Tech stack details: `mem:tech_stack`
- Build/test/run commands: `mem:suggested_commands`
- Code style and naming: `mem:conventions`
- CI verification steps: `mem:task_completion`
