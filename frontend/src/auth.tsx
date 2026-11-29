import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { auth, AUTH_REQUIRED_EVENT, type Me } from './api'

interface AuthState {
  /** null while the first /me check is in flight */
  me: Me | null
  login: (username: string, password: string) => Promise<void>
  /** Creates a learner account and logs it in; rejects with ApiError (409 + suggestions when the name is taken). */
  register: (username: string, password: string) => Promise<void>
  /** Re-reads /me (e.g. after changing the icon). */
  refresh: () => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthState | null>(null)

const LOGGED_OUT: Me = { authenticated: false, username: null, role: null, avatar: null, registered: false }

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null)

  useEffect(() => {
    auth
      .me()
      .then(setMe)
      .catch(() => setMe(LOGGED_OUT))
    // Any call rejected with 401 (e.g. session expired, backend restarted) logs the UI out.
    const onRequired = () => setMe(LOGGED_OUT)
    window.addEventListener(AUTH_REQUIRED_EVENT, onRequired)
    return () => window.removeEventListener(AUTH_REQUIRED_EVENT, onRequired)
  }, [])

  const login = useCallback(async (username: string, password: string) => {
    setMe(await auth.login(username, password))
  }, [])

  const register = useCallback(async (username: string, password: string) => {
    setMe(await auth.register(username, password))
  }, [])

  const refresh = useCallback(async () => {
    setMe(await auth.me())
  }, [])

  const logout = useCallback(async () => {
    await auth.logout().catch(() => undefined)
    setMe(LOGGED_OUT)
  }, [])

  return <AuthContext.Provider value={{ me, login, register, refresh, logout }}>{children}</AuthContext.Provider>
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>')
  return ctx
}
