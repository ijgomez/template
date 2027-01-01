---
inclusion: fileMatch
fileMatchPattern: "**/*.java"
---

# Reglas de Codificación — Java / Spring Boot

#[[file:template-docs/04-development/coding-guidelines/java-spring-boot.md]]
## Avisos del compilador e IDE
- **Prohibido `@SuppressWarnings` en código de producción (`src/main`)**: corregir la causa del aviso (tipado, genéricos, imports, API obsoleta).
- Permitido en tests (`src/test`), p. ej. `@SuppressWarnings("unchecked")` al usar `mock(Root.class)` o `ArgumentCaptor.forClass(Map.class)`. Ponerlo en el método o variable más pequeño posible y quitarlo si deja de ser necesario.
