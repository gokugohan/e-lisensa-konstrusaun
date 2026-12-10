import type { BuildingUse, Doc, Parcel, Regime, WorkType } from "./types";

export interface EligibilityInput {
  publicEntity: boolean;
  workType: WorkType | "maintenance" | "interior";
  urban: boolean;
  traditionalSingleFamily: boolean;
  floors: number;
  areaM2: number;
  costUSD: number;
  externalInfra: boolean;
  envRisk: boolean;
  riskZone: boolean;
}

export type EligibilityOutcome = "exempt" | "public-opinion" | "simplified" | "full" | "not-allowed";

export interface EligibilityResult {
  outcome: EligibilityOutcome;
  /** Translation keys with the reasons, each tied to an article. */
  reasons: string[];
  /** Simplified-regime conditions with pass/fail, art. 11. */
  checks: { key: string; ok: boolean }[];
}

/** DL 9/2022 arts. 4, 6, 7 and 11. */
export function checkEligibility(i: EligibilityInput): EligibilityResult {
  const checks = [
    { key: "chk.cost", ok: i.costUSD < 25000 },
    { key: "chk.infra", ok: !i.externalInfra },
    { key: "chk.floors", ok: i.floors <= 1 },
    { key: "chk.env", ok: !i.envRisk && !i.riskZone },
    { key: "chk.area", ok: i.areaM2 <= 100 },
  ];

  if (i.riskZone && i.workType !== "maintenance" && i.workType !== "interior" && i.workType !== "demolition") {
    return { outcome: "not-allowed", reasons: ["why.riskZone"], checks };
  }
  if (i.publicEntity) return { outcome: "public-opinion", reasons: ["why.public"], checks };
  if (i.workType === "maintenance" || i.workType === "interior") {
    return { outcome: "exempt", reasons: ["why.minor"], checks };
  }
  if (!i.urban && i.traditionalSingleFamily && i.workType === "new") {
    return { outcome: "exempt", reasons: ["why.traditional"], checks };
  }
  if (checks.every((c) => c.ok)) return { outcome: "simplified", reasons: ["why.simplified"], checks };
  return { outcome: "full", reasons: ["why.full"], checks };
}

/** Illustrative screening against DL 5/2011 categories. The authority (ANLA) classifies the project. */
export function envCategory(use: BuildingUse, areaM2: number, floors: number, parcel?: Parcel): "A" | "B" | "C" {
  if (use === "industrial" || areaM2 > 5000 || floors >= 8) return "A";
  if (((use === "commercial" || use === "mixed") && areaM2 > 1000) || floors >= 4 || (parcel && parcel.risk !== "none")) return "B";
  return "C";
}

/** Document checklist per DL 9/2022 arts. 10(2), 12, 17 and 38. */
export function documentChecklist(regime: Regime, workType: WorkType, env: "A" | "B" | "C", ownerIsApplicant: boolean, titleStatus: Parcel["titleStatus"]): Doc[] {
  const d = (key: string, stage: 1 | 2 | 3, required = true): Doc => ({ key, stage, required, status: "missing" });
  const list: Doc[] = [
    d(titleStatus === "titled" ? "doc.landCert" : "doc.landSurvey", 1),
    d("doc.cadastralPlan", 1),
    d("doc.idCard", 1),
  ];
  if (!ownerIsApplicant) list.push(d("doc.ownerAuth", 1));
  list.push(d("doc.prelimDrawings", 1), d("doc.description", 1), d("doc.costEstimate", 1), d("doc.designerDeclaration", 1));
  if (workType === "demolition") list.push(d("doc.demolitionPlan", 1));
  if (env !== "C") list.push(d("doc.envLicence", 1));

  if (regime === "full") {
    list.push(
      d("doc.architecture", 2),
      d("doc.structure", 2),
      d("doc.water", 2),
      d("doc.sewage", 2),
      d("doc.electrical", 2),
      d("doc.fire", 2),
      d("doc.site", 2),
      d("doc.directorDeclaration", 2),
    );
  } else {
    list.push(d("doc.structureSimple", 1), d("doc.directorDeclaration", 1));
  }
  return list;
}

/**
 * ILLUSTRATIVE fees. DL 9/2022 art. 29 leaves the fee schedule to a separate
 * Government diploma, which this prototype does not have. Replace with the official table.
 */
export function estimateFees(use: BuildingUse, areaM2: number, costUSD: number, regime: Regime) {
  const rate = use === "residential" ? 1.5 : use === "public" ? 0 : 3;
  const items = [
    { key: "fee.appraisal", amount: regime === "simplified" ? 10 : 25 },
    { key: "fee.licence", amount: Math.max(20, Math.round(areaM2 * rate)) },
    { key: "fee.inspection", amount: regime === "simplified" ? 15 : 40 },
  ];
  const guarantee = costUSD > 100000 ? Math.round(costUSD * 0.05) : 0; // art. 24
  return { items, guarantee };
}

export const money = (n: number) =>
  "US$ " + n.toLocaleString("en-US", { minimumFractionDigits: 0, maximumFractionDigits: 2 });
