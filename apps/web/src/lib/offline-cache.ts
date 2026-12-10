import { ApiError } from '@/lib/api'

/**
 * The last good answer of a few read-only calls (who I am, the agenda, the checklist), used only when the phone has no
 * network, so the inspector can still open a visit report on site (ADR 0022). The agenda holds references and cadastral
 * numbers, never names (rule 6). Cleared when the user logs out.
 */
const PREFIX = 'elisensa.cache.'

export async function withCache<T>(key: string, load: () => Promise<T>): Promise<T> {
  try {
    const value = await load()
    try { localStorage.setItem(PREFIX + key, JSON.stringify(value)) } catch { /* storage full or blocked: carry on */ }
    return value
  } catch (e) {
    if (e instanceof ApiError && e.status === 0) {
      try {
        const saved = localStorage.getItem(PREFIX + key)
        if (saved !== null) return JSON.parse(saved) as T
      } catch { /* unreadable: fall through */ }
    }
    throw e
  }
}

export function clearOfflineCache() {
  try {
    Object.keys(localStorage).filter((k) => k.startsWith(PREFIX)).forEach((k) => localStorage.removeItem(k))
  } catch { /* ignore */ }
}
