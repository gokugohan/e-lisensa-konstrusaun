import { useState } from "react";
import { formatDate } from "./domain/calendar";
import { useStore, type View } from "./domain/store";
import type { Lang } from "./domain/types";
import { useT } from "./i18n";
import Apply from "./views/Apply";
import CaseView from "./views/CaseView";
import Eligibility from "./views/Eligibility";
import Home from "./views/Home";
import LicenceDoc from "./views/LicenceDoc";
import MyApplications from "./views/MyApplications";
import Verify from "./views/Verify";
import Enforcement from "./views/officer/Enforcement";
import Queue from "./views/officer/Queue";
import Review from "./views/officer/Review";

function Logo() {
  // A roof over a document: building + licence.
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="#fff" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M3 11 12 4l9 7" />
      <path d="M6 10v9h12v-9" />
      <path d="M9.5 14.5h5M9.5 17h3.5" stroke="#e2a940" />
    </svg>
  );
}

const LANGS: { id: Lang; label: string }[] = [
  { id: "tet", label: "Tetun" },
  { id: "pt", label: "PT" },
  { id: "en", label: "EN" },
];

export default function App() {
  const s = useStore();
  const t = useT();
  const v = s.view;
  const [demoOpen, setDemoOpen] = useState(() => window.innerWidth > 760);

  const citizenNav: { label: string; view: View; match: string[] }[] = [
    { label: t("nav.home"), view: { name: "home" }, match: ["home"] },
    { label: t("nav.check"), view: { name: "check" }, match: ["check"] },
    { label: t("nav.mine"), view: { name: "my-applications" }, match: ["my-applications", "case", "apply"] },
    { label: t("nav.verify"), view: { name: "verify" }, match: ["verify"] },
  ];
  const officerNav: typeof citizenNav = [
    { label: t("nav.queue"), view: { name: "queue" }, match: ["queue", "review"] },
    { label: t("nav.enforcement"), view: { name: "enforcement" }, match: ["enforcement"] },
    { label: t("nav.verify"), view: { name: "verify" }, match: ["verify"] },
  ];
  const nav = s.role === "officer" ? officerNav : citizenNav;

  let body;
  switch (v.name) {
    case "home": body = <Home />; break;
    case "check": body = <Eligibility />; break;
    case "apply": body = <Apply id={v.id} />; break;
    case "my-applications": body = <MyApplications />; break;
    case "case": body = <CaseView id={v.id} />; break;
    case "licence": body = <LicenceDoc id={v.id} doc={v.doc} />; break;
    case "verify": body = <Verify q={v.q} />; break;
    case "queue": body = <Queue />; break;
    case "review": body = <Review id={v.id} />; break;
    case "enforcement": body = <Enforcement />; break;
  }

  return (
    <>
      <div className="proto">{t("proto.banner")}</div>
      <header className="top">
        <div className="top-inner">
          <button className="brand" onClick={() => s.go(s.role === "officer" ? { name: "queue" } : { name: "home" })}>
            <span className="brand-mark"><Logo /></span>
            <span>
              <b>{t("app.name")}</b>
              <span>{s.role === "officer" ? t("role.officer") : t("app.tagline")}</span>
            </span>
          </button>
          <nav className="main" aria-label="Main">
            {nav.map((n) => (
              <button key={n.label} aria-current={n.match.includes(v.name) ? "page" : undefined} onClick={() => s.go(n.view)}>
                {n.label}
              </button>
            ))}
          </nav>
          <div className="lang" role="group" aria-label="Language">
            {LANGS.map((l) => (
              <button key={l.id} aria-pressed={s.lang === l.id} onClick={() => s.setLang(l.id)}>{l.label}</button>
            ))}
          </div>
        </div>
      </header>

      <main>{body}</main>

      <footer className="foot">
        <div>
          <span>{t("footer.basis")}</span>
          <span>{t("footer.proto")}</span>
        </div>
      </footer>

      {demoOpen ? (
        <div className="demo" role="region" aria-label={t("demo.title")}>
          <button className="ghosty" onClick={() => setDemoOpen(false)} aria-label={t("btn.close")}>▾</button>
          <b>{t("demo.title")}</b>
          <div className="seg">
            <button aria-pressed={s.role === "citizen"} onClick={() => s.setRole("citizen")}>{t("role.citizen")}</button>
            <button aria-pressed={s.role === "officer"} onClick={() => s.setRole("officer")}>{t("role.officer")}</button>
          </div>
          <span className="date" title={t("demo.today")}>{formatDate(s.today, s.lang)}</span>
          <button onClick={() => s.advance(1)}>{t("demo.adv1")}</button>
          <button onClick={() => s.advance(10)}>{t("demo.adv10")}</button>
          <button onClick={s.reset}>{t("demo.reset")}</button>
        </div>
      ) : (
        <button className="demo demo-pill" onClick={() => setDemoOpen(true)}>▴ {t("demo.title")} · {s.role === "officer" ? t("role.officer") : t("role.citizen")}</button>
      )}

      {s.toast && <div className="toast" role="status">{s.toast}</div>}
    </>
  );
}
