#!/bin/sh
# First start only (empty data volume): Keycloak's own role and database. Password from the app's env (never in the image).
set -eu
psql -v ON_ERROR_STOP=1 -v kcpw="$KEYCLOAK_DB_PASSWORD" --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'EOSQL'
create role keycloak login password :'kcpw';
create database keycloak owner keycloak;
EOSQL
