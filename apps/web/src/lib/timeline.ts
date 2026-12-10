import type { TFunction } from 'i18next'

/**
 * Some history entries carry codes in their note (a document kind, the regime, body codes, an opinion), recorded by
 * the server as data. Turn those codes into words in the reader's language; free text (reasons, conditions) is kept.
 */
export function timelineNote(eventKey: string, note: string | null | undefined, t: TFunction): string | null {
  if (!note) return null
  switch (eventKey) {
    case 'ev.documentUploaded':
      return t(`doc.${note}`)
    case 'ev.tacitOpinion':
      return t(`body.${note}`)
    case 'ev.archiveNotice':
      return t('rules.q6.daysN', { n: Number(note) })
    case 'ev.worksMonthsChanged':
      return t('works.monthsN', { n: Number(note) })
    case 'ev.submitted':
      return t(`regime.${note.toLowerCase()}`)
    case 'ev.consultationsSent':
      return note.split(', ').map((b) => t(`body.${b}`)).join(' · ')
    case 'ev.consultationAnswered': {
      // "<BODY>: <RESULT>" optionally followed by " - <free text>"
      const m = /^([A-Z_]+): ([A-Z]+)(?: - ([\s\S]*))?$/.exec(note)
      if (!m) return note
      return `${t(`body.${m[1]}`)}: ${t(`opinion.${m[2]}`)}${m[3] ? ` — ${m[3]}` : ''}`
    }
    default:
      return note
  }
}
