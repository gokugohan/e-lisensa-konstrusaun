import { useState } from "react";
import { checkEligibility, envCategory, type EligibilityInput } from "../domain/rules";
import { PARCELS } from "../domain/seed";
import { useStore } from "../domain/store";
import { useT } from "../i18n";
import { setPrefill } from "./Apply";

const WORKS = ["new", "extension", "alteration", "demolition", "change-use", "maintenance", "interior"] as const;

function YesNo({ id, value, onChange }: { id: string; value: boolean; onChange: (v: boolean) => void }) {
  const t = useT();
  return (
    <div className="choice" id={id} role="group">
      <button type="button" aria-pressed={value} onClick={() => onChange(true)}>{t("common.yes")}</button>
      <button type="button" aria-pressed={!value} onClick={() => onChange(false)}>{t("common.no")}</button>
    </div>
  );
}

export default function Eligibility() {
  const t = useT();
  const { go } = useStore();
  const [parcelId, setParcelId] = useState(PARCELS[0].cadastralId);
  const [form, setForm] = useState({ publicEntity: false, workType: "extension" as EligibilityInput["workType"], traditionalSingleFamily: false, floors: 1, areaM2: 60, costUSD: 15000, externalInfra: false, envRisk: false });
  const parcel = PARCELS.find((p) => p.cadastralId === parcelId)!;
  const input: EligibilityInput = { ...form, urban: parcel.urban, riskZone: parcel.risk !== "none" || parcel.zoning === "public-space" };
  const res = checkEligibility(input);
  const env = envCategory("residential", form.areaM2, form.floors, parcel);
  const set = <K extends keyof typeof form>(k: K, v: (typeof form)[K]) => setForm((f) => ({ ...f, [k]: v }));

  const tone = res.outcome === "not-allowed" ? "danger" : res.outcome === "exempt" ? "ok" : res.outcome === "simplified" ? "ok" : "info";

  return (
    <>
      <div className="stack">
        <h1>{t("check.title")}</h1>
        <p className="lead">{t("check.lead")}</p>
      </div>
      <div className="split">
        <div className="card">
          <div className="field">
            <label htmlFor="q-parcel">{t("q.parcel")}</label>
            <select id="q-parcel" value={parcelId} onChange={(e) => setParcelId(e.target.value)}>
              {PARCELS.map((p) => (
                <option key={p.cadastralId} value={p.cadastralId}>{p.cadastralId} — {p.suco} ({t(`zoning.${p.zoning}`)}{p.risk !== "none" ? `, ${t(`risk.${p.risk}`)}` : ""}{!p.urban ? ", rural" : ""})</option>
              ))}
            </select>
          </div>
          <div className="field">
            <span className="label">{t("q.public")}</span>
            <YesNo id="q-public" value={form.publicEntity} onChange={(v) => set("publicEntity", v)} />
          </div>
          <div className="field">
            <span className="label">{t("q.work")}</span>
            <div className="choice" role="group">
              {WORKS.map((w) => (
                <button key={w} type="button" aria-pressed={form.workType === w} onClick={() => set("workType", w)}>{t(`work.${w}`)}</button>
              ))}
            </div>
          </div>
          {!parcel.urban && form.workType === "new" && (
            <div className="field">
              <span className="label">{t("q.traditional")}</span>
              <YesNo id="q-trad" value={form.traditionalSingleFamily} onChange={(v) => set("traditionalSingleFamily", v)} />
            </div>
          )}
          <div className="grid3">
            <div className="field">
              <label htmlFor="q-floors">{t("q.floors")}</label>
              <input id="q-floors" type="number" min={1} max={30} value={form.floors} onChange={(e) => set("floors", Number(e.target.value) || 1)} />
            </div>
            <div className="field">
              <label htmlFor="q-area">{t("q.area")}</label>
              <input id="q-area" type="number" min={1} value={form.areaM2} onChange={(e) => set("areaM2", Number(e.target.value) || 0)} />
            </div>
            <div className="field">
              <label htmlFor="q-cost">{t("q.cost")}</label>
              <input id="q-cost" type="number" min={0} step={500} value={form.costUSD} onChange={(e) => set("costUSD", Number(e.target.value) || 0)} />
            </div>
          </div>
          <div className="field">
            <span className="label">{t("q.infra")}</span>
            <YesNo id="q-infra" value={form.externalInfra} onChange={(v) => set("externalInfra", v)} />
          </div>
          <div className="field">
            <span className="label">{t("q.env")}</span>
            <YesNo id="q-env" value={form.envRisk} onChange={(v) => set("envRisk", v)} />
          </div>
        </div>

        <aside className="card" aria-live="polite" style={{ position: "sticky", top: 16 }}>
          <span className="eyebrow">{t("result.title")}</span>
          <div className={`notice ${tone}`}>
            <h2 style={{ color: "inherit" }}>{t(`result.${res.outcome}`)}</h2>
            {res.reasons.map((r) => <p key={r} className="small">{t(r)}</p>)}
          </div>
          <div className="stack">
            <h3>{t("chk.title")}</h3>
            <ul className="stack small" style={{ listStyle: "none", padding: 0, margin: 0 }}>
              {res.checks.map((c) => (
                <li key={c.key} className="row">
                  <span aria-hidden="true" style={{ color: c.ok ? "var(--ok)" : "var(--danger)", fontWeight: 700 }}>{c.ok ? "✓" : "✕"}</span>
                  <span>{t(c.key)}</span>
                </li>
              ))}
            </ul>
          </div>
          {env !== "C" && (res.outcome === "full" || res.outcome === "simplified") && <p className="small muted">{t("result.env", { cat: env })}</p>}
          {(res.outcome === "full" || res.outcome === "simplified") && (
            <button
              className="btn primary"
              onClick={() => {
                setPrefill({ parcelId, workType: form.workType as never, floors: form.floors, grossAreaM2: form.areaM2, costUSD: form.costUSD });
                go({ name: "apply" });
              }}
            >
              {t("result.apply")}
            </button>
          )}
        </aside>
      </div>
    </>
  );
}
