import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '@/lib/api'

/**
 * The name, organisation line, support contacts and logo set in General settings (ADR 0031). Until the system
 * administrator uploads one, the default logo shipped with the web app is used.
 */
export function useBranding() {
  const { t } = useTranslation()
  const q = useQuery({ queryKey: ['branding'], queryFn: () => api.branding(), staleTime: 5 * 60_000, retry: 1 })
  const b = q.data
  return {
    appName: b?.appName ?? 'e-Lisensa',
    orgLine: b?.orgLine || t('app.org'),
    supportEmail: b?.supportEmail,
    supportPhone: b?.supportPhone,
    customLogo: !!b?.customLogo,
    logoUrl: b?.customLogo ? `/api/public/branding/logo?v=${b.logoVersion}` : '/logo.png',
  }
}

/** Keeps the browser tab's icon in step with the configured logo. */
export function useBrandingFavicon() {
  const { logoUrl, customLogo } = useBranding()
  useEffect(() => {
    const link = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
    if (link) link.href = customLogo ? logoUrl : '/favicon.png'
  }, [logoUrl, customLogo])
}
