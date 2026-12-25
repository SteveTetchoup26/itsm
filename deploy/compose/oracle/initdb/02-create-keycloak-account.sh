#!/usr/bin/env bash
# Creates the KEYCLOAK account in FREEPDB1 (ADR-011): Keycloak keeps its data in its own schema.
# Run once by the image entrypoint, as the oracle OS user, on the first database startup only.
# Optional: without KEYCLOAK_DB_PASSWORD (pipeline, end-to-end tests), nothing is created, since
# Keycloak runs there in development mode with its embedded database (ADR-007).
set -euo pipefail

if [[ -z "${KEYCLOAK_DB_PASSWORD:-}" ]]; then
  echo "KEYCLOAK_DB_PASSWORD is not set: KEYCLOAK account not created."
  exit 0
fi

# Password through stdin (heredoc), never on the command line: it does not appear in `ps`.
sqlplus -s / as sysdba <<SQL
WHENEVER SQLERROR EXIT SQL.SQLCODE
ALTER SESSION SET CONTAINER = FREEPDB1;

-- Owner of its own schema only: no privilege on the ITSM_* objects, and none of the ITSM accounts
-- has any on its objects. Least privilege, checked by starting Keycloak (ADR-011): Keycloak
-- creates and migrates its tables itself (Liquibase).
CREATE USER KEYCLOAK IDENTIFIED BY "${KEYCLOAK_DB_PASSWORD}"
  DEFAULT TABLESPACE USERS QUOTA UNLIMITED ON USERS;
GRANT CREATE SESSION, CREATE TABLE TO KEYCLOAK;

EXIT
SQL

echo "KEYCLOAK account created in FREEPDB1."
