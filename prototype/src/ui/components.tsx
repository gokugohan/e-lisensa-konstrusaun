import type { ReactNode } from "react";
import { formatDate } from "../domain/calendar";
import { useStore } from "../domain/store";
import type { Application, Clock, Doc, Parcel, Status } from "../domain/types";
import { clockState, STAGES, stageIndex, STATUS_META } from "../domain/workflow";
import { useT } from "../i18n";

export function StatusPill({ status }: { status: Status }) {
  const t = useT();
  return <span className={`pill ${STATUS_META[status].tone}`}>{t(`status.${status}`)}</span>;
}

function tone(c: Clock, today: string) {
  const s = clockState(c, today);
  if (s.paused) return { s, cls: "paused" };
  if (s.overdue || s.left <= 3) return { s, cls: "danger" };
  if (s.ratio >= 0.75) return { s, cls: "warn" };
  return { s, cls: "" };
}

export function LegalClock({ clock }: { clock: Clock }) {
  const t = useT();
  const { today, lang } = useStore();
  const { s, cls } = tone(clock, today);
  const limitLabel = clock.unit === "months" ? `${clock.limit} ${lang === "en" ? "months" : lang === "pt" ? "meses" : "fulan"}` : String(clock.limit);
  return (
    <div className={`clock ${cls}`} role="group" aria-label={t(clock.label)}>
      <div className="card-h">
        <h3>{t(clock.label)}</h3>
        <span className="tag">{clock.article}</span>
      </div>
      <div className="big">
        {s.paused ? t("clock.paused") : s.overdue ? t("clock.overdue", { n: -s.left }) : t("clock.left", { n: s.left })}
      </div>
      <div className="bar" aria-hidden="true"><i style={{ width: `${Math.round(s.ratio * 100)}%` }} /></div>
      <div className="row small muted">
        <span>{t(`clock.owner.${clock.owner}`)}</span>
        <span className="spacer" />
        {!s.paused && <span className="num">{t("clock.due", { date: formatDate(s.due, lang) })}</span>}
        {clock.unit === "working-days" && <span className="num">· {t("clock.used", { used: s.used, limit: limitLabel })}</span>}
      </div>
    </div>
  );
}

export function MiniClock({ clock }: { clock?: Clock }) {
  const t = useT();
  const { today } = useStore();
  if (!clock) return <span className="muted small">—</span>;
  const { s, cls } = tone(clock, today);
  const color = cls === "danger" ? "var(--danger)" : cls === "warn" ? "var(--warn)" : cls === "paused" ? "var(--muted)" : "var(--info)";
  return (
    <div className="mini-clock">
      <span className="small num" style={{ color, fontWeight: 650 }}>
        {s.paused ? t("clock.paused") : s.overdue ? t("clock.overdue", { n: -s.left }) : t("clock.left", { n: s.left })}
      </span>
      <div className="bar"><i style={{ width: `${Math.round(s.ratio * 100)}%`, background: color }} /></div>
      <span className="tiny muted">{t(clock.label)}</span>
    </div>
  );
}

export function Progress({ status }: { status: Status }) {
  const t = useT();
  const idx = stageIndex(status);
  const done = status === "COMPLETED";
  return (
    <div className="steps" aria-label={t("case.progress")}>
      {STAGES.map((st, i) => (
        <div key={st.key} className={`step ${i < idx || done ? "done" : i === idx ? "now" : ""}`}>
          <i />
          <span>{t(st.key)}</span>
        </div>
      ))}
    </div>
  );
}

export function Timeline({ app }: { app: Application }) {
  const t = useT();
  const { lang } = useStore();
  const items = [...app.timeline].reverse();
  return (
    <ol className="tl">
      {items.map((e, i) => (
        <li key={i}>
          <span className="d">{formatDate(e.at, lang)}</span>
          <span className="dot" aria-hidden="true" />
          <div>
            <b>{t(e.key)}</b> <span className="muted small">· {t(`actor.${e.actor}`)}</span>
            {e.note && <div className="small muted">{e.note.startsWith("cond.") ? t(e.note) : e.note}</div>}
          </div>
        </li>
      ))}
    </ol>
  );
}

export function DocStatus({ d }: { d: Doc }) {
  const t = useT();
  const cls = d.status === "accepted" ? "ok" : d.status === "uploaded" ? "info" : d.status === "rejected" ? "danger" : "";
  return <span className={`pill ${cls}`}>{t(`docs.st.${d.status}`)}</span>;
}

export function DocList({ docs, stage, onUpload }: { docs: Doc[]; stage?: 1 | 2 | 3; onUpload?: (key: string, file: string) => void }) {
  const t = useT();
  const list = stage ? docs.filter((d) => d.stage === stage) : docs;
  return (
    <ul className="docs">
      {list.map((d) => (
        <li key={d.key}>
          <div className="name">
            <div>{t(d.key)}</div>
            {d.fileName && <div className="file">{d.fileName}</div>}
            {d.status === "rejected" && d.note && <div className="small" style={{ color: "var(--danger)" }}>{d.note}</div>}
          </div>
          <DocStatus d={d} />
          {onUpload && (
            <label className="btn sm" htmlFor={`up-${d.key}`}>
              {d.status === "missing" ? t("docs.upload") : t("docs.replace")}
              <input
                id={`up-${d.key}`}
                type="file"
                accept=".pdf,.jpg,.png,.dwg"
                style={{ display: "none" }}
                onChange={(e) => {
                  const f = e.target.files?.[0];
                  onUpload(d.key, f ? f.name : `${d.key.slice(4)}.pdf`);
                }}
              />
            </label>
          )}
          {onUpload && d.status === "missing" && (
            <button type="button" className="btn sm ghost" onClick={() => onUpload(d.key, `${d.key.slice(4)}.pdf`)} title="Demo">
              demo
            </button>
          )}
        </li>
      ))}
    </ul>
  );
}

export function Modal({ title, children, onClose }: { title: string; children: ReactNode; onClose: () => void }) {
  const t = useT();
  return (
    <div className="overlay" role="dialog" aria-modal="true" aria-label={title} onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="card-h">
          <h2>{title}</h2>
          <button className="btn sm ghost" onClick={onClose}>{t("btn.close")}</button>
        </div>
        {children}
      </div>
    </div>
  );
}

const ZONE_COLOR: Record<Parcel["zoning"], string> = {
  residential: "#8fb3d9",
  mixed: "#b7a3d6",
  commercial: "#e0b46a",
  green: "#8cc59a",
  "public-space": "#8cc59a",
};

export function ParcelMap({ parcels, selected, onSelect }: { parcels: Parcel[]; selected?: string; onSelect?: (p: Parcel) => void }) {
  const t = useT();
  return (
    <div className="stack">
      <svg className="map" viewBox="0 0 660 330" role="img" aria-label={t("parcel.map")}>
        <defs>
          <pattern id="hatch" width="8" height="8" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
            <line x1="0" y1="0" x2="0" y2="8" stroke="#b0281f" strokeWidth="3" opacity="0.55" />
          </pattern>
        </defs>
        {/* sea */}
        <path d="M0 0 H660 V30 C540 52 430 26 330 40 C220 56 120 30 0 46 Z" fill="#9cc6e6" opacity="0.6" />
        <text x="16" y="22" fontSize="11" fill="#1e5c9e">Tasi / Mar</text>
        {/* Comoro river */}
        <path d="M100 330 C110 280 90 230 120 180 C140 140 110 90 130 40" stroke="#9cc6e6" strokeWidth="14" fill="none" opacity="0.7" />
        {/* flood zone along the river */}
        <path d="M70 330 C80 280 60 230 90 180 L150 180 C125 230 140 280 135 330 Z" fill="url(#hatch)" opacity="0.6" />
        {/* hills (landslide) */}
        <path d="M260 330 C280 270 340 240 400 250 C440 258 470 300 480 330 Z" fill="url(#hatch)" opacity="0.45" />
        {/* roads */}
        <path d="M0 110 H660" stroke="currentColor" strokeOpacity="0.25" strokeWidth="6" />
        <path d="M280 40 V330" stroke="currentColor" strokeOpacity="0.2" strokeWidth="5" />
        {parcels.map((p) => (
          <g key={p.cadastralId} onClick={() => onSelect?.(p)} style={{ cursor: onSelect ? "pointer" : "default" }}>
            <rect className={`parcel ${selected === p.cadastralId ? "sel" : ""}`} x={p.x} y={p.y} width={p.w} height={p.h} rx="3" fill={ZONE_COLOR[p.zoning]} />
            {p.risk !== "none" && <rect x={p.x} y={p.y} width={p.w} height={p.h} rx="3" fill="url(#hatch)" pointerEvents="none" />}
            <text x={p.x + 4} y={p.y + 14} fontSize="9.5" fill="#15202b" pointerEvents="none">{p.cadastralId.slice(4)}</text>
            <text x={p.x + 4} y={p.y + 26} fontSize="9" fill="#15202b" opacity="0.75" pointerEvents="none">{p.suco}</text>
          </g>
        ))}
      </svg>
      <div className="legend">
        <span><i style={{ background: ZONE_COLOR.residential }} />{t("zoning.residential")}</span>
        <span><i style={{ background: ZONE_COLOR.mixed }} />{t("zoning.mixed")}</span>
        <span><i style={{ background: ZONE_COLOR.commercial }} />{t("zoning.commercial")}</span>
        <span><i style={{ background: ZONE_COLOR["public-space"] }} />{t("zoning.public-space")}</span>
        <span><i style={{ background: "repeating-linear-gradient(45deg,#b0281f 0 3px,transparent 3px 7px)" }} />{t("f.risk")}</span>
      </div>
    </div>
  );
}

export function ParcelInfo({ p }: { p: Parcel }) {
  const t = useT();
  return (
    <dl className="kv">
      <dt>{t("f.cadastral")}</dt><dd className="num">{p.cadastralId}</dd>
      <dt>{t("f.municipality")}</dt><dd>{p.municipality}</dd>
      <dt>{t("f.posto")}</dt><dd>{p.postoAdministrativo}</dd>
      <dt>{t("f.suco")}</dt><dd>{p.suco}</dd>
      <dt>{t("f.area")}</dt><dd className="num">{p.areaM2.toLocaleString()} m²</dd>
      <dt>{t("f.zoning")}</dt><dd>{t(`zoning.${p.zoning}`)}</dd>
      <dt>{t("f.risk")}</dt><dd>{p.risk === "none" ? t("risk.none") : <span style={{ color: "var(--danger)" }}>{t(`risk.${p.risk}`)}</span>}</dd>
      <dt>{t("f.title")}</dt><dd>{t(`title.${p.titleStatus}`)}</dd>
    </dl>
  );
}

export function ParcelWarnings({ p }: { p: Parcel }) {
  const t = useT();
  return (
    <>
      {p.zoning === "public-space" && <div className="notice danger"><p>{t("warn.publicSpace")}</p></div>}
      {p.risk !== "none" && <div className="notice warn"><p>{t("warn.risk", { risk: t(`risk.${p.risk}`).toLowerCase() })}</p></div>}
      {p.titleStatus !== "titled" && <div className="notice info"><p>{t("warn.survey")}</p></div>}
    </>
  );
}
