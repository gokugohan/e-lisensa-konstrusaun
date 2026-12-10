export type Lang = "tet" | "pt" | "en";
export type Role = "citizen" | "officer";

export type WorkType = "new" | "extension" | "alteration" | "demolition" | "change-use";
export type BuildingUse = "residential" | "commercial" | "mixed" | "industrial" | "public";
export type Regime = "simplified" | "full";

/** Statuses follow the stages of DL 9/2022 (arts. 10–43). */
export type Status =
  | "DRAFT"
  | "SUBMITTED" // completeness check, art. 13(2)
  | "WAITING_APPLICANT" // missing items requested, clock paused, art. 13(3)
  | "CONSULTATIONS" // external opinions, art. 15
  | "PRELIM_APPROVED" // preliminary design approved, technical designs due, art. 16
  | "TECH_REVIEW" // technical designs under review, licence decision, arts. 20–22
  | "LICENCE_APPROVED" // pay fees and collect licence, arts. 21(3), 24, 26
  | "LICENCE_ISSUED" // works may start, arts. 27, 30
  | "WORKS" // works in progress, art. 28
  | "INSPECTION_REQUESTED" // final inspection, arts. 38–39
  | "COMPLETED" // use licence issued, art. 43
  | "REFUSED"
  | "LAPSED"
  | "EMBARGOED"; // Law 1/2025, art. 4

export interface Parcel {
  cadastralId: string;
  municipality: string;
  postoAdministrativo: string;
  suco: string;
  areaM2: number;
  zoning: "residential" | "mixed" | "commercial" | "green" | "public-space";
  urban: boolean;
  risk: "none" | "flood" | "landslide" | "coastal";
  titleStatus: "titled" | "in-survey" | "disputed";
  /** Position on the demo map grid. */
  x: number;
  y: number;
  w: number;
  h: number;
}

export interface Party {
  role: "owner" | "applicant" | "designer" | "technical-director" | "contractor";
  name: string;
  idNumber: string;
  phone?: string;
  registrationNo?: string;
  registrationValid?: boolean;
}

export interface Doc {
  key: string;
  stage: 1 | 2 | 3;
  required: boolean;
  status: "missing" | "uploaded" | "accepted" | "rejected";
  fileName?: string;
  note?: string;
}

export interface Consultation {
  body: "ANLA" | "BOMBEIROS" | "EDTL" | "BTL" | "PROTECAO_CIVIL";
  sentAt: string;
  answeredAt?: string;
  result?: "favourable" | "conditions" | "unfavourable";
  note?: string;
}

export interface Clock {
  /** Translation key naming what the clock measures. */
  label: string;
  /** Legal basis shown next to the clock. */
  article: string;
  startedAt: string;
  limit: number;
  unit: "working-days" | "months";
  /** Who must act before the deadline. */
  owner: "administration" | "applicant";
  pausedAt?: string;
  pausedDays: number;
}

export interface TimelineEvent {
  at: string;
  actor: "applicant" | "officer" | "system" | "body";
  key: string;
  note?: string;
}

export interface Fees {
  items: { key: string; amount: number }[];
  guarantee: number;
  paidAt?: string;
  method?: string;
  reference: string;
}

export interface Application {
  id: string;
  applicantName: string;
  applicantId: string;
  createdAt: string;
  submittedAt?: string;
  parcel: Parcel;
  work: {
    type: WorkType;
    use: BuildingUse;
    floors: number;
    grossAreaM2: number;
    costUSD: number;
    description: string;
    worksMonths: number;
  };
  regime: Regime;
  envCategory: "A" | "B" | "C";
  parties: Party[];
  documents: Doc[];
  declarationsSigned: boolean;
  status: Status;
  clock?: Clock;
  consultations: Consultation[];
  pendingRequest?: { at: string; items: string[]; note: string };
  fees?: Fees;
  licence?: { number: string; issuedAt: string; worksUntil: string; conditions: string[] };
  siteNoticeAt?: string;
  worksStartedAt?: string;
  inspection?: { requestedAt: string; scheduledFor?: string; result?: "favourable" | "unfavourable" };
  useLicence?: { number: string; issuedAt: string };
  decisionNote?: string;
  timeline: TimelineEvent[];
}

export interface EnforcementCase {
  id: string;
  parcelId: string;
  location: string;
  finding: "no-licence" | "not-as-approved" | "breach-rules";
  stopOrderAt: string;
  inspector: string;
  confirmedAt?: string;
  decision?: "legalise" | "correct" | "demolish";
  decidedAt?: string;
  note: string;
}
