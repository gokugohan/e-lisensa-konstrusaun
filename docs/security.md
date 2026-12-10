# Security baseline (ADR 0034)

Standard: **OWASP Top 10 (2021)** and **OWASP API Security Top 10 (2023)**, checked against **OWASP ASVS 4.0 level 2** where it applies.
Every control below has a test; "Residual risks" lists what is *not* done yet. Do not call the system "secure" without that list.

## Controls in place

| OWASP | Control | Where | Proof |
|---|---|---|---|
| A01 Broken access control | Every action checked on the server by role and ownership; URL rules plus service checks; public endpoints read-only and name-free | `SecurityConfig`, every `*Service` | `AccessRulesIT`, per-module ITs, `AdminIT` |
| A01 | CSRF: double-submit cookie (`XSRF-TOKEN` + header) on every state change | `SecurityConfig` | all web/e2e flows |
| A01 | Document store never public: files only through the API, which checks access; S3 port needs a key; ports without a login closed; development ports on 127.0.0.1 only | `infra/docker-compose.yml`, `S3DocumentStore` | `DocumentsIT` (no key: 403; internal ports unreachable) |
| A02 Cryptographic failures | Passwords never handled by e-Lisensa (Keycloak); one-time passwords shown once, never stored or logged; PDFs fingerprinted (SHA-256) | `AdminService`, `issued_document` | `AdminIT`, `LicenceDocumentIT` |
| A03 Injection (SQL) | Bound parameters / JPA only; the two concatenations join constants (reviewed); `%`/`_` escaped in LIKE | all repositories, `AdminService.audit` | `SqlInjectionGuardTest` (fails the build on new concatenated SQL), `SecurityIT` (payloads on public and admin inputs) |
| A03 Injection (XSS) | React escapes all output; no `dangerouslySetInnerHTML`; the help Markdown renderer builds elements only; links only `/` or `https://`; uploads served `nosniff`, SVG refused | `markdown.tsx`, controllers | `SecurityIT`, help tests |
| A04 Insecure design | Legal rules and deadlines enforced in BPMN / services, never in the browser; privacy by design (initials only in public, no names in URLs or logs, searches as POST bodies) | ADRs 0001–0033 | module ITs, `PublicStatsIT` |
| A05 Security misconfiguration | Errors expose translation keys only (no messages, stack traces, class names, SQL); actuator: health only; security headers (below) | `ApiErrors`, `application.yml`, `SecurityConfig` | `ApiErrorsTest`, `SecurityIT` |
| A06 Vulnerable components | Images pinned by digest; `npm audit`: 0 known vulnerabilities (20 Nov 2026) | `infra/docker-compose.yml`, `package-lock.json` | `npm audit` |
| A07 Identification & authentication | Keycloak (OIDC, PKCE), brute-force protection, issuer validated on ID tokens, logout ends the Keycloak session, temporary passwords forced to change, disabled accounts signed out at once | Keycloak realm, `SecurityConfig`, `KeycloakDirectory` | `IdTokenValidatorTest`, e2e logout and admin journeys |
| A07 | Session cookie `HttpOnly`, `SameSite=Lax`, `Secure` in production | `application.yml` | e2e (login still works), notice test (only two cookies) |
| A08 Software & data integrity | Uploads: type by content, size limit, ClamAV, images re-encoded (EXIF and payloads dropped); issued PDFs immutable with hash | `DocumentService`, `InspectorService`, `BrandingService` | document / inspector / admin ITs |
| A09 Logging & monitoring | Audit trails for cases, enforcement, settings and administration, one searchable log; unexpected errors logged server-side; no personal data in logs | `audit_event`, `enforcement_event`, `admin_event`, `ApiErrors` | `AdminIT` |
| A10 SSRF | The API calls only fixed, configured hosts (Keycloak, the S3 store, ClamAV); no user-supplied URLs | configuration | review |
| API4 Resource consumption | Rate limit on `/api/public/**` (120 / minute / address, 429 + Retry-After); upload size limits | `PublicRateLimit` | `SecurityIT` |

**Headers.** API: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Content-Security-Policy: frame-ancestors 'none'; base-uri 'none'; form-action 'self'`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy` (no camera, microphone, location, payment, USB), HSTS over HTTPS.
Web app (built, `vite preview`; the production web server must send the same):

```
Content-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self'; connect-src 'self'; worker-src 'self'; manifest-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'
X-Content-Type-Options: nosniff
Referrer-Policy: strict-origin-when-cross-origin
Permissions-Policy: camera=(self), geolocation=(self), microphone=(), payment=(), usb=()
X-Frame-Options: DENY
```

Checked in a real browser: no CSP violations on the public pages or the login (20 Nov 2026).

## Residual risks (before go-live)

1. **Development secrets are in the repository** (Keycloak admin password, client secrets). Production: `KEYCLOAK_CLIENT_SECRET`, `KEYCLOAK_ADMIN_CLIENT_SECRET`, database and document-store credentials from a secret store; Keycloak in production mode (not `start-dev`), its admin console not public.
2. **TLS** is not configured locally. Production: HTTPS everywhere, `SESSION_COOKIE_SECURE=true`, HSTS effective, TLS between services.
3. **Java dependency scanning** not yet automated (OWASP Dependency-Check needs an NVD API key): add it to CI with a fail threshold.
4. **No penetration test / DAST** yet: run OWASP ZAP against a staging copy, then an independent test before go-live.
5. **No second factor** for staff. Keycloak supports OTP: recommended as required for `system-admin`, `legal-admin`, `head-of-service` and `director-general` (MOP to decide).
6. **Rate limit is per instance and in memory**; with several instances, enforce it at the gateway; set `server.forward-headers-strategy` only behind a trusted proxy.
7. **Audit trail integrity** relies on database permissions: production should give the application role no `update` / `delete` on audit tables and back them up to write-once storage.
8. **Backups, encryption at rest, monitoring and alerting** belong to the hosting setup (not built yet).
9. `style-src 'unsafe-inline'` is needed by the UI library's inline styles; scripts stay `'self'` only.
10. No data protection law in Timor-Leste yet: the system follows data minimisation by design; a privacy impact assessment is recommended with MOP.
