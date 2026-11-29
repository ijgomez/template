-- Inicialización del PostgreSQL de Testcontainers para las pruebas de migración Liquibase:
-- replica lo que hace template-docker/postgres/init.sql (esquema 'template' y tablespaces).
-- Los tablespaces 'in-place' (LOCATION '') evitan tener que crear directorios en el contenedor.
SET allow_in_place_tablespaces = on;
CREATE TABLESPACE template_data_tbs LOCATION '';
CREATE TABLESPACE template_index_tbs LOCATION '';
CREATE SCHEMA IF NOT EXISTS template;
