# e-Lisensa Konstrusaun

Online construction licensing for Timor-Leste. A citizen or company applies for a construction licence on the
web, uploads the documents, follows every legal deadline, pays, and receives the licence with a QR code that
anyone can check. Ministry of Public Works (MOP) staff examine the case, ask external bodies for their
opinions, decide, inspect the works and, when needed, stop them.

The system follows **Decree-Law 9/2022** (*Regime Jurídico da Edificação e Urbanização*, RJEU) for licensing and
**Law 1/2025** for enforcement and legalisation. It works in Tetum, Portuguese and English.

**Demo:** https://elisensa.apps.g-kakaroto.com

> **This is a personal project, not an official service.** It has no agreement with MOP or any other part of the
> government, and none of them asked for it or approved it. "MOP" in this document means the role the law gives the
> ministry. The data is made up, every official document is marked SPECIMEN and carries no coat of arms or ministry
> logo, and the fees are examples. Several legal questions are open (see [Status](#status)).

![e-Lisensa public landing page](docs/images/landing.png)

| MOP technician: overview | Applicant: start page |
|---|---|
| ![Technician overview](docs/images/technician-overview.png) | ![Applicant start page](docs/images/applicant-start.png) |

## Contents

- [Who uses it](#who-uses-it)
- [The licensing procedure](#the-licensing-procedure)
- [Enforcement](#enforcement)
- [What MOP can change without a release](#what-mop-can-change-without-a-release)
- [Languages, privacy and security](#languages-privacy-and-security)
- [How it is built](#how-it-is-built)
- [Repository](#repository)
- [Running it locally](#running-it-locally)
- [Tests](#tests)
- [Deployment](#deployment)
- [Documentation](#documentation)
- [Status](#status)
- [License](#license)

## Who uses it

One web app and one login for everybody. After signing in, each person lands on the first page of their own work,
and the server checks every action against their role.

| Who | What they do |
|---|---|
| **Anyone** (no login) | Check whether works need a licence, verify a licence by its number or QR code, follow a stop order by its reference, read the help |
| **Applicant / licence holder** | Create an application, upload documents, answer correction requests, pay, download the licence and site notice, report works started / stopped / resumed, ask for the final inspection and the use licence |
| **MOP technician** | Work queue, completeness check, correction requests, technical review, decision proposal, payment confirmation, site visits (also offline on a phone), stop orders |
| **Director-General** | Sign or refuse proposed decisions (art. 20); decide enforcement measures |
| **External bodies** (ANLA, fire service, EDTL, BTL, Civil Protection) | Give their opinion within their own 30-working-day clock. A body sees the works, never the applicant |
| **Head of service** | Confirm stop orders within 7 working days, decide complaints and appeals |
| **Legal administrator** | Change the legal settings below. Has no access to cases |
| **System administrator** | Users and roles, holiday calendar, audit log, system status, app name and logo |

Each role has its own manual, in the app under **Help** and in
[`services/api/src/main/resources/help/en/`](services/api/src/main/resources/help/en/).

## The licensing procedure

Deadlines count **working days** (art. 54) on Timor-Leste's holiday calendar, unless the law gives months. The
server keeps every running clock, pauses it exactly when the law says, and sends alerts at 75%, 90% and when
overdue to whoever has to act.

| Stage | What happens | Deadline | DL 9/2022 |
|---|---|---|---|
| 0. Eligibility | Public self-check: licence needed, simplified regime, exempt, public work or not allowed | — | arts. 4, 6, 7, 11 |
| 1. Application | Application and preliminary design; the required documents come from the type of works and plot | — | arts. 10, 52 |
| | Completeness check; a correction request pauses MOP's clock | 30 (applicant: up to 30) | art. 13(2)-(3) |
| 2. Opinions and preliminary decision | External bodies, each on its own clock; decision on the preliminary design | 30 per body; 90 from receipt | arts. 13(4), 15(3) |
| 3. Technical designs and licence decision | Architecture, structure, networks, fire safety. Technician proposes, Director-General decides. **No decision after 120 days counts as refusal** | 6 months; 120 | arts. 16, 20, 22 |
| 4. Fees and licence | Fee notice frozen at approval, 5% guarantee above US$100,000, payment at the bank, receipt confirmed by MOP; licence and site notice issued as PDFs with a QR code | 1 year to collect; 20 to issue | arts. 21, 24, 26, 27 |
| 5. Works | Works period on the licence; start, stop and resume recorded; one extension of up to half the period | start within 90; no stop over 30 | arts. 25, 30 |
| 6. Final inspection and use licence | Inspection with the committee told 15 days ahead; corrections loop back to the works | 30; use licence 30 after approval | arts. 38-43 |

A licence lapses if it is not collected within a year, the works do not start within 90 working days, or they
stop for more than 30. The system **flags** these and an MOP technician declares the lapse with reasons; nothing
lapses automatically (art. 30).

Issued documents are built once, stored with their SHA-256, and served byte for byte afterwards. The public check
shows the licence's status and hash with the holder's **initials only**.

The legal rules, with article numbers, are summarised in [`docs/legal-rules.md`](docs/legal-rules.md).

## Enforcement

Works without a licence, or not as licensed, are handled as a case under Law 1/2025:

1. An inspector orders the works to stop on site (art. 4), on the phone if needed, and records the *auto de
   notícia*: time, witnesses, state of the works, who was notified and how (art. 5).
2. The head of service confirms the order within 7 working days, or it lapses (art. 5(3)).
3. A measure is decided within 3 months: legalise, correct or demolish, with reasons and a deadline for the
   offender (art. 7). Legalisation opens a linked licence application (art. 13).
4. Fines (DL 9/2022 art. 46) are set within the range the law gives for the offence, paid at the bank, or marked
   as contested in court.
5. Complaints, hierarchical appeals and court actions are recorded with their outcome (art. 15).

The offender gets a bilingual notice with a QR code to a public status page that shows no names. A stop order on
licensed works marks the licence: the public check then says **EMBARGOED** and works actions are refused until the
order lapses or the case closes.

## What MOP can change without a release

Regulations are still pending, so anything that may change is configuration, not code:

- **Legal settings.** Open legal questions with known alternatives (for example what silence from an external
  body means, or who grants an extension) are settings changed by the legal administrator. Every change makes a
  numbered version with its reason, author and date. **A case keeps the version in force when it was submitted**,
  so rules never change halfway through a case.
- **Rule tables (DMN).** Eligibility, required documents and fees are decision tables in
  [`services/api/src/main/resources/dmn/`](services/api/src/main/resources/dmn/) that lawyers can read.
- **Holidays.** The system administrator adds and confirms holidays. Past dates are locked, because changing them
  would rewrite deadlines that already expired.
- **Name, organisation line, support contacts and logo.** Changed from the administration area.

## Languages, privacy and security

- **Three languages.** Every text exists in Tetum, Portuguese and English, with Tetum first. Official documents are
  bilingual Tetum / Portuguese. Translations live in [`apps/web/src/locales/`](apps/web/src/locales/), and a test
  fails if a key the server uses is missing in any language. The terms are in [`docs/glossary.md`](docs/glossary.md).
- **Privacy by design.** Timor-Leste has no data protection law yet, so the system holds itself to one: as little
  personal data as possible, no names in URLs, logs or notifications, initials only in public, site-visit photos
  with their metadata removed, and location taken only when the inspector presses the button.
- **Cookies.** Only essential ones, so the site shows a notice, not a consent request. `/privacy` lists each cookie.
- **Documents** are never public. They are virus-scanned before anything else, typed from their bytes, stored under
  opaque keys and served only through the API after an access check.
- **Login** goes through Keycloak (OpenID Connect) with a backend-for-frontend: the browser gets a secure session
  cookie and never sees a token. Logout also ends the Keycloak session.
- **Security baseline:** OWASP Top 10, API Top 10 and ASVS level 2, mapped control by control in
  [`docs/security.md`](docs/security.md) together with the risks that are still open. A test fails the build if any
  SQL is built by string concatenation.
- **Inspectors offline.** The web app installs on a phone. A site visit saved without signal waits on the phone and
  is sent by itself when the network returns, stored only once. Only the app files are cached, never answers from
  the API.

## How it is built

```
Browser / phone (React SPA, installable for inspectors)
        │  session cookie
        ▼
Spring Boot API (modular monolith)
  ├─ Flowable: licensing.bpmn (procedure) · enforcement.cmmn (Law 1/2025) · *.dmn (rules)
  ├─ legal clocks on a working-day calendar, daily deadline sweep
  └─ PDFs (PDFBox) with QR codes (ZXing)
        │
        ├─ PostgreSQL 16 + PostGIS      cases, clocks, audit trail
        ├─ SeaweedFS (S3)              documents, never public
        ├─ ClamAV                      virus scanning of every upload
        └─ Keycloak                    login and roles
```

| Part | Technology |
|---|---|
| Web | React 19, TypeScript, Vite, shadcn/ui + Tailwind, TanStack Query, react-hook-form + zod, i18next |
| API | Java 21, Spring Boot 4.1, Spring Modulith, Flowable 8 (BPMN, CMMN, DMN), Flyway |
| Data | PostgreSQL 16 + PostGIS, SeaweedFS (S3), ClamAV |
| Identity | Keycloak 26 (realm `elisensa`) |

Every status change goes through a workflow command on the server and writes an audit event; the browser only
displays what the server allows. The reasons behind these choices are in the decision log
([`docs/decisions/`](docs/decisions/README.md), 36 decisions so far), and the target architecture is in
[`docs/architecture.md`](docs/architecture.md).

## Repository

| Path | What |
|---|---|
| `apps/web` | Web app for every role, also the inspectors' offline app |
| `services/api` | API; process, case and rule models under `src/main/resources` (`processes/`, `cases/`, `dmn/`), database migrations under `db/migration`, role manuals under `help/` |
| `infra/` | Local services (`docker-compose.yml`), Keycloak realm, SeaweedFS config, CapRover deployment |
| `prototype/` | The first clickable demo (browser storage only), kept for reference |
| `docs/` | Legal rules, architecture, decisions, glossary, security, status, screenshots |

## Running it locally

You need Java 21, Maven, Node.js, Docker and PostgreSQL 16 with PostGIS installed on the machine.

1. **Database** (once): `psql -U postgres -f infra/local-postgres-setup.sql`.
   To use Postgres in Docker instead: `docker compose -f infra/docker-compose.yml --profile docker-db up -d`
   (port 5433) and set `DB_URL=jdbc:postgresql://localhost:5433/elisensa`.
2. **Login and document services:**
   ```powershell
   docker compose -f infra/docker-compose.yml --profile auth up -d    # Keycloak on :8180
   docker compose -f infra/docker-compose.yml --profile files up -d   # SeaweedFS :9000, ClamAV :3310
   ```
   All of them listen on 127.0.0.1 only. The realm is imported only when it does not exist yet.
3. **API:** `cd services/api` and start it with `mvn spring-boot:run`.
4. **Web:** `cd apps/web`, `npm install`, then `npx vite`.

Demo users (local stack only, password `dev-only`): `ana.applicant`, `bruno.applicant`, `tina.technician`,
`dina.director`, `hana.head`, `anla.officer`, `fire.officer`, `lena.legal`, `sam.admin`.

## Tests

```powershell
cd services/api; mvn verify                                 # unit + integration tests (needs Docker)
cd apps/web; npm run typecheck; npm test -- --run           # web unit tests
cd apps/web; npm run e2e                                    # end to end, with the API and web app running
```

Integration tests run against a real database and document store. Besides the features, they check the security
controls (injection payloads, access rules, safe error messages) and that every message key exists in all three
languages.

## Deployment

The demo runs on CapRover as six apps: web, API, Keycloak, database, document store and virus scanner. Only the
web app and Keycloak are reachable from outside. Deployment steps, secrets handling and what is still missing for
production are in [`infra/caprover/README.md`](infra/caprover/README.md).

## Documentation

| Document | Contents |
|---|---|
| [`docs/legal-rules.md`](docs/legal-rules.md) | Eligibility, procedure, deadlines, documents, fines and enforcement, with article numbers |
| [`docs/decisions/`](docs/decisions/README.md) | Architecture decision records: what was decided and why |
| [`docs/architecture.md`](docs/architecture.md) | Containers, backend modules, key flows |
| [`docs/security.md`](docs/security.md) | Security controls, the tests that prove them, open risks |
| [`docs/glossary.md`](docs/glossary.md) | Tetum / Portuguese / English terms |
| `services/api/src/main/resources/help/en/` | User manuals, one per role |

## Status

Working end to end on the demo server: licensing from eligibility to use licence, enforcement, external bodies,
offline site visits, administration and the public pages.

Still open before anyone could use it as a real service:

- **An agreement with MOP**, and its answers to the legal questions (17 points), the approved fees and simplified-regime rules, and the
  authorised templates and signature for official documents.
- **Production hosting:** backups, monitoring, secrets, tests on every deploy.
- **Security:** dependency scanning for Java, an independent penetration test, and two-factor login for
  privileged roles if MOP agrees.
- **Language:** native review of the newest Tetum texts.

## License

Copyright © 2026 Helder Chebre

The code of e-Lisensa is free software under the [GNU Affero General Public License, version 3](LICENSE) (AGPL-3.0-only). You may use, study, change and share it. If you share a changed version, or let others use one over a network, you must give them its source code under the same license. There is no warranty.

Not covered by this license:

- the G-KAKAROTO logo and the icons made from it (`logo.png`, `favicon.png`, `icon-192.png` and `icon-512.png` in `apps/web/public`): all rights reserved
- the photo of Dili (`hero-dili.webp`, `hero-dili-960.webp`, and where it appears in screenshots and preview images): by Diamantino Soares, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), see [CREDITS.txt](apps/web/public/CREDITS.txt)
