# e-Lisensa Konstrusaun — clickable prototype

A clickable prototype of an online construction licensing service for Timor-Leste. A personal project; the Ministry of Public Works (MOP) did not ask for it. It follows the procedure in **Decree-Law 9/2022** (Regime Jurídico da Edificação e Urbanização) and **Law 1/2025** (Medidas de Tutela da Legalidade Urbanística).

> Prototype only. All people, plots, companies and licence numbers are fictional. Fees are illustrative, because the official fee schedule (DL 9/2022, art. 29) was not available. Tetum strings are a first draft and need review by a native speaker.

## Run it

```bash
npm install
npm run dev      # http://localhost:5173
npm run build    # writes dist/index.html, one self-contained file
```

`dist/index.html` runs on its own: open it in a browser, copy it to a USB stick for an offline demo, or put it on any static host. Data is kept in the browser's localStorage. Use **Demo controls → Reset data** to start over.

## What the demo shows

**Citizen**
- Eligibility check: exempt, simplified regime, full licence, public work, or not allowed (DL 9/2022 arts. 4, 6, 7, 11)
- Application wizard: plot by SNC cadastral number or on the map (zoning and risk layers), project details, registered professionals (DL 26/2010, 27/2010), document checklist generated per case (arts. 10, 17), e-signed declarations (DL 12/2024)
- My applications, with the current legal deadline for each
- Corrections requested by MOP (the administration's clock pauses, art. 13(3)); technical designs for stage 2 (art. 16)
- Payment by P24, T-Pay, Mosan, TUQR or bank reference (simulated); 5% guarantee for works over US$100,000 (art. 24)
- Bilingual Tetum/Portuguese licence and site notice with a QR code (arts. 26, 27); final inspection request and use licence (arts. 38–43)
- Public licence verification, which shows only the holder's initials

**MOP officer**
- Work queue sorted by legal deadline, counted in working days with Timor-Leste holidays (art. 54)
- Case review: automatic checklist, map, professionals' registration status, correction requests, consultations with ANLA, the fire service, EDTL, BTL and Civil Protection (art. 15), decisions with required reasons and licence conditions, booking the final inspection
- Enforcement: stop order, confirmation within 7 days, then a decision to legalise, correct or demolish (Law 1/2025, arts. 4–7)

**Demo controls** (bottom bar): switch between citizen and officer, move the simulated date forward by working days to show deadlines running out, and reset the data.

## Code map

```
src/
  domain/
    calendar.ts   working-day arithmetic + Timor-Leste holidays (illustrative list)
    rules.ts      eligibility (arts. 4, 6, 7, 11), environmental screening, document checklist, fees
    workflow.ts   statuses, legal clocks and every state change (submit, request items, approve, pay, ...)
    seed.ts       fictional plots, professionals and applications
    store.tsx     React state + localStorage; replace with API calls in the MVP
    types.ts
  views/          citizen screens; officer/ for the MOP back office
  ui/components   status pill, legal clock, progress, timeline, document list, map
  i18n.ts         Tetum / Portuguese / English strings
```

The legal rules sit in `domain/` as plain functions, separate from the screens. The same logic can move to the Spring Boot backend unchanged in substance, so the server, not the browser, enforces it.

## From prototype to MVP

1. Confirm with MOP: the fee schedule, the simplified-regime regulation, official forms and templates, delegated municipalities, and the list of bodies to consult.
2. Backend: Spring Boot 3 + PostgreSQL, a domain model mirroring `types.ts`, a workflow engine (Flowable or Camunda) for the stages and clocks, an audit trail.
3. Identity: OIDC (Keycloak) now; connect the national Unique ID when it is available.
4. Documents: object storage, virus scanning, PDF/A, e-signature validation under DL 12/2024.
5. Integrations: SNC cadastre, the municipal plans' GIS layers (GeoServer), P24/TUQR payments, SMS.
6. Hosting with TIC Timor; privacy by design while the data protection law is pending.

Legal research: see the "Timor-Leste Construction Permit — Legal Framework & Service Requirements" document.
