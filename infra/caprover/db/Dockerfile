# e-Lisensa database on CapRover: PostgreSQL 16 + PostGIS (same image as infra/docker-compose.yml).
# Holds two databases: "elisensa" (the API, Flyway) and "keycloak" (identity), created on first start only.
FROM postgis/postgis:16-3.4-alpine@sha256:681931a625df344215e9b8998bf34daf146b6a395ceacee4439eb9c85869239f
COPY 10-keycloak.sh /docker-entrypoint-initdb.d/10-keycloak.sh
RUN sed -i 's/\r$//' /docker-entrypoint-initdb.d/10-keycloak.sh
