import { useQueryClient } from '@tanstack/react-query'
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { api, refreshSession, setAccessToken, setSessionEndedHandler, type Session, type User } from '../../shared/api/http'

type Auth = {
  user: User | null
  login: (email: string, password: string) => Promise<void>
  logout: () => Promise<void>
  hasRole: (...roles: string[]) => boolean
}

const AuthContext = createContext<Auth | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [restoring, setRestoring] = useState(true)
  const client = useQueryClient()

  useEffect(() => {
    setSessionEndedHandler(() => setUser(null))
    void refreshSession().then((session) => {
      setUser(session?.user ?? null)
      setRestoring(false)
    })
  }, [])

  const login = async (email: string, password: string) => {
    const session = await api<Session>('/auth/login', 'POST', { email, password })
    setAccessToken(session.accessToken)
    setUser(session.user)
  }

  const logout = async () => {
    await api('/auth/logout', 'POST').catch(() => {})
    setAccessToken(null)
    client.clear()
    setUser(null)
  }

  const hasRole = (...roles: string[]) => roles.some((role) => user?.roles.includes(role))

  if (restoring) return null
  return <AuthContext.Provider value={{ user, login, logout, hasRole }}>{children}</AuthContext.Provider>
}

// eslint-disable-next-line react/only-export-components
export function useAuth(): Auth {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth must be used inside AuthProvider')
  return auth
}
