// Demo data. All people, companies, parcel numbers and licence numbers are fictional.
import { addMonths, subWorkingDays } from "./calendar";
import { documentChecklist, envCategory, estimateFees } from "./rules";
import { demoFile } from "./workflow";
import type { Application, Doc, EnforcementCase, Parcel, Party } from "./types";

export const PARCELS: Parcel[] = [
  { cadastralId: "DIL-CRR-04117", municipality: "Díli", postoAdministrativo: "Cristo Rei", suco: "Becora", areaM2: 420, zoning: "residential", urban: true, risk: "none", titleStatus: "titled", x: 470, y: 120, w: 70, h: 52 },
  { cadastralId: "DIL-DAL-02291", municipality: "Díli", postoAdministrativo: "Dom Aleixo", suco: "Comoro", areaM2: 1250, zoning: "commercial", urban: true, risk: "none", titleStatus: "titled", x: 60, y: 150, w: 96, h: 70 },
  { cadastralId: "DIL-DAL-02305", municipality: "Díli", postoAdministrativo: "Dom Aleixo", suco: "Comoro", areaM2: 380, zoning: "residential", urban: true, risk: "flood", titleStatus: "in-survey", x: 20, y: 240, w: 64, h: 50 },
  { cadastralId: "DIL-VCR-00876", municipality: "Díli", postoAdministrativo: "Vera Cruz", suco: "Lahane Ocidental", areaM2: 510, zoning: "residential", urban: true, risk: "landslide", titleStatus: "titled", x: 300, y: 250, w: 70, h: 56 },
  { cadastralId: "DIL-NFT-01560", municipality: "Díli", postoAdministrativo: "Nain Feto", suco: "Bidau Lecidere", areaM2: 600, zoning: "mixed", urban: true, risk: "none", titleStatus: "titled", x: 390, y: 70, w: 64, h: 54 },
  { cadastralId: "DIL-CRR-00312", municipality: "Díli", postoAdministrativo: "Cristo Rei", suco: "Hera", areaM2: 900, zoning: "residential", urban: false, risk: "none", titleStatus: "in-survey", x: 560, y: 40, w: 80, h: 60 },
  { cadastralId: "DIL-DAL-03044", municipality: "Díli", postoAdministrativo: "Dom Aleixo", suco: "Bairro Pite", areaM2: 300, zoning: "public-space", urban: true, risk: "none", titleStatus: "titled", x: 180, y: 250, w: 60, h: 48 },
  { cadastralId: "DIL-DAL-03120", municipality: "Díli", postoAdministrativo: "Dom Aleixo", suco: "Fatuhada", areaM2: 180, zoning: "residential", urban: true, risk: "none", titleStatus: "titled", x: 190, y: 140, w: 58, h: 44 },
];

/** Register of professionals and companies (DL 26/2010, DL 27/2010). */
export const PROFESSIONALS: Party[] = [
  { role: "designer", name: "Arq. Mariana Soares da Silva", idNumber: "BI-0045 8812", registrationNo: "MOP-ARQ-0142", registrationValid: true },
  { role: "designer", name: "Eng. Domingos Pereira Guterres", idNumber: "BI-0031 2207", registrationNo: "MOP-ENG-0388", registrationValid: true },
  { role: "technical-director", name: "Eng. Rosa de Jesus Belo", idNumber: "BI-0052 1190", registrationNo: "MOP-ENG-0451", registrationValid: true },
  { role: "technical-director", name: "Eng. Celestino Amaral", idNumber: "BI-0028 7731", registrationNo: "MOP-ENG-0215", registrationValid: false },
  { role: "contractor", name: "Lafaek Konstrusaun, Lda.", idNumber: "NIF 5001 2234", registrationNo: "CERT-C2-0117", registrationValid: true },
  { role: "contractor", name: "Kaibauk Construction, Lda.", idNumber: "NIF 5003 7781", registrationNo: "CERT-C3-0093", registrationValid: true },
];

export const DEMO_CITIZEN = { name: "Ana Maria Ximenes", idNumber: "BI-0061 4420", phone: "+670 7723 4410" };
export const DEMO_OFFICER = { name: "Jorge Mendonça", unit: "Técnico de licenciamento — Díli" };

const parcel = (id: string) => PARCELS.find((p) => p.cadastralId === id)!;
const pro = (reg: string) => PROFESSIONALS.find((p) => p.registrationNo === reg)!;

function docs(list: Doc[], upTo: 1 | 2 | 3, state: Doc["status"] = "accepted"): Doc[] {
  return list.map((d) => (d.stage <= upTo ? { ...d, status: state, fileName: demoFile(d.key) } : d));
}

export function seedApplications(today: string): Application[] {
  const w = (n: number) => subWorkingDays(today, n);

  const base = (o: Partial<Application> & Pick<Application, "id" | "applicantName" | "applicantId" | "parcel" | "work" | "regime" | "status">): Application => {
    const env = envCategory(o.work.use, o.work.grossAreaM2, o.work.floors, o.parcel);
    return {
      createdAt: w(60),
      envCategory: env,
      parties: [],
      documents: documentChecklist(o.regime, o.work.type, env, true, o.parcel.titleStatus),
      declarationsSigned: true,
      consultations: [],
      timeline: [],
      ...o,
    } as Application;
  };

  // 1. Ana: house extension, waiting for her to fix the cadastral plan (clock paused).
  const a1 = base({
    id: "LC-2026-0141", applicantName: DEMO_CITIZEN.name, applicantId: DEMO_CITIZEN.idNumber, parcel: parcel("DIL-CRR-04117"),
    work: { type: "extension", use: "residential", floors: 2, grossAreaM2: 165, costUSD: 42000, description: "Ampliasaun uma: andar daruak ho kuartu rua no varanda", worksMonths: 10 },
    regime: "full", status: "WAITING_APPLICANT", submittedAt: w(18), createdAt: w(21),
    parties: [
      { role: "owner", name: DEMO_CITIZEN.name, idNumber: DEMO_CITIZEN.idNumber, phone: DEMO_CITIZEN.phone },
      pro("MOP-ARQ-0142"), pro("MOP-ENG-0451"),
    ],
  });
  a1.documents = docs(a1.documents, 1, "uploaded").map((d) => (d.key === "doc.cadastralPlan" ? { ...d, status: "rejected", note: "Planta kadastrál la le'e: eskala la kompletu. Favor haruka kópia ofisiál husi SNC." } : d));
  a1.pendingRequest = { at: w(4), items: ["doc.cadastralPlan"], note: "Planta kadastrál la le'e: eskala la kompletu. Favor haruka kópia ofisiál husi SNC." };
  a1.clock = { label: "clock.completeness", article: "DL 9/2022, art. 13.º(2)", startedAt: w(18), limit: 30, unit: "working-days", owner: "administration", pausedAt: w(4), pausedDays: 0 };
  a1.timeline = [
    { at: w(21), actor: "applicant", key: "ev.created" },
    { at: w(18), actor: "applicant", key: "ev.submitted" },
    { at: w(4), actor: "officer", key: "ev.itemsRequested", note: a1.pendingRequest.note },
  ];

  // 2. Ana: small shop under the simplified regime, approved, waiting for payment.
  const a2 = base({
    id: "LC-2026-0128", applicantName: DEMO_CITIZEN.name, applicantId: DEMO_CITIZEN.idNumber, parcel: parcel("DIL-DAL-03120"),
    work: { type: "new", use: "commercial", floors: 1, grossAreaM2: 64, costUSD: 18500, description: "Loja ki'ik (kiosk) ho armazén", worksMonths: 4 },
    regime: "simplified", status: "LICENCE_APPROVED", submittedAt: w(41), createdAt: w(44),
    parties: [{ role: "owner", name: DEMO_CITIZEN.name, idNumber: DEMO_CITIZEN.idNumber }, pro("MOP-ENG-0388"), pro("MOP-ENG-0451"), pro("CERT-C3-0093")],
  });
  a2.documents = docs(a2.documents, 1);
  a2.fees = { ...estimateFees("commercial", 64, 18500, "simplified"), reference: "RF20260128" };
  a2.licence = { number: "", issuedAt: "", worksUntil: "", conditions: ["cond.drainage"] };
  a2.clock = { label: "clock.collectLicence", article: "DL 9/2022, art. 21.º(3)", startedAt: w(6), limit: 12, unit: "months", owner: "applicant", pausedDays: 0 };
  a2.timeline = [
    { at: w(44), actor: "applicant", key: "ev.created" },
    { at: w(41), actor: "applicant", key: "ev.submitted" },
    { at: w(30), actor: "officer", key: "ev.siteVisit" },
    { at: w(6), actor: "officer", key: "ev.licenceApproved", note: "Kumpre rejime simplifikadu (art. 11.º)." },
  ];

  // 3. Commercial building in Comoro, consultations running, fire service still pending.
  const a3 = base({
    id: "LC-2026-0133", applicantName: "Abílio Fernandes", applicantId: "BI-0019 3345", parcel: parcel("DIL-DAL-02291"),
    work: { type: "new", use: "commercial", floors: 3, grossAreaM2: 1120, costUSD: 240000, description: "Edifísiu komérsiu 3 andar ho estasionamentu", worksMonths: 18 },
    regime: "full", status: "CONSULTATIONS", submittedAt: w(29), createdAt: w(32),
    parties: [{ role: "owner", name: "Abílio Fernandes", idNumber: "BI-0019 3345" }, pro("MOP-ENG-0388"), pro("MOP-ENG-0451"), pro("CERT-C2-0117")],
  });
  a3.documents = docs(a3.documents, 1, "uploaded");
  a3.consultations = [
    { body: "ANLA", sentAt: w(24), answeredAt: w(9), result: "conditions", note: "Kategoria B: plano jestaun ambientál obrigatóriu." },
    { body: "EDTL", sentAt: w(24), answeredAt: w(15), result: "favourable", note: "Ligasaun 3-fase disponível." },
    { body: "BOMBEIROS", sentAt: w(26), note: "" },
  ];
  a3.clock = { label: "clock.prelimDecision", article: "DL 9/2022, art. 13.º(4)", startedAt: w(29), limit: 90, unit: "working-days", owner: "administration", pausedDays: 0 };
  a3.timeline = [
    { at: w(29), actor: "applicant", key: "ev.submitted" },
    { at: w(26), actor: "officer", key: "ev.consultationsSent", note: "ANLA, EDTL, BOMBEIROS" },
    { at: w(15), actor: "body", key: "ev.consultationAnswered", note: "EDTL" },
    { at: w(9), actor: "body", key: "ev.consultationAnswered", note: "ANLA" },
  ];

  // 4. New house in Bidau: completeness check due in 3 working days.
  const a4 = base({
    id: "LC-2026-0137", applicantName: "Ermelinda Sarmento", applicantId: "BI-0047 6610", parcel: parcel("DIL-NFT-01560"),
    work: { type: "new", use: "residential", floors: 2, grossAreaM2: 210, costUSD: 68000, description: "Uma foun andar rua", worksMonths: 12 },
    regime: "full", status: "SUBMITTED", submittedAt: w(27), createdAt: w(28),
    parties: [{ role: "owner", name: "Ermelinda Sarmento", idNumber: "BI-0047 6610" }, pro("MOP-ARQ-0142"), pro("MOP-ENG-0215")],
  });
  a4.documents = docs(a4.documents, 1, "uploaded");
  a4.clock = { label: "clock.completeness", article: "DL 9/2022, art. 13.º(2)", startedAt: w(27), limit: 30, unit: "working-days", owner: "administration", pausedDays: 0 };
  a4.timeline = [{ at: w(27), actor: "applicant", key: "ev.submitted" }];

  // 5. Technical designs under review.
  const a5 = base({
    id: "LC-2026-0119", applicantName: "Paulo Belo", applicantId: "BI-0036 0098", parcel: parcel("DIL-VCR-00876"),
    work: { type: "alteration", use: "residential", floors: 2, grossAreaM2: 240, costUSD: 55000, description: "Alterasaun estrutura no telhadu", worksMonths: 8 },
    regime: "full", status: "TECH_REVIEW", submittedAt: w(110), createdAt: w(112),
    parties: [{ role: "owner", name: "Paulo Belo", idNumber: "BI-0036 0098" }, pro("MOP-ENG-0388"), pro("MOP-ENG-0451")],
  });
  a5.documents = docs(docs(a5.documents, 1), 2, "uploaded");
  a5.consultations = [{ body: "PROTECAO_CIVIL", sentAt: w(100), answeredAt: w(80), result: "conditions", note: "Área risku deslizamentu: estudu jeotékniku obrigatóriu." }];
  a5.clock = { label: "clock.licenceDecision", article: "DL 9/2022, art. 22.º(6)", startedAt: w(40), limit: 120, unit: "working-days", owner: "administration", pausedDays: 0 };
  a5.timeline = [
    { at: w(110), actor: "applicant", key: "ev.submitted" },
    { at: w(70), actor: "officer", key: "ev.prelimApproved" },
    { at: w(40), actor: "applicant", key: "ev.techSubmitted" },
  ];

  // 6. Final inspection requested.
  const a6 = base({
    id: "LC-2026-0091", applicantName: "Mário Pinto", applicantId: "BI-0029 5521", parcel: parcel("DIL-DAL-02305"),
    work: { type: "new", use: "residential", floors: 1, grossAreaM2: 120, costUSD: 30000, description: "Uma andar ida ho fundasaun elevada (risku inundasaun)", worksMonths: 6 },
    regime: "full", status: "INSPECTION_REQUESTED", submittedAt: w(220), createdAt: w(222),
    parties: [{ role: "owner", name: "Mário Pinto", idNumber: "BI-0029 5521" }, pro("MOP-ARQ-0142"), pro("MOP-ENG-0451"), pro("CERT-C3-0093")],
  });
  a6.documents = [...docs(a6.documents, 2), { key: "doc.asBuilt", stage: 3, required: true, status: "uploaded", fileName: "as-built.pdf" }, { key: "doc.siteLog", stage: 3, required: true, status: "uploaded", fileName: "site-log.pdf" }];
  a6.licence = { number: "LC/2026/0091", issuedAt: w(160), worksUntil: addMonths(w(160), 6), conditions: ["cond.flood"] };
  a6.siteNoticeAt = w(156);
  a6.worksStartedAt = w(150);
  a6.inspection = { requestedAt: w(12) };
  a6.clock = { label: "clock.inspection", article: "DL 9/2022, art. 38.º(7)", startedAt: w(12), limit: 30, unit: "working-days", owner: "administration", pausedDays: 0 };
  a6.timeline = [
    { at: w(220), actor: "applicant", key: "ev.submitted" },
    { at: w(160), actor: "system", key: "ev.licenceIssued", note: "LC/2026/0091" },
    { at: w(150), actor: "applicant", key: "ev.worksStarted" },
    { at: w(12), actor: "applicant", key: "ev.inspectionRequested" },
  ];

  // 7. Completed with use licence: used on the public verification page.
  const a7 = base({
    id: "LC-2026-0042", applicantName: "Teresa Guterres", applicantId: "BI-0050 1176", parcel: parcel("DIL-DAL-03120"),
    work: { type: "extension", use: "residential", floors: 1, grossAreaM2: 48, costUSD: 9500, description: "Ampliasaun kozinha no hariis-fatin", worksMonths: 3 },
    regime: "simplified", status: "COMPLETED", submittedAt: w(200), createdAt: w(201),
    parties: [{ role: "owner", name: "Teresa Guterres", idNumber: "BI-0050 1176" }, pro("MOP-ENG-0388"), pro("MOP-ENG-0451")],
  });
  a7.documents = docs(a7.documents, 3);
  a7.licence = { number: "LC/2026/0042", issuedAt: w(170), worksUntil: addMonths(w(170), 3), conditions: [] };
  a7.useLicence = { number: "LU/2026/0042", issuedAt: w(40) };
  a7.timeline = [
    { at: w(200), actor: "applicant", key: "ev.submitted" },
    { at: w(170), actor: "system", key: "ev.licenceIssued", note: "LC/2026/0042" },
    { at: w(40), actor: "system", key: "ev.useLicenceIssued", note: "LU/2026/0042" },
  ];

  return [a1, a2, a3, a4, a5, a6, a7];
}

export function seedEnforcement(today: string): EnforcementCase[] {
  const w = (n: number) => subWorkingDays(today, n);
  return [
    { id: "EMB-2026-0019", parcelId: "DIL-DAL-03044", location: "Bairro Pite, Díli", finding: "no-licence", stopOrderAt: w(3), inspector: "Insp. Lourenço Soares", note: "Konstrusaun loja iha espasu públiku (área verde). Laiha lisensa." },
    { id: "EMB-2026-0014", parcelId: "DIL-DAL-02305", location: "Comoro, Díli", finding: "not-as-approved", stopOrderAt: w(25), inspector: "Insp. Lourenço Soares", confirmedAt: w(22), note: "Andar daruak la iha projetu aprovadu." },
  ];
}
