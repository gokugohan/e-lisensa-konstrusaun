import { useState } from "react";
import { useStore } from "../../domain/store";
import type { Application } from "../../domain/types";
import { clockState, STATUS_META } from "../../domain/workflow";
import { useT } from "../../i18n";
import { MiniClock, StatusPill } from "../../ui/components";

type Filter = "mine" | "applicant" | "all";

export default function Queue() {
  const t = useT();
  const s = useStore();
  const [filter, setFilter] = useState<Filter>("mine");
  const active = s.apps.filter((a) => !["DRAFT", "COMPLETED", "REFUSED", "LAPSED"].includes(a.status));
  const forMop = (a: Application) => STATUS_META[a.status].actor === "administration";
  const left = (a: Application) => (a.clock ? clockState(a.clock, s.today) : null);

  const overdue = active.filter((a) => forMop(a) && (left(a)?.overdue ?? false)).length;
  const due5 = active.filter((a) => forMop(a) && left(a) && !left(a)!.overdue && left(a)!.left <= 5).length;
  const waiting = active.filter((a) => STATUS_META[a.status].actor === "applicant").length;

  const list = active
    .filter((a) => (filter === "mine" ? forMop(a) : filter === "applicant" ? !forMop(a) : true))
    .sort((a, b) => {
      const la = left(a), lb = left(b);
      const va = !la || la.paused || !forMop(a) ? 9999 : la.left;
      const vb = !lb || lb.paused || !forMop(b) ? 9999 : lb.left;
      return va - vb;
    });

  return (
    <>
      <div className="stack">
        <h1>{t("nav.queue")}</h1>
        <p className="lead">{t("queue.lead")}</p>
      </div>
      <div className="stats">
        <div className="stat"><span className="small muted">{t("queue.stat.active")}</span><b>{active.length}</b></div>
        <div className={`stat ${overdue ? "danger" : ""}`}><span className="small muted">{t("queue.stat.overdue")}</span><b>{overdue}</b></div>
        <div className={`stat ${due5 ? "warn" : ""}`}><span className="small muted">{t("queue.stat.due5")}</span><b>{due5}</b></div>
        <div className="stat"><span className="small muted">{t("queue.stat.waiting")}</span><b>{waiting}</b></div>
      </div>
      <div className="card">
        <div className="choice" role="group">
          {(["mine", "applicant", "all"] as Filter[]).map((f) => (
            <button key={f} type="button" aria-pressed={filter === f} onClick={() => setFilter(f)}>{t(`queue.f.${f}`)}</button>
          ))}
        </div>
        <div className="scroll-x">
          <table className="t">
            <thead>
              <tr>
                <th>{t("col.id")}</th><th>{t("col.applicant")}</th><th>{t("col.parcel")}</th><th>{t("col.work")}</th><th>{t("col.status")}</th><th>{t("col.clock")}</th>
              </tr>
            </thead>
            <tbody>
              {list.map((a) => (
                <tr key={a.id} className="clickable" tabIndex={0} onClick={() => s.go({ name: "review", id: a.id })} onKeyDown={(e) => e.key === "Enter" && s.go({ name: "review", id: a.id })}>
                  <td className="num"><b>{a.id}</b><div className="tiny muted">{a.regime === "simplified" ? "art. 11.º" : ""}</div></td>
                  <td>{a.applicantName}</td>
                  <td>{a.parcel.suco}<div className="tiny muted num">{a.parcel.cadastralId}</div>{a.parcel.risk !== "none" && <span className="pill danger" style={{ marginTop: 4 }}>{t(`risk.${a.parcel.risk}`)}</span>}</td>
                  <td>{t(`work.${a.work.type}`)}<div className="tiny muted">{t(`use.${a.work.use}`)} · {a.work.floors}× · {a.work.grossAreaM2} m²</div></td>
                  <td><StatusPill status={a.status} /></td>
                  <td><MiniClock clock={a.clock} /></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </>
  );
}
