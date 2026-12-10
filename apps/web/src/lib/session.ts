import { useQuery } from '@tanstack/react-query'
import { api, ApiError, type Me } from '@/lib/api'
import { clearOfflineCache, withCache } from '@/lib/offline-cache'
import { clearOutbox } from '@/lib/outbox'

/** The server session as the browser may display it. Authorisation itself is always re-checked server-side. */
export function useSession() {
  const q = useQuery<Me | null>({
    queryKey: ['me'],
    queryFn: async () => {
      try {
        const me = await withCache('me', () => api.me()) // offline: the last known session, so the inspector's screens open
        if (me === null) clearOfflineCache()
        return me
      } catch (e) {
        if (e instanceof ApiError && e.status === 401) { clearOfflineCache(); return null }
        throw e
      }
    },
    retry: false,
    staleTime: 60_000,
    networkMode: 'always', // offline: the last known session (see withCache)
  })
  const me = q.data ?? null
  return {
    loading: q.isLoading,
    me,
    isApplicant: !!me?.roles.includes('applicant'),
    isTechnician: !!me?.roles.includes('mop-technician'),
    /** Signs licence decisions (art. 20). */
    isDirector: !!me?.roles.includes('director-general'),
    /** An officer of an external body (art. 15), from a realm role body-*. */
    isBody: !!me?.roles.some((r) => r.startsWith('body-')),
    /** Changes the legal settings (ADR 0016). */
    isLegalAdmin: !!me?.roles.includes('legal-admin'),
    /** Confirms stop orders (Law 1/2025 art. 5(3)). */
    isHeadOfService: !!me?.roles.includes('head-of-service'),
    /** Users and roles, holidays, audit log, status (ADR 0028). */
    isSystemAdmin: !!me?.roles.includes('system-admin'),
  }
}

/** Starts the Keycloak login (full-page navigation through the API). */
export function login() {
  window.location.assign('/oauth2/authorization/keycloak')
}

export async function logout() {
  const ended = await api.logout()
  clearOfflineCache()
  await clearOutbox().catch(() => undefined) // the shell asked first if anything was waiting
  // Also end the Keycloak session; otherwise the next login would pass without asking for a password.
  const url = ended?.logoutUrl
  window.location.assign(url && /^https?:\/\//.test(url) ? url : '/')
}
