import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import en from '@/locales/en.json'
import pt from '@/locales/pt.json'
import tet from '@/locales/tet.json'

export const LANGS = [
  { code: 'tet', label: 'Tetun' },
  { code: 'pt', label: 'Português' },
  { code: 'en', label: 'English' },
] as const
export type Lang = (typeof LANGS)[number]['code']

const KEY = 'elisensa.lang'
function saved(): Lang {
  try {
    const v = localStorage.getItem(KEY)
    if (v === 'tet' || v === 'pt' || v === 'en') return v
  } catch { /* storage unavailable */ }
  return 'tet' // Tetum first (Constitution, art. 13)
}

void i18n.use(initReactI18next).init({
  resources: { tet: { translation: tet }, pt: { translation: pt }, en: { translation: en } },
  lng: saved(),
  fallbackLng: ['pt', 'en'],
  interpolation: { escapeValue: false },
  returnNull: false,
})

i18n.on('languageChanged', (lng) => {
  document.documentElement.lang = lng
  try { localStorage.setItem(KEY, lng) } catch { /* storage unavailable */ }
})

export default i18n
