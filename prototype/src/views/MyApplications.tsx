import { DEMO_CITIZEN } from "../domain/seed";
import { useStore } from "../domain/store";
import type { Application } from "../domain/types";
import { STATUS_META } from "../domain/workflow";
import { useT } from "../i18n";
import { MiniClock, Progress, StatusPill } from "../ui/components";

function AppCard({ a }: { a: Application }) {
  const t = useT();
  const { go } = useStore();
  return (
    <button className="card tight" style={{ textAlign: "left", cursor: "pointer" }} onClick={() => go(a.status === "DRAFT" ? { name: "apply", id: a.id } : { name: "case", id: a.id })}>
      <div className="card-h">
        <b className="num">{a.id}</b>
        <StatusPill status={a.status} />
      </div>
      <div>
        <div>{t(`work.${a.work.type}`)} · {t(`use.${a.work.use}`)} · {a.work.grossAreaM2} m²</div>
        <div className="small muted">{a.parcel.suco}, {a.parcel.postoAdministrativo} · <span className="num">{a.parcel.cadastralId}</span></div>
      </div>
      <Progress status={a.status} />
      {a.clock && <MiniClock clock={a.clock} />}
    </button>
  );
}

export default function MyApplications() {
  const t = useT();
  const { apps, go } = useStore();
  const mine = apps.filter((a) => a.applicantName === DEMO_CITIZEN.name);
  const groups = [
    { key: "mine.needsYou", list: mine.filter((a) => STATUS_META[a.status].actor === "applicant" && !["LICENCE_ISSUED", "WORKS"].includes(a.status)) },
    { key: "mine.withMop", list: mine.filter((a) => STATUS_META[a.status].actor === "administration" || ["LICENCE_ISSUED", "WORKS"].includes(a.status)) },
    { key: "mine.done", list: mine.filter((a) => STATUS_META[a.status].actor === "none") },
  ];
  return (
    <>
      <div className="card-h">
        <div className="stack">
          <h1>{t("nav.mine")}</h1>
          <p className="lead">{t("mine.lead")}</p>
        </div>
        <button className="btn primary" onClick={() => go({ name: "apply" })}>{t("mine.new")}</button>
      </div>
      {groups.map((g) =>
        g.list.length ? (
          <section key={g.key} className="stack">
            <h2>{t(g.key)} <span className="muted num">({g.list.length})</span></h2>
            <div className="grid2">{g.list.map((a) => <AppCard key={a.id} a={a} />)}</div>
          </section>
        ) : null,
      )}
    </>
  );
}
