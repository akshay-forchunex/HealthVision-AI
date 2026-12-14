import { afterEach, describe, expect, it, vi } from 'vitest'
import { fetchHealth } from './health'

function respondWith(body: string, status: number) {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(body, { status })))
}

afterEach(() => vi.unstubAllGlobals())

describe('fetchHealth', () => {
  it('reports UP', async () => {
    respondWith('{"status":"UP"}', 200)
    await expect(fetchHealth('/health')).resolves.toBe('UP')
  })

  it('reports DOWN from a 503 response', async () => {
    respondWith('{"status":"DOWN"}', 503)
    await expect(fetchHealth('/health')).resolves.toBe('DOWN')
  })

  it('reports UNREACHABLE when the body is not health JSON', async () => {
    respondWith('Bad gateway', 502)
    await expect(fetchHealth('/health')).resolves.toBe('UNREACHABLE')
  })
})
