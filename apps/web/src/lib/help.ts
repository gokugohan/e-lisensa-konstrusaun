/** The role manuals (served by the API from one Markdown file per role; the same source makes the PDF). */
export const HELP_ROLES = ['applicant', 'technician', 'head', 'director', 'body', 'legal-admin', 'system-admin', 'public'] as const
export type HelpRole = (typeof HELP_ROLES)[number]
export const helpPdfUrl = (role: string) => `/api/public/help/${role}.pdf`
/** Images in the manuals are written as img/<name>.png. */
export const helpImageUrl = (src: string) => (src.startsWith('img/') ? `/api/public/help/${src}` : src)
