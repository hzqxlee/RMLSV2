import { describe, it, expect } from 'vitest'

describe('config sanity', () => {
  it('has correct baseURL prefix', async () => {
    const http = (await import('../api/http.js')).default
    expect(http.defaults.baseURL).toBe('/api')
  })
  it('timeout is set', async () => {
    const http = (await import('../api/http.js')).default
    expect(http.defaults.timeout).toBeGreaterThan(0)
  })
})
