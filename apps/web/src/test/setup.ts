import '@testing-library/jest-dom/vitest'
import '@/lib/i18n'

// jsdom has no ResizeObserver; Radix primitives measure themselves with it.
globalThis.ResizeObserver ??= class {
  observe() {}
  unobserve() {}
  disconnect() {}
}
