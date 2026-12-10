import { useCallback, useEffect, useState } from 'react'

/**
 * Light / dark theme (ADR 0020 defines both colour sets). Until the user chooses, the phone's setting is followed;
 * the choice is kept in this browser only (a per-user convenience, not data about the person).
 */
export type Theme = 'light' | 'dark'
const KEY = 'elisensa.theme'

function stored(): Theme | null {
  try {
    const v = localStorage.getItem(KEY)
    return v === 'light' || v === 'dark' ? v : null
  } catch { return null }
}

export const systemTheme = (): Theme =>
  typeof matchMedia === 'function' && matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'

export function currentTheme(): Theme { return stored() ?? systemTheme() }

export function applyTheme(t: Theme) {
  document.documentElement.classList.toggle('dark', t === 'dark')
  document.documentElement.style.colorScheme = t // native controls (date pickers, scrollbars) follow
}

/** Called once before the first paint, so a dark user does not see a white flash. */
export function initTheme() { applyTheme(currentTheme()) }

export function useTheme() {
  const [theme, setTheme] = useState<Theme>(currentTheme)
  useEffect(() => {
    if (stored() || typeof matchMedia !== 'function') return
    const mq = matchMedia('(prefers-color-scheme: dark)')
    const on = () => { const t = systemTheme(); applyTheme(t); setTheme(t) }
    mq.addEventListener('change', on)
    return () => mq.removeEventListener('change', on)
  }, [])
  const toggle = useCallback(() => {
    const next: Theme = theme === 'dark' ? 'light' : 'dark'
    try { localStorage.setItem(KEY, next) } catch { /* private window: applies for this visit only */ }
    applyTheme(next)
    setTheme(next)
  }, [theme])
  return { theme, toggle }
}
