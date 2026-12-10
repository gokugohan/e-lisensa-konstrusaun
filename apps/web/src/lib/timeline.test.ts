import i18n from '@/lib/i18n'
import { timelineNote } from './timeline'

describe('timelineNote', () => {
  const t = i18n.getFixedT('en')

  it('translates the codes the server records as notes', () => {
    expect(timelineNote('ev.documentUploaded', 'landCert', t)).toBe('Certificate of rights to the land')
    expect(timelineNote('ev.submitted', 'FULL', t)).toBe('Full — preliminary and technical designs')
    expect(timelineNote('ev.worksMonthsChanged', '18', t)).toBe('18 months')
    expect(timelineNote('ev.consultationsSent', 'ANLA, FIRE', t)).toBe('ANLA — environmental licensing · Fire service — fire safety')
    expect(timelineNote('ev.consultationAnswered', 'EDTL: CONDITIONAL - Keep 2 m from the line', t))
      .toBe('EDTL — electricity: Favourable with conditions — Keep 2 m from the line')
  })

  it('keeps free text as written, and nothing stays nothing', () => {
    expect(timelineNote('ev.itemsRequested', 'Planta em falta', t)).toBe('Planta em falta')
    expect(timelineNote('ev.created', null, t)).toBeNull()
  })
})
