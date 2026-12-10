# e-Lisensa web

React 19 · TypeScript · Vite · Tailwind v4 · shadcn/ui (new-york, neutral) · TanStack Query · react-hook-form + zod · i18next (tet / pt / en).

```bash
npm install
npm run dev        # http://localhost:5173, proxies /api to the API on :8080
npm test           # vitest + Testing Library
npm run typecheck && npm run lint && npm run build
```

- `src/components/ui/` holds shadcn components, copied by hand (the shadcn registry was unreachable when scaffolding). You can now add more with `npx shadcn@latest add <name>`; the theme tokens are in `src/index.css`.
- Text comes only from `src/locales/{tet,pt,en}.json`. Add every key in all three files; Tetum strings need native-speaker review.
- API shapes in `src/lib/api.ts` mirror `services/api` `ApplicationDtos` and `ClockState`. Errors from the API are translation keys (`err.*`).
- Officer queue refreshes every 60 s (ADR 0005); no websockets.
