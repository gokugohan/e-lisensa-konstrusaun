# e-Lisensa API

Spring Boot 4.1 · Java 21 · Flowable 8 (BPMN + DMN) · PostgreSQL 16 + PostGIS.

## Run
```bash
docker compose -f ../../infra/docker-compose.yml up -d db   # PostgreSQL on :5432
mvn spring-boot:run                                          # API on :8080
mvn test                                                     # unit tests (no Docker)
mvn verify                                                   # + integration tests (Docker for Testcontainers)
```
First time only, add the Maven wrapper so everyone builds with the same Maven: `mvn -N wrapper:wrapper`.

## What Sprint 0 contains
| Area | Files | Legal basis |
|---|---|---|
| Working-day calendar + holiday table | `calendar/`, `V2__holidays_2026_2027.sql` | DL 9/2022 art. 54 |
| Legal clocks (start, pause, resume, due, overdue) | `clock/` | arts. 13, 15, 16, 21, 22, 26, 30, 38, 43; Law 1/2025 art. 5 |
| Eligibility decision table | `resources/dmn/eligibility.dmn` | arts. 4, 6, 7, 11 |
| Licensing process: submit → completeness check ⇄ corrections → consultations | `resources/processes/licensing.bpmn20.xml` | arts. 10, 13 |
| Applications API + officer queue | `applications/` | — |
| Append-only audit trail | `audit/` | DL 32/2008 |

## API (Sprint 0, no authentication yet: Sprint 1 adds Keycloak)
| Method | Path | Purpose |
|---|---|---|
| POST | `/api/eligibility` | Do I need a licence? |
| POST | `/api/applications` | Create draft |
| POST | `/api/applications/{id}/submit` | Submit (runs eligibility, starts the process) |
| POST | `/api/applications/{id}/corrections` | Applicant sends corrections |
| GET | `/api/applications/{id}` | Application with clock and timeline |
| GET | `/api/officer/queue` | Work queue sorted by days left |
| POST | `/api/officer/applications/{id}/completeness` | `{ "outcome": "COMPLETE" \| "CORRECTIONS", "note": "…" }` |

## Rules for contributors
- Status changes only through the workflow → `ApplicationService` callbacks; every change writes an audit event.
- Rules that change by regulation go in DMN tables or configuration tables, not Java.
- Name tests after the article they prove, e.g. `art13_3_correctionRequestPausesClock`.
