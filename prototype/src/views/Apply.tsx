import { Fragment, useMemo, useState } from "react";
import { checkEligibility, documentChecklist, envCategory, estimateFees, money } from "../domain/rules";
import { DEMO_CITIZEN, PARCELS, PROFESSIONALS } from "../domain/seed";
import { nextApplicationId, useStore } from "../domain/store";
import type { Application, BuildingUse, Party, WorkType } from "../domain/types";
import { submit } from "../domain/workflow";
import { useT } from "../i18n";
import { DocList, ParcelInfo, ParcelMap, ParcelWarnings } from "../ui/components";

interface Prefill { parcelId?: string; workType?: WorkType; floors?: number; grossAreaM2?: number; costUSD?: number }
let prefill: Prefill | null = null;
export const setPrefill = (p: Prefill) => { prefill = p; };

const STEPS = ["s.parcel", "s.project", "s.parties", "s.docs", "s.declare", "s.review"] as const;
const WORKS: WorkType[] = ["new", "extension", "alteration", "demolition", "change-use"];
const USES: BuildingUse[] = ["residential", "commercial", "mixed", "industrial"];

export default function Apply({ id }: { id?: string }) {
  const t = useT();
  const store = useStore();
  const existing = id ? store.apps.find((a) => a.id === id) : undefined;

  const [step, setStep] = useState(0);
  const [query, setQuery] = useState("");
  const [notFound, setNotFound] = useState(false);
  const [form, setForm] = useState(() => {
    const p = prefill;
    prefill = null;
    return {
      id: existing?.id ?? nextApplicationId(store.apps, store.today),
      parcelId: existing?.parcel.cadastralId ?? p?.parcelId ?? "",
      type: existing?.work.type ?? p?.workType ?? ("new" as WorkType),
      use: existing?.work.use ?? ("residential" as BuildingUse),
      floors: existing?.work.floors ?? p?.floors ?? 1,
      grossAreaM2: existing?.work.grossAreaM2 ?? p?.grossAreaM2 ?? 80,
      costUSD: existing?.work.costUSD ?? p?.costUSD ?? 20000,
      worksMonths: existing?.work.worksMonths ?? 6,
      description: existing?.work.description ?? "",
      externalInfra: false,
      ownerIsMe: true,
      ownerName: "",
      ownerId: "",
      designer: existing?.parties.find((x) => x.role === "designer")?.registrationNo ?? "",
      director: existing?.parties.find((x) => x.role === "technical-director")?.registrationNo ?? "",
      contractor: existing?.parties.find((x) => x.role === "contractor")?.registrationNo ?? "",
      uploads: Object.fromEntries((existing?.documents ?? []).filter((d) => d.fileName).map((d) => [d.key, d.fileName!])) as Record<string, string>,
      decl: [false, false, false],
      signed: false,
    };
  });
  const set = <K extends keyof typeof form>(k: K, v: (typeof form)[K]) => setForm((f) => ({ ...f, [k]: v }));

  const parcel = PARCELS.find((p) => p.cadastralId === form.parcelId);
  const elig = parcel
    ? checkEligibility({ publicEntity: false, workType: form.type, urban: parcel.urban, traditionalSingleFamily: false, floors: form.floors, areaM2: form.grossAreaM2, costUSD: form.costUSD, externalInfra: form.externalInfra, envRisk: false, riskZone: parcel.risk !== "none" || parcel.zoning === "public-space" })
    : null;
  const blocked = parcel?.zoning === "public-space";
  const regime = elig?.outcome === "simplified" ? "simplified" : "full";
  const env = envCategory(form.use, form.grossAreaM2, form.floors, parcel);
  const fees = estimateFees(form.use, form.grossAreaM2, form.costUSD, regime);

  const docs = useMemo(
    () => documentChecklist(regime, form.type, env, form.ownerIsMe, parcel?.titleStatus ?? "titled").map((d) => (form.uploads[d.key] ? { ...d, status: "uploaded" as const, fileName: form.uploads[d.key] } : d)),
    [regime, form.type, env, form.ownerIsMe, parcel?.titleStatus, form.uploads],
  );

  const pro = (reg: string) => PROFESSIONALS.find((p) => p.registrationNo === reg);
  const designer = pro(form.designer);
  const director = pro(form.director);

  const done = [
    !!parcel && !blocked,
    form.grossAreaM2 > 0 && form.costUSD > 0 && form.description.trim().length > 3,
    !!designer?.registrationValid && (form.ownerIsMe || (form.ownerName.length > 2 && form.ownerId.length > 3)) && (regime === "full" || !!director?.registrationValid),
    docs.filter((d) => d.stage === 1).every((d) => d.status !== "missing"),
    form.decl.every(Boolean) && form.signed,
  ];

  function build(): Application {
    const owner: Party = form.ownerIsMe
      ? { role: "owner", name: DEMO_CITIZEN.name, idNumber: DEMO_CITIZEN.idNumber, phone: DEMO_CITIZEN.phone }
      : { role: "owner", name: form.ownerName, idNumber: form.ownerId };
    const parties: Party[] = [owner];
    if (!form.ownerIsMe) parties.push({ role: "applicant", name: DEMO_CITIZEN.name, idNumber: DEMO_CITIZEN.idNumber });
    [designer, director, pro(form.contractor)].forEach((p) => p && parties.push(p));
    return {
      id: form.id,
      applicantName: DEMO_CITIZEN.name,
      applicantId: DEMO_CITIZEN.idNumber,
      createdAt: existing?.createdAt ?? store.today,
      parcel: parcel!,
      work: { type: form.type, use: form.use, floors: form.floors, grossAreaM2: form.grossAreaM2, costUSD: form.costUSD, description: form.description, worksMonths: form.worksMonths },
      regime,
      envCategory: env,
      parties,
      documents: docs,
      declarationsSigned: form.signed,
      status: "DRAFT",
      consultations: [],
      timeline: existing?.timeline ?? [{ at: store.today, actor: "applicant", key: "ev.created" }],
    };
  }

  function saveDraft() {
    if (!parcel) return;
    store.add(build());
    store.notify(t("review.saved"));
  }

  function doSubmit() {
    const app = submit(build(), store.today);
    store.add(app);
    store.notify(t("review.submitted", { id: app.id }));
    store.go({ name: "case", id: app.id });
  }

  function search() {
    const q = query.trim().toUpperCase();
    const p = PARCELS.find((x) => x.cadastralId === q || x.cadastralId.endsWith(q));
    setNotFound(!p);
    if (p) set("parcelId", p.cadastralId);
  }

  const missing = STEPS.slice(0, 5).filter((_, i) => !done[i]).map((k) => t(k));

  return (
    <>
      <div className="stack">
        <span className="eyebrow num">{form.id}</span>
        <h1>{t("apply.title")}</h1>
      </div>

      <nav className="wizard-nav" aria-label={t("apply.title")}>
        {STEPS.map((k, i) => (
          <button key={k} aria-current={step === i ? "step" : undefined} className={i < 5 && done[i] ? "ok" : ""} onClick={() => setStep(i)}>
            <span className="n">{i < 5 && done[i] ? "✓" : i + 1}</span>
            {t(k)}
          </button>
        ))}
      </nav>

      <div className="split">
        <div className="card">
          {step === 0 && (
            <>
              <h2>{t("s.parcel")}</h2>
              <div className="field">
                <label htmlFor="p-search">{t("parcel.search")}</label>
                <div className="row">
                  <input id="p-search" type="text" placeholder="DIL-CRR-04117" value={query} onChange={(e) => setQuery(e.target.value)} onKeyDown={(e) => e.key === "Enter" && search()} style={{ flex: 1, minWidth: 180 }} />
                  <button className="btn" onClick={search}>{t("verify.btn")}</button>
                </div>
                {notFound && <span className="small" style={{ color: "var(--danger)" }}>{t("parcel.notFound")}</span>}
              </div>
              <span className="label">{t("parcel.pick")}</span>
              <ParcelMap parcels={PARCELS} selected={form.parcelId} onSelect={(p) => set("parcelId", p.cadastralId)} />
              {parcel && <ParcelWarnings p={parcel} />}
            </>
          )}

          {step === 1 && (
            <>
              <h2>{t("s.project")}</h2>
              <div className="field">
                <span className="label">{t("f.workType")}</span>
                <div className="choice">
                  {WORKS.map((w) => <button key={w} type="button" aria-pressed={form.type === w} onClick={() => set("type", w)}>{t(`work.${w}`)}</button>)}
                </div>
              </div>
              <div className="field">
                <span className="label">{t("f.use")}</span>
                <div className="choice">
                  {USES.map((u) => <button key={u} type="button" aria-pressed={form.use === u} onClick={() => set("use", u)}>{t(`use.${u}`)}</button>)}
                </div>
              </div>
              <div className="grid3">
                <div className="field"><label htmlFor="a-floors">{t("f.floors")}</label><input id="a-floors" type="number" min={1} value={form.floors} onChange={(e) => set("floors", Number(e.target.value) || 1)} /></div>
                <div className="field"><label htmlFor="a-area">{t("f.gross")}</label><input id="a-area" type="number" min={1} value={form.grossAreaM2} onChange={(e) => set("grossAreaM2", Number(e.target.value) || 0)} /></div>
                <div className="field"><label htmlFor="a-cost">{t("f.cost")}</label><input id="a-cost" type="number" min={0} step={500} value={form.costUSD} onChange={(e) => set("costUSD", Number(e.target.value) || 0)} /></div>
                <div className="field"><label htmlFor="a-months">{t("f.months")}</label><input id="a-months" type="number" min={1} max={60} value={form.worksMonths} onChange={(e) => set("worksMonths", Number(e.target.value) || 1)} /></div>
              </div>
              <div className="field">
                <span className="label">{t("q.infra")}</span>
                <div className="choice">
                  <button type="button" aria-pressed={form.externalInfra} onClick={() => set("externalInfra", true)}>{t("common.yes")}</button>
                  <button type="button" aria-pressed={!form.externalInfra} onClick={() => set("externalInfra", false)}>{t("common.no")}</button>
                </div>
              </div>
              <div className="field"><label htmlFor="a-desc">{t("f.description")}</label><textarea id="a-desc" value={form.description} onChange={(e) => set("description", e.target.value)} /></div>
              {form.costUSD > 100000 && <div className="notice info"><p className="small">{t("guarantee.note", { amount: money(fees.guarantee) })}</p></div>}
            </>
          )}

          {step === 2 && (
            <>
              <h2>{t("s.parties")}</h2>
              <label className="check" htmlFor="own"><input id="own" type="checkbox" checked={form.ownerIsMe} onChange={(e) => set("ownerIsMe", e.target.checked)} /><span>{t("parties.ownerIsMe")} — <b>{DEMO_CITIZEN.name}</b> · <span className="num">{DEMO_CITIZEN.idNumber}</span></span></label>
              {!form.ownerIsMe && (
                <div className="grid2">
                  <div className="field"><label htmlFor="o-name">{t("role.owner")} — {t("f.name")}</label><input id="o-name" type="text" value={form.ownerName} onChange={(e) => set("ownerName", e.target.value)} /></div>
                  <div className="field"><label htmlFor="o-id">{t("f.id")}</label><input id="o-id" type="text" value={form.ownerId} onChange={(e) => set("ownerId", e.target.value)} /></div>
                </div>
              )}
              <p className="small muted">{t("parties.registry")}</p>
              {(["designer", "technical-director", "contractor"] as const).map((role) => {
                const key = role === "designer" ? "designer" : role === "technical-director" ? "director" : "contractor";
                const sel = pro(form[key]);
                return (
                  <div className="field" key={role}>
                    <label htmlFor={`r-${role}`}>{t(`role.${role}`)}</label>
                    <select id={`r-${role}`} value={form[key]} onChange={(e) => set(key, e.target.value)}>
                      <option value="">{t("common.select")}</option>
                      {PROFESSIONALS.filter((p) => (role === "designer" ? p.role === "designer" || p.registrationNo?.startsWith("MOP-ENG") : p.role === role || (role === "technical-director" && p.registrationNo?.startsWith("MOP-ENG")))).map((p) => (
                        <option key={p.registrationNo} value={p.registrationNo}>{p.name} — {p.registrationNo}</option>
                      ))}
                    </select>
                    {sel && <span className={`small`} style={{ color: sel.registrationValid ? "var(--ok)" : "var(--danger)", fontWeight: 600 }}>{sel.registrationValid ? `✓ ${t("parties.valid")}` : `✕ ${t("parties.invalid")}`}</span>}
                    {(role === "contractor" || (role === "technical-director" && regime === "full")) && <span className="hint">{t("parties.optional")}</span>}
                  </div>
                );
              })}
            </>
          )}

          {step === 3 && (
            <>
              <h2>{t("s.docs")}</h2>
              <p className="small muted">{t("docs.lead")}</p>
              <h3>{t("docs.stage1")}</h3>
              <DocList docs={docs} stage={1} onUpload={(k, f) => set("uploads", { ...form.uploads, [k]: f })} />
              {regime === "full" && (
                <>
                  <h3>{t("docs.stage2")}</h3>
                  <DocList docs={docs} stage={2} />
                </>
              )}
            </>
          )}

          {step === 4 && (
            <>
              <h2>{t("s.declare")}</h2>
              {["declare.1", "declare.2", "declare.3"].map((k, i) => (
                <label className="check" key={k} htmlFor={`d-${i}`}>
                  <input id={`d-${i}`} type="checkbox" checked={form.decl[i]} onChange={(e) => set("decl", form.decl.map((v, j) => (j === i ? e.target.checked : v)))} />
                  <span>{t(k)}</span>
                </label>
              ))}
              <div className="row">
                <button className="btn" disabled={!form.decl.every(Boolean)} onClick={() => set("signed", true)}>{t("declare.sign")}</button>
                {form.signed && <span className="pill ok">{t("declare.signed")} · {DEMO_CITIZEN.name}</span>}
              </div>
            </>
          )}

          {step === 5 && (
            <>
              <h2>{t("s.review")}</h2>
              {parcel && <ParcelInfo p={parcel} />}
              <dl className="kv">
                <dt>{t("f.workType")}</dt><dd>{t(`work.${form.type}`)} · {t(`use.${form.use}`)}</dd>
                <dt>{t("f.floors")}</dt><dd className="num">{form.floors}</dd>
                <dt>{t("f.gross")}</dt><dd className="num">{form.grossAreaM2} m²</dd>
                <dt>{t("f.cost")}</dt><dd className="num">{money(form.costUSD)}</dd>
                <dt>{t("regime.label")}</dt><dd>{t(`regime.${regime}`)}</dd>
                <dt>{t("s.docs")}</dt><dd className="num">{docs.filter((d) => d.status !== "missing").length} / {docs.filter((d) => d.stage === 1).length}</dd>
              </dl>
              {missing.length > 0 ? (
                <div className="notice warn"><p>{t("review.missing", { list: missing.join(", ") })}</p></div>
              ) : null}
              <div className="row">
                <button className="btn primary" disabled={missing.length > 0 || blocked} onClick={doSubmit}>{t("review.submit")}</button>
              </div>
            </>
          )}

          <div className="row" style={{ borderTop: "1px solid var(--line)", paddingTop: 14 }}>
            {step > 0 && <button className="btn" onClick={() => setStep(step - 1)}>{t("btn.back")}</button>}
            <span className="spacer" />
            <button className="btn ghost" onClick={saveDraft} disabled={!parcel}>{t("btn.save")}</button>
            {step < 5 && <button className="btn primary" onClick={() => setStep(step + 1)}>{t("btn.next")}</button>}
          </div>
        </div>

        <aside className="stack" style={{ position: "sticky", top: 16 }}>
          {parcel ? (
            <div className="card tight">
              <h3>{t("s.parcel")}</h3>
              <ParcelInfo p={parcel} />
            </div>
          ) : null}
          <div className="card tight">
            <div className="card-h"><h3>{t("regime.label")}</h3>{elig && <span className={`pill ${regime === "simplified" ? "ok" : "info"}`}>{regime === "simplified" ? "art. 11.º" : "art. 4.º"}</span>}</div>
            <p className="small">{t(`regime.${regime}`)}</p>
            <div className="card-h"><span className="small muted">{t("env.label")}</span><b>{env}</b></div>
            <p className="tiny muted">{t("env.note")}</p>
          </div>
          <div className="card tight">
            <div className="card-h"><h3>{t("review.fees")}</h3><span className="tag">{t("common.illustrative")}</span></div>
            <dl className="kv small">
              {fees.items.map((f) => <Fragment key={f.key}><dt>{t(f.key)}</dt><dd className="num">{money(f.amount)}</dd></Fragment>)}
              {fees.guarantee > 0 && <><dt>{t("pay.guarantee")}</dt><dd className="num">{money(fees.guarantee)}</dd></>}
            </dl>
          </div>
        </aside>
      </div>
    </>
  );
}
