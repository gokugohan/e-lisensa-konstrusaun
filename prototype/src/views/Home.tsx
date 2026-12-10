import { useStore } from "../domain/store";
import { useT } from "../i18n";

export default function Home() {
  const t = useT();
  const { go, apps } = useStore();
  const mine = apps.filter((a) => a.applicantName === "Ana Maria Ximenes");
  const needsMe = mine.filter((a) => ["WAITING_APPLICANT", "PRELIM_APPROVED", "LICENCE_APPROVED", "DRAFT"].includes(a.status));

  return (
    <>
      <section className="hero">
        <div className="stack">
          <span className="eyebrow">DL 9/2022 · MOP</span>
          <h1>{t("home.title")}</h1>
          <p className="lead">{t("home.lead")}</p>
          <div className="actions">
            <button className="btn primary" onClick={() => go({ name: "apply" })}>{t("home.start")}</button>
            <button className="btn" onClick={() => go({ name: "check" })}>{t("home.checkFirst")}</button>
          </div>
        </div>
        <div className="card">
          <div className="card-h">
            <h2>{t("nav.mine")}</h2>
            <span className="muted small">{t("home.myApps", { n: mine.length })}</span>
          </div>
          {needsMe.length > 0 && (
            <div className="notice warn">
              <b>{t("mine.needsYou")}: {needsMe.length}</b>
              {needsMe.map((a) => (
                <p key={a.id} className="small">{a.id} · {t(`status.${a.status}`)}</p>
              ))}
            </div>
          )}
          <button className="btn" onClick={() => go({ name: "my-applications" })}>{t("btn.open")}</button>
        </div>
      </section>

      <section className="grid3">
        <div className="card">
          <h2>{t("home.who.title")}</h2>
          <ul className="stack small" style={{ margin: 0, paddingLeft: 18 }}>
            <li>{t("home.who.1")}</li>
            <li>{t("home.who.2")}</li>
            <li>{t("home.who.3")}</li>
          </ul>
          <span className="tag">art. 4.º</span>
        </div>
        <div className="card">
          <h2>{t("home.simple.title")}</h2>
          <p className="small">{t("home.simple.body")}</p>
          <span className="tag">art. 11.º</span>
        </div>
        <div className="card">
          <h2>{t("home.exempt.title")}</h2>
          <ul className="stack small" style={{ margin: 0, paddingLeft: 18 }}>
            <li>{t("home.exempt.1")}</li>
            <li>{t("home.exempt.2")}</li>
          </ul>
          <span className="tag">art. 6.º</span>
        </div>
      </section>

      <section className="grid2">
        <div className="card">
          <h2>{t("home.steps.title")}</h2>
          <ol className="flow">
            {[1, 2, 3, 4, 5, 6].map((i) => (
              <li key={i}>
                <span>
                  <b>{t(["stage.submit", "stage.check", "stage.tech", "stage.licence", "stage.works", "stage.use"][i - 1])}</b>
                  <span className="muted">{t(`home.step.${i}`)}</span>
                </span>
              </li>
            ))}
          </ol>
          <div className="notice info"><p className="small">{t("home.deadlines")}</p></div>
        </div>
        <div className="card">
          <h2>{t("home.help.title")}</h2>
          <p>{t("home.help.body")}</p>
          <div className="row">
            <span className="tag">Díli</span><span className="tag">Baucau</span><span className="tag">Aileu</span><span className="tag">Manufahi</span><span className="tag">RAEOA</span>
          </div>
          <hr style={{ border: 0, borderTop: "1px solid var(--line)", width: "100%" }} />
          <h3>{t("nav.verify")}</h3>
          <p className="small muted">{t("verify.lead")}</p>
          <button className="btn" onClick={() => go({ name: "verify" })}>{t("nav.verify")}</button>
        </div>
      </section>
    </>
  );
}
