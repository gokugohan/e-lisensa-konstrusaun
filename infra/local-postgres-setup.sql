-- One-time setup for using a Postgres you already have installed (instead of the Docker "db" service).
-- Run as the Postgres superuser, e.g.:
--   psql -h localhost -U postgres -f infra/local-postgres-setup.sql
-- Dev-only password, same as the Docker setup. Never reuse it in a shared environment.
-- PostGIS is not needed yet (no migration uses it). It will be from the cadastre/GIS sprint on.
create role elisensa login password 'elisensa-dev-only';
create database elisensa owner elisensa;
