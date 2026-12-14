export type Problem = {
  status: number
  detail?: string
  code?: string
  errors?: { field: string; message: string }[]
}

export class ApiError extends Error {
  readonly problem: Problem
  constructor(problem: Problem) {
    super(problem.detail ?? `Request failed (${problem.status})`)
    this.problem = problem
  }
}

export type Page<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number }
export type User = { id: string; email: string; fullName: string; roles: string[]; enabled: boolean }
export type Session = { accessToken: string; expiresIn: number; user: User }

// The access token lives only in memory; the refresh token is an HttpOnly cookie.
let accessToken: string | null = null
let pendingRefresh: Promise<Session | null> | null = null
let onSessionEnded: () => void = () => {}

export const setAccessToken = (token: string | null) => {
  accessToken = token
}
export const setSessionEndedHandler = (handler: () => void) => {
  onSessionEnded = handler
}

/** Concurrent callers share one request: replaying a rotated refresh token would end the session. */
export function refreshSession(): Promise<Session | null> {
  pendingRefresh ??= navigator.locks
    .request('hv-refresh', async () => {
      const response = await fetch('/api/v1/auth/refresh', { method: 'POST' })
      if (!response.ok) return null
      const session = (await response.json()) as Session
      accessToken = session.accessToken
      return session
    })
    .catch(() => null)
    .finally(() => {
      pendingRefresh = null
    })
  return pendingRefresh
}

export async function api<T>(
  path: string,
  method = 'GET',
  body?: unknown,
  extraHeaders?: Record<string, string>,
  retry = true,
): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json', ...extraHeaders }
  // Blobs (camera frames) are sent as they are; everything else is JSON.
  const binary = body instanceof Blob
  if (body !== undefined) headers['Content-Type'] = binary ? body.type : 'application/json'
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`

  const response = await fetch(`/api/v1${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : binary ? body : JSON.stringify(body),
  })

  if (response.status === 401 && retry && path !== '/auth/login') {
    if (await refreshSession()) return api<T>(path, method, body, extraHeaders, false)
    onSessionEnded()
  }
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as Partial<Problem>
    throw new ApiError({ ...problem, status: response.status })
  }
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}
