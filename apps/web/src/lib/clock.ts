import type { ClockState } from '@/lib/api'

export type Urgency = 'overdue' | 'soon' | 'paused' | 'ok'

/** Red when overdue, amber within 5 working days: the same thresholds as the officer queue. */
export function urgency(c: ClockState): Urgency {
  if (c.paused) return 'paused'
  if (c.overdue || c.left < 0) return 'overdue'
  if (c.left <= 5) return 'soon'
  return 'ok'
}
