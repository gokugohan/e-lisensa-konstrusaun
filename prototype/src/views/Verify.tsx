import { useState } from "react";
import { formatDate } from "../domain/calendar";
import { useStore } from "../domain/store";
import { useT } from "../i18n";
import { StatusPill } from "../ui/components";

/** Public register lookup: anyone can check whether works on a plot are licensed. */
export default function Verify({ q }: { q?: string }) {
  const t = useT();
  const s = useStore();
  const [query, setQuery] = useState(q ?? "");
  const [searched, setSearched] = useState(!!q);
  const norm = query.trim().toUpperCase();
  const found = searched && norm ? s.apps.find((a) => a.licence?.number === norm || a.useLicence?.number === norm || a.parcel.cadastralId === norm) : undefined;
  const examples = s.apps.filter((a) => a.licence?.number).map((a) => a.useLicence?.number ?? a.licence!.number).slice(0, 3);
  // Only initials are shown publicly: the register should not expose full personal data.
  const initials = (n: string) => n.split(" ").map((w, i, arr) => (i === 0 ? w : i === arr.length - 1 ? `${w[0]}.` : "")).filter(Boolean).join(" ");

  return (
    <>
      <div className="stack">
        <h1>{t("nav.verify")}</h1>
        <p className="lead">{t("verify.lead")}</p>
      </div>
      <div className="grid2">
        <div className="card">
          <div className="field">
            <label htmlFor="v-q">{t("pay.reference")} / {t("f.cadastral")}</label>
            <div className="row">
              <input id="v-q" type="text" value={query} placeholder="LC/2026/0042" onChange={(e) => { setQuery(e.target.value); setSearched(false); }} onKeyDown={(e) => e.key === "Enter" && setSearched(true)} style={{ flex: 1, minWidth: 180 }} />
              <button className="btn primary" onClick={() => setSearched(true)}>{t("verify.btn")}</button>
            </div>
          </div>
          <div className="row small">
            <span className="muted">{t("verify.try")}:</span>
            {examples.map((e) => <button key={e} className="btn sm" onClick={() => { setQuery(e); setSearched(true); }}>{e}</button>)}
          </div>
        </div>
        <div aria-live="polite">
          {searched && norm && !found && <div className="notice danger"><p>{t("verify.notFound")}</p></div>}
          {found && (
            <div className="card">
              <div className="card-h"><h2>{t("verify.valid")}</h2><StatusPill status={found.status} /></div>
              <dl className="kv">
                <dt>{t("act.viewLicence")}</dt><dd className="num">{found.licence?.number} · {formatDate(found.licence?.issuedAt, s.lang)}</dd>
                {found.useLicence && <><dt>{t("stage.use")}</dt><dd className="num">{found.useLicence.number} · {formatDate(found.useLicence.issuedAt, s.lang)}</dd></>}
                <dt>{t("role.owner")}</dt><dd>{initials(found.applicantName)}</dd>
                <dt>{t("col.work")}</dt><dd>{t(`work.${found.work.type}`)} · {t(`use.${found.work.use}`)} · {found.work.floors} · {found.work.grossAreaM2} m²</dd>
                <dt>{t("col.parcel")}</dt><dd>{found.parcel.cadastralId} · {found.parcel.suco}</dd>
                <dt>{t("f.months")}</dt><dd className="num">{formatDate(found.licence?.worksUntil, s.lang)}</dd>
              </dl>
            </div>
          )}
        </div>
      </div>
    </>
  );
}
