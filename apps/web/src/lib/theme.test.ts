import { applyTheme, currentTheme } from './theme'

afterEach(() => { localStorage.clear(); document.documentElement.className = ''; vi.unstubAllGlobals() })

describe('theme', () => {
  it('follows the phone until the user chooses, then keeps the choice', () => {
    vi.stubGlobal('matchMedia', () => ({ matches: true, addEventListener() {}, removeEventListener() {} }))
    expect(currentTheme()).toBe('dark')
    localStorage.setItem('elisensa.theme', 'light')
    expect(currentTheme()).toBe('light')
  })
  it('puts the dark class on the page', () => {
    applyTheme('dark')
    expect(document.documentElement.classList.contains('dark')).toBe(true)
    applyTheme('light')
    expect(document.documentElement.classList.contains('dark')).toBe(false)
  })
})
