-- Creates the KEYCLOAK account in the Autonomous Database (production, ADR-011), same model as
-- deploy/compose/oracle/initdb/02-create-keycloak-account.sh.
-- Run once, connected as ADMIN with SQLcl, after create-itsm-accounts.sql (it uses its profile):
--   sql ADMIN@"$ITSM_ADB_TP" @deploy/adb/create-keycloak-account.sql
-- The password is typed when prompted (hidden): never stored in a file or in the history.

SET VERIFY OFF
SET FEEDBACK ON
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK

ACCEPT keycloak_password CHAR PROMPT 'KEYCLOAK password: ' HIDE

-- Owner of its own schema only; same profile as the ITSM service accounts (no password expiry,
-- 5 minutes lock after 10 failed logins). No USERS tablespace in Autonomous Database: DATA.
CREATE USER KEYCLOAK IDENTIFIED BY "&keycloak_password"
  DEFAULT TABLESPACE DATA QUOTA UNLIMITED ON DATA
  PROFILE ITSM_SERVICE_PROFILE;
GRANT CREATE SESSION, CREATE TABLE TO KEYCLOAK;

UNDEFINE keycloak_password
