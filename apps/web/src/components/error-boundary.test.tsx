import { screen } from '@testing-library/react'
import { renderPage } from '@/test/render'
import { ErrorBoundary } from './error-boundary'

function Broken(): never {
  throw new Error('boom: Ana Maria Ximenes')
}

describe('ErrorBoundary', () => {
  it('shows a translated message instead of a blank page, without the error text', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {}) // React reports the caught error in development
    renderPage(<ErrorBoundary><Broken /></ErrorBoundary>)
    expect(screen.getByRole('alert')).toHaveTextContent('Something went wrong on this page')
    expect(screen.getByRole('button', { name: 'Reload the page' })).toBeInTheDocument()
    expect(screen.queryByText(/Ana Maria/)).toBeNull()
  })
})
