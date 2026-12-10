import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { addWorkingDays, toISO } from "./calendar";
import { seedApplications, seedEnforcement } from "./seed";
import type { Application, EnforcementCase, Lang, Role } from "./types";

// All data lives in this browser (localStorage) so the prototype runs with no server.
// In the MVP this module is replaced by API calls to the Spring Boot backend.

export type View =
  | { name: "home" }
  | { name: "check" }
  | { name: "apply"; id?: string }
  | { name: "my-applications" }
  | { name: "case"; id: string }
  | { name: "licence"; id: string; doc: "licence" | "notice" | "use" }
  | { name: "verify"; q?: string }
  | { name: "queue" }
  | { name: "review"; id: string }
  | { name: "enforcement" };

interface State {
  lang: Lang;
  role: Role;
  today: string;
  apps: Application[];
  enforcement: import("./types").EnforcementCase[];
}

const KEY = "elisensa-demo-v1";

function initial(): State {
  try {
    const raw = localStorage.getItem(KEY);
    if (raw) return JSON.parse(raw) as State;
  } catch {
    /* storage unavailable: start fresh */
  }
  const today = toISO(new Date());
  return { lang: "tet", role: "citizen", today, apps: seedApplications(today), enforcement: seedEnforcement(today) };
}

interface Ctx extends State {
  view: View;
  go: (v: View) => void;
  setLang: (l: Lang) => void;
  setRole: (r: Role) => void;
  update: (id: string, fn: (a: Application) => Application) => void;
  add: (a: Application) => void;
  updateCase: (id: string, fn: (c: EnforcementCase) => EnforcementCase) => void;
  advance: (workingDays: number) => void;
  reset: () => void;
  toast: string | null;
  notify: (msg: string) => void;
}

const StoreCtx = createContext<Ctx | null>(null);

const viewToHash = (v: View) => {
  if ("id" in v && v.id) return `${v.name}-${v.id.toLowerCase()}`;
  return v.name;
};

function hashToView(h: string, apps: Application[]): View {
  const s = h.replace(/^#/, "");
  if (!s) return { name: "home" };
  const simple = ["home", "check", "apply", "my-applications", "verify", "queue", "enforcement"] as const;
  if ((simple as readonly string[]).includes(s)) return { name: s } as View;
  const m = s.match(/^(case|review|apply)-(lc-\d{4}-\d{4})$/);
  if (m) {
    const app = apps.find((a) => a.id.toLowerCase() === m[2]);
    if (app) return { name: m[1] as "case" | "review" | "apply", id: app.id } as View;
  }
  return { name: "home" };
}

export function StoreProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>(initial);
  const [view, setView] = useState<View>(() => hashToView(location.hash, state.apps));
  const [toast, setToast] = useState<string | null>(null);

  useEffect(() => {
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
    } catch {
      /* ignore */
    }
    document.documentElement.lang = state.lang === "tet" ? "tet" : state.lang;
  }, [state]);

  useEffect(() => {
    const onHash = () => setView(hashToView(location.hash, state.apps));
    window.addEventListener("hashchange", onHash);
    return () => window.removeEventListener("hashchange", onHash);
  }, [state.apps]);

  const go = useCallback((v: View) => {
    setView(v);
    const h = viewToHash(v);
    if (location.hash.replace("#", "") !== h) history.replaceState(null, "", `#${h}`);
    window.scrollTo({ top: 0 });
  }, []);

  const notify = useCallback((msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast(null), 3200);
  }, []);

  const value = useMemo<Ctx>(
    () => ({
      ...state,
      view,
      go,
      toast,
      notify,
      setLang: (lang) => setState((s) => ({ ...s, lang })),
      setRole: (role) => {
        setState((s) => ({ ...s, role }));
        go(role === "officer" ? { name: "queue" } : { name: "home" });
      },
      update: (id, fn) => setState((s) => ({ ...s, apps: s.apps.map((a) => (a.id === id ? fn(a) : a)) })),
      add: (a) => setState((s) => ({ ...s, apps: [a, ...s.apps.filter((x) => x.id !== a.id)] })),
      updateCase: (id, fn) => setState((s) => ({ ...s, enforcement: s.enforcement.map((c) => (c.id === id ? fn(c) : c)) })),
      advance: (n) => setState((s) => ({ ...s, today: addWorkingDays(s.today, n) })),
      reset: () => {
        const today = toISO(new Date());
        setState((s) => ({ lang: s.lang, role: s.role, today, apps: seedApplications(today), enforcement: seedEnforcement(today) }));
        go(state.role === "officer" ? { name: "queue" } : { name: "home" });
      },
    }),
    [state, view, go, toast, notify],
  );

  return <StoreCtx.Provider value={value}>{children}</StoreCtx.Provider>;
}

export function useStore() {
  const c = useContext(StoreCtx);
  if (!c) throw new Error("StoreProvider missing");
  return c;
}

export function nextApplicationId(apps: Application[], today: string) {
  const year = today.slice(0, 4);
  const max = apps.reduce((m, a) => Math.max(m, Number(a.id.split("-").pop())), 0);
  return `LC-${year}-${String(max + 1).padStart(4, "0")}`;
}
