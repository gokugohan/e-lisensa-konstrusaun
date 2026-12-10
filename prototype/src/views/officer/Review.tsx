import { useState } from "react";
import { addWorkingDays } from "../../domain/calendar";
import { PARCELS } from "../../domain/seed";
import { useStore } from "../../domain/store";
import type { Application, Consultation } from "../../domain/types";
import { answerConsultation, approveLicence, approvePrelim, recordInspection, refuse, requestItems, scheduleInspection, sendConsultations } from "../../domain/workflow";
import { useT } from "../../i18n";
import { DocList, LegalClock, ParcelInfo, ParcelMap, ParcelWarnings, Progress, StatusPill, Timeline } from "../../ui/components";
import { Consultations, FeesCard } from "../CaseView";

const BODIES: Consultation["body"][] = ["ANLA", "BOMBEIROS", "EDTL", "BTL", "PROTECAO_CIVIL"];
const CONDITIONS = ["cond.drainage", "cond.flood", "cond.geotech"];

function suggested(a: Application): Consultation["body"][] {
  const out: Consultation["body"][] = [];
  if (a.envCategory !== "C") out.push("ANLA");
  if (a.work.floors >= 2 || a.work.use !== "residential") out.push("BOMBEIROS");
  if (a.work.type === "new") out.push("EDTL", "BTL");
  if (a.parcel.risk !== "none") out.push("PROTECAO_CIVIL");
  return out;
}

function Checklist({ a }: { a: Application }) {
  const t = useT();
  const items = [
    { k: "chkl.legitimacy", ok: a.parties.some((p) => p.role === "owner") },
    { k: "chkl.land", ok: a.documents.some((d) => (d.key === "doc.landCert" || d.key === "doc.landSurvey") && d.status !== "missing" && d.status !== "rejected") },
    { k: "chkl.plan", ok: a.parcel.zoning !== "public-space" && a.parcel.zoning !== "green" },
    { k: "chkl.risk", ok: a.parcel.risk === "none" },
    { k: "chkl.professionals", ok: a.parties.filter((p) => p.registrationNo?.startsWith("MOP")).every((p) => p.registrationValid) },
    { k: "chkl.docs", ok: a.documents.filter((d) => d.stage === 1).every((d) => d.status === "uploaded" || d.status === "accepted") },
  ];
  return (
    <ul className="stack small" style={{ listStyle: "none", margin: 0, padding: 0 }}>
      {items.map((i) => (
        <li key={i.k} className="row">
          <span aria-hidden="true" style={{ color: i.ok ? "var(--ok)" : "var(--warn)", fontWeight: 700, width: 16 }}>{i.ok ? "✓" : "!"}</span>
          <span>{t(i.k)}</span>
        </li>
      ))}
    </ul>
  );
}

export default function Review({ id }: { id: string }) {
  const t = useT();
  const s = useStore();
  const a = s.apps.find((x) => x.id === id);
  const [reqDocs, setReqDocs] = useState<string[]>([]);
  const [note, setNote] = useState("");
  const [bodies, setBodies] = useState<Consultation["body"][]>(() => (a ? suggested(a) : []));
  const [reason, setReason] = useState("");
  const [conds, setConds] = useState<string[]>([]);
  const [warn, setWarn] = useState(false);
  const [date, setDate] = useState(() => addWorkingDays(s.today, 15));
  if (!a) return <p>—</p>;

  const upd = (fn: (x: Application) => Application) => s.update(a.id, fn);
  const canReview = ["SUBMITTED", "CONSULTATIONS", "TECH_REVIEW"].includes(a.status);
  const stage = a.status === "TECH_REVIEW" ? 2 : 1;
  const decide = (kind: "approve" | "refuse") => {
    if (!reason.trim()) { setWarn(true); return; }
    setWarn(false);
    if (kind === "refuse") upd((x) => refuse(x, s.today, reason));
    else if (a.status === "TECH_REVIEW") upd((x) => approveLicence(x, s.today, reason, conds));
    else upd((x) => approvePrelim(x, s.today, reason, conds));
    setReason("");
    s.notify(t("rev.done"));
  };

  return (
    <>
      <div className="stack">
        <div className="row"><button className="btn sm ghost" onClick={() => s.go({ name: "queue" })}>← {t("nav.queue")}</button></div>
        <div className="card-h">
          <div className="stack" style={{ gap: 4 }}>
            <span className="eyebrow num">{a.id} · {a.applicantName}</span>
            <h1>{t(`work.${a.work.type}`)} · {t(`use.${a.work.use}`)} · {a.parcel.suco}</h1>
            <p className="muted">{a.work.description} · {a.work.floors}× · {a.work.grossAreaM2} m² · {t(`regime.${a.regime}`)}</p>
          </div>
          <StatusPill status={a.status} />
        </div>
        <Progress status={a.status} />
      </div>

      <div className="split">
        <div className="stack" style={{ gap: 20 }}>
          <div className="grid2">
            <div className="card">
              <h2>{t("rev.checklist")}</h2>
              <Checklist a={a} />
              <div className="card-h small"><span className="muted">{t("rev.envCat")}</span><b>{a.envCategory}</b></div>
            </div>
            <div className="card">
              <h2>{t("s.parcel")}</h2>
              <ParcelInfo p={a.parcel} />
            </div>
          </div>
          <div className="card">
            <ParcelMap parcels={PARCELS} selected={a.parcel.cadastralId} />
            <ParcelWarnings p={a.parcel} />
          </div>
          <div className="card">
            <h2>{t("s.parties")}</h2>
            <table className="t">
              <tbody>
                {a.parties.map((p) => (
                  <tr key={p.role + p.name}>
                    <td className="muted small">{t(`role.${p.role}`)}</td>
                    <td>{p.name}<div className="tiny muted num">{p.idNumber}</div></td>
                    <td className="num small">{p.registrationNo ?? ""}</td>
                    <td>{p.registrationNo && <span className={`pill ${p.registrationValid ? "ok" : "danger"}`}>{p.registrationValid ? t("parties.valid") : t("parties.invalid").split("—")[0]}</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="card">
            <h2>{t("case.docs")}</h2>
            <h3>{t("docs.stage1")}</h3>
            <DocList docs={a.documents} stage={1} />
            {a.regime === "full" && <><h3>{t("docs.stage2")}</h3><DocList docs={a.documents} stage={2} /></>}
            {a.documents.some((d) => d.stage === 3) && <><h3>{t("docs.stage3")}</h3><DocList docs={a.documents} stage={3} /></>}
          </div>
          <Consultations app={a} />
          <div className="card"><h2>{t("case.timeline")}</h2><Timeline app={a} /></div>
        </div>

        <aside className="stack">
          {a.clock && <LegalClock clock={a.clock} />}

          {canReview && (
            <>
              <div className="card tight">
                <h3>{t("rev.request")}</h3>
                <p className="tiny muted">{t("rev.request.help")}</p>
                <div className="stack" style={{ gap: 6, maxHeight: 220, overflow: "auto" }}>
                  {a.documents.filter((d) => d.stage === stage && d.status !== "missing").map((d) => (
                    <label key={d.key} className="check small" htmlFor={`rq-${d.key}`}>
                      <input id={`rq-${d.key}`} type="checkbox" checked={reqDocs.includes(d.key)} onChange={(e) => setReqDocs(e.target.checked ? [...reqDocs, d.key] : reqDocs.filter((k) => k !== d.key))} />
                      <span>{t(d.key)}</span>
                    </label>
                  ))}
                </div>
                <div className="field"><label htmlFor="rq-note">{t("rev.note")}</label><textarea id="rq-note" value={note} onChange={(e) => setNote(e.target.value)} /></div>
                <button className="btn" disabled={!reqDocs.length || !note.trim()} onClick={() => { upd((x) => requestItems(x, s.today, reqDocs, note)); setReqDocs([]); setNote(""); s.notify(t("ev.itemsRequested")); }}>{t("rev.request.btn")}</button>
              </div>

              {a.status !== "TECH_REVIEW" && (
                <div className="card tight">
                  <h3>{t("rev.consult")}</h3>
                  {BODIES.map((b) => {
                    const sent = a.consultations.find((c) => c.body === b);
                    return (
                      <div key={b} className="row small">
                        <label className="check" htmlFor={`cb-${b}`} style={{ flex: 1 }}>
                          <input id={`cb-${b}`} type="checkbox" disabled={!!sent} checked={!!sent || bodies.includes(b)} onChange={(e) => setBodies(e.target.checked ? [...bodies, b] : bodies.filter((x) => x !== b))} />
                          <span>{t(`body.${b}`)}</span>
                        </label>
                        {sent && !sent.result && (
                          <button className="btn sm" onClick={() => upd((x) => answerConsultation(x, s.today, b, b === "PROTECAO_CIVIL" ? "conditions" : "favourable", b === "PROTECAO_CIVIL" ? t("cond.geotech") : "OK"))}>{t("rev.simulate")}</button>
                        )}
                      </div>
                    );
                  })}
                  <button className="btn" disabled={!bodies.some((b) => !a.consultations.find((c) => c.body === b))} onClick={() => { upd((x) => sendConsultations(x, s.today, bodies)); s.notify(t("ev.consultationsSent")); }}>{t("rev.consult.btn")}</button>
                </div>
              )}

              <div className="card tight">
                <h3>{t("rev.decide")}</h3>
                <div className="field"><label htmlFor="dec-r">{t("rev.reason")}</label><textarea id="dec-r" value={reason} onChange={(e) => setReason(e.target.value)} /></div>
                {warn && <span className="small" style={{ color: "var(--danger)" }}>{t("rev.reason.need")}</span>}
                <span className="label">{t("rev.conditions")}</span>
                {CONDITIONS.map((c) => (
                  <label key={c} className="check small" htmlFor={`cd-${c}`}>
                    <input id={`cd-${c}`} type="checkbox" checked={conds.includes(c)} onChange={(e) => setConds(e.target.checked ? [...conds, c] : conds.filter((x) => x !== c))} />
                    <span>{t(c)}</span>
                  </label>
                ))}
                <div className="row">
                  <button className="btn primary" onClick={() => decide("approve")}>{a.status === "TECH_REVIEW" || a.regime === "simplified" ? t("rev.approveLicence") : t("rev.approvePrelim")}</button>
                  <button className="btn danger" onClick={() => decide("refuse")}>{t("rev.refuse")}</button>
                </div>
                <p className="tiny muted">{t("rev.signedBy")}</p>
              </div>
            </>
          )}

          {a.status === "INSPECTION_REQUESTED" && (
            <div className="card tight">
              <h3>{t("rev.schedule")}</h3>
              <p className="tiny muted">{t("rev.schedule.help")}</p>
              <div className="row">
                <input type="date" aria-label={t("rev.schedule")} value={date} onChange={(e) => setDate(e.target.value)} style={{ flex: 1 }} />
                <button className="btn" onClick={() => { upd((x) => scheduleInspection(x, s.today, date)); s.notify(t("ev.inspectionScheduled")); }}>{t("btn.confirm")}</button>
              </div>
              <h3>{t("ev.inspectionRequested")}</h3>
              <div className="row">
                <button className="btn primary" onClick={() => { upd((x) => recordInspection(x, s.today, true)); s.notify(t("ev.useLicenceIssued")); }}>{t("rev.pass")}</button>
                <button className="btn danger" onClick={() => upd((x) => recordInspection(x, s.today, false))}>{t("rev.fail")}</button>
              </div>
            </div>
          )}

          {!canReview && a.status !== "INSPECTION_REQUESTED" && (
            <div className="notice info"><p>{["WAITING_APPLICANT", "PRELIM_APPROVED", "LICENCE_APPROVED"].includes(a.status) ? t("rev.waiting") : t("rev.noAction")}</p></div>
          )}

          {a.licence?.number && (
            <div className="row">
              <button className="btn sm" onClick={() => s.go({ name: "licence", id: a.id, doc: "licence" })}>{t("act.viewLicence")}</button>
              {a.useLicence && <button className="btn sm" onClick={() => s.go({ name: "licence", id: a.id, doc: "use" })}>{t("act.viewUse")}</button>}
            </div>
          )}
          <FeesCard app={a} />
        </aside>
      </div>
    </>
  );
}
