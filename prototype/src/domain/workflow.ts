import { addMonths, addWorkingDays, fromISO, workingDaysBetween } from "./calendar";
import { estimateFees } from "./rules";
import type { Application, Clock, Consultation, Status } from "./types";

export type Tone = "neutral" | "info" | "warn" | "danger" | "ok";

export const STATUS_META: Record<Status, { tone: Tone; actor: "applicant" | "administration" | "none" }> = {
  DRAFT: { tone: "neutral", actor: "applicant" },
  SUBMITTED: { tone: "info", actor: "administration" },
  WAITING_APPLICANT: { tone: "warn", actor: "applicant" },
  CONSULTATIONS: { tone: "info", actor: "administration" },
  PRELIM_APPROVED: { tone: "warn", actor: "applicant" },
  TECH_REVIEW: { tone: "info", actor: "administration" },
  LICENCE_APPROVED: { tone: "warn", actor: "applicant" },
  LICENCE_ISSUED: { tone: "ok", actor: "applicant" },
  WORKS: { tone: "ok", actor: "applicant" },
  INSPECTION_REQUESTED: { tone: "info", actor: "administration" },
  COMPLETED: { tone: "ok", actor: "none" },
  REFUSED: { tone: "danger", actor: "none" },
  LAPSED: { tone: "danger", actor: "none" },
  EMBARGOED: { tone: "danger", actor: "applicant" },
};

/** Ordered stages shown in the progress tracker. */
export const STAGES = [
  { key: "stage.submit", statuses: ["DRAFT"] },
  { key: "stage.check", statuses: ["SUBMITTED", "WAITING_APPLICANT", "CONSULTATIONS"] },
  { key: "stage.tech", statuses: ["PRELIM_APPROVED", "TECH_REVIEW"] },
  { key: "stage.licence", statuses: ["LICENCE_APPROVED", "LICENCE_ISSUED"] },
  { key: "stage.works", statuses: ["WORKS", "INSPECTION_REQUESTED", "EMBARGOED"] },
  { key: "stage.use", statuses: ["COMPLETED"] },
] as const;

export function stageIndex(s: Status) {
  const i = STAGES.findIndex((st) => (st.statuses as readonly string[]).includes(s));
  return i < 0 ? 0 : i;
}

export interface ClockState {
  used: number;
  left: number;
  due: string;
  ratio: number;
  overdue: boolean;
  paused: boolean;
}

export function clockState(c: Clock, today: string): ClockState {
  if (c.unit === "months") {
    const due = addMonths(c.startedAt, c.limit);
    const total = workingDaysBetween(c.startedAt, due);
    const used = Math.max(0, workingDaysBetween(c.startedAt, today));
    const left = workingDaysBetween(today, due);
    return { used, left, due, ratio: Math.min(1, used / total), overdue: left < 0, paused: false };
  }
  const end = c.pausedAt ?? today;
  const used = Math.max(0, workingDaysBetween(c.startedAt, end) - c.pausedDays);
  const left = c.limit - used;
  const due = addWorkingDays(c.pausedAt ?? today, Math.max(0, left));
  return { used, left, due, ratio: Math.min(1, used / c.limit), overdue: left < 0, paused: !!c.pausedAt };
}

const clock = (label: string, article: string, startedAt: string, limit: number, owner: Clock["owner"], unit: Clock["unit"] = "working-days"): Clock => ({
  label, article, startedAt, limit, owner, unit, pausedDays: 0,
});

const log = (a: Application, at: string, actor: Application["timeline"][number]["actor"], key: string, note?: string): Application => ({
  ...a,
  timeline: [...a.timeline, { at, actor, key, note }],
});

// ---- Applicant actions -------------------------------------------------

export function submit(a: Application, today: string): Application {
  const next: Application = {
    ...a,
    status: "SUBMITTED",
    submittedAt: today,
    clock: clock("clock.completeness", "DL 9/2022, art. 13.º(2)", today, 30, "administration"),
  };
  return log(next, today, "applicant", "ev.submitted");
}

export function answerRequest(a: Application, today: string): Application {
  const c = a.clock;
  const paused = c?.pausedAt ? workingDaysBetween(c.pausedAt, today) : 0;
  const next: Application = {
    ...a,
    status: "SUBMITTED",
    pendingRequest: undefined,
    documents: a.documents.map((d) => (d.status === "rejected" ? { ...d, status: "uploaded" } : d)),
    clock: c ? { ...c, pausedAt: undefined, pausedDays: c.pausedDays + paused } : undefined,
  };
  return log(next, today, "applicant", "ev.answered");
}

export function submitTechnical(a: Application, today: string): Application {
  const next: Application = {
    ...a,
    status: "TECH_REVIEW",
    documents: a.documents.map((d) => (d.stage === 2 && d.status === "missing" ? { ...d, status: "uploaded", fileName: demoFile(d.key) } : d)),
    clock: clock("clock.licenceDecision", "DL 9/2022, art. 22.º(6)", today, 120, "administration"),
  };
  return log(next, today, "applicant", "ev.techSubmitted");
}

export function pay(a: Application, today: string, method: string): Application {
  if (!a.fees) return a;
  const number = `LC/${today.slice(0, 4)}/${a.id.split("-").pop()}`;
  const worksUntil = addMonths(today, a.work.worksMonths);
  const next: Application = {
    ...a,
    fees: { ...a.fees, paidAt: today, method },
    status: "LICENCE_ISSUED",
    licence: { number, issuedAt: today, worksUntil, conditions: a.licence?.conditions ?? [] },
    clock: clock("clock.startWorks", "DL 9/2022, art. 30.º", today, 90, "applicant"),
  };
  return log(log(next, today, "applicant", "ev.paid", method), today, "system", "ev.licenceIssued", number);
}

export function postSiteNotice(a: Application, today: string): Application {
  return log({ ...a, siteNoticeAt: today }, today, "applicant", "ev.siteNotice");
}

export function startWorks(a: Application, today: string): Application {
  return log({ ...a, status: "WORKS", worksStartedAt: today, clock: undefined }, today, "applicant", "ev.worksStarted");
}

export function requestInspection(a: Application, today: string): Application {
  const next: Application = {
    ...a,
    status: "INSPECTION_REQUESTED",
    inspection: { requestedAt: today },
    documents: a.documents.map((d) => (d.stage === 3 ? { ...d, status: "uploaded", fileName: demoFile(d.key) } : d)),
    clock: clock("clock.inspection", "DL 9/2022, art. 38.º(7)", today, 30, "administration"),
  };
  return log(next, today, "applicant", "ev.inspectionRequested");
}

// ---- Officer actions ---------------------------------------------------

export function requestItems(a: Application, today: string, items: string[], note: string): Application {
  const next: Application = {
    ...a,
    status: "WAITING_APPLICANT",
    pendingRequest: { at: today, items, note },
    documents: a.documents.map((d) => (items.includes(d.key) ? { ...d, status: "rejected", note } : d)),
    clock: a.clock ? { ...a.clock, pausedAt: today } : undefined,
  };
  return log(next, today, "officer", "ev.itemsRequested", note);
}

export function sendConsultations(a: Application, today: string, bodies: Consultation["body"][]): Application {
  const consultations = [...a.consultations, ...bodies.filter((b) => !a.consultations.some((c) => c.body === b)).map((body) => ({ body, sentAt: today }))];
  const next: Application = {
    ...a,
    status: "CONSULTATIONS",
    consultations,
    clock: a.regime === "full" || a.clock == null ? clock("clock.prelimDecision", "DL 9/2022, art. 13.º(4)", a.submittedAt ?? today, 90, "administration") : a.clock,
  };
  return log(next, today, "officer", "ev.consultationsSent", bodies.join(", "));
}

export function answerConsultation(a: Application, today: string, body: Consultation["body"], result: Consultation["result"], note: string): Application {
  const next = { ...a, consultations: a.consultations.map((c) => (c.body === body ? { ...c, answeredAt: today, result, note } : c)) };
  return log(next, today, "body", "ev.consultationAnswered", `${body}: ${note}`);
}

/** Preliminary decision for the full regime, or the licence decision for the simplified regime. */
export function approvePrelim(a: Application, today: string, note: string, conditions: string[]): Application {
  const docs = a.documents.map((d) => (d.stage === 1 && d.status === "uploaded" ? { ...d, status: "accepted" as const } : d));
  if (a.regime === "simplified") return approveLicence({ ...a, documents: docs }, today, note, conditions);
  const next: Application = {
    ...a,
    documents: docs,
    status: "PRELIM_APPROVED",
    decisionNote: note,
    licence: { number: "", issuedAt: "", worksUntil: "", conditions },
    clock: clock("clock.techDesigns", "DL 9/2022, art. 16.º(1)", today, 6, "applicant", "months"),
  };
  return log(next, today, "officer", "ev.prelimApproved", note);
}

export function approveLicence(a: Application, today: string, note: string, conditions: string[]): Application {
  const f = estimateFees(a.work.use, a.work.grossAreaM2, a.work.costUSD, a.regime);
  const next: Application = {
    ...a,
    documents: a.documents.map((d) => (d.status === "uploaded" ? { ...d, status: "accepted" } : d)),
    status: "LICENCE_APPROVED",
    decisionNote: note,
    licence: { number: "", issuedAt: "", worksUntil: "", conditions: [...(a.licence?.conditions ?? []), ...conditions] },
    fees: { ...f, reference: `RF${a.id.replace(/\D/g, "")}` },
    clock: clock("clock.collectLicence", "DL 9/2022, art. 21.º(3)", today, 12, "applicant", "months"),
  };
  return log(next, today, "officer", "ev.licenceApproved", note);
}

export function refuse(a: Application, today: string, note: string): Application {
  return log({ ...a, status: "REFUSED", decisionNote: note, clock: undefined }, today, "officer", "ev.refused", note);
}

export function scheduleInspection(a: Application, today: string, date: string): Application {
  return log({ ...a, inspection: { ...(a.inspection ?? { requestedAt: today }), scheduledFor: date } }, today, "officer", "ev.inspectionScheduled", date);
}

export function recordInspection(a: Application, today: string, favourable: boolean): Application {
  if (!favourable) {
    return log({ ...a, status: "WORKS", inspection: { ...a.inspection!, result: "unfavourable" }, clock: undefined }, today, "officer", "ev.inspectionUnfavourable");
  }
  const number = `LU/${today.slice(0, 4)}/${a.id.split("-").pop()}`;
  const next: Application = {
    ...a,
    status: "COMPLETED",
    inspection: { ...a.inspection!, result: "favourable" },
    useLicence: { number, issuedAt: today },
    clock: undefined,
  };
  return log(log(next, today, "officer", "ev.inspectionFavourable"), today, "system", "ev.useLicenceIssued", number);
}

export function demoFile(key: string) {
  return key.replace("doc.", "").replace(/([A-Z])/g, "-$1").toLowerCase() + ".pdf";
}

export function daysSince(iso: string, today: string) {
  return Math.round((fromISO(today).getTime() - fromISO(iso).getTime()) / 86400000);
}
