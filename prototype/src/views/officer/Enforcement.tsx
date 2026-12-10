import { addWorkingDays, formatDate } from "../../domain/calendar";
import { PARCELS } from "../../domain/seed";
import { useStore } from "../../domain/store";
import type { Clock, EnforcementCase } from "../../domain/types";
import { useT } from "../../i18n";
import { LegalClock, ParcelMap } from "../../ui/components";

function caseClock(c: EnforcementCase): Clock {
  return c.confirmedAt
    ? { label: "enf.clock.decide", article: "Lei 1/2025, art. 7.º", startedAt: c.confirmedAt, limit: 3, unit: "months", owner: "administration", pausedDays: 0 }
    : { label: "enf.clock.confirm", article: "Lei 1/2025, art. 5.º(3)", startedAt: c.stopOrderAt, limit: 7, unit: "working-days", owner: "administration", pausedDays: 0 };
}

export default function Enforcement() {
  const t = useT();
  const s = useStore();
  return (
    <>
      <div className="stack">
        <h1>{t("nav.enforcement")}</h1>
        <p className="lead">{t("enf.lead")}</p>
      </div>
      <div className="card">
        <ParcelMap parcels={PARCELS.filter((p) => s.enforcement.some((c) => c.parcelId === p.cadastralId))} />
      </div>
      <div className="grid2">
        {s.enforcement.map((c) => (
          <div key={c.id} className="card">
            <div className="card-h">
              <b className="num">{c.id}</b>
              <span className={`pill ${c.decision ? "info" : "danger"}`}>{c.decision ? t(`enf.${c.decision}`) : c.confirmedAt ? t("enf.confirmed") : t("enf.stop")}</span>
            </div>
            <dl className="kv small">
              <dt>{t("col.parcel")}</dt><dd>{c.location} · <span className="num">{c.parcelId}</span></dd>
              <dt>{t("enf.stop")}</dt><dd>{formatDate(c.stopOrderAt, s.lang)}</dd>
              <dt>{t("enf.inspector")}</dt><dd>{c.inspector}</dd>
              <dt>{t("rev.checklist")}</dt><dd>{t(`enf.find.${c.finding}`)}</dd>
            </dl>
            <p className="small">{c.note}</p>
            {!c.decision && <LegalClock clock={caseClock(c)} />}
            {!c.confirmedAt ? (
              <div className="stack">
                <p className="tiny muted">{t("enf.confirmHelp")}</p>
                <div><button className="btn primary" onClick={() => s.updateCase(c.id, (x) => ({ ...x, confirmedAt: s.today }))}>{t("enf.confirm")}</button></div>
              </div>
            ) : !c.decision ? (
              <div className="stack">
                <p className="tiny muted">{t("enf.decideHelp")}</p>
                <div className="row">
                  {(["legalise", "correct", "demolish"] as const).map((d) => (
                    <button key={d} className={`btn ${d === "demolish" ? "danger" : ""}`} onClick={() => s.updateCase(c.id, (x) => ({ ...x, decision: d, decidedAt: s.today }))}>{t(`enf.${d}`)}</button>
                  ))}
                </div>
              </div>
            ) : (
              <p className="small">{t("enf.decided")}: <b>{t(`enf.${c.decision}`)}</b> · {formatDate(c.decidedAt, s.lang)}{c.decision === "legalise" && ` → ${formatDate(addWorkingDays(c.decidedAt!, 60), s.lang)}`}</p>
            )}
            <p className="tiny muted">{t("enf.fine")}</p>
          </div>
        ))}
      </div>
    </>
  );
}
