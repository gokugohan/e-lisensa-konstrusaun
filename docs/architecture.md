# Architecture (target)

## Containers
- `apps/web` — React + TS + Vite SPA (citizen, officer, clerk, external-body portals by role) and
  the inspector PWA. Public pages pre-rendered for 3G and search.
- `services/api` — Spring Boot 4.1 modular monolith (Flowable 8 needs Boot 4; Boot 3.5 OSS support ended June 2026), Java 21. Backend-for-frontend login:
  Spring Security handles Keycloak OIDC and gives the browser a secure session cookie.
- Flowable embedded in the API: BPMN `licensing.bpmn` (DL 9/2022), CMMN `enforcement.cmmn`
  (Law 1/2025), DMN tables `eligibility.dmn`, `checklist.dmn`, `fees.dmn`.
- PostgreSQL 16 + PostGIS · SeaweedFS (S3) + ClamAV · Keycloak · GeoServer · SMS gateway.
- Hosting: TIC Timor, Docker; Kubernetes or Compose for the pilot.

## Backend modules (each owns its schema; Spring Modulith tests guard boundaries)
identity · parcels · applications · documents · workflow (BPMN, calendar, clocks) · consultations ·
decisions · payments · licences (issue, register, verify) · inspections · enforcement ·
notifications · reporting · configuration · audit

## Key flows
- Status changes happen only through workflow commands; each writes an AuditEvent.
- Legal clocks: stored as data (`legal_clock` table) and evaluated with a working-day calendar (holiday table); one Flowable boundary timer per active task, set to the clock due date;
  a LegalClock record stores start, limit and paused days for exact pauses and display.
- A morning `@Scheduled` sweep sends 75% / 90% / overdue alerts.
- Documents immutable after submission; corrections create new versions; PDF/A + SHA-256.

## Mapping from the prototype
`prototype/src/domain/types.ts` → JPA entities · `rules.ts` → DMN tables + tests ·
`workflow.ts` → BPMN + command handlers · `calendar.ts` → BusinessCalendar implementation.
