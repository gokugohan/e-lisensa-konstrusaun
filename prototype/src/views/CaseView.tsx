import { Fragment, useState } from "react";
import { formatDate } from "../domain/calendar";
import { money } from "../domain/rules";
import { useStore } from "../domain/store";
import type { Application } from "../domain/types";
import { answerRequest, pay, postSiteNotice, requestInspection, startWorks, submitTechnical } from "../domain/workflow";
import { useT } from "../i18n";
import { DocList, LegalClock, Modal, ParcelInfo, Progress, StatusPill, Timeline } from "../ui/components";

const METHODS = ["pay.p24", "pay.tpay", "pay.mosan", "pay.tuqr", "pay.bank"];

export function Consultations({ app }: { app: Application }) {
  const t = useT();
  const { lang } = useStore();
  if (!app.consultations.length) return null;
  return (
    <div className="card">
      <h2>{t("case.consultations")}</h2>
      <ul className="docs">
        {app.consultations.map((c) => (
          <li key={c.body}>
            <div className="name">
              <div>{t(`body.${c.body}`)}</div>
              <div className="file">{formatDate(c.sentAt, lang)}{c.answeredAt ? ` → ${formatDate(c.answeredAt, lang)}` : ""}</div>
              {c.note && <div className="small">{c.note}</div>}
            </div>
            <span className={`pill ${c.result === "favourable" ? "ok" : c.result === "conditions" ? "warn" : c.result === "unfavourable" ? "danger" : ""}`}>{t(`res.${c.result ?? "pending"}`)}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

export function FeesCard({ app }: { app: Application }) {
  const t = useT();
  const { lang } = useStore();
  if (!app.fees) return null;
  const total = app.fees.items.reduce((s, f) => s + f.amount, 0) + app.fees.guarantee;
  return (
    <div className="card tight">
      <div className="card-h"><h3>{t("case.fees")}</h3><span className="tag">{t("common.illustrative")}</span></div>
      <dl className="kv small">
        {app.fees.items.map((f) => <Fragment key={f.key}><dt>{t(f.key)}</dt><dd className="num">{money(f.amount)}</dd></Fragment>)}
        {app.fees.guarantee > 0 && <><dt>{t("pay.guarantee")}</dt><dd className="num">{money(app.fees.guarantee)}</dd></>}
        <dt><b>{t("pay.total")}</b></dt><dd className="num"><b>{money(total)}</b></dd>
        <dt>{t("pay.reference")}</dt><dd className="num">{app.fees.reference}</dd>
        {app.fees.paidAt && <><dt>{t("ev.paid")}</dt><dd>{formatDate(app.fees.paidAt, lang)} · {app.fees.method}</dd></>}
      </dl>
    </div>
  );
}

function NextStep({ app, onPay }: { app: Application; onPay: () => void }) {
  const t = useT();
  const s = useStore();
  const act = (fn: (a: Application, today: string) => Application) => s.update(app.id, (a) => fn(a, s.today));

  switch (app.status) {
    case "DRAFT":
      return (
        <div className="notice info"><b>{t("act.draft")}</b><div><button className="btn primary" onClick={() => s.go({ name: "apply", id: app.id })}>{t("act.continue")}</button></div></div>
      );
    case "WAITING_APPLICANT":
      return (
        <div className="notice warn">
          <b>{t("act.answer.title")}</b>
          {app.pendingRequest && <p>“{app.pendingRequest.note}”</p>}
          <p className="small">{t("act.answer.body")}</p>
          <DocList docs={app.documents.filter((d) => d.status === "rejected")} onUpload={(key, file) => s.update(app.id, (a) => ({ ...a, documents: a.documents.map((d) => (d.key === key ? { ...d, status: "uploaded", fileName: file, note: undefined } : d)) }))} />
          <div><button className="btn primary" disabled={app.documents.some((d) => d.status === "rejected")} onClick={() => act(answerRequest)}>{t("act.answer.btn")}</button></div>
        </div>
      );
    case "PRELIM_APPROVED":
      return (
        <div className="notice warn">
          <b>{t("act.tech.title")}</b>
          <p className="small">{t("act.tech.body")}</p>
          <DocList docs={app.documents} stage={2} />
          <div><button className="btn primary" onClick={() => act(submitTechnical)}>{t("act.tech.btn")}</button></div>
        </div>
      );
    case "LICENCE_APPROVED":
      return (
        <div className="notice warn">
          <b>{t("act.pay.title")}</b>
          <p className="small">{t("act.pay.body")}</p>
          <div><button className="btn primary" onClick={onPay}>{t("act.pay.btn")}</button></div>
        </div>
      );
    case "LICENCE_ISSUED":
      return (
        <div className="notice ok">
          <b>{t("act.issued.title")} · <span className="num">{app.licence?.number}</span></b>
          <p className="small">{t("act.issued.body")}</p>
          <div className="row">
            <button className="btn" onClick={() => s.go({ name: "licence", id: app.id, doc: "licence" })}>{t("act.viewLicence")}</button>
            <button className="btn" onClick={() => s.go({ name: "licence", id: app.id, doc: "notice" })}>{t("act.viewNotice")}</button>
            {!app.siteNoticeAt ? (
              <button className="btn" onClick={() => act(postSiteNotice)}>{t("act.markNotice")}</button>
            ) : (
              <button className="btn primary" onClick={() => act(startWorks)}>{t("act.startWorks")}</button>
            )}
          </div>
        </div>
      );
    case "WORKS":
      return (
        <div className="notice ok">
          <b>{t("act.works.title")}</b>
          <p className="small">{t("act.works.body", { date: formatDate(app.licence?.worksUntil, s.lang) })}</p>
          <div className="row">
            <button className="btn" onClick={() => s.go({ name: "licence", id: app.id, doc: "licence" })}>{t("act.viewLicence")}</button>
            <button className="btn primary" onClick={() => act(requestInspection)}>{t("act.inspect.btn")}</button>
          </div>
        </div>
      );
    case "INSPECTION_REQUESTED":
      return (
        <div className="notice info">
          <b>{t("act.inspreq.title")}</b>
          <p className="small">{app.inspection?.scheduledFor ? t("act.inspreq.when", { date: formatDate(app.inspection.scheduledFor, s.lang) }) : t("act.inspreq.body")}</p>
        </div>
      );
    case "COMPLETED":
      return (
        <div className="notice ok">
          <b>{t("act.done.title")} · <span className="num">{app.useLicence?.number}</span></b>
          <p className="small">{t("act.done.body")}</p>
          <div className="row">
            <button className="btn" onClick={() => s.go({ name: "licence", id: app.id, doc: "use" })}>{t("act.viewUse")}</button>
            <button className="btn" onClick={() => s.go({ name: "licence", id: app.id, doc: "licence" })}>{t("act.viewLicence")}</button>
          </div>
        </div>
      );
    case "REFUSED":
      return (
        <div className="notice danger"><b>{t("act.refused.title")}</b>{app.decisionNote && <p>“{app.decisionNote}”</p>}<p className="small">{t("act.refused.body")}</p></div>
      );
    default:
      return <div className="notice info"><p>{t("act.waitMop")}</p></div>;
  }
}

export default function CaseView({ id }: { id: string }) {
  const t = useT();
  const s = useStore();
  const app = s.apps.find((a) => a.id === id);
  const [paying, setPaying] = useState(false);
  const [method, setMethod] = useState(METHODS[0]);
  if (!app) return <p>—</p>;
  const total = app.fees ? app.fees.items.reduce((x, f) => x + f.amount, 0) + app.fees.guarantee : 0;

  return (
    <>
      <div className="stack">
        <div className="row">
          <button className="btn sm ghost" onClick={() => s.go({ name: "my-applications" })}>← {t("nav.mine")}</button>
        </div>
        <div className="card-h">
          <div className="stack" style={{ gap: 4 }}>
            <span className="eyebrow num">{app.id}</span>
            <h1>{t(`work.${app.work.type}`)} · {app.parcel.suco}</h1>
            <p className="muted">{app.work.description}</p>
          </div>
          <StatusPill status={app.status} />
        </div>
        <Progress status={app.status} />
      </div>

      <div className="split">
        <div className="stack" style={{ gap: 20 }}>
          <div className="card">
            <h2>{t("case.next")}</h2>
            <NextStep app={app} onPay={() => setPaying(true)} />
            {app.licence && app.licence.conditions.length > 0 && (
              <div className="stack">
                <h3>{t("case.conditions")}</h3>
                <ul className="small" style={{ margin: 0, paddingLeft: 18 }}>{app.licence.conditions.map((c) => <li key={c}>{c.startsWith("cond.") ? t(c) : c}</li>)}</ul>
              </div>
            )}
          </div>
          <div className="card">
            <h2>{t("case.docs")}</h2>
            <h3>{t("docs.stage1")}</h3>
            <DocList docs={app.documents} stage={1} />
            {app.regime === "full" && <><h3>{t("docs.stage2")}</h3><DocList docs={app.documents} stage={2} /></>}
            {app.documents.some((d) => d.stage === 3) && <><h3>{t("docs.stage3")}</h3><DocList docs={app.documents} stage={3} /></>}
          </div>
          <Consultations app={app} />
          <div className="card">
            <h2>{t("case.timeline")}</h2>
            <Timeline app={app} />
          </div>
        </div>
        <aside className="stack">
          {app.clock && (
            <div className="stack">
              <span className="eyebrow">{t("case.clock")}</span>
              <LegalClock clock={app.clock} />
            </div>
          )}
          <div className="card tight">
            <h3>{t("case.details")}</h3>
            <dl className="kv small">
              <dt>{t("f.use")}</dt><dd>{t(`use.${app.work.use}`)}</dd>
              <dt>{t("f.floors")}</dt><dd className="num">{app.work.floors}</dd>
              <dt>{t("f.gross")}</dt><dd className="num">{app.work.grossAreaM2} m²</dd>
              <dt>{t("f.cost")}</dt><dd className="num">{money(app.work.costUSD)}</dd>
              <dt>{t("regime.label")}</dt><dd>{t(`regime.${app.regime}`)}</dd>
              <dt>{t("env.label")}</dt><dd>{app.envCategory}</dd>
            </dl>
          </div>
          <div className="card tight">
            <h3>{t("s.parcel")}</h3>
            <ParcelInfo p={app.parcel} />
          </div>
          <FeesCard app={app} />
        </aside>
      </div>

      {paying && app.fees && (
        <Modal title={t("act.pay.title")} onClose={() => setPaying(false)}>
          <div className="stack">
            <span className="label">{t("pay.method")}</span>
            <div className="choice" role="radiogroup">
              {METHODS.map((m) => <button key={m} type="button" aria-pressed={method === m} onClick={() => setMethod(m)}>{t(m)}</button>)}
            </div>
            <dl className="kv">
              <dt>{t("pay.reference")}</dt><dd className="num">{app.fees.reference}</dd>
              <dt>{t("pay.total")}</dt><dd className="num">{money(total)}</dd>
            </dl>
            <p className="small muted">{t("pay.simulated")}</p>
            <div className="row">
              <span className="spacer" />
              <button className="btn" onClick={() => setPaying(false)}>{t("btn.cancel")}</button>
              <button
                className="btn primary"
                onClick={() => {
                  const next = pay(app, s.today, t(method));
                  s.update(app.id, () => next);
                  setPaying(false);
                  s.notify(t("pay.done", { n: next.licence?.number ?? "" }));
                }}
              >
                {t("btn.confirm")} · {money(total)}
              </button>
            </div>
          </div>
        </Modal>
      )}
    </>
  );
}
