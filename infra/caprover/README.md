# Demo deployment on CapRover

CapRover project **e-lisensa**. `<root>` is the root domain of the CapRover server.

| App | What | Reachable |
|---|---|---|
| `elisensa` | web app (nginx) + proxy of `/api`, `/oauth2`, `/login/oauth2` | `https://elisensa.<root>` |
| `elisensa-auth` | Keycloak 26, production mode, realm `elisensa` | `https://elisensa-auth.<root>` |
| `elisensa-api` | Spring Boot API | internal only |
| `elisensa-db` | PostgreSQL 16 + PostGIS (databases `elisensa`, `keycloak`) | internal only |
| `elisensa-files` | SeaweedFS S3 document store | internal only, never public |
| `elisensa-clamav` | ClamAV virus scanning | internal only |

## Deploy / redeploy

```powershell
cd services/api; mvn -DskipTests package; cd ../../apps/web; npm run build; cd ../..
$env:CAPROVER_URL='https://captain.<root>'; $env:CAPROVER_ROOT_DOMAIN='<root>'
$env:CAPROVER_URL='https://captain.<root>'; $env:CAPROVER_ROOT_DOMAIN='<root>'
$env:CAPROVER_PASSWORD='...'; python infra/caprover/deploy.py            # everything
python infra/caprover/deploy.py api web                                   # only the code
python infra/caprover/deploy.py project                                   # only project + descriptions
```

- Secrets are generated once into `infra/caprover/secrets.env` (git-ignored). Keep it: losing it means reading them back
  from the CapRover app env vars. `DEMO_PASSWORD` is the password of every demo user (ana.applicant, sam.admin, ...);
  `KEYCLOAK_BOOTSTRAP_ADMIN_PASSWORD` is the Keycloak console (`admin`).
- The realm is generated from `infra/keycloak/elisensa-realm.json` with production URLs and `${...}` placeholders that
  Keycloak fills from env. It is imported **only when the realm does not exist**: later realm changes go through the console.
- Postgres creates the `keycloak` database only on the first start (empty volume).

## Not production yet (docs/security.md)
Demo environment: demo users with a shared password,
no backups or monitoring, API built without running tests on deploy.
