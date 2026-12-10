import QRCode from "qrcode";
import { useEffect, useState } from "react";
import { formatDate } from "../domain/calendar";
import { money } from "../domain/rules";
import { useStore } from "../domain/store";
import { translate, useT } from "../i18n";

function useQR(text: string) {
  const [url, setUrl] = useState("");
  useEffect(() => {
    QRCode.toDataURL(text, { margin: 1, width: 256, errorCorrectionLevel: "M" }).then(setUrl).catch(() => setUrl(""));
  }, [text]);
  return url;
}

/** Label in Tetum with Portuguese underneath: official documents use both official languages. */
function L({ tet, pt }: { tet: string; pt: string }) {
  return <>{tet} <span className="bi">/ {pt}</span></>;
}

export default function LicenceDoc({ id, doc }: { id: string; doc: "licence" | "notice" | "use" }) {
  const t = useT();
  const s = useStore();
  const app = s.apps.find((a) => a.id === id);
  const number = doc === "use" ? app?.useLicence?.number : app?.licence?.number;
  const qr = useQR(`ELISENSA-VERIFY:${number ?? ""}:${app?.parcel.cadastralId ?? ""}`);
  if (!app || !number) return <p>—</p>;

  const owner = app.parties.find((p) => p.role === "owner");
  const director = app.parties.find((p) => p.role === "technical-director");
  const designer = app.parties.find((p) => p.role === "designer");
  const contractor = app.parties.find((p) => p.role === "contractor");
  const tp = (k: string) => ({ tet: translate("tet", k), pt: translate("pt", k) });
  const work = tp(`work.${app.work.type}`);
  const use = tp(`use.${app.work.use}`);
  const date = (iso?: string) => formatDate(iso, "pt");

  return (
    <>
      <div className="row">
        <button className="btn sm ghost" onClick={() => s.go(s.role === "officer" ? { name: "review", id } : { name: "case", id })}>← {app.id}</button>
        <span className="spacer" />
        <span className="small muted">{t("doc.print")}</span>
      </div>

      {doc === "notice" ? (
        <article className="paper notice-a3 specimen" aria-label="Aviso">
          <div className="band" />
          <div className="hdr">
            <div className="stack" style={{ gap: 6 }}>
              <span className="watermark">Protótipu · Protótipo · Demo</span>
              <div className="giant">AVIZU OBRA<br /><span style={{ fontSize: "1.3rem", color: "#555" }}>AVISO DE OBRA LICENCIADA</span></div>
            </div>
            {qr && <img className="qr" src={qr} alt={`QR ${number}`} />}
          </div>
          <dl className="kv" style={{ fontSize: "1.05rem" }}>
            <dt><L tet="Lisensa" pt="Alvará" /></dt><dd className="num">{number} · {date(app.licence?.issuedAt)}</dd>
            <dt><L tet="Obra" pt="Obra" /></dt><dd>{work.tet} / {work.pt} — {use.tet} / {use.pt}, {app.work.floors} andar/pisos, {app.work.grossAreaM2} m²</dd>
            <dt><L tet="Fatin" pt="Local" /></dt><dd>{app.parcel.suco}, {app.parcel.postoAdministrativo}, {app.parcel.municipality} · {app.parcel.cadastralId}</dd>
            <dt><L tet="Titulár" pt="Titular" /></dt><dd>{owner?.name}</dd>
            <dt><L tet="Diretór téknika" pt="Diretor técnico" /></dt><dd>{director ? `${director.name} (${director.registrationNo})` : "—"}</dd>
            <dt><L tet="Empreiteiru" pt="Empreiteiro" /></dt><dd>{contractor ? `${contractor.name} (${contractor.registrationNo})` : "—"}</dd>
            <dt><L tet="Prazu obra" pt="Prazo da obra" /></dt><dd className="num">{date(app.licence?.issuedAt)} → {date(app.licence?.worksUntil)}</dd>
          </dl>
          <p style={{ fontSize: ".85rem", color: "#444" }}>
            Avizu ne'e tenke tau iha fatin obra ne'ebé públiku bele haree, iha loron servisu 10 depois emisaun lisensa (DL 9/2022, art. 27.º). Eskaneia kódigu QR atu verifika. / Este aviso deve estar afixado no local, visível do espaço público, no prazo de 10 dias úteis após a emissão do alvará (DL 9/2022, art. 27.º). Leia o código QR para verificar.
          </p>
        </article>
      ) : (
        <article className="paper specimen" aria-label="Licence">
          <div className="band" />
          <div className="hdr">
            <div className="stack" style={{ gap: 6 }}>
              <span className="watermark">Protótipu · Protótipo · Demo — dokumentu la válidu / documento sem validade</span>
              <span style={{ fontSize: ".85rem", color: "#555" }}>e-Lisensa · Entidade lisensiadora: MOP (DL 50/2023) — modelu protótipu / modelo de protótipo</span>
              <h1 style={{ fontSize: "1.7rem" }}>
                {doc === "use" ? <>LISENSA UTILIZASAUN<br /><span style={{ fontSize: "1.1rem", color: "#555" }}>LICENÇA DE UTILIZAÇÃO</span></> : <>LISENSA KONSTRUSAUN<br /><span style={{ fontSize: "1.1rem", color: "#555" }}>ALVARÁ DE LICENÇA DE CONSTRUÇÃO</span></>}
              </h1>
              <b className="num" style={{ fontSize: "1.2rem" }}>N.º {number}</b>
            </div>
            {qr && <img className="qr" src={qr} alt={`QR ${number}`} />}
          </div>
          <p style={{ fontSize: ".92rem" }}>
            {doc === "use"
              ? "Tuir artigu 38.º to'o 43.º Dekretu-Lei n.º 9/2022, ho vistoria favorável, emite lisensa utilizasaun ba edifísiu tuir mai. / Nos termos dos artigos 38.º a 43.º do Decreto-Lei n.º 9/2022, após vistoria favorável, é emitida a licença de utilização do edifício abaixo identificado."
              : "Tuir artigu 20.º no 26.º Dekretu-Lei n.º 9/2022, de 24 de fevereiro, emite lisensa ba obra tuir mai. / Nos termos dos artigos 20.º e 26.º do Decreto-Lei n.º 9/2022, de 24 de fevereiro, é emitido o alvará de licença para a obra abaixo identificada."}
          </p>
          <dl className="kv">
            <dt><L tet="Prosesu" pt="Processo" /></dt><dd className="num">{app.id}</dd>
            <dt><L tet="Titulár" pt="Titular" /></dt><dd>{owner?.name} · <span className="num">{owner?.idNumber}</span></dd>
            <dt><L tet="Terrenu" pt="Prédio" /></dt><dd>{app.parcel.cadastralId} · {app.parcel.suco}, {app.parcel.postoAdministrativo}, {app.parcel.municipality} · {app.parcel.areaM2} m²</dd>
            <dt><L tet="Obra" pt="Obra" /></dt><dd>{work.tet} / {work.pt}</dd>
            <dt><L tet="Utilizasaun" pt="Utilização" /></dt><dd>{use.tet} / {use.pt}</dd>
            <dt><L tet="Andar · área" pt="Pisos · área" /></dt><dd className="num">{app.work.floors} · {app.work.grossAreaM2} m²</dd>
            <dt><L tet="Kustu estimadu" pt="Custo estimado" /></dt><dd className="num">{money(app.work.costUSD)}</dd>
            <dt><L tet="Autór projetu" pt="Autor do projeto" /></dt><dd>{designer ? `${designer.name} (${designer.registrationNo})` : "—"}</dd>
            <dt><L tet="Diretór téknika" pt="Diretor técnico" /></dt><dd>{director ? `${director.name} (${director.registrationNo})` : "—"}</dd>
            {doc === "use" ? (
              <dt><L tet="Data emisaun" pt="Data de emissão" /></dt>
            ) : (
              <dt><L tet="Validade obra" pt="Prazo de execução" /></dt>
            )}
            <dd className="num">{doc === "use" ? date(app.useLicence?.issuedAt) : `${date(app.licence?.issuedAt)} → ${date(app.licence?.worksUntil)}`}</dd>
          </dl>
          {doc === "licence" && (
            <div style={{ fontSize: ".85rem" }}>
              <b><L tet="Kondisaun" pt="Condições" /></b>
              <ol style={{ margin: "6px 0 0", paddingLeft: 18 }}>
                {app.licence?.conditions.map((c) => <li key={c}>{c.startsWith("cond.") ? `${translate("tet", c)} / ${translate("pt", c)}` : c}</li>)}
                <li>Hahú obra iha loron 90; obra la bele para liu loron 30 (art. 30.º). / Início da obra em 90 dias; não pode estar parada mais de 30 dias (art. 30.º).</li>
                <li>Lisensa, projetu aprovadu no livru obra tenke iha fatin (art. 28.º). / O alvará, o projeto aprovado e o livro de obra devem estar no local (art. 28.º).</li>
              </ol>
            </div>
          )}
          <div className="sig">
            <div>
              <b>Diretór-Jerál / Diretor-Geral</b><br />
              Asinatura eletrónika (DL 12/2024) — simulasaun<br />
              <span className="num">SHA-256: 7f3a…c91e</span>
            </div>
            <div>
              Verifika / Verificar: e-Lisensa → “{translate("tet", "nav.verify")}”<br />
              <span className="num">{number}</span>
            </div>
          </div>
        </article>
      )}
    </>
  );
}
