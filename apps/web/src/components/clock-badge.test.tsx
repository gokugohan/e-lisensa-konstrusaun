import { screen } from '@testing-library/react'
import type { ClockState } from '@/lib/api'
import { renderPage } from '@/test/render'
import { urgency } from '@/lib/clock'
import { ClockBadge } from './clock-badge'

const clock = (p: Partial<ClockState>): ClockState => ({
  kind: 'COMPLETENESS_CHECK', article: 'DL 9/2022, art. 13.º(2)', owner: 'ADMINISTRATION', limit: 30, unit: 'WORKING_DAYS',
  used: 10, left: 20, due: '2026-12-30', paused: false, overdue: false, ratio: 1 / 3, ...p,
})

describe('urgency (same thresholds as the officer queue)', () => {
  it('is overdue past the limit', () => expect(urgency(clock({ left: -2, overdue: true }))).toBe('overdue'))
  it('is soon within 5 working days', () => expect(urgency(clock({ left: 5 }))).toBe('soon'))
  it('art13_3: a paused clock is never urgent', () => expect(urgency(clock({ left: -1, paused: true }))).toBe('paused'))
  it('is ok otherwise', () => expect(urgency(clock({ left: 6 }))).toBe('ok'))
})

describe('ClockBadge', () => {
  it('shows days left in Tetum', () => {
    renderPage(<ClockBadge clock={clock({ left: 20 })} />, { lang: 'tet' })
    expect(screen.getByText('Loron servisu 20 restu')).toBeInTheDocument()
  })
  it('shows overdue days as a positive number', () => {
    renderPage(<ClockBadge clock={clock({ left: -3, overdue: true })} />)
    expect(screen.getByText('3 days overdue')).toBeInTheDocument()
  })
})
