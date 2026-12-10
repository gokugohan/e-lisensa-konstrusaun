# e-Lisensa Konstrusaun

Online construction licensing for Timor-Leste (DL 9/2022, Law 1/2025). Prepared for the Ministry of
Public Works (MOP).

**Demo:** https://elisensa.apps.g-kakaroto.com (test environment, demonstration data, documents marked SPECIMEN).

![e-Lisensa public landing page](docs/images/landing.png)

| MOP technician: overview | Applicant: start page |
|---|---|
| ![Technician overview](docs/images/technician-overview.png) | ![Applicant start page](docs/images/applicant-start.png) |

## Repository
- `apps/web` — web app (React + TypeScript + Vite, shadcn/ui), also the inspectors' offline app
- `services/api` — API (Java 21, Spring Boot, Flowable BPMN/CMMN/DMN, PostgreSQL)
- `infra/` — local services (docker compose) and the CapRover demo deployment (`infra/caprover/README.md`)
- `prototype/` — the first clickable demo (browser storage only)
- `docs/` — legal rules, architecture, decisions, glossary, security, status

