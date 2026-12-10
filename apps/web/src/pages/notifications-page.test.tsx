import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi, renderPage } from '@/test/render'
import { NotificationsPage } from './notifications-page'

afterEach(() => vi.unstubAllGlobals())

const me = { subject: 's', displayName: 'Tina Demo', roles: ['mop-technician'] }

describe('NotificationsPage (rule 2: alerts at 75%, 90%, overdue)', () => {
  it('shows a deadline alert in words, and marks it read when opened', async () => {
    const calls = mockApi({
      'GET /me': me,
      'GET /notifications': [{ id: 'n1', messageKey: 'notif.deadline90', applicationId: 'a1', createdAt: '2026-11-19T00:00:00Z',
        read: false, params: { ref: 'LC-2026-0001', kind: 'COMPLETENESS_CHECK', due: '2026-12-15' } }],
      'POST /notifications/n1/read': {},
    })
    renderPage(<NotificationsPage />)
    expect(await screen.findByText('LC-2026-0001: Completeness check — 90% of the time used. Due 15 Dec 2026.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Mark as read' }))
    expect(calls.some((c) => c.key === 'POST /notifications/n1/read')).toBe(true)
  })

  it('says so when there is nothing', async () => {
    mockApi({ 'GET /me': me, 'GET /notifications': [] })
    renderPage(<NotificationsPage />)
    expect(await screen.findByText('No notifications yet.')).toBeInTheDocument()
  })
})
