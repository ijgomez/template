# Implementation Plan

## Overview

Se implementa el visualizador JMX de Administración en cuatro bloques: acción de seguridad y DTOs (`domain`), conversión, enmascarado y servicio (`core`), endpoints y seguridad (`webapp`) y pantalla Angular (`dashboard`). La verificación (compilación y tests) se agrupa en los checkpoints, no tras cada fichero. Las pruebas de propiedades usan jqwik, con al menos 100 iteraciones.

## Tasks

- [x] 1. Acción de seguridad y DTOs en `domain`
  - [x] 1.1 Sembrar la acción `JMX_VIEWER_READ`
    - Añadir el changeset `20261230-seed-jmx-viewer-read-action` a `data/v2.0.0/20261027-seed-actions.xml` (tipo `READ`, nombre "Administración > Visualizador JMX", precondición `MARK_RAN` si ya existe, rollback explícito)
    - Crear `data/v2.0.0/20261230-seed-local-profile-admin-jmx-viewer.xml` (contexto `local`, `INSERT ... SELECT` idempotente al perfil Administrador) e incluirlo en `db.changelog-local.xml`
    - _Requirements: 1.1, 2.6_
  - [x] 1.2 Crear los DTOs
    - Records `JmxDomainDTO`, `JmxMBeanSummaryDTO`, `JmxMBeanDetailDTO`, `JmxAttributeDTO`, `JmxOperationDTO` y `JmxParameterDTO` en `domain`, sin dependencias de Spring
    - _Requirements: 3.1, 3.3, 4.1, 4.2, 4.3, 5.5, 6.1_

- [x] 2. Conversión y enmascarado de valores en `core`
  - [x] 2.1 Implementar `JmxViewerProperties`
    - `@ConfigurationProperties("template.jmx-viewer")` validado: `max-value-length` (10000), `max-collection-items` (500), `max-depth` (6) y `sensitive-patterns` (`password`, `secret`, `token`, `credential`, `key`)
    - _Requirements: 5.3, 5.4, 6.4_
  - [x] 2.2 Implementar `SensitiveValueMasker`
    - `isSensitive(name)` por subcadena sin distinguir mayúsculas y constante `MASK = "******"`
    - _Requirements: 6.1, 6.2, 6.4_
  - [x] 2.3 Implementar `JmxValueConverter`
    - Conversión según la tabla del diseño (primitivos, texto, fechas, enums, arrays, colecciones, `Map`, `CompositeData`, `TabularData`, otros)
    - Límites de longitud, de elementos y de profundidad con marca `truncated`; enmascarado de claves sensibles en cualquier nivel
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 6.3_
  - [x] 2.4 Escribir test de propiedad para la serialización
    - **Property 3: La conversión produce siempre JSON serializable**
    - **Validates: Requirements 5.1**
  - [x] 2.5 Escribir test de propiedad para el truncado de colecciones
    - **Property 4: Truncado de colecciones**
    - **Validates: Requirements 5.3**
  - [x] 2.6 Escribir test de propiedad para el truncado de texto
    - **Property 5: Truncado de texto**
    - **Validates: Requirements 5.4**
  - [x] 2.7 Escribir test de propiedad para el enmascarado por nombre de atributo
    - **Property 7: Enmascarado por nombre de atributo**
    - **Validates: Requirements 6.1, 6.2**
  - [x] 2.8 Escribir test de propiedad para el enmascarado anidado
    - **Property 8: Enmascarado de claves sensibles anidadas**
    - **Validates: Requirements 6.3**
  - [x] 2.9 Escribir tests unitarios de configuración
    - Valores por defecto de `JmxViewerProperties` y sobrescritura de los patrones sensibles
    - _Requirements: 6.4_

- [x] 3. Servicio de consulta y auditoría en `core`
  - [x] 3.1 Implementar `JmxViewerService`
    - `listDomains`, `listMBeans(domain, search)` y `getMBean(name)` sobre el `MBeanServer` de la plataforma, inyectado como bean
    - Orden alfabético, recuentos por dominio, filtro por subcadena sin distinguir mayúsculas
    - Detalle con clase, descripción, atributos (lectura individual con aislamiento de fallos) y operaciones solo listadas
    - Rechazo de nombres inválidos o con comodines (`ValidationException`) y de MBeans no registrados (`EntityNotFoundException`)
    - Registro de auditoría directo con `AuditService.log` para éxito y fallo, sin valores de atributos
    - _Requirements: 2.5, 3.1, 3.2, 3.3, 3.4, 4.1, 4.2, 4.3, 4.6, 4.7, 5.5, 7.1, 7.2, 7.3, 7.4_
  - [x] 3.2 Escribir test de propiedad para dominios y MBeans
    - **Property 1: Dominios y MBeans ordenados y contados**
    - **Validates: Requirements 3.1, 3.2, 3.3**
  - [x] 3.3 Escribir test de propiedad para la búsqueda
    - **Property 2: La búsqueda filtra por subcadena sin distinguir mayúsculas**
    - **Validates: Requirements 3.4**
  - [x] 3.4 Escribir test de propiedad para el aislamiento de fallos
    - **Property 6: Un atributo que falla no afecta a los demás**
    - **Validates: Requirements 5.5**
  - [x] 3.5 Escribir test de propiedad para nombres inválidos
    - **Property 9: Un nombre inválido se rechaza con 400**
    - **Validates: Requirements 4.7**
  - [x] 3.6 Escribir test de propiedad para solo lectura
    - **Property 10: El servicio nunca modifica ni invoca**
    - **Validates: Requirements 2.5**
  - [x] 3.7 Escribir tests unitarios de `JmxViewerService`
    - 404 y 400, metadatos del detalle, auditoría (usuario, fecha y `ObjectName`, ausencia de valores con un valor centinela, fallos e invalidez) y auditoría del árbol
    - _Requirements: 4.1, 4.6, 4.7, 7.1, 7.2, 7.3, 7.4_
  - [x] 3.8 Escribir `JmxViewerServiceIT`
    - Contra el `MBeanServer` real: `java.lang:type=Memory` y `java.lang:type=Runtime` devuelven atributos y operaciones, y un MBean de test con atributo `password` se devuelve enmascarado
    - _Requirements: 4.2, 4.3, 6.1_

- [x] 4. Checkpoint del backend de negocio
  - Compilar y ejecutar los tests de `domain` y `core` en una sola pasada. Preguntar al usuario si surge alguna duda.

- [x] 5. Endpoints y seguridad en `webapp`
  - [x] 5.1 Crear `JmxViewerController` y `JmxViewerControllerImpl`
    - Interfaz con las anotaciones Spring: `GET /api/v1/administration/jmx/domains`, `GET /mbeans` (`domain`, `search` con `@Size(max = 200)`) y `GET /mbean` (`name` con `@NotBlank`)
    - Implementación sin lógica de negocio, que obtiene el usuario autenticado y delega en `JmxViewerService`
    - _Requirements: 2.1, 3.1, 3.2, 3.4, 4.1_
  - [x] 5.2 Configurar la seguridad en `SecurityConfig`
    - Constantes `JMX_ALL_PATH` y `AUTHORITY_JMX_VIEWER_READ`
    - `denyAll()` para POST, PUT, PATCH y DELETE sobre `JMX_ALL_PATH` y `hasAuthority` para GET, antes de las reglas genéricas
    - _Requirements: 2.2, 2.3, 2.4_
  - [x] 5.3 Escribir tests del controlador y la seguridad
    - MockMvc: 200, 400, 404, 401, 403 y 405 en POST, PUT, PATCH y DELETE; el cuerpo de error no contiene trazas
    - Añadir `/api/v1/administration/jmx/domains` a `AuthorizationEnforcementProperties`
    - Regla ArchUnit: el controlador solo declara métodos GET
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 4.6, 4.7_

- [x] 6. Modelos y servicio Angular
  - [x] 6.1 Crear modelos y `JmxViewerService`
    - `core/models/jmx-viewer.model.ts` y `core/services/jmx-viewer.service.ts` con `findDomains()`, `findMBeans(domain?, search?)` y `findMBean(name)`
    - _Requirements: 3.1, 3.2, 3.4, 4.1_
  - [x] 6.2 Escribir tests del servicio Angular
    - URLs y parámetros de cada llamada, con `HttpTestingController`
    - _Requirements: 3.1, 3.2, 3.4, 4.1_

- [x] 7. Pantalla del visualizador JMX
  - [x] 7.1 Implementar el árbol
    - Componente `jmx-tree` con `role="tree"`, navegación con flechas, dominios con su recuento, expansión que pide los MBeans, buscador con retardo de 300 ms y mensaje sin resultados
    - _Requirements: 3.1, 3.2, 3.3, 3.4, 3.5, 8.5_
  - [x] 7.2 Implementar el detalle y el valor estructurado
    - Componentes `jmx-mbean-detail` y `jmx-value` (recursivo): cabecera, tabla de atributos con `<caption>`, lista de operaciones sin controles de invocación, texto `null`, valor enmascarado e indicador de truncado
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 5.2, 5.3, 5.4, 5.6, 8.5_
  - [x] 7.3 Implementar `JmxViewerComponent`
    - Composición de árbol y detalle, botón "Actualizar" (árbol o atributos), indicador de progreso, errores con el mecanismo de notificación existente y mensaje si el MBean ya no existe
    - Diseño apilado en móvil, con los componentes `tp-*` compartidos
    - _Requirements: 3.6, 4.6, 4.8, 8.1, 8.3, 8.4, 8.6_
  - [x] 7.4 Añadir ruta, menú e i18n
    - Ruta `jmx-viewer` en `administration.routes.ts` con `actionGuard` y `JMX_VIEWER_READ`
    - Entrada `menu.administration.jmxViewer` y acción añadida a las listas de `layout.component.ts` y `app.routes.ts`
    - Claves `jmxViewer.*` en todos los ficheros de `assets/i18n`
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 8.2_
  - [x] 7.5 Escribir tests de componentes
    - Árbol (carga, expansión, búsqueda, sin resultados, teclado), detalle (tabla, operaciones sin controles, `null`, enmascarado, truncado), actualización, progreso, errores, menú y guard
    - Comprobar que todos los ficheros i18n tienen las mismas claves `jmxViewer.*`
    - _Requirements: 1.1, 1.3, 1.4, 3.5, 3.6, 4.4, 4.5, 4.8, 5.6, 8.2, 8.3, 8.4_

- [x] 8. Checkpoint del frontend
  - Ejecutar los tests del dashboard afectados en una sola pasada. Preguntar al usuario si surge alguna duda.

- [x] 9. Pruebas E2E y documentación
  - [x] 9.1 Escribir pruebas E2E con Playwright
    - Page Object `jmx-viewer.page.ts`: menú visible con la acción y oculto sin ella, acceso directo denegado, abrir `java.lang` y consultar `Memory`, vista móvil apilada y comprobación de accesibilidad
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 3.2, 4.2, 8.5, 8.6_
  - [x] 9.2 Documentar el visualizador JMX
    - Crear el documento funcional en `template-docs/02-functional/administration/jmx-viewer/` con las secciones `1. Requisitos`, `2. Parte funcional`, `3. Parte técnica` y `4. Pruebas`, con casos de prueba versionados
    - Actualizar los índices indicados en el checklist de documentación funcional y la especificación de pruebas
    - _Requirements: 9.1, 9.2, 9.3_

- [x] 10. Checkpoint final
  - Compilar y ejecutar los tests de `domain`, `core`, `webapp` y `dashboard` en una pasada agrupada. Preguntar al usuario si surge alguna duda.

- [x] 11. Ajustes de interfaz tras la primera revisión
  - [x] 11.1 Cursor de mano en el árbol
    - En `jmx-tree`, aplicar `cursor: pointer` a los elementos pulsables (dominios y MBeans), sin afectar a los nodos deshabilitados
    - _Requirements: 8.7_
  - [x] 11.2 Tabla de atributos con el estilo del datatable
    - Localizar el componente/estilos del datatable compartido del dashboard y aplicar en `jmx-mbean-detail` las mismas clases y estilos (cabecera, filas, bordes, rayado/hover, espaciado), manteniendo `<caption>`, `scope` y `table-responsive`
    - Actualizar los specs de `jmx-mbean-detail` si cambia el marcado
    - _Requirements: 8.1, 8.5, 8.8_
  - [x] 11.3 Verificar y documentar
    - Ejecutar los specs de `jmx-viewer` y `ng build --configuration local` en una pasada; actualizar `template-docs/02-functional/administration/jmx-viewer/jmx-viewer.md` (RF de interfaz) 
    - _Requirements: 8.7, 8.8, 9.1_

## Notes

- Las tareas marcadas con `*` son pruebas de propiedades y son opcionales para un MVP más rápido.
- La funcionalidad es de solo lectura: ninguna tarea debe invocar operaciones ni modificar atributos del `MBeanServer`.
- La verificación se agrupa en los checkpoints, siguiendo el flujo de trabajo del agente.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1", "1.2", "2.1", "2.2", "6.1"] },
    { "id": 1, "tasks": ["2.3", "2.9", "6.2", "7.1", "7.2"] },
    { "id": 2, "tasks": ["2.4", "2.5", "2.6", "2.7", "2.8", "3.1", "7.3"] },
    { "id": 3, "tasks": ["3.2", "3.3", "3.4", "3.5", "3.6", "3.7", "3.8", "5.1", "7.4"] },
    { "id": 4, "tasks": ["4", "5.2", "7.5"] },
    { "id": 5, "tasks": ["5.3", "8"] },
    { "id": 6, "tasks": ["9.1", "9.2"] },
    { "id": 7, "tasks": ["10"] },
    { "id": 8, "tasks": ["11.1", "11.2"] },
    { "id": 9, "tasks": ["11.3"] }
  ]
}
```
