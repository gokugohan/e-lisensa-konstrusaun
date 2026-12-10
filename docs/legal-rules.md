# Legal rules the system must implement

Source: DL 9/2022 (RJEU) unless noted; Law 1/2025 for enforcement. Research summary, not legal
advice: confirm with MOP.

## Who decides
- MOP licenses; the competent Director-General signs decisions (art. 20). Municipal
  administrations receive applications and pass them on; powers can be delegated (art. 52).
  RAEOA (Oe-Cusse) has its own powers.

## Eligibility (R1)
| Outcome | Rule | Article |
|---|---|---|
| Licence required | build, rebuild, extend, alter, demolish; urbanisation; subdivision; use / change of use | 4 |
| Exempt | maintenance; interior changes keeping use, structure, height, façade; traditional single-family home outside urban areas | 6 |
| Public work | State bodies: no licence, prior opinion required | 7 |
| Simplified regime | ALL of: cost < US$25,000, no outside infrastructure, 1 storey, no environmental impact/risk, ≤ 100 m² (detailed rules: regulation pending) | 11 |
| Not allowed | disaster-risk areas, public space; licence breaking a municipal plan is void | 4(3) |
No "prior notice" (comunicação prévia) route exists.

## Procedure and deadlines (working days unless stated, art. 54)
| Step | Deadline | Owner | Article |
|---|---|---|---|
| Prior information request (optional), binding 1 year | — | applicant | 8 |
| Application + preliminary design | — | applicant | 10, 52 |
| Completeness check | 30 | MOP | 13(2) |
| Applicant corrections (MOP clock paused) | up to 30 | applicant | 13(3) |
| External opinions (ANLA, fire, EDTL, BTL, Civil Protection) | 30 each | body | 15(3) |
| Preliminary design decision | 90 from receipt | MOP | 13(4) |
| Technical designs submitted | 6 months, extendable once | applicant | 16(1) |
| Licence decision; silence at 120 days = refusal (challengeable) | 120 | MOP | 20, 22(6–7) |
| Request licence document + pay fees; guarantee 5% if cost > US$100,000 | within 1 year | applicant | 21(3), 24 |
| Licence document issued | 20 after payment | MOP | 26 |
| Site notice posted | 10 after issue | applicant | 27 |
| Start works; no stop > 30 days; one extension ≤ half the period | 90 | applicant | 25, 30 |
| Final inspection (vistoria); committee notified 15 days ahead | 30 | MOP | 38–39 |
| Use licence issued | 30 after approval | MOP | 43 |
| Complaint / hierarchical appeal; court for fines | — | — | 44, 46(14); DL 32/2008 |
Lapse (art. 30): not collected in 1 year, no start in 90 days, stopped > 30 days. Reconsideration reuses valid documents (art. 31).

## Documents (art. 10, 12, 17)
- Stage 1: land-rights certificate (or cadastral survey declaration + proof of possession, Law 13/2017;
  RJEU art. 57 reads "land registry" as cadastral registration), official cadastral plan, ID,
  owner authorisation if applicant ≠ owner, preliminary drawings, design statement, cost estimate,
  designer's declaration of responsibility; ANLA licence if env. category A/B (DL 5/2011).
- Stage 2: architecture, structure, water, sewage, electrical, fire safety, site plan,
  technical director's declaration.
- Final inspection: as-built drawings, site logbook, declaration of responsibility.
- Designers: degree + MOP registration (DL 26/2010); companies certified (DL 27/2010). Technical
  director at least as qualified as the designer (art. 26(6)).

## Fines (art. 46, US$)
No licence 100–15,000 · false declarations 250–15,000 · not as approved / use without use licence
250–10,000 · no site notice or logbook 250–2,000 · companies 1,000–100,000.

## Enforcement (Law 1/2025) — read from the published text (Jornal da República I-11, 12 Mar 2025)
| Art. | Rule | In the system |
|---|---|---|
| 3 | Five measures: embargo, demolition, administrative eviction, cessation of use, legalisation | all five |
| 4 | Inspectors order works to stop at once; notice in person to the technical director, licence holder, foreman or workers | stop order + notice PDF |
| 5(1)-(2) | Auto de notícia: inspector, offender, witnesses, date/time/place, reasons, state of the works, sanctions; in duplicate, signed | witnesses, time and state of the works recorded (V21); no signature yet (paper copies signed) |
| 5(3)-(5) | The **dirigente máximo do serviço** confirms within **"sete dias"** (the law does not say working days) or the order ceases; or refuses with reasons | head-of-service role; days = legal setting 16 (working by default) |
| 5(6)-(7) | The property owner is also notified and presumed co-responsible | who was notified, how and when, owner included (V21), with a warning until the owner is notified |
| 6 | The embargo suspends the works and the licence's effect; sealing / seizure on disobedience | embargo marker; SITE_SEALING measure |
| 7 | Within 3 months of the embargo notice, the same official decides: deadline to legalise or correct; demolition if legalisation is impossible; hierarchical appeal | decision; legal setting 17 (head of service by default) |
| 8-10 | Demolition by the owner (or offender); else administrative possession and coercive demolition; costs charged, 20 days, then judicial collection | COERCIVE_DEMOLITION + costs |
| 11 | Eviction effective on notice, within 30 days (at once if imminent risk); housing support | EVICTION measure |
| 12 | Cessation of use effective 10 days after notice; cut utilities, seal; then eviction | CESSATION_OF_USE measure |
| 13 | Legalisation through licensing; deadline to the owner; transitional stay up to 5 years (own home or small business built before the law, four conditions) | LEGALISE + link; TRANSITIONAL_STAY measure |
| 15 | Complaint, hierarchical appeal; court within 90 days | licensing: challenge card; enforcement: complaints, appeals and court actions recorded with their outcome (V21) |
| 16 | Not obeying a measure is a crime of disobedience | disobedience recorded |
| 17-18 | Oe-Cusse exercises these powers; may be delegated to municipal authorities | not yet |
Stop order → head of service confirms within 7 days or it lapses (art. 5(3)) → decision within
3 months: legalise / correct / demolish (art. 7). Legalisation (art. 13); homes or small essential
businesses may stay in use up to 5 years. Cessation of use effective 10 days after notice.

## Open questions for MOP (the system does not assume an answer)
Sent as a Portuguese document with options and an answer column (19 Nov 2026). Record MOP's answers here and in an ADR.
Questions 1, 2, 3, 4, 5, 6, 7, 10, 11, 12, 13, 15 and 17 are legal settings (ADR 0016): MOP's answer is applied by the legal administrator on the Legal settings screen, citing the answer as the reason.
- Art. 15: what happens when a body is silent after 30 working days? Today it is only flagged overdue.
- Art. 13(4)/15: must all opinions be in before the preliminary decision, and does an unfavourable opinion bind MOP? Today neither blocks the decision; every opinion and its reasons are recorded.
- Art. 11: does the simplified regime skip the preliminary decision? Today both regimes follow the same path.
- Art. 15(3): final list of consulted bodies (today ANLA, fire, EDTL, BTL, Civil Protection).
- Art. 22(6): do the 120 working days count from the technical designs (what the system does, owner's choice 19 Nov 2026) or from the original application?
- Art. 16(1): who grants the one extension and for how long? Today an MOP technician grants up to 6 months (configuration `elisensa.rules.tech-designs-extension-max-months`).
- Art. 16(1): what happens if the technical designs are late? Today it is only flagged overdue.
- Arts. 24, 26: how are fees paid (bank, Treasury, which account; online later?) and who confirms? Today: pay at the bank or Treasury, upload the receipt, an MOP technician confirms.
- Art. 27: what must the site notice show? Today it shows the holder's initials only (privacy), licence number, works, plot and a QR check.
- Art. 26: who signs the licence document, and is an electronic signature accepted? Today the PDF is unsigned and marked SPECIMEN.
- Art. 25: who sets the works period, and is there a maximum? Today the applicant states it in months (1-120), the technician may change it in the proposal; older cases default to 12 months (configuration `elisensa.rules.default-works-months`).
- Art. 30: is the lapse automatic or declared? Today a late start (90 working days) or a stop over 30 working days is flagged and an MOP technician declares the lapse with reasons. The works-period extension (once, up to half the period) is not built yet.
- Arts. 38-39: who sits on the inspection committee and how are they notified? Today the technician names them in free text and must set the date at least 15 working days ahead; no notification is sent.
- Art. 30: who grants the one extension of the works period (up to half)? Today a technician (legal setting 15).
- Law 1/2025 art. 5(3): which post is the "dirigente máximo do serviço", and are its day counts (7, 10, 20, 30) working days? The law says only "dias". Today the head-of-service role, working days (legal setting 16).
- Law 1/2025 art. 7(1): the law gives the decision to the same dirigente máximo; MOP to confirm the post (legal setting 17, head of service by default since 19 Nov 2026).
- Art. 46: by when must a fine be paid, and to which account? Today the fine notice gives the payment reference only.
- Art. 28: is a digital site logbook acceptable? Today the paper logbook is scanned and uploaded for the inspection.

## Pending regulations (do NOT hard-code)
Fee schedule (art. 29) · simplified-regime rules (art. 11) · official forms/templates · older-buildings
regime (Law 1/2025 art. 14).
