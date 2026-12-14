export type HealthStatus = 'UP' | 'DOWN' | 'UNREACHABLE'

/** Reads a Spring Actuator health endpoint. A 503 still carries a valid status body. */
export async function fetchHealth(path: string, signal?: AbortSignal): Promise<HealthStatus> {
  try {
    const response = await fetch(path, { signal, headers: { Accept: 'application/json' } })
    const body = (await response.json()) as { status?: string }
    if (body.status === undefined) return 'UNREACHABLE'
    return body.status === 'UP' ? 'UP' : 'DOWN'
  } catch {
    return 'UNREACHABLE'
  }
}
